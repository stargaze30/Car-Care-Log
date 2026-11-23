package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

/** 소모품 교체 주기 한 개. DB 테이블 "rules". 거리·기간 중 하나 이상이 있어야 합니다. */
@Entity(tableName = "rules", primaryKeys = {"vehicleId", "id"},
        foreignKeys = @ForeignKey(entity = Vehicle.class, parentColumns = "id", childColumns = "vehicleId",
                onDelete = ForeignKey.CASCADE),
        indices = @Index("vehicleId"))
public class Rule {
    @NonNull public String vehicleId = "";
    @NonNull public String id = "";
    @NonNull public String item = "";
    /** km 단위. null이면 거리 주기 없음. */
    public Double intervalKm;
    /** 개월 단위. null이면 기간 주기 없음. */
    public Integer intervalMonths;
    public boolean enabled = true;
    public int orderIndex;
}
