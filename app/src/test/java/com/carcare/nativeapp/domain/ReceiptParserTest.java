package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** 가상의 영수증 글(ML Kit가 읽은 줄 모양)로 칸 채우기 규칙을 확인합니다. */
public class ReceiptParserTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-14");
    private static final List<String> ITEMS = Arrays.asList(MaintenanceItems.ENGINE_OIL, "브레이크패드", "와이퍼",
            "타이어 위치교환", "타이어", "에어컨필터", "워셔액", MaintenanceItems.OTHER);

    @Test
    public void garageInvoice_fillsEverything() {
        List<String> lines = Arrays.asList(
                "한빛모터스 정비",
                "사업자번호 123-45-67890",
                "TEL 02-123-4567",
                "일시: 2026-12-10 14:32",
                "차량번호 12가3456  주행거리 45,820 km",
                "엔진오일 교환 (5W-30 API SP) 4.5L   68,000",
                "오일필터   12,000",
                "와이퍼 블레이드   25,000",
                "공급가액   95,455",
                "부가세   9,545",
                "합계   105,000",
                "카드결제   105,000");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals("2026-12-10", r.date);
        assertEquals(105_000, r.cost);
        assertEquals("한빛모터스 정비", r.shop);
        assertEquals(Arrays.asList(MaintenanceItems.ENGINE_OIL, "와이퍼"), r.items);
        assertEquals("5W-30", r.oilViscosity);
        assertEquals("API SP", r.oilSpec);
        assertEquals(4.5, r.oilLiters, 0);
        assertEquals(45_820, r.odometerKm, 0);
        assertEquals(Arrays.asList("날짜", "주행거리", "항목", "비용", "정비소", "오일 정보"), r.foundLabels());
    }

    @Test
    public void cardSlip_shortDate_shopFromLabel_partNumber() {
        List<String> lines = Arrays.asList(
                "신용카드 매출전표",
                "상호: 가람카센터 대표자 김가람",
                "거래일시 26.11.03 09:15:22",
                "브레이크 패드 앞 58101-AB000",
                "승인금액 180,000원",
                "승인번호 30012345");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals("2026-11-03", r.date);
        assertEquals(180_000, r.cost);
        assertEquals("가람카센터", r.shop);
        assertEquals(Arrays.asList("브레이크패드"), r.items);
        assertEquals("58101-AB000", r.partNumber);
        assertEquals(0, r.odometerKm, 0);
    }

    @Test
    public void tireRotation_isNotTire_andCustomItemMatches_andFallbackToLargestAmount() {
        List<String> lines = Arrays.asList(
                "바른타이어 역삼점",
                "2026년 9월 2일",
                "타이어 위치교환 30,000",
                "워셔액 보충 5,000",
                "35,000");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals("2026-09-02", r.date);
        assertEquals(Arrays.asList("타이어 위치교환", "워셔액"), r.items);
        assertEquals(35_000, r.cost); // "합계" 글자가 없으면 가장 큰 금액
        assertEquals("바른타이어 역삼점", r.shop);
        assertTrue(r.oilViscosity.isEmpty() && r.oilLiters == 0);
    }

    @Test
    public void viscosityReadAsLetterO_isFixed() {
        ReceiptParser.Result r = ReceiptParser.parse(Arrays.asList("엔진오일 교환 OW-30 API SP 4.2L 72,000"), ITEMS, TODAY);
        assertEquals("0W-30", r.oilViscosity);
        assertEquals(4.2, r.oilLiters, 0);
    }

    @Test
    public void ignoresFutureDates_phoneNumbers_andVat() {
        List<String> lines = Arrays.asList("2027-05-01 예약", "TEL 010-1234-5678", "부가세 9,000", "합계 99,000");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals("", r.date);
        assertEquals(99_000, r.cost);
        assertTrue(ReceiptParser.parse(Arrays.asList("감사합니다"), ITEMS, TODAY).isEmpty());
    }
}
