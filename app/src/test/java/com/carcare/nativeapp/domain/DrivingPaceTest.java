package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class DrivingPaceTest {

    @Test
    public void kmPerDay_fromFirstAndLastReadingInWindow() {
        // 100일 동안 4,000 km → 하루 40 km
        DrivingPace pace = DrivingPace.estimate(Arrays.asList(
                TestData.fuel("2026-01-01", 10000, 40, 70000),
                TestData.maintenance("2026-02-15", 11800, "와이퍼", 30000),
                TestData.entry(RecordType.ODOMETER, "2026-04-11", 14000)));
        assertEquals(40, pace.kmPerDay, 0.001);
        assertEquals(100, pace.basedOnDays);
        assertEquals(LocalDate.parse("2026-05-11"), pace.dateReaching(15200));
        assertEquals(14400, pace.estimatedOdometer(LocalDate.parse("2026-04-21")), 0.001);
    }

    @Test
    public void oldReadingsOutsideWindow_areIgnored() {
        // 2년 전 기록은 빼고 최근 180일만: 2026-01-01 ~ 2026-03-02 (60일, 1,200 km) → 20 km/일
        DrivingPace pace = DrivingPace.estimate(Arrays.asList(
                TestData.fuel("2024-01-01", 1000, 40, 70000),
                TestData.fuel("2026-01-01", 30000, 40, 70000),
                TestData.fuel("2026-03-02", 31200, 40, 70000)));
        assertEquals(20, pace.kmPerDay, 0.001);
    }

    @Test
    public void noPrediction_whenTooFewOrTooClose() {
        assertNull(DrivingPace.estimate(Collections.singletonList(TestData.fuel("2026-01-01", 1000, 40, 1))));
        assertNull(DrivingPace.estimate(Arrays.asList( // 5일 차이는 너무 짧음
                TestData.fuel("2026-01-01", 1000, 40, 1), TestData.fuel("2026-01-06", 1300, 40, 1))));
        assertNull(DrivingPace.estimate(Arrays.asList( // 메모(주행거리 없음)는 세지 않음
                TestData.entry(RecordType.DRIVE_MEMO, "2026-01-01", 0), TestData.fuel("2026-03-01", 1300, 40, 1))));
    }

    @Test
    public void stale_after30DaysWithoutReading() {
        List<Entry> entries = Collections.singletonList(TestData.fuel("2026-01-01", 1000, 40, 1));
        assertFalse(DrivingPace.isStale(entries, LocalDate.parse("2026-01-30")));
        assertTrue(DrivingPace.isStale(entries, LocalDate.parse("2026-01-31")));
        assertFalse(DrivingPace.isStale(Collections.emptyList(), LocalDate.parse("2026-01-31")));
    }

    @Test
    public void dueCard_getsPredictedDateForDistanceInterval() {
        Rule oil = new Rule();
        oil.vehicleId = "car";
        oil.id = "oil";
        oil.item = "엔진오일";
        oil.intervalKm = 8000.0;
        List<Entry> entries = Arrays.asList(
                TestData.maintenance("2026-01-01", 10000, "엔진오일", 100000),
                TestData.entry(RecordType.ODOMETER, "2026-04-11", 14000)); // 하루 40 km
        DueCalculator.Due due = DueCalculator.calculate(TestData.vehicle(14000), entries,
                Collections.singletonList(oil), LocalDate.parse("2026-04-11")).get(0);
        assertEquals(4000, due.remainingKm, 0.001);
        assertEquals(LocalDate.parse("2026-07-20"), due.predictedDate); // 4,000 km ÷ 40 = 100일 뒤
    }
}
