package dev.y700.duallab;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import android.os.SystemClock;

/** Shizuku service side. Only literal commands, always display 0. The separate
 * shell returns power management to Android on pipe EOF or a missed heartbeat.
 * Starting the shell alone never turns anything off. */
final class PanelLease {
 static final int BEGIN=9,PULSE=10,END=11,PROBE=12,RESET=13;
 private static final String GUARD=
  "cmd display help </dev/null | grep -q 'power-reset DISPLAY_ID' || exit 1\n"+
  "echo ready\n"+
  "read -t 3 first && [ \"$first\" = 1 ] || exit 2\n"+
  "trap 'cmd display power-reset 0 </dev/null' EXIT\n"+
  "trap 'exit 1' HUP INT TERM\n"+
  "cmd display power-off 0 </dev/null || exit 3\n"+
  "while read -t 6 pulse && [ \"$pulse\" = 1 ]; do :; done";
 private Process guard;
 private int owner,previous;
 private long until;
 private boolean enabled;

 void change(int op,int token,int issued)throws Exception{
  if(token==0)throw new IOException("无效关屏请求");
  if(op==END){if(owner==token)release();return;}
  if(op==RESET){
   if(owner==0&&previous==token)reset();
   return;
  }
  long now=SystemClock.elapsedRealtime();
  if(!PanelPolicy.fresh(issued,now))throw new IOException("关屏请求已过期");
  if(op==BEGIN){
   if(guard!=null&&guard.isAlive())throw new IOException("正在恢复显示");
   guard=new ProcessBuilder("/system/bin/sh","-c",GUARD).redirectErrorStream(true).start();
   owner=token;previous=0;enabled=false;until=now+PanelPolicy.LIMIT;
   // The UI rechecks focus and both displays after this handshake.
   while(guard.getInputStream().available()<6&&guard.isAlive()&&SystemClock.elapsedRealtime()-now<1500)
    Thread.sleep(20);
   if(guard.getInputStream().available()<6)throw new IOException("关屏接口不可用");
   for(char c:"ready\n".toCharArray())if(guard.getInputStream().read()!=c)throw new IOException("关屏接口异常");
   return;
  }
  if(owner!=token||guard==null||!guard.isAlive()||now>=until)throw new IOException("关屏会话已结束");
  if(op==PROBE){
   if(!enabled)throw new IOException("自检未开始");
   return;
  }
  guard.getOutputStream().write(new byte[]{49,10});
  guard.getOutputStream().flush();enabled=true;
 }

 private void reset(){
  try{Bridge.run("/system/bin/cmd","display","power-reset","0");}
  catch(Exception ex){android.util.Log.w("DualLab","Panel reset not confirmed");}
 }
 void release(){
  Process child=guard;if(child==null)return;
  guard=null;previous=enabled?owner:0;owner=0;enabled=false;
  try{
   child.getOutputStream().close();
   if(child.waitFor(1400,TimeUnit.MILLISECONDS)&&child.exitValue()==0)return;
  }catch(Exception ignored){}
  if(previous!=0)reset();
 }
}
