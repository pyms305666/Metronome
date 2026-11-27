package com.practice.metronome;

import com.practice.metronome.audio.*;
import com.practice.metronome.domain.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** 对真实渲染器验证节奏密度、分数帧、参数切换及强弱，不用模拟计时器代替音频实现。 */
public class CoreTest {
    private SoundBank bank() { return new SoundBank(48000, new short[32][1200]); }
    @Test public void englishCountingUsesItsOwnSamplesAndTempoLimit() {
        short[][] chinese = new short[32][12000], english = new short[32][24000];
        SoundBank sound = new SoundBank(48000, chinese, english);
        MetronomeConfig en = MetronomeConfig.defaults().withSound(MetronomeConfig.ENGLISH_VOICE).withBpm(100);
        MetronomeConfig zh = en.withSound(MetronomeConfig.CHINESE_VOICE);
        assertSame(english[3], sound.main(en, 3));
        assertSame(chinese[3], sound.main(zh, 3));
        assertEquals(117, sound.safeVoiceBpm(en));
        assertEquals(229, sound.safeVoiceBpm(zh));
        assertTrue(sound.voiceConflict(en.withBpm(120)));
        assertFalse(sound.voiceConflict(zh.withBpm(120)));
        // 英文索引为 5，不得直接访问仅包含 0—4 的合成音数组。
        assertSame(sound.subdivision(en.withSound(0)), sound.subdivision(en));
        assertSame(sound.main(en.withSound(0).withBpm(320), 0), sound.main(en.withBpm(320), 0));
        MetronomeConfig fallback = en.withBpm(320).withOptions(.8f, .3f, false, true, true);
        assertTrue(sound.usesShortVoice(fallback));
        assertFalse(sound.voiceConflict(fallback));
        new PcmRenderer(sound, fallback.withDivision(8), new PlaybackTimeline()).render(new short[10000], 0, 10000);
        assertEquals("中文报数", MetronomeConfig.SOUNDS[2]);
        assertEquals("机械节拍器", MetronomeConfig.SOUNDS[3]);
        assertEquals("鼓边", MetronomeConfig.SOUNDS[4]);
    }
    @Test public void englishThirtyTwoAndMissingAssetsAreGuarded() {
        short[][] english = new short[32][9600];
        english[31] = new short[28800];
        SoundBank sound = new SoundBank(48000, new short[32][12000], english);
        MetronomeConfig en = MetronomeConfig.defaults().withSound(MetronomeConfig.ENGLISH_VOICE)
                .withMeter(32, 4, false, new int[]{32}, 90);
        assertSame(english[31], sound.main(en, 31));
        assertEquals(98, sound.safeVoiceBpm(en));
        assertEquals(283, sound.safeVoiceBpm(en.withBeat(31, true)));
        // 未提供英文素材的库只能触发保护/短音，不能空指针或越界。
        SoundBank missing = bank();
        assertTrue(missing.voiceConflict(en));
        assertNotNull(missing.main(en, 31));
    }
    private void render(PcmRenderer renderer, long frames) {
        short[] chunk = new short[257];
        while (frames > 0) {
            int count = (int) Math.min(frames, chunk.length);
            renderer.render(chunk, 0, count); frames -= count;
        }
    }
    @Test public void validatesBoundsAndCopiesArrays() {
        MetronomeConfig c = MetronomeConfig.defaults();
        int[] copy = c.accents(); copy[0] = 2;
        assertEquals(0, c.accent(0));
        assertThrows(IllegalArgumentException.class, () -> c.withBpm(0));
        assertThrows(IllegalArgumentException.class, () -> c.withBpm(321));
        assertThrows(IllegalArgumentException.class, () -> c.withMeter(7, 8, false, new int[]{2, 2}, 100));
    }
    @Test public void allSixDivisionsHaveExactEventDensity() {
        for (int division : MetronomeConfig.DIVISIONS) {
            PcmRenderer renderer = new PcmRenderer(bank(), MetronomeConfig.defaults().withDivision(division), new PlaybackTimeline());
            render(renderer, 48000 * 8);
            assertEquals(16L * division, renderer.eventCount());
        }
    }
    @Test public void oneBpmAndFastestPatternAreSupported() {
        PcmRenderer slow = new PcmRenderer(bank(), MetronomeConfig.defaults().withBpm(1), new PlaybackTimeline());
        render(slow, 2_880_000); assertEquals(1, slow.eventCount());
        render(slow, 1); assertEquals(2, slow.eventCount());
        PcmRenderer fast = new PcmRenderer(bank(), MetronomeConfig.defaults().withBpm(320).withDivision(8), new PlaybackTimeline());
        render(fast, 48000 * 3); assertEquals(128, fast.eventCount());
    }
    @Test public void sixEightHasTwoDistinctCountingModes() {
        MetronomeConfig slow = MetronomeConfig.defaults().withMeter(6, 8, false, new int[]{3,3}, 60);
        MetronomeConfig big = slow.withMeter(6, 8, true, new int[]{3,3}, 60);
        assertEquals(6, slow.beats()); assertEquals(2, big.beats());
        assertEquals("八分音符 · 一拍 3 响", big.divisionName());
        PlaybackTimeline timeline = new PlaybackTimeline();
        PcmRenderer renderer = new PcmRenderer(bank(), big, timeline);
        render(renderer, 96001);
        assertEquals(0, timeline.at(96000).beat);
        assertEquals(96000, timeline.at(96000).frame);
    }
    @Test public void tempoChangesAtBeatAndPatternAtBar() {
        MetronomeConfig c = MetronomeConfig.defaults();
        PlaybackTimeline timeline = new PlaybackTimeline();
        PcmRenderer renderer = new PcmRenderer(bank(), c, timeline);
        render(renderer, 1000);
        renderer.request(c.withBpm(60).withDivision(4));
        render(renderer, 23001);
        assertEquals(60, timeline.at(24000).config.bpm);
        assertEquals(1, timeline.at(24000).config.subdivision);
        render(renderer, 144000);
        assertEquals(4, timeline.at(168000).config.subdivision);
    }
    @Test public void mutedBeatRemovesMainAndSubdivision() {
        MetronomeConfig c = MetronomeConfig.defaults().withDivision(8).withBeat(0, true);
        PcmRenderer renderer = new PcmRenderer(bank(), c, new PlaybackTimeline());
        short[] samples = new short[24000]; renderer.render(samples, 0, samples.length);
        for (short sample : samples) assertEquals(0, sample);
    }
    @Test public void accentEnergyIsClearlySeparated() {
        double[] energy = new double[3];
        for (int level = 0; level < 3; level++) {
            MetronomeConfig c = MetronomeConfig.defaults();
            for (int i = 0; i < level; i++) c = c.withBeat(0, false);
            PcmRenderer r = new PcmRenderer(bank(), c, new PlaybackTimeline());
            short[] out = new short[1200]; r.render(out, 0, out.length);
            for (short sample : out) energy[level] += (double) sample * sample;
        }
        assertTrue(energy[0] > energy[1] * 2); assertTrue(energy[1] > energy[2] * 2);
    }
    @Test public void fractionalFramesDoNotAccumulateIntervalRounding() {
        MetronomeConfig c = MetronomeConfig.defaults().withBpm(137).withDivision(6);
        PlaybackTimeline t = new PlaybackTimeline(); PcmRenderer r = new PcmRenderer(bank(), c, t);
        // 30 分钟以真实渲染器离线跑完；检查末端相位，非“把间隔取整后乘次数”。
        render(r, 48000L * 60 * 30);
        long expectedEvents = 137L * 30 * 6;
        assertEquals(expectedEvents, r.eventCount());
        PlaybackTimeline.Position last = t.at(r.framesRendered());
        long mainIndex = (expectedEvents - 1) / 6;
        double ideal = mainIndex * 48000.0 * 60 / 137;
        assertTrue(Math.abs(last.frame - ideal) <= 1);
    }
    @Test public void speechConflictsAreDetectedAndTapRejectsOutliers() {
        short[][] longSpeech = new short[32][24000];
        SoundBank sound = new SoundBank(48000, longSpeech);
        MetronomeConfig voice = MetronomeConfig.defaults().withSound(2);
        assertTrue(sound.voiceConflict(voice));
        assertFalse(sound.voiceConflict(voice.withBpm(100)));
        TapTempo tap = new TapTempo(); long time = 1_000_000_000L;
        tap.tap(time); tap.tap(time += 500_000_000L);
        assertEquals(120, tap.tap(time += 500_000_000L));
        assertEquals(120, tap.tap(time + 1_000_000_000L));
    }
    @Test public void invalidMeterCannotAllocateHugeArraysOrIndexOutsideGroups() {
        MetronomeConfig c = MetronomeConfig.defaults();
        assertThrows(IllegalArgumentException.class, () -> c.withMeter(Integer.MAX_VALUE, 8, false, new int[]{1}, 100));
        assertThrows(IllegalArgumentException.class, () -> c.withMeter(7, 8, false, new int[]{99, 1}, 100));
        assertThrows(IllegalArgumentException.class, () -> c.withMeter(7, 8, true, new int[]{7}, 100));
        assertEquals(32, c.withMeter(32, 16, false, new int[]{16,16}, 320).beats());
    }
    @Test public void voiceToFastElectronicDoesNotPrematurelySpeedOldSpeech() {
        SoundBank sound = new SoundBank(48000, new short[32][24000]);
        MetronomeConfig voice = MetronomeConfig.defaults().withBpm(100).withSound(2);
        PlaybackTimeline timeline = new PlaybackTimeline();
        PcmRenderer renderer = new PcmRenderer(sound, voice, timeline);
        render(renderer, 1000);
        renderer.request(voice.withSound(0).withBpm(320));
        render(renderer, 27801);
        assertEquals(100, timeline.at(28800).config.bpm);
        assertEquals(2, timeline.at(28800).config.sound);
        render(renderer, 86400);
        assertEquals(320, timeline.at(115200).config.bpm);
        assertEquals(0, timeline.at(115200).config.sound);
    }
    @Test public void countInIsExactlyOneBarAndDoesNotRepeat() {
        MetronomeConfig base = MetronomeConfig.defaults();
        MetronomeConfig c = base.withOptions(.8f, .3f, true, true, false);
        PlaybackTimeline timeline = new PlaybackTimeline(); PcmRenderer renderer = new PcmRenderer(bank(), c, timeline);
        render(renderer, 96000); assertTrue(timeline.at(95999).countIn);
        render(renderer, 96001); assertFalse(timeline.at(96000).countIn);
        assertFalse(timeline.at(192000).countIn);
    }
}
