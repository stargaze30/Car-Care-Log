package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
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
    /**
     * 다음 교체 알림: 교체 예상일 며칠 전에 알릴지 (Reminders.OPTIONS). -1이면 알림 없음. DB v4.
     * 정비 기록을 입력할 때나 정비 항목 수정 창에서 고릅니다.
     */
    @ColumnInfo(defaultValue = "-1")
    public int remindDays = -1;
    /** 이번 교체 주기에 이미 알렸으면 그 주기의 마지막 정비 기록 id. 같은 주기에 두 번 알리지 않습니다. DB v4. */
    @ColumnInfo(defaultValue = "")
    @NonNull public String remindedKey = "";
}
