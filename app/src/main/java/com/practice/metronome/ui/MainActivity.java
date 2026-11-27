package com.practice.metronome.ui;

import android.Manifest;
import android.content.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.practice.metronome.R;
import com.practice.metronome.audio.*;
import com.practice.metronome.data.ConfigCodec;
import com.practice.metronome.domain.*;
import com.practice.metronome.service.MetronomeService;

/** 主界面只负责编辑与呈现；音频时钟、后台资源和素材加载全部归服务管理。 */
public final class MainActivity extends AppCompatActivity {
    MetronomeViewModel model;
    final PreviewPlayer preview = new PreviewPlayer();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final TapTempo tap = new TapTempo();
    private MetronomeService service;
    private boolean bound, holding;
    private BeatBarsView bars;
    private TextView bpm, unit, meter, division, sound, status, play;
    private SeekBar slider;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((MetronomeService.LocalBinder) binder).service();
        }
        @Override public void onServiceDisconnected(ComponentName name) { service = null; }
    };
    private final Runnable refresh = new Runnable() {
        @Override public void run() { updatePlayback(); ui.postDelayed(this, 33); }
    };
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved); setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (view, insets) -> {
            androidx.core.graphics.Insets edges = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(edges.left, edges.top, edges.right, edges.bottom); return insets;
        });
        model = new ViewModelProvider(this).get(MetronomeViewModel.class);
        model.presets.error.observe(this, message -> {
            if (message != null) { SheetUi.toast(this, message); model.presets.error.setValue(null); }
        });
        bars = findViewById(R.id.beatBars); bpm = findViewById(R.id.bpm); unit = findViewById(R.id.unit);
        meter = findViewById(R.id.meterButton); division = findViewById(R.id.divisionButton);
        sound = findViewById(R.id.soundButton); status = findViewById(R.id.status);
        play = findViewById(R.id.playButton); slider = findViewById(R.id.bpmSlider);
        bars.setOnBeatEdit((index, mute) -> submit(model.current().withBeat(index, mute)));
        meter.setOnClickListener(view -> MeterSheet.show(this, model, this::submit));
        division.setOnClickListener(view -> PracticeSheets.divisions(this));
        sound.setOnClickListener(view -> SoundSheet.show(this));
        findViewById(R.id.settingsButton).setOnClickListener(view -> PracticeSheets.options(this));
        findViewById(R.id.presetButton).setOnClickListener(view -> PracticeSheets.presets(this));
        bpm.setOnClickListener(view -> tempoInput());
        bindTempoButton(findViewById(R.id.minus), -1); bindTempoButton(findViewById(R.id.plus), 1);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (user) bpm.setText(String.valueOf(progress + 1));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { submit(model.current().withBpm(bar.getProgress() + 1)); }
        });
        findViewById(R.id.tapButton).setOnClickListener(view -> {
            int estimate = tap.tap(SystemClock.elapsedRealtimeNanos());
            if (estimate > 0) submit(model.current().withBpm(estimate));
            else SheetUi.toast(this, "继续点击以测量速度");
        });
        play.setOnClickListener(view -> {
            if (service != null && service.playing()) service.stopPlayback("已停止");
            else beginPlayback();
        });
        model.config.observe(this, config -> {
            render(config); if (service != null) service.update(config);
        });
        bound = bindService(new Intent(this, MetronomeService.class), connection, BIND_AUTO_CREATE);
        if (model.loadWarning != null) { SheetUi.toast(this, model.loadWarning); model.loadWarning = null; }
    }
    /** 对全部入口（滑杆、预设、音色、拍号）统一执行报数时长校验。 */
    void submit(MetronomeConfig config) {
        SoundBank bank = service == null ? null : service.bank();
        if (bank != null && bank.voiceConflict(config)) {
            holding = false;
            new AlertDialog.Builder(this).setTitle("当前速度无法完整报数")
                    .setMessage("这组报数建议不超过 " + bank.safeVoiceBpm(config)
                            + " BPM。可以保持速度并使用电子短音，或降低速度；也可在设置中启用自动短音。")
                    .setNegativeButton("取消", (a,b) -> render(model.current()))
                    .setNeutralButton("改用电子音", (a,b) -> model.set(config.withSound(0)))
                    .setPositiveButton("降低到 " + bank.safeVoiceBpm(config), (a,b) -> model.set(config.withBpm(Math.max(1, bank.safeVoiceBpm(config)))))
                    .setOnCancelListener(dialog -> render(model.current())).show();
        } else model.set(config);
    }
    private void beginPlayback() {
        if (service == null || service.bank() == null) { SheetUi.toast(this, "音色正在准备，请稍后再试"); return; }
        MetronomeConfig config = model.current();
        if (service.bank().voiceConflict(config)) { submit(config); return; }
        preview.stop();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        Intent intent = new Intent(this, MetronomeService.class).setAction(MetronomeService.ACTION_PLAY)
                .putExtra(MetronomeService.EXTRA_CONFIG, ConfigCodec.encode(config));
        startForegroundService(intent);
    }
    void preview(int soundIndex) {
        if (service == null || service.bank() == null) { SheetUi.toast(this, "音色正在准备"); return; }
        if (service.playing()) { SheetUi.toast(this, "请先停止节拍，再试听三档音色"); return; }
        preview.play(service.bank(), soundIndex, getSystemService(android.media.AudioManager.class),
                message -> runOnUiThread(() -> SheetUi.toast(this, message)));
    }
    private void render(MetronomeConfig config) {
        bpm.setText(String.valueOf(config.bpm)); slider.setProgress(config.bpm - 1);
        unit.setText(getString(R.string.unit_format, config.beatUnit(), config.bpm));
        meter.setText(getString(R.string.meter_format, config.meter(), config.compound ? " · 大拍" : ""));
        division.setText(getString(R.string.division_format, config.divisionName()));
        sound.setText(getString(R.string.sound_format, MetronomeConfig.SOUNDS[config.sound])); bars.setConfig(config);
    }
    private void updatePlayback() {
        boolean playing = service != null && service.playing();
        setTextIfChanged(play, playing ? "■" : "▶");
        play.setContentDescription(playing ? "停止播放" : "开始播放");
        if (playing && model.current().keepScreen) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (!playing) {
            bars.highlight(-1); setTextIfChanged(status, service == null ? "连接音频服务…" : service.status()); return;
        }
        PlaybackTimeline.Position position = service.position();
        if (position == null) { setTextIfChanged(status, "正在启动音频…"); return; }
        MetronomeConfig requested = model.current();
        boolean pending = requested.bpm != position.config.bpm || !requested.samePattern(position.config);
        bars.highlight(position.config.beats() == requested.beats() ? position.beat : -1);
        // 逐拍位置由柱形高亮承担，状态文字保持稳定，避免高 BPM 下持续播报和无障碍风暴。
        String text = position.countIn ? "预备拍" : "播放中 · " + position.config.meter();
        if (pending) text += " · 参数待边界生效";
        if (service.bank().usesShortVoice(position.config)) text += " · 电子短音生效";
        setTextIfChanged(status, text);
    }
    private void setTextIfChanged(TextView view, String text) {
        if (!android.text.TextUtils.equals(view.getText(), text)) view.setText(text);
    }
    private void tempoInput() {
        EditText input = new EditText(this); input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(model.current().bpm)); input.selectAll(); input.setContentDescription("输入 BPM 数值");
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("速度 · 1—320 BPM").setView(input)
                .setNegativeButton("取消", null).setPositiveButton("应用", null).create();
        dialog.setOnShowListener(event -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                submit(model.current().withBpm(Integer.parseInt(input.getText().toString().trim()))); dialog.dismiss();
            } catch (IllegalArgumentException error) { input.setError("请输入 1—320 的整数"); }
        })); dialog.show();
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void bindTempoButton(View button, int delta) {
        button.setOnClickListener(view -> step(delta));
        button.setOnLongClickListener(view -> { holding = true; repeat(delta); return true; });
        button.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL)
                holding = false;
            // 不消费触摸，View 自身继续执行 performClick 和长按；读屏直接走 OnClickListener。
            return false;
        });
    }
    private void repeat(int delta) {
        if (!holding) return; step(delta); ui.postDelayed(() -> repeat(delta), 90);
    }
    private void step(int delta) {
        int next = Math.max(1, Math.min(320, model.current().bpm + delta));
        if (next != model.current().bpm) submit(model.current().withBpm(next));
    }
    @Override protected void onResume() { super.onResume(); ui.post(refresh); }
    @Override protected void onPause() { ui.removeCallbacks(refresh); holding = false; preview.stop(); super.onPause(); }
    @Override protected void onDestroy() {
        if (bound) unbindService(connection); service = null; super.onDestroy();
    }
}
