package com.practice.metronome.data;

import androidx.room.Database;
import androidx.room.RoomDatabase;

@Database(entities = {Preset.class}, version = 1, exportSchema = false)
public abstract class PresetDatabase extends RoomDatabase {
    public abstract PresetDao presets();
}
