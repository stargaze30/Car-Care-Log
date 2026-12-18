package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Rule;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class RemindersTest {
    private final Entry lastOil = TestData.maintenance("2026-01-01", 10000, "엔진오일", 100000);
    private final List<Entry> entries = Arrays.asList(lastOil, TestData.entry(RecordType.ODOMETER, "2026-03-02", 11800));

    private static Rule oilRule(int remindDays) {
        Rule r = new Rule();
        r.vehicleId = "car";
        r.id = "oil";
        r.item = "엔진오일";
        r.intervalMonths = 6; // 2026-07-01 교체 예정
        r.remindDays = remindDays;
        return r;
    }

    private List<Reminders.DueReminder> check(Rule rule, String today) {
        return Reminders.dueReminders(TestData.vehicle(11800), entries, Collections.singletonList(rule),
                LocalDate.parse(today));
    }

    @Test
    public void remindsWhenWithinChosenDays_onlyOncePerCycle() {
        Rule rule = oilRule(7);
        assertTrue(check(rule, "2026-06-23").isEmpty()); // 8일 전: 아직
        List<Reminders.DueReminder> due = check(rule, "2026-06-24"); // 7일 전
        assertEquals(1, due.size());
        assertEquals(LocalDate.parse("2026-07-01"), due.get(0).expectedDate);
        assertEquals("테스트 차량의 엔진오일 교체 주기가 7일 남았어요 (7월 1일 예상 · 기간 기준). 상태를 확인하고 정비 일정을 잡아 보세요.",
                due.get(0).message("테스트 차량", LocalDate.parse("2026-06-24")));
        assertEquals("테스트 차량 · 엔진오일", due.get(0).title("테스트 차량"));

        rule.remindedKey = due.get(0).cycleKey; // 보냈다고 표시
        assertTrue(check(rule, "2026-06-25").isEmpty());
        rule.remindDays = 0; // 설정을 바꾸면 새로 알릴 수 있음
        List<Reminders.DueReminder> onTheDay = check(rule, "2026-07-01");
        assertEquals(1, onTheDay.size());
        assertEquals("테스트 차량의 엔진오일 교체 주기에 도달했어요. 상태를 확인하고 정비 일정을 잡아 보세요.",
                onTheDay.get(0).message("테스트 차량", LocalDate.parse("2026-07-01")));
    }

    @Test
    public void noReminder_whenOffOrNoInterval() {
        assertTrue(check(oilRule(Reminders.OFF), "2026-07-01").isEmpty());
        Rule noInterval = oilRule(7);
        noInterval.intervalMonths = null;
        assertFalse(Reminders.canRemind(noInterval));
        assertTrue(check(noInterval, "2026-07-01").isEmpty());
    }

    @Test
    public void distanceRule_usesPredictedDate() {
        Rule rule = oilRule(3);
        rule.intervalMonths = null;
        rule.intervalKm = 5000.0; // 15,000 km. 하루 30 km(60일 1,800 km) → 3,200 km ÷ 30 ≈ 107일 → 2026-06-17
        List<Reminders.DueReminder> due = check(rule, "2026-06-14");
        assertEquals(1, due.size());
        assertEquals(LocalDate.parse("2026-06-17"), due.get(0).expectedDate);
        assertEquals("주행거리 기준", due.get(0).basisLabel());
    }

    @Test
    public void bothIntervals_earlierOneWins() {
        // 기간 6개월(7월 1일) vs 거리 5,000 km(하루 30 km → 6월 17일): 거리가 먼저 → 6월 17일 기준
        Rule rule = oilRule(0);
        rule.intervalKm = 5000.0;
        List<Reminders.DueReminder> due = check(rule, "2026-06-17");
        assertEquals(LocalDate.parse("2026-06-17"), due.get(0).expectedDate);
        assertEquals("주행거리 기준", due.get(0).basisLabel());

        // 거리 주기가 길어 기간이 먼저 오면 기간 예정일 당일
        rule.intervalKm = 20000.0;
        assertTrue(check(rule, "2026-06-30").isEmpty());
        due = check(rule, "2026-07-01");
        assertEquals(LocalDate.parse("2026-07-01"), due.get(0).expectedDate);
        assertEquals("기간 기준", due.get(0).basisLabel());
    }

    @Test
    public void overdue_remindsRightAway() {
        Rule rule = oilRule(0);
        rule.intervalMonths = 1; // 2026-02-01 예정 → 이미 지남
        List<Reminders.DueReminder> due = check(rule, "2026-03-10");
        assertEquals(1, due.size());
        assertEquals("테스트 차량의 엔진오일 교체 주기가 지났어요. 상태를 확인하고 정비를 받아 보세요.",
                due.get(0).message("테스트 차량", LocalDate.parse("2026-03-10")));
    }

    @Test
    public void reminderTime_label() {
        assertEquals("오전 9:00", Reminders.timeLabel("09:00"));
        assertEquals("오후 12:30", Reminders.timeLabel("12:30"));
        assertEquals("오전 12:05", Reminders.timeLabel("00:05"));
        assertEquals("오후 7:30", Reminders.timeLabel("19:30"));
    }

    @Test
    public void odometerPrompt_respectsSettingAndGap() {
        Preferences prefs = new Preferences();
        LocalDate today = LocalDate.parse("2026-04-15"); // 마지막 기록 3월 2일 → 44일
        assertTrue(Reminders.shouldAskOdometer(prefs, entries, today));
        prefs.odometerPromptedOn = "2026-04-05"; // 10일 전에 물어봄
        assertFalse(Reminders.shouldAskOdometer(prefs, entries, today));
        prefs.odometerPromptedOn = "2026-04-01"; // 14일 지남
        assertTrue(Reminders.shouldAskOdometer(prefs, entries, today));
        prefs.odometerReminder = false;
        assertFalse(Reminders.shouldAskOdometer(prefs, entries, today));
    }
}
