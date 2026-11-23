package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * 차량 한 대. DB 테이블 "vehicles".
 * 필드를 추가·변경하면 CarDatabase의 version을 올리고 Migrations에 변경 SQL을 추가해야 합니다.
 */
@Entity(tableName = "vehicles")
public class Vehicle {
    @PrimaryKey @NonNull public String id = "";
    /** 화면에 보이는 차량 이름(별명). 비워서 저장하면 차종 이름이 들어갑니다. */
    @NonNull public String name = "내 차량";
    /** 차종. 예: 아반떼, M340i */
    @NonNull public String model = "";
    /** 브랜드 key (Catalog.BRANDS). 옛 웹 버전 필드 이름을 그대로 씁니다. */
    @NonNull public String logo = "other";
    /** 연식(년). 0이면 입력 안 함. DB v2에서 추가. */
    @ColumnInfo(defaultValue = "0")
    public int modelYear;
    /** 항상 km로 저장합니다. 화면 표시 단위는 unit을 따릅니다. */
    public double odometer;
    /** YYYY-MM-DD 또는 빈 문자열. */
    @NonNull public String registrationDate = "";
    @NonNull public String unit = "km";
    @NonNull public String theme = "system";
}
