package com.practice.metronome.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import java.util.List;

@Dao
public interface PresetDao {
    @Query("SELECT * FROM presets ORDER BY updatedAt DESC") LiveData<List<Preset>> observe();
    @Insert(onConflict = OnConflictStrategy.REPLACE) void put(Preset preset);
    @Query("DELETE FROM presets WHERE name = :name") void delete(String name);
}
