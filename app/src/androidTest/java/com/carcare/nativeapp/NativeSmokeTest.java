package com.carcare.nativeapp;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import com.carcare.nativeapp.Entities.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Runs rendered native forms and real Room IO. Restores the original garage in finally. */
public class NativeSmokeTest extends Instrumentation {
    private MainActivity activity;
    private int checks;
    @Override public void onCreate(Bundle args){start();}
    private void check(boolean condition,String label){if(!condition)throw new AssertionError(label);checks++;}
    private void await(java.util.function.BooleanSupplier predicate,String label)throws Exception{long end=System.currentTimeMillis()+12000;while(System.currentTimeMillis()<end){AtomicReference<Boolean> done=new AtomicReference<>(false);runOnMainSync(()->done.set(predicate.getAsBoolean()));if(done.get())return;Thread.sleep(50);}throw new AssertionError("Timeout: "+label);}
    private void fill(int id,String value){((EditText)activity.activeEditor.findViewById(id)).setText(value);}
    @Override public void onStart(){
        Bundle result=new Bundle();CarRepository repository=null;String original=null;Throwable failure=null;
        try{
            repository=new CarRepository(getTargetContext(),MainActivity.DATABASE_NAME);repository.initialize();original=Backup.exportJson(repository);
            Vehicle testVehicle=new Vehicle();testVehicle.id=Domain.id();testVehicle.name="오프라인 입력 검증";repository.saveVehicle(testVehicle,true);
            activity=(MainActivity)startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await(()->activity.snapshot!=null,"dashboard");check(activity.findViewById(R.id.navigation)!=null,"Launches dashboard without login");
            android.content.pm.PackageInfo info=getTargetContext().getPackageManager().getPackageInfo(getTargetContext().getPackageName(),android.content.pm.PackageManager.GET_PERMISSIONS);
            check(info.requestedPermissions==null||!Arrays.asList(info.requestedPermissions).contains("android.permission.INTERNET"),"No INTERNET permission");
            for(int i:new int[]{0,1,2,4}){
                String type=Domain.TYPES[i];int oldCount=activity.snapshot.entries.size();
                runOnMainSync(()->{
                    activity.openRecord(type,null);fill(R.id.date,"2026-10-22");
                    if(!type.equals(Domain.TYPES[4]))fill(R.id.odometer,"1000");
                    if(type.equals(Domain.TYPES[0]))fill(R.id.liters,"40");
                    if(Domain.hasCost(type))fill(R.id.cost,"80000");
                    if(type.equals(Domain.TYPES[2]))fill(R.id.item,"브레이스");
                    if(type.equals(Domain.TYPES[4]))fill(R.id.memo,"주소 없는 드라이브 메모");
                    fill(R.id.place,"");fill(R.id.address,"");activity.activeEditor.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                });
                await(()->activity.snapshot.entries.size()==oldCount+1&&activity.activeEditor==null,"save blank location "+type);
                Entry created=null;for(Entry e:activity.snapshot.entries)if(e.type.equals(type))created=e;
                check(created!=null&&created.place.isEmpty()&&created.address.isEmpty(),type+" saves with both optional fields blank");
                Entry target=created;
                runOnMainSync(()->{activity.openRecord(type,target);fill(R.id.place,"직접 입력 장소");fill(R.id.address,"서울시 테스트로 1");activity.activeEditor.getButton(-1).performClick();});
                await(()->{for(Entry e:activity.snapshot.entries)if(e.id.equals(target.id))return e.address.equals("서울시 테스트로 1")&&activity.activeEditor==null;return false;},"manual location persists");
                check(repository.dao.entries(testVehicle.id).stream().anyMatch(e->e.id.equals(target.id)&&e.place.equals("직접 입력 장소")&&e.address.equals("서울시 테스트로 1")),type+" manual address stored in Room");
                Entry saved=null;for(Entry e:activity.snapshot.entries)if(e.id.equals(target.id))saved=e;Entry edit=saved;
                runOnMainSync(()->{activity.openRecord(type,edit);fill(R.id.place,"   ");fill(R.id.address,"   ");activity.activeEditor.getButton(-1).performClick();});
                await(()->{for(Entry e:activity.snapshot.entries)if(e.id.equals(target.id))return e.address.isEmpty()&&e.place.isEmpty()&&activity.activeEditor==null;return false;},"clear address");
                check(repository.dao.entries(testVehicle.id).stream().anyMatch(e->e.id.equals(target.id)&&e.address.isEmpty()&&e.place.isEmpty()),type+" allows clearing existing location");
            }
            // Required business fields still prevent save while address fields remain optional.
            int count=repository.dao.entries(testVehicle.id).size();runOnMainSync(()->{activity.openRecord(Domain.TYPES[0],null);fill(R.id.liters,"0");fill(R.id.cost,"100");activity.activeEditor.getButton(-1).performClick();});
            check(activity.activeEditor!=null,"Invalid liters leaves form open");check(repository.dao.entries(testVehicle.id).size()==count,"Invalid liters does not insert");runOnMainSync(()->activity.activeEditor.dismiss());
            String exported=Backup.exportJson(repository);Backup.Plan plan=Backup.parse(exported);Backup.apply(repository,plan);check(repository.dao.entries(testVehicle.id).size()==4,"Whole JSON round trip preserves blank addresses");
            String legacy="{\"version\":1,\"settings\":{\"vehicleName\":\"Legacy\",\"vehicleModel\":\"\",\"currentOdometer\":0},\"fuelRecords\":[],\"maintenanceRecords\":[],\"notes\":[],\"driveMemos\":[{\"id\":\"memo\",\"date\":\"2026-10-22\",\"content\":\"장소 생략\"}]}";
            Backup.Plan legacyPlan=Backup.parse(legacy);Backup.apply(repository,legacyPlan);check(repository.dao.entries(legacyPlan.currentId).get(0).address.isEmpty(),"Legacy backup missing address imports");
            try{Backup.parse("{\"schemaVersion\":2,\"vehicles\":[]}");throw new AssertionError("Invalid backup accepted");}catch(org.json.JSONException expected){checks++;}
            check(repository.dao.entries(testVehicle.id).size()==4,"Invalid backup leaves existing records intact");
            repository.select(testVehicle.id);repository.close();repository=new CarRepository(getTargetContext(),MainActivity.DATABASE_NAME);
            check(repository.dao.entries(testVehicle.id).size()==4,"Room persists after database reopen");
            String reopenId=testVehicle.id;runOnMainSync(()->activity.finish());waitForIdleSync();
            activity=(MainActivity)startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));await(()->activity.snapshot!=null,"activity relaunch");
            check(activity.snapshot.vehicle.id.equals(reopenId)&&activity.snapshot.entries.size()==4,"Activity relaunch opens dashboard with stored records");
            Domain.date("2024-02-29");try{Domain.date("2026-02-29");throw new AssertionError("Bad date accepted");}catch(IllegalArgumentException expected){checks++;}
        }catch(Throwable e){failure=e;}
        finally{
            try{if(repository!=null&&original!=null)Backup.apply(repository,Backup.parse(original));}catch(Throwable e){if(failure==null)failure=e;}
            if(repository!=null)repository.close();if(activity!=null)runOnMainSync(()->activity.finish());
        }
        result.putString("stream",failure==null?"PASS: "+checks+" checks; native optional location forms, Room persistence, login-free launch, offline manifest and JSON compatibility. Original garage restored.\n":"FAIL: "+failure+"\n");finish(failure==null?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
