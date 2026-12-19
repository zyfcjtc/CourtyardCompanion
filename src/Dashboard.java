package dev.y700.duallab;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;

final class Dashboard {
 final Main a;
 private static final String USE_CLONES="use-game-clones";
 final SharedPreferences prefs;
 volatile Instances current;
 boolean failed;
 int revision;
 Dashboard(Main main){a=main;prefs=a.getSharedPreferences("profiles",0);}
 String alias(int id){return prefs.getString("role."+id,"");}
 String instance(int i){return Instances.previewLabel(i,null);}
 String name(int i){
  Main.Slot slot=a.slots[i];
  if(slot.user<0)return instance(i);
  String nick=i<2&&a.active&&!a.testing&&slot.id>0?a.names.label(i):null;
  return Instances.previewLabel(i,nick==null||nick.isEmpty()?alias(slot.user):nick);
 }
 private boolean idle(){
  return !a.disposed&&!a.isFinishing()&&!a.isDestroyed()&&!a.active&&!a.opening&&!a.closing&&!a.retiring;
 }
 boolean canSwitch(Instances shown){
  return shown!=null&&shown==current&&shown.clones.length!=0&&a.visible&&idle()&&
    !a.plans.blocked()&&!a.panelRun.running()&&a.bridge!=null&&a.bridge.isBinderAlive();
 }
 boolean switchClones(Instances shown,boolean enabled){
  if(!canSwitch(shown))return false;
  if(enabled==shown.useClones)return true;
  a.getPreferences(0).edit().putBoolean(USE_CLONES,enabled).apply();
  revision++;
  assign(shown.withClones(enabled),prefs.getInt("preferred",-1));
  a.note(enabled?"双号模式 · 本体和分身":"单人模式 · 仅使用本体",RunSteps.Notice.IDLE);
  return true;
 }
 private void changed(){
  a.hub.invalidatePlans();
  if(a.visible){a.hub.refresh();a.updateMeter();}
 }
 // Keep the old slot IDs for comparison, but revoke permission to use them
 // until a scan for this service has finished. Never reorder a live display.
 void invalidate(){
  revision++;current=null;failed=false;changed();
 }
 boolean canLaunch(int mask,boolean test){
  if(a.uiPreview)return false;
  Instances list=current;
  if(list==null||a.bridge==null||!a.bridge.isBinderAlive())return false;
  int[] users=new int[a.slots.length];
  for(Main.Slot s:a.slots)users[s.i]=s.user;
  return list.canLaunch(users,mask,test);
 }
 void refresh(boolean show){
  if(a.uiPreview){
   if(show){a.plans.toast("界面预览使用模拟账号");return;}
   if(current==null)assign(new Instances("0,1,1").withClones(a.getPreferences(0).getBoolean(USE_CLONES,true)),-1);
   return;
  }
  if(!idle()){
   if(show&&a.active&&current!=null)dialog();
   return;
  }
  invalidate();
  IBinder service=a.bridge;
  if(service==null||!service.isBinderAlive()){a.connect(true);return;}
  Instances.Scan scan=new Instances.Scan(revision,service);
  a.note("正在检测本机的游戏实例…");
  a.work.execute(()->{
   try{
    Instances list=new Instances(a.call(6,0,null));
    a.ui.post(()->publish(scan,list,show));
   }catch(Exception e){a.ui.post(()->publish(scan,null,false));}
  });
 }
 private void publish(Instances.Scan scan,Instances list,boolean show){
  if(!scan.current(revision,a.bridge,idle()))return;
  if(list==null||!a.bridge.isBinderAlive()){
   failed=true;changed();a.note("检测失败，请在设置中重新检测游戏实例");return;
  }
  list=list.withClones(a.getPreferences(0).getBoolean(USE_CLONES,true));
  assign(list,prefs.getInt("preferred",-1));
  a.note(!list.installed?"未找到阴阳师本体，请安装后重新检测":
    list.useClones?"本体可用    ·    可用分身 "+list.clones.length:"本体可用",RunSteps.Notice.IDLE);
  if(show)dialog();
 }
 private void assign(Instances list,int preferred){
  int[] order=list.order(preferred);
  if(a.slots[0].user>=0&&(a.slots[0].user!=order[0]||a.slots[1].user!=order[1]))
   a.hub.participantsChanged(current!=null&&current.useClones!=list.useClones);
  for(int i=0;i<order.length;i++)a.slots[i].user=order[i];
  current=list;changed();
 }
 void settings(){
  for(String action:new String[]{"android.settings.MANAGE_CLONED_APPS_SETTINGS","com.android.settings.ThirdAppManageMultiSpaceActivity",Settings.ACTION_APPLICATION_SETTINGS,Settings.ACTION_SETTINGS}){
   try{
    Intent it=action.startsWith("com.android.")?new Intent().setClassName("com.android.settings",action):new Intent(action);
    a.startActivity(it);return;
   }catch(ActivityNotFoundException|SecurityException ignored){}
  }
  a.note("请在系统设置中搜索应用分身，返回后重新检测");
 }
 void dialog(){
  if(!a.visible||a.isFinishing()||a.isDestroyed())return;
  if(a.plans.blocked()){a.note("请先结束当前操作");return;}
  Instances list=current;
  if(list==null||a.bridge==null){refresh(true);return;}
  if(!list.installed){
   new AlertDialog.Builder(a).setTitle("未找到阴阳师本体").setMessage("请在当前系统用户下安装游戏后重新检测。")
    .setNegativeButton("取消",null).setPositiveButton("重新检测",(d,i)->refresh(true)).show();
   return;
  }
  boolean pair=a.plans.hasPair();
  int serial=a.queue,token=revision;
  IBinder service=a.bridge;
  BooleanSupplier valid=()->{
   if(a.visible&&!a.isFinishing()&&!a.plans.blocked()&&current==list&&token==revision&&
      serial==a.queue&&service==a.bridge&&service.isBinderAlive())return true;
   a.plans.toast("实例状态已变化，请重新打开「实例与登录」");return false;
  };
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(36,8,36,10);
  box.addView(a.txt((pair?"勾选要启动的实例。":"")+"备注只用于区分实例和预设，请勿填写账号、密码。",14,0xffb6d9f4));
  CheckBox[] checks=new CheckBox[Instances.LIMIT];
  EditText[] aliases=new EditText[Instances.LIMIT];
  for(Main.Slot slot:a.slots)if(slot.user>=0){
   int i=slot.i;
   LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
   CheckBox check=checks[i]=new CheckBox(a);
   check.setText((i==0?"本体":i==1?"任务分身":"分身 "+i)+" · "+slot.user+(slot.id>=0?"  运行中":""));
   check.setEnabled(slot.id<0);check.setChecked(slot.id<0&&i<2);
   row.addView(check,new LinearLayout.LayoutParams(0,-2,1));
   EditText alias=aliases[i]=new EditText(a);alias.setSingleLine();alias.setHint("角色备注（可选）");
   alias.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(20)});
   alias.setText(alias(slot.user));alias.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
   row.addView(alias,new LinearLayout.LayoutParams(0,-2,1));box.addView(row);
  }
  if(pair&&list.clones.length>1&&!a.active){
   Button choice=new Button(a);choice.setText("切换任务分身");box.addView(choice);
  }
  if(pair)box.addView(a.txt("本体与任务分身可执行双号任务。其余分身仅供预览和手动操作。若出现系统选择器，请按屏幕对应实例选择。",13,0xffadbdcc));
  Button automatic=new Button(a);automatic.setText("自动进入庭院 · 使用已登录角色");box.addView(automatic);
  box.addView(a.txt("自动登录使用游戏当前区服和已勾选角色。要切换区服或角色，请先在游戏里切换。",13,0xffadbdcc));
  if(a.active){
   Button login=new Button(a);login.setText("进入游戏 · 学习按钮 / 使用已有登录状态");box.addView(login);
  }else if(pair){
   Button setup=new Button(a);setup.setText("打开系统分身设置");box.addView(setup);
  }
  if(!a.active){
   Button detect=new Button(a);detect.setText("重新检测游戏实例");box.addView(detect);
   box.addView(a.txt("首次登录及验证请在游戏内完成。自动登录可在亮屏时切到后台。",13,0xffadbdcc));
  }
  Button wipe=new Button(a);wipe.setText("清除本地角色备注、登录记录、预设和方案");box.addView(wipe);
  ScrollView sc=new ScrollView(a);sc.addView(box);
  AlertDialog d=new AlertDialog.Builder(a).setTitle(pair?"实例与登录  ·  已检测到 "+list.clones.length+" 个分身":"实例与登录  ·  本体").setView(sc)
   .setPositiveButton("启动所选",(q,n)->{
    if(!valid.getAsBoolean())return;
    save(aliases);int mask=0;
    for(int i=0;i<checks.length;i++)if(checks[i]!=null&&checks[i].isEnabled()&&checks[i].isChecked())mask|=1<<i;
    if(mask!=0){a.openPreview();a.openSet(mask,false);}else a.note("已保存备注，没有要启动的新实例");
   }).setNeutralButton("保存备注",(q,n)->{if(valid.getAsBoolean())save(aliases);}).setNegativeButton("取消",null).create();
  for(int j=0;j<box.getChildCount();j++)if(box.getChildAt(j) instanceof Button){
   Button btn=(Button)box.getChildAt(j);
   btn.setOnClickListener(v->{
    if(!valid.getAsBoolean()){d.dismiss();return;}
    if(btn==automatic){
     int mask=0;for(int i=0;i<2;i++)if(a.slots[i].id>=0||checks[i]!=null&&checks[i].isChecked())mask|=1<<i;
     if(mask==0){a.plans.toast(pair?"请选择本体或任务分身":"请勾选本体");return;}
     d.dismiss();save(aliases);a.auto.start(mask,null);
    }else if(btn==wipe){
     new AlertDialog.Builder(a).setTitle("清除本地记录？").setMessage("将清除角色备注、登录记录、旧版小图、预设、方案、最近任务摘要和关屏自检结果。游戏内数据会保留。")
      .setNegativeButton("取消",null).setPositiveButton("清除",(q,n)->{
       d.dismiss();if(!valid.getAsBoolean())return;
       a.login.clear();a.auto.clear();new PlanStore(a).clear();RunHistory.clear(a);a.panelRun.clear();
       prefs.edit().clear().apply();a.getSharedPreferences("rosters",0).edit().clear().apply();a.note("已清除本地记录");
      }).show();
    }else if(btn.getText().equals("切换任务分身")){
     String[] names=new String[list.clones.length];
     for(int k=0;k<names.length;k++)names[k]="分身 · "+list.clones[k]+"  "+alias(list.clones[k]);
     new AlertDialog.Builder(a).setTitle("选择任务分身").setItems(names,(q,k)->{
      d.dismiss();if(!valid.getAsBoolean())return;
      save(aliases);prefs.edit().putInt("preferred",list.clones[k]).apply();
      revision++;assign(list,list.clones[k]);dialog();
     }).show();
    }else{
     d.dismiss();
     if(btn.getText().equals("重新检测游戏实例"))refresh(true);
     else if(a.active){a.openPreview();a.login.menu();}else settings();
    }
   });
  }
  d.show();
 }
 void save(EditText[] aliases){
  SharedPreferences.Editor e=prefs.edit();
  for(int i=0;i<aliases.length;i++)if(aliases[i]!=null)e.putString("role."+a.slots[i].user,aliases[i].getText().toString().trim());
  e.apply();
 }
}
