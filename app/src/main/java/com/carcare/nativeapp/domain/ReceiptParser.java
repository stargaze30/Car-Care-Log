package com.carcare.nativeapp.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 영수증 글자(ML Kit가 읽은 줄들)에서 정비 기록 칸을 골라냅니다 (차별점 D).
 * 화면·안드로이드 코드 없이 규칙만 있어서 단위 테스트로 확인합니다(ReceiptParserTest).
 *
 * <p>찾는 것: 날짜, 총 결제금액, 정비소 이름, 정비 항목(앱의 항목 목록과 단어 맞추기),
 * 엔진오일 점도·규격·주입량, 부품번호, 주행거리. 못 찾은 칸은 비워 두고, 사용자가 확인한 뒤 저장합니다.
 * 항목이 여러 개여도 금액은 영수증 총액 하나만 씁니다(항목별로 나누지 않음).
 *
 * <p>금액은 틀리게 채우는 것보다 비워 두는 편이 낫기 때문에, "결제금액·합계" 같은 글자가 붙은 숫자만 비용으로 씁니다.
 * 그런 줄이 없으면 비용은 비워 두고, 영수증에서 돈처럼 보이는 숫자들을 {@link Result#costChoices}로 돌려줘
 * 사용자가 눌러서 고르게 합니다.
 */
public final class ReceiptParser {
    private ReceiptParser() {}

    public static final int MAX_COST_CHOICES = 4;

    /** 영수증에서 읽은 값. 못 찾은 칸은 빈 문자열 또는 0. */
    public static final class Result {
        /** YYYY-MM-DD */
        public String date = "";
        public long cost;
        public String shop = "";
        /** 찾은 정비 항목 (영수증에 나온 순서, 앱의 항목 이름으로) */
        public final List<String> items = new ArrayList<>();
        public String oilViscosity = "";
        public String oilSpec = "";
        public double oilLiters;
        public String partNumber = "";
        public double odometerKm;
        /**
         * 비용 후보 (화면에서 눌러 고르는 버튼). 비용을 찾았으면 그 금액이 맨 앞, 나머지는 큰 금액부터, 최대 {@link #MAX_COST_CHOICES}개.
         * 쉼표가 있거나 "원"이 붙은 1,000원 이상의 숫자만 (전화·사업자·카드·부품번호, 부가세 줄은 뺌).
         */
        public final List<Long> costChoices = new ArrayList<>();

        /** 화면 안내용: 채운 칸 이름. 예: [날짜, 비용, 정비소, 항목] */
        public List<String> foundLabels() {
            List<String> labels = new ArrayList<>();
            if (!date.isEmpty()) labels.add("날짜");
            if (odometerKm > 0) labels.add("주행거리");
            if (!items.isEmpty()) labels.add("항목");
            if (cost > 0) labels.add("비용");
            if (!shop.isEmpty()) labels.add("정비소");
            if (!oilViscosity.isEmpty() || !oilSpec.isEmpty() || oilLiters > 0) labels.add("오일 정보");
            if (!partNumber.isEmpty()) labels.add("부품번호");
            return labels;
        }

        public boolean isEmpty() {
            return foundLabels().isEmpty();
        }
    }

    /** 정비 항목별로 영수증에 자주 쓰이는 다른 이름 (띄어쓰기 없이 비교). */
    private static final Map<String, String[]> ALIASES = new LinkedHashMap<>();

    static {
        ALIASES.put(MaintenanceItems.ENGINE_OIL, new String[]{"엔진오일", "진오일", "오일교환", "오일필터", "합성유", "엔진오일필터"});
        ALIASES.put("브레이크액", new String[]{"브레이크액", "브레이크오일", "브레이크플루이드"});
        ALIASES.put("타이어 위치교환", new String[]{"위치교환", "로테이션"});
        ALIASES.put("에어필터", new String[]{"에어필터", "에어클리너", "에어크리너", "공기필터"});
        ALIASES.put("에어컨필터", new String[]{"에어컨필터", "항균필터", "캐빈필터", "실내필터"});
        ALIASES.put("마이크로필터", new String[]{"마이크로필터"});
        ALIASES.put("연료필터", new String[]{"연료필터"});
        ALIASES.put("점화플러그", new String[]{"점화플러그", "스파크플러그"});
        ALIASES.put("브레이크패드", new String[]{"브레이크패드", "패드교환", "앞패드", "뒤패드", "브레이크라이닝"});
        ALIASES.put("브레이크디스크", new String[]{"브레이크디스크", "디스크로터", "로터교환"});
        ALIASES.put("타이어", new String[]{"타이어"});
        ALIASES.put("와이퍼", new String[]{"와이퍼"});
        ALIASES.put("배터리", new String[]{"배터리", "밧데리", "밧테리"});
        ALIASES.put("냉각수", new String[]{"냉각수", "부동액"});
        ALIASES.put("미션오일", new String[]{"미션오일", "변속기오일", "ATF"});
        ALIASES.put("디퍼렌셜오일", new String[]{"디퍼렌셜오일", "데후오일", "디프오일"});
    }

    /** 결제 총액 줄 (먼저 찾은 것을 씀). */
    private static final String[] PAID_KEYWORDS = {"결제금액", "승인금액", "청구금액", "받을금액", "받은금액", "결제액", "카드결제", "판매금액", "거래금액", "이용금액"};
    /** 합계 줄 (여러 개면 가장 큰 금액). */
    private static final String[] TOTAL_KEYWORDS = {"합계", "총액", "총금액", "총계", "TOTAL"};
    /** 금액처럼 보이지만 총액이 아닌 줄. */
    private static final String[] NOT_TOTAL = {"부가세", "공급가", "과세", "면세", "할인", "포인트", "거스름", "잔액", "소계", "SUB"};
    /** 숫자가 있어도 금액이 아닌 줄 (사업자번호·전화·카드번호 등). */
    private static final String[] NOT_AMOUNT = {"사업자", "TEL", "전화", "☎", "카드번호", "승인번호", "번호", "주행", "KM"};
    /** 정비소 이름이 아닌 머리말 줄. */
    private static final String[] NOT_SHOP = {"영수증", "전표", "매출", "신용", "카드", "고객", "사업자", "주소", "TEL", "전화",
            "일시", "날짜", "거래", "명세서", "견적", "대표", "주행", "합계", "금액", "감사", "환영", "안녕"};
    /** 정비소 이름에 흔한 말. 있으면 그 줄을 먼저 고름. */
    private static final String[] SHOP_HINTS = {"정비", "모터스", "카센터", "오토", "타이어", "공업사", "서비스", "자동차", "카케어", "점"};

    /**
     * 2026-12-13 / 2026.12.13 / 2026/12/13 / 2026년 12월 13일. 두 구분 기호가 같아야 하고, 앞뒤가 다른 숫자에 붙어 있으면 날짜가 아님
     * (영수증 번호 "No.12026-01-01…" 같은 숫자를 날짜로 읽지 않게). 날짜 바로 뒤에 시각이 붙어 읽힌 "2026-12-1014:32"는 받습니다.
     */
    private static final Pattern FULL_DATE = Pattern.compile(
            "(?<![\\d\\-./])(20\\d{2})\\s*(?:([.\\-/])\\s*(\\d{1,2})\\s*\\2|년\\s*(\\d{1,2})\\s*월)\\s*(\\d{1,2})(?=$|[^\\d\\-./]|\\d{1,2}:\\d{2})");
    private static final Pattern SHORT_DATE = Pattern.compile("(?<![\\d\\-./])(\\d{2})([.\\-/])(\\d{1,2})\\2(\\d{1,2})(?![\\d\\-./])");
    /** "승인일시 20260911162438"처럼 구분 기호 없이 붙은 날짜(+시각). 날짜 글자가 붙은 줄에서만 봄. */
    private static final Pattern COMPACT_DATE = Pattern.compile("(?<!\\d)(20\\d{2})(\\d{2})(\\d{2})(?:\\d{4}|\\d{6})?(?!\\d)");
    /** 거래 날짜가 적힌 줄 (먼저 찾아봄). */
    private static final String[] DATE_KEYWORDS = {"일시", "일자", "날짜", "거래일", "판매일", "승인일", "결제일", "입고", "출고", "DATE"};
    private static final Pattern TIME = Pattern.compile("\\d{1,2}:\\d{2}(:\\d{2})?");
    private static final Pattern AMOUNT = Pattern.compile("(?<![\\d.,])(\\d{1,3}(?:,\\d{3})+|\\d{4,8})(?![\\d,])");
    /** 0W-30 등. 글자 인식이 숫자 0을 영문 O로 읽는 경우(OW-30)도 받습니다. */
    private static final Pattern VISCOSITY = Pattern.compile("(?i)(?<![0-9A-Z])(0|O|5|10|15|20)\\s*W\\s*[-–]?\\s*(\\d{2})(?!\\d)");
    private static final Pattern[] OIL_SPECS = {
            Pattern.compile("(?i)API\\s*S[A-Z](?![A-Z])"),
            Pattern.compile("(?i)ACEA\\s*[ABC]\\d(?:/[ABC]\\d)?"),
            Pattern.compile("(?i)dexos\\s*\\d?"),
            Pattern.compile("(?i)(?:BMW\\s*)?LL-?\\s*0\\d"),
            Pattern.compile("(?i)MB\\s*\\d{3}\\.\\d{1,2}"),
    };
    private static final Pattern LITERS = Pattern.compile("(?<![\\d.])(\\d{1,2}(?:\\.\\d)?)\\s*(?:L|ℓ|리터)(?![A-Za-z])");
    private static final Pattern PART_NUMBER = Pattern.compile("(?<![0-9A-Z])\\d{5}-[0-9A-Z]{5}(?![0-9A-Z])");
    private static final Pattern ODOMETER_NUMBER = Pattern.compile("(?<![\\d,])(\\d{1,3}(?:,\\d{3})+|\\d{3,7})(?![\\d,])");

    /**
     * @param lines      영수증 글 (위에서 아래 순서로 한 줄씩)
     * @param knownItems 정비 기록 창의 항목 목록 (MaintenanceItems.choicesFor) — 여기 있는 이름만 고름
     */
    public static Result parse(List<String> lines, List<String> knownItems, LocalDate today) {
        List<String> clean = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.replace(' ', ' ').trim().replaceAll("\\s+", " ");
            if (!trimmed.isEmpty()) clean.add(trimmed);
        }
        Result r = new Result();
        r.date = findDate(clean, today);
        r.cost = findTotal(clean);
        r.costChoices.addAll(costChoices(clean, r.cost));
        r.shop = findShop(clean);
        findItems(clean, knownItems, r.shop, r.items);
        findOil(clean, r);
        r.odometerKm = findOdometer(clean);
        for (String line : clean) {
            Matcher m = PART_NUMBER.matcher(line.toUpperCase(Locale.ROOT));
            if (m.find()) {
                r.partNumber = m.group();
                break;
            }
        }
        return r;
    }

    // ---------------------------------------------------------------- 날짜

    /** "거래일시" 같은 줄의 날짜를 먼저, 없으면 위에서부터 처음 나온 날짜. */
    static String findDate(List<String> lines, LocalDate today) {
        List<String> keywordLines = new ArrayList<>();
        for (String line : lines) if (containsAny(compact(line), DATE_KEYWORDS)) keywordLines.add(line);
        String found = firstDate(keywordLines, today);
        if (!found.isEmpty()) return found;
        for (String line : keywordLines) {
            Matcher m = COMPACT_DATE.matcher(line);
            while (m.find()) {
                LocalDate d = date(m.group(1), m.group(2), m.group(3), today);
                if (d != null) return d.toString();
            }
        }
        return firstDate(lines, today);
    }

    private static String firstDate(List<String> lines, LocalDate today) {
        for (String line : lines) {
            Matcher full = FULL_DATE.matcher(line);
            while (full.find()) {
                String month = full.group(3) != null ? full.group(3) : full.group(4);
                LocalDate d = date(full.group(1), month, full.group(5), today);
                if (d != null) return d.toString();
            }
        }
        for (String line : lines) {
            Matcher shortDate = SHORT_DATE.matcher(line);
            while (shortDate.find()) {
                LocalDate d = date("20" + shortDate.group(1), shortDate.group(3), shortDate.group(4), today);
                if (d != null) return d.toString();
            }
        }
        return "";
    }

    private static LocalDate date(String year, String month, String day, LocalDate today) {
        try {
            LocalDate d = LocalDate.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day));
            return d.getYear() >= 2000 && !d.isAfter(today.plusDays(1)) ? d : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- 금액

    /** 결제금액 → 합계 순서로, 그런 글자가 붙은 금액만. 없으면 0 (비워 둠). */
    static long findTotal(List<String> lines) {
        // 1) "결제금액" 같은 줄 — 먼저 나온 것
        for (int i = 0; i < lines.size(); i++) {
            if (containsAny(compact(lines.get(i)), PAID_KEYWORDS) && !containsAny(compact(lines.get(i)), NOT_TOTAL)) {
                long amount = amountNear(lines, i);
                if (amount > 0) return amount;
            }
        }
        // 2) 공급가 + 부가세(공급가의 10%) = 합계인 세 금액이 있으면 그 합계
        //    ("총액" 글자가 흐리게 찍히거나 표 머리줄과 금액 줄이 떨어져 있는 견적서·명세서)
        long withVat = vatIncludedTotal(lines);
        if (withVat > 0) return withVat;
        // 3) "합계" 줄 — 여러 개면 가장 큰 것 ("Sub-Total"·"소계"는 부가세 전이라 뺌)
        long best = 0;
        for (int i = 0; i < lines.size(); i++) {
            String c = compact(lines.get(i));
            if (containsAny(c, TOTAL_KEYWORDS) && !containsAny(c, NOT_TOTAL)) best = Math.max(best, amountNear(lines, i));
        }
        // 4) 아무 숫자나 가장 큰 것을 고르면 카드번호·차량번호 같은 엉뚱한 숫자가 들어가므로 하지 않음
        return best;
    }

    /**
     * 그 줄의 마지막 금액. 그 줄에 금액이 없으면, 바로 다음 줄이 금액만 있는 줄일 때 그 금액
     * (예: "합계" / "93,000원"처럼 두 줄로 읽힌 경우). 다음 줄이 다른 내용이면 쓰지 않습니다.
     */
    private static long amountNear(List<String> lines, int index) {
        List<Long> here = amounts(lines.get(index));
        if (!here.isEmpty()) return here.get(here.size() - 1);
        if (index + 1 < lines.size()) {
            String next = lines.get(index + 1);
            List<Long> amounts = amounts(next);
            if (amounts.size() == 1 && AMOUNT.matcher(next).replaceAll("").replaceAll("[\\s원₩W:：*]", "").isEmpty()) {
                return amounts.get(0);
            }
        }
        return 0;
    }

    /** 돈처럼 보이는 숫자: "93,000" 또는 "93000원". */
    private static final Pattern MONEY = Pattern.compile(
            "(?<![\\d.,])(\\d{1,3}(?:,\\d{3})+)(?![\\d,])|(?<![\\d.,])(\\d{4,8})\\s*원");
    /** 하이픈·별표로 이어진 번호 (전화·사업자·카드·부품번호). */
    private static final Pattern DASHED_NUMBER = Pattern.compile("[\\d*]+(?:\\s?[-–]\\s?[\\d*A-Z]+)+");

    /** 공급가 X, 부가세 V(X의 9.5~10.5%), 합계 X+V가 모두 영수증에 있으면 X+V. 없으면 0. */
    static long vatIncludedTotal(List<String> lines) {
        List<Long> money = money(lines, false);
        for (long total : money) {
            for (long vat : money) {
                long supply = total - vat;
                if (vat >= 100 && money.contains(supply) && vat * 1000 >= supply * 95 && vat * 1000 <= supply * 105) {
                    return total;
                }
            }
        }
        return 0;
    }

    /** 화면에서 골라 넣을 금액 후보. */
    static List<Long> costChoices(List<String> lines, long cost) {
        List<Long> found = money(lines, true);
        List<Long> result = new ArrayList<>();
        if (cost > 0) result.add(cost);
        for (Long value : found) {
            if (result.size() == MAX_COST_CHOICES) break;
            if (!result.contains(value)) result.add(value);
        }
        return result;
    }

    /** 돈처럼 보이는 숫자들 (큰 것부터). 번호 줄은 빼고, skipNotTotal이면 부가세·공급가 줄도 뺌. */
    private static List<Long> money(List<String> lines, boolean skipNotTotal) {
        List<Long> found = new ArrayList<>();
        for (String line : lines) {
            String c = compact(line);
            if ((skipNotTotal && containsAny(c, NOT_TOTAL)) || containsAny(c, NOT_AMOUNT)) continue;
            String text = DASHED_NUMBER.matcher(line.toUpperCase(Locale.ROOT)).replaceAll(" ");
            text = NUMBER_BEFORE_KM.matcher(text).replaceAll(" ");
            Matcher m = MONEY.matcher(text);
            while (m.find()) {
                String digits = m.group(1) != null ? m.group(1) : m.group(2);
                long value = Long.parseLong(digits.replace(",", ""));
                if (value >= 1_000 && value <= 50_000_000 && !found.contains(value)) found.add(value);
            }
        }
        found.sort((a, b) -> Long.compare(b, a));
        return found;
    }

    /** 줄 안의 금액들 (날짜·시각은 빼고, 100원 ~ 5천만 원). */
    static List<Long> amounts(String line) {
        String withoutDates = TIME.matcher(SHORT_DATE.matcher(FULL_DATE.matcher(line).replaceAll(" ")).replaceAll(" "))
                .replaceAll(" ");
        List<Long> result = new ArrayList<>();
        Matcher m = AMOUNT.matcher(withoutDates);
        while (m.find()) {
            long value = Long.parseLong(m.group(1).replace(",", ""));
            if (value >= 100 && value <= 50_000_000) result.add(value);
        }
        return result;
    }

    // ---------------------------------------------------------------- 정비소

    /** "상호: 가람카센터", "공급자명 ○○모터스(주) 교대센터", "업체명(대표자) ○○모터스(주) 홍길동" 같은 이름 칸. 앞에 있을수록 먼저. */
    private static final Pattern SHOP_LABEL = Pattern.compile("(상호|공급자명|업체명|가맹점명)\\s*(명)?\\s*(\\([^)]*\\))?\\s*[:：]?\\s*(.*)");
    private static final String[] SHOP_LABELS = {"상호", "공급자명", "업체명", "가맹점명"};

    static String findShop(List<String> lines) {
        for (String label : SHOP_LABELS) {
            for (String line : lines) {
                Matcher m = SHOP_LABEL.matcher(line);
                if (!m.find() || !m.group(1).equals(label)) continue;
                String value = m.group(4);
                for (String stop : new String[]{"대표", "(전화", "전화", "TEL", "☎"}) {
                    int cut = value.indexOf(stop);
                    if (cut > 0) value = value.substring(0, cut);
                }
                value = value.trim();
                // "업체명(대표자) ○○모터스(주) 홍길동"이면 끝의 대표자 이름은 뺌
                if (m.group(3) != null && m.group(3).contains("대표")) value = value.replaceFirst("\\s+[가-힣]{2,4}$", "");
                value = value.replaceAll("\\(주\\)|㈜|주식회사", " ").replaceAll("\\s+", " ").trim();
                if (value.length() >= 2) return value;
            }
        }
        String fallback = "";
        for (int i = 0; i < Math.min(8, lines.size()); i++) {
            String line = lines.get(i);
            if (!looksLikeName(line)) continue;
            if (containsAny(line, SHOP_HINTS)) return line;
            if (fallback.isEmpty() && i < 5) fallback = line;
        }
        return fallback;
    }

    private static boolean looksLikeName(String line) {
        if (line.length() < 2 || line.length() > 30) return false;
        if (!line.matches(".*[가-힣].*")) return false;
        if (containsAny(compact(line), NOT_SHOP)) return false;
        return !FULL_DATE.matcher(line).find() && amounts(line).isEmpty();
    }

    // ---------------------------------------------------------------- 정비 항목

    static void findItems(List<String> lines, List<String> knownItems, String shop, List<String> out) {
        for (String line : lines) {
            if (!shop.isEmpty() && line.contains(shop)) continue; // "○○타이어 역삼점" 같은 상호 줄은 항목이 아님
            String c = compact(line).toUpperCase(Locale.ROOT);
            for (String known : knownItems) {
                if (out.contains(known) || MaintenanceItems.OTHER.equals(known)) continue;
                if (matches(c, known)) out.add(known);
            }
        }
    }

    private static boolean matches(String compactLine, String item) {
        String[] aliases = ALIASES.get(item);
        if (aliases == null) aliases = new String[]{compact(item)}; // 사용자가 추가한 항목은 이름 그대로
        for (String alias : aliases) {
            if (!compactLine.contains(alias.toUpperCase(Locale.ROOT))) continue;
            // "타이어 위치교환" 줄을 "타이어"로 잘못 잡지 않게
            if (item.equals("타이어") && (compactLine.contains("위치교환") || compactLine.contains("로테이션")
                    || compactLine.contains("공기압"))) {
                continue;
            }
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- 엔진오일

    static void findOil(List<String> lines, Result r) {
        List<String> specs = new ArrayList<>();
        boolean oilMentioned = r.items.contains(MaintenanceItems.ENGINE_OIL);
        for (String line : lines) {
            String upper = line.toUpperCase(Locale.ROOT);
            Matcher v = VISCOSITY.matcher(upper);
            if (r.oilViscosity.isEmpty() && v.find()) {
                r.oilViscosity = v.group(1).replace('O', '0') + "W-" + v.group(2);
                oilMentioned = true;
            }
            for (Pattern p : OIL_SPECS) {
                Matcher s = p.matcher(upper);
                while (s.find()) {
                    String spec = s.group().replaceAll("\\s+", " ").trim()
                            .replaceAll("^API ?", "API ").replaceAll("^ACEA ?", "ACEA ");
                    if (!specs.contains(spec)) specs.add(spec);
                }
            }
        }
        r.oilSpec = String.join(", ", specs);
        if (!oilMentioned) return;
        for (String line : lines) {
            if (!line.contains("오일") && !VISCOSITY.matcher(line.toUpperCase(Locale.ROOT)).find()
                    && !compact(line).contains("주입")) {
                continue;
            }
            Matcher l = LITERS.matcher(line);
            if (l.find()) {
                double liters = Double.parseDouble(l.group(1));
                if (liters >= 1 && liters <= 12) {
                    r.oilLiters = liters;
                    return;
                }
            }
        }
    }

    // ---------------------------------------------------------------- 주행거리

    private static final Pattern ODOMETER_KEYWORD = Pattern.compile("(?i)주행\\s*거리|주행|ODO");
    private static final Pattern NUMBER_BEFORE_KM = Pattern.compile("(?i)(?<![\\d,])(\\d{1,3}(?:,\\d{3})+|\\d{3,7})\\s*km");

    /** "주행거리" 바로 뒤의 숫자, 없으면 "○○ km"의 숫자 (차량번호 같은 다른 숫자는 무시). */
    static double findOdometer(List<String> lines) {
        for (String line : lines) {
            if (line.contains("원")) continue;
            String text = TIME.matcher(FULL_DATE.matcher(line).replaceAll(" ")).replaceAll(" ");
            Matcher keyword = ODOMETER_KEYWORD.matcher(text);
            if (keyword.find()) {
                Matcher m = ODOMETER_NUMBER.matcher(text.substring(keyword.end()));
                if (m.find()) {
                    double value = Double.parseDouble(m.group(1).replace(",", ""));
                    if (value >= 100 && value <= 999_999) return value;
                }
            }
            Matcher km = NUMBER_BEFORE_KM.matcher(text);
            if (km.find()) {
                double value = Double.parseDouble(km.group(1).replace(",", ""));
                if (value >= 100 && value <= 999_999) return value;
            }
        }
        return 0;
    }

    // ---------------------------------------------------------------- 도우미

    private static String compact(String text) {
        return text.replaceAll("\\s+", "");
    }

    private static boolean containsAny(String text, String[] words) {
        String upper = text.toUpperCase(Locale.ROOT);
        for (String w : words) if (upper.contains(w.toUpperCase(Locale.ROOT))) return true;
        return false;
    }
}
