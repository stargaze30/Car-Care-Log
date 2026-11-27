package com.carcare.nativeapp.ui.common;

import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.domain.Catalog;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * 화면 표시용 숫자·단위 변환. DB에는 항상 km로 저장하고, 화면에서만 km/mile로 바꿉니다.
 */
public final class Format {
    public static final double KM_PER_MILE = 1.609344;

    private final boolean miles;

    private Format(String unit) {
        this.miles = "mile".equals(unit);
    }

    public static Format of(GarageSnapshot garage) {
        return new Format(garage.prefs.unit);
    }

    public String unit() { return miles ? "mile" : "km"; }

    /** km → 화면 단위 */
    public double toDisplay(double km) { return miles ? km / KM_PER_MILE : km; }

    /** 화면 단위 → km */
    public double toKm(double value) { return miles ? value * KM_PER_MILE : value; }

    /** 예: "18,420 km" */
    public String distance(double km) { return number(toDisplay(km)) + " " + unit(); }

    /** 예: "10.5 km/L", 값이 없으면 "—" */
    public String efficiency(Double kmPerLiter) {
        return kmPerLiter == null ? "—" : number(toDisplay(kmPerLiter)) + " " + unit() + "/L";
    }

    /** 예: "152원/km" */
    public String costPerDistance(double costPerKm) {
        return money(Math.round(miles ? costPerKm * KM_PER_MILE : costPerKm)) + "/" + unit();
    }

    /** 천 단위 쉼표, 소수점 2자리까지. 예: 18,420.5 */
    public static String number(double value) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.KOREA);
        f.setMaximumFractionDigits(2);
        return f.format(value);
    }

    /** 예: "80,000원" */
    public static String money(long won) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(won) + "원";
    }

    /** 기록 카드의 날짜. 올해면 "11월 13일 (목)", 다른 해면 "2025년 11월 13일 (목)". */
    public static String recordDate(String isoDate) {
        try {
            java.time.LocalDate date = java.time.LocalDate.parse(isoDate);
            String day = date.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, Locale.KOREAN);
            String text = date.getMonthValue() + "월 " + date.getDayOfMonth() + "일 (" + day + ")";
            return date.getYear() == java.time.LocalDate.now().getYear() ? text : date.getYear() + "년 " + text;
        } catch (RuntimeException e) {
            return isoDate;
        }
    }

    /** 그래프 눈금용 짧은 금액. 예: 0, 5,000, 2.5만, 30만, 1.2억 */
    /** 예상 날짜. 예: "1월 15일", 올해가 아니면 "2027년 1월 15일" */
    public static String monthDay(java.time.LocalDate date) {
        String text = date.getMonthValue() + "월 " + date.getDayOfMonth() + "일";
        return date.getYear() == java.time.LocalDate.now().getYear() ? text : date.getYear() + "년 " + text;
    }

    public static String shortMoney(long won) {
        if (won >= 100_000_000L) return trimDecimal(won / 100_000_000.0) + "억";
        if (won >= 10_000L) return trimDecimal(won / 10_000.0) + "만";
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(won);
    }

    /** 소수점 한 자리까지, ".0"은 생략. */
    public static String trimDecimal(double value) {
        String text = String.format(Locale.KOREA, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /** 예: "BMW M340i · 2023년식" (연식이 없으면 생략) */
    public static String vehicleDescription(Vehicle v) {
        String brand = Catalog.BRANDS.labelOf(v.logo);
        String text;
        if (v.model.isEmpty()) text = brand;
        else if (v.model.toLowerCase(Locale.ROOT).startsWith(brand.toLowerCase(Locale.ROOT))) text = v.model; // "BMW M340i"처럼 이미 브랜드가 들어 있음
        else text = brand + " " + v.model;
        return v.modelYear == 0 ? text : text + " · " + v.modelYear + "년식";
    }

    /** 입력 칸에 넣을 값. 쉼표 없이, 불필요한 ".0" 없이. 예: 18420 */
    public static String plain(double value) {
        return new BigDecimal(Double.toString(value)).stripTrailingZeros().toPlainString();
    }
}
