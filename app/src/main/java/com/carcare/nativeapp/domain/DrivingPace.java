package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 주행 패턴 예측 (차별점 B).
 * 주유·정비·주행거리 기록에 적힌 누적 주행거리로 "하루 평균 몇 km를 타는지" 구하고,
 * 거리 주기(예: 8,000 km마다)가 언제쯤 도달할지 날짜로 바꿔 보여 줍니다.
 *
 * <p>최근 {@link #WINDOW_DAYS}일 기록을 쓰고, 기록 사이가 {@link #MIN_SPAN_DAYS}일보다 짧으면
 * 믿기 어려워 예측하지 않습니다(null).
 */
public final class DrivingPace {
    /** 하루 평균을 구할 때 보는 기간: 마지막 기록에서 거꾸로 180일. */
    static final int WINDOW_DAYS = 180;
    /** 첫 기록과 마지막 기록이 이만큼은 떨어져 있어야 평균을 믿을 수 있습니다. */
    static final int MIN_SPAN_DAYS = 14;
    /** 마지막 주행거리 기록이 이보다 오래되면 "지금 주행거리"를 물어봅니다. */
    public static final int STALE_DAYS = 30;

    /** 하루 평균 주행거리(km). */
    public final double kmPerDay;
    /** 평균을 낸 기간(일). */
    public final long basedOnDays;
    /** 마지막으로 주행거리가 적힌 기록의 날짜와 그때 누적 주행거리. */
    public final LocalDate lastDate;
    public final double lastOdometer;

    private DrivingPace(double kmPerDay, long basedOnDays, LocalDate lastDate, double lastOdometer) {
        this.kmPerDay = kmPerDay;
        this.basedOnDays = basedOnDays;
        this.lastDate = lastDate;
        this.lastOdometer = lastOdometer;
    }

    /** 기록이 모자라거나 주행거리가 늘지 않았으면 null. */
    public static DrivingPace estimate(List<Entry> entries) {
        List<Entry> readings = readings(entries);
        if (readings.size() < 2) return null;
        Entry last = readings.get(readings.size() - 1);
        LocalDate lastDate = LocalDate.parse(last.date);

        // 최근 180일 안의 가장 오래된 기록. 그 안에 하나뿐이면 그 직전 기록까지 넓힙니다.
        int firstIndex = readings.size() - 2;
        for (int i = readings.size() - 2; i >= 0; i--) {
            if (ChronoUnit.DAYS.between(LocalDate.parse(readings.get(i).date), lastDate) > WINDOW_DAYS) break;
            firstIndex = i;
        }
        Entry first = readings.get(firstIndex);
        long span = ChronoUnit.DAYS.between(LocalDate.parse(first.date), lastDate);
        double distance = last.odometer - first.odometer;
        if (span < MIN_SPAN_DAYS || distance <= 0) return null;
        return new DrivingPace(distance / span, span, lastDate, last.odometer);
    }

    /** 오늘 누적 주행거리 추정값. 마지막 기록 이후 하루 평균만큼 더 탔다고 봅니다. */
    public double estimatedOdometer(LocalDate today) {
        long days = Math.max(0, ChronoUnit.DAYS.between(lastDate, today));
        return lastOdometer + kmPerDay * days;
    }

    /** 누적 주행거리가 targetOdometer가 되는 날짜 예상. */
    public LocalDate dateReaching(double targetOdometer) {
        double days = (targetOdometer - lastOdometer) / kmPerDay;
        return lastDate.plusDays((long) Math.ceil(Math.max(0, days)));
    }

    /** 마지막 주행거리 기록이 오래돼 지금 주행거리를 물어봐야 하는지. */
    public static boolean isStale(List<Entry> entries, LocalDate today) {
        LocalDate last = lastReadingDate(entries);
        return last != null && ChronoUnit.DAYS.between(last, today) >= STALE_DAYS;
    }

    /** 주행거리가 적힌 마지막 기록 날짜. 없으면 null. */
    public static LocalDate lastReadingDate(List<Entry> entries) {
        List<Entry> readings = readings(entries);
        return readings.isEmpty() ? null : LocalDate.parse(readings.get(readings.size() - 1).date);
    }

    /** 누적 주행거리가 적힌 기록을 날짜순으로. 같은 날은 큰 값 하나만. */
    private static List<Entry> readings(List<Entry> entries) {
        List<Entry> result = new ArrayList<>();
        for (Entry e : entries) {
            if (e.recordType().tracksOdometer() && e.odometer > 0) result.add(e);
        }
        result.sort((a, b) -> a.date.equals(b.date) ? Double.compare(a.odometer, b.odometer) : a.date.compareTo(b.date));
        List<Entry> perDay = new ArrayList<>();
        for (Entry e : result) {
            if (!perDay.isEmpty() && perDay.get(perDay.size() - 1).date.equals(e.date)) perDay.remove(perDay.size() - 1);
            perDay.add(e);
        }
        return perDay;
    }
}
