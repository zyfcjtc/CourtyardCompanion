package dev.y700.duallab;

import android.content.SharedPreferences;
import java.util.function.LongSupplier;

/** Single local record. Writes run on Main.work, in the same order as recognition. */
final class RunHistory {
 private static final String KEY="last";
 private static volatile RunHistory latest;
 private final SharedPreferences prefs;
 final int token;
 private final LongSupplier nanos;
 private final long began;
 private long stopMs;
 private volatile RunReport current;
 private int closedMask;
 private volatile RunJournal.Status end;
 private volatile boolean failed;
 private static SharedPreferences prefs(Main a){return a.getSharedPreferences("run_history",0);}
 RunHistory(Main a,int token,int mode,int level,int rounds){
  this(a,token,RunJournal.start(System.currentTimeMillis(),mode,level,rounds),System::nanoTime);
 }
 RunHistory(Main a,int token,int mode,int level,int rounds,boolean hana,boolean close){
  this(a,token,RunJournal.start(System.currentTimeMillis(),mode,level,rounds,hana,close),System::nanoTime);
 }
 RunHistory(Main a,int token,RunJournal initial,LongSupplier nanos){
  this(a,token,RunReport.legacy(initial),nanos);
 }
 RunHistory(Main a,int token,RunReport initial,LongSupplier nanos){
  this.token=token;prefs=prefs(a);
  this.nanos=nanos;began=nanos.getAsLong();
  current=initial;latest=this;
 }
 private long elapsed(){
  return Math.max(0L,(nanos.getAsLong()-began)/1_000_000L);
 }
 private static synchronized boolean save(RunHistory item,RunReport next){
  if(latest!=item||next==null)return false;
  try{return item.prefs.edit().putString(KEY,next.encode()).commit();}
  catch(RuntimeException problem){return false;}
 }
 boolean start(){
  if(end!=null)return false;
  failed=!save(this,current);return !failed&&end==null;
 }
 boolean renewalReady(){return !failed&&latest==this&&end==null&&current.renewalReady();}
 boolean limitReached(int actual){return advance(RunJournal.Event.LIMIT,actual);}
 boolean advance(RunJournal.Event event,int n){
  if(end!=null||failed||latest!=this)return false;
  RunJournal next=current.journal.advance(event,n,elapsed());
  if(next==null)return false;
  return next==current.journal?end==null:write(current.with(next));
 }
 // Persist the score, lid and claim receipt in one update, independently for each account.
 boolean recordHana(int side,boolean reward,int points,boolean opened){
  if(end!=null||failed||latest!=this)return false;
  RunJournal next=current.journal.recordHana(side,points,opened,elapsed());
  if(next==null)return false;
  return write(current.observe(side,reward?RunReport.Fact.HANA_REWARD:RunReport.Fact.HANA_EMPTY).with(next));
 }
 // Side evidence never advances the battle or authorizes a cleanup action.
 boolean observe(int side,RunReport.Fact fact){
  if(end!=null||failed||latest!=this||!current.includes(side))return false;
  RunReport next=current.observe(side,fact);
  return next==current?end==null:write(next);
 }
 private boolean write(RunReport next){
  if(!save(this,next)){failed=true;return false;}
  current=next;
  return end==null;
 }
 // Stops can come from the UI during a disk write. Queue the terminal write after it.
 void finish(Main a,RunJournal.Status status){finish(a,status,status.closed()?current.journal.dailyMask():0);}
 void finish(Main a,RunJournal.Status status,int mask){
  finish(a,status,mask,-1,null);
 }
 // A watchdog may expire without another camera frame. Attach the failure on
 // the worker in the same terminal write, never from the UI thread.
 synchronized void finish(Main a,RunJournal.Status status,int mask,int side,RunReport.Fact issue){
  if(end!=null)return;
  stopMs=elapsed();closedMask=mask;
  end=status;
  a.work.execute(()->{
   if(latest!=this)return;
   RunReport last=current;
   if(issue!=null&&last.includes(side)&&(status==RunJournal.Status.FAILED||
      status==RunJournal.Status.STOPPED&&last.has(side,RunReport.Fact.REALM_RESUMED))){
    last=last.realmStopped(side,issue);
    current=last;
   }
   if(!save(this,terminal(last,status))&&latest==this){
    failed=true;a.note("任务结果保存失败，请核对游戏内进度");
   }
  });
 }
 private RunReport terminal(RunReport report,RunJournal.Status status){
  RunJournal state=report.journal;
  long duration=Math.max(stopMs,state.elapsedMs);
  try{return report.finish(state.finish(status,duration),closedMask);}
  catch(IllegalArgumentException|IllegalStateException incomplete){
   // Missing cleanup evidence must never render a run successful.
   return report.finish(state.finish(RunJournal.Status.FAILED,duration),0);
  }
 }
 static final class Snapshot {
  final RunReport report;
  final boolean live,failed;
  final long elapsed;
  Snapshot(RunReport report,boolean live,boolean failed,long elapsed){
   this.report=report;this.live=live;this.failed=failed;this.elapsed=elapsed;
  }
  String summary(){
   return report.summary(live,elapsed)+(failed?"\n进度写入失败，请核对游戏。":"");
  }
 }
 static boolean writeFailed(){RunHistory h=latest;return h!=null&&h.failed;}
 static String summary(Main a){
  Snapshot state=read(a);return state==null?"":state.summary();
 }
 static Snapshot read(Main a){
  RunHistory h=latest;
  if(h!=null){
   // A terminal result must be paired with a checkpoint at least as recent.
   RunJournal.Status end=h.end;
   RunReport state=h.current;
   return new Snapshot(end==null?state:h.terminal(state,end),end==null,h.failed,h.elapsed());
  }
  try{
   RunReport previous=RunReport.decode(prefs(a).getString(KEY,""));
   return previous==null?null:new Snapshot(previous,false,false,previous.journal.elapsedMs);
  }catch(RuntimeException bad){return null;}
 }
 static boolean clear(Main a){
  if(a.bot!=null&&a.bot.running)return false;
  // Do not let a late terminal write resurrect a record after it is erased.
  synchronized(RunHistory.class){
   prefs(a).edit().remove(KEY).apply();
   latest=null;
   return true;
  }
 }
}
