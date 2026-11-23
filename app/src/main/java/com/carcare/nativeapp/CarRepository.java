package com.carcare.nativeapp;

import android.content.Context;
import androidx.room.Room;
import java.util.List;
import com.carcare.nativeapp.Entities.*;

/** All methods run on the Activity's single background executor. */
public class CarRepository implements AutoCloseable {
    public final CarDatabase db;
    public final CarDao dao;
    public CarRepository(Context context, String name) { db=Room.databaseBuilder(context.getApplicationContext(),CarDatabase.class,name).build();dao=db.carDao(); }
    public void initialize() { db.runInTransaction(()->{ if(dao.preferences()==null){Preferences p=new Preferences(); Vehicle v=new Vehicle();v.id=Domain.id();v.name="M340i";v.model="BMW M340i Pro LCI2";v.odometer=18420;p.currentVehicleId=v.id;dao.saveVehicle(v);for(Rule r:Domain.defaults(v.id))dao.saveRule(r);dao.savePreferences(p);} }); }
    public static class Snapshot { public List<Vehicle> vehicles; public Vehicle vehicle; public Preferences prefs; public List<Entry> entries; public List<Rule> rules; }
    public Snapshot snapshot() { Snapshot s=new Snapshot();s.prefs=dao.preferences();s.vehicles=dao.vehicles();for(Vehicle v:s.vehicles)if(v.id.equals(s.prefs.currentVehicleId))s.vehicle=v;if(s.vehicle==null)throw new IllegalStateException("선택한 차량이 없습니다.");s.entries=dao.entries(s.vehicle.id);s.rules=dao.rules(s.vehicle.id);return s; }
    public void save(Entry entry) {
        Domain.validate(entry);
        db.runInTransaction(()->{
            Vehicle vehicle=null;for(Vehicle v:dao.vehicles())if(v.id.equals(entry.vehicleId))vehicle=v;
            if(vehicle==null)throw new IllegalArgumentException("차량이 없습니다.");
            if(!entry.maintenanceId.isEmpty()){boolean found=false;for(Entry e:dao.entries(entry.vehicleId))if(e.id.equals(entry.maintenanceId)&&e.type.equals(Domain.TYPES[1]))found=true;if(!found)throw new IllegalArgumentException("연결된 정비 기록이 없습니다.");}
            dao.saveEntry(entry);
            if(!entry.type.equals(Domain.TYPES[4])){vehicle.odometer=Math.max(vehicle.odometer,entry.odometer);dao.saveVehicle(vehicle);}
        });
    }
    public void delete(Entry entry) { db.runInTransaction(()->{dao.detachMaintenance(entry.vehicleId,entry.id);dao.deleteEntry(entry.vehicleId,entry.id);}); }
    public void saveVehicle(Vehicle vehicle,boolean fresh) {
        vehicle.name=Domain.required(vehicle.name,"차량명");Domain.number(Double.toString(vehicle.odometer),"주행거리",false);if(!vehicle.registrationDate.isEmpty())Domain.date(vehicle.registrationDate);
        db.runInTransaction(()->{dao.saveVehicle(vehicle);if(fresh){for(Rule r:Domain.defaults(vehicle.id))dao.saveRule(r);Preferences p=dao.preferences();p.currentVehicleId=vehicle.id;p.unit=vehicle.unit;p.theme=vehicle.theme;dao.savePreferences(p);}});
    }
    public void select(String id) { Vehicle found=null;for(Vehicle v:dao.vehicles())if(v.id.equals(id))found=v;if(found==null)throw new IllegalArgumentException("차량이 없습니다.");Preferences p=dao.preferences();p.currentVehicleId=id;p.unit=found.unit;p.theme=found.theme;dao.savePreferences(p); }
    public void removeVehicle(String id) { db.runInTransaction(()->{List<Vehicle> all=dao.vehicles();if(all.size()<2)throw new IllegalArgumentException("차량은 최소 한 대 있어야 합니다.");dao.deleteVehicle(id);Preferences p=dao.preferences();if(p.currentVehicleId.equals(id))select(dao.vehicles().get(0).id);}); }
    public void saveRule(Rule rule) { rule.item=Domain.required(Domain.normalizeItem(rule.item),"소모품 항목");if(rule.intervalKm!=null)Domain.number(rule.intervalKm.toString(),"거리 주기",true);if(rule.intervalMonths!=null&&rule.intervalMonths<1)throw new IllegalArgumentException("기간 주기는 1개월 이상이어야 합니다.");if(rule.enabled&&rule.intervalKm==null&&rule.intervalMonths==null)throw new IllegalArgumentException("거리 또는 기간 주기를 입력해 주세요.");dao.saveRule(rule); }
    @Override public void close() { db.close(); }
}
