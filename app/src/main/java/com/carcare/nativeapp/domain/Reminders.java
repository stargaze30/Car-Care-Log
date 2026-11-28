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

    /** "09:00" → 09:00. 형식이 틀리면 IllegalArgumentException. */
    public static java.time.LocalTime parseTime(String time) {
        try {
            return java.time.LocalTime.parse(time);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("알림 시간을 확인해 주세요.");
        }
    }

    /** "09:00" → "오전 9:00", "19:30" → "오후 7:30" */
    public static String timeLabel(String time) {
        java.time.LocalTime t = parseTime(time);
        int hour = t.getHour() % 12 == 0 ? 12 : t.getHour() % 12;
        return (t.getHour() < 12 ? "오전 " : "오후 ") + hour + ":" + String.format(java.util.Locale.ROOT, "%02d", t.getMinute());
    }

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

        /** 알림 제목. 예: "샘플 아반떼 · 엔진오일 및 오일필터" */
        public String title(String vehicleName) {
            return vehicleName + " · " + rule.item;
        }

        /**
         * 알림 본문.
         * <ul>
         *   <li>지남: "샘플 아반떼의 엔진오일 교체 주기가 지났어요. 상태를 확인하고 정비를 받아 보세요."</li>
         *   <li>당일: "샘플 아반떼의 엔진오일 교체 주기에 도달했어요. 상태를 확인하고 정비 일정을 잡아 보세요."</li>
         *   <li>며칠 전: "샘플 아반떼의 엔진오일 교체 주기가 7일 남았어요 (12월 10일 예상 · 기간 기준).
         *       상태를 확인하고 정비 일정을 잡아 보세요."</li>
         * </ul>
         */
        public String message(String vehicleName, LocalDate today) {
            String subject = vehicleName + "의 " + rule.item + " 교체 주기";
            // 예정일이 이미 지났거나 주행거리를 넘었으면 "지났어요", 예정일 당일이면 "도달했어요"
            boolean passed = (due.dueDate != null && due.dueDate.isBefore(today))
                    || (due.remainingKm != null && due.remainingKm < 0);
            if (passed) return subject + "가 지났어요. 상태를 확인하고 정비를 받아 보세요.";
            long days = ChronoUnit.DAYS.between(today, expectedDate);
            if (days <= 0) return subject + "에 도달했어요. 상태를 확인하고 정비 일정을 잡아 보세요.";
            return subject + "가 " + days + "일 남았어요 (" + expectedDate.getMonthValue() + "월 "
                    + expectedDate.getDayOfMonth() + "일 예상 · " + basisLabel() + "). 상태를 확인하고 정비 일정을 잡아 보세요.";
        }

        /** 예상일을 정한 기준: 거리 주기를 주행 패턴으로 예측한 날이면 주행거리, 아니면 기간. */
        public String basisLabel() {
            boolean byDistance = due.predictedDate != null && due.predictedDate.equals(expectedDate)
                    && (due.dueDate == null || due.predictedDate.isBefore(due.dueDate));
            return byDistance ? "주행거리 기준" : "기간 기준";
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
