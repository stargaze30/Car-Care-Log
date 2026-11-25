package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * "내 차 정보" 기본 항목과, 정비 기록에서 자동으로 가져오는 최근 엔진오일 정보.
 * 항목을 늘리려면 PRESETS에 한 줄 추가하세요(key는 DB에 저장되므로 바꾸지 마세요).
 *
 * <p>관리 탭 카드에는 엔진오일·타이어·와이퍼만 요약해서 보여 주고,
 * 나머지(배터리·부품번호·직접 추가한 항목)는 "자세히 보기"에서 보여 줍니다.
 */
public final class VehicleSpecs {
    private VehicleSpecs() {}

    public static final String GROUP_TIRE = "타이어";
    public static final String GROUP_WIPER = "와이퍼";
    public static final String GROUP_OTHER = "그 밖의 정보";

    /** 기본 항목 하나: 저장 key, 묶음(편집 창의 소제목), 이름, 입력 예시. */
    public static final class Preset {
        public final String key;
        public final String group;
        public final String label;
        public final String hint;

        Preset(String key, String group, String label, String hint) {
            this.key = key;
            this.group = group;
            this.label = label;
            this.hint = hint;
        }

        /** 저장·백업에 쓰는 전체 이름. 예: "타이어 앞 사이즈", "배터리 규격" */
        public String fullLabel() {
            return GROUP_OTHER.equals(group) ? label : group + " " + label;
        }
    }

    public static final List<Preset> PRESETS = Collections.unmodifiableList(Arrays.asList(
            new Preset("tire_front", GROUP_TIRE, "앞 사이즈", "예: 225/45R18"),
            new Preset("tire_rear", GROUP_TIRE, "뒤 사이즈", "예: 255/40R18"),
            new Preset("tire_name", GROUP_TIRE, "제품명", "예: 미쉐린 파일럿 스포츠 5"),
            new Preset("wiper_driver", GROUP_WIPER, "운전석", "예: 650mm (26인치)"),
            new Preset("wiper_passenger", GROUP_WIPER, "조수석", "예: 450mm (18인치)"),
            new Preset("wiper_rear", GROUP_WIPER, "뒤", "예: 300mm"),
            new Preset("battery", GROUP_OTHER, "배터리 규격", "예: AGM 80Ah"),
            new Preset("oil_filter", GROUP_OTHER, "오일필터 부품번호", "예: 11428575211"),
            new Preset("air_filter", GROUP_OTHER, "에어필터 부품번호", "예: 13718577170"),
            new Preset("cabin_filter", GROUP_OTHER, "에어컨필터 부품번호", "예: 64119382886"),
            new Preset("headlight_bulb", GROUP_OTHER, "전조등 전구", "예: H7, LED")));

    public static final String CUSTOM_PREFIX = "custom-";

    public static Preset preset(String key) {
        for (Preset preset : PRESETS) if (preset.key.equals(key)) return preset;
        return null;
    }

    public static boolean isPreset(String id) {
        return preset(id) != null;
    }

    /** 카드 요약 한 줄: 값(여러 줄일 수 있음) + 작은 설명. */
    public static final class Summary {
        public final String value;
        public final String note;

        Summary(String value, String note) {
            this.value = value;
            this.note = note;
        }
    }

    /**
     * 타이어 요약. 앞뒤가 같으면 "앞뒤 225/45R18", 다르면 "앞 …\n뒤 …", 설명은 제품명.
     * 아무것도 없으면 null.
     */
    public static Summary tire(List<VehicleSpec> specs) {
        String front = value(specs, "tire_front");
        String rear = value(specs, "tire_rear");
        String name = value(specs, "tire_name");
        if (front.isEmpty() && rear.isEmpty()) return name.isEmpty() ? null : new Summary(name, "");
        String size;
        if (front.equalsIgnoreCase(rear)) size = "앞뒤 " + front;
        else size = lines("앞 ", front, "뒤 ", rear);
        return new Summary(size, name);
    }

    /** 와이퍼 요약. 예: "운전석 650mm\n조수석 400mm". 아무것도 없으면 null. */
    public static Summary wiper(List<VehicleSpec> specs) {
        String text = lines("운전석 ", value(specs, "wiper_driver"), "조수석 ", value(specs, "wiper_passenger"),
                "뒤 ", value(specs, "wiper_rear"));
        return text.isEmpty() ? null : new Summary(text, "");
    }

    /** "자세히 보기"에 넣을 항목: 타이어·와이퍼가 아닌 기본 항목과 직접 추가한 항목 (저장 순서 그대로). */
    public static List<VehicleSpec> details(List<VehicleSpec> specs) {
        List<VehicleSpec> result = new ArrayList<>();
        for (VehicleSpec spec : specs) {
            Preset preset = preset(spec.id);
            if (preset == null || GROUP_OTHER.equals(preset.group)) result.add(spec);
        }
        return result;
    }

    private static String value(List<VehicleSpec> specs, String key) {
        for (VehicleSpec spec : specs) if (spec.id.equals(key)) return spec.value == null ? "" : spec.value.trim();
        return "";
    }

    /** (접두어, 값) 쌍을 줄바꿈으로 잇습니다. 빈 값은 건너뜀. */
    private static String lines(String... prefixAndValue) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < prefixAndValue.length; i += 2) {
            String value = prefixAndValue[i + 1];
            if (value.isEmpty()) continue;
            if (text.length() > 0) text.append('\n');
            text.append(prefixAndValue[i]).append(value);
        }
        return text.toString();
    }

    /** 가장 최근 엔진오일 교체 기록 중 오일 정보(제품·점도·규격·주입량)가 하나라도 있는 기록. 없으면 null. */
    public static Entry latestOilChange(List<Entry> entries) {
        Entry latest = null;
        for (Entry e : entries) {
            if (!isEngineOil(e) || !hasOilDetails(e)) continue;
            if (latest == null || e.date.compareTo(latest.date) > 0) latest = e;
        }
        return latest;
    }

    /** 예: "0W-30 · BMW LL-04 · 6.5 L" (비어 있는 값은 건너뜀) */
    public static String oilSummary(Entry e) {
        StringBuilder text = new StringBuilder();
        append(text, e.oilViscosity);
        append(text, e.oilSpec);
        if (e.oilLiters > 0) append(text, trim(e.oilLiters) + " L");
        return text.toString();
    }

    public static boolean isEngineOil(Entry e) {
        return e.is(RecordType.MAINTENANCE) && MaintenanceItems.ENGINE_OIL.equals(MaintenanceItems.normalize(e.item));
    }

    private static boolean hasOilDetails(Entry e) {
        return !e.partInfo.isEmpty() || !e.oilViscosity.isEmpty() || !e.oilSpec.isEmpty() || e.oilLiters > 0;
    }

    private static void append(StringBuilder text, String value) {
        if (value == null || value.isEmpty()) return;
        if (text.length() > 0) text.append(" · ");
        text.append(value);
    }

    private static String trim(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }
}
