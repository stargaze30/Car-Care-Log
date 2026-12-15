package com.carcare.nativeapp.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.domain.RecordType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class WidgetSummaryTest {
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

    private static GarageSnapshot garage(List<Entry> entries, Rule... rules) {
        GarageSnapshot g = new GarageSnapshot();
        g.prefs = new Preferences();
        g.vehicle = TestData.vehicle(0);
        g.vehicle.name = "아반떼";
        g.vehicles = Collections.singletonList(g.vehicle);
        g.entries = new ArrayList<>(entries);
        g.entries.sort((a, b) -> b.date.compareTo(a.date)); // 앱과 같이 최신순
        g.rules = Arrays.asList(rules);
        g.specs = Collections.emptyList();
        return g;
    }

    @Test
    public void header_showsVehicleAndOdometer() {
        WidgetSummary s = WidgetSummary.of(garage(Collections.singletonList(
                TestData.entry(RecordType.ODOMETER, "2026-10-20", 46150))), TODAY);
        assertEquals("아반떼", s.vehicleName);
        assertEquals("46,150 km", s.odometer);
        assertTrue(s.rows.isEmpty());
        assertEquals("교체 주기를 정해 두면 여기에 보여요.", s.emptyText);
    }

    @Test
    public void rows_urgentFirst_andAtMostTwo() {
        List<Entry> entries = Arrays.asList(
                TestData.maintenance("2026-10-01", 10000, "엔진오일", 0),
                TestData.maintenance("2026-10-01", 10000, "와이퍼", 0),
                TestData.maintenance("2026-10-01", 10000, "에어컨 필터", 0),
                TestData.entry(RecordType.ODOMETER, "2026-10-20", 20300));
        WidgetSummary s = WidgetSummary.of(garage(entries,
                rule("와이퍼", null, 12),
                rule("에어컨 필터", null, 6),
                rule("엔진오일", 10000d, null)), TODAY);

        assertEquals(WidgetSummary.DUE_ROWS, s.rows.size());
        assertEquals("엔진오일", s.rows.get(0).item); // 지난 항목이 맨 위
        assertEquals("300 km 초과", s.rows.get(0).detail);
        assertTrue(s.rows.get(0).urgent);
        assertFalse(s.rows.get(1).urgent);
    }

    @Test
    public void timeRule_showsDaysLeft() {
        WidgetSummary s = WidgetSummary.of(garage(
                Collections.singletonList(TestData.maintenance("2026-10-01", 0, "와이퍼", 0)),
                rule("와이퍼", null, 12)), TODAY);
        assertEquals("334일 남음", s.rows.get(0).detail);
    }

    @Test
    public void overdueByTime_showsDaysPassed() {
        WidgetSummary s = WidgetSummary.of(garage(
                Collections.singletonList(TestData.maintenance("2025-10-01", 0, "와이퍼", 0)),
                rule("와이퍼", null, 12)), TODAY);
        assertEquals("31일 지남", s.rows.get(0).detail);
        assertTrue(s.rows.get(0).urgent);
    }

    @Test
    public void noServiceRecord_andNameOnlyRule() {
        WidgetSummary s = WidgetSummary.of(garage(Collections.emptyList(),
                rule("브레이크 패드", 40000d, null),
                rule("세차", null, null)), TODAY);
        assertEquals(1, s.rows.size()); // 주기 없는 "세차"는 빼고
        assertEquals("정비 기록 없음", s.rows.get(0).detail);
    }

    @Test
    public void noVehicle() {
        WidgetSummary s = WidgetSummary.noVehicle();
        assertNull(s.vehicleId);
        assertTrue(s.rows.isEmpty());
        assertEquals("앱을 열어 차량을 등록해 주세요.", s.emptyText);
    }
}
