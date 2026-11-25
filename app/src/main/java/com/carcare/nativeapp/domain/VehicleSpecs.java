package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import java.util.List;

/**
 * "내 차 정보" 기본 항목과, 정비 기록에서 자동으로 가져오는 최근 엔진오일 정보.
 * 항목을 늘리려면 PRESETS에 한 줄 추가하세요(key는 DB에 저장되므로 바꾸지 마세요).
 */
public final class VehicleSpecs {
    private VehicleSpecs() {}

    /** 기본 항목: key, 이름, 입력 예시 */
    public static final String[][] PRESETS = {
            {"tire_front", "타이어 (앞)", "예: 225/45R18"},
            {"tire_rear", "타이어 (뒤)", "예: 255/40R18"},
            {"wiper_driver", "와이퍼 (운전석)", "예: 650mm (26인치)"},
            {"wiper_passenger", "와이퍼 (조수석)", "예: 450mm (18인치)"},
            {"wiper_rear", "와이퍼 (뒤)", "예: 300mm"},
            {"battery", "배터리 규격", "예: AGM 80Ah"},
            {"oil_filter", "오일필터 부품번호", "예: 11428575211"},
            {"air_filter", "에어필터 부품번호", "예: 13718577170"},
            {"cabin_filter", "에어컨필터 부품번호", "예: 64119382886"},
            {"headlight_bulb", "전조등 전구", "예: H7, LED"},
    };

    public static final String CUSTOM_PREFIX = "custom-";

    public static boolean isPreset(String id) {
        for (String[] preset : PRESETS) if (preset[0].equals(id)) return true;
        return false;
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
