package com.carcare.nativeapp;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.domain.RecordType;

/** 단위 테스트용 기록을 짧게 만드는 도우미. */
public final class TestData {
    private TestData() {}

    public static Vehicle vehicle(double odometer) {
        Vehicle v = new Vehicle();
        v.id = "car";
        v.name = "테스트 차량";
        v.odometer = odometer;
        return v;
    }

    public static Entry entry(RecordType type, String date, double odometer) {
        Entry e = new Entry();
        e.vehicleId = "car";
        e.id = type.key + "-" + date + "-" + odometer;
        e.type = type.key;
        e.date = date;
        e.odometer = odometer;
        return e;
    }

    public static Entry fuel(String date, double odometer, double liters, long cost) {
        Entry e = entry(RecordType.FUEL, date, odometer);
        e.liters = liters;
        e.cost = cost;
        return e;
    }

    public static Entry maintenance(String date, double odometer, String item, long cost) {
        Entry e = entry(RecordType.MAINTENANCE, date, odometer);
        e.item = item;
        e.cost = cost;
        return e;
    }
}
