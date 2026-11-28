package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** 앱 설정. 행은 항상 하나(id = 1)뿐입니다. DB 테이블 "preferences". */
@Entity(tableName = "preferences")
public class Preferences {
    @PrimaryKey public int id = 1;
    @NonNull public String currentVehicleId = "";
    @NonNull public String unit = "km";
    @NonNull public String theme = "system";
    /** 주행거리 기록이 오래되면(30일) 지금 주행거리를 묻는 알림을 보낼지. DB v4. */
    @ColumnInfo(defaultValue = "1")
    public boolean odometerReminder = true;
    /** 마지막으로 주행거리 알림을 보낸 날 (YYYY-MM-DD). 너무 자주 묻지 않으려고 씁니다. DB v4. */
    @ColumnInfo(defaultValue = "")
    @NonNull public String odometerPromptedOn = "";
    /** 알림을 확인·보내는 시각 (HH:mm, 24시간). 설정 탭에서 바꿉니다. DB v5. */
    @ColumnInfo(defaultValue = "09:00")
    @NonNull public String reminderTime = "09:00";
}
