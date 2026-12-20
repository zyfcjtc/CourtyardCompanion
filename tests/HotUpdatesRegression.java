package dev.y700.duallab;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** The production worker runs on its own executor. Only its external dependencies are replaced. */
final class HotUpdatesRegression {
 static int checks;
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);checks++;}
 static void test()throws Exception{
  Main a=new Main();
  Vision.exhaust=true;
  a.hot.restore();
  check(a.loadingResources&&a.hot.changing(),"cold launch locked");
  a.complete();
  check(!a.loadingResources&&!a.hot.changing(),"probe Error released both gates");
  check(a.hot.summary().contains("内置"),"probe Error keeps builtins");
  check(a.prefs.map.isEmpty(),"local restore not charged to automatic checks");
  Vision.exhaust=false;
  DataStore.next=2026122001L;
  a.hot.check();a.complete();
  check(a.hot.canUndo(),"worker accepts subsequent update");
  check(a.hot.summary().contains("2026-12-20")&&a.hot.summary().contains("01"),"revision retains sequence");
  DataStore.next=2026122002L;
  a.hot.check();a.active=true;a.complete();
  check(a.hot.summary().contains("01 版")&&a.hot.summary().contains("02 版")&&!a.hot.canUndo(),"both versions visible while pending");
  a.lastToast=null;a.visible=false;
  a.active=false;a.hub.refresh();
  check(a.lastToast==null&&a.hub.lastEvent.contains("02 版"),"silent background switch logged");
  a.visible=true;a.hub.refresh();
  check(a.lastToast.contains("02 版"),"pending notification on foreground");
  a.lastToast=null;a.hub.refresh();
  check(a.lastToast==null,"notification shown only once");
  check(a.hot.canUndo()&&!a.hot.summary().contains("01 版"),"idle activates pending resources");
  DataStore.failure=new DataChannel.NetworkFailure();
  a.hot.check();a.complete();
  check(a.hot.summary().contains("网络")&&a.hot.summary().contains("上次检查"),"network result and time");
  check(a.prefs.getInt("failures",0)==1,"first failure counted");
  a.hot.schedule();check(a.ui.delayed==null,"immediate automatic retry suppressed");
  long now=System.currentTimeMillis(),hour=3600000L;
  a.prefs.putLong("checked",now-hour);a.hot.schedule();
  check(a.ui.delayed!=null,"retry after one hour");
  DataStore.failure=new DataPack.Invalid();
  a.ui.delayed.run();a.complete();
  check(a.hot.summary().contains("校验")&&!a.hot.summary().contains("网络"),"validation distinguished");
  a.prefs.putLong("checked",now-3*hour);a.hot.schedule();
  check(a.ui.delayed==null,"second failure delays longer");
  a.prefs.putLong("checked",now-4*hour);a.hot.schedule();
  check(a.ui.delayed!=null,"retry after four hours");
  DataStore.failure=null;DataStore.next=0;
  a.ui.delayed.run();a.complete();
  check(a.prefs.getInt("failures",-1)==0,"success resets retry delay");
  a.prefs.putLong("checked",now-23*hour);a.hot.schedule();
  check(a.ui.delayed==null,"no update keeps daily schedule");
  a.prefs.putLong("checked",now+hour);a.hot.schedule();
  check(a.ui.delayed!=null,"clock correction");
  a.hot.undo(99);
  check(!a.hot.changing(),"stale rollback target rejected");
  a.hot.undo(2026122002L);a.complete();
  check(!a.hot.automatic()&&a.hot.pausedByRollback(),"rollback pauses automatic checks");
  a.hot.automatic(true);
  check(a.hot.automatic()&&!a.hot.pausedByRollback(),"manual resume clears rollback pause");
  Main b=new Main();
  b.hot.restore();Runnable posted=b.ui.drain();
  b.disposed=true;b.hot.destroy();int calls=b.hub.refreshes;
  posted.run();
  check(b.hub.refreshes==calls,"late callback ignores disposed activity");
  // A canceled old activity may still be inside an uninterruptible file operation.
  Main old=new Main(),fresh=new Main();
  DataStore.started=new CountDownLatch(1);DataStore.finish=new CountDownLatch(1);
  old.hot.check();
  check(DataStore.started.await(3,TimeUnit.SECONDS),"old worker started");
  old.disposed=true;old.hot.destroy();fresh.hot.restore();
  check(fresh.ui.posted.poll(150,TimeUnit.MILLISECONDS)==null,"restore waits for canceled worker");
  DataStore.finish.countDown();fresh.complete();
  check(DataStore.finishedBeforeRestore,"disk writer completed before next restore");
  check(old.ui.posted.isEmpty(),"no update posted to destroyed activity");
  DataStore.finish=null;
  Main preview=new Main();preview.uiPreview=true;
  preview.hot.restore();preview.hot.schedule();preview.hot.check();
  check(!preview.loadingResources&&!preview.hot.changing()&&preview.ui.delayed==null,"preview offline");
  Main basic=new Main();basic.templates=false;basic.hot.restore();
  check(!basic.hot.enabled()&&!basic.loadingResources,"basic offline");
  BuildConfig.DATA_KEYS="";Main missing=new Main();missing.hot.restore();missing.hot.schedule();
  check(!missing.hot.enabled()&&!missing.loadingResources&&missing.ui.delayed==null&&missing.hot.summary().contains("未启用在线资源更新"),"no key uses builtin offline");
 }
 public static void main(String[] args)throws Exception{
  try{test();System.out.println("Resource worker and rollback UI: "+checks+" checks passed");}
  finally{
   if(DataStore.finish!=null)DataStore.finish.countDown();
   java.lang.reflect.Field io=HotUpdates.class.getDeclaredField("IO");io.setAccessible(true);
   ((ExecutorService)io.get(null)).shutdownNow();
  }
 }
}
final class Main {
 static final String TAG="test";
 boolean uiPreview,active,loadingResources,templates=true,visible=true;
 volatile boolean disposed;
 final SharedPreferences prefs=new SharedPreferences();
 final Handler ui=new Handler();
 final Hub hub=new Hub(this);
 final Main plans=this,panelRun=this;
 final HotUpdates hot=new HotUpdates(this);
 Main getAssets(){return this;}
 InputStream open(String path){return null;}
 SharedPreferences getSharedPreferences(String name,int mode){return prefs;}
 File getNoBackupFilesDir(){return new File(".");}
 boolean isFinishing(){return false;}
 boolean blocked(){return false;}
 boolean running(){return false;}
 boolean hasWindowFocus(){return true;}
 boolean interactiveUnlocked(){return true;}
 String lastToast;
 void toast(String message){lastToast=message;}
 void complete()throws Exception{ui.drain().run();}
}
final class Hub {
 static final int HOME=0,OPTIONS=3;
 int tab=OPTIONS,refreshes;
 final Main a;
 Hub(Main a){this.a=a;}
 void refresh(){refreshes++;a.hot.applyIfIdle();}
 String lastEvent;
 void event(String s){lastEvent=s;}
}
final class Handler {
 final BlockingQueue<Runnable> posted=new LinkedBlockingQueue<>();
 Runnable delayed;
 void removeCallbacks(Runnable job){if(job==delayed)delayed=null;}
 boolean postDelayed(Runnable job,long delay){delayed=job;return true;}
 boolean post(Runnable job){return posted.add(job);}
 Runnable drain()throws Exception{
  Runnable job=posted.poll(3,TimeUnit.SECONDS);
  if(job==null)throw new AssertionError("worker did not post UI completion");
  return job;
 }
}
final class SharedPreferences {
 final Map<String,Object> map=new ConcurrentHashMap<>();
 long getLong(String k,long fallback){return (Long)map.getOrDefault(k,fallback);}
 int getInt(String k,int fallback){return (Integer)map.getOrDefault(k,fallback);}
 boolean getBoolean(String k,boolean fallback){return (Boolean)map.getOrDefault(k,fallback);}
 SharedPreferences edit(){return this;}
 SharedPreferences putLong(String k,long v){map.put(k,v);return this;}
 SharedPreferences putInt(String k,int v){map.put(k,v);return this;}
 SharedPreferences putBoolean(String k,boolean v){map.put(k,v);return this;}
 void apply(){}
}
final class Log {
 static void w(String tag,String text,Throwable e){}
 static void i(String tag,String text){}
}
final class BuildConfig {static final int VERSION_CODE=6;static String DATA_KEYS="test",DATA_CHANNEL="test";}
interface AssetSource {InputStream open(String path)throws IOException;}
final class DailyRules {}
final class DataPack {
 static final class Invalid extends IOException{}
 static final class Trust {static Trust parse(String channel,String keys){return new Trust();}}
 final long revision;
 final AssetSource source;
 final DailyRules rules=new DailyRules();
 DataPack(AssetSource s){this(0,s);}
 DataPack(long rev,AssetSource s){revision=rev;source=s;}
}
final class DataChannel {
 static final class NetworkFailure extends IOException{}
 DataChannel(int version,String channel){}
}
final class Vision implements AutoCloseable {
 static boolean exhaust;
 Vision(AssetSource source){if(exhaust)throw new OutOfMemoryError("injected probe error");}
 public void close(){}
}
final class DataStore {
 static CountDownLatch started,finish;
 static boolean finished,finishedBeforeRestore;
 static IOException failure;
 static long next;
 boolean recovered,temporary;
 interface Probe {void check(DataPack pack)throws IOException;}
 final Probe probe;
 DataPack current,previous;
 DataStore(java.nio.file.Path dir,DataPack initial,DataPack.Trust trust,long build,Probe p){
  current=previous=initial;probe=p;
 }
 void restore()throws IOException{
  if(finish!=null)finishedBeforeRestore=finished;
  probe.check(current);
 }
 DataPack current(){return current;}
 long previous(){return previous.revision;}
 void rollback(){current=previous;}
 boolean update(DataChannel channel)throws IOException{
  if(finish!=null){
   started.countDown();
   while(finish.getCount()>0)try{finish.await();}catch(InterruptedException ignored){}
   finished=true;
  }
  if(failure!=null)throw failure;
  if(next==0)return false;
  previous=current;current=new DataPack(next,current.source);return true;
 }
}
