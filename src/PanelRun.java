package dev.y700.duallab;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;

/** One voluntary, foreground-only display lease. Never unlock or wake a sleeping device. */
final class PanelRun {
 private static final String TESTED="panel.test.2";
 private static final String HELP="只关闭内屏，设备仍然解锁。请保持助手全屏，放在安全位置，避免盲触。需要中止时按电源键锁屏，再重新点亮。";
 private final Main a;
 private final SharedPreferences prefs;
 private final Display display;
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private Session session;
 private boolean swallowing,protectUntilOn;
 private int pauses;
 private int handledKey=-1;
 private long blockUntil;

 PanelRun(Main owner){
  a=owner;prefs=a.getPreferences(0);
  display=a.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
 }
 boolean fullScreen(){
  Display current=a.getDisplay();
  return current!=null&&current.getDisplayId()==Display.DEFAULT_DISPLAY&&!a.isInMultiWindowMode()&&!a.isInPictureInPictureMode();
 }
 boolean tested(){return Build.FINGERPRINT.equals(prefs.getString(TESTED,""));}
 boolean probing(){return session!=null&&session.test;}
 boolean running(){return session!=null;}
 boolean off(){return session!=null&&session.sent;}
 void clear(){prefs.edit().remove(TESTED).apply();}
 CheckBox choice(LinearLayout parent){
  CheckBox box=a.plans.check("本次进入庭院后关闭内屏（实验）",false);
  box.setEnabled(tested());parent.addView(box);
  parent.addView(a.plans.tx(tested()?HELP+" 最长 30 分钟，超时仅恢复显示。":"先到「设置 → 关屏运行」完成本机自检。",13,Hub.MUTED));
  return box;
 }
 void explain(){
  if(!fullScreen()){a.plans.toast("请在主屏全屏打开助手");return;}
  if(a.active||a.plans.blocked()||running()){a.plans.toast("请先结束当前画面再自检");return;}
  if(a.bridge==null){a.connect(true);return;}
  if(!a.plans.hasPair()){a.plans.toast("关屏自检需要两个可用实例");return;}
  int revision=a.dashboard.revision;
  new AlertDialog.Builder(a).setTitle("关屏运行 · 实验")
   .setMessage(HELP+"\n\n自检会在两块虚拟屏上运行独立触控测试，短测约 8 秒，长测可选 2 分钟或 30 分钟。结束后自动恢复显示，不启动游戏。\n\n通过后，可在双号日常或双号自动组队的「运行设置」里勾选关屏运行。请保持助手在前台，切换应用时恢复显示。")
   .setNeutralButton("选择长测",(d,k)->new AlertDialog.Builder(a).setTitle("选择关屏自检时长")
    .setItems(new String[]{"2 分钟 · 交替触摸 24 次","30 分钟 · 验证到时亮屏"},(q,i)->{
     if(i==0)test(24,revision);
     else new AlertDialog.Builder(a).setTitle("开始 30 分钟自检？").setMessage(HELP+"\n\n测试期间请勿离开设备。结束后恢复显示，不会启动游戏。")
      .setNegativeButton("取消",null).setPositiveButton("开始长测",(b,j)->test(0,revision)).show();
    }).setNegativeButton("取消",null).show()).setNegativeButton("取消",null)
   .setPositiveButton(tested()?"重新自检":"开始自检",(d,k)->test(4,revision)).show();
 }
 private void test(int target,int revision){
  if(a.active||!a.visible||!a.canAutomate()||running()||a.plans.blocked()||!fullScreen())return;
  if(a.dashboard.revision!=revision||!a.plans.hasPair()||!a.dashboard.canLaunch(3,true)){
   a.plans.toast("实例已变化，请重新打开关屏自检");return;
  }
  clear();a.hub.page=-1;
  Session s=new Session(null,target);session=s;
  a.openSet(3,true);s.serial=a.queue;
  if(!a.active||!a.testing){session=null;return;}
  a.note("关屏自检准备中，请留在助手内");
  s.schedule(350);
 }
 int foreground(){return pauses;}
 void paused(){pauses++;restore();}
 void request(Tasks task,int reviewed){
  if(session!=null||!tested()||!a.plans.hasPair()||task!=a.bot||!task.running||a.testing||!a.visible||!a.canAutomate()||
      reviewed!=pauses||!fullScreen())return;
  session=new Session(task,0);
  session.schedule(350);
 }
 boolean key(KeyEvent e){
  if(!running()&&e.getKeyCode()!=handledKey)return false;
  if(e.getAction()==KeyEvent.ACTION_DOWN){handledKey=e.getKeyCode();restore();}
  else if(e.getAction()==KeyEvent.ACTION_UP)handledKey=-1;
  return true;
 }
 boolean touch(MotionEvent e){
  if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
   if(protectUntilOn&&display.getState()==Display.STATE_ON)protectUntilOn=false;
   swallowing=running()||protectUntilOn||SystemClock.elapsedRealtime()<blockUntil;
   if(running())restore();
  }
  return swallowing;
 }
 void restore(){if(session!=null)session.finish(false,"已取消关屏");}
 void destroy(){restore();io.shutdown();}
 private static void log(String text){Log.i("DualLab","panel "+text);}

 private final class Session implements Runnable {
  final boolean test;
  final int target;
  final IBinder service=a.bridge;
  final Tasks task;
  final int generation,nonce=ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE);
  final PanelPolicy policy=new PanelPolicy(SystemClock.elapsedRealtime());
  int serial=a.queue;
  boolean sent,busy,armed;
  volatile boolean ending;
  long darkAt;
  volatile long lastVerified,nextProbe;
  long began;
  final int[] ids=new int[2],counts=new int[2];
  final Preview[] streams=new Preview[2];
  volatile int taps;
  ByteBuffer pixels;
  Session(Tasks t,int target){this.target=target;task=t;test=t==null;generation=test?0:t.generation;}
  void schedule(long delay){a.ui.postDelayed(this,delay);}
  boolean owner(){
   if(session!=this||ending||a.disposed||a.isFinishing()||!a.visible||!a.hasWindowFocus()||!fullScreen()||
       a.bridge!=service||!service.isBinderAlive()||a.queue!=serial||!a.active||a.testing!=test||
       !a.canAutomate()||a.retiring||a.auto.busy()||a.login.busy())return false;
   if(!test&&(a.bot!=task||!task.running||task.generation!=generation||task.allowMember||
       task.phase==Tasks.SHUTDOWN||task.manual&&task.phase!=0&&!task.automaticPrep))return false;
   if(sent)for(int i=0;i<2;i++)if(ids[i]!=a.slots[i].id||streams[i]!=a.slots[i].preview)return false;
   return true;
  }
  boolean ready(){
   if(a.opening||!test&&(task.manual&&!task.automaticPrep||task.phase==Tasks.IDENTIFY||task.phase==0))return false;
   for(int i=0;i<2;i++){
    Main.Slot s=a.slots[i];
    if(s.id<=0||s.preview==null||s.preview.received==0||
       test&&(s.pad==null||!s.pad.isShowing()||s.pad.getDisplay().getDisplayId()!=s.id))return false;
   }
   return a.slots[0].id!=a.slots[1].id;
  }
  public void run(){
   if(session!=this||ending)return;
   long now=SystemClock.elapsedRealtime();
   int state=display.getState();
   PanelPolicy.Decision next=policy.evaluate(now,owner(),ready(),state==Display.STATE_ON,state==Display.STATE_OFF);
   if(test&&a.getSystemService(PowerManager.class).getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){
    finish(false,"设备温度过高");return;
   }
   switch(next){
    case EXPIRED:
     log("limit samples="+taps);
     finish(test&&target==0&&taps>=240&&now-lastVerified<12_000,"已达关屏时限");
     return;
    case RESTORE:finish(false,"已退出关屏模式");return;
    case FAILED:finish(false,"未持续检测到内屏关闭");return;
    case BEGIN:
     for(int i=0;i<2;i++){ids[i]=a.slots[i].id;streams[i]=a.slots[i].preview;}
     began=now;sent=true;
     a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
     command(PanelLease.BEGIN);
     break;
    case CONTINUE:
     if(!armed){finish(false,"显示状态已变化");return;}
     if(darkAt==0){
      darkAt=now;log("off interactive=true test="+test);
      a.note(test?"内屏已关闭，正在核对测试图案":"内屏已关闭，任务结束后恢复显示");
     }
     if(test&&target>0&&now-darkAt>(target==24?140_000:18_000)){finish(false,"测试画面响应超时");return;}
     if(!busy)command(PanelLease.PULSE);
     break;
    default:break;
   }
   schedule(850);
  }
  void command(int op){
   busy=true;
   int issued=(int)SystemClock.elapsedRealtime();
   long now=SystemClock.elapsedRealtime();
   boolean sample=test&&darkAt!=0&&now>=nextProbe&&now-began<PanelPolicy.LIMIT-3000;
   io.execute(()->{
    try{
     if(!ending&&a.bridge==service&&a.queue==serial&&a.canAutomate()){
      a.call(op,0,null,nonce,ids[0],ids[1],issued);
      if(sample)probe();
     }else throw new IllegalStateException("session");
     a.ui.post(()->{
      busy=false;
      if(op==PanelLease.BEGIN&&!ending){
       if(owner()&&ready()&&display.getState()==Display.STATE_ON){
        armed=true;command(PanelLease.PULSE);
       }else finish(false,"已取消关屏");
      }
     });
    }catch(Exception problem){
     log("failed "+problem.getClass().getSimpleName());
     a.ui.post(()->finish(false,"系统未能完成关屏操作"));
    }
   });
  }
  void finish(boolean passed,String reason){
   if(ending||session!=this)return;
   ending=true;a.ui.removeCallbacks(this);
   if(sent){
    a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if(armed)protectUntilOn=true;
   }
   io.execute(()->{
    if(sent&&a.bridge==service)try{a.call(PanelLease.END,0,null,nonce,ids[0],ids[1],0);}
    catch(Exception lost){log("reset pending");}
    a.ui.post(()->restored(passed,reason,0));
   });
  }
  void retryReset(){
   io.execute(()->{
    if(a.bridge!=service||display.getState()==Display.STATE_ON)return;
    try{a.call(PanelLease.RESET,0,null,nonce,ids[0],ids[1],0);}
    catch(Exception ignored){}
   });
  }
  void restored(boolean passed,String reason,int attempt){
   if(session!=this)return;
   boolean on=display.getState()==Display.STATE_ON;
   if(!a.disposed&&PanelPolicy.awaitingDisplay(sent,on,a.interactiveUnlocked())){
    if((attempt==3||attempt==18)&&a.bridge==service)retryReset();
    if(attempt==26){
     clear();
     if(!test&&task.running&&generation==task.generation)task.cancel("显示未恢复，已停止任务");
     a.note("等待内屏恢复，请按电源键锁屏后重新点亮");
    }
    a.ui.postDelayed(()->restored(passed,reason,attempt+1),attempt<27?250:1200);return;
   }
   if(on)protectUntilOn=false;
   blockUntil=SystemClock.elapsedRealtime()+500;
   session=null;
   log("end displayOn="+on+" test="+test+(test?" passed="+(passed&&on):""));
   if(a.disposed)return;
   if(!test&&a.visible)a.hub.refresh();
   if(test){
    boolean ok=passed&&attempt<26&&on&&a.canAutomate()&&a.queue==serial&&a.bridge==service;
    if(ok)prefs.edit().putString(TESTED,Build.FINGERPRINT).apply();
    if(a.queue==serial&&a.testing&&a.active)a.stopBoth();
    a.hub.page=-1;a.hub.refresh();
    String outcome=ok?"自检通过 · 本体侧 "+counts[0]+" 次，分身侧 "+counts[1]+" 次，显示已恢复。":"自检未通过 · "+reason;
    a.note(outcome);
    if(a.visible&&a.hasWindowFocus()&&!a.isFinishing())a.plans.toast(outcome);
   }else if(!on&&a.canAutomate())a.note("未确认显示恢复，请用电源键锁屏后重新点亮");
   else if(!passed&&task.running&&task.generation==generation)a.note(reason+"，任务继续");
  }

  // Test only: read pixels from the same EGL path as game recognition. No screen
  // images are saved. Never tap a game or a primary display during this test.
  void check()throws Exception{
   if(ending||!test||!sent||!a.active||!a.testing||a.queue!=serial||a.bridge!=service||
      !a.canAutomate()||display.getState()!=Display.STATE_OFF)throw new IllegalStateException("session");
   for(int i=0;i<2;i++)if(ids[i]<=0||a.slots[i].preview!=streams[i]||a.slots[i].id!=ids[i])
    throw new IllegalStateException("screen");
  }
  int pixel(int i)throws Exception{
   check();
   Preview p=streams[i];
   FutureTask<Integer> read=new FutureTask<>(()->{
    check();
    if(pixels==null)pixels=ByteBuffer.allocateDirect(1280*720*4);
    pixels.clear();p.readSample(pixels);
    int x=(360*1280+105)*4;
    return android.graphics.Color.rgb(pixels.get(x)&255,pixels.get(x+1)&255,pixels.get(x+2)&255);
   });
   p.h.post(read);
   int sample=read.get(1200,TimeUnit.MILLISECONDS);
   check();return sample;
  }
  boolean matches(int i,int count)throws Exception{
   int actual=pixel(i),expected=Pad.color(i,count);
   for(int shift=0;shift<=16;shift+=8)if(Math.abs((actual>>shift&255)-(expected>>shift&255))>6)return false;
   return true;
  }
  void probe()throws Exception{
   check();
   int side=taps%2,old=streams[side].received;
   if(!matches(0,counts[0])||!matches(1,counts[1]))throw new IllegalStateException("before");
   check();a.call(PanelLease.PROBE,side,null,nonce,ids[0],ids[1],(int)SystemClock.elapsedRealtime());
   long until=SystemClock.elapsedRealtime()+1600;
   while(SystemClock.elapsedRealtime()<until){
    Thread.sleep(110);check();
    if(streams[side].received>old&&matches(side,counts[side]+1)&&matches(1-side,counts[1-side])){
     lastVerified=SystemClock.elapsedRealtime();counts[side]++;
     log("verified side="+side+" frames="+(streams[side].received-old)+" counts="+counts[0]+","+counts[1]+" off=true");
     nextProbe=SystemClock.elapsedRealtime()+(target==4?0:4500);
     if(++taps==target)a.ui.post(()->finish(owner()&&ready()&&display.getState()==Display.STATE_OFF,"测试会话变化"));
     return;
    }
   }
   throw new IllegalStateException("no new test image");
  }
 }
}
