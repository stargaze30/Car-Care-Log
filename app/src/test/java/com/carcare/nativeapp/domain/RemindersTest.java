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
                LocalDate.parse(today), false);
    }

    @Test
    public void remindsWhenWithinChosenDays_onlyOncePerCycle() {
        Rule rule = oilRule(7);
        assertTrue(check(rule, "2026-06-23").isEmpty()); // 8일 전: 아직
        List<Reminders.DueReminder> due = check(rule, "2026-06-24"); // 7일 전
        assertEquals(1, due.size());
        assertEquals(LocalDate.parse("2026-07-01"), due.get(0).expectedDate);
        assertEquals("7일 뒤(7월 1일쯤) 교체 예정이에요", due.get(0).message(LocalDate.parse("2026-06-24")));

        rule.remindedKey = due.get(0).cycleKey; // 보냈다고 표시
        assertTrue(check(rule, "2026-06-25").isEmpty());
        rule.remindDays = 0; // 설정을 바꾸면 새로 알릴 수 있음
        assertEquals(1, check(rule, "2026-07-01").size());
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
        assertTrue(due.get(0).message(LocalDate.parse("2026-06-14")).endsWith("(주행 패턴으로 예상)"));
    }

    @Test
    public void odometerPrompt_respectsSettingAndGap() {
        Preferences prefs = new Preferences();
        LocalDate today = LocalDate.parse("2026-04-15"); // 마지막 기록 3월 2일 → 44일
        assertTrue(Reminders.shouldAskOdometer(prefs, entries, today, false));
        prefs.odometerPromptedOn = "2026-04-05"; // 10일 전에 물어봄
        assertFalse(Reminders.shouldAskOdometer(prefs, entries, today, false));
        assertTrue(Reminders.shouldAskOdometer(prefs, entries, today, true));
        prefs.odometerReminder = false;
        assertFalse(Reminders.shouldAskOdometer(prefs, entries, today, true));
    }
}
