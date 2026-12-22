package dev.y700.duallab;

import android.os.SystemClock;
import android.util.Log;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Session-only identity. UI labels and invitation evidence never become login keys. */
final class LiveNames {
 private final Main a;
 private NameReader reader;
 private final AtomicReferenceArray<Scan> scans=new AtomicReferenceArray<>(2);

 static final class Identity {
  final int user,display;
  final String text;
  final NameGlyph glyph;
  Identity(Main.Slot slot,String name,NameGlyph g){user=slot.user;display=slot.id;text=name;glyph=g;}
  boolean current(Main.Slot slot){return display>0&&slot.id==display&&slot.user==user;}
 }
 private static final class Scan {
  volatile Identity ready;
  Identity first;
  volatile long idleUntil;
  long last;
  int attempts;
  Scan(long until){idleUntil=until;}
 }
 LiveNames(Main activity){a=activity;}
 void clear(int i){if(i<2)scans.set(i,null);}
 private final Runnable expireManual=()->releaseAfterScan(SystemClock.elapsedRealtime());
 void cancelExpiry(){a.ui.removeCallbacks(expireManual);}
 private void releaseAfterScan(long now){
  if(!a.disposed&&!needs(0,now)&&!needs(1,now))a.frames.releaseIfIdle();
 }
 void open(int mask,boolean test){
  for(int i=0;i<2;i++)if((mask&(1<<i))!=0){
   scans.set(i,test?null:new Scan(SystemClock.elapsedRealtime()+EntryWindow.ACTIVE));
  }
  cancelExpiry();
  if(!test)a.ui.postDelayed(expireManual,EntryWindow.ACTIVE);
 }
 void start(int mask){
  for(int i=0;i<2;i++)if((mask&(1<<i))!=0)scans.set(i,new Scan(0));
 }
 Identity identity(int i){
  Scan s=scans.get(i);Identity known=s==null?null:s.ready;
  return known!=null&&known.current(a.slots[i])?known:null;
 }
 String label(int i){Identity id=identity(i);return id==null?null:id.text;}
 private void refresh(){
  a.ui.post(()->{
   if(a.visible&&!a.disposed&&a.hub!=null){
    if(a.hub.tab==Hub.PREVIEW)a.updateMeter();else a.hub.refresh();
   }
  });
 }
 NameReader reader()throws Exception{
  if(reader==null){
   try(DataInputStream stream=new DataInputStream(a.getAssets().open("names.onnx"))){
    byte[] model=new byte[10857958];stream.readFully(model);
    if(stream.read()!=-1)throw new java.io.IOException("昵称模型长度不符");
    reader=new NameReader(model,us->Log.i(Main.TAG,"ocr us="+us));
   }
  }
  return reader;
 }
 void release(){
  if(reader!=null){
   try{reader.close();}catch(Exception ignored){}
   reader=null;
  }
 }
 // Require the same text and strokes on two fresh, independently rendered frames.
 boolean observe(int i,Vision v,long now)throws Exception{
  Scan s=scans.get(i);
  if(s==null||!v.atCourtyard()||!v.dailyYard())return false;
  Main.Slot slot=a.slots[i];
  int display=slot.id,user=slot.user;
  if(display<=0||user<0)return false;
  NameGlyph g=NameGlyph.yard(v.frame);
  Identity done=s.ready;
  if(done!=null&&done.current(slot)&&done.glyph.sameYard(g))return true;
  s.ready=null;
  Identity first=s.first;
  boolean second=first!=null&&now>s.last&&now-s.last<=3200&&first.current(slot)&&first.glyph.sameYard(g);
  s.attempts++;
  String text=g==null?null:reader().yard(v.frame,second);
  if(scans.get(i)!=s||display!=slot.id||user!=slot.user||SystemClock.elapsedRealtime()-now>1100)return false;
  if(text==null){s.first=null;return false;}
  Identity fresh=new Identity(slot,text,g);
  if(!second||!text.equals(first.text)){s.first=fresh;s.last=now;return false;}
  s.first=null;s.ready=fresh;s.idleUntil=0;
  Log.i(Main.TAG,"name verified side="+i+" samples=2");
  refresh();return true;
 }
 // A realm visit must never enroll a replacement for an already bound role.
 NameGlyph reread(int i,Identity expected,Vision v,long now,boolean second)throws Exception{
  NameGlyph current=NameGlyph.yard(v.frame);
  return expected.glyph.sameYardLettering(current)&&expected.text.equals(reader().yard(v.frame,second))&&
    SystemClock.elapsedRealtime()-now<=1100&&identity(i)==expected?current:null;
 }
 void discard(int i,Identity expected){
  Scan s=scans.get(i);
  if(s!=null&&s.ready==expected&&scans.compareAndSet(i,s,null))refresh();
 }
 // Normal manual launches also get a bounded read-only scan. No idle capture
 // once the name is resolved. It never competes with login or a running plan.
 boolean needs(int i,long now){
  if(i<0||i>1||!a.active||a.testing||!a.templates||!a.visible||a.opening||a.closing||
      a.auto.busy()||a.login.busy()||a.bot!=null&&a.bot.running)return false;
  Scan s=scans.get(i);
  return s!=null&&s.ready==null&&s.idleUntil>now&&a.slots[i].id>0;
 }
 void manual(int i,ByteBuffer frame,long now){
  if(!needs(i,now)||SystemClock.elapsedRealtime()-now>=1100)return;
  Scan scan=scans.get(i);
  try{
   Vision v=a.frames.vision();
   v.load(frame);
   if(scan!=null&&(observe(i,v,now)||scan.attempts>=6))scan.idleUntil=0;
  }catch(Exception|LinkageError failure){Log.w(Main.TAG,"name scan failed",failure);if(scan!=null)scan.idleUntil=0;}
  releaseAfterScan(now);
 }
}
