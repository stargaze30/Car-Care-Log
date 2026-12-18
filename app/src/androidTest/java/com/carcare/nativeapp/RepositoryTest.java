package com.carcare.nativeapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.carcare.nativeapp.data.CarDatabase;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.backup.BackupCodec;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.RecordType;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** 실제 Room(메모리 DB)으로 저장 규칙을 검사합니다. 기기의 실제 기록은 건드리지 않습니다. */
@RunWith(AndroidJUnit4.class)
public class RepositoryTest {
    private CarDatabase db;
    private CarRepository repo;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        db = CarDatabase.inMemory(context);
        repo = new CarRepository(db);
        repo.initialize();
        repo.saveVehicle(vehicle("M340i", 18420), true);
    }

    /** 테스트용 차량. 앱의 첫 실행 등록 화면에서 저장하는 것과 같은 방식. */
    static Vehicle vehicle(String model, double odometer) {
        Vehicle v = new Vehicle();
        v.id = Ids.newId();
        v.name = model;
        v.model = model;
        v.logo = "bmw";
        v.odometer = odometer;
        return v;
    }

    @After
    public void tearDown() {
        db.close();
    }

    private Entry entry(RecordType type) {
        Entry e = new Entry();
        e.id = Ids.newId();
        e.vehicleId = repo.snapshot().vehicle.id;
        e.type = type.key;
        e.date = "2026-10-22";
        if (type.tracksOdometer()) e.odometer = 20000;
        if (type == RecordType.FUEL) e.liters = 40;
        if (type.hasCost()) e.cost = 80000;
        if (type.hasItem()) e.item = "브레이스";
        if (type.requiresText()) e.text = "주소 없는 기록";
        return e;
    }

    @Test
    public void firstRun_hasNoVehicle_untilUserRegistersOne() {
        CarDatabase empty = CarDatabase.inMemory(ApplicationProvider.getApplicationContext());
        try {
            CarRepository fresh = new CarRepository(empty);
            fresh.initialize();
            fresh.initialize(); // 두 번 불러도 문제 없음
            assertFalse(fresh.hasVehicle());

            Vehicle v = vehicle("아반떼", 12000);
            v.modelYear = 2023;
            fresh.saveVehicle(v, true);
            GarageSnapshot g = fresh.snapshot();
            assertTrue(fresh.hasVehicle());
            assertEquals(v.id, g.vehicle.id);
            assertEquals(2023, g.vehicle.modelYear);
            assertEquals(16, g.rules.size()); // 기본 교체 주기
        } finally {
            empty.close();
        }
    }

    @Test
    public void invalidModelYear_isRejected() {
        Vehicle v = vehicle("아반떼", 0);
        v.modelYear = 1800;
        assertThrows(IllegalArgumentException.class, () -> repo.saveVehicle(v, true));
    }

    @Test
    public void locationFields_canBeBlank_filled_thenCleared() {
        for (RecordType type : new RecordType[]{RecordType.FUEL, RecordType.MAINTENANCE, RecordType.TUNING, RecordType.DRIVE_MEMO}) {
            Entry e = entry(type);
            repo.saveEntry(e);
            Entry saved = repo.snapshot().findEntry(e.id);
            assertTrue(type + " blank", saved.place.isEmpty() && saved.address.isEmpty());

            saved.place = "직접 입력 장소";
            saved.address = "서울시 테스트로 1";
            repo.saveEntry(saved);
            assertEquals("서울시 테스트로 1", repo.snapshot().findEntry(e.id).address);

            saved.place = "   ";
            saved.address = "   ";
            repo.saveEntry(saved);
            Entry cleared = repo.snapshot().findEntry(e.id);
            assertTrue(type + " cleared", cleared.place.isEmpty() && cleared.address.isEmpty());
        }
    }

    @Test
    public void savingRecord_raisesVehicleOdometer_butMemoDoesNot() {
        Entry memo = entry(RecordType.DRIVE_MEMO);
        memo.odometer = 999999;
        repo.saveEntry(memo);
        assertEquals(18420, repo.snapshot().vehicle.odometer, 0);

        repo.saveEntry(entry(RecordType.FUEL));
        assertEquals(20000, repo.snapshot().vehicle.odometer, 0);
    }

    @Test
    public void invalidRecord_isNotSaved() {
        Entry fuel = entry(RecordType.FUEL);
        fuel.liters = 0;
        assertThrows(IllegalArgumentException.class, () -> repo.saveEntry(fuel));
        assertTrue(repo.snapshot().entries.isEmpty());
    }

    @Test
    public void lastVehicle_cannotBeRemoved_andRemovingSelectedSwitches() {
        String first = repo.snapshot().vehicle.id;
        assertThrows(IllegalArgumentException.class, () -> repo.removeVehicle(first));

        Vehicle second = vehicle("두 번째", 0);
        repo.saveVehicle(second, true);
        assertEquals(second.id, repo.snapshot().vehicle.id);

        repo.removeVehicle(second.id);
        assertEquals(first, repo.snapshot().vehicle.id);
    }

    @Test
    public void vehicleSpecs_skipEmptyValues_andReplaceWhole() {
        String vehicleId = repo.snapshot().vehicle.id;
        repo.saveSpecs(vehicleId, Arrays.asList(spec("tire_front", "타이어 (앞)", "225/45R18"),
                spec("tire_rear", "타이어 (뒤)", "   "), spec("custom-1", "공기압", "36 psi")));
        List<VehicleSpec> saved = repo.snapshot().specs;
        assertEquals(2, saved.size());
        assertEquals("tire_front", saved.get(0).id);
        assertEquals("custom-1", saved.get(1).id);

        repo.saveSpecs(vehicleId, Collections.singletonList(spec("battery", "배터리", "AGM 80Ah")));
        assertEquals(1, repo.snapshot().specs.size());
        assertThrows(IllegalArgumentException.class,
                () -> repo.saveSpecs(vehicleId, Collections.singletonList(spec("custom-2", " ", "값"))));
    }

    private static VehicleSpec spec(String id, String label, String value) {
        VehicleSpec spec = new VehicleSpec();
        spec.id = id;
        spec.label = label;
        spec.value = value;
        return spec;
    }

    @Test
    public void wholeJsonBackup_roundTrips() throws JSONException {
        Vehicle current = repo.snapshot().vehicle;
        current.modelYear = 2023;
        repo.saveVehicle(current, false);
        repo.saveSpecs(current.id, Collections.singletonList(spec("tire_front", "타이어 (앞)", "225/45R18")));
        for (RecordType type : RecordType.values()) {
            Entry e = entry(type);
            if (type == RecordType.MAINTENANCE) {
                e.item = "엔진오일 및 오일필터";
                e.oilViscosity = "0W-30";
                e.oilLiters = 4.5;
            }
            repo.saveEntry(e);
        }
        String exported = BackupCodec.exportJson(repo);
        List<Entry> before = repo.snapshot().entries;

        BackupCodec.apply(repo, BackupCodec.parse(exported));
        GarageSnapshot after = repo.snapshot();
        assertEquals(2023, after.vehicle.modelYear);
        assertEquals("225/45R18", after.specs.get(0).value);
        assertEquals(before.size(), after.entries.size());
        for (Entry e : before) {
            Entry restored = after.findEntry(e.id);
            assertNotNull(restored);
            assertEquals(e.text, restored.text);
            assertEquals(e.cost, restored.cost);
            assertEquals(e.oilViscosity, restored.oilViscosity);
            assertEquals(e.oilLiters, restored.oilLiters, 0);
        }
    }

    @Test
    public void singleVehicleBackup_isAddedAsNewVehicle() throws JSONException {
        String single = "{\"version\":1,\"settings\":{\"vehicleName\":\"My Car\",\"currentOdometer\":0},"
                + "\"fuelRecords\":[],\"maintenanceRecords\":[],\"notes\":[],"
                + "\"driveMemos\":[{\"id\":\"memo\",\"date\":\"2026-10-22\",\"content\":\"장소 생략\"}]}";
        BackupCodec.ImportPlan plan = BackupCodec.parse(single);
        BackupCodec.apply(repo, plan);

        GarageSnapshot g = repo.snapshot();
        assertEquals(2, g.vehicles.size());
        assertEquals("My Car", g.vehicle.name);
        assertTrue(g.entries.get(0).address.isEmpty());
    }
}
