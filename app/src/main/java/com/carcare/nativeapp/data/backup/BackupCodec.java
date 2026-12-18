package com.carcare.nativeapp.data.backup;

import com.carcare.nativeapp.data.CarDao;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.Reminders;
import com.carcare.nativeapp.domain.Validation;
import com.carcare.nativeapp.domain.VehicleStats;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * JSON 백업 읽기/쓰기와 CSV 내보내기.
 *
 * <p>지원하는 형식:
 * <ul>
 *   <li>전체 백업 (schemaVersion 2): 모든 차량. 가져오면 기존 데이터를 통째로 교체합니다.</li>
 *   <li>차량 한 대 백업 (version 1): 가져오면 새 차량으로 추가합니다.</li>
 * </ul>
 * JSON 필드 이름을 바꾸면 이미 만든 백업을 읽지 못하니 바꾸지 마세요.
 */
public final class BackupCodec {
    private BackupCodec() {}

    public static final int SCHEMA_VERSION = 2;
    public static final int MAX_BYTES = 10_000_000;
    private static final int MAX_VEHICLES = 100;
    private static final int MAX_RECORDS_PER_LIST = 100_000;
    private static final int MAX_RULES = 1000;
    /** 엑셀이 한글 CSV를 UTF-8로 인식하게 하는 표시(BOM). */
    private static final String EXCEL_UTF8_MARK = String.valueOf((char) 0xFEFF);

    /** 가져오기 전에 사용자에게 확인받을 내용. */
    public static final class ImportPlan {
        /** true면 기존 차량을 모두 지우고 백업으로 교체, false면 새 차량으로 추가. */
        public boolean replacesAllVehicles;
        public String currentVehicleId;
        public final List<VehicleData> vehicles = new ArrayList<>();
    }

    public static final class VehicleData {
        public Vehicle vehicle;
        public List<Entry> entries = new ArrayList<>();
        public List<Rule> rules = new ArrayList<>();
        public List<VehicleSpec> specs = new ArrayList<>();
    }

    // ================================================================ JSON 필드 이름 (바꾸면 옛 백업을 못 읽음)

    private static String textKey(RecordType type) {
        return type == RecordType.SYMPTOM || type == RecordType.DRIVE_MEMO ? "content" : "memo";
    }

    private static String itemKey(RecordType type) {
        return type == RecordType.MAINTENANCE ? "item" : "itemName";
    }

    private static String placeKey(RecordType type) {
        return type == RecordType.FUEL ? "station" : "place";
    }

    private static String costKey(RecordType type) {
        return type == RecordType.FUEL ? "totalCost" : "cost";
    }

    /** version 1 백업에 반드시 있는 목록. */
    private static boolean isRequiredList(RecordType type) {
        return type == RecordType.FUEL || type == RecordType.MAINTENANCE || type == RecordType.SYMPTOM;
    }

    // ================================================================ 가져오기

    public static ImportPlan parse(String json) throws JSONException {
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new JSONException("백업은 10MB 이하만 가져올 수 있습니다.");
        }
        JSONObject raw = new JSONObject(json);
        ImportPlan plan = new ImportPlan();
        plan.replacesAllVehicles = raw.has("schemaVersion");

        if (plan.replacesAllVehicles) {
            if (raw.getInt("schemaVersion") != SCHEMA_VERSION) throw new JSONException("지원하지 않는 백업 버전입니다.");
            JSONArray vehicles = raw.getJSONArray("vehicles");
            if (vehicles.length() < 1 || vehicles.length() > MAX_VEHICLES) throw new JSONException("차량 수를 확인해 주세요.");
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < vehicles.length(); i++) {
                JSONObject v = vehicles.getJSONObject(i);
                String id = Validation.required(text(v, "id", ""), "차량 ID");
                if (!ids.add(id)) throw new JSONException("차량 ID가 중복됩니다.");
                plan.vehicles.add(parseVehicle(v.getJSONObject("data"), id));
            }
            plan.currentVehicleId = raw.getString("currentVehicleId");
            if (!ids.contains(plan.currentVehicleId)) throw new JSONException("선택 차량이 없습니다.");
        } else {
            if (raw.optInt("version", 1) != 1) throw new JSONException("지원하지 않는 백업 버전입니다.");
            String id = Ids.newId();
            plan.vehicles.add(parseVehicle(raw, id));
            plan.currentVehicleId = id;
        }
        return plan;
    }

    /** 파싱한 백업을 한 트랜잭션으로 저장합니다. 중간에 실패하면 아무것도 바뀌지 않습니다. */
    public static void apply(CarRepository repo, ImportPlan plan) {
        CarDao dao = repo.dao();
        repo.runInTransaction(() -> {
            if (plan.replacesAllVehicles) dao.clearVehicles();
            for (VehicleData data : plan.vehicles) {
                dao.saveVehicle(data.vehicle);
                for (Entry e : data.entries) dao.saveEntry(e);
                for (Rule r : data.rules) dao.saveRule(r);
                for (VehicleSpec spec : data.specs) dao.saveSpec(spec);
            }
            repo.selectVehicle(plan.currentVehicleId);
        });
    }

    private static VehicleData parseVehicle(JSONObject raw, String vehicleId) throws JSONException {
        if (raw.optInt("version", 1) != 1) throw new JSONException("차량 데이터 버전을 확인해 주세요.");
        JSONObject settings = raw.getJSONObject("settings");
        VehicleData result = new VehicleData();
        result.vehicle = parseVehicleSettings(settings, vehicleId);

        for (RecordType type : RecordType.values()) {
            JSONArray list = list(raw, type.key, isRequiredList(type));
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < list.length(); i++) {
                Entry e = parseEntry(list.getJSONObject(i), type, vehicleId);
                if (!ids.add(e.id)) throw new JSONException("같은 목록에 중복된 기록 ID가 있습니다.");
                result.entries.add(e);
            }
        }
        renumberCollidingIds(result.entries);
        mergeEngineOilAndFilterPairs(result.entries);
        if (settings.has("vehicleSpecs")) result.specs = parseSpecs(settings.getJSONArray("vehicleSpecs"), vehicleId);
        result.rules = settings.has("replacementRules")
                ? parseRules(settings.getJSONArray("replacementRules"), vehicleId)
                : MaintenanceItems.defaultRules(vehicleId);
        result.vehicle.odometer = VehicleStats.currentOdometer(result.vehicle, result.entries);
        return result;
    }

    private static Vehicle parseVehicleSettings(JSONObject settings, String vehicleId) throws JSONException {
        Vehicle v = new Vehicle();
        v.id = vehicleId;
        v.name = Validation.required(text(settings, "vehicleName", ""), "차량명");
        v.model = text(settings, "vehicleModel", "");
        v.logo = text(settings, "selectedLogo", Catalog.UNKNOWN_BRAND);
        if (!Catalog.BRANDS.contains(v.logo)) v.logo = Catalog.UNKNOWN_BRAND;
        double year = numeric(settings, "vehicleModelYear", false, 0); // 앱 v2부터 내보냄
        if (year != Math.rint(year)) throw new JSONException("연식을 확인해 주세요.");
        v.modelYear = Validation.modelYear((int) year);
        v.registrationDate = text(settings, "vehicleRegistrationDate", "");
        if (!v.registrationDate.isEmpty()) Validation.date(v.registrationDate);
        v.odometer = numeric(settings, "currentOdometer", true, 0);
        v.unit = text(settings, "distanceUnit", "km");
        v.theme = text(settings, "darkMode", "system");
        if (!Catalog.DISTANCE_UNITS.contains(v.unit) || !Catalog.THEMES.contains(v.theme)) {
            throw new JSONException("설정 값을 확인해 주세요.");
        }
        return v;
    }

    private static Entry parseEntry(JSONObject o, RecordType type, String vehicleId) throws JSONException {
        Entry e = new Entry();
        e.id = Validation.required(text(o, "id", ""), "기록 ID");
        e.vehicleId = vehicleId;
        e.type = type.key;
        e.extraJson = o.toString(); // 앱이 모르는 필드도 다시 내보낼 수 있게 원본을 보관
        e.date = text(o, "date", "");
        e.odometer = numeric(o, "odometer", type.tracksOdometer(), 0);

        if (type == RecordType.FUEL) {
            e.liters = numeric(o, "liters", true, 0);
            e.fuelType = text(o, "fuelType", "premium");
        }
        if (type.hasCost()) e.cost = cost(o, costKey(type));
        if (type.hasItem()) e.item = text(o, itemKey(type), "");
        if (type == RecordType.SYMPTOM) {
            e.category = text(o, "category", Catalog.DEFAULT_SYMPTOM_CATEGORY);
            e.severity = text(o, "severity", "low");
            if (o.has("resolved") && !(o.get("resolved") instanceof Boolean)) {
                throw new JSONException("해결 여부가 올바르지 않습니다.");
            }
            e.resolved = o.optBoolean("resolved", false);
            e.maintenanceId = text(o, "maintenanceId", "");
        }
        e.text = text(o, textKey(type), "");
        e.place = text(o, placeKey(type), text(o, "locationName", text(o, "location", "")));
        e.address = text(o, "locationAddress", text(o, "locationRoadAddress", ""));
        if (type == RecordType.MAINTENANCE) { // 앱 v3부터 내보냄
            e.partInfo = text(o, "partInfo", "");
            e.oilViscosity = text(o, "oilViscosity", "");
            e.oilSpec = text(o, "oilSpec", "");
            e.oilLiters = numeric(o, "oilLiters", false, 0);
        }
        Validation.entry(e);
        return e;
    }

    /**
     * 옛 백업은 종류가 다른 목록끼리 ID가 겹칠 수 있습니다. 겹치면 새 ID를 주고,
     * 증상 → 정비 연결(maintenanceId)도 새 ID로 다시 잇습니다.
     */
    private static void renumberCollidingIds(List<Entry> entries) throws JSONException {
        Set<String> seen = new HashSet<>();
        Map<String, String> maintenanceIdMap = new HashMap<>();
        for (Entry e : entries) {
            String originalId = e.id;
            if (!seen.add(e.id)) {
                e.id = e.type + "_" + Ids.newId();
                seen.add(e.id);
            }
            if (e.is(RecordType.MAINTENANCE)) maintenanceIdMap.put(originalId, e.id);
        }
        for (Entry e : entries) {
            if (e.maintenanceId.isEmpty()) continue;
            String mapped = maintenanceIdMap.get(e.maintenanceId);
            if (mapped == null) throw new JSONException("연결된 정비 기록이 없습니다.");
            e.maintenanceId = mapped;
        }
    }

    /**
     * version 1 백업은 "엔진오일"과 "오일필터"를 따로 기록했습니다. 같은 날짜·주행거리의 한 쌍을
     * "엔진오일 및 오일필터" 기록 하나로 합치고 비용을 더합니다. 원래 ID들은 extraJson에 남깁니다.
     */
    private static void mergeEngineOilAndFilterPairs(List<Entry> entries) throws JSONException {
        Map<String, ArrayDeque<Entry>> engineOil = new HashMap<>();
        Map<String, ArrayDeque<Entry>> oilFilter = new HashMap<>();
        for (Entry e : entries) {
            if (!e.is(RecordType.MAINTENANCE)) continue;
            String compactItem = e.item.replaceAll("\\s+", "");
            String sameVisit = e.date + "/" + e.odometer;
            if (compactItem.equals("엔진오일")) engineOil.computeIfAbsent(sameVisit, k -> new ArrayDeque<>()).add(e);
            if (compactItem.equals("오일필터")) oilFilter.computeIfAbsent(sameVisit, k -> new ArrayDeque<>()).add(e);
            e.item = MaintenanceItems.normalize(e.item);
        }

        for (String visit : engineOil.keySet()) {
            ArrayDeque<Entry> oils = engineOil.get(visit);
            ArrayDeque<Entry> filters = oilFilter.get(visit);
            while (filters != null && !oils.isEmpty() && !filters.isEmpty()) {
                Entry oil = oils.remove();
                Entry filter = filters.remove();
                Entry keep = entries.indexOf(oil) < entries.indexOf(filter) ? oil : filter;
                Entry drop = keep == oil ? filter : oil;
                mergeInto(keep, drop);
                for (Entry e : entries) if (e.maintenanceId.equals(drop.id)) e.maintenanceId = keep.id;
                entries.remove(drop);
            }
        }
    }

    private static void mergeInto(Entry keep, Entry drop) throws JSONException {
        keep.cost = Math.addExact(keep.cost, drop.cost);
        if (keep.place.isEmpty()) keep.place = drop.place;
        if (keep.address.isEmpty()) keep.address = drop.address;
        if (!drop.text.isEmpty() && !keep.text.equals(drop.text)) {
            keep.text = keep.text.isEmpty() ? drop.text : keep.text + "\n" + drop.text;
        }

        JSONObject extra = new JSONObject(keep.extraJson);
        JSONObject other = new JSONObject(drop.extraJson);
        LinkedHashSet<String> mergedIds = new LinkedHashSet<>();
        for (JSONObject o : Arrays.asList(extra, other)) {
            JSONArray ids = o.optJSONArray("mergedRecordIds");
            if (ids == null) {
                mergedIds.add(o.getString("id"));
            } else {
                for (int i = 0; i < ids.length(); i++) mergedIds.add(ids.getString(i));
            }
        }
        extra.put("mergedRecordIds", new JSONArray(mergedIds));
        for (String field : Arrays.asList("locationName", "locationRoadAddress", "locationMapX", "locationMapY",
                "locationLat", "locationLng")) {
            if ((!extra.has(field) || extra.isNull(field)) && other.has(field)) extra.put(field, other.get(field));
        }
        keep.extraJson = extra.toString();
    }

    /** 내 차 정보 (앱 v3부터). */
    private static List<VehicleSpec> parseSpecs(JSONArray array, String vehicleId) throws JSONException {
        if (array.length() > MAX_RULES) throw new JSONException("내 차 정보가 너무 많습니다.");
        List<VehicleSpec> specs = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.getJSONObject(i);
            VehicleSpec spec = new VehicleSpec();
            spec.vehicleId = vehicleId;
            spec.id = Validation.required(text(o, "id", ""), "내 차 정보 ID");
            if (!ids.add(spec.id)) throw new JSONException("내 차 정보 ID가 중복됩니다.");
            spec.label = text(o, "label", "");
            spec.value = text(o, "value", "");
            spec.orderIndex = o.optInt("orderIndex", i);
            Validation.spec(spec);
            specs.add(spec);
        }
        return specs;
    }

    /** 같은 항목의 교체 주기가 여러 개면 하나로 합칩니다. */
    private static List<Rule> parseRules(JSONArray rules, String vehicleId) throws JSONException {
        if (rules.length() > MAX_RULES) throw new JSONException("교체 주기가 너무 많습니다.");
        Set<String> ids = new HashSet<>();
        Map<String, Rule> byItem = new LinkedHashMap<>();
        for (int i = 0; i < rules.length(); i++) {
            JSONObject o = rules.getJSONObject(i);
            Rule r = new Rule();
            r.vehicleId = vehicleId;
            r.id = text(o, "id", Ids.newId());
            if (!ids.add(r.id)) throw new JSONException("교체 주기 ID가 중복됩니다.");
            r.item = Validation.required(MaintenanceItems.normalize(text(o, "item", "")), "소모품 항목");
            r.orderIndex = o.optInt("orderIndex", i);
            if (o.has("enabled") && !(o.get("enabled") instanceof Boolean)) {
                throw new JSONException("교체 주기 사용 여부가 올바르지 않습니다.");
            }
            r.enabled = o.optBoolean("enabled", true);
            int remindDays = o.optInt("remindDays", Reminders.OFF);
            r.remindDays = Reminders.isValidOption(remindDays) ? remindDays : Reminders.OFF;
            if (o.has("intervalKm") && !o.isNull("intervalKm")) {
                r.intervalKm = Validation.checkNumber(numeric(o, "intervalKm", true, 0), "거리 주기", true);
            }
            if (o.has("intervalMonths") && !o.isNull("intervalMonths")) {
                double months = numeric(o, "intervalMonths", true, 0);
                if (months < 1 || months > Validation.MAX_INTERVAL_MONTHS || months != Math.rint(months)) {
                    throw new JSONException("기간 주기를 확인해 주세요.");
                }
                r.intervalMonths = (int) months;
            }

            Rule existing = byItem.get(r.item);
            if (existing == null) {
                byItem.put(r.item, r);
            } else {
                if (existing.intervalKm == null) existing.intervalKm = r.intervalKm;
                if (existing.intervalMonths == null) existing.intervalMonths = r.intervalMonths;
                existing.enabled |= r.enabled;
                existing.orderIndex = Math.min(existing.orderIndex, r.orderIndex);
            }
        }
        return new ArrayList<>(byItem.values());
    }

    // ================================================================ 내보내기

    /** 모든 차량을 schemaVersion 2 JSON으로. 한 트랜잭션 안에서 읽어 중간 상태가 섞이지 않습니다. */
    public static String exportJson(CarRepository repo) throws JSONException {
        CarDao dao = repo.dao();
        return repo.runInTransaction(() -> {
            JSONArray vehicles = new JSONArray();
            for (Vehicle v : dao.vehicles()) {
                vehicles.put(new JSONObject().put("id", v.id).put("data", vehicleJson(dao, v)));
            }
            return new JSONObject()
                    .put("schemaVersion", SCHEMA_VERSION)
                    .put("currentVehicleId", dao.preferences().currentVehicleId)
                    .put("vehicles", vehicles)
                    .toString(2);
        });
    }

    private static JSONObject vehicleJson(CarDao dao, Vehicle v) throws JSONException {
        JSONObject settings = new JSONObject()
                .put("vehicleName", v.name)
                .put("vehicleModel", v.model)
                .put("selectedLogo", v.logo)
                .put("currentOdometer", v.odometer)
                .put("currentVehicleId", v.id)
                .put("distanceUnit", v.unit)
                .put("currency", "KRW")
                .put("darkMode", v.theme);
        if (!v.registrationDate.isEmpty()) settings.put("vehicleRegistrationDate", v.registrationDate);
        if (v.modelYear != 0) settings.put("vehicleModelYear", v.modelYear);

        JSONArray rules = new JSONArray();
        for (Rule r : dao.rules(v.id)) {
            JSONObject j = new JSONObject()
                    .put("id", r.id)
                    .put("item", r.item)
                    .put("enabled", r.enabled)
                    .put("orderIndex", r.orderIndex);
            if (r.intervalKm != null) j.put("intervalKm", r.intervalKm);
            if (r.intervalMonths != null) j.put("intervalMonths", r.intervalMonths);
            if (r.remindDays != Reminders.OFF) j.put("remindDays", r.remindDays);
            rules.put(j);
        }
        settings.put("replacementRules", rules);

        JSONArray specs = new JSONArray();
        for (VehicleSpec spec : dao.specs(v.id)) {
            specs.put(new JSONObject().put("id", spec.id).put("label", spec.label).put("value", spec.value)
                    .put("orderIndex", spec.orderIndex));
        }
        settings.put("vehicleSpecs", specs);

        JSONObject data = new JSONObject().put("version", 1).put("settings", settings);
        for (RecordType type : RecordType.values()) data.put(type.key, new JSONArray());
        for (Entry e : dao.entries(v.id)) data.getJSONArray(e.type).put(entryJson(e));
        return data;
    }

    private static JSONObject entryJson(Entry e) throws JSONException {
        RecordType type = e.recordType();
        JSONObject j = new JSONObject(e.extraJson);
        j.put("id", e.id).put("date", e.date);
        if (type.tracksOdometer()) j.put("odometer", e.odometer);
        j.put(textKey(type), e.text);

        if (type == RecordType.FUEL) j.put("liters", e.liters).put("fuelType", e.fuelType);
        if (type.hasCost()) j.put(costKey(type), e.cost);
        if (type.hasItem()) j.put(itemKey(type), e.item);
        if (type.hasLocation()) {
            j.put(placeKey(type), e.place);
            j.put("locationName", e.place).put("locationAddress", e.address);
        }
        if (type == RecordType.MAINTENANCE) {
            j.put("partInfo", e.partInfo).put("oilViscosity", e.oilViscosity).put("oilSpec", e.oilSpec)
                    .put("oilLiters", e.oilLiters);
        }
        if (type == RecordType.SYMPTOM) {
            j.put("category", e.category).put("severity", e.severity).put("resolved", e.resolved);
            if (e.maintenanceId.isEmpty()) j.remove("maintenanceId");
            else j.put("maintenanceId", e.maintenanceId);
        }
        return j;
    }

    /** 현재 차량 기록을 엑셀에서 열 수 있는 CSV로. */
    public static String csv(List<Entry> entries) {
        StringBuilder b = new StringBuilder(EXCEL_UTF8_MARK + "유형,날짜,항목,주행거리(km),비용(KRW),리터,장소,주소,내용\r\n");
        for (Entry e : entries) {
            RecordType type = e.recordType();
            String[] cells = {
                    type.label,
                    e.date,
                    e.item,
                    type.tracksOdometer() ? Double.toString(e.odometer) : "",
                    type.hasCost() ? Long.toString(e.cost) : "",
                    type == RecordType.FUEL ? Double.toString(e.liters) : "",
                    e.place,
                    e.address,
                    e.text};
            for (int i = 0; i < cells.length; i++) {
                if (i > 0) b.append(',');
                b.append(csvCell(cells[i]));
            }
            b.append("\r\n");
        }
        return b.toString();
    }

    /** 엑셀 수식으로 실행되지 않도록 =, +, @, - 로 시작하는 값 앞에 ' 를 붙입니다. */
    private static String csvCell(String value) {
        if (value.matches("^[=+@\\-\\t\\r].*")) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    // ================================================================ JSON 읽기 도우미

    private static String text(JSONObject o, String key, String fallback) throws JSONException {
        if (!o.has(key) || o.isNull(key)) return fallback;
        Object value = o.get(key);
        if (!(value instanceof String)) throw new JSONException(key + "은 문자열이어야 합니다.");
        return (String) value;
    }

    private static double numeric(JSONObject o, String key, boolean required, double fallback) throws JSONException {
        if (!o.has(key) || o.isNull(key)) {
            if (required) throw new JSONException(key + "이 없습니다.");
            return fallback;
        }
        Object value = o.get(key);
        if (!(value instanceof Number)) throw new JSONException(key + "은 숫자여야 합니다.");
        return Validation.number(value.toString(), key, false);
    }

    private static long cost(JSONObject o, String key) throws JSONException {
        double n = numeric(o, key, true, 0);
        if (n != Math.rint(n)) throw new JSONException("비용은 원 단위 정수여야 합니다.");
        return Validation.checkMoney((long) n);
    }

    private static JSONArray list(JSONObject o, String key, boolean required) throws JSONException {
        if (!o.has(key)) {
            if (required) throw new JSONException(key + " 목록이 없습니다.");
            return new JSONArray();
        }
        JSONArray list = o.getJSONArray(key);
        if (list.length() > MAX_RECORDS_PER_LIST) throw new JSONException("기록이 너무 많습니다.");
        return list;
    }
}
