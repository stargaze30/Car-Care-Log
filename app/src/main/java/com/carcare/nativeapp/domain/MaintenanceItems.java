package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Rule;
import java.util.ArrayList;
import java.util.List;

/** 정비 항목 이름, 기본 교체 주기, 항목 드롭다운 목록. */
public final class MaintenanceItems {
    private MaintenanceItems() {}

    public static final String ENGINE_OIL = "엔진오일 및 오일필터";

    /**
     * 새 차량에 들어가는 기본 정비 항목과 교체 주기. null은 "그 기준 없음".
     * 정비 기록 입력창의 항목 드롭다운도 이 목록(+ 사용자가 추가한 항목 + 기타)으로 채워집니다.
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

    public static final String OTHER = "기타";

    /**
     * 정비 기록 입력창의 "항목" 드롭다운 목록: 차량의 정비 항목(관리 탭 순서) + 기타.
     * 수정 중인 기록의 항목이 목록에 없으면(예: 옛 백업, 삭제한 항목) 그 항목도 넣어 줍니다.
     */
    public static List<String> choicesFor(List<Rule> rules, String currentItem) {
        List<Rule> sorted = new ArrayList<>(rules);
        sorted.sort((a, b) -> Integer.compare(a.orderIndex, b.orderIndex));
        java.util.LinkedHashSet<String> items = new java.util.LinkedHashSet<>();
        for (Rule rule : sorted) items.add(normalize(rule.item));
        if (currentItem != null && !currentItem.trim().isEmpty()) items.add(normalize(currentItem));
        items.remove(OTHER);
        items.add(OTHER);
        return new ArrayList<>(items);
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
