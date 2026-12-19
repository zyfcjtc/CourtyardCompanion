package dev.y700.duallab;

/** A one-shot opt-in. Never resume a lost lease or turn off another foreground app. */
final class PanelPolicy {
 static final long LIMIT=30*60_000L;
 static final long ARM_DELAY=1400, OFF_WAIT=3500, LEASE_GAP=3500;
 // Stopping the task or losing Shizuku does not mean the physical panel is lit.
 static boolean awaitingDisplay(boolean sent,boolean on,boolean interactiveUnlocked){
  return sent&&!on&&interactiveUnlocked;
 }
 static boolean fresh(int sent,long now){
  int delay=(int)now-sent; // Low 32 bits, also across elapsedRealtime wrap.
  return delay>=0&&delay<=850;
 }
 enum Decision { WAIT, BEGIN, CONTINUE, RESTORE, FAILED, EXPIRED }
 private final long requested;
 private long started=-1,last=-1;
 private boolean sawOff,done;
 PanelPolicy(long now){requested=now;}
 Decision evaluate(long now,boolean owner,boolean ready,boolean on,boolean off){
  if(done||!owner||now<requested||last>=0&&(now<last||now-last>LEASE_GAP))return finish(false);
  last=now;
  if(started<0){
   if(!on||now-requested>=15_000)return finish(false);
   if(now-requested<ARM_DELAY||!ready)return Decision.WAIT;
   started=now;return Decision.BEGIN;
  }
  if(!ready)return finish(false);
  if(now-started>=LIMIT){done=true;return sawOff&&off?Decision.EXPIRED:Decision.RESTORE;}
  if(!off){
   if(sawOff||now-started>=OFF_WAIT)return finish(true);
   return Decision.WAIT;
  }
  sawOff=true;return Decision.CONTINUE;
 }
 private Decision finish(boolean failure){done=true;return failure?Decision.FAILED:Decision.RESTORE;}
}
