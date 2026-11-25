package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import java.util.List;

/**
 * 같은 정비 항목의 "지난번" 기록과 비용 비교. 예: 엔진오일 120,000원 → 130,000원 = +8%.
 * 시중 앱과의 차별점(E): 내 기록만으로 정비비가 적정한지 바로 알려줍니다.
 */
public final class CostComparison {
    private CostComparison() {}

    /** 비교 결과. percent는 반올림한 증감률(%), 같으면 0. */
    public static final class Result {
        public final Entry previous;
        public final int percent;

        Result(Entry previous, int percent) {
            this.previous = previous;
            this.percent = percent;
        }
    }

    /**
     * target보다 앞선(날짜가 이르거나, 같은 날이면 주행거리가 작은) 같은 항목의 정비 중 가장 최근 기록.
     * target 자신은 빼고 찾습니다. 없으면 null.
     */
    public static Entry previousService(List<Entry> entries, String item, String date, double odometer, String excludeId) {
        String target = MaintenanceItems.normalize(item);
        Entry best = null;
        for (Entry e : entries) {
            if (!e.is(RecordType.MAINTENANCE) || e.id.equals(excludeId)) continue;
            if (!MaintenanceItems.normalize(e.item).equals(target)) continue;
            boolean earlier = e.date.compareTo(date) < 0 || (e.date.equals(date) && e.odometer < odometer);
            if (!earlier) continue;
            boolean later = best == null
                    || e.date.compareTo(best.date) > 0
                    || (e.date.equals(best.date) && e.odometer > best.odometer);
            if (later) best = e;
        }
        return best;
    }

    /** 이번 비용과 지난번 비용 비교. 지난번 기록이 없거나 어느 쪽이든 비용이 0이면 null. */
    public static Result compare(List<Entry> entries, String item, String date, double odometer, String excludeId,
                                 long cost) {
        Entry previous = previousService(entries, item, date, odometer, excludeId);
        if (previous == null || previous.cost <= 0 || cost <= 0) return null;
        int percent = (int) Math.round(100.0 * (cost - previous.cost) / previous.cost);
        return new Result(previous, percent);
    }

    /** 저장된 정비 기록 하나를 그 이전 기록과 비교. */
    public static Result forEntry(List<Entry> entries, Entry e) {
        if (!e.is(RecordType.MAINTENANCE)) return null;
        return compare(entries, e.item, e.date, e.odometer, e.id, e.cost);
    }
}
