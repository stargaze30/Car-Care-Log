package com.carcare.nativeapp.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.provider.CalendarContract;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.domain.RecordType;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

/** "캘린더에 추가" 일정 내용: 그날 정비 내역·금액·주행거리. */
@RunWith(AndroidJUnit4.class)
public class CalendarEventsTest {

    private static Entry maintenance(String id, String date, String item, long cost, double odometer) {
        Entry e = new Entry();
        e.id = id;
        e.vehicleId = "car";
        e.type = RecordType.MAINTENANCE.key;
        e.date = date;
        e.item = item;
        e.cost = cost;
        e.odometer = odometer;
        return e;
    }

    @Test
    public void eventListsSameDayServices_totalAndOdometer() {
        Vehicle car = new Vehicle();
        car.name = "아반떼";
        GarageSnapshot g = new GarageSnapshot();
        g.prefs = new Preferences();

        Entry oil = maintenance("a", "2026-11-27", "엔진오일 및 오일필터", 120000, 45800);
        oil.partInfo = "쉘 힐릭스 울트라";
        oil.oilViscosity = "0W-30";
        oil.oilLiters = 4.2;
        oil.place = "블루핸즈 강남점";
        Entry wiper = maintenance("b", "2026-11-27", "와이퍼", 35000, 45800);
        Entry otherDay = maintenance("c", "2026-10-01", "배터리", 140000, 44000);

        List<Entry> day = CalendarEvents.sameDay(oil, Arrays.asList(wiper, otherDay));
        assertEquals(2, day.size());

        Intent intent = CalendarEvents.insertIntent(car, day, Format.of(g));
        assertEquals("아반떼 정비 · 엔진오일 및 오일필터 외 1건", intent.getStringExtra(CalendarContract.Events.TITLE));
        String text = intent.getStringExtra(CalendarContract.Events.DESCRIPTION);
        assertTrue(text, text.contains("엔진오일 및 오일필터 · 120,000원"));
        assertTrue(text, text.contains("쉘 힐릭스 울트라 · 0W-30 · 4.2 L"));
        assertTrue(text, text.contains("와이퍼 · 35,000원"));
        assertTrue(text, text.contains("합계 155,000원"));
        assertTrue(text, text.contains("주행거리 45,800 km"));
        assertEquals("블루핸즈 강남점", intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION));
        assertTrue(intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false));
    }
}
