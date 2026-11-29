package com.carcare.nativeapp.data;

import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import java.util.ArrayList;
import java.util.List;

/**
 * 화면이 그리는 데 필요한 데이터 한 묶음(읽기 전용으로 취급하세요).
 * 저장이 끝날 때마다 새 스냅샷을 만들어 모든 화면이 다시 그려집니다.
 */
public final class GarageSnapshot {
    public List<Vehicle> vehicles;
    /** 지금 선택된 차량. */
    public Vehicle vehicle;
    public Preferences prefs;
    /** 선택된 차량의 기록, 최신순. */
    public List<Entry> entries;
    /** 선택된 차량의 교체 주기. */
    public List<Rule> rules;
    /** 선택된 차량의 내 차 정보 (타이어 사이즈 등). */
    public List<VehicleSpec> specs;
    /** 선택된 차량의 기록에 붙은 사진·녹음. */
    public List<Attachment> attachments = new ArrayList<>();

    /** 기록 하나에 붙은 첨부 (순서대로). */
    public List<Attachment> attachmentsOf(String entryId) {
        List<Attachment> result = new ArrayList<>();
        for (Attachment a : attachments) if (a.entryId.equals(entryId)) result.add(a);
        return result;
    }

    public Entry findEntry(String id) {
        for (Entry e : entries) if (e.id.equals(id)) return e;
        return null;
    }

    public Rule findRule(String id) {
        for (Rule r : rules) if (r.id.equals(id)) return r;
        return null;
    }

    public Vehicle findVehicle(String id) {
        for (Vehicle v : vehicles) if (v.id.equals(id)) return v;
        return null;
    }
}
