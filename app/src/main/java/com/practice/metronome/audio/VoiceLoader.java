package com.practice.metronome.audio;

import android.content.res.AssetManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;

/** WAV 只在后台加载线程解码一次；运行时按设备输出采样率线性转换。 */
public final class VoiceLoader {
    private VoiceLoader() { }
    public static SoundBank load(AssetManager assets, int outputRate) throws IOException {
        // 两种语言都在后台预加载，切换音色时音频实时线程无需打开文件或调用系统 TTS。
        return new SoundBank(outputRate, loadSpeech(assets, "voice", outputRate),
                loadSpeech(assets, "voice-en", outputRate));
    }
    private static short[][] loadSpeech(AssetManager assets, String folder, int outputRate) throws IOException {
        short[][] speech = new short[32][];
        for (int number = 1; number <= 32; number++) {
            String path = String.format(Locale.ROOT, "%s/n%02d.wav", folder, number);
            try (InputStream input = assets.open(path); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[8192]; int read;
                while ((read = input.read(chunk)) != -1) bytes.write(chunk, 0, read);
                ByteBuffer wav = ByteBuffer.wrap(bytes.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
                // 本项目资产统一为标准 PCM WAV，仍按 chunk 遍历而非假定 data 固定在第 44 字节。
                int sourceRate = 0, bits = 0, channels = 0, format = 0;
                short[] samples = null;
                wav.position(12);
                while (wav.remaining() >= 8) {
                    int id = wav.getInt(), size = wav.getInt(), start = wav.position();
                    if (size < 0 || size > wav.remaining()) throw new IOException("损坏的 WAV: " + path);
                    if (id == 0x20746d66 && size >= 16) {
                        format = wav.getShort(); channels = wav.getShort(); sourceRate = wav.getInt();
                        wav.getInt(); wav.getShort(); bits = wav.getShort();
                    } else if (id == 0x61746164) {
                        samples = new short[size / 2];
                        for (int i = 0; i < samples.length; i++) samples[i] = wav.getShort();
                    }
                    wav.position(start + size + (size & 1));
                }
                if (format != 1 || channels != 1 || bits != 16 || sourceRate < 1 || samples == null)
                    throw new IOException("不支持的报数格式: " + path);
                int length = (int) Math.ceil(samples.length * (double) outputRate / sourceRate);
                short[] converted = new short[length];
                for (int i = 0; i < length; i++) {
                    double position = i * (double) sourceRate / outputRate;
                    int left = Math.min((int) position, samples.length - 1);
                    int right = Math.min(left + 1, samples.length - 1);
                    double fraction = position - left;
                    converted[i] = (short) Math.round(samples[left] * (1 - fraction) + samples[right] * fraction);
                }
                speech[number - 1] = converted;
            }
        }
        return speech;
    }
}
