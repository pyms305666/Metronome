package com.practice.metronome.data;

import com.practice.metronome.domain.MetronomeConfig;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 持久化格式带版本号；读取错误显式上报，由调用方保留原始数据并提示恢复默认。 */
public final class ConfigCodec {
    private ConfigCodec() { }
    public static String encode(MetronomeConfig c) {
        try {
            JSONObject object = new JSONObject();
            object.put("version", 1).put("bpm", c.bpm).put("numerator", c.numerator)
                    .put("denominator", c.denominator).put("compound", c.compound)
                    .put("subdivision", c.subdivision).put("sound", c.sound)
                    .put("volume", c.volume).put("subVolume", c.subdivisionVolume)
                    .put("countIn", c.countIn).put("keepScreen", c.keepScreen).put("autoShort", c.autoShort);
            JSONArray levels = new JSONArray(), muted = new JSONArray(), groups = new JSONArray();
            for (int value : c.accents()) levels.put(value);
            for (boolean value : c.muted()) muted.put(value);
            for (int value : c.groups()) groups.put(value);
            return object.put("accents", levels).put("muted", muted).put("groups", groups).toString();
        } catch (JSONException error) { throw new IllegalArgumentException("设置无法编码", error); }
    }
    public static MetronomeConfig decode(String text) {
        try {
            JSONObject o = new JSONObject(text);
            if (o.getInt("version") != 1) throw new IllegalArgumentException("不支持的设置版本");
            JSONArray a = o.getJSONArray("accents"), m = o.getJSONArray("muted"), g = o.getJSONArray("groups");
            int[] accents = new int[a.length()], groups = new int[g.length()];
            boolean[] muted = new boolean[m.length()];
            for (int i = 0; i < accents.length; i++) accents[i] = a.getInt(i);
            for (int i = 0; i < muted.length; i++) muted[i] = m.getBoolean(i);
            for (int i = 0; i < groups.length; i++) groups[i] = g.getInt(i);
            return new MetronomeConfig(o.getInt("bpm"), o.getInt("numerator"), o.getInt("denominator"),
                    o.getBoolean("compound"), o.getInt("subdivision"), o.getInt("sound"),
                    accents, muted, groups, (float) o.getDouble("volume"), (float) o.getDouble("subVolume"),
                    o.getBoolean("countIn"), o.getBoolean("keepScreen"), o.getBoolean("autoShort"));
        } catch (JSONException error) { throw new IllegalArgumentException("设置数据不完整", error); }
    }
}
