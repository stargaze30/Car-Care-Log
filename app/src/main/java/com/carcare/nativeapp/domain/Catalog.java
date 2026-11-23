package com.carcare.nativeapp.domain;

/**
 * 앱 전체에서 쓰는 선택지 목록. key는 DB·백업에 저장되므로 바꾸지 말고, label만 고치세요.
 * 새 선택지는 목록 중간에 넣어도 되지만 key는 한 번 정하면 바꾸지 마세요.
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

    /** 차량 브랜드. 국산 먼저, 그다음 수입. 브랜드별 차종 자동완성은 VehicleModels. */
    public static final ChoiceList BRANDS = new ChoiceList(
            // 국산
            new Choice("hyundai", "현대"),
            new Choice("kia", "기아"),
            new Choice("genesis", "제네시스"),
            new Choice("chevrolet", "쉐보레"),
            new Choice("renault", "르노코리아"),
            new Choice("kgm", "KG모빌리티(쌍용)"),
            // 수입
            new Choice("bmw", "BMW"),
            new Choice("mercedes", "메르세데스-벤츠"),
            new Choice("audi", "아우디"),
            new Choice("volkswagen", "폭스바겐"),
            new Choice("porsche", "포르쉐"),
            new Choice("mini", "MINI"),
            new Choice("volvo", "볼보"),
            new Choice("lexus", "렉서스"),
            new Choice("toyota", "토요타"),
            new Choice("honda", "혼다"),
            new Choice("tesla", "테슬라"),
            new Choice("ford", "포드"),
            new Choice("jeep", "지프"),
            new Choice("land_rover", "랜드로버"),
            new Choice("lincoln", "링컨"),
            new Choice("cadillac", "캐딜락"),
            new Choice("peugeot", "푸조"),
            new Choice("polestar", "폴스타"),
            new Choice("byd", "BYD"),
            new Choice("nissan", "닛산"),
            new Choice("infiniti", "인피니티"),
            new Choice("jaguar", "재규어"),
            new Choice("maserati", "마세라티"),
            new Choice("bentley", "벤틀리"),
            new Choice("rolls_royce", "롤스로이스"),
            new Choice("ferrari", "페라리"),
            new Choice("lamborghini", "람보르기니"),
            new Choice("other", "기타"));
    /** 백업에 브랜드가 없거나 모르는 값일 때. */
    public static final String UNKNOWN_BRAND = "other";

    public static final ChoiceList DISTANCE_UNITS = new ChoiceList(
            new Choice("km", "km"),
            new Choice("mile", "mile"));

    public static final ChoiceList THEMES = new ChoiceList(
            new Choice("system", "기기 설정에 따라감"),
            new Choice("light", "라이트"),
            new Choice("dark", "다크"));
}
