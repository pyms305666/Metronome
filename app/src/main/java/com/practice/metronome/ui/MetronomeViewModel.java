package com.practice.metronome.ui;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import com.practice.metronome.data.*;
import com.practice.metronome.domain.MetronomeConfig;

/** Activity 重建后保留编辑状态，进程重启后从离线设置恢复。 */
public final class MetronomeViewModel extends AndroidViewModel {
    public final MutableLiveData<MetronomeConfig> config = new MutableLiveData<>();
    public final PresetRepository presets;
    public final SettingsStore settings;
    public String loadWarning;
    public MetronomeViewModel(@NonNull Application application) {
        super(application);
        settings = new SettingsStore(application); presets = PresetRepository.get(application);
        try { config.setValue(settings.load()); }
        catch (IllegalArgumentException error) {
            loadWarning = "上次设置无法读取，已使用默认值；原始记录暂时保留。";
            config.setValue(MetronomeConfig.defaults());
        }
    }
    public MetronomeConfig current() { return config.getValue(); }
    public void set(MetronomeConfig value) { settings.save(value); config.setValue(value); }
}
