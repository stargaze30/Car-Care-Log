package com.carcare.nativeapp.data;

import androidx.room.migration.Migration;

/**
 * DB 버전 업그레이드 모음. 기존 사용자의 기록을 지우지 않고 새 구조로 옮깁니다.
 *
 * <p>예) Entry에 엔진오일 규격 필드를 추가하고 CarDatabase version을 2로 올렸다면:
 * <pre>
 * static final Migration MIGRATION_1_2 = new Migration(1, 2) {
 *     &#64;Override public void migrate(SupportSQLiteDatabase db) {
 *         db.execSQL("ALTER TABLE entries ADD COLUMN oilSpec TEXT NOT NULL DEFAULT ''");
 *     }
 * };
 * public static final Migration[] ALL = {MIGRATION_1_2};
 * </pre>
 * 새 테이블은 app/schemas/ 의 새 JSON에 있는 createSql을 그대로 복사해 쓰면 됩니다.
 */
public final class Migrations {
    private Migrations() {}

    public static final Migration[] ALL = {};
}
