package com.carcare.nativeapp;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import com.carcare.nativeapp.Entities.*;

@Database(entities = {Vehicle.class, Entry.class, Rule.class, Preferences.class}, version = 1, exportSchema = true)
public abstract class CarDatabase extends RoomDatabase {
    public abstract CarDao carDao();
}
