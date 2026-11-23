package com.carcare.nativeapp;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import com.carcare.nativeapp.Entities.*;

/** Native Views/XML UI: no login screen, WebView, network or location service. */
public class MainActivity extends Activity {
    static final String DATABASE_NAME="car-care.db";
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private CarRepository repo;
    volatile CarRepository.Snapshot snapshot;
    private LinearLayout content;
    private String page="home",filter="all",search="";
    private String exportPayload;
    private String exportFormat;
    AlertDialog activeEditor;
    private int appliedNight=-1;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(state!=null){page=state.getString("page","home");filter=state.getString("filter","all");search=state.getString("search","");}
        shell();text(content,"기록을 불러오는 중…",16,false);
        repo=new CarRepository(this,DATABASE_NAME);
        work(()->{repo.initialize();return repo.snapshot();},this::loaded,this::error);
    }
    private void shell(){
        setContentView(R.layout.activity_main);content=findViewById(R.id.content);
        View root=findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);}
            else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        ((Button)findViewById(R.id.vehiclePicker)).setOnClickListener(v->vehicles());
        LinearLayout nav=findViewById(R.id.navigation);String[] keys={"home","history","care","analytics","settings"},labels={"홈","기록","관리","통계","설정"};
        for(int i=0;i<keys.length;i++){String key=keys[i];Button b=new Button(this);b.setText(labels[i]);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);b.setTag("nav-"+key);b.setOnClickListener(v->{if(snapshot!=null){page=key;render();((ScrollView)findViewById(R.id.scroll)).smoothScrollTo(0,0);}});nav.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));}
    }
    private void loaded(CarRepository.Snapshot value){snapshot=value;int night;
        if(value.prefs.theme.equals("dark"))night=Configuration.UI_MODE_NIGHT_YES;
        else if(value.prefs.theme.equals("light"))night=Configuration.UI_MODE_NIGHT_NO;
        else night=android.content.res.Resources.getSystem().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK;
        if(appliedNight!=night){appliedNight=night;Configuration c=new Configuration(getResources().getConfiguration());c.uiMode=(c.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|night;getResources().updateConfiguration(c,getResources().getDisplayMetrics());setTheme(R.style.AppTheme);shell();}
        render();
    }
    void refresh(){work(repo::snapshot,this::loaded,this::error);}
    private <T> void work(Callable<T> action,Consumer<T> success,Consumer<Throwable> failure){
        io.execute(()->{try{T value=action.call();runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())success.accept(value);});}catch(Throwable e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())failure.accept(e);});}});
    }
    private void mutate(Runnable action){work(()->{action.run();return repo.snapshot();},this::loaded,this::error);}
    private void error(Throwable e){new AlertDialog.Builder(this).setTitle("저장 내용을 확인해 주세요").setMessage(e.getMessage()==null?"작업을 완료하지 못했습니다.":e.getMessage()).setPositiveButton("확인",null).show();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String number(double n){NumberFormat f=NumberFormat.getNumberInstance(Locale.KOREA);f.setMaximumFractionDigits(2);return f.format(n);}
    private String money(long n){return NumberFormat.getIntegerInstance(Locale.KOREA).format(n)+"원";}
    private double displayed(double km){return snapshot.prefs.unit.equals("mile")?km/1.609344:km;}
    private double kilometers(double value){return snapshot.prefs.unit.equals("mile")?value*1.609344:value;}
    private TextView text(LinearLayout parent,String value,int size,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(getColor(R.color.ink));if(bold)v.setTypeface(null,android.graphics.Typeface.BOLD);v.setPadding(0,dp(5),0,dp(5));parent.addView(v);return v;}
    private Button button(LinearLayout parent,String value,Runnable action){Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setOnClickListener(v->action.run());parent.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
    private LinearLayout card(LinearLayout parent){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setBackgroundResource(R.drawable.card);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);parent.addView(l,p);return l;}
    private void title(String value){text(content,value,25,true);}
    private String heading(Entry e){if(!e.item.isEmpty())return e.item;if(e.type.equals(Domain.TYPES[0]))return Domain.FUEL_LABELS[Domain.index(Domain.FUELS,e.fuelType)];if(e.type.equals(Domain.TYPES[3]))return e.category+(e.resolved?" · 해결됨":" · 미해결");return e.type.equals(Domain.TYPES[4])?(e.place.isEmpty()?"드라이브 메모":e.place):"주행거리 기록";}
    private void render(){if(snapshot==null)return;content.removeAllViews();((Button)findViewById(R.id.vehiclePicker)).setText(snapshot.vehicle.name+" ▾");
        switch(page){case "history":history();break;case "care":care();break;case "analytics":analytics();break;case "settings":settings();break;default:home();}
    }
    private void home(){
        title("오늘도, 좋은 드라이브.");LinearLayout hero=card(content);text(hero,snapshot.vehicle.name,24,true);text(hero,snapshot.vehicle.model,15,false);
        text(hero,Domain.BRAND_LABELS[Domain.index(Domain.BRANDS,snapshot.vehicle.logo)],14,false);
        text(hero,number(displayed(Domain.currentOdometer(snapshot.vehicle,snapshot.entries)))+" "+snapshot.prefs.unit,30,true);
        button(hero,"주행거리 기록",()->openRecord(Domain.TYPES[5],null));text(content,"빠른 기록",19,true);
        for(int i:new int[]{0,1,2,4}){String type=Domain.TYPES[i];button(content,"+ "+Domain.label(type),()->openRecord(type,null));}
        long fuel=0,maintenance=0;String month=Domain.today().substring(0,7);for(Entry e:snapshot.entries)if(e.date.startsWith(month)){if(e.type.equals(Domain.TYPES[0]))fuel+=e.cost;if(e.type.equals(Domain.TYPES[1]))maintenance+=e.cost;}
        LinearLayout summary=card(content);text(summary,"이번 달 유지비",15,false);text(summary,money(fuel+maintenance),25,true);text(summary,"주유 + 정비 · 튜닝 비용은 별도",12,false);
        Double eff=Domain.averageEfficiency(snapshot.entries);text(summary,"평균 연비  "+(eff==null?"—":number(displayed(eff))+" "+snapshot.prefs.unit+"/L"),18,true);text(summary,"연속 주유 기록 기준 추정치",12,false);
        text(content,"다음 관리 항목",19,true);List<Domain.Due> due=Domain.due(snapshot.vehicle,snapshot.entries,snapshot.rules);int shown=0;for(Domain.Due d:due){if(shown++>=2)break;dueCard(d);}if(due.isEmpty())text(content,"관리 탭에서 교체 주기를 추가해 주세요.",14,false);
        text(content,"최근 기록",19,true);if(snapshot.entries.isEmpty())text(content,"첫 번째 기록을 남겨보세요.",15,false);for(int i=0;i<Math.min(3,snapshot.entries.size());i++)recordCard(content,snapshot.entries.get(i));
    }
    private void recordCard(LinearLayout parent,Entry e){LinearLayout row=card(parent);row.setTag("entry-"+e.id);text(row,Domain.label(e.type)+" · "+heading(e),17,true);String sub=e.date;if(!e.type.equals(Domain.TYPES[4]))sub+=" · "+number(displayed(e.odometer))+" "+snapshot.prefs.unit;if(Domain.hasCost(e.type))sub+=" · "+money(e.cost);text(row,sub,13,false);
        if(e.type.equals(Domain.TYPES[0]))text(row,number(e.liters)+" L · 리터당 "+money(e.liters>0?Math.round(e.cost/e.liters):0),13,false);
        if(!e.place.isEmpty())text(row,e.place,14,false);if(!e.address.isEmpty())text(row,e.address,13,false);if(!e.text.isEmpty())text(row,e.text,14,false);
        if(e.type.equals(Domain.TYPES[3]))text(row,"심각도: "+Domain.SEVERITY_LABELS[Domain.index(Domain.SEVERITIES,e.severity)],13,false);
        button(row,"수정 / 삭제",()->openRecord(e.type,e));
    }
    private void history(){title("기록 모아보기");button(content,"+ 새로운 기록",this::chooseType);
        Spinner selector=new Spinner(this);String[] labels=new String[Domain.LABELS.length+1];labels[0]="전체";System.arraycopy(Domain.LABELS,0,labels,1,Domain.LABELS.length);setOptions(selector,labels,"all".equals(filter)?0:Domain.index(Domain.TYPES,filter)+1);content.addView(selector);
        EditText query=new EditText(this);query.setSingleLine(true);query.setHint("항목, 장소, 주소, 메모 검색");query.setText(search);content.addView(query);
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);content.addView(rows);Runnable fill=()->{rows.removeAllViews();int count=0;for(Entry e:snapshot.entries){String hay=(heading(e)+" "+e.date+" "+e.place+" "+e.address+" "+e.text).toLowerCase(Locale.ROOT);if((filter.equals("all")||filter.equals(e.type))&&hay.contains(search.toLowerCase(Locale.ROOT))){recordCard(rows,e);count++;}}if(count==0)text(rows,"해당하는 기록이 없어요.",15,false);};fill.run();
        selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int position,long id){filter=position==0?"all":Domain.TYPES[position-1];fill.run();}public void onNothingSelected(AdapterView<?> p){}});
        query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){search=s.toString();fill.run();}public void afterTextChanged(Editable e){}});
    }
    private void chooseType(){new AlertDialog.Builder(this).setTitle("새로운 기록").setItems(Domain.LABELS,(d,index)->openRecord(Domain.TYPES[index],null)).show();}
    private void dueCard(Domain.Due due){LinearLayout c=card(content);text(c,due.rule.item,17,true);String label=due.status.equals("overdue")?"교체 시기 지남":due.status.equals("soon")?"교체 임박":due.status.equals("ok")?"관리 중":"마지막 정비 기록 없음";text(c,label,14,false);if(due.remainingKm!=null)text(c,"남은 거리 "+number(displayed(due.remainingKm))+" "+snapshot.prefs.unit,14,false);if(due.dueDate!=null)text(c,"예정일 "+due.dueDate,14,false);ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress((int)due.progress);c.addView(bar);button(c,"교체 주기 수정",()->editRule(due.rule));}
    private void care(){title("소모품과 정비");button(content,"+ 정비 기록",()->openRecord(Domain.TYPES[1],null));button(content,"+ 교체 주기 추가",()->editRule(null));for(Domain.Due d:Domain.due(snapshot.vehicle,snapshot.entries,snapshot.rules))dueCard(d);for(Rule r:snapshot.rules)if(!r.enabled){LinearLayout c=card(content);text(c,r.item+" · 사용 안 함",16,false);button(c,"교체 주기 수정",()->editRule(r));}}
    private void analytics(){title("내 차의 통계");long fuel=0,maint=0,tuning=0;double liters=0;TreeMap<String,long[]> months=new TreeMap<>();Map<String,Long> items=new TreeMap<>();
        for(Entry e:snapshot.entries){if(!Domain.hasCost(e.type))continue;int index=e.type.equals(Domain.TYPES[0])?0:e.type.equals(Domain.TYPES[1])?1:2;months.computeIfAbsent(e.date.substring(0,7),k->new long[3])[index]+=e.cost;if(index==0){fuel+=e.cost;liters+=e.liters;}if(index==1){maint+=e.cost;items.merge(Domain.normalizeItem(e.item),e.cost,Long::sum);}if(index==2)tuning+=e.cost;}
        LinearLayout c=card(content);text(c,"총 차량 지출  "+money(fuel+maint+tuning),21,true);text(c,"주유  "+money(fuel)+" / 정비  "+money(maint),14,false);text(c,"튜닝  "+money(tuning),14,false);text(c,"누적 주유량  "+number(liters)+" L",14,false);Double eff=Domain.averageEfficiency(snapshot.entries);text(c,"평균 연비  "+(eff==null?"—":number(displayed(eff))+" "+snapshot.prefs.unit+"/L"),17,true);
        Entry first=null;for(Entry e:snapshot.entries)if(e.type.equals(Domain.TYPES[0])&&(first==null||e.odometer<first.odometer))first=e;double distance=first==null?0:Domain.currentOdometer(snapshot.vehicle,snapshot.entries)-first.odometer;if(distance>0)text(c,"거리당 유지비  "+money(Math.round((fuel+maint)/displayed(distance)))+"/"+snapshot.prefs.unit,14,false);
        text(content,"월별 지출",19,true);long max=1;for(long[] costs:months.values())max=Math.max(max,costs[0]+costs[1]+costs[2]);for(String month:months.descendingKeySet()){long[] costs=months.get(month);LinearLayout m=card(content);text(m,month+"  "+money(costs[0]+costs[1]+costs[2]),17,true);text(m,"주유 "+money(costs[0])+" · 정비 "+money(costs[1])+" · 튜닝 "+money(costs[2]),12,false);ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgress((int)(1000.0*(costs[0]+costs[1]+costs[2])/max));m.addView(bar);}
        if(months.isEmpty())text(content,"기록이 쌓이면 월별 비용을 볼 수 있어요.",15,false);text(content,"정비 항목별 비용",19,true);List<Map.Entry<String,Long>> ranked=new ArrayList<>(items.entrySet());ranked.sort((a,b)->Long.compare(b.getValue(),a.getValue()));for(Map.Entry<String,Long> entry:ranked)text(content,entry.getKey()+"  "+money(entry.getValue()),15,false);
    }
    private void settings(){title("내 차에 맞게, 내 방식대로");LinearLayout vehicle=card(content);text(vehicle,"차량 정보",20,true);text(vehicle,snapshot.vehicle.name+" · "+snapshot.vehicle.model,16,false);button(vehicle,"차량 정보 수정",()->editVehicle(snapshot.vehicle));button(vehicle,"차량 전환 / 추가",this::vehicles);
        LinearLayout appearance=card(content);text(appearance,"표시 설정",20,true);text(appearance,"거리 단위",14,false);Spinner unit=new Spinner(this);setOptions(unit,new String[]{"km","mile"},snapshot.prefs.unit.equals("mile")?1:0);appearance.addView(unit);text(appearance,"테마",14,false);Spinner theme=new Spinner(this);setOptions(theme,new String[]{"기기 설정에 따라감","라이트","다크"},Domain.index(new String[]{"system","light","dark"},snapshot.prefs.theme));appearance.addView(theme);
        button(appearance,"표시 설정 저장",()->{String u=unit.getSelectedItemPosition()==1?"mile":"km",t=new String[]{"system","light","dark"}[theme.getSelectedItemPosition()];String id=snapshot.vehicle.id;mutate(()->{for(Vehicle v:repo.dao.vehicles())if(v.id.equals(id)){v.unit=u;v.theme=t;repo.saveVehicle(v,false);}repo.select(id);});});
        LinearLayout backup=card(content);text(backup,"데이터 백업 / 복원",20,true);text(backup,"앱 삭제나 기기 변경 전에 전체 JSON을 저장해 주세요.",14,false);button(backup,"전체 차량 JSON 내보내기",()->prepareExport(false));button(backup,"현재 차량 CSV 내보내기",()->prepareExport(true));button(backup,"JSON 백업 가져오기",this::openImport);
        LinearLayout offline=card(content);text(offline,"로그인 없이, 기기에 저장",18,true);text(offline,"지도와 주소 검색을 사용하지 않습니다. 장소명·주소는 직접 입력할 수 있고 비워도 저장됩니다.",14,false);text(offline,"Java / XML · Room 로컬 데이터베이스",12,false);
        if(snapshot.vehicles.size()>1)button(content,"현재 차량 삭제",()->new AlertDialog.Builder(this).setTitle("차량 기록 삭제").setMessage(snapshot.vehicle.name+"의 모든 기록과 교체 주기를 삭제합니다.").setNegativeButton("취소",null).setPositiveButton("삭제",(d,w)->{String id=snapshot.vehicle.id;mutate(()->repo.removeVehicle(id));}).show());
    }
    private void vehicles(){if(snapshot==null)return;String[] names=new String[snapshot.vehicles.size()+1];for(int i=0;i<snapshot.vehicles.size();i++)names[i]=snapshot.vehicles.get(i).name;names[names.length-1]="+ 새 차량 추가";new AlertDialog.Builder(this).setTitle("차량 선택").setItems(names,(d,i)->{if(i==snapshot.vehicles.size())editVehicle(null);else{String id=snapshot.vehicles.get(i).id;mutate(()->repo.select(id));}}).show();}
    private String value(View form,int id){return ((EditText)form.findViewById(id)).getText().toString().trim();}
    private void put(View form,int id,String value){((EditText)form.findViewById(id)).setText(value);}
    private void visible(View form,int id,boolean visible){form.findViewById(id).setVisibility(visible?View.VISIBLE:View.GONE);}
    private void setOptions(Spinner s,String[] labels,int selected){ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(adapter);s.setSelection(selected);}
    private int selected(View form,int id){return ((Spinner)form.findViewById(id)).getSelectedItemPosition();}
    private void suggestions(AutoCompleteTextView field){field.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_dropdown_item_1line,Domain.ITEMS));field.setThreshold(0);field.setOnClickListener(v->field.showDropDown());}
    void openRecord(String type,Entry previous){
        if(snapshot==null)return;View form=getLayoutInflater().inflate(R.layout.record_editor,null);boolean fuel=type.equals(Domain.TYPES[0]),maint=type.equals(Domain.TYPES[1]),tuning=type.equals(Domain.TYPES[2]),symptom=type.equals(Domain.TYPES[3]),memo=type.equals(Domain.TYPES[4]),odo=type.equals(Domain.TYPES[5]);
        put(form,R.id.date,previous==null?Domain.today():previous.date);put(form,R.id.odometer,Double.toString(displayed(previous==null?Domain.currentOdometer(snapshot.vehicle,snapshot.entries):previous.odometer)));
        ((TextView)form.findViewById(R.id.odometerLabel)).setText("누적 주행거리 · 필수 ("+snapshot.prefs.unit+")");
        visible(form,R.id.odometerLabel,!memo);visible(form,R.id.odometer,!memo);visible(form,R.id.fuelFields,fuel);visible(form,R.id.itemLabel,maint||tuning);visible(form,R.id.item,maint||tuning);visible(form,R.id.costLabel,Domain.hasCost(type));visible(form,R.id.cost,Domain.hasCost(type));visible(form,R.id.symptomFields,symptom);visible(form,R.id.locationFields,Domain.hasLocation(type));visible(form,R.id.memoLabel,!odo);visible(form,R.id.memo,!odo);
        ((TextView)form.findViewById(R.id.placeLabel)).setText(fuel?"주유소명 · 선택":maint||tuning?"정비소 / 장소명 · 선택":"장소명 · 선택");
        ((TextView)form.findViewById(R.id.memoLabel)).setText(symptom||memo?"내용 · 필수":"메모 · 선택");
        setOptions(form.findViewById(R.id.fuelType),Domain.FUEL_LABELS,previous==null?0:Domain.index(Domain.FUELS,previous.fuelType));setOptions(form.findViewById(R.id.category),Domain.CATEGORIES,previous==null?7:Domain.index(Domain.CATEGORIES,previous.category));setOptions(form.findViewById(R.id.severity),Domain.SEVERITY_LABELS,previous==null?0:Domain.index(Domain.SEVERITIES,previous.severity));
        suggestions(form.findViewById(R.id.item));put(form,R.id.item,previous==null?(maint?Domain.ITEMS[0]:""):previous.item);
        if(previous!=null){put(form,R.id.liters,Double.toString(previous.liters));put(form,R.id.cost,Long.toString(previous.cost));put(form,R.id.place,previous.place);put(form,R.id.address,previous.address);put(form,R.id.memo,previous.text);((CheckBox)form.findViewById(R.id.resolved)).setChecked(previous.resolved);}
        String vehicleId=snapshot.vehicle.id;double factor=snapshot.prefs.unit.equals("mile")?1.609344:1;
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(Domain.label(type)+(previous==null?" 기록":" 수정")).setView(form).setNegativeButton("취소",null).setPositiveButton("저장",null);
        if(previous!=null)builder.setNeutralButton("삭제",(d,w)->new AlertDialog.Builder(this).setTitle("기록 삭제").setMessage("이 기록을 삭제할까요?").setNegativeButton("취소",null).setPositiveButton("삭제",(x,y)->mutate(()->repo.delete(previous))).show());
        AlertDialog dialog=builder.create();activeEditor=dialog;dialog.setOnDismissListener(d->{if(activeEditor==dialog)activeEditor=null;});dialog.show();
        Button save=dialog.getButton(AlertDialog.BUTTON_POSITIVE);save.setTag("record-save");save.setOnClickListener(v->{try{
            Entry e=new Entry();e.id=previous==null?Domain.id():previous.id;e.vehicleId=vehicleId;e.type=type;e.date=Domain.date(value(form,R.id.date));e.odometer=memo?0:Domain.number(value(form,R.id.odometer),"주행거리",false)*factor;
            e.item=maint?Domain.normalizeItem(value(form,R.id.item)):value(form,R.id.item);e.liters=fuel?Domain.number(value(form,R.id.liters),"주유량",true):0;e.cost=Domain.hasCost(type)?Domain.money(value(form,R.id.cost)):0;
            e.fuelType=Domain.FUELS[selected(form,R.id.fuelType)];e.category=Domain.CATEGORIES[selected(form,R.id.category)];e.severity=Domain.SEVERITIES[selected(form,R.id.severity)];e.resolved=((CheckBox)form.findViewById(R.id.resolved)).isChecked();e.place=value(form,R.id.place);e.address=value(form,R.id.address);e.text=value(form,R.id.memo);
            if(previous!=null){e.extraJson=previous.extraJson;e.maintenanceId=previous.maintenanceId;}Domain.validate(e);save.setEnabled(false);
            work(()->{repo.save(e);return repo.snapshot();},s->{dialog.dismiss();loaded(s);Toast.makeText(this,"저장했습니다.",Toast.LENGTH_SHORT).show();},ex->{save.setEnabled(true);((TextView)form.findViewById(R.id.formError)).setText(ex.getMessage());});
        }catch(Exception ex){((TextView)form.findViewById(R.id.formError)).setText(ex.getMessage());}});
    }
    private void editVehicle(Vehicle old){View form=getLayoutInflater().inflate(R.layout.vehicle_editor,null);if(old!=null){put(form,R.id.vehicleName,old.name);put(form,R.id.vehicleModel,old.model);put(form,R.id.vehicleOdometer,Double.toString(old.odometer));put(form,R.id.vehicleDate,old.registrationDate);}else put(form,R.id.vehicleOdometer,"0");setOptions(form.findViewById(R.id.vehicleLogo),Domain.BRAND_LABELS,old==null?0:Domain.index(Domain.BRANDS,old.logo));
        AlertDialog d=new AlertDialog.Builder(this).setTitle(old==null?"새 차량 추가":"차량 정보 수정").setView(form).setNegativeButton("취소",null).setPositiveButton("저장",null).create();d.show();Button save=d.getButton(-1);save.setOnClickListener(v->{try{Vehicle vehicle=new Vehicle();vehicle.id=old==null?Domain.id():old.id;vehicle.name=Domain.required(value(form,R.id.vehicleName),"차량명");vehicle.model=value(form,R.id.vehicleModel);vehicle.logo=Domain.BRANDS[selected(form,R.id.vehicleLogo)];vehicle.odometer=Domain.number(value(form,R.id.vehicleOdometer),"주행거리",false);vehicle.registrationDate=value(form,R.id.vehicleDate);if(!vehicle.registrationDate.isEmpty())Domain.date(vehicle.registrationDate);if(old!=null){vehicle.theme=old.theme;vehicle.unit=old.unit;}save.setEnabled(false);work(()->{repo.saveVehicle(vehicle,old==null);return repo.snapshot();},s->{d.dismiss();loaded(s);},e->{save.setEnabled(true);((TextView)form.findViewById(R.id.vehicleError)).setText(e.getMessage());});}catch(Exception e){((TextView)form.findViewById(R.id.vehicleError)).setText(e.getMessage());}});
    }
    private void editRule(Rule old){View form=getLayoutInflater().inflate(R.layout.rule_editor,null);suggestions(form.findViewById(R.id.ruleItem));if(old!=null){put(form,R.id.ruleItem,old.item);put(form,R.id.ruleKm,old.intervalKm==null?"":old.intervalKm.toString());put(form,R.id.ruleMonths,old.intervalMonths==null?"":old.intervalMonths.toString());((CheckBox)form.findViewById(R.id.ruleEnabled)).setChecked(old.enabled);}
        String vehicleId=snapshot.vehicle.id;int order=snapshot.rules.size();AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("소모품 교체 주기").setView(form).setNegativeButton("취소",null).setPositiveButton("저장",null);if(old!=null)b.setNeutralButton("삭제",(d,w)->mutate(()->repo.dao.deleteRule(old.vehicleId,old.id)));AlertDialog d=b.create();d.show();Button save=d.getButton(-1);save.setOnClickListener(v->{try{Rule r=new Rule();r.id=old==null?Domain.id():old.id;r.vehicleId=vehicleId;r.item=Domain.required(value(form,R.id.ruleItem),"항목");r.enabled=((CheckBox)form.findViewById(R.id.ruleEnabled)).isChecked();r.orderIndex=old==null?order:old.orderIndex;if(!value(form,R.id.ruleKm).isEmpty())r.intervalKm=Domain.number(value(form,R.id.ruleKm),"거리 주기",true);if(!value(form,R.id.ruleMonths).isEmpty()){r.intervalMonths=Integer.parseInt(value(form,R.id.ruleMonths));if(r.intervalMonths<1||r.intervalMonths>1200)throw new IllegalArgumentException("기간은 1~1200개월로 입력해 주세요.");}if(r.enabled&&r.intervalKm==null&&r.intervalMonths==null)throw new IllegalArgumentException("거리 또는 기간 주기를 입력해 주세요.");save.setEnabled(false);work(()->{repo.saveRule(r);return repo.snapshot();},s->{d.dismiss();loaded(s);},e->{save.setEnabled(true);((TextView)form.findViewById(R.id.ruleError)).setText(e.getMessage());});}catch(Exception e){((TextView)form.findViewById(R.id.ruleError)).setText(e.getMessage());}});
    }
    private void prepareExport(boolean csv){
        if(exportFormat!=null){Toast.makeText(this,"파일 저장을 먼저 마쳐 주세요.",Toast.LENGTH_SHORT).show();return;}
        exportFormat=csv?"csv":"json";String vehicleId=snapshot.vehicle.id;
        work(()->csv?Backup.csv(repo.dao.entries(vehicleId)):Backup.exportJson(repo),payload->{exportPayload=payload;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(csv?"text/csv":"application/json");intent.putExtra(Intent.EXTRA_TITLE,"Car-Care-"+Domain.today()+"."+exportFormat);try{startActivityForResult(intent,41);}catch(ActivityNotFoundException e){exportPayload=null;exportFormat=null;error(e);}},e->{exportFormat=null;error(e);});
    }
    private void openImport(){try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),42);}catch(ActivityNotFoundException e){error(e);}}
    @Override protected void onActivityResult(int request,int result,Intent intent){super.onActivityResult(request,result,intent);if(result!=RESULT_OK||intent==null||intent.getData()==null){if(request==41){exportPayload=null;exportFormat=null;}return;}
        android.net.Uri uri=intent.getData();
        if(request==41){String payload=exportPayload;exportPayload=null;exportFormat=null;if(payload==null){error(new IllegalStateException("내보내기를 다시 눌러 주세요."));return;}work(()->{try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("파일을 열 수 없습니다.");out.write(payload.getBytes(StandardCharsets.UTF_8));}return true;},ok->Toast.makeText(this,"백업을 저장했습니다.",Toast.LENGTH_LONG).show(),this::error);}
        if(request==42)work(()->{try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("파일을 열 수 없습니다.");byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){out.write(buffer,0,n);if(out.size()>10_000_000)throw new IOException("백업 파일은 10MB 이하여야 합니다.");}return Backup.parse(out.toString("UTF-8"));}},plan->{String message=plan.wholeGarage?"현재 기록 전체를 백업의 "+plan.vehicles.size()+"대 차량으로 교체합니다. 기존 기록을 먼저 내보냈는지 확인해 주세요.":"기존 기록을 유지하고 새 차량으로 가져옵니다.";new AlertDialog.Builder(this).setTitle("JSON 백업 가져오기").setMessage(message).setNegativeButton("취소",null).setPositiveButton("가져오기",(d,w)->mutate(()->Backup.apply(repo,plan))).show();},this::error);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("page",page);out.putString("filter",filter);out.putString("search",search);}
    @Override protected void onDestroy(){if(activeEditor!=null)activeEditor.dismiss();if(repo!=null)io.execute(repo::close);io.shutdown();super.onDestroy();}
}
