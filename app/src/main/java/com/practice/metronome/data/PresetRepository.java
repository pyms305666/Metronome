package com.practice.metronome.data;

import android.content.Context;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.room.Room;
import com.practice.metronome.domain.MetronomeConfig;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Room 写入严格离开主线程，读取通过 LiveData 生命周期订阅。 */
public final class PresetRepository {
    private static volatile PresetRepository instance;
    private final PresetDatabase database;
    private final ExecutorService writes = Executors.newSingleThreadExecutor();
    public final MutableLiveData<String> error = new MutableLiveData<>();
    private PresetRepository(Context context) {
        database = Room.databaseBuilder(context.getApplicationContext(), PresetDatabase.class, "practice.db").build();
    }
    public static synchronized PresetRepository get(Context context) {
        if (instance == null) instance = new PresetRepository(context);
        return instance;
    }
    public LiveData<List<Preset>> observe() { return database.presets().observe(); }
    public void save(String name, MetronomeConfig config) {
        Preset value = new Preset(); value.name = name; value.config = ConfigCodec.encode(config);
        value.updatedAt = System.currentTimeMillis();
        writes.execute(() -> {
            try { database.presets().put(value); }
            catch (RuntimeException failure) { error.postValue("预设保存失败，请检查可用存储空间：" + failure.getMessage()); }
        });
    }
    public void delete(String name) {
        writes.execute(() -> {
            try { database.presets().delete(name); }
            catch (RuntimeException failure) { error.postValue("预设删除失败：" + failure.getMessage()); }
        });
    }
}
