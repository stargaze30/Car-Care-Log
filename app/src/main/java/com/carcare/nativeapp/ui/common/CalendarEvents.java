package com.carcare.nativeapp.ui.common;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.provider.CalendarContract;
import android.widget.Toast;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.domain.RecordType;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * "캘린더에 추가": 휴대폰 캘린더 앱의 새 일정 화면을 그날 정비 내용으로 채워 엽니다.
 * 캘린더 권한은 필요 없고, 사용자가 캘린더 앱에서 저장을 눌러야 실제로 추가됩니다.
 *
 * <pre>
 * 제목: 샘플 아반떼 정비 · 엔진오일 및 오일필터 외 1건
 * 내용: 엔진오일 및 오일필터 · 120,000원
 *         쉘 힐릭스 울트라 · 0W-30 · API SP · 4.2 L
 *       와이퍼 · 35,000원
 *       합계 155,000원
 *       주행거리 45,800 km
 * </pre>
 */
public final class CalendarEvents {
    private CalendarEvents() {}

    /** saved 기록과 같은 날의 정비·튜닝 기록(saved 포함)으로 일정을 만듭니다. */
    public static void open(Context context, Vehicle vehicle, Entry saved, List<Entry> allEntries, Format format) {
        List<Entry> day = sameDay(saved, allEntries);
        try {
            context.startActivity(insertIntent(vehicle, day, format));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "캘린더 앱을 찾을 수 없어요.", Toast.LENGTH_LONG).show();
        }
    }

    static List<Entry> sameDay(Entry saved, List<Entry> allEntries) {
        List<Entry> day = new ArrayList<>();
        day.add(saved);
        for (Entry e : allEntries) {
            if (e.id.equals(saved.id) || !e.date.equals(saved.date)) continue;
            if (e.is(RecordType.MAINTENANCE) || e.is(RecordType.TUNING)) day.add(e);
        }
        return day;
    }

    static Intent insertIntent(Vehicle vehicle, List<Entry> day, Format format) {
        Entry first = day.get(0);
        String kind = first.is(RecordType.TUNING) ? "튜닝" : "정비";
        String title = vehicle.name + " " + kind + " · " + first.item + (day.size() > 1 ? " 외 " + (day.size() - 1) + "건" : "");

        StringBuilder text = new StringBuilder();
        long total = 0;
        double odometer = 0;
        String place = "";
        for (Entry e : day) {
            text.append(e.item).append(" · ").append(Format.money(e.cost)).append('\n');
            String detail = detail(e);
            if (!detail.isEmpty()) text.append("  ").append(detail).append('\n');
            total += e.cost;
            odometer = Math.max(odometer, e.odometer);
            if (place.isEmpty()) place = joinPlace(e);
        }
        if (day.size() > 1) text.append("합계 ").append(Format.money(total)).append('\n');
        if (odometer > 0) text.append("주행거리 ").append(format.distance(odometer)).append('\n');
        text.append("\nCar Care Log에서 추가");

        long start = LocalDate.parse(first.date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, title)
                .putExtra(CalendarContract.Events.DESCRIPTION, text.toString())
                .putExtra(CalendarContract.Events.EVENT_LOCATION, place)
                .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 24L * 60 * 60 * 1000);
    }

    /** 부품·오일 정보 한 줄. 예: "쉘 힐릭스 울트라 · 0W-30 · API SP · 4.2 L" */
    private static String detail(Entry e) {
        List<String> parts = new ArrayList<>();
        if (!e.partInfo.isEmpty()) parts.add(e.partInfo);
        if (!e.oilViscosity.isEmpty()) parts.add(e.oilViscosity);
        if (!e.oilSpec.isEmpty()) parts.add(e.oilSpec);
        if (e.oilLiters > 0) parts.add(Format.trimDecimal(e.oilLiters) + " L");
        return String.join(" · ", parts);
    }

    private static String joinPlace(Entry e) {
        if (e.place.isEmpty()) return e.address;
        return e.address.isEmpty() ? e.place : e.place + ", " + e.address;
    }
}
