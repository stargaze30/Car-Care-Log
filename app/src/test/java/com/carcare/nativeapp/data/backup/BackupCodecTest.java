package com.carcare.nativeapp.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.RecordType;
import java.util.Collections;
import org.json.JSONException;
import org.junit.Test;

/** JSON 읽기만 검사합니다. DB 반영(apply)은 기기 테스트 RepositoryTest에서 확인합니다. */
public class BackupCodecTest {

    @Test
    public void singleVehicleBackup_withoutAddress_becomesNewVehicle() throws JSONException {
        String single = "{\"version\":1,\"settings\":{\"vehicleName\":\"My Car\",\"vehicleModel\":\"\",\"currentOdometer\":0},"
                + "\"fuelRecords\":[],\"maintenanceRecords\":[],\"notes\":[],"
                + "\"driveMemos\":[{\"id\":\"memo\",\"date\":\"2026-10-22\",\"content\":\"장소 생략\"}]}";
        BackupCodec.ImportPlan plan = BackupCodec.parse(single);

        assertFalse(plan.replacesAllVehicles);
        BackupCodec.VehicleData data = plan.vehicles.get(0);
        assertEquals("My Car", data.vehicle.name);
        assertEquals(1, data.entries.size());
        assertTrue(data.entries.get(0).address.isEmpty());
        assertEquals(16, data.rules.size()); // 교체 주기가 없으면 기본값
    }

    @Test
    public void engineOilAndFilterOnSameVisit_areMergedIntoOne() throws JSONException {
        String json = "{\"version\":1,\"settings\":{\"vehicleName\":\"A\",\"currentOdometer\":0},"
                + "\"fuelRecords\":[],\"notes\":[],\"maintenanceRecords\":["
                + "{\"id\":\"m1\",\"date\":\"2026-01-01\",\"odometer\":5000,\"item\":\"엔진오일\",\"cost\":100000},"
                + "{\"id\":\"m2\",\"date\":\"2026-01-01\",\"odometer\":5000,\"item\":\"오일필터\",\"cost\":20000}]}";
        BackupCodec.VehicleData data = BackupCodec.parse(json).vehicles.get(0);

        assertEquals(1, data.entries.size());
        Entry merged = data.entries.get(0);
        assertEquals(MaintenanceItems.ENGINE_OIL, merged.item);
        assertEquals(120000, merged.cost);
        assertTrue(merged.extraJson.contains("mergedRecordIds"));
        assertEquals(5000, data.vehicle.odometer, 0);
    }

    @Test
    public void modelYearAndBrand_areRead_unknownBrandBecomesOther() throws JSONException {
        String json = "{\"version\":1,\"settings\":{\"vehicleName\":\"A\",\"currentOdometer\":0,"
                + "\"selectedLogo\":\"genesis\",\"vehicleModelYear\":2022},"
                + "\"fuelRecords\":[],\"maintenanceRecords\":[],\"notes\":[]}";
        BackupCodec.VehicleData data = BackupCodec.parse(json).vehicles.get(0);
        assertEquals("genesis", data.vehicle.logo);
        assertEquals(2022, data.vehicle.modelYear);

        String unknown = json.replace("genesis", "spaceship").replace(",\"vehicleModelYear\":2022", "");
        BackupCodec.VehicleData other = BackupCodec.parse(unknown).vehicles.get(0);
        assertEquals("other", other.vehicle.logo);
        assertEquals(0, other.vehicle.modelYear);

        assertThrows(IllegalArgumentException.class,
                () -> BackupCodec.parse(json.replace("2022", "1800")));
    }

    @Test
    public void oilDetailsAndVehicleSpecs_areRead() throws JSONException {
        String json = "{\"version\":1,\"settings\":{\"vehicleName\":\"A\",\"currentOdometer\":0,"
                + "\"vehicleSpecs\":[{\"id\":\"tire_front\",\"label\":\"타이어 (앞)\",\"value\":\"225/45R18\",\"orderIndex\":0}]},"
                + "\"fuelRecords\":[],\"notes\":[],\"maintenanceRecords\":["
                + "{\"id\":\"m1\",\"date\":\"2026-01-01\",\"odometer\":5000,\"item\":\"엔진오일 및 오일필터\",\"cost\":100000,"
                + "\"partInfo\":\"쉘 힐릭스\",\"oilViscosity\":\"0W-30\",\"oilSpec\":\"API SP\",\"oilLiters\":4.5}]}";
        BackupCodec.VehicleData data = BackupCodec.parse(json).vehicles.get(0);
        Entry oil = data.entries.get(0);
        assertEquals("쉘 힐릭스", oil.partInfo);
        assertEquals("0W-30", oil.oilViscosity);
        assertEquals(4.5, oil.oilLiters, 0);
        assertEquals(1, data.specs.size());
        assertEquals("225/45R18", data.specs.get(0).value);
    }

    @Test
    public void invalidBackups_areRejected() {
        assertThrows(JSONException.class, () -> BackupCodec.parse("{\"schemaVersion\":2,\"vehicles\":[]}"));
        assertThrows(JSONException.class, () -> BackupCodec.parse("{\"schemaVersion\":3,\"vehicles\":[]}"));
        assertThrows(JSONException.class, () -> BackupCodec.parse("not json"));
    }

    @Test
    public void csv_escapesFormulasAndQuotes() {
        Entry e = new Entry();
        e.type = RecordType.DRIVE_MEMO.key;
        e.date = "2026-10-22";
        e.text = "=SUM(A1) \"인용\"";
        String csv = BackupCodec.csv(Collections.singletonList(e));
        assertTrue(csv.contains("\"'=SUM(A1) \"\"인용\"\"\""));
    }
}
