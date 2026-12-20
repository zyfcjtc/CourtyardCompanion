package dev.y700.duallab;

import java.io.IOException;
import java.nio.ByteBuffer;

/** One capture thread produces frames. One worker owns all recognition state. */
final class Frames {
 private final Main a;
 private volatile boolean inUse;
 private volatile ByteBuffer pixels;
 private Vision vision;
 private final byte[] zeros=new byte[64*1024];

 Frames(Main owner){a=owner;}
 Vision vision()throws IOException{
  AssetSource source=a.hot.source();
  if(vision!=null&&vision.assets!=source){vision.close();vision=null;}
  if(vision==null)vision=new Vision(source);
  return vision;
 }
 void releaseIfIdle(){
  a.work.execute(()->{
   Tasks bot=a.bot;
   if(a.auto.busy()||a.login.busy()||bot!=null&&bot.running)return;
   pixels=null;a.names.release();
   if(vision!=null){vision.close();vision=null;}
   if(bot!=null)bot.v=null;
  });
 }

 // Only the capture thread takes the buffer. If the worker is busy, let the
 // next frame try again instead of queueing or copying a stale screenshot.
 void sample(Preview p,long now,boolean entryOnly){
  int i=p.slot;
  if(inUse||now<p.check||!a.active||a.slots[i].preview!=p)return;
  AutoEntry auto=a.auto;
  EntryLogin login=a.login;
  Tasks bot=a.bot;
  int autoId=auto.epoch,loginId=login.epoch;
  int taskId=bot==null?0:bot.generation,step=bot==null?0:bot.generationFrame;
  boolean route=auto.needs(i,now);
  if(entryOnly&&!route)return;
  boolean button=!route&&login.needs(i);
  boolean nameOnly=!route&&!button&&(bot==null||!bot.needs(i,now));
  if(nameOnly&&!a.names.needs(i,now))return;

  ByteBuffer available=pixels;
  if(available==null)pixels=available=ByteBuffer.allocateDirect(1280*720*4);
  ByteBuffer frame=available;
  inUse=true;
  try{
   frame.clear();
   p.readSample(frame);
   p.check=now+(route?240:nameOnly?1200:450);
   a.work.execute(()->{
    try{
     if(!a.active||a.slots[i].preview!=p)return;
     if(route)auto.frame(i,frame,now,autoId,entryOnly);
     else if(button)login.frame(i,frame,now,loginId);
     else if(nameOnly)a.names.manual(i,frame,now);
     else bot.accept(i,frame,now,taskId,step);
    }finally{finish(frame,route||button||nameOnly);}
   });
  }catch(RuntimeException failure){
   finish(frame,true);
   throw failure;
  }
 }
 private void finish(ByteBuffer frame,boolean clear){
  if(clear){
   frame.clear();
   while(frame.hasRemaining())frame.put(zeros,0,Math.min(frame.remaining(),zeros.length));
  }
  inUse=false;
 }
}
