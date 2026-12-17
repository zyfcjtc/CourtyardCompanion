package dev.y700.duallab;

import android.app.*;
import android.content.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Dashboard {
 final Main a;
 final SharedPreferences prefs;
 volatile Instances current;
 int revision;
 Dashboard(Main main){a=main;prefs=a.getSharedPreferences("profiles",0);}
 String alias(int id){return prefs.getString("role."+id,"");}
 String name(int i){
  int id=a.slots[i].user;
  String label=i==0?"本体":i==1?"分身":"分身 "+i;
  String nick=id<0?"":alias(id);
  return label+(id<0?"":(" · "+id))+(nick.isEmpty()?"":" · "+nick);
 }
 void refresh(boolean show){
  if(a.bridge==null){a.connect(true);return;}
  if(a.active||a.opening){if(show)dialog();return;}
  int token=++revision;
  a.note("正在检测本机的游戏实例…");
  a.work.execute(()->{
   try{
    Instances list=new Instances(a.call(6,0,null));
    a.ui.post(()->{
     if(a.isDestroyed()||token!=revision||a.active||a.opening)return;
     current=list;assign(prefs.getInt("preferred",-1));
     a.note("本体"+(list.installed?"可用":"未找到")+"    ·    可用分身 "+list.clones.length+"    ·    在「实例与登录」选择要启动的账号");
     if(show)dialog();
    });
   }catch(Exception e){a.note("检测失败，请检查 Shizuku 和游戏版本");}
  });
 }
 void assign(int preferred){
  int[] order=current.order(preferred);
  for(int i=0;i<order.length;i++)a.slots[i].user=order[i];
 }
 void settings(){
  for(String action:new String[]{"android.settings.MANAGE_CLONED_APPS_SETTINGS","com.android.settings.ThirdAppManageMultiSpaceActivity",Settings.ACTION_APPLICATION_SETTINGS,Settings.ACTION_SETTINGS}){
   try{
    Intent it=new Intent(action);if(action.startsWith("com.android."))it.setPackage("com.android.settings");
    a.startActivity(it);return;
   }catch(ActivityNotFoundException|SecurityException ignored){}
  }
  a.note("请在系统设置中搜索应用分身，返回后重新检测");
 }
 void dialog(){
  if(a.opening||a.bot!=null&&a.bot.running){a.note("请先结束当前任务或等待启动完成");return;}
  if(current==null){refresh(true);return;}
  if(a.testing&&a.active){a.note("请先结束触控测试");return;}
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(36,8,36,10);
  box.addView(a.txt("勾选要启动的实例。备注用于区分角色和预设，请勿填写账号、密码。",14,0xffb6d9f4));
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
  if(current.clones.length>1&&!a.active){
   Button choice=new Button(a);choice.setText("切换任务分身");box.addView(choice);
  }
  box.addView(a.txt("本体与任务分身可执行双号任务。其余分身仅供预览和手动操作。若出现系统选择器，请按屏幕对应实例选择。",13,0xffadbdcc));
  if(a.active){
   Button login=new Button(a);login.setText("进入游戏 · 学习按钮 / 使用已有登录状态");box.addView(login);
  }else{
   Button setup=new Button(a);setup.setText("打开系统分身设置");box.addView(setup);
   box.addView(a.txt("新增分身由系统管理，返回后重新检测。首次登录、验证码和选角请在游戏内完成。",13,0xffadbdcc));
  }
  Button wipe=new Button(a);wipe.setText("清除本地角色备注、按钮与预设");box.addView(wipe);
  ScrollView sc=new ScrollView(a);sc.addView(box);
  AlertDialog d=new AlertDialog.Builder(a).setTitle("实例与登录  ·  已检测到 "+current.clones.length+" 个分身").setView(sc)
   .setPositiveButton("启动所选",(q,n)->{
    save(aliases);int mask=0;
    for(int i=0;i<checks.length;i++)if(checks[i]!=null&&checks[i].isEnabled()&&checks[i].isChecked())mask|=1<<i;
    if(mask!=0)a.openSet(mask,false);else a.note("已保存备注，没有要启动的新实例");
   }).setNeutralButton("保存备注",(q,n)->save(aliases)).setNegativeButton("取消",null).create();
  for(int j=0;j<box.getChildCount();j++)if(box.getChildAt(j) instanceof Button){
   Button btn=(Button)box.getChildAt(j);
   if(btn==wipe)btn.setOnClickListener(v->new AlertDialog.Builder(a).setTitle("清除本地记录？").setMessage("仅清除助手的角色备注、按钮和预设。游戏内数据会保留。")
    .setNegativeButton("取消",null).setPositiveButton("清除",(q,n)->{d.dismiss();a.login.clear();prefs.edit().clear().apply();a.getSharedPreferences("rosters",0).edit().clear().apply();a.note("已清除本地记录");}).show());
   else if(btn.getText().equals("切换任务分身"))btn.setOnClickListener(v->{
    String[] names=new String[current.clones.length];
    for(int k=0;k<names.length;k++)names[k]="分身 · "+current.clones[k]+"  "+alias(current.clones[k]);
    new AlertDialog.Builder(a).setTitle("选择任务分身").setItems(names,(q,k)->{
     d.dismiss();save(aliases);prefs.edit().putInt("preferred",current.clones[k]).apply();assign(current.clones[k]);dialog();
    }).show();
   });
   else btn.setOnClickListener(v->{d.dismiss();if(a.active)a.login.menu();else settings();});
  }
  d.show();
 }
 void save(EditText[] aliases){
  SharedPreferences.Editor e=prefs.edit();
  for(int i=0;i<aliases.length;i++)if(aliases[i]!=null)e.putString("role."+a.slots[i].user,aliases[i].getText().toString().trim());
  e.apply();
 }
}
