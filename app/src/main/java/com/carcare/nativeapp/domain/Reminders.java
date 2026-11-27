package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 알림을 보낼지 정하는 규칙. 화면·안드로이드 코드 없이 계산만 합니다(단위 테스트 가능).
 * 실제 알림은 notify/ReminderWorker가 하루 한 번 이 결과를 보고 보냅니다.
 *
 * <ul>
 *   <li>다음 교체 알림: 정비 항목마다 "예상일 당일 / 3일 전 / 1주 전" 중 고른 값(Rule.remindDays).
 *       예상일은 기간 기준 예정일과 주행 패턴으로 예측한 거리 기준 도달일 중 빠른 날입니다.</li>
 *   <li>주행거리 알림: 30일 넘게 주행거리가 적힌 기록이 없으면 지금 주행거리를 묻습니다(14일에 한 번까지).</li>
 * </ul>
 */
public final class Reminders {
    private Reminders() {}

    /** 다음 교체 알림 선택지 (며칠 전, 이름). -1은 알림 없음. */
    public static final int OFF = -1;
    public static final int[] OPTION_DAYS = {OFF, 0, 3, 7};
    public static final String[] OPTION_LABELS = {"알림 받지 않음", "교체 예상일 당일", "3일 전", "1주 전"};

    /** 주행거리 알림을 다시 보내기까지 기다리는 날 수. */
    public static final int ODOMETER_PROMPT_GAP_DAYS = 14;

    public static int optionIndex(int remindDays) {
        for (int i = 0; i < OPTION_DAYS.length; i++) if (OPTION_DAYS[i] == remindDays) return i;
        return 0;
    }

    public static boolean isValidOption(int remindDays) {
        for (int days : OPTION_DAYS) if (days == remindDays) return true;
        return false;
    }

    /** 알림을 받을 수 있는 정비 항목인지: 거리나 기간 주기가 있어야 예상일을 구할 수 있습니다. */
    public static boolean canRemind(Rule rule) {
        return rule != null && (rule.intervalKm != null || rule.intervalMonths != null);
    }

    /** 보낼 교체 알림 하나. */
    public static final class DueReminder {
        public final Rule rule;
        public final DueCalculator.Due due;
        public final LocalDate expectedDate;
        /** 이 알림을 보냈다고 Rule.remindedKey에 적어 둘 값. */
        public final String cycleKey;

        DueReminder(Rule rule, DueCalculator.Due due, LocalDate expectedDate, String cycleKey) {
            this.rule = rule;
            this.due = due;
            this.expectedDate = expectedDate;
            this.cycleKey = cycleKey;
        }

        /** 알림 본문. 예: "3일 뒤(12월 8일쯤) 교체 예정이에요 · 1,240 km 남음" */
        public String message(LocalDate today) {
            String when;
            long days = ChronoUnit.DAYS.between(today, expectedDate);
            if (due.status == DueCalculator.Status.OVERDUE) when = "교체 시기가 지났어요";
            else if (days <= 0) when = "오늘쯤 교체할 때예요";
            else when = days + "일 뒤(" + expectedDate.getMonthValue() + "월 " + expectedDate.getDayOfMonth() + "일쯤) 교체 예정이에요";
            if (due.predictedDate != null && due.predictedDate.equals(expectedDate) && due.status != DueCalculator.Status.OVERDUE) {
                when += " (주행 패턴으로 예상)";
            }
            return when;
        }
    }

    /**
     * 오늘 보내야 할 교체 알림. force면 "이번 주기에 이미 보냄"을 무시합니다(개발용 확인 버튼).
     */
    public static List<DueReminder> dueReminders(Vehicle vehicle, List<Entry> entries, List<Rule> rules,
                                                 LocalDate today, boolean force) {
        List<DueReminder> result = new ArrayList<>();
        for (DueCalculator.Due due : DueCalculator.calculate(vehicle, entries, rules, today)) {
            Rule rule = due.rule;
            if (rule.remindDays < 0 || due.lastService == null) continue;
            LocalDate expected = due.expectedDate(today);
            if (expected == null) continue;
            if (ChronoUnit.DAYS.between(today, expected) > rule.remindDays) continue;
            // 주기(마지막 정비)와 알림 설정이 같으면 한 번만. 설정을 바꾸면 새로 알릴 수 있습니다.
            String cycleKey = due.lastService.id + "@" + rule.remindDays;
            if (!force && cycleKey.equals(rule.remindedKey)) continue;
            result.add(new DueReminder(rule, due, expected, cycleKey));
        }
        return result;
    }

    /** 지금 주행거리를 물어볼지. 설정이 켜져 있고, 기록이 오래됐고, 최근 14일 안에 묻지 않았을 때. */
    public static boolean shouldAskOdometer(Preferences prefs, List<Entry> entries, LocalDate today, boolean force) {
        if (!prefs.odometerReminder || !DrivingPace.isStale(entries, today)) return false;
        if (force || prefs.odometerPromptedOn.isEmpty()) return true;
        try {
            return ChronoUnit.DAYS.between(LocalDate.parse(prefs.odometerPromptedOn), today) >= ODOMETER_PROMPT_GAP_DAYS;
        } catch (RuntimeException e) {
            return true;
        }
    }
}
