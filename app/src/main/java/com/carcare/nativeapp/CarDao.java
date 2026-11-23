package com.carcare.nativeapp;

import androidx.room.*;
import java.util.List;
import com.carcare.nativeapp.Entities.*;

@Dao
public interface CarDao {
    @Query("SELECT * FROM vehicles ORDER BY rowid") List<Vehicle> vehicles();
    @Query("SELECT * FROM entries WHERE vehicleId = :vehicleId ORDER BY date DESC, odometer DESC, id") List<Entry> entries(String vehicleId);
    @Query("SELECT * FROM rules WHERE vehicleId = :vehicleId ORDER BY orderIndex, id") List<Rule> rules(String vehicleId);
    @Query("SELECT * FROM preferences WHERE id = 1") Preferences preferences();
    @Upsert void saveVehicle(Vehicle vehicle);
    @Upsert void saveEntry(Entry entry);
    @Upsert void saveRule(Rule rule);
    @Upsert void savePreferences(Preferences preferences);
    @Query("DELETE FROM entries WHERE vehicleId = :vehicleId AND id = :id") void deleteEntry(String vehicleId, String id);
    @Query("UPDATE entries SET maintenanceId = '' WHERE vehicleId = :vehicleId AND maintenanceId = :id") void detachMaintenance(String vehicleId, String id);
    @Query("DELETE FROM rules WHERE vehicleId = :vehicleId AND id = :id") void deleteRule(String vehicleId, String id);
    @Query("DELETE FROM vehicles WHERE id = :id") void deleteVehicle(String id);
    @Query("DELETE FROM vehicles") void clearVehicles();
}
