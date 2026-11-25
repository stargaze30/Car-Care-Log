package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import java.time.LocalDate;

/**
 * 입력값 검사. 실패하면 화면에 그대로 보여줄 한국어 메시지와 함께
 * IllegalArgumentException을 던집니다.
 */
public final class Validation {
    private Validation() {}

    public static final double MAX_NUMBER = 1e10;
    public static final long MAX_COST = 1_000_000_000L;
    public static final int MAX_PLACE_LENGTH = 200;
    public static final int MAX_ADDRESS_LENGTH = 500;
    public static final int MAX_TEXT_LENGTH = 10000;
    public static final int MAX_INTERVAL_MONTHS = 1200;
    public static final double MAX_OIL_LITERS = 30;
    public static final int MAX_SPEC_LENGTH = 100;

    public static String required(String value, String label) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException(label + "을(를) 입력해 주세요.");
        return trimmed;
    }

    /** YYYY-MM-DD 형식이면서 실제로 있는 날짜인지 (2026-02-29 같은 날짜는 거부). */
    public static String date(String value) {
        boolean valid;
        try {
            valid = value != null
                    && value.matches("\\d{4}-\\d{2}-\\d{2}")
                    && LocalDate.parse(value).toString().equals(value);
        } catch (RuntimeException e) {
            valid = false;
        }
        if (!valid) throw new IllegalArgumentException("날짜를 YYYY-MM-DD 형식으로 확인해 주세요.");
        return value;
    }

    /** 문자열을 0 이상의 숫자로 읽습니다. positive가 true면 0도 거부합니다. */
    public static double number(String value, String label, boolean positive) {
        double parsed;
        try {
            parsed = Double.parseDouble(value.trim());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(label + "의 숫자를 확인해 주세요.");
        }
        return checkNumber(parsed, label, positive);
    }

    public static double checkNumber(double value, String label, boolean positive) {
        if (!Double.isFinite(value) || value < 0 || value > MAX_NUMBER || (positive && value == 0)) {
            throw new IllegalArgumentException(label + "의 숫자를 확인해 주세요.");
        }
        return value;
    }

    /** 비용: 0 이상 10억 이하의 원 단위 정수. */
    public static long money(String value) {
        long parsed;
        try {
            parsed = Long.parseLong(value.trim());
        } catch (RuntimeException e) {
            throw moneyError();
        }
        return checkMoney(parsed);
    }

    public static long checkMoney(long value) {
        if (value < 0 || value > MAX_COST) throw moneyError();
        return value;
    }

    private static IllegalArgumentException moneyError() {
        return new IllegalArgumentException("비용은 0 이상 10억 이하의 정수로 입력해 주세요.");
    }

    /** 교체 주기 개월 수. 빈 문자열이면 null(기간 주기 없음). */
    public static Integer intervalMonths(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        int months;
        try {
            months = Integer.parseInt(value.trim());
        } catch (RuntimeException e) {
            months = -1;
        }
        if (months < 1 || months > MAX_INTERVAL_MONTHS) {
            throw new IllegalArgumentException("기간은 1~" + MAX_INTERVAL_MONTHS + "개월로 입력해 주세요.");
        }
        return months;
    }

    /** 기록 저장 전 검사. 장소명·주소는 앞뒤 공백만 정리하고 비어 있어도 통과합니다. */
    public static void entry(Entry e) {
        if (!RecordType.isKnown(e.type)) throw new IllegalArgumentException("알 수 없는 기록 유형입니다.");
        RecordType type = e.recordType();
        required(e.id, "기록 ID");
        required(e.vehicleId, "차량 ID");
        date(e.date);
        checkNumber(e.odometer, "주행거리", false);

        if (type == RecordType.FUEL) {
            checkNumber(e.liters, "주유량", true);
            if (!Catalog.FUEL_TYPES.contains(e.fuelType)) throw new IllegalArgumentException("유종을 확인해 주세요.");
        }
        if (type.hasCost()) checkMoney(e.cost);
        if (type.hasItem()) required(e.item, "항목");
        if (type.requiresText()) required(e.text, "내용");
        if (type == RecordType.SYMPTOM
                && (!Catalog.SYMPTOM_CATEGORIES.contains(e.category) || !Catalog.SEVERITIES.contains(e.severity))) {
            throw new IllegalArgumentException("증상 분류와 심각도를 확인해 주세요.");
        }

        e.place = e.place == null ? "" : e.place.trim();
        e.address = e.address == null ? "" : e.address.trim();
        if (e.place.length() > MAX_PLACE_LENGTH || e.address.length() > MAX_ADDRESS_LENGTH
                || e.text.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("입력 내용이 너무 깁니다.");
        }
        e.partInfo = e.partInfo == null ? "" : e.partInfo.trim();
        e.oilViscosity = e.oilViscosity == null ? "" : e.oilViscosity.trim();
        e.oilSpec = e.oilSpec == null ? "" : e.oilSpec.trim();
        if (e.partInfo.length() > MAX_PLACE_LENGTH || e.oilViscosity.length() > 40 || e.oilSpec.length() > MAX_PLACE_LENGTH) {
            throw new IllegalArgumentException("부품·오일 정보가 너무 깁니다.");
        }
        if (!Double.isFinite(e.oilLiters) || e.oilLiters < 0 || e.oilLiters > MAX_OIL_LITERS) {
            throw new IllegalArgumentException("오일 주입량은 0~" + (int) MAX_OIL_LITERS + "L로 입력해 주세요.");
        }
        // 장소명·주소는 일부러 필수 검사를 하지 않습니다.
    }

    public static void vehicle(Vehicle v) {
        v.name = required(v.name, "차량명");
        checkNumber(v.odometer, "주행거리", false);
        modelYear(v.modelYear);
        if (!v.registrationDate.isEmpty()) date(v.registrationDate);
    }

    /** 내 차 정보 한 줄: 이름은 필수, 값은 100자 이하. */
    public static void spec(com.carcare.nativeapp.data.entity.VehicleSpec spec) {
        spec.label = required(spec.label, "항목 이름");
        spec.value = spec.value == null ? "" : spec.value.trim();
        if (spec.label.length() > MAX_SPEC_LENGTH || spec.value.length() > MAX_SPEC_LENGTH) {
            throw new IllegalArgumentException("내 차 정보는 100자 이하로 입력해 주세요.");
        }
    }

    public static final int OLDEST_MODEL_YEAR = 1950;

    /** 연식: 0(입력 안 함) 또는 1950 ~ 내년. */
    public static int modelYear(int year) {
        int newest = LocalDate.now().getYear() + 1;
        if (year != 0 && (year < OLDEST_MODEL_YEAR || year > newest)) {
            throw new IllegalArgumentException("연식을 확인해 주세요.");
        }
        return year;
    }

    /** 정비 항목(교체 주기) 저장 전 검사. 항목 이름은 같은 소모품끼리 묶이도록 정규화합니다. */
    public static void rule(Rule r) {
        r.item = required(MaintenanceItems.normalize(r.item == null ? "" : r.item), "소모품 항목");
        if (r.intervalKm != null) checkNumber(r.intervalKm, "거리 주기", true);
        if (r.intervalMonths != null && r.intervalMonths < 1) {
            throw new IllegalArgumentException("기간 주기는 1개월 이상이어야 합니다.");
        }
        // 거리·기간 주기는 둘 다 비워도 됩니다(정비 항목 이름만 추가).
    }
}
