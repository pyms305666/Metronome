import com.practice.metronome.audio.*;
import com.practice.metronome.domain.MetronomeConfig;
import java.io.*;
import java.nio.*;
import java.nio.file.*;

/** 使用生产 PCM 渲染器导出可试听 WAV；没有额外的示范排拍实现。 */
public final class RenderDemo {
    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]), output = Paths.get(args[1]); Files.createDirectories(output);
        SoundBank bank = new SoundBank(48000, loadSpeech(assets), loadSpeech(assets.resolveSibling("voice-en")));
        export(bank, MetronomeConfig.defaults(), 4, output.resolve("electronic-4-4.wav"));
        export(bank, MetronomeConfig.defaults().withSound(1), 4, output.resolve("woodblock-4-4.wav"));
        export(bank, MetronomeConfig.defaults().withSound(2).withBpm(100).withDivision(2), 5, output.resolve("voice-1-2-3-4.wav"));
        export(bank, MetronomeConfig.defaults().withSound(MetronomeConfig.ENGLISH_VOICE).withBpm(100).withDivision(2),
                5, output.resolve("voice-english-1-2-3-4.wav"));
        export(bank, MetronomeConfig.defaults().withBpm(320).withDivision(8), 3, output.resolve("320-bpm-32nd.wav"));
    }
    /** 离线素材已统一为本项目生成的 44 字节标准 PCM WAV。 */
    private static short[][] loadSpeech(Path assets) throws IOException {
        short[][] speech = new short[32][];
        for (int i = 0; i < 32; i++) {
            byte[] bytes = Files.readAllBytes(assets.resolve(String.format("n%02d.wav", i + 1)));
            ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); data.position(44);
            speech[i] = new short[data.remaining() / 2];
            for (int j = 0; j < speech[i].length; j++) speech[i][j] = data.getShort();
        }
        return speech;
    }
    private static void export(SoundBank bank, MetronomeConfig config, int seconds, Path path) throws Exception {
        short[] pcm = new short[seconds * bank.sampleRate];
        new PcmRenderer(bank, config, new PlaybackTimeline()).render(pcm, 0, pcm.length);
        ByteBuffer wav = ByteBuffer.allocate(44 + pcm.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        wav.putInt(0x46464952).putInt(36 + pcm.length * 2).putInt(0x45564157);
        wav.putInt(0x20746d66).putInt(16).putShort((short)1).putShort((short)1);
        wav.putInt(bank.sampleRate).putInt(bank.sampleRate * 2).putShort((short)2).putShort((short)16);
        wav.putInt(0x61746164).putInt(pcm.length * 2);
        int peak = 0, clipped = 0;
        for (short value : pcm) { wav.putShort(value); peak = Math.max(peak, Math.abs((int)value)); if (Math.abs((int)value) >= 32767) clipped++; }
        Files.write(path, wav.array());
        System.out.println(path.getFileName() + ": peak=" + peak + ", clipped=" + clipped);
    }
}
