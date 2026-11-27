package com.practice.metronome.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.practice.metronome.domain.MetronomeConfig;

/** 当前参数和不同计拍模式的强弱分别记忆，apply 在后台完成磁盘写入。 */
public final class SettingsStore {
    private final SharedPreferences preferences;
    public SettingsStore(Context context) {
        preferences = context.getSharedPreferences("practice-settings", Context.MODE_PRIVATE);
    }
    public MetronomeConfig load() {
        String json = preferences.getString("current", null);
        return json == null ? MetronomeConfig.defaults() : ConfigCodec.decode(json);
    }
    public void save(MetronomeConfig config) {
        preferences.edit().putString("current", ConfigCodec.encode(config))
                .putString(modeKey(config.numerator, config.denominator, config.compound), ConfigCodec.encode(config)).apply();
    }
    public MetronomeConfig remembered(int n, int d, boolean big) {
        String json = preferences.getString(modeKey(n, d, big), null);
        if (json == null) return null;
        try { return ConfigCodec.decode(json); }
        catch (IllegalArgumentException error) { return null; }
    }
    private String modeKey(int n, int d, boolean big) { return "mode_" + n + "_" + d + "_" + big; }
}
