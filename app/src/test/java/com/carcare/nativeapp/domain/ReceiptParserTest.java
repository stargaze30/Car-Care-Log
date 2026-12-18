package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
    public void tireRotation_isNotTire_andCustomItemMatches_andNoTotalKeyword_leavesCostEmpty() {
        List<String> lines = Arrays.asList(
                "바른타이어 역삼점",
                "2026년 9월 2일",
                "타이어 위치교환 30,000",
                "워셔액 보충 5,000",
                "35,000");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals("2026-09-02", r.date);
        assertEquals(Arrays.asList("타이어 위치교환", "워셔액"), r.items);
        assertEquals(0, r.cost); // "합계" 글자가 없으면 비워 두고
        assertEquals(Arrays.asList(35_000L, 30_000L, 5_000L), r.costChoices); // 눌러서 고를 후보만
        assertEquals("바른타이어 역삼점", r.shop);
        assertTrue(r.oilViscosity.isEmpty() && r.oilLiters == 0);
    }

    @Test
    public void cost_ignoresCardPlateAndPartNumbers_withoutTotalKeyword() {
        // 예전에는 "합계"가 없으면 가장 큰 숫자를 골라 카드번호·부품번호·차량번호 조각이 비용에 들어갔음
        List<String> lines = Arrays.asList(
                "가람카센터",
                "2026-12-12 10:31",
                "차량번호 12가 3456",
                "카드 9411-****-****-1234",
                "에어컨필터 97133-F2000 25,000",
                "공임 10,000원",
                "승인 74120395");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals(0, r.cost);
        assertFalse(r.foundLabels().contains("비용"));
        assertEquals(Arrays.asList(25_000L, 10_000L), r.costChoices);
    }

    @Test
    public void totalOnNextLine_onlyWhenThatLineIsJustAnAmount() {
        assertEquals(93_000, ReceiptParser.parse(Arrays.asList("합 계", "93,000원", "감사합니다"), ITEMS, TODAY).cost);
        // 다음 줄이 다른 내용이면 그 숫자를 가져오지 않음
        assertEquals(0, ReceiptParser.parse(Arrays.asList("합계", "엔진오일 68,000"), ITEMS, TODAY).cost);
    }

    @Test
    public void costChoices_putFoundTotalFirst() {
        List<String> lines = Arrays.asList("엔진오일 68,000", "와이퍼 25,000", "부가세 8,454", "결제금액 93,000");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals(93_000, r.cost);
        assertEquals(Arrays.asList(93_000L, 68_000L, 25_000L), r.costChoices); // 부가세는 후보에서도 뺌
    }

    @Test
    public void date_prefersTransactionLine_andIgnoresNumbersThatLookLikeDates() {
        // 영수증 번호·안내 문구 속 숫자를 날짜로 읽어 "2026-01-01"이 되던 경우
        List<String> lines = Arrays.asList(
                "No.12026-01-01-0042",
                "가람카센터",
                "2026.01.01부터 공임 단가 변경",
                "거래일시 2026/12/13 15:02");
        assertEquals("2026-12-13", ReceiptParser.parse(lines, ITEMS, TODAY).date);
        assertEquals("2026-12-10", ReceiptParser.parse(Arrays.asList("일시 2026-12-1014:32"), ITEMS, TODAY).date); // 시각이 붙어 읽힘
        assertEquals("2026-12-13", ReceiptParser.parse(Arrays.asList("2026년 12월 13일 (일)"), ITEMS, TODAY).date);
        assertEquals("", ReceiptParser.parse(Arrays.asList("2026-12.13"), ITEMS, TODAY).date); // 구분 기호가 섞이면 날짜 아님
        assertEquals("", ReceiptParser.parse(Arrays.asList("TEL 031-26-1-12"), ITEMS, TODAY).date);
    }

    // 아래 두 테스트는 실제 영수증 사진을 기기(ML Kit)로 읽은 줄 그대로 (이름·전화·계좌·번호는 바꿈, 글자 인식 오타는 그대로)

    @Test
    public void realCardSlip_saleAmount_compactApprovalTime_supplierName() {
        List<String> lines = Arrays.asList(
                "신용카드 승인 매출 전표",
                "공급자명 가람모터스(주) 교대센터",
                "사업자등록번호  1234567890",
                "대표자/전화번호  홍길동/02-000-0000",
                "공급자주소  서울특별시 서초구 사임당로",
                "주문번호  TOSS 202 60911",
                "거래구분  일시불",
                "승인일시  20260911162438",
                "승인번호  31155882",
                "과세금액  295,278",
                "부가세금액  29,528",
                "판매금액  324,806",
                "가맹검  토스페이먼츠",
                "사업자번호  411-86-01799",
                "대표자/전화번호  김철수/1544-0000");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals(324_806, r.cost);
        assertEquals("2026-09-11", r.date);
        assertEquals("가람모터스 교대센터", r.shop);
    }

    @Test
    public void realEstimate_vatIncludedTotalWhenTotalLabelIsBlurred_notSubTotal() {
        List<String> lines = Arrays.asList(
                "자동차 점검 정비 견적서",
                "BMW Service",
                "[별지 제로의 3서식  Estimote no.  ET2609000494",
                "Document Dote  2026-09-11",
                "사업자 등번호 | 13-88-00000  정비업 등록번호 01-1123-000000",
                "업체명(대표자)  가람모터스(주) 홍길동  (전화번호)  02-000-0000",
                "주소  서울 서초구 사임당로 22  (Fox)",
                "아려와 같이 견적합니다.  (계좌번호) 하나은행 Z199-0000-0000-04 가람모터스주)",
                "부품내역  DIC  공임  합계",
                "견적내용",
                "코드  수량/FRU  단가  계",
                "서비스 표준병위  0OXXXO0X  2.00  14,600  29,200  29,200  29,200",
                "연진오일 서비스(유상교판 셋딩 0oxooo  14,600",
                "3.00  43,800  43,800  43,800",
                "BMW TwinPowe OW12  A 830000X  6.75  27,730  187,178  187,178",
                "Set oil-filt  A 11XXX0X  1.00  35,100  35,100  35,100",
                "Sub-Total  295,278  295,278",
                "구분(보험일반)  부품  공임  부가가치세  액",        // "총액"이 "액"으로 읽힘
                "일반  222,278  73,000  295,278  29,528  324,806",
                "2026년 09월 일",
                "2.본 견적서는 교부일로부터 1개월간 유효합니다 .");
        ReceiptParser.Result r = ReceiptParser.parse(lines, ITEMS, TODAY);
        assertEquals(324_806, r.cost);                     // 295,278(Sub-Total, 부가세 전)이 아님
        assertEquals("2026-09-11", r.date);
        assertEquals("가람모터스", r.shop);                 // 대표자 이름은 뺌
        assertEquals(Arrays.asList(MaintenanceItems.ENGINE_OIL), r.items); // "연진오일"
        assertEquals("0W-12", r.oilViscosity);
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
