package com.carcare.nativeapp.dev;

import com.carcare.nativeapp.data.CarDao;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.VehicleSpecs;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * ⚠️ 개발·확인용 샘플 데이터. 설정 탭의 "개발용" 카드(디버그 빌드에서만 보임)에서 씁니다.
 * 제출 전에 이 폴더(dev/)와 SettingsFragment의 개발용 카드를 지우면 됩니다.
 *
 * <p>"샘플 아반떼" 차량 하나에 오늘 기준 약 13개월치 주유·정비·튜닝·증상·메모를 만듭니다.
 * 다른 차량은 건드리지 않고, 다시 실행하면 샘플 차량만 지우고 새로 만듭니다.
 */
public final class SampleData {
    private SampleData() {}

    public static final String VEHICLE_ID = "sample-vehicle";
    private static final double START_ODOMETER = 30000;
    private static final double KM_PER_DAY = 40;

    public static void replace(CarRepository repo) {
        CarDao dao = repo.dao();
        repo.runInTransaction(() -> {
            if (dao.vehicle(VEHICLE_ID) != null) dao.deleteVehicle(VEHICLE_ID); // 기록·정비 항목도 함께 삭제됨

            LocalDate today = LocalDate.now();
            LocalDate start = today.minusMonths(13);
            Random random = new Random(7);

            Vehicle v = new Vehicle();
            v.id = VEHICLE_ID;
            v.name = "샘플 아반떼";
            v.model = "아반떼";
            v.logo = "hyundai";
            v.modelYear = 2022;
            v.odometer = START_ODOMETER;
            repo.saveVehicle(v, true); // 기본 정비 항목 16개 + 이 차량 선택
            // 엔진오일은 "1주 전" 알림을 켜 둠 (개발용 카드의 "알림 지금 확인"으로 확인)
            for (Rule rule : dao.rules(VEHICLE_ID)) {
                if (MaintenanceItems.ENGINE_OIL.equals(rule.item)) repo.setReminder(VEHICLE_ID, rule.id, 7);
            }

            // 주유: 10~19일마다, 구간 연비 10~16 km/L
            double previousOdometer = START_ODOMETER;
            for (LocalDate d = start.plusDays(3); d.isBefore(today); d = d.plusDays(10 + random.nextInt(10))) {
                double odometer = odometerOn(start, d);
                double efficiency = 10 + random.nextDouble() * 6;
                Entry fuel = entry(RecordType.FUEL, d, odometer);
                fuel.liters = Math.round((odometer - previousOdometer) / efficiency * 10) / 10.0;
                if (fuel.liters < 5) fuel.liters = 30;
                fuel.cost = Math.round(fuel.liters * (1650 + random.nextInt(130)));
                fuel.fuelType = "regular";
                if (random.nextInt(3) == 0) fuel.place = "SK 강남주유소";
                repo.saveEntry(fuel);
                previousOdometer = odometer;
            }

            // 정비: 관리 탭에서 여러 상태(관리 중·임박·지남)가 보이도록 날짜를 골랐습니다.
            Entry oldOil = maintenance(repo, start, today.minusDays(350), MaintenanceItems.ENGINE_OIL, 105000, "블루핸즈 강남점", "서울 강남구 테헤란로 1");
            oil(repo, oldOil, "현대 엑스티어 울트라 프로텍션", "5W-30", "API SP", 4.2);
            Entry lastOil = maintenance(repo, start, today.minusDays(170), MaintenanceItems.ENGINE_OIL, 120000, "블루핸즈 강남점", "서울 강남구 테헤란로 1");
            oil(repo, lastOil, "쉘 힐릭스 울트라", "0W-30", "API SP, ACEA C2", 4.2);
            maintenance(repo, start, today.minusDays(400), "에어컨필터", 25000, "", "");
            maintenance(repo, start, today.minusDays(230), "타이어 위치교환", 30000, "타이어뱅크 역삼점", "");
            maintenance(repo, start, today.minusDays(200), "와이퍼", 35000, "", "");
            Entry pads = maintenance(repo, start, today.minusDays(90), "브레이크패드", 260000, "블루핸즈 강남점", "");
            pads.partInfo = "현대모비스 58101-AAA00";
            repo.saveEntry(pads);
            maintenance(repo, start, today.minusDays(320), "브레이크패드", 210000, "동네 카센터", "");
            maintenance(repo, start, today.minusDays(300), "배터리", 140000, "", "");

            Entry wheel = entry(RecordType.TUNING, today.minusDays(140), odometerOn(start, today.minusDays(140)));
            wheel.item = "휠 교체";
            wheel.cost = 180000;
            repo.saveEntry(wheel);
            Entry tint = entry(RecordType.TUNING, today.minusDays(370), odometerOn(start, today.minusDays(370)));
            tint.item = "썬팅";
            tint.cost = 250000;
            repo.saveEntry(tint);

            Entry noise = entry(RecordType.SYMPTOM, today.minusDays(3), odometerOn(start, today.minusDays(3)));
            noise.category = "소음";
            noise.severity = "medium";
            noise.text = "저속에서 브레이크 밟을 때 끼익 소리";
            repo.saveEntry(noise);
            Entry vibration = entry(RecordType.SYMPTOM, today.minusDays(60), odometerOn(start, today.minusDays(60)));
            vibration.category = "진동";
            vibration.severity = "low";
            vibration.resolved = true;
            vibration.text = "고속에서 핸들 떨림 → 휠 밸런스 후 해결";
            repo.saveEntry(vibration);

            Entry drive = entry(RecordType.DRIVE_MEMO, today.minusDays(2), 0);
            drive.place = "양평 드라이브";
            drive.text = "단풍 구경, 국도 연비 좋았음";
            repo.saveEntry(drive);
            Entry trip = entry(RecordType.DRIVE_MEMO, today.minusDays(95), 0);
            trip.place = "강릉 여행";
            trip.text = "왕복 470km, 고속도로 위주";
            repo.saveEntry(trip);

            repo.saveEntry(entry(RecordType.ODOMETER, today.minusDays(1), odometerOn(start, today.minusDays(1))));

            // 내 차 정보
            List<VehicleSpec> specs = new ArrayList<>();
            specs.add(spec("tire_front", "225/45R17"));
            specs.add(spec("tire_rear", "225/45R17"));
            specs.add(spec("tire_name", "한국타이어 벤투스 S1 evo3"));
            specs.add(spec("wiper_driver", "650mm (26인치)"));
            specs.add(spec("wiper_passenger", "400mm (16인치)"));
            specs.add(spec("battery", "AGM 60Ah"));
            specs.add(spec("cabin_filter", "97133-L1000"));
            specs.add(spec(VehicleSpecs.CUSTOM_PREFIX + "tpms", "적정 공기압", "앞뒤 36 psi"));
            repo.saveSpecs(VEHICLE_ID, specs);

            // 사용자가 추가한 정비 항목 예시 (주기 없이 이름만)
            Rule washer = new Rule();
            washer.vehicleId = VEHICLE_ID;
            washer.id = Ids.newId();
            washer.item = "워셔액";
            washer.orderIndex = 16;
            repo.saveRule(washer);
        });
    }

    private static Entry maintenance(CarRepository repo, LocalDate start, LocalDate date, String item, long cost,
                                     String place, String address) {
        Entry e = entry(RecordType.MAINTENANCE, date, odometerOn(start, date));
        e.item = item;
        e.cost = cost;
        e.place = place;
        e.address = address;
        repo.saveEntry(e);
        return e;
    }

    private static void oil(CarRepository repo, Entry e, String product, String viscosity, String spec, double liters) {
        e.partInfo = product;
        e.oilViscosity = viscosity;
        e.oilSpec = spec;
        e.oilLiters = liters;
        repo.saveEntry(e);
    }

    private static VehicleSpec spec(String presetKey, String value) {
        return spec(presetKey, VehicleSpecs.preset(presetKey).fullLabel(), value);
    }

    private static VehicleSpec spec(String id, String label, String value) {
        VehicleSpec spec = new VehicleSpec();
        spec.id = id;
        spec.label = label;
        spec.value = value;
        return spec;
    }

    /** 하루 평균 40km를 탄다고 가정한 그날의 누적 주행거리. */
    private static double odometerOn(LocalDate start, LocalDate date) {
        return START_ODOMETER + KM_PER_DAY * ChronoUnit.DAYS.between(start, date);
    }

    private static Entry entry(RecordType type, LocalDate date, double odometer) {
        Entry e = new Entry();
        e.id = Ids.newId();
        e.vehicleId = VEHICLE_ID;
        e.type = type.key;
        e.date = date.toString();
        e.odometer = odometer;
        return e;
    }
}
