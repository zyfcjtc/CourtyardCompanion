package dev.y700.duallab;

import android.app.NotificationManager;
import android.content.*;
import android.content.res.Configuration;
import android.view.WindowInsetsController;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Single activity state and action boundary. Game frames never enter Compose. */
final class Hub implements SharedPreferences.OnSharedPreferenceChangeListener {
 static final int HOME=0,TASK=1,LOG=2,OPTIONS=3,PREVIEW=4,RESULTS=5,EDITOR=6,GUIDE=7;
 static final int BG=0xff111b29,SURFACE=0xff1c293a,EDGE=0xff3a4757,MINT=0xffffab96,
   WHITE=0xfff3e9d7,MUTED=0xffc3b9ac,GOLD=0xffe9c483,INK=0xff351e1b,ROSE=0xffffbbb3;
 static final String ENTRY="entrance",DAILY="daily",KEY="v9-selection",GUIDE_DONE="preparation-seen";
 final String[] titles={"首页","任务","日志","设置"};
 final Main a;
 final PlanManager ui;
 final FrameLayout base;
 final LinearLayout dual;
 final CourtyardSurface surface;
 PlanManager.EditorSession editor;
 final SharedPreferences prefs,plans;
 final ArrayDeque<String[]> events=new ArrayDeque<>();
 final SimpleDateFormat clock=new SimpleDateFormat("HH:mm:ss",Locale.CHINA);
 final Runnable preferencesChanged=this::refresh;
 final Runnable progress=this::tick;
 boolean ticking(){
  return !a.disposed&&a.visible&&!a.panelRun.off()&&
   (a.bot!=null&&a.bot.running&&(tab==HOME||tab==LOG||tab==RESULTS)||tab==HOME&&a.auto.busy());
 }
 void tick(){
  if(!ticking())return;
  surface.changed();
  base.postDelayed(progress,1000);
 }
 int tab=HOME,returnTo=HOME,guideReturn=HOME;
 boolean example;
 int selectionRevision;
 String latest="正在连接 Shizuku",selected=ENTRY;
 List<Label> labels;
 Label current;
 long lastStart;
 void started(){lastStart=SystemClock.elapsedRealtime();surface.resetOptions();}
 boolean justStarted(){return lastStart!=0&&SystemClock.elapsedRealtime()-lastStart<650;}
 String version(){
  try{return a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}
  catch(Exception missing){return "";}
 }
 Hub(Main activity,LinearLayout preview){
  a=activity;dual=preview;ui=a.plans;prefs=a.getPreferences(0);
  plans=a.getSharedPreferences("run_plans",0);
  plans.registerOnSharedPreferenceChangeListener(this);
  a.dashboard.prefs.registerOnSharedPreferenceChangeListener(this);
  base=new FrameLayout(a);base.setBackgroundColor(BG);base.addView(dual,-1,-1);
  surface=new CourtyardSurface(this);base.addView(surface.view,-1,-1);
 }
 void dispose(){
  plans.unregisterOnSharedPreferenceChangeListener(this);
  a.dashboard.prefs.unregisterOnSharedPreferenceChangeListener(this);
  base.removeCallbacks(preferencesChanged);base.removeCallbacks(progress);forgetProfile();
 }
 public void onSharedPreferenceChanged(SharedPreferences source,String key){
  if(a.disposed)return;
  if(source==plans){
   invalidatePlans();
   if(plans.getAll().isEmpty())RealmReminders.cancelAll(a);
  }
  else if(key==null||key.startsWith("role.")||key.equals("preferred"))forgetProfile();
  else return;
  // A single edit can touch several aliases. Rebind once after all keys are updated.
  if(a.visible&&tab!=PREVIEW){
   base.removeCallbacks(preferencesChanged);base.postOnAnimation(preferencesChanged);
  }
 }
 void invalidatePlans(){labels=null;current=null;selectionRevision++;}
 void participantsChanged(boolean modeOnly){
  if(modeOnly)surface.resetOptions();else forgetProfile();
 }
 void forgetProfile(){
  events.clear();surface.resetOptions();latest="请核对当前实例和方案";invalidatePlans();
 }
 // Start only the configuration the user saw. PlanManager compares it with storage again.
 static final class Label {
  final String id,name,summary,detail,issue;
  final RunPlan plan;
  Label(RunPlan p,String issue){
   this.issue=issue;plan=p;
   id=p.id;name=p.name;
   String realm=p.realm.enabled()?"  ·  "+p.realm.summary():"";
   if(p.dailyOnly()){
    summary=detail=(p.dailyMask()==1?"本体日常":"双号日常")+"  ·  庭院一键完成"+realm;
    return;
   }
   detail=p.battle.title()+(p.daily?" · 含日常":"")+realm;
   String limits=p.battle.title()+"  ·  "+(p.battle.kind==Battle.BOTH?"每号 ":"")+p.rounds+" 轮"+(p.minutes>0?"  ·  "+p.minutes+" 分钟":"");
   summary=limits+(p.daily?"  ·  含日常":"")+(p.swap[0]||p.swap[1]?"  ·  自动换装":"")+realm;
  }
 }
 void loadLabels(){
  if(labels!=null)return;
  labels=new ArrayList<>();
  for(RunPlan plan:ui.db.all())labels.add(new Label(plan,a.dashboard.current==null?null:ui.invalid(plan)));
  select(prefs.getString(KEY,labels.size()==1?labels.get(0).id:ENTRY));
 }
 void select(String id){
  current=null;
  for(Label label:labels)if(label.id.equals(id)){current=label;break;}
  selected=current!=null||DAILY.equals(id)?id:ENTRY;
 }
 int dp(int n){return ui.dp(n);}
 LinearLayout col(){return ui.row(true);}
 void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
 TextView text(String s,int size,int color){return ui.tx(s,size,color);}
 void systemBars(){
  WindowInsetsController bars=a.getWindow().getInsetsController();
  if(bars==null)return;
  String demo=a.uiPreview?a.getIntent().getStringExtra("layout"):null;
  int night=a.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK;
  // The live preview and the frame behind the phone mockup are always dark.
  boolean dark=tab==PREVIEW||"phone".equals(demo)||demo==null&&night==Configuration.UI_MODE_NIGHT_YES;
  int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
  bars.setSystemBarsAppearance(dark?0:mask,mask);
 }
 void resize(){systemBars();refresh();}
 void pick(String id){
  if(tab!=TASK||labels==null)return;
  if(ui.blocked()){ui.toast("请先结束当前操作");return;}
  if(!id.equals(selected))surface.resetOptions();
  prefs.edit().putString(KEY,id).apply();
  select(id);show(HOME);
 }
 void edit(RunPlan original,boolean copy,boolean quick){
  if(tab!=TASK||ui.blocked()||!ui.hasOwner()){ui.toast("请先连接服务并结束当前操作");return;}
  if(original!=null&&(!ui.current(original)||!ui.available(original))){ui.toast("请先核对方案和游戏实例");return;}
  editor=ui.new EditorSession(original,copy,quick);
  show(EDITOR);
 }
 void cancelEditor(){show(TASK);}
 void planSaved(String id){
  surface.resetOptions();
  prefs.edit().putString(KEY,id).apply();
  invalidatePlans();refresh();
 }
 void planRemoved(String id){
  RealmReminders.cancel(a,id);
  if(id.equals(selected)){surface.resetOptions();prefs.edit().putString(KEY,ENTRY).apply();}
  invalidatePlans();refresh();
 }
 // Keep notifications, previews and configured installations on their usual route.
 void openInitial(String action){
  if(a.uiPreview||action!=null&&!Intent.ACTION_MAIN.equals(action)||
     prefs.contains(GUIDE_DONE)||prefs.contains(KEY)||!plans.getAll().isEmpty()){
   show(HOME);return;
  }
  openGuide();
 }
 void openGuide(){
  guideReturn=tab==OPTIONS?OPTIONS:HOME;
  show(GUIDE);
 }
 void finishGuide(){
  if(tab!=GUIDE)return;
  if(!a.uiPreview&&guideReturn==HOME)prefs.edit().putBoolean(GUIDE_DONE,true).apply();
  show(guideReturn);
 }
 boolean guideConnected(){return a.bridge!=null&&a.bridge.isBinderAlive();}
 String guideGame(){
  if(!guideConnected())return "连接后检测";
  Instances list=a.dashboard.current;
  if(list==null)return a.dashboard.failed?"检测失败":"正在检测";
  if(!list.installed)return "未找到本体";
  return list.useClones?"本体和分身":"仅本体";
 }
 void preview(){show(PREVIEW);}
 void results(){
  returnTo=tab==LOG?LOG:HOME;example=false;show(RESULTS);
 }
 void showExample(boolean sample){example=sample;show(RESULTS);}
 void backFromResults(){if(example)showExample(false);else show(returnTo);}
 void show(int which){
  if(which!=EDITOR)editor=null;
  tab=which;systemBars();
  dual.setVisibility(which==PREVIEW?View.VISIBLE:View.GONE);
  surface.view.setVisibility(which==PREVIEW?View.GONE:View.VISIBLE);
  a.updateMeter();refresh();
  if((which==HOME||which==OPTIONS)&&a.updates!=null){a.updates.schedule();a.hot.schedule();}
 }
 void refresh(){
  if(a.disposed)return;
  a.hot.applyIfIdle();
  base.removeCallbacks(progress);
  if(tab==HOME||tab==TASK)loadLabels();
  surface.changed();
  if(ticking())base.postDelayed(progress,1000);
 }
 // Background notices belong in the session log without replacing the current task status.
 void event(String msg){
  String line=msg.replace('\n',' ');
  events.addFirst(new String[]{clock.format(new Date()),line.length()>210?line.substring(0,210):line});
  if(events.size()>120)events.removeLast();
 }
 void record(String msg){
  if(a.disposed||msg==null||msg.isEmpty())return;
  if(msg.equals("已清除本地记录"))forgetProfile();
  if(!msg.equals(latest)||events.isEmpty())event(msg);
  latest=msg;
  if(a.visible&&tab!=PREVIEW)refresh();
 }
 String state(){
  if(a.active||a.closing||a.retiring||a.opening||a.auto.busy()||a.login.busy()||a.bot!=null&&a.bot.running)
   return a.sessionTitle(false);
  if(a.bridge==null)return "等待 Shizuku";
  if(a.dashboard.current==null)return a.dashboard.failed?"检测失败，请重试":"正在检测实例";
  if(a.slots[0].user<0)return "未检测到游戏";
  return current!=null&&current.issue!=null?"方案不可用":"准备就绪";
 }
 String dailyName(){return ui.hasPair()?"双号日常":"本体日常";}
 String taskName(){
  return current!=null?current.name:DAILY.equals(selected)?dailyName():"自动登录";
 }
 String detail(){
  Tasks bot=a.bot;
  if(bot!=null&&bot.running&&bot.plan!=null&&bot.total>0)return bot.plan.title()+"  ·  本次 "+bot.total+" 轮";
  if(current!=null)return current.issue==null?current.detail:current.issue;
  return DAILY.equals(selected)?"庭院事务一键完成  ·  不挑战副本":"仅进入庭院。后台登录会收起助手，前台登录会保留当前页面。";
 }
 String instanceLabel(){
  if(a.dashboard.current==null)return a.dashboard.failed?"检测失败，请重试":"等待检测";
  if(a.slots[0].user<0)return "未找到本体";
  return ui.hasPair()?"本体和分身":"仅本体";
 }
 static void set(TextView view,String value){
  if(!TextUtils.equals(view.getText(),value))view.setText(value);
 }
 enum Controls {
  CLOSING("正在结束所有画面"),MANUAL("继续备战"),RUNNING("停止任务"),
  OPENING("全部结束"),ACTIVE("全部结束"),IDLE("后台登录");
  final String label;
  Controls(String label){this.label=label;}
  boolean canStart(){return this==IDLE||this==ACTIVE;}
 }
 Controls controls(){
  if(a.closing||a.retiring)return Controls.CLOSING;
  if(a.bot!=null&&a.bot.running&&a.bot.manual&&!a.bot.automaticPrep&&a.bot.phase!=0)return Controls.MANUAL;
  if(a.auto.busy()||a.login.busy()||a.bot!=null&&a.bot.running)return Controls.RUNNING;
  if(a.opening||a.active&&a.testing)return Controls.OPENING;
  return a.active?Controls.ACTIVE:Controls.IDLE;
 }
 boolean ready(){
  if(a.loadingResources){ui.toast("正在读取本机资源，请稍后重试");return false;}
  if(!a.visible||a.disposed||!a.canAutomate()||ui.blocked()){a.note("请先结束当前操作");return false;}
  if(a.bridge==null||a.dashboard.current==null){a.dashboard.refresh(false);return false;}
  if(!ui.hasOwner()){a.note("未找到可用的阴阳师本体");return false;}
  if(!a.templates){a.note("当前为基础版，请在游戏预览中手动启动");return false;}
  return true;
 }
 void login(boolean background){
  if(!ready())return;
  a.auto.start(ui.taskMask(),null);
  if(a.auto.busy()){lastStart=SystemClock.elapsedRealtime();if(background)a.moveTaskToBack(true);}
 }

 boolean notifications(){return a.getSystemService(NotificationManager.class).areNotificationsEnabled();}
 void changeNotifications(){
  if(a.uiPreview){ui.toast("界面预览不申请通知权限");return;}
  if(!notifications()&&Build.VERSION.SDK_INT>=33&&!prefs.getBoolean("requested-notify",false)){
   prefs.edit().putBoolean("requested-notify",true).apply();
   a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},54);
  }else{
   try{a.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()));}
   catch(ActivityNotFoundException e){ui.toast("请到系统设置管理通知");}
  }
 }
}
