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
    public void v1ToV2_keepsVehiclesAndRecords_andAddsEmptyModelYear() throws IOException {
        try (SupportSQLiteDatabase v1 = helper.createDatabase(TEST_DB, 1)) {
            v1.execSQL("INSERT INTO vehicles (id, name, model, logo, odometer, registrationDate, unit, theme) "
                    + "VALUES ('car', 'M340i', 'BMW M340i', 'bmw', 18420, '', 'km', 'system')");
            v1.execSQL("INSERT INTO entries (vehicleId, id, type, date, odometer, liters, cost, item, fuelType, "
                    + "category, severity, resolved, text, place, address, maintenanceId, extraJson) VALUES "
                    + "('car', 'e1', 'fuelRecords', '2026-10-22', 18420, 40, 80000, '', 'premium', '기타', 'low', 0, "
                    + "'', '', '', '', '{}')");
            v1.execSQL("INSERT INTO preferences (id, currentVehicleId, unit, theme) VALUES (1, 'car', 'km', 'system')");
        }

        // validateDroppedTables = true: Room이 기대하는 v2 구조와 정확히 같은지까지 검사
        try (SupportSQLiteDatabase v2 = helper.runMigrationsAndValidate(TEST_DB, 2, true, Migrations.ALL)) {
            try (Cursor c = v2.query("SELECT name, logo, modelYear FROM vehicles WHERE id = 'car'")) {
                assertTrue(c.moveToFirst());
                assertEquals("M340i", c.getString(0));
                assertEquals("bmw", c.getString(1));
                assertEquals(0, c.getInt(2));
            }
            try (Cursor c = v2.query("SELECT cost FROM entries WHERE id = 'e1'")) {
                assertTrue(c.moveToFirst());
                assertEquals(80000, c.getLong(0));
            }
        }
    }
}
