package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 소모품 교체 시기 계산.
 * 마지막 정비 기록부터 거리·기간 진행률을 구하고, 둘 중 큰 쪽을 기준으로 상태를 정합니다.
 */
public final class DueCalculator {
    private DueCalculator() {}

    /** 진행률이 이 값(%) 이상이면 "교체 임박". */
    public static final double SOON_THRESHOLD_PERCENT = 90;

    /** 화면에 보여주는 순서대로 나열돼 있습니다(급한 것 먼저). */
    public enum Status {
        OVERDUE("교체 시기 지남"),
        SOON("교체 임박"),
        OK("관리 중"),
        UNKNOWN("정비 기록 없음");

        public final String label;

        Status(String label) { this.label = label; }
    }

    public static final class Due {
        public Rule rule;
        public Status status = Status.UNKNOWN;
        /** 다음 교체까지 남은 거리(km). 음수면 지남. 거리 주기가 없으면 null. */
        public Double remainingKm;
        /** 기간 기준 다음 교체 예정일. 기간 주기가 없으면 null. */
        public LocalDate dueDate;
        /** 기간 기준 예정일까지 남은 날. 음수면 지남. 기간 주기가 없으면 null. */
        public Long daysRemaining;
        /** 거리 기준 진행률(%). 거리 주기가 없으면 null. */
        public Double distancePercent;
        /** 기간 기준 진행률(%). 기간 주기가 없으면 null. */
        public Double timePercent;
        /** 0~100. 거리·기간 중 더 많이 진행된 쪽. */
        public double progress;
        /** 이 항목의 마지막 정비 기록. 없으면 null. */
        public Entry lastService;
        /**
         * 거리 기준 도달 예상일 (주행 패턴 예측, DrivingPace). 거리 주기가 없거나,
         * 이미 지났거나, 기록이 모자라 예측할 수 없으면 null.
         */
        public LocalDate predictedDate;

        /**
         * 알림에 쓰는 "다음 교체 예상일": 기간 기준 예정일과 거리 기준 도달 예상일 중 빠른 날.
         * 이미 지났으면(OVERDUE) 오늘. 둘 다 모르면 null.
         */
        public LocalDate expectedDate(LocalDate today) {
            if (status == Status.OVERDUE) return today;
            LocalDate result = dueDate;
            if (predictedDate != null && (result == null || predictedDate.isBefore(result))) result = predictedDate;
            return result;
        }

        /**
         * 거리·기간 기준이 둘 다 있을 때, 진행률이 더 높아 먼저 다가오는 쪽.
         * 하나뿐이거나, 기록이 없거나, 차이가 1%p 미만(예: 방금 정비함)이면 null.
         */
        public Basis leadingBasis() {
            if (distancePercent == null || timePercent == null) return null;
            if (Math.abs(distancePercent - timePercent) < 1) return null;
            return distancePercent > timePercent ? Basis.DISTANCE : Basis.TIME;
        }
    }

    /** 교체 시기를 정하는 기준. */
    public enum Basis { DISTANCE, TIME }

    /** 사용 중인 규칙만 계산해 급한 순서로 돌려줍니다. */
    public static List<Due> calculate(Vehicle vehicle, List<Entry> entries, List<Rule> rules, LocalDate today) {
        double odometer = VehicleStats.currentOdometer(vehicle, entries);
        DrivingPace pace = DrivingPace.estimate(entries);
        List<Due> result = new ArrayList<>();
        for (Rule rule : rules) {
            if (!rule.enabled) continue;
            Due due = new Due();
            due.rule = rule;
            due.lastService = lastService(entries, rule.item);
            if (due.lastService != null) fill(due, odometer, pace, today);
            result.add(due);
        }
        result.sort(Comparator.comparingInt(d -> d.status.ordinal()));
        return result;
    }

    public static List<Due> calculate(Vehicle vehicle, List<Entry> entries, List<Rule> rules) {
        return calculate(vehicle, entries, rules, LocalDate.now());
    }

    private static void fill(Due due, double odometer, DrivingPace pace, LocalDate today) {
        Rule rule = due.rule;
        Entry last = due.lastService;
        double distancePercent = 0;
        double timePercent = 0;

        if (rule.intervalKm != null) {
            due.remainingKm = last.odometer + rule.intervalKm - odometer;
            distancePercent = (odometer - last.odometer) / rule.intervalKm * 100;
            due.distancePercent = distancePercent;
            if (pace != null && due.remainingKm > 0) due.predictedDate = pace.dateReaching(last.odometer + rule.intervalKm);
        }
        if (rule.intervalMonths != null) {
            LocalDate start = LocalDate.parse(last.date);
            due.dueDate = start.plusMonths(rule.intervalMonths);
            due.daysRemaining = ChronoUnit.DAYS.between(today, due.dueDate);
            long totalDays = Math.max(1, ChronoUnit.DAYS.between(start, due.dueDate));
            timePercent = 100.0 * ChronoUnit.DAYS.between(start, today) / totalDays;
            due.timePercent = timePercent;
        }

        due.progress = Math.max(0, Math.min(100, Math.max(distancePercent, timePercent)));
        if (rule.intervalKm == null && rule.intervalMonths == null) {
            due.status = Status.UNKNOWN;
        } else if (distancePercent >= 100 || timePercent >= 100) {
            due.status = Status.OVERDUE;
        } else if (due.progress >= SOON_THRESHOLD_PERCENT) {
            due.status = Status.SOON;
        } else {
            due.status = Status.OK;
        }
    }

    /** 같은 항목의 가장 최근 정비 기록. 날짜가 같으면 주행거리가 큰 기록. */
    private static Entry lastService(List<Entry> entries, String item) {
        String target = MaintenanceItems.normalize(item);
        Entry last = null;
        for (Entry e : entries) {
            if (!e.is(RecordType.MAINTENANCE) || !MaintenanceItems.normalize(e.item).equals(target)) continue;
            boolean newer = last == null
                    || e.date.compareTo(last.date) > 0
                    || (e.date.equals(last.date) && e.odometer > last.odometer);
            if (newer) last = e;
        }
        return last;
    }
}
