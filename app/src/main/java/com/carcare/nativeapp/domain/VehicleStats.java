package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Vehicle;
import java.util.ArrayList;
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

    /**
     * 평균 연비(km/L). 주유 기록을 주행거리 순으로 놓고, 연속한 두 주유 사이 거리 ÷ 뒤쪽 주유량의 산술평균.
     * 만탱크 주유를 가정한 추정치이며, 주유 기록이 2개 미만이면 null.
     */
    public static Double averageEfficiency(List<Entry> entries) {
        List<Entry> fuel = new ArrayList<>();
        for (Entry e : entries) if (e.is(RecordType.FUEL)) fuel.add(e);
        fuel.sort(Comparator.comparingDouble(e -> e.odometer));

        double sum = 0;
        int count = 0;
        for (int i = 1; i < fuel.size(); i++) {
            Entry current = fuel.get(i);
            double km = current.odometer - fuel.get(i - 1).odometer;
            if (km > 0 && current.liters > 0) {
                sum += km / current.liters;
                count++;
            }
        }
        return count == 0 ? null : sum / count;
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

        public long totalCost() { return fuelCost + maintenanceCost + tuningCost; }

        /** 주유 + 정비 비용 ÷ 거리(km). 거리가 없으면 null. */
        public Double upkeepCostPerKm() {
            return distanceSinceFirstFuelKm > 0 ? (fuelCost + maintenanceCost) / distanceSinceFirstFuelKm : null;
        }
    }

    public static Summary summarize(Vehicle vehicle, List<Entry> entries) {
        Summary s = new Summary();
        Map<String, Long> byItem = new TreeMap<>();
        Entry firstFuel = null;

        for (Entry e : entries) {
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
                    break;
                case TUNING:
                    s.tuningCost += e.cost;
                    month.tuning += e.cost;
                    break;
                default:
                    break;
            }
        }

        s.averageEfficiency = averageEfficiency(entries);
        if (firstFuel != null) s.distanceSinceFirstFuelKm = currentOdometer(vehicle, entries) - firstFuel.odometer;
        s.maintenanceByItem.addAll(byItem.entrySet());
        s.maintenanceByItem.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return s;
    }
}
