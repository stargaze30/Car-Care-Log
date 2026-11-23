package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.entity.Entry;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class VehicleStatsTest {

    @Test
    public void currentOdometer_ignoresDriveMemos() {
        Entry memo = TestData.entry(RecordType.DRIVE_MEMO, "2026-10-01", 99999);
        Entry fuel = TestData.fuel("2026-10-01", 12000, 40, 0);
        assertEquals(12000, VehicleStats.currentOdometer(TestData.vehicle(10000), Arrays.asList(memo, fuel)), 0);
    }

    @Test
    public void averageEfficiency_isMeanOfConsecutiveFuelSegments() {
        assertNull(VehicleStats.averageEfficiency(Collections.singletonList(TestData.fuel("2026-10-01", 1000, 40, 0))));
        List<Entry> fuel = Arrays.asList(
                TestData.fuel("2026-10-01", 1000, 40, 0),
                TestData.fuel("2026-10-10", 1400, 40, 0),  // 400km / 40L = 10
                TestData.fuel("2026-10-20", 2000, 50, 0)); // 600km / 50L = 12
        assertEquals(11, VehicleStats.averageEfficiency(fuel), 0.0001);
    }

    @Test
    public void efficiencyTrend_onePointPerFuelSegment_averageMatches() {
        List<Entry> fuel = Arrays.asList(
                TestData.fuel("2026-10-20", 2000, 50, 0),
                TestData.fuel("2026-10-01", 1000, 40, 0),
                TestData.fuel("2026-10-10", 1400, 40, 0));
        List<VehicleStats.EfficiencyPoint> trend = VehicleStats.efficiencyTrend(fuel);
        assertEquals(2, trend.size());
        assertEquals("2026-10-10", trend.get(0).date);
        assertEquals(10, trend.get(0).kmPerLiter, 0.0001);
        assertEquals(12, trend.get(1).kmPerLiter, 0.0001);
        assertEquals(11, VehicleStats.averageEfficiency(fuel), 0.0001);
    }

    @Test
    public void monthRange_fillsGapsUpToThisMonth_andCapsLength() {
        java.time.YearMonth now = java.time.YearMonth.of(2026, 11);
        List<java.time.YearMonth> range = VehicleStats.monthRange(
                new java.util.HashSet<>(Arrays.asList("2026-08", "2026-10")), now, 12);
        assertEquals(Arrays.asList(java.time.YearMonth.of(2026, 8), java.time.YearMonth.of(2026, 9),
                java.time.YearMonth.of(2026, 10), now), range);

        List<java.time.YearMonth> capped = VehicleStats.monthRange(
                new java.util.HashSet<>(Collections.singletonList("2020-01")), now, 12);
        assertEquals(12, capped.size());
        assertEquals(java.time.YearMonth.of(2025, 12), capped.get(0));

        assertEquals(0, VehicleStats.monthRange(new java.util.HashSet<>(), now, 12).size());
    }

    @Test
    public void summarize_groupsByMonthAndItem() {
        List<Entry> entries = Arrays.asList(
                TestData.fuel("2026-09-05", 1000, 40, 70000),
                TestData.fuel("2026-10-05", 2000, 40, 80000),
                TestData.maintenance("2026-10-06", 2000, "엔진오일", 150000),
                TestData.maintenance("2026-10-07", 2000, "와이퍼", 30000));
        VehicleStats.Summary s = VehicleStats.summarize(TestData.vehicle(0), entries);

        assertEquals(330000, s.totalCost());
        assertEquals(150000, s.fuelCost);
        assertEquals(2, s.months.size());
        assertEquals(260000, s.months.get("2026-10").total());
        assertEquals(MaintenanceItems.ENGINE_OIL, s.maintenanceByItem.get(0).getKey());
        assertEquals(1000, s.distanceSinceFirstFuelKm, 0);
        assertEquals(330, s.upkeepCostPerKm(), 0.001); // (주유 150,000 + 정비 180,000) ÷ 1,000km
        assertEquals(260000, VehicleStats.upkeepCostInMonth(entries, "2026-10"));
    }

    @Test
    public void summarize_byYear_onlyCountsThatYear() {
        List<Entry> entries = Arrays.asList(
                TestData.fuel("2025-12-20", 1000, 40, 70000),
                TestData.fuel("2026-01-05", 1500, 40, 80000),
                TestData.maintenance("2026-03-06", 1800, "와이퍼", 30000),
                TestData.fuel("2026-04-05", 2000, 40, 90000));
        VehicleStats.Summary y2026 = VehicleStats.summarize(TestData.vehicle(5000), entries, "2026");
        assertEquals(200000, y2026.totalCost());
        assertEquals(500, y2026.distanceSinceFirstFuelKm, 0); // 그해 첫 주유 1,500 → 그해 마지막 기록 2,000
        assertEquals(12.5, y2026.averageEfficiency, 0.0001);  // 그해 안의 구간만: 500km / 40L

        VehicleStats.Summary all = VehicleStats.summarize(TestData.vehicle(5000), entries, null);
        assertEquals(270000, all.totalCost());
        assertEquals(4000, all.distanceSinceFirstFuelKm, 0); // 전체는 차량 현재 주행거리까지

        assertEquals(Arrays.asList("2026", "2025"), VehicleStats.yearsWithRecords(entries));
    }

    @Test
    public void normalize_groupsEngineOilSpellings() {
        assertEquals(MaintenanceItems.ENGINE_OIL, MaintenanceItems.normalize("엔진오일 교체"));
        assertEquals(MaintenanceItems.ENGINE_OIL, MaintenanceItems.normalize("오일필터"));
        assertEquals(MaintenanceItems.ENGINE_OIL, MaintenanceItems.normalize("엔진오일+오일필터"));
        assertEquals("브레이크 패드", MaintenanceItems.normalize("  브레이크   패드 "));
        assertEquals(16, MaintenanceItems.defaultRules("car").size());
    }
}
