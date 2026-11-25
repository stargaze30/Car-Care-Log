package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

/**
 * 내 차 정보 한 줄 (예: "타이어 (앞)" = "225/45R18"). DB 테이블 "vehicle_specs" (DB v3).
 * 기본 항목은 id가 VehicleSpecs.PRESETS의 key이고, 사용자가 추가한 항목은 "custom-..." id를 씁니다.
 * 차량이 삭제되면 함께 삭제됩니다(CASCADE).
 */
@Entity(tableName = "vehicle_specs", primaryKeys = {"vehicleId", "id"},
        foreignKeys = @ForeignKey(entity = Vehicle.class, parentColumns = "id", childColumns = "vehicleId",
                onDelete = ForeignKey.CASCADE),
        indices = @Index("vehicleId"))
public class VehicleSpec {
    @NonNull public String vehicleId = "";
    @NonNull public String id = "";
    @NonNull public String label = "";
    @NonNull public String value = "";
    public int orderIndex;
}
