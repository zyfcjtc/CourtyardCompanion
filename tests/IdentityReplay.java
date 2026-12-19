package dev.y700.duallab;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;
import org.opencv.core.*;
import static dev.y700.duallab.Replay.*;

/** Reopen the OCR model and image resources as separate sessions. Never log recognized text. */
final class IdentityReplay {
 static long directBytes(){
  for(BufferPoolMXBean pool:ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class))
   if("direct".equals(pool.getName()))return pool.getMemoryUsed();
  return -1;
 }
 public static void main(String[] args)throws Exception{
  int cycles=Integer.parseInt(args[0]);
  if(cycles<1||cycles>240)throw new IllegalArgumentException("1–240 cycles");
  long start=System.nanoTime();
  System.out.println("pid="+ManagementFactory.getRuntimeMXBean().getName().split("@")[0]);
  for(int cycle=1;cycle<=cycles;cycle++){
   long target=start+TimeUnit.MINUTES.toNanos(cycle-1);
   TimeUnit.NANOSECONDS.sleep(Math.max(0,target-System.nanoTime()));
   long began=System.nanoTime();
   v=new Vision();
   Core.setNumThreads(1);
   wire=new Mat(720,1280,CvType.CV_8UC4,rgba);
   int before=checks;
   try{ NameReaderReplay.checks();NameGlyphReplay.checks(); }
   finally{ wire.release();v.close(); }
   if(!v.frame.empty()||!v.gray.empty()||!v.scores.empty()||!v.icons.isEmpty()||!wire.empty())
    throw new AssertionError("session release");
   if(failed>0||before>=checks)throw new AssertionError("identity checks");
   System.out.println("cycle="+cycle+" checks="+checks+" work_ms="+(System.nanoTime()-began)/1000000L+
       " direct_kb="+directBytes()/1024+" threads="+ManagementFactory.getThreadMXBean().getThreadCount());
  }
  System.out.println("PASS cycles="+cycles+" checks="+checks+" elapsed_s="+(System.nanoTime()-start)/1000000000L);
 }
}
