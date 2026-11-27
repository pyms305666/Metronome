package com.practice.metronome.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Process;
import com.practice.metronome.domain.MetronomeConfig;

/** Android 音频输出适配层。渲染与阻塞写入均位于专用音频线程，停止会唤醒写入。 */
public final class AudioTrackEngine {
    public interface Listener { void failed(String message); }
    private final Object trackLock = new Object();
    private final SoundBank bank;
    private final PcmRenderer renderer;
    private final PlaybackTimeline timeline = new PlaybackTimeline();
    private final Listener listener;
    private volatile boolean running;
    private AudioTrack track;
    private Thread thread;
    private volatile long written;
    private long headWrap, previousHead;
    private final AudioTimestamp timestamp = new AudioTimestamp();

    public AudioTrackEngine(SoundBank bank, MetronomeConfig config, Listener listener) {
        this.bank = bank; this.listener = listener;
        renderer = new PcmRenderer(bank, config, timeline);
    }
    public void start() {
        running = true;
        thread = new Thread(this::runAudio, "metronome-audio"); thread.start();
    }
    public void request(MetronomeConfig config) { renderer.request(config); }
    public boolean isRunning() { return running; }
    private void runAudio() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        AudioTrack output = null;
        try {
            int minimum = AudioTrack.getMinBufferSize(bank.sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minimum <= 0) throw new IllegalStateException("设备不支持当前 PCM 输出格式");
            int capacity = Math.max(minimum * 2, 2048);
            output = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(bank.sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(capacity)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
            if (output.getState() != AudioTrack.STATE_INITIALIZED)
                throw new IllegalStateException("AudioTrack 初始化失败");
            synchronized (trackLock) {
                track = output;
                if (running) output.play();
            }
            short[] block = new short[256];
            while (running) {
                renderer.render(block, 0, block.length);
                int offset = 0;
                while (running && offset < block.length) {
                    int size = output.write(block, offset, block.length - offset, AudioTrack.WRITE_BLOCKING);
                    if (size < 0) throw new IllegalStateException("音频写入失败（" + size + "）");
                    offset += size; written += size;
                }
            }
        } catch (RuntimeException error) {
            if (running) listener.failed(error.getMessage() == null ? "音频输出异常" : error.getMessage());
        } finally {
            running = false;
            synchronized (trackLock) {
                track = null;
                if (output != null) output.release();
            }
        }
    }
    public void stop() {
        running = false;
        synchronized (trackLock) {
            if (track != null && track.getState() == AudioTrack.STATE_INITIALIZED) {
                track.pause(); track.flush();
            }
        }
        if (thread != null) {
            try { thread.join(1000); }
            catch (InterruptedException error) { Thread.currentThread().interrupt(); }
        }
    }
    /** 用输出时间戳/播放头定位高亮，不能用“刚写入的帧数”冒充已经出声。 */
    public PlaybackTimeline.Position position() {
        synchronized (trackLock) {
            if (track == null) return null;
            long frame;
            if (track.getTimestamp(timestamp) && System.nanoTime() >= timestamp.nanoTime
                    && System.nanoTime() - timestamp.nanoTime < 1_000_000_000L) {
                frame = timestamp.framePosition
                        + (long) ((System.nanoTime() - timestamp.nanoTime) * bank.sampleRate / 1_000_000_000.0);
            } else {
                long head = Integer.toUnsignedLong(track.getPlaybackHeadPosition());
                if (head < previousHead) headWrap += 1L << 32;
                previousHead = head; frame = headWrap + head;
            }
            return timeline.at(Math.min(frame, Math.max(0, written - 1)));
        }
    }
    public int underruns() {
        synchronized (trackLock) { return track == null ? 0 : track.getUnderrunCount(); }
    }
}
