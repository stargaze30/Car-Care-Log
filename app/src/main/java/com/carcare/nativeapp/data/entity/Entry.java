package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import com.carcare.nativeapp.domain.RecordType;

/**
 * 주유·정비·튜닝·증상·메모·주행거리 기록 한 건. DB 테이블 "entries".
 * 종류별로 쓰는 필드가 다르며, 어떤 필드를 쓰는지는 {@link RecordType}에 정리돼 있습니다.
 * 차량이 삭제되면 그 차량의 기록도 함께 삭제됩니다(CASCADE).
 */
@Entity(tableName = "entries", primaryKeys = {"vehicleId", "id"},
        foreignKeys = @ForeignKey(entity = Vehicle.class, parentColumns = "id", childColumns = "vehicleId",
                onDelete = ForeignKey.CASCADE),
        indices = @Index(value = {"vehicleId", "date"}))
public class Entry {
    @NonNull public String vehicleId = "";
    @NonNull public String id = "";
    /** RecordType.key 값. */
    @NonNull public String type = "";
    /** YYYY-MM-DD. */
    @NonNull public String date = "";
    /** 누적 주행거리, 항상 km. */
    public double odometer;
    public double liters;
    /** 원 단위 정수. */
    public long cost;
    /** 정비·튜닝 항목 이름. */
    @NonNull public String item = "";
    @NonNull public String fuelType = "premium";
    @NonNull public String category = "기타";
    @NonNull public String severity = "low";
    public boolean resolved;
    /** 메모 또는 본문. */
    @NonNull public String text = "";
    // 장소명·주소는 둘 다 선택 입력입니다. 빈 문자열도 정상 값입니다.
    @NonNull public String place = "";
    @NonNull public String address = "";
    /** 증상 기록이 해결된 정비 기록의 id (없으면 빈 문자열). */
    @NonNull public String maintenanceId = "";
    /** 옛 웹 버전의 좌표·병합 ID 등을 위치 서비스 없이 보존하는 JSON. */
    @NonNull public String extraJson = "{}";

    // ---- 정비 상세 (DB v3) ----
    /** 사용한 부품·제품 이름이나 부품번호 (정비). 엔진오일이면 오일 제품명. */
    @ColumnInfo(defaultValue = "")
    @NonNull public String partInfo = "";
    /** 엔진오일 점도. 예: 0W-30 */
    @ColumnInfo(defaultValue = "")
    @NonNull public String oilViscosity = "";
    /** 엔진오일 인증 규격. 예: BMW LL-04, API SP */
    @ColumnInfo(defaultValue = "")
    @NonNull public String oilSpec = "";
    /** 엔진오일 주입량(L). 0이면 입력 안 함. */
    @ColumnInfo(defaultValue = "0")
    public double oilLiters;

    public RecordType recordType() {
        return RecordType.fromKey(type);
    }

    public boolean is(RecordType recordType) {
        return recordType.key.equals(type);
    }
}
