package dev.y700.duallab;
import android.content.SharedPreferences;
import java.util.ArrayDeque;
import static dev.y700.duallab.RunReport.Fact.*;
class Main implements SharedPreferences,SharedPreferences.Editor{
 public SharedPreferences getSharedPreferences(String x,int ignored){return this;}
 void note(String message){}
 int writes; Runnable onWrite;
 String value="";String staged="";boolean reject;
 Main bot=this;boolean running;
 ArrayDeque<Runnable> pending=new ArrayDeque<>();
 java.util.concurrent.Executor work=pending::add;
 public String getString(String k,String def){return value;}
 public Editor edit(){return this;}
 public Editor remove(String k){staged="";return this;}
 public Editor putString(String k,String v){staged=v;return this;}
 public boolean commit(){writes++;if(reject)return false;if(onWrite!=null){Runnable r=onWrite;onWrite=null;r.run();}value=staged;return true;}
 public void apply(){commit();}
}
class RunHistoryRegression{
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static void detailedHistory(){
  Main a=new Main();
  long[] clock={0};
  RunJournal j=RunJournal.start(1700000000000L,0,11,1,true,true);
  RunReport start=RunReport.start(j,new Battle(0,Battle.LOCAL,11,""),true);
  RunHistory h=new RunHistory(a,10,start,()->clock[0]);
  check(h.start()&&start.encode().equals(a.value));
  check(h.observe(1,YARD_EMPTY));
  String firstSide=a.value;
  int writes=a.writes;
  check(h.observe(1,YARD_EMPTY)&&a.writes==writes);
  check(h.observe(0,YARD_REWARD)&&h.advance(RunJournal.Event.YARD,0));
  check(h.observe(0,TEAM_SELECTED)&&h.observe(0,GEAR_CHANGED));
  check(h.observe(1,GEAR_CURRENT));
  clock[0]=4_000_000_000L;
  check(h.advance(RunJournal.Event.ARM,1));
  RunHistory.Snapshot active=RunHistory.read(a);
  check(active.live&&!active.failed&&active.elapsed==4000&&active.report.encode().equals(a.value));
  check(active.report.journal.armed==1&&active.report.journal.settled==0);
  check(h.advance(RunJournal.Event.SETTLED,1)&&h.advance(RunJournal.Event.RETURNED,1));
  check(h.observe(1,BONUS_OFF)&&h.observe(0,BONUS_OFF)&&h.advance(RunJournal.Event.BONUS_OFF,0));
  check(h.recordHana(1,true,100,true));
  check(h.recordHana(0,false,100,true));
  check(h.advance(RunJournal.Event.HOME,0));
  clock[0]=12_000_000_000L;
  h.finish(a,RunJournal.Status.CLOSE_UNCLEAR,2);
  RunHistory.Snapshot terminal=RunHistory.read(a);
  check(!terminal.live&&!terminal.failed&&!terminal.report.closed(0)&&terminal.report.closed(1));
  check(!h.observe(0,GEAR_CURRENT));
  a.pending.remove().run();
  String saved=a.value;
  check(saved.equals(terminal.report.encode())&&a.pending.isEmpty());
  // Remove the in-process cache, then simulate a restart from each persisted value.
  check(RunHistory.clear(a)&&a.value.isEmpty()&&RunHistory.read(a)==null);
  a.value=firstSide;
  RunHistory.Snapshot interrupted=RunHistory.read(a);
  check(!interrupted.live&&interrupted.report.journal.status==RunJournal.Status.ACTIVE);
  check(interrupted.report.has(1,YARD_EMPTY)&&!interrupted.report.has(0,YARD_REWARD));
  check(!interrupted.report.journal.yard&&interrupted.summary().contains("上次运行中断"));
  a.value=saved;
  RunHistory.Snapshot restored=RunHistory.read(a);
  check(!restored.live&&!restored.failed&&restored.elapsed==12000);
  RunReport report=restored.report;
  check(report.detailed()&&report.login&&report.encode().equals(saved)&&report.journal.returned==1);
  check(report.has(0,GEAR_CHANGED)&&report.has(1,GEAR_CURRENT));
  check(report.has(0,HANA_EMPTY)&&report.has(1,HANA_REWARD)&&report.has(0,BONUS_OFF)&&report.has(1,BONUS_OFF));
  check(report.journal.chestOpened(0)&&report.journal.chestOpened(1));
  check(!report.closed(0)&&report.closed(1)&&restored.summary().contains("关闭结果待核对"));
  check(RunHistory.clear(a)&&a.value.isEmpty()&&RunHistory.read(a)==null);
  // A failed side receipt must not appear in either the live snapshot or the saved record.
  RunHistory failed=new RunHistory(a,11,start,()->clock[0]);
  check(failed.start());
  a.reject=true;
  check(!failed.observe(1,YARD_REWARD)&&!failed.advance(RunJournal.Event.YARD,0));
  check(RunHistory.read(a).failed&&!RunHistory.read(a).report.has(1,YARD_REWARD)&&start.encode().equals(a.value));
  a.reject=false;
  failed.finish(a,RunJournal.Status.FAILED);a.pending.remove().run();
  check(RunHistory.clear(a)&&RunHistory.read(a)==null);
 }
 static void ownerHistory(){
  Main a=new Main();
  for(int mask:new int[]{-1,0,1,2,3}){
   // -1 uses the overload that derives the expected account from the journal.
   RunJournal j=RunJournal.start(1700000000000L,1,0,0,true,true,1);
   RunHistory h=new RunHistory(a,20+mask,RunReport.start(j,null,true),()->0L);
   check(h.start()&&h.observe(0,YARD_REWARD)&&h.advance(RunJournal.Event.YARD,0));
   String interrupted=a.value;
   int writes=a.writes;
   check(!h.observe(1,YARD_EMPTY)&&!h.recordHana(1,true,100,true));
   check(!h.advance(RunJournal.Event.HANA,1)&&a.writes==writes&&a.value.equals(interrupted));
   check(h.recordHana(0,true,100,true)&&h.advance(RunJournal.Event.HOME,0));
   if(mask==-1)h.finish(a,RunJournal.Status.CLOSED);else h.finish(a,RunJournal.Status.CLOSED,mask);
   boolean closed=mask==-1||mask==1;
   a.pending.remove().run();
   String terminal=a.value;
   check(RunHistory.clear(a));
   a.value=interrupted;
   RunHistory.Snapshot prior=RunHistory.read(a);
   check(!prior.live&&prior.report.journal.dailyMask()==1&&prior.report.has(0,YARD_REWARD)&&!prior.report.includes(1));
   check(prior.summary().contains("上次运行中断")&&!prior.summary().contains("分身"));
   a.value=terminal;
   RunReport result=RunHistory.read(a).report;
   check(result.encode().equals(terminal)&&result.journal.dailyMask()==1);
   check(result.closed(0)==closed&&!result.closed(1)&&result.journal.successful()==closed);
   check(result.journal.status==(closed?RunJournal.Status.CLOSED:RunJournal.Status.FAILED));
   check(result.has(0,HANA_REWARD)&&!result.has(1,HANA_REWARD)&&!RunHistory.summary(a).contains("双号"));
   check(RunHistory.clear(a));
  }
 }
 public static void main(String[] args){
  Main a=new Main();
  a.value=RunJournal.start(1700000000000L,2,11,5).advance(RunJournal.Event.ARM,1).encode();
  check(RunHistory.summary(a).contains("上次运行中断"));
  check(RunHistory.summary(a).contains("第 1 轮结果待核对"));
  a.value="bad record";check(RunHistory.summary(a).isEmpty());
  RunHistory h=new RunHistory(a,1,2,11,5);
  check(h.start());check(h.advance(RunJournal.Event.ARM,1));
  check(RunJournal.decode(a.value).armed==1);
  a.reject=true;
  check(!h.advance(RunJournal.Event.SETTLED,1));
  check(!h.advance(RunJournal.Event.ARM,2));
  check(RunJournal.decode(a.value).settled==0);
  a.reject=false;
  h.finish(a,RunJournal.Status.FAILED);
  check(RunHistory.summary(a).contains("待核对"));
  a.pending.remove().run();check(RunJournal.decode(a.value).status==RunJournal.Status.FAILED);
  RunHistory second=new RunHistory(a,2,1,0,0);check(second.start());
  check(second.advance(RunJournal.Event.YARD,0));a.running=true;
  check(!RunHistory.clear(a));
  second.finish(a,RunJournal.Status.COMPLETE);a.running=false;
  check(RunHistory.clear(a));a.pending.remove().run();
  check(a.value.isEmpty());check(RunHistory.summary(a).isEmpty());
  RunHistory third=new RunHistory(a,3,2,12,3);check(third.start());
  third.finish(a,RunJournal.Status.STOPPED);
  RunHistory fourth=new RunHistory(a,4,2,13,1);check(fourth.start());
  a.pending.remove().run();check(RunJournal.decode(a.value).level==13);
  // UI stop while the worker is committing the pre-battle reservation.
  a.onWrite=()->fourth.finish(a,RunJournal.Status.STOPPED);
  check(!fourth.advance(RunJournal.Event.ARM,1));
  a.pending.remove().run();
  RunJournal stopped=RunJournal.decode(a.value);
  check(stopped.armed==1&&stopped.settled==0&&stopped.status==RunJournal.Status.STOPPED);
  check(!fourth.advance(RunJournal.Event.SETTLED,1));
  a.reject=true;
  RunHistory fifth=new RunHistory(a,5,1,0,0);
  check(!fifth.start()&&RunHistory.summary(a).contains("进度写入失败"));
  a.reject=false;
  long[] tick={7_000_000_000L};
  RunHistory timed=new RunHistory(a,6,RunJournal.start(1700000000000L,0,11,10,true,true),()->tick[0]);
  check(timed.start());
  int writes=a.writes;
  tick[0]+=15_000_000_000L;
  check(RunHistory.summary(a).contains("用时 15 秒")&&a.writes==writes);
  check(!timed.limitReached(0)&&a.writes==writes);
  check(timed.advance(RunJournal.Event.YARD,0));
  check(timed.advance(RunJournal.Event.ARM,1));
  check(!timed.limitReached(1));
  check(timed.advance(RunJournal.Event.SETTLED,1)&&!timed.limitReached(1));
  check(timed.advance(RunJournal.Event.RETURNED,1)&&timed.limitReached(1));
  check(!timed.advance(RunJournal.Event.ARM,2));
  check(timed.advance(RunJournal.Event.BONUS_OFF,0));
  check(timed.recordHana(1,true,100,true)&&timed.recordHana(0,true,100,true));
  check(timed.advance(RunJournal.Event.HOME,0));
  check(a.writes==writes+9);
  tick[0]+=65_000_000_000L;
  check(timed.advance(RunJournal.Event.HOME,0)&&a.writes==writes+9);
  timed.finish(a,RunJournal.Status.CLOSED);
  tick[0]+=100_000_000_000L;
  check(RunHistory.summary(a).contains("用时 1 分 20 秒"));
  a.pending.remove().run();
  RunJournal completed=RunJournal.decode(a.value);
  check(completed.elapsedMs==80_000&&completed.limited()&&completed.status==RunJournal.Status.CLOSED);
  check(completed.summary(false).equals(RunHistory.summary(a)));
  RunHistory missed=new RunHistory(a,7,1,0,0,true,false);
  check(missed.start()&&missed.advance(RunJournal.Event.YARD,0));
  missed.finish(a,RunJournal.Status.COMPLETE);
  check(!RunHistory.summary(a).contains("已完成"));
  a.pending.remove().run();
  check(RunJournal.decode(a.value).status==RunJournal.Status.FAILED);
  RunHistory partial=new RunHistory(a,8,0,11,3,false,false);
  check(partial.start()&&partial.advance(RunJournal.Event.YARD,0)&&partial.advance(RunJournal.Event.ARM,1));
  check(partial.advance(RunJournal.Event.RETURNED,1));
  a.reject=true;check(!partial.limitReached(1));
  check(!RunJournal.decode(a.value).limited()&&!RunHistory.summary(a).contains("达到时限"));
  check(!partial.advance(RunJournal.Event.ARM,2));
  a.reject=false;
  partial.finish(a,RunJournal.Status.FAILED);a.pending.remove().run();
  check(RunJournal.decode(a.value).status==RunJournal.Status.FAILED);
  for(boolean reject:new boolean[]{false,true}){
   RunHistory hold=new RunHistory(a,9,2,11,10,false,false);
   check(hold.start()&&hold.advance(RunJournal.Event.ARM,1)&&hold.advance(RunJournal.Event.RETURNED,1));
   check(hold.advance(RunJournal.Event.ARM,2));
   String before=a.value;
   a.reject=reject;
   check(hold.advance(RunJournal.Event.LIMIT_BEFORE_TAP,1)==!reject);
   String after=a.value;
   a.reject=false;
   check(!hold.advance(RunJournal.Event.ARM,2));
   // Read through a cold cache, once before and once after the atomic update.
   check(RunHistory.clear(a));
   a.value=before;
   check(RunHistory.summary(a).contains("第 2 轮结果待核对"));
   a.value=after;
   check(RunHistory.summary(a).contains("上次运行中断"));
   check(RunHistory.summary(a).contains("达到时限")==!reject);
   check(RunHistory.summary(a).contains("第 2 轮结果待核对")==reject);
  }
  detailedHistory();ownerHistory();
  System.out.println("History: interruption, failed commits, cancellation during write, late finish, side reports and clear passed");
 }
}
