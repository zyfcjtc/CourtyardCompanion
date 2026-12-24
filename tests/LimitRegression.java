// Run only via check_time_limit.py. Simulate Android, frame observations and IO.
// Tasks and the selected invitation, gear and bonus paths use production code.
package dev.y700.duallab;

import dev.y700.duallab.AssetSource.TapArea;
import android.content.SharedPreferences;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;
import static dev.y700.duallab.RunJournal.Event.*;
import static dev.y700.duallab.RunJournal.Status.*;
import static dev.y700.duallab.LimitRegression.require;

final class LimitRegression {
 static void require(boolean ok,String label){if(!ok)throw new AssertionError(label);}
 final Main a=new Main();
 final Tasks t=a.bot;
 final IBinder input=a.bridge;
 final Vision v=a.screen;
 RunJournal last;

 LimitRegression(){}
 LimitRegression(int rounds,int minutes){
  this(new Battle(0,Battle.LOCAL,11,""),rounds,minutes,true);
  if(rounds==0)return;
  room(1500);
  require(input.fires==0,"only one observation");
  room(100);
  expect(ARM,1);
  require(t.phase==Tasks.FIGHT&&input.fires==1&&t.timer.started(),"first dispatch");
  require(t.timer.deadline()==(minutes==0?Long.MAX_VALUE:SystemClock.now+60000L*minutes),"timer origin");
 }
 LimitRegression(Battle p,int rounds,int minutes,boolean daily){
  this(p,rounds,minutes,daily,false);
 }
 LimitRegression(Battle p,int rounds,int minutes,boolean daily,boolean withFortune){
  SystemClock.now=0x1_ffff_0000L; // Exercise the high half of the wire timestamps.
  launch(p,rounds,minutes,daily,withFortune);
 }
 void launch(Battle p,int rounds,int minutes,boolean daily,boolean withFortune){
  input.leader=p.leader;
  input.independent=p.kind==Battle.BOTH;
  RunPlan plan=rounds==0?null:new RunPlan("test","test",p,rounds,daily,daily,false,
    new String[]{"",""},new boolean[2],RunPlan.scope(0,900,"","",p),new int[2],new int[2],minutes);
  t.launch(new PlanManager.Approval(plan,p.ownerSolo()&&daily));
  last=a.writes.remove();
  require(last.status==ACTIVE&&last.total==rounds&&!last.yard,"initial checkpoint");
  if(plan!=null&&p.autoTeam())both(50,"MAIN_SCROLL_CLOSE"); // simulated nickname readings
  if(daily){
   require(t.phase==Tasks.DAILY,"daily start");
   both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE");
   require(input.tappedMask==0,"no first-frame yard touch");
   both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE","UI_CONFIRM");
   both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE");
   require(input.tappedMask==0,"obstruction breaks the pair");
   both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE");
   require(input.tappedMask==(p.ownerSolo()?1:3),"only the two-frame yard note may be tapped");
   if(withFortune){
    both(1100,"YARD_PAGE","YARD_COMPLETE_TASKS");
    both(2800,"SIGN_BAG","YARD_SUCCESS_CLAIMED");
    require(input.bags==0&&input.receipts==0,"one frame is insufficient for a bag");
    both(200,"SIGN_BAG","YARD_SUCCESS_CLAIMED");
    both(1100,"SIGN_BAG","YARD_SUCCESS_CLAIMED");
    both(250,"SIGN_BAG","YARD_SUCCESS_CLAIMED");
    require(input.bags==2&&input.receipts==0,"one bag per account even when it lingers");
    both(250,"FORTUNE","YARD_SUCCESS_CLAIMED");
    require(input.fortunes==0&&input.receipts==0,"one frame cannot authorize any tap through the fortune");
    both(200,"WAIT");
    both(200,"FORTUNE","YARD_SUCCESS_CLAIMED");
    require(input.fortunes==0&&input.receipts==0,"recheck after an interruption");
    both(250,"FORTUNE","YARD_SUCCESS_CLAIMED");
    both(1300,"FORTUNE","YARD_SUCCESS_CLAIMED");
    require(input.fortunes==2&&input.receipts==0,"close once per side and wait out fading overlay");
    both(300,"YARD_SUCCESS_CLAIMED");
    require(input.receipts==2,"confirm the underlying receipts separately");
   }else both(1100,"YARD_PAGE","YARD_NO_TASKS");
   both(1100,"MAIN_SCROLL_CLOSE");
   expect(YARD,0);
   if(plan==null){if(!p.ownerSolo())ended(COMPLETE);return;}
  }
  require(t.phase==Tasks.ROOM&&!t.timer.started(),"preparation must not start clock");
  require(last.level==p.level&&t.bonusPending()==(daily&&p.orochi()),"target and bonus scope");
 }
 void expect(RunJournal.Event event,int n){
  RunJournal next=a.writes.poll();
  require(next!=null,"missing "+event+"("+n+") in phase "+t.phase+" "+a.message);
  RunJournal expected=event==HANA?last.recordHana(n,v.scores[n],v.open[n],next.elapsedMs):last.advance(event,n,next.elapsedMs);
  require(expected!=null&&expected.encode().equals(next.encode()),"expected "+event+"("+n+"), saw "+next.encode());
  last=next;
 }
 void ended(RunJournal.Status status){
  RunJournal next=a.writes.remove();
  require(!t.running&&a.writes.isEmpty()&&last.finish(status,next.elapsedMs).encode().equals(next.encode()),"terminal "+status);
 }
 void frame(int side,String... labels){
  v.seen=Arrays.asList(labels);
  t.accept(side,null,SystemClock.now,t.generation,t.generationFrame);
 }
 void both(long wait,String... labels){
  SystemClock.now+=wait;
  frame(0,labels);frame(1,labels);
 }
 void room(long wait){
  SystemClock.now+=wait;
  frame(1,"COOP","GI_EMOJI_1","ADD_2","ROOM11","UI_BACK_YELLOW");
  frame(0,"COOP","GI_EMOJI_1","ADD_2","ROOM11","CAPTAIN","FIRE","UI_BACK_YELLOW");
 }
 void results(int n){
  SystemClock.now+=1200;
  frame(0,"VICTORY");
  require(t.results==n-1&&a.writes.isEmpty(),"one result cannot settle a pair");
  frame(1,"REWARD");
  expect(SETTLED,n);
  require(t.results==n&&t.round==n-1&&t.phase==Tasks.FIGHT,"results precede return");
 }
 void invite(){
  frame(0,"AGAIN","YES_BUTTON","CANCEL_BUTTON");
 }
 void returned(int n){
  SystemClock.now+=1200;
  frame(0,"COOP","GI_EMOJI_1","ROOM11","CAPTAIN","FIRE");
  require(t.phase==Tasks.FIGHT&&a.writes.isEmpty(),"one-sided return");
  frame(1,"COOP","GI_EMOJI_1","ROOM11");
  expect(RETURNED,n);
  require(t.round==n,"paired return");
 }
 void view(DailyFinish.View seen){view(seen,"UI_BACK_YELLOW");}
 void view(DailyFinish.View seen,String... labels){
  v.view=seen;
  both(1100,labels);both(100,labels);
 }
 void cleanup(int n,boolean limited,boolean reserved){cleanup(n,limited,reserved,false);}
 void cleanup(int n,boolean limited,boolean reserved,boolean cloneEmpty){
  if(limited)expect(reserved?LIMIT_BEFORE_TAP:LIMIT,n);
  require(t.phase==Tasks.FINISH&&t.timedOut==limited&&last.armed==n&&last.returned==n,"leave after results");
  room(1500); // still in the room, FIRE remains visible
  both(1100,"ROOM_LEAVE");
  require(input.exits==1&&input.fires==n&&a.writes.isEmpty(),"leave without restarting");
  both(1500,"SOUL_MAP");both(100,"SOUL_MAP");
  require(t.phase==Tasks.HANA&&a.closes==0,"finish phase");
  view(DailyFinish.View.MAP);
  view(DailyFinish.View.SCROLL);
  view(DailyFinish.View.BONUS);
  view(DailyFinish.View.GOLD);
  require(a.writes.isEmpty()&&t.bonusPending(),"gold cannot confirm bonus off");
  view(DailyFinish.View.RED);expect(BONUS_OFF,0);
  view(DailyFinish.View.ENTRY);
  if(cloneEmpty){
   v.view=DailyFinish.View.CLEAR;
   for(int k=0;k<3;k++){SystemClock.now+=k==0?1100:100;frame(1,"UI_BACK_YELLOW");}
   expect(HANA,1);
   require(a.report.has(1,RunReport.Fact.HANA_EMPTY)&&!a.report.journal.hanaConfirmed(0),"clone finishes first");
   for(DailyFinish.View seen:new DailyFinish.View[]{DailyFinish.View.CLAIM,DailyFinish.View.REWARD,DailyFinish.View.CLEAR}){
    v.view=seen;
    SystemClock.now+=1100;frame(0,"UI_BACK_YELLOW");SystemClock.now+=100;frame(0,"UI_BACK_YELLOW");
   }
   expect(HANA,0);
  }else{
   view(DailyFinish.View.CLAIM);
   view(DailyFinish.View.REWARD);
   view(DailyFinish.View.CLEAR);expect(HANA,0);
   if(!v.open[1]){
    require(a.writes.isEmpty()&&a.report.journal.chestOpened(0),"separate accounts");
    for(int i=0;i<4;i++)both(150,"UI_BACK_YELLOW");
   }
   expect(HANA,1);
  }
  require(a.closes==0&&a.writes.isEmpty(),"close requires both yards");
  view(DailyFinish.View.YARD);expect(HOME,0);
  if(!v.open[1]){
   boolean known=v.scores[1]>=0&&v.scores[1]<100;
   ended(known?PARTIAL_CLOSED:PARTIAL);
   require(a.closes==(known?1:0)&&input.fires==n&&input.claims==2,"only known scores allow an opted-in close, never replay");
   RunJournal j=a.report.journal;
   require(j.homeConfirmed()&&!j.successful()&&j.chestOpened(0)&&!j.chestOpened(1),"partial is not a success");
   require(j.hanaProgress(1)==v.scores[1]&&a.report.has(1,RunReport.Fact.HANA_REWARD),"record actual points despite reward");
   return;
  }
  ended(CLOSED);
  require(a.closes==1&&input.fires==n&&input.bonusTaps==2&&input.claims==(cloneEmpty?1:2),"exact action counts");
  for(int i=0;i<2;i++){
   require(a.report.has(i,RunReport.Fact.YARD_EMPTY)&&a.report.has(i,RunReport.Fact.BONUS_OFF),"side yard and bonus");
   require(a.report.has(i,i==1&&cloneEmpty?RunReport.Fact.HANA_EMPTY:RunReport.Fact.HANA_REWARD),"side receipt");
   require(a.report.closed(i)&&a.report.journal.settled==n,"verified close and team total");
  }
 }
 static void midFight(){
  LimitRegression r=new LimitRegression(3,1);
  SystemClock.now=r.t.timer.deadline();
  r.both(0,"TREASURE");
  require(r.t.phase==Tasks.FIGHT&&r.a.writes.isEmpty(),"treasure is not settlement");
  r.results(1);
  SystemClock.now+=1100;r.invite();
  require(r.input.cancels==1&&r.input.renews==0,"no renewal after expiry");
  r.returned(1);r.cleanup(1,true,false);
 }
 static void beforeTap(boolean binder){
  LimitRegression r=new LimitRegression(3,1);
  r.results(1);r.returned(1);
  SystemClock.now=r.t.timer.deadline()-100;
  r.room(0);
  // A 50 ms stall during the second reservation or after the request leaves Main.
  if(binder)r.input.delay=50;else r.a.writeDelay=50;
  r.room(50);
  r.expect(ARM,2);
  require(r.input.attempts==(binder?2:1)&&r.input.fires==1,"no extra tap at the deadline");
  r.cleanup(1,true,true);
 }
 static void renewalExpires(){
  LimitRegression r=new LimitRegression(3,1);
  r.results(1);
  SystemClock.now=r.t.timer.deadline()-10;
  r.input.delay=10;r.invite();
  require(r.input.renews==0&&r.input.attempts==2,"late renewal dropped in transit");
  r.invite();
  require(r.input.cancels==1,"expired renewal cancelled");
  r.returned(1);r.cleanup(1,true,false);
 }
 static void noLimit(){
  LimitRegression r=new LimitRegression(2,0);
  SystemClock.now+=80000;r.results(1);
  SystemClock.now+=1100;r.invite();
  require(r.input.renews==1,"unlimited renewal");
  r.returned(1);r.room(100);r.room(100);r.expect(ARM,2);
  r.results(2);r.returned(2);r.cleanup(2,false,false);
 }
 static void expiresInRoom(){
  LimitRegression r=new LimitRegression(3,1);
  r.results(1);r.returned(1);
  SystemClock.now=r.t.timer.deadline();
  r.room(0);
  require(r.input.attempts==1,"no reservation after expiry in room");
  r.cleanup(1,true,false);
 }
 static void wrapUp(int point){
  LimitRegression r=new LimitRegression(3,1);
  BattleLimit selected=r.t.timer;
  r.t.requestWrap(new BattleLimit(0));
  require(!selected.wrapRequested(),"ignore request for another run");
  if(point==0){
   r.t.requestWrap(selected);r.t.requestWrap(selected);
   require(!r.t.canWrap(selected)&&!r.t.mayRenew()&&!r.t.mayStart(),"idempotent stop");
   SystemClock.now=selected.deadline()+1;
  }
  r.results(1);
  if(point==1)r.t.requestWrap(selected);
  if(point!=2){
   SystemClock.now+=1100;r.invite();
   require(r.input.renews==0&&r.input.cancels==1,"decline after request");
  }
  r.returned(1);
  if(point==2){r.t.requestWrap(selected);r.room(100);}
  r.expect(WRAP_UP,1);
  require(r.last.wrapped()&&!r.last.limited()&&r.input.attempts==1,"manual reason survives deadline and next frame");
  r.cleanup(1,false,false);
  require(!r.t.canWrap(selected),"ignore stale request after cleanup");
 }
 static void wrapDuringDispatch(boolean onWrite){
  LimitRegression r=new LimitRegression(3,0);
  r.results(1);r.returned(1);r.room(100);
  Runnable click=()->r.t.requestWrap(r.t.timer);
  if(onWrite)r.a.onCommit=click;else r.a.onPower=click;
  r.room(100);r.expect(ARM,2);r.expect(WRAP_BEFORE_TAP,1);
  require(r.input.attempts==1&&r.last.wrapped()&&r.last.armed==1,"reject challenge before send");
  r.cleanup(1,false,false);
 }
 static void wrapCancelled(){
  LimitRegression r=new LimitRegression(2,0);
  r.t.requestWrap(r.t.timer);r.t.cancel("stop");r.ended(STOPPED);
  require(!r.last.wrapped()&&r.a.closes==0&&r.input.fires==1,"immediate stop wins");
 }
 static void wrapFailed(){
  LimitRegression r=new LimitRegression(3,0);
  r.results(1);r.returned(1);r.t.requestWrap(r.t.timer);
  r.a.rejectNext=true;r.room(100);r.ended(FAILED);
  require(!r.last.wrapped()&&r.input.fires==1&&r.a.closes==0,"failed wrap cannot start or close");
 }
 static void staleMember(){
  LimitRegression r=new LimitRegression(3,1);
  r.results(1);r.returned(1);r.room(100);
  SystemClock.now+=50;r.frame(1,"COOP","GI_EMOJI_1","ROOM11");
  r.frame(0,"COOP","GI_EMOJI_1","ROOM11","CAPTAIN");
  // Leader's frame is fresh, partner's frame expires just as the request arrives.
  SystemClock.now+=1650;r.input.delay=1;
  r.frame(0,"COOP","GI_EMOJI_1","ROOM11","CAPTAIN","FIRE");
  r.expect(ARM,2);r.ended(FAILED);
  require(r.input.attempts==2&&r.input.fires==1,"reject expired partner observation");
 }
 static void storageFailure(){
  LimitRegression r=new LimitRegression(3,1);
  r.results(1);r.returned(1);r.room(100);
  r.a.rejectNext=true;r.room(100);r.ended(FAILED);
  require(r.input.attempts==1&&r.input.fires==1&&r.a.closes==0,"no tap without durable reservation");
 }
 static void uncertain(){
  LimitRegression r=new LimitRegression(3,1);
  r.results(1);r.returned(1);
  r.room(100);r.input.uncertain=true;r.room(100);r.expect(ARM,2);
  r.ended(FAILED);
  require(!r.last.limited()&&r.last.armed==2&&r.last.settled==1&&r.a.closes==0,"retain uncertain tap");
 }
 static final int SPIRIT=Battle.code(Battle.SPIRIT,1,0),EVO=Battle.code(Battle.EVO,2,10);
 void soloScreen(long delay,int code){
  SystemClock.now+=delay;
  frame(t.plan.leader,"SCROLL_FIRE","TARGET_"+code);
 }
 void targetRoom(long delay){targetRoom(delay,t.plan.level,t.plan.level,true);}
 void targetRoom(long delay,int captain,int member,boolean privateRoom){
  SystemClock.now+=delay;
  String access=privateRoom?"PRIVATE":"PUBLIC";
  frame(1,"COOP","GI_EMOJI_1","ADD_2","TARGET_"+member,access,"UI_BACK_YELLOW");
  frame(0,"COOP","GI_EMOJI_1","ADD_2","TARGET_"+captain,access,"CAPTAIN","FIRE","UI_BACK_YELLOW");
 }
 void rejected(){
  require(input.attempts==0&&input.fires==0&&a.report.journal.armed==0&&!t.timer.started(),"no challenge or reservation");
  ended(FAILED);
 }
 static void solo(int side,int target,int seen){
  LimitRegression r=new LimitRegression(new Battle(side,Battle.SOLO,target,""),1,0,false);
  require(!r.t.controls(1-side)&&r.t.pair==null,"solo controls only the requested account");
  r.soloScreen(1500,seen);
  require(r.input.attempts==0,"no solo start on the first frame");
  if(seen!=target){
   for(int k=0;k<6&&r.t.running;k++)r.soloScreen(100,seen);
   r.rejected();return;
  }
  r.soloScreen(100,seen);r.expect(ARM,1);
  require(r.input.fires==1&&r.t.phase==Tasks.FIGHT,"verified solo challenge");
  SystemClock.now+=1200;r.frame(side,"REWARD");r.expect(SETTLED,1);
  r.soloScreen(1200,seen);r.expect(RETURNED,1);r.ended(COMPLETE);
  require(r.input.fires==1&&r.input.bonusOpens==0&&r.input.bonusTaps==0&&r.a.closes==0,"solo finish");
 }
 static void teamRejected(int target,int captain,int member,boolean privateRoom){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,target,""),1,0,false);
  for(int k=0;k<12&&r.t.running;k++)r.targetRoom(k==0?1500:100,captain,member,privateRoom);
  r.rejected();
 }
 static void incompleteSoulRoom(boolean missingTitle){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,Battle.SOUL11,""),2,0,false);
  // Even if both defaults are already set, each side needs full evidence before round one.
  for(int k=0;k<12&&r.t.running;k++){
   SystemClock.now+=k==0?1500:100;
   r.frame(1,"COOP","GI_EMOJI_1","ADD_2",missingTitle?"":"ROOM11",missingTitle?"PRIVATE":"PUBLIC");
   r.frame(0,"COOP","GI_EMOJI_1","ADD_2","ROOM11","CAPTAIN","FIRE");
  }
  r.rejected();
 }
 int setupChecks(){return v.titleChecks+v.privateChecks+v.lockChecks+t.pair.fullRooms;}
 void unmarkedRoom(long delay,String obstruction){
  SystemClock.now+=delay;
  frame(1,"COOP","GI_EMOJI_1","ADD_2",obstruction);
  frame(0,"COOP","GI_EMOJI_1","ADD_2","CAPTAIN","FIRE");
 }
 static void continuedSoul(){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,Battle.SOUL11,""),2,0,false);
  r.room(1500);r.room(100);r.expect(ARM,1);
  int before=r.setupChecks();
  r.results(1);r.unmarkedRoom(1200,"");r.expect(RETURNED,1);
  for(String obstruction:new String[]{"OTHER_PAIR","ADD_1","CAPTAIN","UI_CONFIRM","ROOM_LEAVE","TREASURE","WIDE_I_ACCEPT"}){
   r.unmarkedRoom(100,"");
   r.unmarkedRoom(100,obstruction);
   require(r.t.phase==Tasks.ROOM&&r.input.fires==1&&r.input.accepts==0&&r.a.writes.isEmpty(),
       "a changed or covered seat cannot authorize continuation: "+obstruction);
  }
  r.unmarkedRoom(100,"");
  require(r.input.fires==1,"rebuild fresh observations after a banner");
  r.unmarkedRoom(100,"");r.expect(ARM,2);
  r.results(2);r.unmarkedRoom(1200,"");r.expect(RETURNED,2);
  require(r.input.fires==2&&r.t.pair.continuedRooms>=4&&r.setupChecks()==before,
      "continue soul 11 without rereading the first room markers");
  r.finishTeam();
 }
 static void wrongPartnerOnReturn(int target){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,target,""),2,0,false);
  r.targetRoom(1500);r.targetRoom(100);r.expect(ARM,1);
  r.results(1);r.targetRoom(1200);r.expect(RETURNED,1);
  // One good observation, then the returning member is no longer the original teammate.
  r.targetRoom(100);
  for(int i=0;i<3;i++){
   SystemClock.now+=100;
   r.frame(1,"COOP","GI_EMOJI_1","TARGET_"+target,"PRIVATE","OTHER_PAIR");
   r.frame(0,"COOP","GI_EMOJI_1","TARGET_"+target,"PRIVATE","CAPTAIN","FIRE");
  }
  require(r.t.phase==Tasks.ROOM&&r.input.fires==1&&r.a.writes.isEmpty(),"a different member blocks the next round");
  r.t.interrupt();r.ended(STOPPED);
 }
 void teamBanner(String from,int target){
  SystemClock.now+=100;
  // The invitation covers the title, but room and chat anchors are still visible.
  frame(1,"COOP","GI_EMOJI_1","PRIVATE","TARGET_"+t.plan.level,"I_ACCEPT","GEAR",from,"INVITE_"+target);
  frame(0,"COOP","GI_EMOJI_1","ADD_2","CAPTAIN","FIRE");
 }
 static void externalInRoom(int side,String obstruction){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,12,""),2,0,false);
  r.targetRoom(1500);
  SystemClock.now+=100;
  r.frame(1,"COOP","GI_EMOJI_1","TARGET_12","PRIVATE");
  r.frame(0,"COOP","GI_EMOJI_1","TARGET_12","PRIVATE","CAPTAIN"); // no FIRE yet
  require(r.t.gate.together(SystemClock.now),"prime both seats before the interruption");
  for(int k=0;k<3;k++){
   SystemClock.now+=100;
   r.frame(side,"COOP","GI_EMOJI_1","TARGET_12","PRIVATE",obstruction,"OTHER_CAPTAIN","INVITE_12");
   require(!r.t.gate.together(SystemClock.now)&&r.t.lanes[0].stable==0&&r.t.lanes[1].stable==0&&
       r.t.pair.roomAt[0]==0&&r.t.pair.roomAt[1]==0,"a banner invalidates both room observations");
   if(side==1)r.frame(0,"COOP","GI_EMOJI_1","TARGET_12","PRIVATE","CAPTAIN","FIRE");
   else r.frame(1,"COOP","GI_EMOJI_1","TARGET_12","PRIVATE");
  }
  r.targetRoom(100);
  require(r.t.running&&r.t.phase==Tasks.ROOM&&r.input.attempts==0&&r.input.accepts==0&&
      r.a.writes.isEmpty()&&!r.t.timer.started(),"wait through an unsolicited invitation and recheck the room");
  r.targetRoom(100);r.expect(ARM,1);
  require(r.input.fires==1&&r.input.accepts==0,"resume only after fresh room evidence");
 }
 static void externalAfterSettlement(){
  LimitRegression r=new LimitRegression(2,0);
  r.results(1);
  SystemClock.now+=1200;r.frame(1,"COOP","GI_EMOJI_1","ROOM11");
  SystemClock.now+=100;r.frame(1,"I_ACCEPT","OTHER_CAPTAIN","INVITE_11","COOP","GI_EMOJI_1","ROOM11");
  SystemClock.now+=100;r.frame(0,"COOP","GI_EMOJI_1","ROOM11","CAPTAIN","FIRE");
  require(r.t.running&&r.t.phase==Tasks.FIGHT&&r.t.results==1&&r.t.round==0&&r.a.writes.isEmpty()&&
      r.input.accepts==0&&r.input.fires==1,"preserve settlement but discard the covered member's return");
  SystemClock.now+=100;r.frame(1,"COOP","GI_EMOJI_1","ROOM11");r.expect(RETURNED,1);
  r.room(100);r.room(100);r.expect(ARM,2);
  require(r.input.fires==2&&r.input.renews==0,"resume without inventing a renewal");
 }
 static void externalTimeout(boolean stalled){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,12,""),2,0,false);
  r.t.pair.simulateRenewal=true;
  r.targetRoom(1500);r.targetRoom(100);r.expect(ARM,1);r.results(1);
  SystemClock.now+=1100;r.frame(0,"AGAIN","YES_BUTTON","CANCEL_BUTTON","DEFAULT_ON");
  SystemClock.now+=1200;
  long first=SystemClock.now;
  for(int second=0;second<15;second++){
   SystemClock.now=first+1000L*second;
   r.frame(1,"I_ACCEPT","GEAR",second%2==0?"OTHER_CAPTAIN":"OUR_CAPTAIN",second%2==0?"INVITE_12":"INVITE_10");
  }
  SystemClock.now=first+14999;r.frame(1,"I_ACCEPT","GEAR","OUR_CAPTAIN","INVITE_12");
  require(r.t.running&&r.t.pair.checks==16&&r.input.accepts==0&&r.a.writes.isEmpty(),
      "wait by elapsed time even after many mismatches");
  SystemClock.now=first+15000;
  if(stalled)r.a.watchdog.run();
  else r.frame(1,"I_ACCEPT","GEAR","OTHER_CAPTAIN","INVITE_12");
  r.ended(FAILED);
  require(r.input.accepts==0&&r.input.fires==1,"a single match cannot extend the blocked interval");
 }
 void initialFrame(long elapsed,String... labels)throws Exception{
  SystemClock.now+=elapsed;
  t.frameToken=t.generation;t.frameId=t.generationFrame;t.sampled=SystemClock.now;
  v.seen=Arrays.asList(labels);
  t.pair.process(1,SystemClock.now);
 }
 static void soloRecovery(String fault){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.SOLO,11,""),1,0,false);
  r.challenge(0,1500);
  SystemClock.now+=450;r.frame(0,"DUNGEON","OROCHI_FIRE",fault);
  if(fault.equals("WRONG_LEVEL")){r.rejected();return;}
  require(r.t.running&&r.input.attempts==0,"do not touch a covered or unknown solo screen");
  r.challenge(0,450);require(r.input.fires==0,"discard mixed solo evidence");
  r.challenge(0,450);r.expect(ARM,1);
  require(r.input.fires==1&&r.input.accepts==0,"resume only after two clear solo frames");
 }
 static void independentRecovery(String fault){
  LimitRegression r=independent(11,1);
  r.almostReady(0);
  SystemClock.now+=100;r.frame(1,"DUNGEON","OROCHI_FIRE",fault);
  if(fault.equals("WRONG_LEVEL")){r.rejected();return;}
  r.challenge(0,100);r.challenge(1,100);
  require(r.input.attempts==0,"a covered side blocks both initial challenges");
  r.challenge(1,100);r.expect(ARM,1);r.challenge(0,100);
  require(r.input.shots[0]==1&&r.input.shots[1]==1,"resume each side exactly once");
 }
 static void staleRoom(boolean team){
  LimitRegression r=new LimitRegression(new Battle(0,team?Battle.LOCAL:Battle.SOLO,11,""),1,0,false);
  if(team){r.room(1500);r.room(8000);}else{r.challenge(0,1500);r.challenge(0,8000);}
  require(r.input.attempts==0,"discard expired observations");
  if(team)r.room(100);else r.challenge(0,100);
  r.expect(ARM,1);require(r.input.fires==1,"two new frames can authorize challenge");
 }
 static void retryFirst(String fault)throws Exception{
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),2,0,false);
  r.t.phase=Tasks.PREP;
  Pairing p=r.t.pair;p.next(Pairing.Step.INCOMING,SystemClock.now);r.t.deadline=p.expires;
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  long original=p.banners[1].deadline();
  if(fault.equals("unknown"))r.input.uncertain=true;else r.input.delay=1301;
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  if(fault.equals("unknown")){
   r.ended(FAILED);require(!p.firstRetried&&r.input.accepts==1&&r.input.attempts==1,"never replay unknown delivery");return;
  }
  require(p.firstRetried&&r.t.running&&r.input.accepts==0&&r.input.attempts==1,"one retry for undelivered initial tap");
  if(fault.equals("expiry")){
   r.initialFrame(450,"WAIT");r.initialFrame(450,"WAIT");
   SystemClock.now=original+1;r.a.watchdog.run();r.ended(FAILED);
   require(r.input.attempts==1&&r.input.accepts==0,"no extended invitation window");return;
  }
  if(fault.equals("changed"))r.a.slots[0].id++;
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  require(r.input.attempts==1,"retry must rebuild evidence");
  if(fault.equals("changed")){r.ended(FAILED);return;}
  if(fault.equals("twice"))r.input.delay=1301;
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  if(fault.equals("twice")){
   r.ended(FAILED);require(r.input.attempts==2&&r.input.accepts==0,"only one retry");return;
  }
  require(r.input.attempts==2&&r.input.accepts==1&&r.t.phase==Tasks.ROOM&&r.input.fires==0,"resume verified invitation");
 }
 static void initialInvitation(boolean delayed)throws Exception{
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),2,0,false);
  r.t.phase=Tasks.PREP;
  r.t.pair.next(Pairing.Step.INCOMING,SystemClock.now);r.t.deadline=r.t.pair.expires;
  for(int i=0;i<9;i++)r.initialFrame(450,"I_ACCEPT","OTHER_CAPTAIN","INVITE_11");
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  r.initialFrame(450,"WAIT");
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_12");
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  require(r.t.running&&r.input.accepts==0&&r.input.fires==0,"first invitation must survive foreign or missing frames");
  if(delayed){
   SystemClock.now=r.t.pair.banners[1].deadline()-700;
   r.initialFrame(0,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
   r.input.delay=500;
  }
  r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  if(delayed){
   require(r.input.attempts==1&&r.input.accepts==0&&r.t.phase==Tasks.PREP,"invitation expires in Binder");
   r.a.watchdog.run();r.ended(FAILED);
  }else require(r.input.accepts==1&&r.t.phase==Tasks.ROOM&&r.input.fires==0,"verified first invitation arms only");
 }
 static void externalStageExpiry(){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,12,""),2,0,false);
  long stage=r.t.deadline;
  SystemClock.now=stage-500;r.frame(1,"I_ACCEPT","OTHER_CAPTAIN");
  require(r.t.running&&r.t.deadline==stage,"an external banner cannot restart the room timeout");
  SystemClock.now=stage+1;r.a.watchdog.run();r.rejected();
 }
 static void externalRunLimit(){
  LimitRegression r=new LimitRegression(3,1);
  r.results(1);r.returned(1);
  long limit=r.t.timer.deadline();
  SystemClock.now=limit-500;r.frame(1,"I_ACCEPT","OTHER_CAPTAIN");
  require(r.t.running&&r.t.timer.deadline()==limit,"an external banner cannot extend the run limit");
  SystemClock.now=limit;r.frame(1,"I_ACCEPT","OTHER_CAPTAIN");
  require(r.input.attempts==1&&r.input.accepts==0,"expire in the room without another challenge");
  r.cleanup(1,true,false);
 }
 static void teamRenewal(int target,boolean afterReturn){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,target,""),3,0,false);
  Pairing pair=r.t.pair;
  pair.simulateRenewal=true; // Simulate the game's controls after initial pairing in Preparation.
  r.targetRoom(1500);r.targetRoom(100);r.expect(ARM,1);
  int before=r.setupChecks();
  r.results(1);
  SystemClock.now+=1100;r.frame(0,"AGAIN","YES_BUTTON","CANCEL_BUTTON","DEFAULT_OFF");
  require(r.input.defaults==1&&r.input.renews==0,"select default invite before confirming");
  SystemClock.now+=1100;r.frame(0,"AGAIN","YES_BUTTON","CANCEL_BUTTON","DEFAULT_ON");
  require(pair.inviteChecked&&pair.step==Pairing.Step.RENEW&&r.input.renews==1,"captain confirms first renewal");
  SystemClock.now+=1200;
  if(afterReturn){
   r.unmarkedRoom(0,"");r.expect(RETURNED,1);
   require(r.setupChecks()==before,"a return alone needs no title check");
   for(int k=0;k<12;k++){
    SystemClock.now+=100;r.frame(0,"COOP","GI_EMOJI_1","ADD_2","CAPTAIN","FIRE","OTHER_PAIR");
   }
   require(r.t.running&&r.setupChecks()==before&&r.input.fires==1,
     "early captain return waits for acceptance without scanning or adopting the wrong seat");
  }
  for(int k=0;k<2;k++)r.teamBanner("OTHER_CAPTAIN",target);
  for(int k=0;k<2;k++)r.teamBanner("OUR_CAPTAIN",target==10?11:target-1);
  r.teamBanner("OUR_CAPTAIN",target);
  require(pair.checks==5&&r.input.accepts==0&&r.input.fires==1&&r.a.writes.isEmpty(),
    "covered room must route to verification, never authorize a return or a challenge");
  SystemClock.now+=100;r.frame(1,"WAIT");
  r.teamBanner("OUR_CAPTAIN",target);
  require(pair.checks==6&&r.input.accepts==0,"a missing banner breaks consecutive invitation matches");
  r.teamBanner("OUR_CAPTAIN",target);
  require(pair.awaitingGear&&!pair.automatic()&&r.input.accepts==1&&r.t.lanes[1].invited,"member selects default acceptance");
  if(afterReturn){
   r.unmarkedRoom(100,"OTHER_PAIR");
   require(r.setupChecks()==before&&r.input.fires==1,"wait for automatic preparation without a full room check");
  }
  pair.awaitingGear=false; // The actual prompt is dismissed by Pairing.waitForDismissal.
  require(pair.automatic(),"default acceptance complete");
  SystemClock.now+=1100;r.teamBanner("OUR_CAPTAIN",target);
  require(pair.checks==7&&r.a.writes.isEmpty()&&r.input.fires==1,"lingering banner is not a room");
  if(!afterReturn){r.unmarkedRoom(100,"");r.expect(RETURNED,1);}
  require(r.setupChecks()==before,"no setup checks during renewal");
  for(int n=2;n<=3;n++){
   r.unmarkedRoom(100,"");
   require(r.input.fires==n-1&&r.a.writes.isEmpty(),"wait for two fresh room observations");
   r.unmarkedRoom(100,"");r.expect(ARM,n);
   r.results(n);
   // Game rejoins automatically. If it asks again on the last round, decline.
   if(n==3&&afterReturn){SystemClock.now+=1100;r.invite();}
   if(n==3){
    SystemClock.now+=1200;
    r.frame(0,"COOP","GI_EMOJI_1","PRIVATE","TARGET_"+target,"CAPTAIN","FIRE");
    r.frame(1,"EXPLORATION_GOTO_SOUL_ZONE","I_ACCEPT","GEAR","OUR_CAPTAIN","INVITE_"+target);
    require(pair.checks==7&&r.t.phase==Tasks.FIGHT&&r.a.writes.isEmpty(),
      "final invitation neither accepted nor counted as a return to the map");
   }
   r.unmarkedRoom(1200,"");r.expect(RETURNED,n);
  }
  require(pair.continuedRooms>=8&&r.setupChecks()==before,"no repeat title, permission or full partner check after automatic renewal");
  require(r.t.phase==Tasks.FINISH&&r.input.cancels==(afterReturn?1:0),"no renewal after round three");
  r.targetRoom(1500);r.both(1100,"COOP","ROOM_LEAVE");
  require(r.input.exits==1&&r.t.lanes[0].exitConfirmed,"captain exits first");
  r.targetRoom(1200);r.both(1100,"COOP","ROOM_LEAVE");
  require(r.input.exits==2&&r.t.lanes[1].exitConfirmed,"member exits after captain");
  r.both(1100,"EXPLORATION_GOTO_SOUL_ZONE");r.both(100,"EXPLORATION_GOTO_SOUL_ZONE");
  r.ended(COMPLETE);
  require(r.last.returned==3&&r.input.fires==3&&r.input.defaults==1&&r.input.renews==1&&r.input.accepts==1,
    "three leader challenges, one explicit renewal, no fourth fight");
 }
 static void ownerDaily(int target,boolean cloneRunning){
  LimitRegression r=new LimitRegression();
  SystemClock.now=0x1_ffff_0000L;
  if(!cloneRunning)r.a.slots[1].id=r.a.slots[1].user=-1;
  r.launch(new Battle(0,Battle.SOLO,target==0?11:target,""),target==0?0:1,0,true,false);
  require(r.last.dailyMask()==1&&!r.t.controls(1)&&r.t.controls(0),"owner only through courtyard");
  if(target!=0){
   r.challenge(0,1500);r.challenge(0,100);r.expect(ARM,1);
   SystemClock.now+=1200;r.frame(0,"REWARD");r.expect(SETTLED,1);
   r.challenge(0,1200);r.expect(RETURNED,1);
  }
  require(r.t.phase==Tasks.HANA&&!r.t.controls(1),"no waiting for a clone");
  r.view(DailyFinish.View.MAP);r.view(DailyFinish.View.SCROLL);r.view(DailyFinish.View.BONUS);
  if(target==11){
   r.view(DailyFinish.View.GOLD);r.view(DailyFinish.View.RED);r.expect(BONUS_OFF,0);
  }
  r.view(DailyFinish.View.ENTRY);r.view(DailyFinish.View.CLAIM);r.view(DailyFinish.View.REWARD);
  r.view(DailyFinish.View.CLEAR);r.expect(HANA,0);
  r.view(DailyFinish.View.YARD);r.expect(HOME,0);r.ended(CLOSED);
  require(r.input.claims==1&&r.input.bonusTaps==(target==11?1:0)&&r.a.closes==1&&r.a.report.closed(0)
    &&!r.a.report.closed(1)&&!r.t.lanes[1].verified(),"only the owner received actions");
 }
 static void dailyMail(){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.SOLO,11,""),0,0,true);
  r.view(DailyFinish.View.PACKET);
  r.view(DailyFinish.View.MAIL_PROMPT,"MAX_CONFIRM"); // Generic confirmation without the mail text.
  require(r.input.packets==1&&r.input.mailConfirms==0,"open the packet, wait for mail wording");
  r.view(DailyFinish.View.MAIL_PROMPT,"DAILY_MAIL","MAX_CONFIRM");
  r.view(DailyFinish.View.ENTRY); // Brief yard before the reward overlay.
  r.view(DailyFinish.View.MAIL_REWARD);
  require(r.input.mailConfirms==1&&r.input.dismissals==1&&r.input.claims==0&&r.a.writes.isEmpty(),
    "mail receipt dismissed before Hana without recording a Hana claim");
  r.view(DailyFinish.View.SCROLL);r.view(DailyFinish.View.ENTRY);
  r.view(DailyFinish.View.CLAIM);r.view(DailyFinish.View.REWARD);r.view(DailyFinish.View.CLEAR);
  r.expect(HANA,0);r.view(DailyFinish.View.YARD);r.expect(HOME,0);r.ended(CLOSED);
  require(r.input.tappedMask==1&&r.input.claims==1&&r.input.dismissals==2&&r.a.report.has(0,RunReport.Fact.HANA_REWARD),
    "separate owner mail and Hana receipts");
 }
 // Exercise the real Tasks and cleanup path with only the screen interpreter isolated.
 static LimitRegression realmSession(boolean renew,int mask,int side,boolean dungeon,boolean hana){
  return realmSession(renew,mask,side,dungeon,hana,true);
 }
 static LimitRegression realmSession(boolean renew,int mask,int side,boolean dungeon,boolean hana,boolean close){
  return realmSession(renew,mask,side,dungeon,hana,close,true);
 }
 static LimitRegression realmSession(boolean renew,int mask,int side,boolean dungeon,boolean hana,boolean close,boolean foster){
  LimitRegression r=new LimitRegression();
  SystemClock.now=0x1_ffff_0000L;
  if(mask==1)r.a.slots[1].id=r.a.slots[1].user=-1;
  Battle b=new Battle(0,Battle.LOCAL,11,"");
  RunPlan base=(renew&&mask==3)||dungeon?new RunPlan("paired","三十轮",b,30,true,true,true,
     new String[]{"",""},new boolean[2],RunPlan.scope(0,900,"","",b)):
     RunPlan.dailyOnly("daily","只做日常",mask,RunPlan.dailyScope(0,900,"","",mask));
  RealmOptions.Rule rule=new RealmOptions.Rule(0,4,true);
  RealmOptions.Side option=new RealmOptions.Side(rule,rule,RealmOptions.FRIENDS,
      RealmOptions.N,0,false,false,RealmOptions.N,renew&&side==1,false);
  RunPlan p=base.withRealm(new RealmOptions(option,mask==3?option:RealmOptions.Side.OFF,true));
  PlanManager.Approval approval=new PlanManager.Approval(p,renew||hana,!renew&&close);
  if(renew)approval.renewal=RealmDue.create(p,side,"角色",foster,1,100,500,1).delivered();
  r.t.launch(approval);
  r.last=r.a.writes.remove();
  require(r.last.renewal()==renew&&r.last.total==(dungeon?30:0)&&r.last.dailyMask()==mask&&
     r.last.hanaRequested()==hana&&r.last.closeRequested()==close,"realm launch honors the notification scope");
  if(!renew){
   if(dungeon)r.both(50,"MAIN_SCROLL_CLOSE");
   require(r.t.phase==Tasks.DAILY,"daily jobs still start at the yard");
   r.both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE");r.both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE");
   r.both(1100,"YARD_PAGE","YARD_NO_TASKS");r.both(1100,"MAIN_SCROLL_CLOSE");r.expect(YARD,0);
  }
  require(r.t.phase==Tasks.REALM&&r.t.realm!=null&&(r.t.plan!=null)==dungeon&&(r.t.pair!=null)==dungeon&&
    r.t.controls(0)&&r.t.controls(1)==(mask==3)&&r.a.closes==0,"realm after daily and before battle or cleanup");
  return r;
 }
 static void realmTransition(boolean renew,int mask,int side,boolean foster){
  LimitRegression r=realmSession(renew,mask,side,false,false,true,foster);
  if(renew)require(r.last.title().equals(Battle.SIDES[side]+"结界检查"),"a check is not limited to the trigger");
  RealmFlow flow=r.t.realm;
  r.frame(side,"SCREEN");
  require(r.t.observed(side,RunReport.Fact.CARD_ACTIVE)&&r.t.observed(side,RunReport.Fact.FOSTER_SKIP),
    "the same account may record both timed outcomes regardless of the trigger");
  if(renew&&side==1)require(r.t.observed(side,RunReport.Fact.GROW_FILLED),"enabled training result");
  r.t.realmFinished(SystemClock.now);
  if(renew)r.expect(YARD,0);
  require(r.t.phase==Tasks.HANA&&r.t.realm==null&&r.a.closes==0,"return still needs fresh home proof");
  r.view(DailyFinish.View.YARD);r.expect(HOME,0);r.ended(CLOSED);
  require(flow.alerts.isEmpty(),"no failure alert after a normal realm visit");
  require(r.a.closes==1&&r.input.tappedMask==(renew?0:mask)&&r.input.fires==0&&r.input.claims==0&&
     r.a.report.has(side,RunReport.Fact.CARD_ACTIVE)&&r.a.report.has(side,RunReport.Fact.FOSTER_SKIP)&&
     r.a.report.has(side,RunReport.Fact.GROW_FILLED)==(renew&&side==1),"notification cannot trigger yard, battle or rewards");
 }
 // Keep the production watchdog, frame gate, journal and transitions; the
 // RealmFlow fixture below supplies only the screen interpreter's callbacks.
 private static RealmFlow expireRealm(LimitRegression r){
  Tasks t=r.t;
  RealmFlow flow=t.realm;
  int frame=t.generationFrame;
  SystemClock.now=t.deadline+1;r.a.watchdog.run();
  require(t.running&&t.phase==Tasks.REALM&&t.generationFrame!=frame&&t.realmRecovering,
    "realm timeout must invalidate old frames and leave one chance to return to the yard");
  long end=t.deadline;
  require(end==SystemClock.now+22000&&flow.alerts.isEmpty(),"one bounded recovery window, no early notification");
  t.accept(0,null,SystemClock.now,t.generation,frame);
  require(flow.frames==0&&r.a.writes.isEmpty(),"old frame cannot report recovery");
  SystemClock.now+=100;
  t.requestRealmRecovery(flow,SystemClock.now);t.advanced(SystemClock.now);
  require(t.deadline==end,"additional errors cannot renew recovery time");
  return flow;
 }
 static void incompleteCheck(boolean foster){
  LimitRegression r=realmSession(true,3,1,false,false,true,foster);
  r.frame(1,"SCREEN");
  require(r.t.observed(1,RunReport.Fact.CARD_ACTIVE)&&r.t.observed(1,RunReport.Fact.FOSTER_SKIP),"two timer receipts");
  r.t.realmFinished(SystemClock.now);
  r.ended(FAILED);
  require(r.a.closes==0&&r.input.fires==0&&r.input.claims==0&&r.a.report.has(1,RunReport.Fact.CARD_ACTIVE)
     &&!r.a.report.has(1,RunReport.Fact.GROW_SKIP),"missing growth result cannot close games or resume daily");
 }
 static void realmTimeout(boolean renew,boolean foster){
  LimitRegression r=realmSession(renew,3,1,false,!renew,true,foster);
  RealmFlow flow=r.t.realm;
  if(renew)require(!r.t.requestRealmRecovery(flow,SystemClock.now),"renewal never inherits a daily plan");
  else expireRealm(r);
  // No more frames arrive. The UI watchdog must terminate the run itself.
  SystemClock.now=r.t.deadline+1;r.a.watchdog.run();r.ended(FAILED);
  require(flow.alerts.equals(Collections.singletonList(false))&&r.a.closes==0&&
     r.input.fires==0&&r.input.claims==0&&r.t.prep==null,"stalled run alerts once without continuing");
  require(r.a.report.has(flow.failureSide(),flow.failureFact())&&!r.a.report.has(flow.failureSide(),RunReport.Fact.REALM_RESUMED),
    "terminal record keeps the affected side even if no new frame arrived");
  require(RunHistory.read(r.a).report.has(flow.failureSide(),flow.failureFact()),
    "live application must also see the terminal failure without reopening");
 }
 static void realmContinue(boolean dungeon){
  LimitRegression r=realmSession(false,dungeon?3:1,0,dungeon,true);
  RealmFlow flow=expireRealm(r);
  r.frame(0,"SCREEN");
  require(r.t.observed(0,flow.failureFact())&&r.t.observed(0,RunReport.Fact.REALM_RESUMED),
    "save realm failure and verified return before continuing");
  flow.atHome=true;
  r.t.realmFinished(SystemClock.now);
  require(r.t.realm==null&&flow.alerts.equals(Collections.singletonList(true))&&
    r.a.writes.isEmpty()&&r.input.fires==0&&r.a.closes==0,"resume without replaying daily or reopening the realm");
  require(!r.t.requestRealmRecovery(flow,SystemClock.now),"detached realm cannot restart recovery");
  if(dungeon){
   // The preparation fixture arms immediately, so ROOM proves preparation ran.
   require(r.t.prep!=null&&r.t.phase==Tasks.ROOM&&!r.t.timer.started(),"return to normal battle preparation");
   r.t.cancel("test complete");r.ended(STOPPED);
  }else{
   require(r.t.phase==Tasks.HANA&&r.t.prep==null,"daily-only recovery leads to Hana");
   r.view(DailyFinish.View.SCROLL);r.view(DailyFinish.View.ENTRY);
   r.view(DailyFinish.View.CLAIM);r.view(DailyFinish.View.REWARD);r.view(DailyFinish.View.CLEAR);
   r.expect(HANA,0);r.view(DailyFinish.View.YARD);r.expect(HOME,0);r.ended(CLOSED);
   require(r.a.closes==1&&r.input.claims==1&&r.a.report.has(0,flow.failureFact()),"preserve failure through normal cleanup");
  }
  require(flow.alerts.size()==1&&r.a.report.has(0,RunReport.Fact.REALM_RESUMED),
    "later completion or cancellation cannot revoke an actual resumption or re-announce the alert");
 }
 static void partialAfterRecovery(boolean close){
  LimitRegression r=realmSession(false,3,0,false,true,close);
  RealmFlow flow=expireRealm(r);
  r.frame(0,"SCREEN");
  require(r.t.observed(0,flow.failureFact())&&r.t.observed(0,RunReport.Fact.REALM_RESUMED),"resume verified");
  flow.atHome=true;r.t.realmFinished(SystemClock.now);
  r.view(DailyFinish.View.PACKET);r.view(DailyFinish.View.MAIL_PROMPT,"DAILY_MAIL","MAX_CONFIRM");
  r.view(DailyFinish.View.MAIL_REWARD);r.view(DailyFinish.View.ENTRY);
  r.view(DailyFinish.View.CLAIM);r.view(DailyFinish.View.REWARD);
  Arrays.fill(r.v.open,false);Arrays.fill(r.v.scores,45);
  r.view(DailyFinish.View.CLEAR);r.both(200,"UI_BACK_YELLOW");
  r.expect(HANA,0);r.expect(HANA,1);
  require(r.a.closes==0,"partial cannot close before both home");
  r.view(DailyFinish.View.YARD);r.expect(HOME,0);
  require(r.a.closes==(close?1:0),"45/100 after recovery honors close choice");
  r.ended(close?PARTIAL_CLOSED:PARTIAL);
  require(!r.a.message.contains("日常已完成")&&!r.a.message.contains("宝箱已开启"),"no misleading success message");
  RunReport report=RunReport.decode(r.a.report.encode());
  require(report!=null&&report.has(0,RunReport.Fact.REALM_RESUMED)&&!report.journal.successful()&&
     report.journal.hanaProgress(0)==45&&report.journal.hanaProgress(1)==45&&
     report.closed(0)==close&&report.closed(1)==close,"retain both scores, recovery and close receipts");
  require(r.input.mailConfirms==2&&r.input.claims==2&&r.input.fires==0,"one receipt each, no battles");
 }
 static void realmLastStep(){
  LimitRegression r=realmSession(false,1,0,false,false,false);
  RealmFlow flow=expireRealm(r);
  r.frame(0,"SCREEN");
  require(r.t.observed(0,flow.failureFact())&&r.t.observed(0,RunReport.Fact.REALM_RESUMED),"verified recovery");
  flow.atHome=true;r.t.realmFinished(SystemClock.now);r.ended(COMPLETE);
  require(r.a.report.has(0,RunReport.Fact.REALM_RESUMED)&&flow.alerts.equals(Collections.singletonList(true))
    &&r.input.fires==0&&r.input.claims==0&&r.a.closes==0,"last step alert without extra actions");
 }
 static void realmGuard(String fault){
  LimitRegression r=realmSession(false,3,0,true,true);
  RealmFlow flow=expireRealm(r);
  if(fault.equals("late"))SystemClock.now=r.t.deadline+1;
  r.frame(0,"SCREEN");
  flow.atHome=!fault.equals("unverified");
  if(fault.equals("slowPower")||fault.equals("cancel")){
   require(r.t.observed(0,flow.failureFact())&&r.t.observed(0,RunReport.Fact.REALM_RESUMED),
     "interpreter verified the yard before a slow final check");
  }
  if(fault.equals("display"))r.a.slots[1].id++;
  if(fault.equals("user"))r.a.slots[1].user++;
  // Reading power/keyguard state can block. Recheck the frame and session afterwards.
  if(fault.equals("slowPower"))r.a.onPower=()->SystemClock.now+=1400;
  if(fault.equals("changedQueue"))r.a.onPower=()->r.a.queue++;
  boolean cancel=fault.equals("cancel");
  if(cancel)r.t.interrupt();
  r.t.realmFinished(SystemClock.now);
  r.a.watchdog.run();
  require(!r.t.running,"ineligible recovery must stop: "+fault);
  r.ended(cancel?STOPPED:FAILED);
  if(cancel)require(r.a.report.has(0,flow.failureFact())&&!r.a.report.has(0,RunReport.Fact.REALM_RESUMED),
    "cancel before handoff preserves the failure without claiming continuation");
  if(!cancel)require(r.a.report.has(0,flow.failureFact())&&!r.a.report.has(0,RunReport.Fact.REALM_RESUMED)&&
     !RunHistory.read(r.a).report.has(0,RunReport.Fact.REALM_RESUMED),"failed handoff must not claim a resumption");
  require(flow.alerts.equals(cancel?Collections.emptyList():Collections.singletonList(false))&&
    r.t.prep==null&&r.input.fires==0&&r.a.closes==0,"invalid recovery cannot continue: "+fault);
 }
 static void realmRecognition(){
  LimitRegression r=realmSession(false,1,0,false,true);
  RealmFlow flow=r.t.realm;
  flow.throwOnFrame=true;r.frame(0,"SCREEN");
  require(r.t.running&&r.t.realm==flow&&flow.exceptions==1&&flow.alerts.isEmpty(),
    "an interpreter exception is routed to the current realm, never directly to cleanup");
  r.t.cancel("test complete");r.ended(STOPPED);
 }
 static void savedDaily(int mask,boolean cloneRunning,boolean hana,boolean close){
  LimitRegression r=new LimitRegression();
  SystemClock.now=0x1_ffff_0000L;
  if(!cloneRunning)r.a.slots[1].id=r.a.slots[1].user=-1;
  RunPlan p=RunPlan.dailyOnly("daily","只做日常",mask,RunPlan.dailyScope(0,r.a.slots[1].user,"","",mask));
  r.t.launch(new PlanManager.Approval(p,hana,close));
  r.last=r.a.writes.remove();
  require(r.last.status==ACTIVE&&r.last.mode==1&&r.last.level==0&&r.last.total==0&&r.last.dailyMask()==mask&&
    r.last.hanaRequested()==hana&&r.last.closeRequested()==close,"saved daily journal and finish options");
  require(r.t.phase==Tasks.DAILY&&r.t.controls(0)&&r.t.controls(1)==(mask==3)&&
    r.t.plan==null&&r.t.pair==null&&!r.t.bonusPending(),"saved daily begins without a battle");
  r.both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE");
  require(r.input.tappedMask==0,"daily-only first frame");
  r.both(100,"MAIN_SCROLL_CLOSE","YARD_NOTE");
  require(r.input.tappedMask==mask,"daily-only two-frame confirmation");
  r.both(1100,"YARD_PAGE","YARD_NO_TASKS");
  r.both(1100,"MAIN_SCROLL_CLOSE");r.expect(YARD,0);
  if(hana||close){
   require(r.t.phase==Tasks.HANA&&!r.t.bonusPending(),"skip preparation and bonus cleanup");
   if(hana){
    r.view(DailyFinish.View.SCROLL);r.view(DailyFinish.View.ENTRY);
    r.view(DailyFinish.View.CLAIM);r.view(DailyFinish.View.REWARD);r.view(DailyFinish.View.CLEAR);
    r.expect(HANA,0);if(mask==3)r.expect(HANA,1);
   }
   require(r.a.closes==0,"no close before yard confirmation");
   r.view(DailyFinish.View.YARD);r.expect(HOME,0);
  }
  r.ended(close?CLOSED:COMPLETE);
  require(r.t.prep==null&&!r.t.timer.started()&&r.input.attempts==0&&r.input.fires==0&&
    r.input.bonusOpens==0&&r.input.bonusTaps==0,"saved daily never prepares, fights or changes bonuses");
  require(r.input.tappedMask==mask&&r.input.claims==(hana?Integer.bitCount(mask):0)&&
    r.a.closes==(close?1:0),"daily input limited to participants");
  for(int i=0;i<2;i++){
   boolean participating=(mask&(1<<i))!=0;
   require(r.a.report.has(i,RunReport.Fact.YARD_EMPTY)==participating&&
     r.a.report.journal.chestOpened(i)==(participating&&hana)&&
     r.a.report.closed(i)==(participating&&close),"daily results by account");
  }
 }
 static void dailyEvo(){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,EVO,""),1,0,true);
  r.targetRoom(1500);
  require(r.input.attempts==0,"one room observation cannot authorize a challenge");
  r.targetRoom(100);r.expect(ARM,1);
  require(r.input.fires==1&&r.t.phase==Tasks.FIGHT,"private kirin room challenge");
  r.results(1);r.targetRoom(1200);r.expect(RETURNED,1);
  require(r.t.phase==Tasks.FINISH,"daily kirin leaves the room before rewards");
  r.targetRoom(1500);r.both(1100,"ROOM_LEAVE");
  r.both(1500,"MAIN_SCROLL_CLOSE");r.both(100,"MAIN_SCROLL_CLOSE");
  require(r.input.exits==1&&r.t.phase==Tasks.HANA&&!r.t.bonusPending(),"no snake cleanup after kirin");
  r.view(DailyFinish.View.SCROLL);r.view(DailyFinish.View.BONUS);
  r.view(DailyFinish.View.ENTRY);r.view(DailyFinish.View.CLAIM);r.view(DailyFinish.View.REWARD);
  r.view(DailyFinish.View.CLEAR);r.expect(HANA,0);r.expect(HANA,1);
  r.view(DailyFinish.View.YARD);r.expect(HOME,0);r.ended(CLOSED);
  require(r.input.bonusOpens==0&&r.input.bonusTaps==0&&r.input.claims==2&&r.input.fires==1,"kirin daily action counts");
  for(int i=0;i<2;i++)require(!r.a.report.has(i,RunReport.Fact.BONUS_OFF)&&r.a.report.closed(i),"no false bonus receipt");
 }
 // Preparation provides two distinct, already verified cards. All subsequent
 // room, unlock, deploy and ready decisions go through the production Lane.
 static LimitRegression squads(int rounds){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),rounds,0,false);
  r.cards();return r;
 }
 void cards(){
  t.pair.simulateRenewal=true;
  t.prep.groups=new int[]{1,2};t.prep.numbers=new int[]{2,3};
  for(int i=0;i<2;i++){
   require(!t.lanes[i].formationApplied,"a new task cannot inherit the previous formation");
   t.prep.squads[i]=t.prep.numbers[i];
  }
 }
 void lockRoom(int delay,int locked){
  SystemClock.now+=delay;
  frame(1,"COOP","GI_EMOJI_1","ROOM11","ADD_2",(locked&2)!=0?"LOCKED":"UNLOCKED");
  frame(0,"COOP","GI_EMOJI_1","ROOM11","ADD_2","CAPTAIN","FIRE",(locked&1)!=0?"LOCKED":"UNLOCKED");
 }
 void startTeam(int n,int selectMask){
  int before=input.fires;
  lockRoom(1500,3);
  if(selectMask!=0)lockRoom(1100,3^selectMask);
  require(input.fires==before&&a.writes.isEmpty(),"unlock or one observation cannot start a challenge");
  lockRoom(100,3^selectMask);expect(ARM,n);
  require(input.fires==before+1&&t.phase==Tasks.FIGHT,"leader starts only after both accounts are ready");
 }
 void formation(int side,boolean select,boolean ready){
  List<String> expected=new ArrayList<>();
  if(select){
   SystemClock.now+=1100;frame(side,"PREP_ICON","READY");
   SystemClock.now+=1100;frame(side,"FORMATION","OTHER_GROUP");
   String group="GROUP_"+(side+1),card="CARD_"+(side+2);
   SystemClock.now+=1100;frame(side,"FORMATION",group,card);
   require(input.lineup.get(side).size()==3,"one matching card frame is insufficient");
   SystemClock.now+=100;frame(side,"FORMATION",group,card);
   SystemClock.now+=1100;frame(side,"FORMATION",group,card,"SELECTED");
   require(!t.lanes[side].formationApplied,"deploy alone does not authorize reuse");
   Collections.addAll(expected,"unlock","open",side==0?"group@332":"group@395",
     side==0?"card@411":"card@531","deploy");
  }
  SystemClock.now+=1100;
  if(ready){
   frame(side,"PREP_ICON",side==0?"READY":"PREPARE_HIGHLIGHT");
   expected.add("ready");
  }else frame(side,"AUTO_STARTED");
  List<String> actual=input.lineup.get(side);
  require(actual.equals(expected),"formation side "+side+" round "+(t.round+1)+": "+actual+" expected "+expected);
  require(t.lanes[side].formationApplied==(!select||ready),"per-account ready receipt");
  actual.clear();
 }
 void teamRound(int n,int selectMask,int readyMask,boolean automatic){
  startTeam(n,selectMask);
  for(int i=0;i<2;i++)formation(i,(selectMask&(1<<i))!=0,(readyMask&(1<<i))!=0);
  results(n);
  // The renewal UI is covered by teamRenewal. Here the stand-in reports its outcome.
  t.pair.inviteChecked=true;t.pair.acceptChecked=automatic;
  returned(n);
 }
 void finishTeam(){
  int fires=input.fires;
  require(t.phase==Tasks.FINISH&&t.results==t.total,"finish the prescribed rounds");
  room(1500);both(1100,"ROOM_LEAVE");both(1500,"SOUL_MAP");both(100,"SOUL_MAP");
  ended(COMPLETE);
  require(input.fires==fires&&input.lineup.get(0).isEmpty()&&input.lineup.get(1).isEmpty(),"no challenge or formation edit during exit");
 }
 static void thirtyRounds(){
  LimitRegression r=squads(30);
  r.teamRound(1,3,3,true);
  require(r.v.titleChecks>=2&&r.v.privateChecks>=2&&r.t.pair.fullRooms>=2&&r.v.lockChecks>=2,
      "verify the room, pair and selected lineups on entry");
  int before=r.setupChecks();
  // Alternate which side still needs READY, including rounds with no ready screen.
  for(int n=2;n<=30;n++)r.teamRound(n,0,n%4,true);
  require(r.setupChecks()==before&&r.t.pair.continuedRooms>=29*4,
      "29 automatic rounds keep checking both seats without rescanning the room or locks");
  r.finishTeam();
  require(r.setupChecks()==before&&r.input.exits==1,"automatic exit needs no permission label");
  require(r.input.shots[0]==30&&r.input.shots[1]==0&&r.last.returned==30,"exactly 30 captain starts");
 }
 static void missingReady(int side){
  LimitRegression r=squads(3);
  r.teamRound(1,3,3^(1<<side),true);
  r.teamRound(2,1<<side,3,true); // Only the account missing its receipt redeploys.
  r.teamRound(3,0,3,true);r.finishTeam();
 }
 static void lostRenewal(){
  LimitRegression r=squads(4);
  r.teamRound(1,3,3,true);r.teamRound(2,0,3,false);
  int access=r.v.privateChecks,title=r.v.titleChecks,rooms=r.t.pair.fullRooms;
  r.teamRound(3,3,1,true); // Interrupted renewal invalidates both earlier confirmations.
  require(r.v.privateChecks>access&&r.v.titleChecks>title&&r.t.pair.fullRooms>rooms,
      "lost renewal must restore all room checks");
  r.teamRound(4,2,3,true);r.finishTeam();
 }
 static void lostRenewalDuringDispatch(){
  LimitRegression r=squads(2);
  r.teamRound(1,3,3,true);
  r.unmarkedRoom(100,"");
  r.a.onCommit=()->r.t.pair.acceptChecked=false;
  r.unmarkedRoom(100,"");r.expect(ARM,2);r.ended(FAILED);
  require(r.input.fires==1,"a lost renewal cannot authorize a challenge after reservation");
 }
 static void restartTeam(){
  LimitRegression r=squads(2);
  r.teamRound(1,3,3,true);r.t.interrupt();r.ended(STOPPED);
  // Reuse the very same Tasks and Lane instances on restart and after completion.
  for(int i=0;i<2;i++){
   r.launch(new Battle(0,Battle.LOCAL,11,""),2,0,false,false);r.cards();
   int access=r.v.privateChecks,title=r.v.titleChecks;
   r.teamRound(1,3,3,true);r.teamRound(2,0,3,true);r.finishTeam();
   require(r.v.privateChecks>access&&r.v.titleChecks>title,"restart after cancellation or finish needs fresh verification");
  }
  require(r.input.fires==5,"no extra starts across cancellation and restart");
 }
 static void lockConflict(){
  LimitRegression r=squads(2);
  SystemClock.now+=1500;
  r.frame(0,"COOP","GI_EMOJI_1","ROOM11","LOCKED"); // Wrong seat.
  r.frame(1,"COOP","GI_EMOJI_1","ROOM11","LOCKED","OTHER_PAIR");
  require(r.input.lineup.get(0).isEmpty()&&r.input.lineup.get(1).isEmpty(),"do not unlock an unverified room");
  for(int n=1;n<=2;n++){
   // The member was ready, then its latest observation became ambiguous.
   for(int k=0;k<2;k++){
    SystemClock.now+=100;
    r.frame(1,"COOP","GI_EMOJI_1","ROOM11","UNLOCKED");
   }
   for(int k=0;k<3;k++){
    SystemClock.now+=100;
    r.frame(1,"COOP","GI_EMOJI_1","ROOM11","LOCKED","UNLOCKED");
    r.frame(0,"COOP","GI_EMOJI_1","ROOM11","UNLOCKED","CAPTAIN","FIRE");
   }
   require(r.input.fires==n-1&&r.a.writes.isEmpty()&&r.input.lineup.get(0).isEmpty()&&r.input.lineup.get(1).isEmpty(),
     "ambiguous lock never authorizes unlock or challenge on entry or after interrupted renewal");
   r.teamRound(n,3,3,false);
  }
  r.finishTeam();
 }
 static void unexpectedFormation(){
  LimitRegression r=squads(3);
  r.teamRound(1,3,3,true);r.startTeam(2,0);
  SystemClock.now+=1100;r.frame(1,"FORMATION","READY","PREP_ICON");
  r.ended(FAILED);
  require(r.input.fires==2&&r.input.lineup.get(1).isEmpty(),"unexpected preset panel stops without tapping it");
 }
 static LimitRegression independent(int level,int rounds){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.BOTH,level,""),rounds,1,false);
  require(r.t.pair==null&&r.t.gate==null,"no team invitation or gate for independent battles");
  return r;
 }
 void challenge(int side,long wait){
  SystemClock.now+=wait;
  if(t.plan.orochi())frame(side,"DUNGEON","OROCHI_FIRE");
  else frame(side,"SCROLL_FIRE","TARGET_"+t.plan.level);
 }
 void almostReady(int first){
  challenge(first,450);challenge(1-first,50);challenge(1-first,100);
  require(input.fires==2*t.round&&a.writes.isEmpty(),"both accounts need two fresh challenge frames");
 }
 void firstSolo(int first,int n){
  almostReady(first);challenge(first,100);expect(ARM,n);
  require(input.shots[first]==n&&input.shots[1-first]==n-1,"only the current frame is dispatched");
  require(a.report.has(first,RunReport.Fact.SOLO_STARTED)&&!a.report.has(1-first,RunReport.Fact.SOLO_STARTED),"per-account dispatch receipt");
  require(a.report.settled(0)==n-1&&a.report.settled(1)==n-1,"old win receipts retired");
 }
 void soloReturn(int side){
  challenge(side,1200);challenge(side,100);
  require(a.report.has(side,RunReport.Fact.SOLO_RETURNED),"returning account recorded");
 }
 void completeBoth(int n){
  firstSolo(1,n);challenge(0,100);
  require(input.shots[0]==n&&input.shots[1]==n,"one tap for each account");
  results(n);
  soloReturn(0);
  require(t.round==n-1&&a.writes.isEmpty(),"both accounts must return");
  soloReturn(1);expect(RETURNED,n);
 }
 static void earlySolo(){
  LimitRegression r=independent(SPIRIT,2);
  r.challenge(0,100);r.challenge(1,100);
  r.firstSolo(0,1);
  r.frame(1,"VICTORY"); // This account did not start yet.
  r.challenge(0,1200);r.challenge(0,100);
  require(r.input.fires==1&&r.a.report.settled(1)==0,"no duplicate challenge or unearned reward");
  r.frame(0,"TREASURE");SystemClock.now+=1200;r.frame(0,"VICTORY");
  SystemClock.now+=1200;r.frame(0,"REWARD");
  r.soloReturn(0);r.challenge(0,100);
  require(r.a.report.returned(0)==1&&r.t.round==0&&r.t.results==0&&r.input.fires==1,"one account may finish first");
  require(!r.t.needs(0,SystemClock.now),"pause capture on the waiting account");
  r.challenge(1,100);require(r.input.fires==1,"stale preflight is not reused");
  r.challenge(1,100);require(r.input.shots[1]==1,"second account starts on its own screens");
  SystemClock.now+=1200;r.frame(1,"REWARD");r.expect(SETTLED,1);
  r.soloReturn(1);r.expect(RETURNED,1);
  r.completeBoth(2);r.ended(COMPLETE);
  require(r.input.fires==4&&r.input.renews==0&&r.input.exits==0&&r.input.bonusTaps==0,"two independent rounds");
 }
 static void partialLimit(boolean expiredInTransit){
  LimitRegression r=independent(EVO,2);
  r.firstSolo(1,1);
  if(expiredInTransit){
   SystemClock.now=r.t.timer.deadline()-100;
   r.challenge(0,0);r.input.delay=50;r.challenge(0,50);
   require(r.input.attempts==2&&r.t.running,"expiry blocks second tap without stopping the first battle");
  }
  SystemClock.now+=1200;r.frame(1,"REWARD");r.soloReturn(1);
  if(!expiredInTransit){
   SystemClock.now=r.t.timer.deadline();r.challenge(0,0);
  }
  r.ended(STOPPED);
  require(r.input.fires==1&&r.a.report.returned(1)==1&&r.a.report.settled(0)==0,"partial receipt preserved");
  require(r.last.armed==1&&r.last.returned==0&&!r.last.limited(),"do not retract a dispatched challenge");
 }
 static void dualLimit(boolean unused){
  LimitRegression r=independent(11,2);
  if(unused){
   r.completeBoth(1);
   SystemClock.now=r.t.timer.deadline()-700;
   r.almostReady(0);r.a.writeDelay=50;r.challenge(0,50);
   r.expect(ARM,2);r.expect(LIMIT_BEFORE_TAP,1);
  }else{
   r.firstSolo(0,1);r.challenge(1,100);SystemClock.now=r.t.timer.deadline();
   r.results(1);r.soloReturn(1);r.soloReturn(0);r.expect(RETURNED,1);r.expect(LIMIT,1);
  }
  r.ended(COMPLETE);
  require(r.input.fires==2&&r.last.limited()&&r.a.report.returned(1)==1,"limit after a verified round");
 }
 static void rejectDual(boolean team){
  LimitRegression r=independent(EVO,1);
  r.almostReady(0);
  r.frame(0,"I_ACCEPT","UI_CONFIRM","SCROLL_FIRE","TARGET_"+EVO);
  r.frame(1,"AGAIN","YES_BUTTON","CANCEL_BUTTON","SCROLL_FIRE","TARGET_"+EVO);
  require(r.input.renews==0&&r.input.cancels==0&&r.input.attempts==0,"no invitation handling");
  if(team)r.targetRoom(100);
  else for(int i=0;i<6&&r.t.running;i++){
   r.challenge(0,100);r.frame(1,"SCROLL_FIRE","TARGET_"+(EVO-1));
  }
  r.rejected();
 }
 static void dualStale(){
  LimitRegression r=independent(SPIRIT,1);
  r.challenge(1,500);r.challenge(1,100);
  r.challenge(0,1500);r.input.delay=51;r.challenge(0,100);
  r.expect(ARM,1);r.ended(FAILED);
  require(r.input.attempts==1&&r.input.fires==0,"stale other account during dispatch");
 }
 static void dualInterrupted(boolean cancel){
  LimitRegression r=independent(SPIRIT,1);
  r.firstSolo(1,1);
  if(cancel)r.a.onPower=r.t::interrupt;else r.input.uncertain=true;
  r.challenge(0,100);r.ended(cancel?STOPPED:FAILED);
  require(r.input.fires==(cancel?1:2)&&!r.a.report.has(0,RunReport.Fact.SOLO_STARTED),"do not confirm a cancelled or unknown tap");
 }
 static void dualReservation(boolean displayChange){
  LimitRegression r=independent(SPIRIT,1);
  r.almostReady(0);
  if(displayChange)r.a.onCommit=()->r.a.slots[1].id++;
  else r.a.rejectNext=true;
  r.challenge(0,100);
  if(displayChange)r.expect(ARM,1);
  r.ended(FAILED);
  require(r.input.attempts==0&&r.input.fires==0,"storage and both displays must remain valid");
 }
 // Watchdog, screen-off and worker can all stop a run. Only the first stop records and reports.
 static void staleDialog(int kind){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),1,0,false);
  Tasks t=r.t;
  t.phase=Tasks.PREP;t.manual=true;t.prep.automatic=false;
  int version=t.generationFrame;
  Queue<Runnable> pending=new ArrayDeque<>();
  r.a.work=pending::add;
  t.submitPrep(t.prep,version,t::arm);
  t.submitPrep(t.prep,version,t::arm);
  require(pending.size()==2&&t.phase==Tasks.PREP,"UI must not arm directly");
  if(kind==1)t.pausePrep("paused");
  if(kind==2)t.interrupt();
  if(kind==3)t.cancel("stopped");
  if(kind==4)r.a.visible=false;
  if(kind==5)t.prep=new Preparation(t,t.plan);
  if(kind==6){r.a.visible=false;t.onHidden();r.a.visible=true;}
  pending.remove().run();int changed=t.generationFrame;pending.remove().run();
  require(t.generationFrame==changed&&r.input.fires==0,"a stale dialog cannot arm twice or fire");
  require(kind==0?t.phase==Tasks.ROOM:t.phase==Tasks.PREP,"ignore superseded choices");
  require(t.running==(kind!=3),"a queued command cannot undo cancellation");
 }
 static void frameInput(boolean swipe,int delay)throws Exception{
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),1,0,false);
  Tasks t=r.t;
  t.frameToken=t.generation;t.frameId=t.generationFrame;t.sampled=SystemClock.now-500;
  int[] points=swipe?new int[]{410,536,410,335,380}:new int[]{640,300};
  r.input.delay=delay;
  boolean sent=t.input(0,()->true,points);
  require(sent==(delay<800)&&r.input.tappedMask==(sent?1:0),"recheck ordinary input after queue, swipe="+swipe);
 }
 static void snapshotPause(boolean interrupted){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),1,0,false);
  Tasks t=r.t;t.phase=Tasks.PREP;t.manual=false;t.prep.automatic=false;
  t.frameToken=t.generation;t.frameId=t.generationFrame;
  if(interrupted)t.interrupt();
  int before=t.generationFrame;
  int captured=t.pauseSnapshot(t.prep,"snapshot");
  require(t.manual&&t.generationFrame==before+(interrupted?0:1),"at most one pause for a frame");
  require(interrupted?captured==-1:t.liveDialog(t.prep,captured),"do not reauthorize interrupted snapshots");
  require(t.pauseSnapshot(t.prep,"repeat")==-1,"one choice per snapshot");
 }
 static void blockedFire(){
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),2,0,false);
  // The ordinary fixture sends x=801, outside the APK's challenge area.
  r.v.limits.put("FIRE",TapArea.centers(1179,602,81,74,81,74).limit("FIRE"));
  r.room(1500);r.room(100);
  require(r.t.phase==Tasks.ROOM&&r.a.writes.isEmpty()&&r.input.attempts==0,
    "out-of-bounds fire cannot reserve a round or send input");
 }
 static void blockedIndependentFire(){
  LimitRegression r=independent(11,1);
  r.v.limits.put("OROCHI_FIRE",TapArea.centers(1122,572,131,124,110,59).limit("OROCHI_FIRE"));
  r.almostReady(0);r.challenge(0,100);r.challenge(1,100);
  require(r.t.phase==Tasks.ROOM&&r.a.writes.isEmpty()&&r.input.attempts==0,
    "neither solo challenge may arm on an out-of-bounds target");
 }
 static void blockedAccept()throws Exception{
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),2,0,false);
  r.t.phase=Tasks.PREP;
  Pairing p=r.t.pair;p.next(Pairing.Step.INCOMING,SystemClock.now);r.t.deadline=p.expires;
  r.v.limits.put("I_ACCEPT",TapArea.centers(113,225,63,280,63,72).limit("I_ACCEPT"));
  for(int n=0;n<3;n++)r.initialFrame(450,"I_ACCEPT","OUR_CAPTAIN","INVITE_11");
  require(p.checks==3&&r.input.attempts==0&&r.t.phase==Tasks.PREP,"verified name cannot override tap bounds");
 }
 static void doubleStop(){
  LimitRegression r=new LimitRegression(3,1);
  r.t.cancel("first stop");
  r.ended(STOPPED);
  int generation=r.t.generation;
  r.t.stop("second stop");
  require(generation==r.t.generation,"second stop cannot invalidate the next start");
  require(!r.t.running&&"first stop".equals(r.a.message)&&r.a.writes.isEmpty(),"second stop must not overwrite the first");
 }
 // A run that enabled the soul timer bonus and stops before wrap-up must say so.
 static void bonusLeftOn(){
  for(boolean pressed:new boolean[]{false,true}){
   LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),1,0,true);
   require(r.t.prep!=null&&r.t.bonusPending(),"orochi daily keeps bonus pending");
   r.t.prep.bonusPressed[1]=pressed;
   r.t.cancel("任务已停止");
   require(r.a.message.contains("御魂计时加成可能仍开启")==pressed,"bonus warning only when this run enabled it "+pressed);
  }
  LimitRegression r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),1,0,true);
  r.t.prep.enabling=0;
  r.t.cancel("任务已停止");
  require(r.a.message.contains("御魂计时加成"),"stop while enabling must warn");
  r=new LimitRegression(new Battle(0,Battle.LOCAL,11,""),1,0,true);
  Preparation earlier=r.t.prep;earlier.bonusPressed[0]=true;
  r.t.cancel("任务已停止");r.ended(STOPPED);
  r.a.writes.clear();
  r.t.launch(new PlanManager.Approval(null,false)); // next run stops before its own preparation
  r.t.prep=earlier;
  r.t.cancel("任务已停止");
  require(!r.a.message.contains("御魂计时加成"),"an earlier run's bonus cannot warn on the next run");
 }
 // The session can end between launch and the worker. The run must not stay marked running.
 static void inactiveBeforeWorker(){
  Main a=new Main();
  a.active=false;
  Battle p=new Battle(0,Battle.LOCAL,11,"");
  RunPlan plan=new RunPlan("test","test",p,1,false,false,false,new String[]{"",""},new boolean[2],
    RunPlan.scope(0,900,"","",p),new int[2],new int[2],0);
  a.bot.launch(new PlanManager.Approval(plan,false));
  require(!a.bot.running&&a.message!=null&&a.message.contains("画面已结束"),"inactive session cannot leave a run running");
 }
 static void courtyardBonus()throws Exception{
  Vision v=new Vision();
  Preparation duo=new Preparation(null,new Battle(0,Battle.LOCAL,11,""));
  v.seen=Arrays.asList("LANTERN");
  duo.checkBonus(0,100,v);
  v.seen=Collections.emptyList();
  duo.checkBonus(1,200,v);
  require(duo.presses==0,"other courtyard visible but exploration missing");
  v.seen=Arrays.asList("LANTERN");
  duo.checkBonus(1,2300,v);
  require(duo.presses==0,"stale exploration evidence");
  duo.checkBonus(0,2400,v);
  duo.checkBonus(0,3600,v);duo.checkBonus(0,3800,v);
  require(duo.presses==1&&!duo.bonusPressed[0],"wait for both panels");
  duo.checkBonus(1,3900,v);
  duo.checkBonus(0,4000,v);
  require(duo.presses==3&&duo.bonusPressed[0],"verified pair can enable");
  Preparation solo=new Preparation(null,new Battle(0,Battle.SOLO,11,""));
  solo.checkBonus(0,100,v);
  require(solo.presses==1,"owner does not wait for absent clone");
 }
 static void lostFire(boolean both){
  LimitRegression r=new LimitRegression(3,0);
  r.room(14200);
  require(r.t.running&&r.input.fires==1,"do not stop an early return");
  if(both){
   r.room(850);r.ended(FAILED);
   require(r.input.fires==1&&r.a.message.contains("未重复开战"),"do not retry an uncertain fire");
  }else{
   SystemClock.now+=850;r.frame(1,"WAIT");r.frame(0,"COOP","GI_EMOJI_1","ROOM11","CAPTAIN","FIRE");
   require(r.t.running&&r.input.fires==1,"one room cannot prove a missed challenge");
   r.results(1);r.returned(1);
  }
 }
 static void coveredResult(){
  LimitRegression r=new LimitRegression(3,0);
  r.results(1);long stage=r.t.deadline;
  SystemClock.now+=1200;r.frame(1,"I_ACCEPT");
  SystemClock.now+=13000;r.frame(1,"REWARD");
  require(r.t.running&&r.t.deadline==stage&&r.input.accepts==0,"obstruction pauses only the settlement tap budget");
  r.returned(1);
 }
 static void slowResult(){
  LimitRegression r=new LimitRegression(3,1);
  long start=SystemClock.now,limit=r.t.timer.deadline(),before=r.t.deadline;
  r.results(1);
  require(r.t.deadline>before&&r.t.deadline<=start+270000&&r.t.timer.deadline()==limit,"bounded stage allowance");
  long progressed=r.t.deadline;
  for(int i=0;i<5;i++)r.both(1300,"REWARD");
  require(r.t.running&&r.t.deadline==progressed&&r.t.results==1&&r.a.writes.isEmpty(),"repeated results count once");
  r.both(5500,"REWARD");r.ended(FAILED);
  require(r.input.fires==1&&r.a.message.contains("结算画面"),"settlement wait is bounded");
 }
 public static void main(String[] args)throws Exception{
  partialAfterRecovery(false);partialAfterRecovery(true);
  realmTransition(false,1,0,true);realmTimeout(false,true);
  for(boolean foster:new boolean[]{true,false}){
   realmTransition(true,1,0,foster);realmTransition(true,3,0,foster);realmTransition(true,3,1,foster);
   realmTimeout(true,foster);incompleteCheck(foster);
  }
  realmContinue(false);realmContinue(true);realmRecognition();realmLastStep();
  for(String fault:new String[]{"unverified","late","display","user","slowPower","changedQueue","cancel"})realmGuard(fault);
  courtyardBonus();
  dailyMail();
  savedDaily(1,false,true,true);savedDaily(1,true,true,true);
  for(boolean hana:new boolean[]{false,true})for(boolean close:new boolean[]{false,true})savedDaily(3,true,hana,close);
  for(int level:new int[]{0,11,SPIRIT,EVO})for(boolean clone:new boolean[]{false,true})ownerDaily(level,clone);
  new LimitRegression(0,0);
  new LimitRegression(new Battle(0,Battle.LOCAL,11,""),0,0,true,true);
  for(int score:new int[]{-1,0,55,99,100}){
   LimitRegression partial=new LimitRegression(1,0);
   partial.v.open[1]=false;partial.v.scores[1]=score;
   partial.results(1);partial.returned(1);partial.cleanup(1,false,false);
  }
  LimitRegression split=new LimitRegression(1,0);
  split.results(1);split.returned(1);split.cleanup(1,false,false,true);
  noLimit();midFight();beforeTap(false);beforeTap(true);renewalExpires();expiresInRoom();
  for(String fault:new String[]{"I_ACCEPT","WIDE_I_ACCEPT","WIDE_UI_CONFIRM"}){
   externalInRoom(0,fault);externalInRoom(1,fault);
  }
  externalAfterSettlement();
  initialInvitation(false);initialInvitation(true);
  for(String fault:new String[]{"I_ACCEPT","WIDE_I_ACCEPT","UI_CONFIRM","UNKNOWN_LEVEL","WRONG_LEVEL"})soloRecovery(fault);
  for(String fault:new String[]{"WIDE_I_ACCEPT","WIDE_UI_CONFIRM","UNKNOWN_LEVEL","WRONG_LEVEL"})independentRecovery(fault);
  staleRoom(false);staleRoom(true);
  for(String fault:new String[]{"ok","changed","expiry","twice","unknown"})retryFirst(fault);
  externalTimeout(false);externalTimeout(true);externalStageExpiry();externalRunLimit();
  staleMember();storageFailure();uncertain();
  wrapUp(0);wrapUp(1);wrapUp(2);wrapCancelled();wrapFailed();
  wrapDuringDispatch(true);wrapDuringDispatch(false);
  solo(1,SPIRIT,SPIRIT);solo(0,EVO,EVO);
  solo(1,SPIRIT,Battle.code(Battle.SPIRIT,2,0));solo(0,EVO,Battle.code(Battle.EVO,2,9));
  teamRejected(EVO,EVO,Battle.code(Battle.EVO,1,10),true);
  teamRejected(EVO,Battle.code(Battle.EVO,2,9),EVO,true);
  teamRejected(EVO,EVO,EVO,false);dailyEvo();teamRenewal(EVO,false);teamRenewal(EVO,true);
  for(int target:new int[]{10,12,13}){
   teamRejected(target,target,11,true);
   teamRejected(target,target==13?10:target+1,target,true);
   teamRejected(target,0,target,true);
   teamRejected(target,target,target,false);
   wrongPartnerOnReturn(target);
   teamRenewal(target,false);teamRenewal(target,true);
  }
  incompleteSoulRoom(false);incompleteSoulRoom(true);continuedSoul();lostRenewalDuringDispatch();
  thirtyRounds();missingReady(0);missingReady(1);lostRenewal();restartTeam();lockConflict();unexpectedFormation();
  earlySolo();partialLimit(false);partialLimit(true);dualLimit(false);dualLimit(true);
  rejectDual(false);rejectDual(true);dualStale();dualInterrupted(false);dualInterrupted(true);
  dualReservation(false);dualReservation(true);
  for(int mode=0;mode<7;mode++)staleDialog(mode);
  snapshotPause(false);snapshotPause(true);
  for(boolean swipe:new boolean[]{false,true}){frameInput(swipe,799);frameInput(swipe,800);}
  blockedFire();blockedIndependentFire();blockedAccept();
  doubleStop();bonusLeftOn();inactiveBeforeWorker();
  lostFire(true);lostFire(false);slowResult();coveredResult();
  System.out.println("Tasks time-limit, wrap-up and dungeon flow passed (163 offline scenarios)");
 }
}

// The fixture supplies frame labels and locations. The production GEAR branch,
// frame eligibility, confirmation state and press() run through Tasks.accept.
final class GearRegression extends Preparation {
 final LimitRegression run;
 final Main a;
 final boolean[] ready=new boolean[2],geared=new boolean[2],wasCurrent=new boolean[2];
 final String[] rows=new String[2];
 final TouchTargets.Confirmation confirmation=new TouchTargets.Confirmation();
 boolean gearConfirmed,contractConfirmed,checkGear;
 long earliest;
 int cy=256;
 static int scenarios;

 GearRegression(boolean contract){
  this(new LimitRegression(new Battle(0,Battle.LOCAL,11,""),2,0,false),contract);
 }
 private GearRegression(LimitRegression r,boolean contract){
  super(r.t,r.t.plan);
  run=r;a=r.a;
  t.phase=Tasks.PREP;t.prep=this;
  action=GEAR;side=0;gearConfirmed=contract;
  scenarios++;
 }
 /* Gear handler */
 boolean verifyRow(int i,boolean selected){throw new AssertionError("unexpected reselect");}
 void transition(int task,int slot){throw new AssertionError("unexpected completion");}

 void frame(String dialog,int delay,int x,int y,boolean visible,int taps){
  SystemClock.now+=delay;
  run.v.gearOK=new Point(x,y);
  run.frame(side,dialog,"SC_PRESET","CANCEL_BUTTON",visible?"UI_CONFIRM":"WAIT");
  require(t.running&&t.phase==Tasks.PREP&&t.prep==this,dialog+" stopped during confirmation");
  require(run.input.deliveries[0]==taps&&run.input.deliveries[1]==0,
    dialog+" expected "+taps+" tap(s), got "+Arrays.toString(run.input.deliveries));
 }
 void show(String dialog,int taps){frame(dialog,450,755,423,true,taps);}

 static void exercise(boolean contract){
  String dialog=contract?"SC_CONTRACT":"GEAR_PROMPT";
  GearRegression g=new GearRegression(contract);
  g.show(dialog,0);
  g.frame(dialog,450,755,423,false,0); // Loss of UI_CONFIRM breaks the pair.
  g.show(dialog,0);
  g.show(dialog,1);
  require(g.gearConfirmed&&g.contractConfirmed==contract,dialog+" incorrect latch");
  g.show(dialog,1);
  g.show(dialog,1); // Both samples are past the post-tap delay.
  g.frame(dialog,3000,755,423,true,1);
  g.show(dialog,1);

  g=new GearRegression(contract);
  g.show(dialog,0);
  g.frame(dialog,1650,759,419,true,1);
  require(g.run.input.lastX==759&&g.run.input.lastY==419,dialog+" must use second location");

  for(int[] delta:new int[][]{{450,5,0},{450,0,-5},{1651,0,0},{0,0,0}}){
   g=new GearRegression(contract);
   g.show(dialog,0);
   int x=755+delta[1],y=423+delta[2];
   g.frame(dialog,delta[0],x,y,true,0);
   g.frame(dialog,450,x,y,true,1);
  }
  g=new GearRegression(contract);
  g.show(dialog,0);
  g.cy=376; // Different selected preset, same confirmation button.
  g.show(dialog,0);
  g.show(dialog,1);
 }

 public static void main(String[] args){
  exercise(false);
  exercise(true);
  GearRegression g=new GearRegression(false);
  g.run.v.limits.put("UI_CONFIRM",TapArea.centers(643,345,231,320,179,66).limit("UI_CONFIRM"));
  g.frame("SC_GEAR",450,805,423,true,0);
  g.frame("SC_GEAR",450,805,423,true,0);
  g.show("SC_GEAR",0);
  g.show("SC_GEAR",1);
  g.show("SC_CONTRACT",1);
  g.show("SC_CONTRACT",2);
  g.show("SC_CONTRACT",2);
  g.show("SC_CONTRACT",2);
  require(g.gearConfirmed&&g.contractConfirmed,"both confirmations must latch");
  System.out.println("Gear and contract confirmation passed ("+scenarios+" offline scenarios)");
 }
}

class SystemClock {static long now;static long elapsedRealtime(){return now;}}
class Log {
 static void i(String tag,String text){}
 static void w(String tag,String text,Throwable t){}
 static void e(String tag,String text,Throwable t){
  if(!(t instanceof RealmFlow.ReadFailure))throw new AssertionError(text,t);
 }
}
class Surface {void writeToParcel(Parcel p,int flags){throw new AssertionError();}}
class PanelLease {static final int BEGIN=9,PULSE=10,PROBE=12;}
class Parcel {
 final Queue<Integer> ints=new ArrayDeque<>();
 static Parcel obtain(){return new Parcel();}
 void writeInt(int v){ints.add(v);}
 int readInt(){return ints.remove();}
 int dataAvail(){return ints.size()*4;}
 void readException(){}
 String result;
 String readString(){return result;}
 void recycle(){}
}
class IBinder {
 final int[] launched={0,900};
 int targetScreen(int i){return 101+i;}
 int leader,delay,attempts,fires,renews,cancels,bonusOpens,bonusTaps,claims,exits;
 int defaults,accepts,fortunes,bags,receipts,tappedMask;
 int packets,mailConfirms,dismissals;
 final int[] shots=new int[2];
 final List<List<String>> lineup=Arrays.asList(new ArrayList<>(),new ArrayList<>());
 boolean uncertain,independent,lostReply;
 // This deliberately does not execute the command or interact with Android.
 final int[] deliveries=new int[2];
 int lastX,lastY;
 void run(String... args){
  int side=Integer.parseInt(args[2])-101;
  deliveries[side]++;
  tappedMask|=1<<side;
  lastX=Integer.parseInt(args[4]);lastY=Integer.parseInt(args[5]);
  switch(lastX){
   case 43:bonusOpens++;break;
   case 53:if(Integer.parseInt(args[5])==326)packets++;break;
   case 741:if(Integer.parseInt(args[5])==423)mailConfirms++;break;
   case 255:if(Integer.parseInt(args[5])==430)dismissals++;break;
   case 871:fortunes++;break;
   case 640:if(lastY==687)receipts++;if(lastY==692)bags++;break;
   case 801:
    require(independent||side==leader,"leader only");shots[side]++;fires++;break;
   case 802:require(side==leader,"leader sends renewal");renews++;break;
   case 803:cancels++;break;
   case 804:bonusTaps++;break;
   case 805:claims++;break;
   case 806:exits++;break;
   case 807:require(side==leader,"captain's checkbox");defaults++;break;
   case 714:case 808:require(side!=leader,"member only");accepts++;break;
   case 809:lineup.get(side).add("unlock");break;
   case 810:lineup.get(side).add("open");break;
   case 811:lineup.get(side).add("deploy");break;
   case 812:lineup.get(side).add("ready");break;
   case 813:lineup.get(side).add("lock");break;
   case 89:lineup.get(side).add("group@"+args[5]);break;
   case 410:lineup.get(side).add("card@"+args[5]);break;
  }
 }
 boolean transact(int op,Parcel in,Parcel out,int flags)throws IOException{
  require(op==3||op==5,"unexpected operation "+op);
  int i=in.readInt();
  boolean timed=op==3&&in.dataAvail()==32;
  if(timed)attempts++;
  SystemClock.now+=delay;delay=0;
  String result="";
  /* Bridge tap */
  if(lostReply)throw new IOException("no reply after input");
  out.result=timed&&uncertain?"unknown":result;
  return true;
 }
}
class Main implements SharedPreferences,SharedPreferences.Editor {
 static final String TAG="CourtyardCompanion";
 final Tasks bot=new Tasks(this);
 final Vision screen=new Vision();
 final IBinder bridge=new IBinder();
 final Slot[] slots={new Slot(0),new Slot(1)};
 class Slot {int id,user;Slot(int i){id=bridge.targetScreen(i);user=bridge.launched[i];}}
 int queue,closes,writeDelay;
 boolean active=true,visible=true,testing,opening,disposed,closing,rejectNext;
 Runnable onCommit,onPower;
 boolean canAutomate(){
  if(onPower!=null){Runnable block=onPower;onPower=null;block.run();}
  return true;
 }
 /* Main dispatch */
 final Main ui=this,auto=this,login=this,frames=this,names=this,tasks=this,hot=this;
 DailyRules activeRules=DailyRules.DEFAULT;
 DailyRules rules(){return activeRules;}
 java.util.concurrent.Executor work=Runnable::run;
 void post(Runnable r){r.run();}
 Runnable watchdog;
 void postDelayed(Runnable r,int delay){watchdog=r;} // Advance manually in the timeout scenario.
 void setText(String s){}
 void start(int mask){}
 String message;
 void note(String s){message=s;}
 void note(String s,RunSteps.Notice state){note(s);}
 void taskEnded(String msg,RunJournal.Status status){note(msg);}
 boolean busy(){return false;}
 Vision vision(){return screen;}
 Main reader(){return this;}
 void releaseIfIdle(){}
 void finishGames(Tasks source,DailyFinish end,String msg){
  require(source==bot&&bot.phase==Tasks.SHUTDOWN&&end.authorized(SystemClock.now),"shutdown authority");
  require(writes.size()==1,"HOME before shutdown");
  closes++;bot.finishShutdown(msg,end.dailyMask);
 }
 final Queue<RunJournal> writes=new ArrayDeque<>();
 RunReport report;
 String staged;
 public SharedPreferences getSharedPreferences(String k,int mode){return this;}
 public String getString(String k,String def){return def;}
 public Editor edit(){return this;}
 public Editor remove(String k){throw new AssertionError();}
 public Editor putString(String key,String value){staged=value;return this;}
 public boolean commit(){
  if(rejectNext){rejectNext=false;return false;}
  if(onCommit!=null){Runnable block=onCommit;onCommit=null;block.run();}
  SystemClock.now+=writeDelay;writeDelay=0;
  RunReport next=RunReport.decode(staged);
  require(next!=null&&next.detailed(),"readable account results");
  if(report==null||!report.journal.encode().equals(next.journal.encode()))writes.add(next.journal);
  report=next;return true;
 }
 public void apply(){throw new AssertionError();}
}
// Realm interaction has its own production-flow suite. Never enter it in battle-only fixtures.
class RealmFlow {
 static final class ReadFailure extends RuntimeException {}
 final List<Boolean> alerts=new ArrayList<>();
 final int side;
 int frames,exceptions;
 boolean atHome,throwOnFrame;
 RealmFlow(Tasks t,int mask,RealmDue due,long now){
  require(t.config.realm.enabled()&&t.config.dailyMask()==mask,"unexpected realm");
  side=due==null?0:due.side;
  failure=due!=null&&!due.foster?RunReport.Fact.CARD_FAILED:RunReport.Fact.FOSTER_FAILED;
 }
 final RunReport.Fact failure;
 boolean needs(int side,long now){return true;}
 void step(int side,long now){frames++;if(throwOnFrame)throw new ReadFailure();}
 void recognitionFailed(long now){exceptions++;}
 boolean recovered(){return atHome;}
 int failureSide(){return side;}
 RunReport.Fact failureFact(){return failure;}
 void announce(boolean continued){alerts.add(continued);}
 void close(){}
 String progress(){return "检查结界";}
}
class PlanManager {
 static class Approval {
  RealmDue renewal;
  final RunPlan plan;
  final int rounds,minutes,dailyMask;
  final boolean hana,closeGames;
  RunSteps steps;
  Approval(RunPlan p,boolean owner){
   plan=p;rounds=p==null?1:p.rounds;minutes=p==null?0:p.minutes;
   dailyMask=p==null?(owner?1:3):p.dailyMask();
   hana=closeGames=owner||p!=null&&p.daily;
  }
  Approval(RunPlan p,boolean hana,boolean close){
   plan=p;rounds=p.rounds;minutes=p.minutes;dailyMask=p.dailyMask();
   this.hana=hana;this.closeGames=close;
   steps=new RunSteps(p.name,p.battle,rounds,minutes,true,p.daily,hana,close,true);
  }
  boolean consume(Tasks t){return true;}
 }
}
class Pairing {
 enum Step { INCOMING, JOINED, RENEW }
 final int captain=0;
 long notBefore,expires,joiningUntil;
 int stable,errors;
 boolean awaitingGear,skipTapped,readyConfirmed;
 final Main a;
 void stop(String why){t.stop(why);}
 Step step;
 int member=1;
 boolean inviteChecked,acceptChecked;
 final Battle plan;
 final Tasks t;
 boolean simulateRenewal,firstRetried;
 final Renewal.Banner[] banners={new Renewal.Banner(),new Renewal.Banner()};
 final long[] roomAt=new long[2];
 int checks,fullRooms,continuedRooms;
 Pairing(Tasks t,RunPlan p){this.t=t;a=t.a;plan=p.battle;}
 void begin(int token){}
 boolean autoTeam(){return plan.autoTeam();}
 boolean capture(int id,long now){return id==1;}
 boolean room(int id,long now,boolean ok){
  fullRooms++;
  boolean verified=ok&&!t.v.has("OTHER_PAIR");
  roomAt[id]=verified?now:0;
  return verified;
 }
 boolean continuedRoom(int id,boolean ready){
  continuedRooms++;
  return ready&&!t.v.has("OTHER_PAIR","ADD_1");
 }
 boolean current(){return true;}
 boolean valid(){return true;}
 boolean automatic(){return !simulateRenewal||inviteChecked&&acceptChecked&&!awaitingGear;}
 boolean waitForDismissal(int id,long now){return false;}
 // Synthetic labels stand in for Pairing's pixel and OCR checks. Actual Tasks
 // decides when to call them, and its timed dispatcher sends the mock taps.
 boolean inviteReady()throws Exception{
  if(!simulateRenewal)return true;
  if(t.v.has("DEFAULT_OFF"))t.lanes[plan.leader].renewTap("default invite",new Point(807,42));
  inviteChecked=t.v.has("DEFAULT_ON");
  return inviteChecked;
 }
 /* Invitation flow */
 void resetRoom(boolean continued){step=null;Arrays.fill(roomAt,0);}
}
class Preparation {
 final Tasks t;
 final Battle plan;
 final int[] tries=new int[2],lastBonus={-1,-1};
 final long[] waitUntil=new long[2],explorationSeen=new long[2];
 final boolean[] bonusPressed=new boolean[2],bonusReady=new boolean[2],bonusOpen=new boolean[2];
 int presses;
 boolean press(int i,int x,int y)throws Exception{presses++;return true;}
 volatile int enabling=-1;
 /* Bonus gate */
 final Object[] squads=new Object[2];
 int[] groups,numbers;
 static final int NAV=0;
 final int token;
 boolean automatic=true;
 Preparation(Tasks t,Battle b){this.t=t;plan=b;token=t==null?0:t.generation;}
 String gearSummary(){return "";}
 boolean valid(){return true;}
 void run(int action,int side){
  SystemClock.now+=70000;
  require((t.pair!=null)==plan.autoTeam(),"only automatic teams own an invitation session");
  automatic=plan.kind!=Battle.FRIEND;
  t.arm();
 }
 void hold(String msg,boolean first){throw new AssertionError(msg);}
 void menu(){throw new AssertionError();}
 boolean readyForFrame(int i,long now){return false;}
 void handle(int side,long now)throws Exception{throw new AssertionError();}
}
class Point {final int x,y;Point(int x,int y){this.x=x;this.y=y;}}
class Vision {
 static class Icon {
  TapArea taps=TapArea.centers(0,0,1280,720,1,1);
  Icon rgb=this;int cols(){return 1;}int rows(){return 1;}}
 Map<String,Icon> icons=new HashMap<>();
 List<String> seen;
 DailyFinish.View view;
 void load(ByteBuffer ignored){}
 boolean blockedBy(String... labels){for(String k:labels)if(has(k,"WIDE_"+k))return true;return false;}
 int titleChecks,privateChecks,lockChecks;
 boolean has(String... labels){
  for(String s:labels){
   if("LOCKED".equals(s)||"UNLOCKED".equals(s))lockChecks++;
   if(seen.contains(s))return true;
  }
  return false;
 }
 final Map<String,TapArea> limits=new HashMap<>();
 /* Tap limits */
 Point gearOK;
 int controlLight(String key){return has(key)?180:0;}
 int targetLevel(int floor){return level();}
 ArrayList<Integer> presetRows(){throw new AssertionError("unexpected row scan");}
 boolean onlyPreset(int y,ArrayList<Integer> rows){throw new AssertionError();}
 Point rowButton(int y){throw new AssertionError();}
 /* Gear dialogs */
 Point find(String key){
  if(!has(key))return null;
  Icon icon=new Icon();
  if(limits.containsKey(key))icon.taps=limits.get(key);
  icons.put(key,icon);
  if(gearOK!=null){
   if(key.equals("UI_CONFIRM"))return gearOK;
   if(key.equals("CANCEL_BUTTON"))return new Point(gearOK.x-230,gearOK.y);
  }
  switch(key){
   case "I_ACCEPT":return new Point(714,42);
   case "MAX_CONFIRM":return new Point(741,423);
   case "LOCKED":return new Point(809,45);
   case "PREP_ICON":case "PRESET":case "PRESET_WIT_NUMBER":return new Point(810,45);
   case "FORMATION":case "PRESET_ENSURE":return new Point(811,45);
   case "READY":case "PREPARE_HIGHLIGHT":return new Point(812,45);
   case "UNLOCKED":return new Point(813,45);
  }
  return new Point(key.equals("FIRE")||key.equals("SCROLL_FIRE")||key.equals("OROCHI_FIRE")?801:key.equals("YES_BUTTON")?802:key.equals("CANCEL_BUTTON")?803:45,45);
 }
 boolean soul11Room(){titleChecks++;return has("ROOM11");}
 boolean privateRoom(){privateChecks++;return has("ROOM11","PRIVATE")&&!has("PUBLIC");}
 int scrollLevel(int level){return has("TARGET_"+level)?level:0;}
 boolean scrollRoom(int level,Main reader){titleChecks++;return !has("I_ACCEPT")&&has("TARGET_"+level);}
 String scrollFire(int level){return has("SCROLL_FIRE")?"SCROLL_FIRE":null;}
 boolean fireEnabled(){return has("FIRE");}
 boolean exitPrivateRoom(boolean member){privateChecks++;return has("COOP");}
 boolean dailyYard(){return has("MAIN_SCROLL_CLOSE");}
 Point dailyNote(){
  if(!dailyYard()||blockedBy("UI_CONFIRM","I_ACCEPT","UI_REWARD"))return null;
  return has("SHIFTED_NOTE")?new Point(104,109):find("YARD_NOTE");
 }
 boolean dailyTabLit(){return has("YARD_PAGE")&&!has("SPECIAL_TAB");}
 boolean yardInactive(){return false;}
 boolean yardCanClaim(){return has("YARD_COMPLETE_TASKS");}
 boolean fortuneBagVisible(){return has("SIGN_BAG");}
 Point fortuneBagContinue(){return has("SIGN_BAG")&&!has("UI_CONFIRM","UI_REWARD","FADING")?new Point(640,692):null;}
 boolean fortuneCover(){return has("FORTUNE","PARTIAL_SIGN");}
 Point dailyFortuneClose(){return has("FORTUNE")?new Point(871,107):null;}
 boolean maxLevelExtraction(){return has("VERIFIED_EXTRACTION");}
 Point cardPackSkip(){return has("VERIFIED_SKIP")?new Point(1198,50):null;}
 Point cardPackClose(){return has("CARD_RESULT")&&!blockedBy("I_ACCEPT","AD_CLOSE_RED","UI_REWARD","UI_CONFIRM")?new Point(1186,74):null;}
 Point rightmostSixStar(){return has("VERIFIED_SIX")?new Point(927,511):null;}
 Point leaveRoomConfirm(){return has("ROOM_LEAVE")?new Point(806,42):null;}
 int[] scores={100,100};
 boolean[] open={true,true};
 int hanaSide;
 int hanaProgress(){return scores[hanaSide];}
 boolean hanaChestOpen(){return open[hanaSide];}
 DailyFinish.View finishView(DailyFinish end,int side){
  hanaSide=side;
  if(view==DailyFinish.View.MAIL_PROMPT&&!has("DAILY_MAIL"))return DailyFinish.View.UNKNOWN;
  return view;
 }
 Point dailyPacket(){return view==DailyFinish.View.PACKET?new Point(53,326):null;}
 Point courtyardTree(){return new Point(41,41);}
 Point recoveryTree(){
  return has("TREE")||view==DailyFinish.View.MAP?courtyardTree():null;
 }
 boolean recoveryYard(){return dailyYard()&&!has("UI_CONFIRM","I_ACCEPT");}
 Point dailyScroll(){return new Point(42,42);}
 Point yardBonus(){return new Point(43,43);}
 int soulBonusState(){return 0;}
 Point soulBonusEnable(){return new Point(873,359);}
 Point soulBonusToggle(){return new Point(804,42);}
 Point hanaEntry(){return new Point(44,44);}
 Point hanaTaskTab(){return new Point(45,45);}
 Point hanaClaim(){return new Point(805,45);}
 boolean picker(){return false;}
 boolean dungeon(){return has("DUNGEON");}
 int level(){return has("UNKNOWN_LEVEL")?0:has("WRONG_LEVEL")?12:11;}
 int group(boolean battle){
  require(battle&&has("FORMATION"),"expected formation picker");
  if(has("OTHER_GROUP"))return 0;
  if(has("GROUP_1"))return 1;
  if(has("GROUP_2"))return 2;
  throw new AssertionError("unexpected formation lookup");
 }
 int numberedFormation(Object squad,int n){
  require(Integer.valueOf(n).equals(squad)&&has("CARD_"+n),"wrong account's preset");
  return 256+120*(n-1);
 }
 int formationScroll(int n){throw new AssertionError();}
 boolean battleSelected(int pos){
  require(has("CARD_"+(1+(pos-256)/120)),"wrong selected row");
  return has("SELECTED");
 }
}
