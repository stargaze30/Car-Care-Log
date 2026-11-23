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

    public static final Migration[] ALL = {MIGRATION_1_2};
}
