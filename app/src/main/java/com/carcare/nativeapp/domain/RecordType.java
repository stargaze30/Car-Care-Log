package com.carcare.nativeapp.domain;

/**
 * 기록 종류 목록. 화면에 어떤 입력 칸을 보여줄지도 여기서 정합니다.
 *
 * <p>{@code key}는 DB와 JSON 백업에 그대로 저장되므로 바꾸면 기존 데이터를 못 읽습니다.
 * 새 종류를 추가할 때는 여기에 한 줄을 추가하고 BackupCodec의 JSON 필드 이름을 확인하세요.
 */
public enum RecordType {
    //           DB/JSON key           화면 이름  주행거리  비용   장소
    FUEL(        "fuelRecords",        "주유",    true,   true,  true),
    MAINTENANCE( "maintenanceRecords", "정비",    true,   true,  true),
    TUNING(      "tuningRecords",      "튜닝",    true,   true,  true),
    SYMPTOM(     "notes",              "증상",    true,   false, false),
    DRIVE_MEMO(  "driveMemos",         "메모",    false,  false, true),
    ODOMETER(    "odometerLogs",       "주행거리", true,   false, false);

    /** 홈 화면의 "빠른 기록" 버튼에 나오는 종류. */
    public static final RecordType[] QUICK_ADD = {FUEL, MAINTENANCE, TUNING, DRIVE_MEMO};

    public final String key;
    public final String label;
    private final boolean tracksOdometer;
    private final boolean hasCost;
    private final boolean hasLocation;

    RecordType(String key, String label, boolean tracksOdometer, boolean hasCost, boolean hasLocation) {
        this.key = key;
        this.label = label;
        this.tracksOdometer = tracksOdometer;
        this.hasCost = hasCost;
        this.hasLocation = hasLocation;
    }

    /** 누적 주행거리를 입력받고, 차량의 현재 주행거리 계산에 쓰이는지. */
    public boolean tracksOdometer() { return tracksOdometer; }

    public boolean hasCost() { return hasCost; }

    /** 장소명·주소(둘 다 선택 입력) 칸이 있는지. */
    public boolean hasLocation() { return hasLocation; }

    /** "항목"(예: 엔진오일) 입력이 필수인지. */
    public boolean hasItem() { return this == MAINTENANCE || this == TUNING; }

    /** 본문 내용이 필수인지. 나머지 종류는 메모가 선택 입력입니다. */
    public boolean requiresText() { return this == SYMPTOM || this == DRIVE_MEMO; }

    public boolean hasMemo() { return this != ODOMETER; }

    public static RecordType fromKey(String key) {
        for (RecordType type : values()) {
            if (type.key.equals(key)) return type;
        }
        throw new IllegalArgumentException("알 수 없는 기록 유형입니다.");
    }

    public static boolean isKnown(String key) {
        for (RecordType type : values()) {
            if (type.key.equals(key)) return true;
        }
        return false;
    }

    public static String[] labels() {
        RecordType[] all = values();
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) labels[i] = all[i].label;
        return labels;
    }
}
