package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Rule;
import java.util.ArrayList;
import java.util.List;

/** 정비 항목 이름과 기본 교체 주기. */
public final class MaintenanceItems {
    private MaintenanceItems() {}

    public static final String ENGINE_OIL = "엔진오일 및 오일필터";

    /** 정비 항목 입력 칸의 자동완성 목록. */
    public static final String[] NAMES = {
            ENGINE_OIL, "브레이크액", "타이어 위치교환", "에어필터", "에어컨필터", "마이크로필터",
            "연료필터", "점화플러그", "브레이크패드", "브레이크디스크", "타이어", "와이퍼",
            "배터리", "냉각수", "미션오일", "디퍼렌셜오일", "기타"};

    /**
     * 새 차량에 들어가는 기본 교체 주기. null은 "그 기준 없음".
     * 항목 이름은 NAMES와 같은 순서입니다("기타" 제외).
     */
    private static final Object[][] DEFAULT_INTERVALS = {
            //  항목                 km        개월
            {ENGINE_OIL,        8000d,  6},
            {"브레이크액",         null,   24},
            {"타이어 위치교환",     10000d, null},
            {"에어필터",          15000d, null},
            {"에어컨필터",         15000d, 12},
            {"마이크로필터",        20000d, 24},
            {"연료필터",          60000d, null},
            {"점화플러그",         40000d, null},
            {"브레이크패드",        40000d, null},
            {"브레이크디스크",      80000d, null},
            {"타이어",            40000d, 48},
            {"와이퍼",            null,   12},
            {"배터리",            null,   48},
            {"냉각수",            80000d, 48},
            {"미션오일",          80000d, 60},
            {"디퍼렌셜오일",        50000d, 48},
    };

    /** 같은 소모품을 다르게 적어도 한 항목으로 묶습니다. 예: "엔진오일 교체", "오일필터" → 엔진오일 및 오일필터. */
    public static String normalize(String item) {
        String trimmed = item.trim().replaceAll("\\s+", " ");
        String compact = trimmed.replaceAll("\\s+|[+／/\\\\|,·&-]|및|와|과|그리고|교체|교환|작업", "");
        boolean isEngineOil = compact.equals("엔진오일")
                || compact.equals("오일필터")
                || (compact.contains("엔진오일") && compact.contains("오일필터"));
        return isEngineOil ? ENGINE_OIL : trimmed;
    }

    public static List<Rule> defaultRules(String vehicleId) {
        List<Rule> rules = new ArrayList<>();
        for (int i = 0; i < DEFAULT_INTERVALS.length; i++) {
            Object[] row = DEFAULT_INTERVALS[i];
            Rule rule = new Rule();
            rule.vehicleId = vehicleId;
            rule.id = "default-" + i;
            rule.item = (String) row[0];
            rule.intervalKm = (Double) row[1];
            rule.intervalMonths = (Integer) row[2];
            rule.orderIndex = i;
            rules.add(rule);
        }
        return rules;
    }
}
