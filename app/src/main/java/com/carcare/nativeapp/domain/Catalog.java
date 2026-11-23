package com.carcare.nativeapp.domain;

/**
 * 앱 전체에서 쓰는 선택지 목록. key는 DB·백업에 저장되므로 바꾸지 말고, label만 고치세요.
 * 새 선택지는 목록 끝에 추가하는 것이 안전합니다.
 */
public final class Catalog {
    private Catalog() {}

    public static final ChoiceList FUEL_TYPES = new ChoiceList(
            new Choice("premium", "고급유"),
            new Choice("regular", "일반유"),
            new Choice("diesel", "경유"),
            new Choice("other", "기타"));

    public static final ChoiceList SEVERITIES = new ChoiceList(
            new Choice("low", "낮음"),
            new Choice("medium", "보통"),
            new Choice("high", "높음"));

    public static final ChoiceList SYMPTOM_CATEGORIES = ChoiceList.sameKeyAndLabel(
            "엔진", "미션", "브레이크", "서스펜션", "소음", "진동", "전자장비", "기타");
    public static final String DEFAULT_SYMPTOM_CATEGORY = "기타";

    public static final ChoiceList BRANDS = new ChoiceList(
            new Choice("bmw", "BMW"),
            new Choice("volkswagen", "Volkswagen"),
            new Choice("hyundai", "현대"),
            new Choice("kia", "기아"));
    public static final String DEFAULT_BRAND = "bmw";

    public static final ChoiceList DISTANCE_UNITS = new ChoiceList(
            new Choice("km", "km"),
            new Choice("mile", "mile"));

    public static final ChoiceList THEMES = new ChoiceList(
            new Choice("system", "기기 설정에 따라감"),
            new Choice("light", "라이트"),
            new Choice("dark", "다크"));
}
