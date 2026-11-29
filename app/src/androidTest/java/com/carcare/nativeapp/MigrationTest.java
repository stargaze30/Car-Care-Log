package com.carcare.nativeapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.database.Cursor;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.carcare.nativeapp.data.CarDatabase;
import com.carcare.nativeapp.data.Migrations;
import java.io.IOException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * 옛 버전 DB에 기록을 넣고 최신 버전으로 올려도 기록이 그대로인지 검사합니다.
 * DB 버전을 올릴 때마다 여기에 검사를 하나씩 추가하세요.
 */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {
    private static final String TEST_DB = "migration-test";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), CarDatabase.class);

    @Test
    public void v1ToLatest_keepsVehiclesAndRecords_andAddsEmptyNewColumns() throws IOException {
        try (SupportSQLiteDatabase v1 = helper.createDatabase(TEST_DB, 1)) {
            v1.execSQL("INSERT INTO vehicles (id, name, model, logo, odometer, registrationDate, unit, theme) "
                    + "VALUES ('car', 'M340i', 'BMW M340i', 'bmw', 18420, '', 'km', 'system')");
            v1.execSQL("INSERT INTO entries (vehicleId, id, type, date, odometer, liters, cost, item, fuelType, "
                    + "category, severity, resolved, text, place, address, maintenanceId, extraJson) VALUES "
                    + "('car', 'e1', 'fuelRecords', '2026-10-22', 18420, 40, 80000, '', 'premium', '기타', 'low', 0, "
                    + "'', '', '', '', '{}')");
            v1.execSQL("INSERT INTO preferences (id, currentVehicleId, unit, theme) VALUES (1, 'car', 'km', 'system')");
        }

        // 1 → … → 6 순서로 올리고, Room이 기대하는 최신 구조와 정확히 같은지까지 검사
        try (SupportSQLiteDatabase v2 = helper.runMigrationsAndValidate(TEST_DB, 6, true, Migrations.ALL)) {
            try (Cursor c = v2.query("SELECT name, logo, modelYear FROM vehicles WHERE id = 'car'")) {
                assertTrue(c.moveToFirst());
                assertEquals("M340i", c.getString(0));
                assertEquals("bmw", c.getString(1));
                assertEquals(0, c.getInt(2));
            }
            try (Cursor c = v2.query("SELECT cost, partInfo, oilLiters FROM entries WHERE id = 'e1'")) {
                assertTrue(c.moveToFirst());
                assertEquals(80000, c.getLong(0));
                assertEquals("", c.getString(1));
                assertEquals(0, c.getDouble(2), 0);
            }
            try (Cursor c = v2.query("SELECT COUNT(*) FROM vehicle_specs")) {
                assertTrue(c.moveToFirst());
                assertEquals(0, c.getInt(0));
            }
        }
    }

    @Test
    public void v2ToV3_keepsModelYear_andSpecsTableWorks() throws IOException {
        try (SupportSQLiteDatabase v2 = helper.createDatabase(TEST_DB + "-2", 2)) {
            v2.execSQL("INSERT INTO vehicles (id, name, model, logo, modelYear, odometer, registrationDate, unit, theme) "
                    + "VALUES ('car', '아반떼', '아반떼', 'hyundai', 2022, 30000, '', 'km', 'system')");
        }
        try (SupportSQLiteDatabase v3 = helper.runMigrationsAndValidate(TEST_DB + "-2", 3, true, Migrations.ALL)) {
            v3.execSQL("INSERT INTO vehicle_specs (vehicleId, id, label, value, orderIndex) "
                    + "VALUES ('car', 'tire_front', '타이어 (앞)', '225/45R18', 0)");
            try (Cursor c = v3.query("SELECT modelYear FROM vehicles WHERE id = 'car'")) {
                assertTrue(c.moveToFirst());
                assertEquals(2022, c.getInt(0));
            }
        }
    }

    @Test
    public void v3ToV4_rulesGetReminderOff_andOdometerReminderOn() throws IOException {
        try (SupportSQLiteDatabase v3 = helper.createDatabase(TEST_DB + "-3", 3)) {
            v3.execSQL("INSERT INTO vehicles (id, name, model, logo, modelYear, odometer, registrationDate, unit, theme) "
                    + "VALUES ('car', '아반떼', '아반떼', 'hyundai', 2022, 30000, '', 'km', 'system')");
            v3.execSQL("INSERT INTO rules (vehicleId, id, item, intervalKm, intervalMonths, enabled, orderIndex) "
                    + "VALUES ('car', 'r1', '엔진오일 및 오일필터', 8000, 6, 1, 0)");
            v3.execSQL("INSERT INTO preferences (id, currentVehicleId, unit, theme) VALUES (1, 'car', 'km', 'system')");
        }
        try (SupportSQLiteDatabase v4 = helper.runMigrationsAndValidate(TEST_DB + "-3", 4, true, Migrations.ALL)) {
            try (Cursor c = v4.query("SELECT intervalKm, remindDays, remindedKey FROM rules WHERE id = 'r1'")) {
                assertTrue(c.moveToFirst());
                assertEquals(8000, c.getDouble(0), 0);
                assertEquals(-1, c.getInt(1)); // 기존 항목은 알림 꺼짐
                assertEquals("", c.getString(2));
            }
            try (Cursor c = v4.query("SELECT odometerReminder, odometerPromptedOn FROM preferences WHERE id = 1")) {
                assertTrue(c.moveToFirst());
                assertEquals(1, c.getInt(0));
                assertEquals("", c.getString(1));
            }
        }
    }

    @Test
    public void v4ToV5_reminderTimeDefaultsTo9am() throws IOException {
        try (SupportSQLiteDatabase v4 = helper.createDatabase(TEST_DB + "-4", 4)) {
            v4.execSQL("INSERT INTO preferences (id, currentVehicleId, unit, theme, odometerReminder, odometerPromptedOn) "
                    + "VALUES (1, 'car', 'km', 'system', 0, '2026-11-01')");
        }
        try (SupportSQLiteDatabase v5 = helper.runMigrationsAndValidate(TEST_DB + "-4", 5, true, Migrations.ALL)) {
            try (Cursor c = v5.query("SELECT reminderTime, odometerReminder FROM preferences WHERE id = 1")) {
                assertTrue(c.moveToFirst());
                assertEquals("09:00", c.getString(0));
                assertEquals(0, c.getInt(1)); // 기존 설정 유지
            }
        }
    }

    @Test
    public void v5ToV6_attachmentsTableWorks_andDeletesWithRecord() throws IOException {
        try (SupportSQLiteDatabase v5 = helper.createDatabase(TEST_DB + "-5", 5)) {
            v5.execSQL("INSERT INTO vehicles (id, name, model, logo, modelYear, odometer, registrationDate, unit, theme) "
                    + "VALUES ('car', '아반떼', '아반떼', 'hyundai', 2022, 30000, '', 'km', 'system')");
            v5.execSQL("INSERT INTO entries (vehicleId, id, type, date, odometer, liters, cost, item, fuelType, "
                    + "category, severity, resolved, text, place, address, maintenanceId, extraJson) VALUES "
                    + "('car', 's1', 'notes', '2026-11-22', 31000, 0, 0, '', 'regular', '소음', 'medium', 0, "
                    + "'끼익', '', '', '', '{}')");
        }
        try (SupportSQLiteDatabase v6 = helper.runMigrationsAndValidate(TEST_DB + "-5", 6, true, Migrations.ALL)) {
            v6.execSQL("PRAGMA foreign_keys = ON");
            v6.execSQL("INSERT INTO attachments (vehicleId, id, entryId, kind, fileName, orderIndex) "
                    + "VALUES ('car', 'a1', 's1', 'photo', 'a1.jpg', 0)");
            try (Cursor c = v6.query("SELECT durationMs FROM attachments WHERE id = 'a1'")) {
                assertTrue(c.moveToFirst());
                assertEquals(0, c.getLong(0));
            }
            v6.execSQL("DELETE FROM entries WHERE id = 's1'");
            try (Cursor c = v6.query("SELECT COUNT(*) FROM attachments")) {
                assertTrue(c.moveToFirst());
                assertEquals(0, c.getInt(0)); // 기록을 지우면 첨부도 함께
            }
        }
    }
}
