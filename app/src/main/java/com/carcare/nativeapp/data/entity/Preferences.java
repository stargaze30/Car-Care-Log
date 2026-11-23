package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** 앱 설정. 행은 항상 하나(id = 1)뿐입니다. DB 테이블 "preferences". */
@Entity(tableName = "preferences")
public class Preferences {
    @PrimaryKey public int id = 1;
    @NonNull public String currentVehicleId = "";
    @NonNull public String unit = "km";
    @NonNull public String theme = "system";
}
