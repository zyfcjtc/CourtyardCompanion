package dev.y700.duallab;

import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Android diagnostic with fixed help-only arguments. No touch or display actions. */
public final class InputBench {
 private static void oldWait(String[] args)throws Exception{
  Process p=new ProcessBuilder(args).redirectErrorStream(true).start();
  try{
   p.getOutputStream().close();
   if(!p.waitFor(10,TimeUnit.SECONDS)||p.exitValue()!=0)throw new IOException("help failed");
   try(InputStream in=p.getInputStream()){byte[] b=new byte[1024];while(in.read(b)>=0){}}
  }finally{if(p.isAlive())p.destroyForcibly();}
 }
 public static void main(String[] ignored)throws Exception{
  String[] input={BridgeCommand.INPUT,"help"};
  boolean direct=BridgeCommand.forwards(new File(BridgeCommand.INPUT),new File(BridgeCommand.CMD));
  String[] modes={"old-wrapper","old-direct","wait-wrapper","wait-direct"};
  System.out.println("exactWrapper="+direct);
  long[][] us=new long[4][24];
  for(int i=-4;i<24;i++)for(int j=0;j<4;j++){
   int m=(i+4+j)%4;
   if(!direct&&(m&1)!=0)continue;
   String[] command=BridgeCommand.route((m&1)!=0,input);
   long start=System.nanoTime();
   if(m<2)oldWait(command);else BridgeCommand.execute(command,10000);
   if(i>=0)us[m][i]=(System.nanoTime()-start)/1000;
  }
  for(int m=0;m<4;m++){
   if(!direct&&(m&1)!=0)continue;
   Arrays.sort(us[m]);
   System.out.println(modes[m]+" samples=24 median_us="+(us[m][11]+us[m][12])/2+" p95_us="+us[m][22]);
  }
 }
}
