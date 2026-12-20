package dev.y700.duallab;

import android.content.SharedPreferences;
import android.util.Log;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.*;

/** Keep an immutable snapshot for both game instances. Only the main thread can switch it. */
final class HotUpdates {
 // Serialize writes and restores across Activity recreation, even when canceled IO finishes late.
 private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(0,1,20,TimeUnit.SECONDS,
   new LinkedBlockingQueue<>(),r->new Thread(r,"data-updates"));
 private final Main a;
 private final SharedPreferences prefs;
 private final DataPack builtin;
 private final Runnable checkLater=()->request(false,false);
 private volatile DataPack active;
 private DataPack pending;
 private DataStore store;
 private Future<?> job;
 private boolean busy,temporary;
 private long previous;
 private String status="",notice;

 HotUpdates(Main owner){
  a=owner;prefs=a.getSharedPreferences("data_updates",0);
  active=builtin=new DataPack(a.getAssets()::open);
 }
 AssetSource source(){return active.source;}
 DailyRules rules(){return active.rules;}
 boolean enabled(){return !a.uiPreview&&a.templates&&!BuildConfig.DATA_KEYS.isEmpty();}
 boolean changing(){return busy;}
 boolean automatic(){return prefs.getBoolean("automatic",true);}
 boolean pausedByRollback(){return !automatic()&&prefs.getBoolean("pausedByRollback",false);}
 void automatic(boolean value){
  if(!enabled()||busy)return;
  prefs.edit().putBoolean("automatic",value).putBoolean("pausedByRollback",false).apply();
  a.hub.refresh();schedule();
 }
 private static String version(long id){
  if(id==0)return "内置版";
  String raw=Long.toString(id);
  if(raw.length()==10){
   try{return LocalDate.parse(raw.substring(0,8),DateTimeFormatter.BASIC_ISO_DATE)+" 第 "+raw.substring(8)+" 版";}
   catch(DateTimeException ignored){/* Other monotonically increasing IDs are valid. */}
  }
  return "版本 "+raw;
 }
 String summary(){
  if(a.uiPreview)return "当前 2026-12-20 第 01 版 · 示例";
  if(!a.templates)return "需要完整版内置素材";
  if(!enabled())return "此版本使用内置素材，未启用在线资源更新";
  String current="当前 "+version(active.revision);
  if(pending!=null)return current+"\n"+version(pending.revision)+" 将在任务和预览结束后启用";
  long checked=prefs.getLong("checked",0);
  String time=checked<=0?"":"\n上次检查 "+DateTimeFormatter.ofPattern("MM-dd HH:mm")
    .format(Instant.ofEpochMilli(checked).atZone(ZoneId.systemDefault()));
  return current+(status.isEmpty()?"":" · "+status)+time;
 }
 long revision(){return active.revision;}
 boolean canUndo(){return enabled()&&active.revision>0&&!busy&&!temporary&&pending==null;}
 boolean toBuiltin(){return previous==0;}
 String rollbackLabel(){return toBuiltin()?"恢复内置版":"回退到"+version(previous);}
 private boolean idle(){
  return !a.disposed&&!a.isFinishing()&&!a.active&&!a.plans.blocked()&&!a.panelRun.running();
 }
 void restore(){
  if(enabled()){a.loadingResources=true;submit(true,false,false);}
 }
 void schedule(){
  a.ui.removeCallbacks(checkLater);
  if(enabled()&&automatic()&&!busy&&!a.disposed&&due())a.ui.postDelayed(checkLater,2500);
 }
 private boolean due(){
  long now=System.currentTimeMillis(),last=prefs.getLong("checked",0);
  int failures=prefs.getInt("failures",0);
  return UpdateRelease.due(now,last)||failures>0&&now>0&&now-last>=TimeUnit.HOURS.toMillis(failures==1?1:4);
 }
 private void report(String message){
  Log.i(Main.TAG,"资源更新 · "+message);
  a.hub.event("资源更新 · "+message);
  notice=message;
 }
 // Called by Hub.refresh, including after a task stops and releases its displays.
 void applyIfIdle(){
  if(pending!=null&&idle()){
   active=pending;pending=null;
   report("识图素材和日常规则已切换到"+version(active.revision));
  }
  if(notice!=null&&a.visible){
   a.plans.toast(notice);notice=null;
  }
 }
 void check(){request(true,false);}
 void undo(long expected){
  if(expected==active.revision&&canUndo())request(true,true);
 }
 private void request(boolean manual,boolean rollback){
  if(!enabled()||a.disposed)return;
  if(busy||!idle()||pending!=null){
   if(manual)a.plans.toast(busy?"资源检查中":"请先结束任务和游戏预览");
   return;
  }
  if(!manual&&(!automatic()||!due()||!a.visible||!a.hasWindowFocus()||!a.interactiveUnlocked()||
      a.hub.tab!=Hub.HOME&&a.hub.tab!=Hub.OPTIONS))return;
  submit(false,rollback,manual);
 }

 private DataStore open()throws Exception{
  DataPack.Trust keys=DataPack.Trust.parse(BuildConfig.DATA_CHANNEL,BuildConfig.DATA_KEYS);
  DataStore db=new DataStore(a.getNoBackupFilesDir().toPath().resolve("data-v1"),builtin,
    keys,BuildConfig.VERSION_CODE,pack->{
     try(Vision ignored=new Vision(pack.source)){/* Decode all bitmaps before publishing. */}
    });
  db.restore();
  return db;
 }
 private void submit(boolean restore,boolean rollback,boolean manual){
  Operation op=new Operation(restore,rollback,manual);
  FutureTask<Void> task=new FutureTask<>(op,null);
  job=task;busy=true;status=restore?"正在读取":rollback?"正在回退":"正在检查";
  a.hub.refresh();
  try{IO.execute(task);}
  catch(RejectedExecutionException e){op.failure=e;op.finish();}
 }
 private final class Operation implements Runnable {
  final boolean restore,rollback,manual;
  final Runnable complete=this::finish;
  Throwable failure;
  boolean updated;
  Operation(boolean restore,boolean rollback,boolean manual){
   this.restore=restore;this.rollback=rollback;this.manual=manual;
  }
  @Override public void run(){
   try{
    if(store==null)store=open();
    if(rollback){
     store.rollback();
     prefs.edit().putBoolean("automatic",false).putBoolean("pausedByRollback",true).apply();
    }else if(!restore)updated=store.update(new DataChannel(BuildConfig.VERSION_CODE,BuildConfig.DATA_CHANNEL));
   }catch(Throwable e){
    failure=e;
   }finally{
    // Even a bitmap allocation error must release the start gate. Allocate the callback before IO.
    if(!a.disposed)a.ui.post(complete);
   }
  }
  private String result(){
   if(failure!=null){
    if(restore)return "本机资源暂不可用，使用内置版";
    if(rollback)return "回退失败，请稍后重试";
    if(failure instanceof OutOfMemoryError)return "内存不足，请稍后重试";
    if(failure instanceof DataChannel.NetworkFailure)return "网络请求失败，请稍后重试";
    if(failure instanceof DataPack.Invalid)return "资源包未通过校验，保留当前版本";
    return "无法读取或保存资源，请检查存储空间后重试";
   }
   if(restore)return temporary?"本机资源读取异常，暂用"+version(active.revision):
     store.recovered?"资源校验异常，已恢复到"+version(active.revision):"";
   if(rollback)return "已暂停自动更新";
   return updated?"已更新":"暂无新资源";
  }
  void finish(){
   if(a.disposed)return;
   busy=false;job=null;
   if(restore)a.loadingResources=false;
   if(failure!=null)Log.w(Main.TAG,"Resource operation failed",failure);
   if(!restore&&!rollback){
    int failures=failure==null?0:Math.min(2,prefs.getInt("failures",0)+1);
    prefs.edit().putLong("checked",System.currentTimeMillis()).putInt("failures",failures).apply();
   }
   if(store!=null){
    temporary=store.temporary;previous=store.previous();
    DataPack candidate=store.current();
    if(restore)active=candidate;
    else if(candidate!=active)pending=candidate;
   }
   status=result();
   if((restore&&!status.isEmpty())||(manual&&pending==null))report(status);
   else if(manual&&!idle())report("资源已就绪，任务和预览结束后启用");
   a.hub.refresh();
   if(restore)schedule();
  }
 }
 void destroy(){
  a.ui.removeCallbacks(checkLater);
  if(job!=null)job.cancel(true);
 }
}
