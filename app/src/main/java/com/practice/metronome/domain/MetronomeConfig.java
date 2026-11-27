package com.practice.metronome.domain;

import java.util.Arrays;

/**
 * 不可变的完整练习设置。界面只提交新快照，音频线程只读，避免修改数组时读到一半。
 * accents: 0=强、1=中、2=弱；静音单独存储，不占用强弱档位。
 */
public final class MetronomeConfig {
    public static final int[] DIVISIONS = {1, 2, 3, 4, 6, 8};
    // 音色编号已保存在设置和 Room 预设中；新增项只追加，避免旧预设读成其他音色。
    public static final int CHINESE_VOICE = 2;
    public static final int ENGLISH_VOICE = 5;
    public static final String[] SOUNDS = {"电子滴答", "木鱼", "中文报数", "机械节拍器", "鼓边", "英文报数"};
    public static boolean isVoice(int sound) {
        return sound == CHINESE_VOICE || sound == ENGLISH_VOICE;
    }
    public final int bpm, numerator, denominator, subdivision, sound;
    public final boolean compound, countIn, keepScreen, autoShort;
    public final float volume, subdivisionVolume;
    private final int[] accents, groups;
    private final boolean[] muted;

    public MetronomeConfig(int bpm, int numerator, int denominator, boolean compound,
            int subdivision, int sound, int[] accents, boolean[] muted, int[] groups,
            float volume, float subdivisionVolume, boolean countIn, boolean keepScreen,
            boolean autoShort) {
        if (bpm < 1 || bpm > 320 || numerator < 1 || numerator > 32)
            throw new IllegalArgumentException("BPM 必须为 1—320，拍号分子必须为 1—32");
        if (denominator != 2 && denominator != 4 && denominator != 8 && denominator != 16)
            throw new IllegalArgumentException("拍号分母仅支持 2、4、8、16");
        if (compound && !canCompound(numerator, denominator))
            throw new IllegalArgumentException("大拍模式适用于 6/8、9/8、12/8 等三等分复拍子");
        boolean validDivision = false;
        for (int value : DIVISIONS) if (value == subdivision) validDivision = true;
        if (!validDivision || sound < 0 || sound >= SOUNDS.length)
            throw new IllegalArgumentException("音色或细分无效");
        int beats = compound ? numerator / 3 : numerator;
        if (accents.length != beats || muted.length != beats)
            throw new IllegalArgumentException("每个计拍单位必须有强弱和静音设置");
        for (int accent : accents) if (accent < 0 || accent > 2)
            throw new IllegalArgumentException("强弱仅支持三档");
        long sum = 0;
        for (int group : groups) {
            if (group < 1) throw new IllegalArgumentException("分组长度必须大于 0");
            sum += group;
        }
        if (sum != numerator) throw new IllegalArgumentException("分组之和必须等于拍号分子");
        if (!Float.isFinite(volume) || !Float.isFinite(subdivisionVolume)
                || volume < 0 || volume > 1 || subdivisionVolume < 0 || subdivisionVolume > 1)
            throw new IllegalArgumentException("音量必须在 0—1 之间");
        this.bpm = bpm; this.numerator = numerator; this.denominator = denominator;
        this.compound = compound; this.subdivision = subdivision; this.sound = sound;
        this.accents = accents.clone(); this.muted = muted.clone(); this.groups = groups.clone();
        this.volume = volume; this.subdivisionVolume = subdivisionVolume;
        this.countIn = countIn; this.keepScreen = keepScreen; this.autoShort = autoShort;
    }

    public static MetronomeConfig defaults() {
        return new MetronomeConfig(120, 4, 4, false, 1, 0,
                new int[]{0, 2, 1, 2}, new boolean[4], new int[]{4}, .8f, .38f,
                false, true, false);
    }
    public static boolean canCompound(int n, int d) { return d == 8 && n >= 6 && n % 3 == 0; }
    public int beats() { return accents.length; }
    public int accent(int beat) { return accents[beat]; }
    public boolean muted(int beat) { return muted[beat]; }
    public int[] accents() { return accents.clone(); }
    public boolean[] muted() { return muted.clone(); }
    public int[] groups() { return groups.clone(); }
    public String meter() { return numerator + "/" + denominator; }
    public String beatUnit() {
        if (compound) return "附点四分音符";
        switch (denominator) {
            case 2: return "二分音符";
            case 8: return "八分音符";
            case 16: return "十六分音符";
            default: return "四分音符";
        }
    }
    public String divisionName() {
        if (!compound && denominator == 4) {
            switch (subdivision) {
                case 1: return "四分音符";
                case 2: return "八分音符";
                case 3: return "八分三连音";
                case 4: return "十六分音符";
                case 6: return "十六分六连音";
                case 8: return "三十二分音符";
            }
        }
        if (compound && subdivision == 3) return "八分音符 · 一拍 3 响";
        return "一拍 " + subdivision + " 响";
    }
    /** 音量、音色、强弱等在小节边界一起提交；BPM 可提前在主拍边界独立生效。 */
    public MetronomeConfig withBpm(int value) {
        return copy(value, subdivision, sound, accents, muted, volume, subdivisionVolume,
                countIn, keepScreen, autoShort);
    }
    public MetronomeConfig withDivision(int value) {
        return copy(bpm, value, sound, accents, muted, volume, subdivisionVolume,
                countIn, keepScreen, autoShort);
    }
    public MetronomeConfig withSound(int value) {
        return copy(bpm, subdivision, value, accents, muted, volume, subdivisionVolume,
                countIn, keepScreen, autoShort);
    }
    public MetronomeConfig withBeat(int index, boolean toggleMute) {
        int[] next = accents(); boolean[] silence = muted();
        if (toggleMute) silence[index] = !silence[index];
        else next[index] = (next[index] + 1) % 3;
        return copy(bpm, subdivision, sound, next, silence, volume, subdivisionVolume,
                countIn, keepScreen, autoShort);
    }
    public MetronomeConfig withOptions(float master, float sub, boolean pre, boolean screen, boolean automatic) {
        return copy(bpm, subdivision, sound, accents, muted, master, sub, pre, screen, automatic);
    }
    private MetronomeConfig copy(int tempo, int div, int tone, int[] levels, boolean[] silence,
            float master, float sub, boolean pre, boolean screen, boolean automatic) {
        return new MetronomeConfig(tempo, numerator, denominator, compound, div, tone,
                levels, silence, groups, master, sub, pre, screen, automatic);
    }
    /** 拍号改变时依据分组重建默认强弱；原模式的完整设置由 ViewModel 另外保存。 */
    public MetronomeConfig withMeter(int n, int d, boolean big, int[] grouping, int tempo) {
        // 必须在按用户输入分配数组之前验证，避免超大分子或错误分组造成内存/越界异常。
        if (n < 1 || n > 32) throw new IllegalArgumentException("拍号分子必须为 1—32");
        if (d != 2 && d != 4 && d != 8 && d != 16)
            throw new IllegalArgumentException("拍号分母仅支持 2、4、8、16");
        if (big && !canCompound(n, d)) throw new IllegalArgumentException("此拍号不支持附点四分音符大拍");
        long total = 0;
        for (int group : grouping) {
            if (group < 1 || group > n) throw new IllegalArgumentException("分组长度必须为 1—" + n);
            total += group;
        }
        if (total != n) throw new IllegalArgumentException("分组之和必须等于拍号分子");
        int count = big ? n / 3 : n;
        int[] levels = new int[count]; Arrays.fill(levels, 2); levels[0] = 0;
        if (big) { for (int i = 1; i < count; i++) levels[i] = 1; }
        else if (grouping.length > 1) {
            int start = 0;
            for (int group : grouping) { if (start > 0) levels[start] = 1; start += group; }
        } else if (n == 4) levels[2] = 1;
        return new MetronomeConfig(tempo, n, d, big, big ? 3 : subdivision, sound, levels,
                new boolean[count], grouping, volume, subdivisionVolume, countIn, keepScreen, autoShort);
    }
    public boolean samePattern(MetronomeConfig other) {
        return numerator == other.numerator && denominator == other.denominator
                && compound == other.compound && subdivision == other.subdivision && sound == other.sound
                && volume == other.volume && subdivisionVolume == other.subdivisionVolume
                && autoShort == other.autoShort && Arrays.equals(accents, other.accents)
                && Arrays.equals(muted, other.muted) && Arrays.equals(groups, other.groups);
    }
}
