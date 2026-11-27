package com.practice.metronome.audio;

import android.media.*;
import android.os.Handler;
import android.os.Looper;
import com.practice.metronome.domain.MetronomeConfig;

/** 音色试听使用同一 PCM 渲染器；离开界面或开始正式播放时取消试听。 */
public final class PreviewPlayer {
    public interface Listener { void failed(String message); }
    private volatile boolean cancelled;
    private Thread worker;
    public synchronized void play(SoundBank bank, int sound, AudioManager manager, Listener listener) {
        stop(); cancelled = false;
        AudioFocusRequest focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setOnAudioFocusChangeListener(change -> {
                    if (change < 0) stop();
                }, new Handler(Looper.getMainLooper())).build();
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            listener.failed("暂时无法获得试听音频焦点"); return;
        }
        worker = new Thread(() -> {
            AudioTrack output = null;
            try {
                MetronomeConfig config = new MetronomeConfig(100, 4, 4, false, 1, sound,
                        new int[]{0, 1, 2, 2}, new boolean[]{false, false, false, true}, new int[]{4},
                        .85f, .3f, false, false, false);
                if (MetronomeConfig.isVoice(sound)) config = config.withBpm(Math.min(100, bank.safeVoiceBpm(config)));
                short[] pcm = new short[(int) (bank.sampleRate * 60.0 / config.bpm * 3)];
                new PcmRenderer(bank, config, new PlaybackTimeline()).render(pcm, 0, pcm.length);
                if (cancelled) return;
                output = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(bank.sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length * 2).build();
                output.write(pcm, 0, pcm.length); output.play();
                // 等待静态缓冲播放完毕；这里不用于逐拍计时，节拍已排在 PCM 数据中。
                while (!cancelled && output.getPlaybackHeadPosition() < pcm.length) Thread.sleep(20);
            } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            catch (RuntimeException error) { listener.failed("试听失败：" + error.getMessage()); }
            finally {
                if (output != null) {
                    if (output.getState() == AudioTrack.STATE_INITIALIZED) { output.pause(); output.flush(); }
                    output.release();
                }
                manager.abandonAudioFocusRequest(focus);
            }
        }, "sound-preview"); worker.start();
    }
    public synchronized void stop() {
        cancelled = true;
        if (worker != null) {
            worker.interrupt();
            try { worker.join(500); } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
            worker = null;
        }
    }
}
