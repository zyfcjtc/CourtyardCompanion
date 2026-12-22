package dev.y700.duallab;

import java.util.Arrays;

/** A due action selects one account. Visit all its enabled jobs in the usual daily order. */
final class RealmEngine {
 final int[] jobs;
 RealmEngine(RealmOptions options,int renewalSide){this(options,renewalSide,true);}
 RealmEngine(RealmOptions options,int renewalSide,boolean foster){
  if(renewalSide< -1||renewalSide>1)throw new IllegalArgumentException();
  if(renewalSide>=0){
   RealmOptions.Side source=options.side(renewalSide);
   if(!options.remind(renewalSide)||(foster?source.foster:source.card)==null)
    throw new IllegalArgumentException("到期提醒对应的任务未开启");
  }
  int first=renewalSide<0?0:renewalSide,last=renewalSide<0?1:renewalSide;
  int[] ordered=new int[6];int n=0;
  // Check all requested cards before either account tries to visit its peer.
  for(int side=first;side<=last;side++)if(options.side(side).card!=null)ordered[n++]=side;
  // Keep training next to fostering so the flow can reuse the verified home roster.
  for(int side=first;side<=last;side++){
   RealmOptions.Side s=options.side(side);
   if(s.foster==null)continue;
   ordered[n++]=side+2;
   if(s.grow())ordered[n++]=side+4;
  }
  // Standalone training must not delay a pending foster check on the other account.
  for(int side=first;side<=last;side++){
   RealmOptions.Side s=options.side(side);
   if(s.foster==null&&s.grow())ordered[n++]=side+4;
  }
  jobs=Arrays.copyOf(ordered,n);
 }
 static boolean eligible(RealmOptions.Rule r,int kind,int stars){
  return (kind==0||kind==1)&&stars>=r.stars&&stars<=6&&(r.kind<2||kind==r.kind%2);
 }
 // Never compare stamina and jade as if their units were interchangeable.
 static int score(RealmOptions.Rule r,int kind,int stars,int amount){
  if(!eligible(r,kind,stars)||amount<1||amount>999||amount<r.minimum(kind))return -1;
  return (kind==r.kind%2?10000:0)+(r.byYield?amount*10+stars:stars*1000+amount);
 }
 static boolean accepts(int target,String self,String peer,String name,boolean fallback){
  if(name==null||name.trim().isEmpty()||self==null||self.equals(name))return false;
  return target==RealmOptions.FRIENDS||name.equals(peer)||target==RealmOptions.PEER_FIRST&&fallback;
 }
 /** One input needs two distinct, recent samples of the same target and context. */
 static final class Proof {
  private String key;
  private int x,y,seconds;
  private long at;
  void clear(){key=null;at=0;}
  boolean same(String next,int px,int py,long now){
   boolean ok=next.equals(key)&&now>at&&now-at<=1650&&Math.abs(px-x)<=4&&Math.abs(py-y)<=4;
   if(ok){clear();return true;}
   key=next;x=px;y=py;at=now;return false;
  }
  boolean timer(boolean foster,int value,long now){
   if(value<=0||value>(foster?21600:604800)){clear();return false;}
   if(seconds<value||seconds-value>2)clear();
   seconds=value;
   return same(foster?"foster-timer":"card-timer",0,0,now);
  }
 }
 /** No retry of a consuming tap or its optional dialog, even when a frame is delayed. */
 static final class Commit {
  private boolean sent,confirmed;
  boolean maySend(){return !sent;}
  boolean mayConfirm(){return sent&&!confirmed;}
  void sent(){if(sent)throw new IllegalStateException();sent=true;}
  void confirmed(){if(!mayConfirm())throw new IllegalStateException();confirmed=true;}
  boolean mayReport(boolean timerVerified){return sent&&timerVerified;}
 }
}
