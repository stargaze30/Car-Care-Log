package com.carcare.nativeapp.data;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * DB 버전 업그레이드 모음. 기존 사용자의 기록을 지우지 않고 새 구조로 옮깁니다.
 *
 * <p>새 버전을 추가하는 법 (예: v2 → v3):
 * <ol>
 *   <li>entity에 필드 추가. 숫자/문자 필드는 {@code @ColumnInfo(defaultValue = "...")}로 기본값을 지정하세요.</li>
 *   <li>CarDatabase의 version을 3으로.</li>
 *   <li>아래에 MIGRATION_2_3을 만들고 ALL 배열에 추가.</li>
 *   <li>빌드 후 생긴 app/schemas/.../3.json의 createSql과 비교해 SQL이 맞는지 확인.</li>
 *   <li>androidTest의 MigrationTest에 2 → 3 검사를 추가.</li>
 * </ol>
 */
public final class Migrations {
    private Migrations() {}

    /** v1 → v2: 차량 연식(modelYear) 추가. 기존 차량은 0(입력 안 함). */
    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE vehicles ADD COLUMN modelYear INTEGER NOT NULL DEFAULT 0");
        }
    };

    /**
     * v2 → v3: 정비 상세(부품·엔진오일 규격) 열과 "내 차 정보" 표 추가.
     * 표를 만드는 SQL은 app/schemas/.../3.json의 createSql을 그대로 옮겼습니다.
     */
    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE entries ADD COLUMN partInfo TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE entries ADD COLUMN oilViscosity TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE entries ADD COLUMN oilSpec TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE entries ADD COLUMN oilLiters REAL NOT NULL DEFAULT 0");
            db.execSQL("CREATE TABLE IF NOT EXISTS `vehicle_specs` (`vehicleId` TEXT NOT NULL, `id` TEXT NOT NULL, "
                    + "`label` TEXT NOT NULL, `value` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, "
                    + "PRIMARY KEY(`vehicleId`, `id`), FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) "
                    + "ON UPDATE NO ACTION ON DELETE CASCADE )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_vehicle_specs_vehicleId` ON `vehicle_specs` (`vehicleId`)");
        }
    };

    /** v3 → v4: 다음 교체 알림(rules.remindDays·remindedKey)과 주행거리 알림 설정(preferences) 추가. */
    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE rules ADD COLUMN remindDays INTEGER NOT NULL DEFAULT -1");
            db.execSQL("ALTER TABLE rules ADD COLUMN remindedKey TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE preferences ADD COLUMN odometerReminder INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE preferences ADD COLUMN odometerPromptedOn TEXT NOT NULL DEFAULT ''");
        }
    };

    /** v4 → v5: 알림 시각(preferences.reminderTime). 기존 사용자는 오전 9시. */
    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE preferences ADD COLUMN reminderTime TEXT NOT NULL DEFAULT '09:00'");
        }
    };

    /** v5 → v6: 기록에 붙이는 사진·녹음(attachments 표). SQL은 app/schemas/.../6.json의 createSql. */
    static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `attachments` (`vehicleId` TEXT NOT NULL, `id` TEXT NOT NULL, "
                    + "`entryId` TEXT NOT NULL, `kind` TEXT NOT NULL, `fileName` TEXT NOT NULL, "
                    + "`durationMs` INTEGER NOT NULL DEFAULT 0, `orderIndex` INTEGER NOT NULL, "
                    + "PRIMARY KEY(`vehicleId`, `id`), FOREIGN KEY(`vehicleId`, `entryId`) "
                    + "REFERENCES `entries`(`vehicleId`, `id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_vehicleId_entryId` "
                    + "ON `attachments` (`vehicleId`, `entryId`)");
        }
    };

    public static final Migration[] ALL = {MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6};
}
