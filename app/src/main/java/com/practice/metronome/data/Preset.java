package com.practice.metronome.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** 用户命名的完整练习；同名覆盖需要在界面确认。 */
@Entity(tableName = "presets")
public class Preset {
    @PrimaryKey @NonNull public String name = "";
    @NonNull public String config = "";
    public long updatedAt;
}
