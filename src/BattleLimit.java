package dev.y700.duallab;

/** The timer starts at the first challenge dispatch. Never interrupt an active fight. */
final class BattleLimit {
 final int minutes;
 private volatile long first=-1;
 private volatile boolean finish;
 BattleLimit(int minutes){
  if(minutes<0||minutes>999)throw new IllegalArgumentException("限时应为 0–999 分钟");
  this.minutes=minutes;
 }
 void beforeFirstTap(long now){
  if(now<0)throw new IllegalArgumentException();
  if(first<0)first=now;
 }
 long deadline(){
  long at=first,duration=minutes*60_000L;
  return minutes==0||at<0||Long.MAX_VALUE-at<duration?Long.MAX_VALUE:at+duration;
 }
 boolean expired(long now){return !allows(now,deadline())||first>=0&&now<first;}
 boolean wrapRequested(){return finish;}
 boolean requestWrap(long now){
  if(!started()||closed(now))return false;
  finish=true;return true;
 }
 boolean closed(long now){return finish||expired(now);}
 boolean mayRenew(int completed,int total,long now){
  return Renewal.mayRenew(completed,total)&&!closed(now);
 }
 boolean mayStart(int completed,int total,long now){
  return Renewal.mayStart(completed,total)&&!closed(now);
 }
 boolean started(){return first>=0;}
 long elapsed(long now){long at=first;return at<0?0:Math.max(0,now-at);}
 static boolean allows(long now,long until){return now>=0&&now<until;}
 static long absolute(int high,int low){return ((long)high<<32)|(low&0xffffffffL);}
}
