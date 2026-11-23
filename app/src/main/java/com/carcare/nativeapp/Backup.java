package com.carcare.nativeapp;

import org.json.*;
import java.util.*;
import com.carcare.nativeapp.Entities.*;

public final class Backup {
    private Backup() {}
    public static class VehicleData { public Vehicle vehicle; public List<Entry> entries=new ArrayList<>(); public List<Rule> rules=new ArrayList<>(); }
    public static class Plan { public boolean wholeGarage; public String currentId; public List<VehicleData> vehicles=new ArrayList<>(); }
    private static String text(JSONObject o,String key,String fallback) throws JSONException {
        if(!o.has(key)||o.isNull(key))return fallback;
        Object v=o.get(key);if(!(v instanceof String))throw new JSONException(key+"은 문자열이어야 합니다.");return (String)v;
    }
    private static double numeric(JSONObject o,String key,boolean required,double fallback) throws JSONException {
        if(!o.has(key)||o.isNull(key)){if(required)throw new JSONException(key+"이 없습니다.");return fallback;}
        Object value=o.get(key);if(!(value instanceof Number))throw new JSONException(key+"은 숫자여야 합니다.");
        return Domain.number(value.toString(),key,false);
    }
    private static long cost(JSONObject o,String key) throws JSONException {
        double n=numeric(o,key,true,0);if(n!=Math.rint(n))throw new JSONException("비용은 원 단위 정수여야 합니다.");return Domain.money(Long.toString((long)n));
    }
    private static JSONArray list(JSONObject o,String key,boolean required) throws JSONException {
        if(!o.has(key)){if(required)throw new JSONException(key+" 목록이 없습니다.");return new JSONArray();}
        JSONArray a=o.getJSONArray(key);if(a.length()>100000)throw new JSONException("기록이 너무 많습니다.");return a;
    }
    public static Plan parse(String json) throws JSONException {
        if(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>10_000_000)throw new JSONException("백업은 10MB 이하만 가져올 수 있습니다.");
        JSONObject raw=new JSONObject(json);Plan p=new Plan();
        p.wholeGarage=raw.has("schemaVersion");
        if(p.wholeGarage){
            if(raw.getInt("schemaVersion")!=2)throw new JSONException("지원하지 않는 백업 버전입니다.");
            JSONArray vehicles=raw.getJSONArray("vehicles");if(vehicles.length()<1||vehicles.length()>100)throw new JSONException("차량 수를 확인해 주세요.");
            Set<String> ids=new HashSet<>();for(int i=0;i<vehicles.length();i++){JSONObject v=vehicles.getJSONObject(i);String id=Domain.required(text(v,"id",""),"차량 ID");if(!ids.add(id))throw new JSONException("차량 ID가 중복됩니다.");p.vehicles.add(parseVehicle(v.getJSONObject("data"),id));}
            p.currentId=raw.getString("currentVehicleId");if(!ids.contains(p.currentId))throw new JSONException("선택 차량이 없습니다.");
        }else{
            if(raw.optInt("version",1)!=1)throw new JSONException("지원하지 않는 백업 버전입니다.");
            String id=Domain.id();p.vehicles.add(parseVehicle(raw,id));p.currentId=id;
        }return p;
    }
    private static VehicleData parseVehicle(JSONObject raw,String id) throws JSONException {
        if(raw.optInt("version",1)!=1)throw new JSONException("차량 데이터 버전을 확인해 주세요.");
        VehicleData result=new VehicleData();JSONObject settings=raw.getJSONObject("settings");Vehicle v=new Vehicle();v.id=id;
        v.name=Domain.required(text(settings,"vehicleName",""),"차량명");v.model=text(settings,"vehicleModel","");
        v.logo=text(settings,"selectedLogo","bmw");if(!Arrays.asList(Domain.BRANDS).contains(v.logo))v.logo="bmw";
        v.registrationDate=text(settings,"vehicleRegistrationDate","");if(!v.registrationDate.isEmpty())Domain.date(v.registrationDate);
        v.odometer=numeric(settings,"currentOdometer",true,0);v.unit=text(settings,"distanceUnit","km");v.theme=text(settings,"darkMode","system");
        if(!Arrays.asList("km","mile").contains(v.unit)||!Arrays.asList("system","light","dark").contains(v.theme))throw new JSONException("설정 값을 확인해 주세요.");
        result.vehicle=v;
        for(String type:Domain.TYPES){JSONArray a=list(raw,type,type.equals(Domain.TYPES[0])||type.equals(Domain.TYPES[1])||type.equals(Domain.TYPES[3]));Set<String> ids=new HashSet<>();
            for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);Entry e=new Entry();e.id=Domain.required(text(o,"id",""),"기록 ID");
                // Entry IDs may repeat across legacy collections; namespace duplicates internally, and keep original IDs in extraJson.
                if(!ids.add(e.id))throw new JSONException("같은 목록에 중복된 기록 ID가 있습니다.");
                e.vehicleId=id;e.type=type;e.extraJson=o.toString();e.date=text(o,"date","");
                e.odometer=numeric(o,"odometer",!type.equals(Domain.TYPES[4]),0);
                if(type.equals(Domain.TYPES[0])){e.liters=numeric(o,"liters",true,0);e.cost=cost(o,"totalCost");e.fuelType=text(o,"fuelType","premium");}
                if(type.equals(Domain.TYPES[1])||type.equals(Domain.TYPES[2])){e.item=text(o,type.equals(Domain.TYPES[1])?"item":"itemName","");e.cost=cost(o,"cost");}
                if(type.equals(Domain.TYPES[3])){e.category=text(o,"category","기타");e.severity=text(o,"severity","low");if(o.has("resolved")&&!(o.get("resolved") instanceof Boolean))throw new JSONException("해결 여부가 올바르지 않습니다.");e.resolved=o.optBoolean("resolved",false);e.maintenanceId=text(o,"maintenanceId","");}
                e.text=text(o,type.equals(Domain.TYPES[3])||type.equals(Domain.TYPES[4])?"content":"memo","");
                e.place=text(o,type.equals(Domain.TYPES[0])?"station":"place",text(o,"locationName",text(o,"location","")));
                e.address=text(o,"locationAddress",text(o,"locationRoadAddress",""));Domain.validate(e);result.entries.add(e);
            }
        }
        // Namespace cross-collection collisions while remapping symptom -> maintenance references.
        Set<String> allIds=new HashSet<>();Map<String,String> maintenanceIds=new HashMap<>();
        for(Entry e:result.entries){String original=e.id;if(!allIds.add(e.id)){e.id=e.type+"_"+Domain.id();allIds.add(e.id);}if(e.type.equals(Domain.TYPES[1]))maintenanceIds.put(original,e.id);}
        for(Entry e:result.entries)if(!e.maintenanceId.isEmpty()){String mapped=maintenanceIds.get(e.maintenanceId);if(mapped==null)throw new JSONException("연결된 정비 기록이 없습니다.");e.maintenanceId=mapped;}
        normalizeOilPairs(result.entries);
        if(settings.has("replacementRules")){
            JSONArray rules=settings.getJSONArray("replacementRules");if(rules.length()>1000)throw new JSONException("교체 주기가 너무 많습니다.");Set<String> ids=new HashSet<>();Map<String,Rule> normalized=new LinkedHashMap<>();
            for(int i=0;i<rules.length();i++){JSONObject o=rules.getJSONObject(i);Rule r=new Rule();r.vehicleId=id;r.id=text(o,"id",Domain.id());if(!ids.add(r.id))throw new JSONException("교체 주기 ID가 중복됩니다.");r.item=Domain.required(Domain.normalizeItem(text(o,"item","")),"소모품 항목");r.orderIndex=o.optInt("orderIndex",i);
                if(o.has("enabled")&&!(o.get("enabled") instanceof Boolean))throw new JSONException("교체 주기 사용 여부가 올바르지 않습니다.");r.enabled=o.optBoolean("enabled",true);
                if(o.has("intervalKm")&&!o.isNull("intervalKm"))r.intervalKm=Domain.number(Double.toString(numeric(o,"intervalKm",true,0)),"거리 주기",true);
                if(o.has("intervalMonths")&&!o.isNull("intervalMonths")){double n=numeric(o,"intervalMonths",true,0);if(n<1||n>1200||n!=Math.rint(n))throw new JSONException("기간 주기를 확인해 주세요.");r.intervalMonths=(int)n;}
                Rule prev=normalized.get(r.item);if(prev==null)normalized.put(r.item,r);else{if(prev.intervalKm==null)prev.intervalKm=r.intervalKm;if(prev.intervalMonths==null)prev.intervalMonths=r.intervalMonths;prev.enabled|=r.enabled;prev.orderIndex=Math.min(prev.orderIndex,r.orderIndex);}
            }result.rules.addAll(normalized.values());
        }else result.rules=Domain.defaults(id);
        v.odometer=Domain.currentOdometer(v,result.entries);return result;
    }
    private static void normalizeOilPairs(List<Entry> entries) throws JSONException {
        Map<String,ArrayDeque<Entry>> engines=new HashMap<>(),filters=new HashMap<>();
        for(Entry e:entries)if(e.type.equals(Domain.TYPES[1])){String item=e.item.replaceAll("\\s+","");String k=e.date+"/"+e.odometer;
            if(item.equals("엔진오일"))engines.computeIfAbsent(k,x->new ArrayDeque<>()).add(e);
            if(item.equals("오일필터"))filters.computeIfAbsent(k,x->new ArrayDeque<>()).add(e);
            e.item=Domain.normalizeItem(e.item);
        }
        for(String k:engines.keySet()){ArrayDeque<Entry> a=engines.get(k),b=filters.get(k);while(b!=null&&!a.isEmpty()&&!b.isEmpty()){
            Entry engine=a.remove(),filter=b.remove();Entry keep=entries.indexOf(engine)<entries.indexOf(filter)?engine:filter,drop=keep==engine?filter:engine;
            keep.cost=Math.addExact(keep.cost,drop.cost);if(keep.place.isEmpty())keep.place=drop.place;if(keep.address.isEmpty())keep.address=drop.address;
            if(!drop.text.isEmpty()&&!keep.text.equals(drop.text))keep.text=keep.text.isEmpty()?drop.text:keep.text+"\n"+drop.text;
            JSONObject extra=new JSONObject(keep.extraJson),other=new JSONObject(drop.extraJson);LinkedHashSet<String> merged=new LinkedHashSet<>();
            for(JSONObject o:Arrays.asList(extra,other)){JSONArray ids=o.optJSONArray("mergedRecordIds");if(ids==null)merged.add(o.getString("id"));else for(int i=0;i<ids.length();i++)merged.add(ids.getString(i));}
            extra.put("mergedRecordIds",new JSONArray(merged));for(String field:Arrays.asList("locationName","locationRoadAddress","locationMapX","locationMapY","locationLat","locationLng"))if((!extra.has(field)||extra.isNull(field))&&other.has(field))extra.put(field,other.get(field));keep.extraJson=extra.toString();
            for(Entry e:entries)if(e.maintenanceId.equals(drop.id))e.maintenanceId=keep.id;entries.remove(drop);
        }}
    }
    public static void apply(CarRepository repo,Plan plan) {
        repo.db.runInTransaction(()->{
            if(plan.wholeGarage)repo.dao.clearVehicles();
            for(VehicleData d:plan.vehicles){repo.dao.saveVehicle(d.vehicle);for(Entry e:d.entries)repo.dao.saveEntry(e);for(Rule r:d.rules)repo.dao.saveRule(r);}
            repo.select(plan.currentId);
        });
    }
    private static JSONObject vehicleData(CarRepository repo,Vehicle v) throws JSONException {
        JSONObject settings=new JSONObject().put("vehicleName",v.name).put("vehicleModel",v.model).put("selectedLogo",v.logo).put("currentOdometer",v.odometer).put("currentVehicleId",v.id).put("distanceUnit",v.unit).put("currency","KRW").put("darkMode",v.theme);
        if(!v.registrationDate.isEmpty())settings.put("vehicleRegistrationDate",v.registrationDate);
        JSONArray rules=new JSONArray();for(Rule r:repo.dao.rules(v.id)){JSONObject j=new JSONObject().put("id",r.id).put("item",r.item).put("enabled",r.enabled).put("orderIndex",r.orderIndex);if(r.intervalKm!=null)j.put("intervalKm",r.intervalKm);if(r.intervalMonths!=null)j.put("intervalMonths",r.intervalMonths);rules.put(j);}settings.put("replacementRules",rules);
        JSONObject data=new JSONObject().put("version",1).put("settings",settings);for(String t:Domain.TYPES)data.put(t,new JSONArray());
        for(Entry e:repo.dao.entries(v.id)){
            JSONObject j=new JSONObject(e.extraJson);j.put("id",e.id).put("date",e.date);
            if(!e.type.equals(Domain.TYPES[4]))j.put("odometer",e.odometer);
            j.put(e.type.equals(Domain.TYPES[3])||e.type.equals(Domain.TYPES[4])?"content":"memo",e.text);
            if(e.type.equals(Domain.TYPES[0]))j.put("liters",e.liters).put("totalCost",e.cost).put("fuelType",e.fuelType).put("station",e.place);
            if(e.type.equals(Domain.TYPES[1])||e.type.equals(Domain.TYPES[2]))j.put(e.type.equals(Domain.TYPES[1])?"item":"itemName",e.item).put("cost",e.cost);
            if(!e.type.equals(Domain.TYPES[0])&&Domain.hasLocation(e.type))j.put("place",e.place);
            if(Domain.hasLocation(e.type))j.put("locationName",e.place).put("locationAddress",e.address);
            if(e.type.equals(Domain.TYPES[3])){j.put("category",e.category).put("severity",e.severity).put("resolved",e.resolved);if(!e.maintenanceId.isEmpty())j.put("maintenanceId",e.maintenanceId);else j.remove("maintenanceId");}
            data.getJSONArray(e.type).put(j);
        }return data;
    }
    public static String exportJson(CarRepository repo) throws JSONException {
        // The caller uses a background executor, and a read transaction gives a consistent garage snapshot.
        return repo.db.runInTransaction((java.util.concurrent.Callable<String>)()->{JSONArray vehicles=new JSONArray();for(Vehicle v:repo.dao.vehicles())vehicles.put(new JSONObject().put("id",v.id).put("data",vehicleData(repo,v)));return new JSONObject().put("schemaVersion",2).put("currentVehicleId",repo.dao.preferences().currentVehicleId).put("vehicles",vehicles).toString(2);});
    }
    private static String cell(String s) { if(s.matches("^[=+@\\-\\t\\r].*"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\""; }
    public static String csv(List<Entry> entries) {
        StringBuilder b=new StringBuilder("\ufeff유형,날짜,항목,주행거리(km),비용(KRW),리터,장소,주소,내용\r\n");
        for(Entry e:entries){String[] cells={Domain.label(e.type),e.date,e.item, e.type.equals(Domain.TYPES[4])?"":Double.toString(e.odometer),Domain.hasCost(e.type)?Long.toString(e.cost):"",e.type.equals(Domain.TYPES[0])?Double.toString(e.liters):"",e.place,e.address,e.text};for(int i=0;i<cells.length;i++){if(i>0)b.append(',');b.append(cell(cells[i]));}b.append("\r\n");}return b.toString();
    }
}
