package dev.y700.duallab;

import android.graphics.*;
import android.os.SystemClock;
import android.util.Log;
import org.opencv.core.Mat;
import java.util.*;

/** Local, two-screen invitations for verified dungeon targets. The invitation direction is fixed for an entire run. */
final class Pairing {
 final Tasks t;
 final Main a;
 final Battle plan;
 final int captain,member;
 final String scope;
 final LiveNames.Identity[] roles=new LiveNames.Identity[2];
 final long[] verifiedAt=new long[2];
 boolean autoTeam(){return plan.autoTeam();}
 Bitmap card;
 boolean inviteChecked,acceptChecked,toggled;
 boolean awaitingGear,skipTapped,readyConfirmed;
 int blocked;
 final byte[] checkPixels=new byte[25*25*3],gearPixels=new byte[60*66*3];
 int token;
 long notBefore,expires;
 long joiningUntil;
 int stable,errors;
 boolean firstRetried;
 long cardSeen;
 Point slot;
 int[][] self=new int[2][],peer=new int[2][];
 private int[][] verifiedPeer=new int[2][];
 final long[] roomAt=new long[2];
 final Renewal.Banner[] banners={new Renewal.Banner(),new Renewal.Banner()};
 enum Step { LIST, CHECK_CARD, SELECTED, INCOMING, JOINED, RENEW }
 Step step=Step.LIST;
 Pairing(Tasks tasks,RunPlan saved){
  t=tasks;a=t.a;plan=t.plan;captain=plan.leader;member=1-captain;
  scope=saved.scope;
 }
 // Runs before spending resources, even for a plan started in an existing yard.
 boolean capture(int i,long now)throws Exception{
  if(!valid()||!scope.equals(a.plans.scope(plan)))return false;
  if(!a.names.observe(i,t.v,now)||!t.fresh()){
   verifiedAt[i]=0;return false;
  }
  roles[i]=a.names.identity(i);verifiedAt[i]=now;
  if(roles[i]==null||verifiedAt[1-i]==0||Math.abs(now-verifiedAt[1-i])>2300)return false;
  if(!current()||roles[0].text.equals(roles[1].text)||roles[0].glyph.sameYard(roles[1].glyph)){
   stop("两个角色昵称无法区分或实例已变化，未发邀请");return false;
  }
  Log.i(Main.TAG,"fresh yard names confirmed");
  return true;
 }
 boolean current(){
  return roles[0]!=null&&roles[1]!=null&&roles[0]==a.names.identity(0)&&roles[1]==a.names.identity(1)
       &&scope.equals(a.plans.scope(plan));
 }
 boolean valid(){return t.pair==this&&t.running&&t.generation==token&&a.active;}
 void stop(String why){if(valid())t.stop(why+" · "+t.progress());}
 void begin(int generation){token=generation;}
 void next(Step s,long now){
  step=s;stable=errors=0;notBefore=now+350;
  if(s==Step.INCOMING||s==Step.RENEW)expires=now+20000;
 }
 boolean related(int i){return step==Step.INCOMING?i==member:i==captain;}
 boolean press(int i,String action,Point point)throws Exception{
  if(point==null||!valid()||!current())return false;
  if(t.timer.started())return t.lanes[i].renewTap(action,point);
  long deadline=step==Step.INCOMING?Math.min(expires,t.deadline):t.deadline;
  return t.lanes[i].inviteTap(action,point,deadline);
 }
 void process(int id,long now)throws Exception{
  if(!valid()||!related(id)||now<notBefore)return;
  if(!current()){stop("昵称或实例已变化，未继续邀请");return;}
  Vision v=t.v;
  if(id==member){
   if(now>expires){stop("邀请已超时");return;}
   boolean incoming=v.blockedBy("I_ACCEPT");
   if(!banners[id].observe(now,incoming)){stop("邀请持续遮挡，未接受");return;}
   if(!incoming)return;
   if(firstRetried&&!sameSession()){stop("实例已变化，未重新接邀");return;}
   if(accept(now,false)){
    a.note("已接邀 · 等待两个账号确认同队");t.arm();
   }
   return;
  }
  if(!v.has("INVITE_ENSURE")||!v.has("LOAD_FRIEND")){stable=0;return;}
  if(now<=cardSeen||now-cardSeen>1650)stable=0;
  cardSeen=now;
  if(v.blockedBy("I_ACCEPT","UI_CONFIRM","GEAR_PROMPT")){stable=0;return;}
  if(step==Step.LIST){
   if(++stable<2)return;
   next(Step.CHECK_CARD,now);return;
  }
  LiveNames.Identity target=roles[member];
  if(step==Step.CHECK_CARD){
   Point candidate=v.findMember(target.text,target.glyph,a.names.reader());
   if(!t.fresh()){stable=0;return;}
   if(candidate==null){
    stable=0;if(++errors>=6)stop("首屏没有唯一匹配的在线队员，请核对本次昵称及好友状态");return;
   }
   if(!candidate.equals(slot)||card==null||!candidate.equals(v.locateInvite(card))){
    if(card!=null)card.recycle();
    card=v.inviteCard(candidate);slot=candidate;stable=card==null?0:1;return;
   }
   if(++stable>=2&&press(id,"勾选本次庭院昵称匹配的队员",new Point(slot.x+132,slot.y+38)))next(Step.SELECTED,now);
  }else if(step==Step.SELECTED){
   if(!v.onlyPicked(slot,card)||!target.glyph.matchesCard(v.frame,slot.x,slot.y,true)
      ||!target.text.equals(a.names.reader().friend(v.frame,slot.x,slot.y))){
    stable=0;if(++errors>=6)stop("无法确认只勾选了本次队员，未发送邀请");return;
   }
   if(++stable>=2&&press(id,"向已核对队员发送邀请",v.tapPoint("INVITE_ENSURE"))){
    card.recycle();card=null;
    next(Step.INCOMING,now);t.deadline=expires;a.note("已邀请 · 核对队长昵称和副本");
   }
  }
 }
 boolean automatic(){return inviteChecked&&acceptChecked&&!awaitingGear;}
 private boolean read(Point p,int w,int h,byte[] data){
  int x=p.x-w/2,y=p.y-h/2;
  if(x<0||y<0||x+w>1280||y+h>720)return false;
  Mat crop=t.v.frame.submat(y,y+h,x,x+w);
  try{return crop.get(0,0,data)==data.length;}finally{crop.release();}
 }
 // Called only after the full result prompt was recognized with another run remaining.
 boolean inviteReady()throws Exception{
  Point label=t.v.find("AGAIN");
  if(label==null)return false;
  Point circle=t.v.checkedTap("AGAIN",new Point(label.x-66,label.y+57),-66,57);
  if(circle==null)return false;
  int state=read(circle,25,25,checkPixels)?Renewal.circle(checkPixels):Renewal.UNKNOWN;
  if(state==Renewal.CHECKED){
   if(!inviteChecked)Log.i(Main.TAG,"default invite checked");
   inviteChecked=true;return true;
  }
  if(!toggled&&state==Renewal.EMPTY){
   if(press(captain,"勾选默认邀请队友",circle)){toggled=true;a.note("正在开启队长默认邀请");}
   return false;
  }
  if(++blocked>=4)stop("未能确认默认邀请，已停止续邀");
  return false;
 }
 boolean accept(long now,boolean again)throws Exception{
  if(!current()||now>expires||step!=(again?Step.RENEW:Step.INCOMING)){stop("不在本轮邀请时段，未接受");return false;}
  Point normal=t.v.find("I_ACCEPT");
  if(normal==null||t.v.blockedBy("UI_CONFIRM","GEAR_PROMPT","UI_REWARD")){
   banners[member].resetMatch();return false;
  }
  Point gear=new Point(normal.x+94,normal.y);
  boolean useDefault=again&&inviteChecked&&read(gear,60,66,gearPixels)&&Renewal.acceptGear(gearPixels);
  // The cog moves the two lines by 90 pixels. Never accept a cropped suffix
  // from the other layout, or a matching name on a different floor.
  LiveNames.Identity leader=roles[captain];
  Vision.Icon floor=t.v.icons.get("INVITE_SOUL11");
  boolean target=plan.level==Battle.SOUL11?floor!=null&&NameGlyph.floor11(t.v.frame,normal.x,normal.y,useDefault,floor.rgb)
    :Battle.matchesTeamTitle(plan.level,a.names.reader().inviteTitle(t.v.frame,normal.x,normal.y,useDefault));
  boolean verified=target&&leader.glyph.matchesCaptain(t.v.frame,normal.x,normal.y,useDefault)
     &&leader.text.equals(a.names.reader().captain(t.v.frame,normal.x,normal.y,useDefault));
  Renewal.Banner banner=banners[member];
  if(!banner.matches(now,verified&&t.fresh(),useDefault))return false;
  long checked=SystemClock.elapsedRealtime();
  if(checked>=expires||checked>=t.deadline||banner.expired(checked))return false;
  if(again&&!(t.phase==Tasks.ROOM?t.mayStart():t.mayRenew()))return false;
  if(!valid()||!current())return false;
  if(!again&&firstRetried&&!sameSession()){stop("实例已变化，未重新接邀");return false;}
  long limit=Math.min(Math.min(expires,banner.deadline()),Math.min(t.timer.deadline(),t.deadline));
  String action=useDefault?"选择默认接受邀请":again?"接受匹配的续邀":"接受已核对的邀请";
  Point targetPoint=t.v.checkedTap("I_ACCEPT",useDefault?gear:normal,useDefault?94:0,0);
  if(targetPoint==null){banner.resetMatch();return false;}
  if(t.lanes[member].inviteTap(action,targetPoint,limit)){
   banner.clear();
   if(again)acceptChecked=useDefault;
   awaitingGear=useDefault;skipTapped=readyConfirmed=false;
   joiningUntil=Math.min(expires,SystemClock.elapsedRealtime()+(useDefault?8000:3500));
   next(Step.JOINED,now);return true;
  }
  return false;
 }
 void renew(long now){
  if(step==Step.RENEW)return;
  banners[member].resetMatch();next(Step.RENEW,now);
 }
 // Keep both original deadlines, even if the banner disappears and returns.
 boolean sameSession(){
  return valid()&&current()&&t.phase==Tasks.PREP&&!t.manual&&a.bot==t&&a.active&&!a.disposed&&!a.closing&&
    a.bridge==t.battleService&&a.queue==t.battleQueue&&t.generationFrame==t.frameId&&
    t.battleScreens[0]==a.slots[0].id&&t.battleScreens[1]==a.slots[1].id;
 }
 boolean retryFirst(long limit){
  if(firstRetried||step!=Step.INCOMING||!sameSession()||SystemClock.elapsedRealtime()>=limit)return false;
  firstRetried=true;banners[member].resetMatch();
  expires=Math.min(expires,limit);t.deadline=Math.min(t.deadline,limit);
  a.note(Battle.SIDES[member]+" · 首次接邀未发出，重新核对队长和副本");
  return true;
 }
 void resetRoom(boolean continued){
  // Freeze the last reciprocal match only after dispatch. An early room
  // frame while the other side is still joining must never become a baseline.
  if(!continued){
   int[][] scratch=verifiedPeer;verifiedPeer=peer;peer=scratch;
  }
  Arrays.fill(roomAt,0);errors=stable=blocked=0;joiningUntil=0;step=Step.JOINED;
 }
 private static boolean near(Point p,int x,int y){
  return p!=null&&Math.abs(p.x-x)<=4&&Math.abs(p.y-y)<=4;
 }
 boolean waitForDismissal(int side,long now)throws Exception{
  if(side!=member||joiningUntil==0)return false;
  if(awaitingGear){
   // The invite banner can remain over the left half of the prompt.
   // Never accept a generic yellow confirmation or a stale renewal.
   Vision v=t.v;
   boolean prompt=v.has("UI_CONFIRM","AUTO_READY_PROMPT","AUTO_READY_SKIP");
   if(!prompt&&!v.has("I_ACCEPT")&&v.pairedRoom()){
    joiningUntil=0;awaitingGear=false;return false;
   }
   if(now>=joiningUntil||SystemClock.elapsedRealtime()>=joiningUntil||step!=Step.JOINED||
      !inviteChecked||!acceptChecked||!t.lanes[member].invited||
      !(t.phase==Tasks.FIGHT&&t.mayRenew()||
        t.phase==Tasks.ROOM&&t.round>0&&t.mayStart())){
    stop("未能确认默认接受和自动准备，请核对队伍");return true;
   }
   if(!prompt||readyConfirmed)return true;
   Point ok=v.tapPoint("UI_CONFIRM");
   if(!near(v.find("AUTO_READY_PROMPT"),652,321)||!near(v.find("AUTO_READY_SKIP"),662,366)||
      !near(ok,754,440)||!near(v.find("YES_BUTTON"),762,439)||!near(v.find("CANCEL_BUTTON"),526,439)||
      v.has("AGAIN","GEAR_PROMPT","ROOM_LEAVE","UI_REWARD"))return true;
   Point skip=new Point(588,367);
   int state=read(skip,25,25,checkPixels)?Renewal.circle(checkPixels):Renewal.UNKNOWN;
   if(state==Renewal.EMPTY&&!skipTapped)skipTapped=press(member,"默认接受 · 不再提示",skip);
   else if(state==Renewal.CHECKED)readyConfirmed=press(member,"确认默认接受并自动准备",ok);
   return true;
  }
  if(!t.v.has("I_ACCEPT")){joiningUntil=0;return false;}
  if(now>=joiningUntil)stop("接邀画面未退出，请手动核对");
  return true;
 }
 // Reuse the same RGB scratch space for both seats. Never retain a full screenshot.
 private byte[] rgb;
 private int[] strip(int x,int[] pixels){
  if(pixels==null)pixels=new int[RoomProof.WIDTH*RoomProof.HEIGHT];
  if(rgb==null)rgb=new byte[pixels.length*3];
  Mat area=t.v.frame.submat(92,92+RoomProof.HEIGHT,x,x+RoomProof.WIDTH);
  try{
   if(area.get(0,0,rgb)!=rgb.length)throw new IllegalStateException("未能读取房间成员");
   for(int k=0,j=0;k<pixels.length;k++,j+=3)pixels[k]=0xff000000|(rgb[j]&255)<<16|(rgb[j+1]&255)<<8|(rgb[j+2]&255);
   return pixels;
  }finally{area.release();}
 }
 boolean room(int id,long now,boolean ready){
  if(!current()||!ready||!t.v.pairedRoom()){roomAt[id]=0;return false;}
  self[id]=strip(60,self[id]);peer[id]=strip(497,peer[id]);roomAt[id]=now;
  if(roomAt[1-id]==0||Math.abs(now-roomAt[1-id])>1650)return false;
  if(!RoomProof.matches(self[0],peer[0],self[1],peer[1])){
   if(++errors>=16)stop("两侧队伍身份不一致，未开战");return false;
  }
  errors=0;
  return true;
 }
 boolean continuedRoom(int id,boolean ready){
  if(!ready||!current()||!valid()||!t.v.pairedRoom())return false;
  peer[id]=strip(497,peer[id]);
  return RoomProof.unchangedSeat(verifiedPeer[id],peer[id]);
 }
}
