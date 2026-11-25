package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.entity.Entry;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class CostComparisonTest {

    private final Entry first = TestData.maintenance("2025-06-01", 10000, "엔진오일", 100000);
    private final Entry second = TestData.maintenance("2025-12-01", 18000, "엔진오일 및 오일필터", 120000);
    private final Entry wiper = TestData.maintenance("2026-01-01", 20000, "와이퍼", 30000);
    private final List<Entry> entries = Arrays.asList(first, second, wiper);

    @Test
    public void comparesWithMostRecentEarlierServiceOfSameItem() {
        CostComparison.Result r = CostComparison.compare(entries, MaintenanceItems.ENGINE_OIL, "2026-06-01", 26000, "", 132000);
        assertEquals(second.id, r.previous.id);
        assertEquals(10, r.percent); // 120,000 → 132,000

        CostComparison.Result cheaper = CostComparison.compare(entries, "엔진오일", "2026-06-01", 26000, "", 90000);
        assertEquals(-25, cheaper.percent);
    }

    @Test
    public void savedRecord_isComparedWithTheOneBeforeIt_notItself() {
        CostComparison.Result r = CostComparison.forEntry(entries, second);
        assertEquals(first.id, r.previous.id);
        assertEquals(20, r.percent);
        assertNull(CostComparison.forEntry(entries, first)); // 첫 기록은 비교 대상 없음
    }

    @Test
    public void noComparison_whenNoHistoryOrZeroCost() {
        assertNull(CostComparison.compare(entries, "배터리", "2026-06-01", 26000, "", 150000));
        assertNull(CostComparison.compare(entries, "와이퍼", "2026-06-01", 26000, "", 0));
    }

    @Test
    public void latestOilChange_andSummary() {
        Entry plain = TestData.maintenance("2026-03-01", 22000, "엔진오일", 110000); // 오일 정보 없음 → 건너뜀
        second.oilViscosity = "0W-30";
        second.oilSpec = "API SP";
        second.oilLiters = 4.5;
        Entry latest = VehicleSpecs.latestOilChange(Arrays.asList(first, second, plain, wiper));
        assertEquals(second.id, latest.id);
        assertEquals("0W-30 · API SP · 4.5 L", VehicleSpecs.oilSummary(latest));
    }

    @Test
    public void oilLiters_isValidated() {
        Entry e = TestData.maintenance("2026-03-01", 22000, "엔진오일", 110000);
        e.oilLiters = 99;
        assertThrows(IllegalArgumentException.class, () -> Validation.entry(e));
    }
}
