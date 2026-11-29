package com.carcare.nativeapp.data;

import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Upsert;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import java.util.List;

/** Room SQL. 화면에서 직접 부르지 말고 CarRepository를 거치세요(검증·트랜잭션 때문). */
@Dao
public interface CarDao {
    // ---- 조회 ----
    @Query("SELECT * FROM vehicles ORDER BY rowid")
    List<Vehicle> vehicles();

    @Query("SELECT * FROM vehicles WHERE id = :id")
    Vehicle vehicle(String id);

    /** 최신 기록이 먼저. */
    @Query("SELECT * FROM entries WHERE vehicleId = :vehicleId ORDER BY date DESC, odometer DESC, id")
    List<Entry> entries(String vehicleId);

    @Query("SELECT * FROM rules WHERE vehicleId = :vehicleId ORDER BY orderIndex, id")
    List<Rule> rules(String vehicleId);

    @Query("SELECT * FROM preferences WHERE id = 1")
    Preferences preferences();

    @Query("SELECT * FROM vehicle_specs WHERE vehicleId = :vehicleId ORDER BY orderIndex, id")
    List<VehicleSpec> specs(String vehicleId);

    @Query("SELECT * FROM attachments WHERE vehicleId = :vehicleId ORDER BY entryId, orderIndex, id")
    List<Attachment> attachments(String vehicleId);

    @Query("SELECT fileName FROM attachments")
    List<String> allAttachmentFileNames();

    // ---- 저장 (있으면 수정, 없으면 추가) ----
    @Upsert
    void saveVehicle(Vehicle vehicle);

    @Upsert
    void saveEntry(Entry entry);

    @Upsert
    void saveRule(Rule rule);

    @Upsert
    void savePreferences(Preferences preferences);

    @Upsert
    void saveSpec(VehicleSpec spec);

    @Upsert
    void saveAttachment(Attachment attachment);

    @Query("DELETE FROM attachments WHERE vehicleId = :vehicleId AND id = :id")
    void deleteAttachment(String vehicleId, String id);

    // ---- 삭제 ----
    @Query("DELETE FROM entries WHERE vehicleId = :vehicleId AND id = :id")
    void deleteEntry(String vehicleId, String id);

    /** 정비 기록을 지울 때 그 기록을 가리키던 증상 기록의 연결을 끊습니다. */
    @Query("UPDATE entries SET maintenanceId = '' WHERE vehicleId = :vehicleId AND maintenanceId = :id")
    void detachMaintenance(String vehicleId, String id);

    @Query("DELETE FROM vehicle_specs WHERE vehicleId = :vehicleId")
    void deleteSpecs(String vehicleId);

    @Query("DELETE FROM rules WHERE vehicleId = :vehicleId AND id = :id")
    void deleteRule(String vehicleId, String id);

    /** 기록과 교체 주기는 CASCADE로 함께 지워집니다. */
    @Query("DELETE FROM vehicles WHERE id = :id")
    void deleteVehicle(String id);

    @Query("DELETE FROM vehicles")
    void clearVehicles();
}
