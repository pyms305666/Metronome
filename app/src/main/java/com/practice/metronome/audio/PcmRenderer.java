package com.practice.metronome.audio;

import com.practice.metronome.domain.MetronomeConfig;

/**
 * 平台无关的 PCM 渲染器，也是离线验证与 Android 实际播放共用的唯一排拍实现。
 * 时间轴保存小数帧，只有比较起音位置时 round，禁止先取整间隔再反复累加。
 * 参数由 UI 发布到 volatile requested，结构参数小节生效，BPM 主拍生效。
 */
public final class PcmRenderer {
    private static final float[] ACCENT_GAIN = {.78f, .40f, .20f};
    private final SoundBank bank;
    private final PlaybackTimeline timeline;
    private final short[][] voices = new short[32][];
    private final int[] offsets = new int[32];
    private final float[] gains = new float[32];
    private volatile MetronomeConfig requested;
    private MetronomeConfig active, tempoAppliedSource;
    private long cursor, events;
    private double nextEvent;
    private int beat, division;
    private boolean countIn;

    public PcmRenderer(SoundBank bank, MetronomeConfig config, PlaybackTimeline timeline) {
        this.bank = bank; this.requested = this.active = config; this.timeline = timeline;
        this.tempoAppliedSource = config;
        countIn = config.countIn;
    }
    public void request(MetronomeConfig value) { requested = value; }
    public MetronomeConfig active() { return active; }
    public long eventCount() { return events; }
    public long framesRendered() { return cursor; }

    public void render(short[] output, int offset, int count) {
        for (int i = 0; i < count; i++, cursor++) {
            if (cursor >= Math.round(nextEvent)) scheduleEvent();
            float mixed = 0;
            for (int voice = 0; voice < voices.length; voice++) {
                short[] data = voices[voice];
                if (data == null) continue;
                mixed += data[offsets[voice]++] * gains[voice];
                if (offsets[voice] == data.length) voices[voice] = null;
            }
            // 最后的限幅只做保护；素材和增益已留余量，常规组合不会触发。
            output[offset + i] = (short) Math.max(-32767, Math.min(32767, Math.round(mixed)));
        }
    }
    private void scheduleEvent() {
        MetronomeConfig latest = requested;
        if (division == 0) {
            if (beat == 0) { active = latest; tempoAppliedSource = latest; }
            else if (latest.bpm != active.bpm && latest != tempoAppliedSource) {
                // 这个复制只发生在用户改变速度的主拍边界，不在每次采样/常态节拍分配。
                MetronomeConfig tempoOnly = active.withBpm(latest.bpm);
                // 音色/拍号也在排队时，旧人声可能容纳不下新速度；整组改动留到小节。
                if (!bank.voiceConflict(tempoOnly)) active = tempoOnly;
                tempoAppliedSource = latest;
            }
            timeline.add(cursor, beat, countIn, active);
        }
        if (!active.muted(beat)) {
            if (division == 0) {
                addVoice(bank.main(active, beat), active.volume * ACCENT_GAIN[active.accent(beat)]);
                if (MetronomeConfig.isVoice(active.sound) && !bank.usesShortVoice(active)) {
                    // 轻量短重音标记保留人声可懂度，同时让三档拥有不同的起音频谱。
                    addVoice(bank.accentMarker(active.accent(beat)), active.volume * .10f);
                }
            } else {
                addVoice(bank.subdivision(active), active.volume * active.subdivisionVolume * .36f);
            }
        }
        events++;
        nextEvent += bank.sampleRate * 60.0 / active.bpm / active.subdivision;
        division++;
        if (division == active.subdivision) {
            division = 0; beat++;
            if (beat == active.beats()) { beat = 0; countIn = false; }
        }
    }
    private void addVoice(short[] sample, float gain) {
        if (sample == null || sample.length == 0 || gain == 0) return;
        for (int i = 0; i < voices.length; i++) if (voices[i] == null) {
            voices[i] = sample; offsets[i] = 0; gains[i] = gain; return;
        }
        // 最密集的短音组合远小于 32 路；报数必须先通过时长校验再进入引擎。
        throw new IllegalStateException("音频叠加路数超过安全范围");
    }
}
