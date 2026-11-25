package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Vehicle;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 주행거리·연비·지출 계산. 화면과 분리돼 있어 그래프나 리포트에서도 그대로 쓸 수 있습니다. */
public final class VehicleStats {
    private VehicleStats() {}

    /** 차량에 저장된 값과 기록(메모 제외) 중 가장 큰 누적 주행거리(km). */
    public static double currentOdometer(Vehicle vehicle, List<Entry> entries) {
        double odometer = vehicle.odometer;
        for (Entry e : entries) {
            if (!e.is(RecordType.DRIVE_MEMO)) odometer = Math.max(odometer, e.odometer);
        }
        return odometer;
    }

    /** 주유 한 구간의 연비. 연비 추이 그래프의 점 하나. */
    public static final class EfficiencyPoint {
        /** 구간이 끝난(뒤쪽) 주유 날짜, YYYY-MM-DD */
        public final String date;
        public final double kmPerLiter;

        public EfficiencyPoint(String date, double kmPerLiter) {
            this.date = date;
            this.kmPerLiter = kmPerLiter;
        }
    }

    /**
     * 구간 연비 목록(주행거리 순). 연속한 두 주유 사이 거리 ÷ 뒤쪽 주유량.
     * 만탱크 주유를 가정한 추정치입니다. 거리가 0 이하인 구간은 건너뜁니다.
     */
    public static List<EfficiencyPoint> efficiencyTrend(List<Entry> entries) {
        List<Entry> fuel = new ArrayList<>();
        for (Entry e : entries) if (e.is(RecordType.FUEL)) fuel.add(e);
        fuel.sort(Comparator.comparingDouble(e -> e.odometer));

        List<EfficiencyPoint> points = new ArrayList<>();
        for (int i = 1; i < fuel.size(); i++) {
            Entry current = fuel.get(i);
            double km = current.odometer - fuel.get(i - 1).odometer;
            if (km > 0 && current.liters > 0) points.add(new EfficiencyPoint(current.date, km / current.liters));
        }
        return points;
    }

    /** 평균 연비(km/L) = 구간 연비의 산술평균. 구간이 없으면(주유 기록 2개 미만) null. */
    public static Double averageEfficiency(List<Entry> entries) {
        List<EfficiencyPoint> points = efficiencyTrend(entries);
        if (points.isEmpty()) return null;
        double sum = 0;
        for (EfficiencyPoint p : points) sum += p.kmPerLiter;
        return sum / points.size();
    }

    /** end 달까지 최근 count개월(오래된 달부터). 예: lastMonths(2026-11, 3) → 9월, 10월, 11월 */
    public static List<YearMonth> lastMonths(YearMonth end, int count) {
        return monthsBetween(end.minusMonths(count - 1), end);
    }

    /** start부터 end까지 모든 달(양 끝 포함). start가 더 늦으면 서로 바꿉니다. */
    public static List<YearMonth> monthsBetween(YearMonth start, YearMonth end) {
        if (start.isAfter(end)) {
            YearMonth swap = start;
            start = end;
            end = swap;
        }
        List<YearMonth> result = new ArrayList<>();
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) result.add(m);
        return result;
    }

    /** 한 달("YYYY-MM")의 주유 + 정비 비용. 튜닝은 제외합니다(홈 화면 "이번 달 유지비"). */
    public static long upkeepCostInMonth(List<Entry> entries, String yearMonth) {
        long total = 0;
        for (Entry e : entries) {
            if (!e.date.startsWith(yearMonth)) continue;
            if (e.is(RecordType.FUEL) || e.is(RecordType.MAINTENANCE)) total += e.cost;
        }
        return total;
    }

    /** 한 달 동안의 종류별 지출. */
    public static final class MonthCost {
        public long fuel;
        public long maintenance;
        public long tuning;

        public long total() { return fuel + maintenance + tuning; }
    }

    /** 통계 화면에 필요한 값 묶음. */
    public static final class Summary {
        public long fuelCost;
        public long maintenanceCost;
        public long tuningCost;
        public double liters;
        public Double averageEfficiency;
        /** 첫 주유 이후 달린 거리(km). 계산할 수 없으면 0. */
        public double distanceSinceFirstFuelKm;
        /** "YYYY-MM" 오름차순. */
        public final TreeMap<String, MonthCost> months = new TreeMap<>();
        /** 정비 항목별 누적 비용, 비싼 순. */
        public final List<Map.Entry<String, Long>> maintenanceByItem = new ArrayList<>();
        /** 정비 항목별 정비 횟수 (평균 비용 = 누적 비용 ÷ 횟수). */
        public final Map<String, Integer> maintenanceCountByItem = new TreeMap<>();

        public long totalCost() { return fuelCost + maintenanceCost + tuningCost; }

        /** 주유 + 정비 비용 ÷ 거리(km). 거리가 없으면 null. */
        public Double upkeepCostPerKm() {
            return distanceSinceFirstFuelKm > 0 ? (fuelCost + maintenanceCost) / distanceSinceFirstFuelKm : null;
        }
    }

    /** 전체 기간 통계. */
    public static Summary summarize(Vehicle vehicle, List<Entry> entries) {
        return summarize(vehicle, entries, null);
    }

    /**
     * 한 해(또는 전체 기간) 통계.
     * @param year "2026"처럼 연도. null이면 전체 기간.
     */
    public static Summary summarize(Vehicle vehicle, List<Entry> entries, String year) {
        List<Entry> scoped = new ArrayList<>();
        for (Entry e : entries) if (year == null || e.date.startsWith(year + "-")) scoped.add(e);

        Summary s = new Summary();
        Map<String, Long> byItem = new TreeMap<>();
        Entry firstFuel = null;

        for (Entry e : scoped) {
            if (!RecordType.isKnown(e.type) || !e.recordType().hasCost()) continue;
            MonthCost month = s.months.computeIfAbsent(e.date.substring(0, 7), key -> new MonthCost());
            switch (e.recordType()) {
                case FUEL:
                    s.fuelCost += e.cost;
                    s.liters += e.liters;
                    month.fuel += e.cost;
                    if (firstFuel == null || e.odometer < firstFuel.odometer) firstFuel = e;
                    break;
                case MAINTENANCE:
                    s.maintenanceCost += e.cost;
                    month.maintenance += e.cost;
                    byItem.merge(MaintenanceItems.normalize(e.item), e.cost, Long::sum);
                    s.maintenanceCountByItem.merge(MaintenanceItems.normalize(e.item), 1, Integer::sum);
                    break;
                case TUNING:
                    s.tuningCost += e.cost;
                    month.tuning += e.cost;
                    break;
                default:
                    break;
            }
        }

        s.averageEfficiency = averageEfficiency(scoped);
        if (firstFuel != null) {
            // 전체 기간은 차량의 현재 주행거리까지, 한 해는 그해 마지막 기록까지
            double end = year == null ? currentOdometer(vehicle, entries) : maxRecordedOdometer(scoped);
            s.distanceSinceFirstFuelKm = Math.max(0, end - firstFuel.odometer);
        }
        s.maintenanceByItem.addAll(byItem.entrySet());
        s.maintenanceByItem.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return s;
    }

    /** 기록이 있는 연도들, 최근 연도가 먼저. 예: ["2026", "2025"] */
    public static List<String> yearsWithRecords(List<Entry> entries) {
        java.util.TreeSet<String> years = new java.util.TreeSet<>(Collections.reverseOrder());
        for (Entry e : entries) if (e.date.length() >= 4) years.add(e.date.substring(0, 4));
        return new ArrayList<>(years);
    }

    private static double maxRecordedOdometer(List<Entry> entries) {
        double max = 0;
        for (Entry e : entries) if (!e.is(RecordType.DRIVE_MEMO)) max = Math.max(max, e.odometer);
        return max;
    }
}
