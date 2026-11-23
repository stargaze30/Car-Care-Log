package com.carcare.nativeapp.domain;

import java.util.HashMap;
import java.util.Map;

/**
 * 브랜드별 대표 차종 (차종 입력 칸의 자동완성용). 목록에 없는 차종도 직접 입력할 수 있으므로
 * 모든 차종을 넣을 필요는 없습니다. 목록이 없는 브랜드는 자동완성 없이 직접 입력합니다.
 */
public final class VehicleModels {
    private VehicleModels() {}

    private static final Map<String, String[]> BY_BRAND = new HashMap<>();

    static {
        put("hyundai", "아반떼", "아반떼 N", "쏘나타", "그랜저", "캐스퍼", "베뉴", "코나", "투싼", "싼타페",
                "팰리세이드", "스타리아", "포터", "아이오닉 5", "아이오닉 6", "아이오닉 9", "넥쏘", "i30", "벨로스터 N");
        put("kia", "모닝", "레이", "K3", "K5", "K8", "K9", "스팅어", "니로", "셀토스", "스포티지", "쏘렌토",
                "모하비", "카니발", "봉고", "EV3", "EV6", "EV9");
        put("genesis", "G70", "G80", "G90", "GV60", "GV70", "GV80");
        put("chevrolet", "스파크", "트랙스", "트레일블레이저", "말리부", "이쿼녹스", "트래버스", "타호", "콜로라도", "볼트 EV");
        put("renault", "SM6", "QM6", "XM3", "아르카나", "그랑 콜레오스", "마스터");
        put("kgm", "티볼리", "코란도", "토레스", "액티언", "렉스턴", "렉스턴 스포츠");
        put("bmw", "1시리즈", "2시리즈", "3시리즈", "4시리즈", "5시리즈", "7시리즈", "8시리즈",
                "X1", "X2", "X3", "X4", "X5", "X6", "X7", "Z4", "M2", "M3", "M340i", "M4", "M5",
                "i4", "i5", "i7", "iX", "iX3");
        put("mercedes", "A-클래스", "C-클래스", "E-클래스", "S-클래스", "CLA", "CLE", "GLA", "GLB", "GLC",
                "GLE", "GLS", "G-클래스", "EQA", "EQB", "EQE", "EQS", "AMG GT");
        put("audi", "A3", "A4", "A5", "A6", "A7", "A8", "Q2", "Q3", "Q5", "Q7", "Q8", "Q4 e-tron", "e-tron GT", "RS 3", "S4");
        put("volkswagen", "골프", "골프 GTI", "제타", "파사트", "아테온", "티구안", "투아렉", "ID.4");
        put("porsche", "911", "718 박스터", "718 카이맨", "파나메라", "카이엔", "마칸", "타이칸");
        put("mini", "쿠퍼", "쿠퍼 S", "컨트리맨", "클럽맨", "JCW");
        put("volvo", "S60", "S90", "V60", "V90", "XC40", "XC60", "XC90", "EX30");
        put("lexus", "ES", "IS", "LS", "NX", "RX", "UX", "LX");
        put("toyota", "캠리", "프리우스", "라브4", "크라운", "시에나", "하이랜더", "GR86");
        put("honda", "어코드", "시빅", "CR-V", "파일럿", "오딧세이");
        put("tesla", "모델 3", "모델 Y", "모델 S", "모델 X");
        put("ford", "머스탱", "익스플로러", "브롱코", "레인저");
        put("jeep", "랭글러", "그랜드 체로키", "컴패스", "레니게이드", "글래디에이터");
        put("land_rover", "디펜더", "디스커버리", "레인지로버", "레인지로버 스포츠", "레인지로버 벨라", "레인지로버 이보크");
    }

    private static void put(String brand, String... models) {
        BY_BRAND.put(brand, models);
    }

    /** 브랜드 key의 대표 차종. 없으면 빈 배열. */
    public static String[] forBrand(String brandKey) {
        String[] models = BY_BRAND.get(brandKey);
        return models == null ? new String[0] : models.clone();
    }

    /** 테스트용: 목록이 있는 브랜드 key들. */
    static Iterable<String> brandsWithModels() {
        return BY_BRAND.keySet();
    }
}
