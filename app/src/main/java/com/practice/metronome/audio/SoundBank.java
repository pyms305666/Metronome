package com.practice.metronome.audio;

import com.practice.metronome.domain.MetronomeConfig;

/**
 * 预加载声音库。合成音一次生成，报数由加载器提前解码；实时线程只做数组读取。
 * 三档短音同时改变频谱和幅度。所有素材共享输出采样率，避免逐拍启动播放器。
 */
public final class SoundBank {
    public final int sampleRate;
    private final short[][][] tones = new short[5][3][];
    private final short[][] chineseSpeech, englishSpeech;
    public SoundBank(int sampleRate, short[][] speech) {
        this(sampleRate, speech, null);
    }
    public SoundBank(int sampleRate, short[][] chineseSpeech, short[][] englishSpeech) {
        this.sampleRate = sampleRate;
        this.chineseSpeech = chineseSpeech;
        this.englishSpeech = englishSpeech;
        for (int tone = 0; tone < tones.length; tone++) {
            for (int accent = 0; accent < 3; accent++) {
                tones[tone][accent] = synthesize(tone, accent);
            }
        }
    }
    public short[] main(MetronomeConfig config, int beat) {
        if (MetronomeConfig.isVoice(config.sound) && !usesShortVoice(config)) return speech(config.sound)[beat];
        return tones[MetronomeConfig.isVoice(config.sound) ? 0 : config.sound][config.accent(beat)];
    }
    public short[] subdivision(MetronomeConfig config) {
        return tones[MetronomeConfig.isVoice(config.sound) ? 0 : config.sound][2];
    }
    /** 两种语言各自保存素材及读音长度；英文不能借用中文的安全速度上限。 */
    private short[][] speech(int sound) {
        return sound == MetronomeConfig.ENGLISH_VOICE ? englishSpeech : chineseSpeech;
    }
    public short[] accentMarker(int accent) { return tones[0][accent]; }
    /** 留 12ms 间隙；取本小节最长读音，避免“二十一”等数字挤到下一拍。 */
    public int safeVoiceBpm(MetronomeConfig config) {
        short[][] speech = speech(config.sound);
        if (speech == null || speech.length < config.beats()) return 0;
        int longest = 0;
        for (int i = 0; i < config.beats(); i++) {
            if (speech[i] == null || speech[i].length == 0) return 0;
            if (!config.muted(i)) longest = Math.max(longest, speech[i].length);
        }
        return longest == 0 ? 320 : Math.min(320,
                (int) Math.floor(60.0 * sampleRate / (longest + .012 * sampleRate)));
    }
    public boolean usesShortVoice(MetronomeConfig config) {
        return MetronomeConfig.isVoice(config.sound) && config.bpm > safeVoiceBpm(config);
    }
    public boolean voiceConflict(MetronomeConfig config) {
        return usesShortVoice(config) && !config.autoShort;
    }
    private short[] synthesize(int tone, int accent) {
        double seconds = tone == 1 ? .022 : tone == 3 ? .018 : .012;
        short[] data = new short[(int) (seconds * sampleRate)];
        double frequency = new double[]{2100, 1350, 800}[accent];
        // 确定性噪声用于鼓边/机械声，方便离线回归验证且无随机状态共享。
        int noise = 834927;
        for (int i = 0; i < data.length; i++) {
            double t = (double) i / sampleRate;
            double envelope = Math.min(1, t / .0004) * Math.exp(-t / (seconds / 5));
            double sine = Math.sin(2 * Math.PI * frequency * t);
            double value;
            if (tone == 1) {
                value = .68 * Math.sin(2 * Math.PI * frequency * .72 * t)
                        + .24 * Math.sin(2 * Math.PI * frequency * 1.63 * t);
            } else if (tone == 3 || tone == 4) {
                noise = noise * 1664525 + 1013904223;
                value = .5 * sine + .3 * (noise / (double) Integer.MAX_VALUE);
            } else value = sine;
            data[i] = (short) Math.round(value * envelope * 23000);
        }
        return data;
    }
}
