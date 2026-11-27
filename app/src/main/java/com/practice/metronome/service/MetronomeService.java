package com.practice.metronome.service;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.*;
import androidx.core.content.ContextCompat;
import com.practice.metronome.R;
import com.practice.metronome.audio.*;
import com.practice.metronome.data.*;
import com.practice.metronome.domain.MetronomeConfig;
import com.practice.metronome.ui.MainActivity;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 播放生命周期的唯一所有者：Activity 可以销毁/旋转，音频仍由服务持有。
 * 从用户按下播放开始前台服务，停止时释放焦点/唤醒锁，并清掉通知。
 */
public final class MetronomeService extends Service {
    public static final String ACTION_PLAY = "com.practice.metronome.PLAY";
    public static final String ACTION_STOP = "com.practice.metronome.STOP";
    public static final String EXTRA_CONFIG = "config";
    private static final String CHANNEL = "practice_playback";
    private static final int NOTIFICATION = 10;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final LocalBinder binder = new LocalBinder();
    private volatile SoundBank bank;
    private AudioTrackEngine engine;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private PowerManager.WakeLock wake;
    private MediaSession session;
    private boolean foreground, destroyed;
    private int generation;
    private MetronomeConfig pendingStart;
    private String status = "正在准备离线音色…";
    private String lastNotificationKey = "";
    private final Runnable refreshNotification = new Runnable() {
        @Override public void run() {
            if (!playing()) return;
            PlaybackTimeline.Position position = engine.position();
            if (position != null) {
                boolean shortVoice = bank.usesShortVoice(position.config);
                String key = position.config.bpm + "/" + position.config.meter()
                        + "/" + shortVoice + "/" + position.countIn;
                if (!key.equals(lastNotificationKey)) {
                    String detail = position.countIn ? "预备拍" : shortVoice ? "电子短音生效" : "播放中 · 点击停止";
                    getSystemService(NotificationManager.class).notify(NOTIFICATION, notification(position.config, detail));
                    lastNotificationKey = key;
                }
            }
            main.postDelayed(this, 1000);
        }
    };
    private final Runnable renewWake = new Runnable() {
        @Override public void run() {
            if (wake != null && playing()) {
                wake.acquire(15 * 60_000L);
                main.postDelayed(this, 10 * 60_000L);
            }
        }
    };
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            stopPlayback("耳机已断开，播放已停止");
        }
    };

    public final class LocalBinder extends Binder {
        public MetronomeService service() { return MetronomeService.this; }
    }
    @Override public IBinder onBind(Intent intent) { return binder; }
    @Override public void onCreate() {
        super.onCreate();
        manager = (AudioManager) getSystemService(AUDIO_SERVICE);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "节拍播放", NotificationManager.IMPORTANCE_LOW));
        session = new MediaSession(this, "PracticeMetronome");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPause() { stopPlayback("已停止"); }
            @Override public void onStop() { stopPlayback("已停止"); }
            @Override public boolean onMediaButtonEvent(Intent intent) {
                stopPlayback("已停止"); return true;
            }
        });
        ContextCompat.registerReceiver(this, noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        String rate = manager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
        int sampleRate;
        try { sampleRate = Integer.parseInt(rate); }
        catch (RuntimeException error) { sampleRate = 48000; }
        final int outputRate = sampleRate >= 8000 && sampleRate <= 192000 ? sampleRate : 48000;
        loader.execute(() -> {
            try {
                SoundBank loaded = VoiceLoader.load(getAssets(), outputRate);
                main.post(() -> {
                    if (destroyed) return;
                    bank = loaded; status = "准备就绪";
                    if (pendingStart != null) {
                        MetronomeConfig value = pendingStart; pendingStart = null; startPlayback(value);
                    }
                });
            } catch (Exception error) {
                main.post(() -> { if (!destroyed) stopPlayback("音色加载失败：" + error.getMessage()); });
            }
        });
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        if (ACTION_STOP.equals(intent.getAction())) stopPlayback("已停止");
        else if (ACTION_PLAY.equals(intent.getAction())) {
            try {
                MetronomeConfig config = ConfigCodec.decode(intent.getStringExtra(EXTRA_CONFIG));
                startForeground(NOTIFICATION, notification(config, "正在准备播放")); foreground = true;
                if (bank == null) { pendingStart = config; status = "正在准备离线音色…"; }
                else startPlayback(config);
            } catch (RuntimeException error) { stopPlayback("无法开始：" + error.getMessage()); }
        }
        return START_NOT_STICKY;
    }
    private void startPlayback(MetronomeConfig config) {
        if (bank.voiceConflict(config)) {
            stopPlayback("当前报数过长，请降低至 " + bank.safeVoiceBpm(config) + " BPM 或选择短音"); return;
        }
        stopEngine();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setOnAudioFocusChangeListener(change -> {
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                            || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
                        stopPlayback("音频被其他应用或来电打断，已停止");
                }, main).build();
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            stopPlayback("暂时无法获得音频焦点，请稍后再试"); return;
        }
        wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "practice:audio");
        // 有界锁 + 续期防止意外路径永久耗电；该定时任务不参与音频排拍。
        wake.setReferenceCounted(false); wake.acquire(15 * 60_000L);
        main.postDelayed(renewWake, 10 * 60_000L);
        int token = ++generation;
        engine = new AudioTrackEngine(bank, config, message -> main.post(() -> {
            if (generation == token) stopPlayback(message);
        }));
        session.setActive(true);
        session.setPlaybackState(new PlaybackState.Builder().setActions(
                PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_STOP)
                .setState(PlaybackState.STATE_PLAYING, 0, 1).build());
        status = "播放中"; engine.start();
        getSystemService(NotificationManager.class).notify(NOTIFICATION, notification(config, "播放中 · 点击停止"));
        lastNotificationKey = ""; main.postDelayed(refreshNotification, 500);
    }
    /** 主线程提交；即使界面校验遗漏，服务也拒绝不可读的报数配置。 */
    public void update(MetronomeConfig config) {
        if (bank != null && bank.voiceConflict(config)) return;
        if (engine != null) engine.request(config);
    }
    public void stopPlayback(String message) {
        pendingStart = null; generation++; stopEngine(); status = message;
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_STOP)
                .setState(PlaybackState.STATE_STOPPED, 0, 0).build());
        session.setActive(false);
        if (foreground) { stopForeground(STOP_FOREGROUND_REMOVE); foreground = false; }
        stopSelf();
    }
    private void stopEngine() {
        main.removeCallbacks(renewWake);
        main.removeCallbacks(refreshNotification);
        if (engine != null) { engine.stop(); engine = null; }
        if (focus != null) { manager.abandonAudioFocusRequest(focus); focus = null; }
        if (wake != null && wake.isHeld()) wake.release();
        wake = null;
    }
    public boolean playing() { return engine != null && engine.isRunning(); }
    public String status() { return status; }
    public SoundBank bank() { return bank; }
    public PlaybackTimeline.Position position() { return engine == null ? null : engine.position(); }
    public int underruns() { return engine == null ? 0 : engine.underruns(); }
    private Notification notification(MetronomeConfig config, String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MetronomeService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_metronome)
                .setContentTitle("律动节拍器 · " + config.meter())
                .setContentText(config.bpm + " BPM · " + text).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(R.drawable.ic_metronome, "停止", stop).build())
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0)).build();
    }
    @Override public void onDestroy() {
        destroyed = true; generation++; pendingStart = null;
        stopEngine(); unregisterReceiver(noisy); session.release(); loader.shutdownNow();
        super.onDestroy();
    }
}
