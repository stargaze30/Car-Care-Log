package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class DueCalculatorTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 1);

    private static Rule rule(String item, Double km, Integer months) {
        Rule r = new Rule();
        r.vehicleId = "car";
        r.id = item;
        r.item = item;
        r.intervalKm = km;
        r.intervalMonths = months;
        return r;
    }

    private static DueCalculator.Due single(List<Entry> entries, Rule rule) {
        return DueCalculator.calculate(TestData.vehicle(0), entries, Collections.singletonList(rule), TODAY).get(0);
    }

    @Test
    public void noServiceRecord_isUnknown() {
        DueCalculator.Due due = single(Collections.emptyList(), rule("에어필터", 15000d, null));
        assertEquals(DueCalculator.Status.UNKNOWN, due.status);
        assertNull(due.remainingKm);
    }

    @Test
    public void distanceProgress_ok_soon_overdue() {
        Rule oil = rule(MaintenanceItems.ENGINE_OIL, 10000d, null);
        Entry service = TestData.maintenance("2026-10-01", 10000, "엔진오일", 0);

        DueCalculator.Due ok = single(Arrays.asList(service, TestData.entry(RecordType.ODOMETER, "2026-10-20", 15000)), oil);
        assertEquals(DueCalculator.Status.OK, ok.status);
        assertEquals(5000, ok.remainingKm, 0.001);

        DueCalculator.Due soon = single(Arrays.asList(service, TestData.entry(RecordType.ODOMETER, "2026-10-20", 19500)), oil);
        assertEquals(DueCalculator.Status.SOON, soon.status);

        DueCalculator.Due overdue = single(Arrays.asList(service, TestData.entry(RecordType.ODOMETER, "2026-10-20", 20100)), oil);
        assertEquals(DueCalculator.Status.OVERDUE, overdue.status);
        assertEquals(100, overdue.progress, 0);
    }

    @Test
    public void timeProgress_usesMonthsSinceLastService() {
        Rule wiper = rule("와이퍼", null, 12);
        DueCalculator.Due due = single(
                Collections.singletonList(TestData.maintenance("2025-10-01", 0, "와이퍼", 0)), wiper);
        assertEquals(LocalDate.of(2026, 10, 1), due.dueDate);
        assertEquals(DueCalculator.Status.OVERDUE, due.status);
    }

    @Test
    public void bothBases_reportSeparately_andLeadingIsTheOneFurtherAlong() {
        Rule oil = rule(MaintenanceItems.ENGINE_OIL, 10000d, 6);
        Entry service = TestData.maintenance("2026-08-01", 10000, "엔진오일", 0);

        // 3개월 중 6개월(약 50%) 지났지만 거리는 8,000/10,000km(80%) → 거리 기준이 먼저
        DueCalculator.Due due = single(Arrays.asList(service,
                TestData.entry(RecordType.ODOMETER, "2026-10-20", 18000)), oil);
        assertEquals(2000, due.remainingKm, 0.001);
        assertEquals(LocalDate.of(2027, 2, 1), due.dueDate);
        assertEquals(92, (long) due.daysRemaining); // 2026-11-01 → 2027-02-01
        assertEquals(DueCalculator.Basis.DISTANCE, due.leadingBasis());

        // 거리를 거의 안 탔으면 기간 기준이 먼저
        DueCalculator.Due timeFirst = single(Arrays.asList(service,
                TestData.entry(RecordType.ODOMETER, "2026-10-20", 11000)), oil);
        assertEquals(DueCalculator.Basis.TIME, timeFirst.leadingBasis());

        // 방금 정비해서 둘 다 0%면 비교하지 않음
        DueCalculator.Due justServiced = single(Collections.singletonList(
                TestData.maintenance("2026-11-01", 10000, "엔진오일", 0)), oil);
        assertNull(justServiced.leadingBasis());

        // 기준이 하나뿐이면 비교하지 않음
        DueCalculator.Due distanceOnly = single(Collections.singletonList(service), rule(MaintenanceItems.ENGINE_OIL, 10000d, null));
        assertNull(distanceOnly.leadingBasis());
    }

    @Test
    public void sortsMostUrgentFirst_andSkipsDisabledRules() {
        Rule unknown = rule("배터리", null, 48);
        Rule overdue = rule("와이퍼", null, 12);
        Rule disabled = rule("타이어", 40000d, null);
        disabled.enabled = false;
        List<Entry> entries = Collections.singletonList(TestData.maintenance("2024-01-01", 0, "와이퍼", 0));

        List<DueCalculator.Due> result = DueCalculator.calculate(TestData.vehicle(0), entries,
                Arrays.asList(unknown, disabled, overdue), TODAY);
        assertEquals(2, result.size());
        assertEquals("와이퍼", result.get(0).rule.item);
        assertEquals("배터리", result.get(1).rule.item);
    }
}
