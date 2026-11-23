package com.carcare.nativeapp;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import com.carcare.nativeapp.Entities.*;

public final class Domain {
    public static final String[] TYPES = {"fuelRecords", "maintenanceRecords", "tuningRecords", "notes", "driveMemos", "odometerLogs"};
    public static final String[] LABELS = {"주유", "정비", "튜닝", "증상", "메모", "주행거리"};
    public static final String[] FUELS = {"premium", "regular", "diesel", "other"};
    public static final String[] FUEL_LABELS = {"고급유", "일반유", "경유", "기타"};
    public static final String[] SEVERITIES = {"low", "medium", "high"};
    public static final String[] SEVERITY_LABELS = {"낮음", "보통", "높음"};
    public static final String[] CATEGORIES = {"엔진", "미션", "브레이크", "서스펜션", "소음", "진동", "전자장비", "기타"};
    public static final String[] BRANDS = {"bmw", "volkswagen", "hyundai", "kia"};
    public static final String[] BRAND_LABELS = {"BMW", "Volkswagen", "현대", "기아"};
    public static final String[] ITEMS = {"엔진오일 및 오일필터", "브레이크액", "타이어 위치교환", "에어필터", "에어컨필터", "마이크로필터", "연료필터", "점화플러그", "브레이크패드", "브레이크디스크", "타이어", "와이퍼", "배터리", "냉각수", "미션오일", "디퍼렌셜오일", "기타"};
    private Domain() {}
    public static String id() { return UUID.randomUUID().toString(); }
    public static String today() { return LocalDate.now().toString(); }
    public static int index(String[] values, String value) { for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return i; return 0; }
    public static String label(String type) { return LABELS[index(TYPES, type)]; }
    public static boolean hasLocation(String type) { return Arrays.asList(TYPES[0], TYPES[1], TYPES[2], TYPES[4]).contains(type); }
    public static boolean hasCost(String type) { return Arrays.asList(TYPES[0], TYPES[1], TYPES[2]).contains(type); }
    public static String required(String value, String label) {
        String s = value == null ? "" : value.trim();
        if (s.isEmpty()) throw new IllegalArgumentException(label + "을(를) 입력해 주세요.");
        return s;
    }
    public static String date(String value) {
        try { if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}") || !LocalDate.parse(value).toString().equals(value)) throw new Exception(); }
        catch (Exception e) { throw new IllegalArgumentException("날짜를 YYYY-MM-DD 형식으로 확인해 주세요."); }
        return value;
    }
    public static double number(String value, String label, boolean positive) {
        try { double n = Double.parseDouble(value.trim()); if (!Double.isFinite(n) || n < 0 || n > 1e10 || (positive && n == 0)) throw new Exception(); return n; }
        catch (Exception e) { throw new IllegalArgumentException(label + "의 숫자를 확인해 주세요."); }
    }
    public static long money(String value) {
        try { long n = Long.parseLong(value.trim()); if (n < 0 || n > 1_000_000_000L) throw new Exception(); return n; }
        catch (Exception e) { throw new IllegalArgumentException("비용은 0 이상 10억 이하의 정수로 입력해 주세요."); }
    }
    public static void validate(Entry e) {
        if (!Arrays.asList(TYPES).contains(e.type)) throw new IllegalArgumentException("알 수 없는 기록 유형입니다.");
        required(e.id, "기록 ID"); required(e.vehicleId, "차량 ID"); date(e.date);
        number(Double.toString(e.odometer), "주행거리", false);
        if (e.type.equals(TYPES[0])) { number(Double.toString(e.liters), "주유량", true); if (!Arrays.asList(FUELS).contains(e.fuelType)) throw new IllegalArgumentException("유종을 확인해 주세요."); }
        if (hasCost(e.type)) money(Long.toString(e.cost));
        if (e.type.equals(TYPES[1]) || e.type.equals(TYPES[2])) required(e.item, "항목");
        if (e.type.equals(TYPES[3]) || e.type.equals(TYPES[4])) required(e.text, "내용");
        if (e.type.equals(TYPES[3]) && (!Arrays.asList(CATEGORIES).contains(e.category) || !Arrays.asList(SEVERITIES).contains(e.severity))) throw new IllegalArgumentException("증상 분류와 심각도를 확인해 주세요.");
        e.place = e.place == null ? "" : e.place.trim();
        e.address = e.address == null ? "" : e.address.trim();
        if (e.place.length() > 200 || e.address.length() > 500 || e.text.length() > 10000) throw new IllegalArgumentException("입력 내용이 너무 깁니다.");
        // Intentionally no required validation for place or address.
    }
    public static String normalizeItem(String item) {
        String s = item.trim().replaceAll("\\s+", " ");
        String compact = s.replaceAll("\\s+|[+／/\\\\|,·&-]|및|와|과|그리고|교체|교환|작업", "");
        return compact.equals("엔진오일") || compact.equals("오일필터") || (compact.contains("엔진오일") && compact.contains("오일필터")) ? ITEMS[0] : s;
    }
    public static List<Rule> defaults(String vehicleId) {
        Double[] kms = {8000d,null,10000d,15000d,15000d,20000d,60000d,40000d,40000d,80000d,40000d,null,null,80000d,80000d,50000d};
        Integer[] months = {6,24,null,null,12,24,null,null,null,null,48,12,48,48,60,48};
        List<Rule> result = new ArrayList<>();
        for (int i=0;i<16;i++) { Rule r=new Rule(); r.vehicleId=vehicleId; r.id="default-"+i; r.item=ITEMS[i]; r.intervalKm=kms[i]; r.intervalMonths=months[i]; r.orderIndex=i; result.add(r); }
        return result;
    }
    public static double currentOdometer(Vehicle v, List<Entry> records) { double n=v.odometer; for (Entry e: records) if (!e.type.equals(TYPES[4])) n=Math.max(n,e.odometer); return n; }
    public static Double averageEfficiency(List<Entry> records) {
        List<Entry> fuel = new ArrayList<>(); for (Entry e:records) if(e.type.equals(TYPES[0]))fuel.add(e);
        fuel.sort(Comparator.comparingDouble(e->e.odometer)); double sum=0; int count=0;
        for(int i=1;i<fuel.size();i++){Entry e=fuel.get(i);double km=e.odometer-fuel.get(i-1).odometer;if(km>0&&e.liters>0){sum+=km/e.liters;count++;}}
        return count==0?null:sum/count;
    }
    public static class Due { public Rule rule; public String status="unknown"; public Double remainingKm; public LocalDate dueDate; public double progress; }
    public static List<Due> due(Vehicle v,List<Entry> records,List<Rule> rules) {
        List<Due> result=new ArrayList<>(); double odo=currentOdometer(v,records);LocalDate now=LocalDate.now();
        for(Rule r:rules){if(!r.enabled)continue;Due d=new Due();d.rule=r;Entry last=null;
            for(Entry e:records)if(e.type.equals(TYPES[1])&&normalizeItem(e.item).equals(normalizeItem(r.item))&&(last==null||e.date.compareTo(last.date)>0||(e.date.equals(last.date)&&e.odometer>last.odometer)))last=e;
            if(last!=null){double distance=0,time=0;
                if(r.intervalKm!=null){d.remainingKm=last.odometer+r.intervalKm-odo;distance=(odo-last.odometer)/r.intervalKm*100;}
                if(r.intervalMonths!=null){LocalDate start=LocalDate.parse(last.date);d.dueDate=start.plusMonths(r.intervalMonths);time=100.0*ChronoUnit.DAYS.between(start,now)/Math.max(1,ChronoUnit.DAYS.between(start,d.dueDate));}
                d.progress=Math.max(0,Math.min(100,Math.max(distance,time))); d.status=distance>=100||time>=100?"overdue":d.progress>=90?"soon":"ok";
                if(r.intervalKm==null&&r.intervalMonths==null)d.status="unknown";
            }result.add(d);
        }
        List<String> order=Arrays.asList("overdue","soon","ok","unknown");result.sort(Comparator.comparingInt(d->order.indexOf(d.status)));return result;
    }
}
