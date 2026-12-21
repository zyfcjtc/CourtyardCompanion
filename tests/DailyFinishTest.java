package dev.y700.duallab;

import static dev.y700.duallab.DailyFinish.Action.*;
import static dev.y700.duallab.DailyFinish.View.*;

final class DailyFinishTest {
 static final Object BINDER=new Object();
 static int checks;
 static void check(boolean ok,String label){
  if(!ok)throw new AssertionError(label);
  checks++;
 }
 static DailyFinish start(boolean hana,boolean close){
  return new DailyFinish(hana,close,0,3,12,BINDER,0,105,900,106);
 }
 static void twice(DailyFinish d,int side,DailyFinish.View view,long at,DailyFinish.Action result){
  boolean open=view==CLEAR;
  check(d.observe(side,view,at,open?100:-1,open)==WAIT,"first "+view);
  check(d.observe(side,view,at+450,open?100:-1,open)==result,"second "+view+" expected "+result);
 }
 static void packet(DailyFinish d,int side,long at,DailyFinish.Action result){
  check(d.observe(side,PACKET,at,-1,false,53,326)==WAIT,"first packet");
  check(d.observe(side,PACKET,at+450,-1,false,55,325)==result,"second packet expected "+result);
 }
 static void dailyMail(){
  DailyFinish d=new DailyFinish(true,true,3,3,12,BINDER,0,105,900,106);
  for(int side=0;side<2;side++)twice(d,side,BONUS,100,SHOW_BONUS);
  twice(d,0,RED,1500,HIDE_BONUS);
  check(!d.canCheckPacket(0),"wait for both bonuses");
  packet(d,0,2500,WAIT);
  twice(d,1,RED,2600,HIDE_BONUS);
  check(d.canCheckPacket(0)&&d.canCheckPacket(1),"check each lane after bonuses");
  packet(d,0,3200,OPEN_PACKET);
  twice(d,1,ENTRY,3200,ENTER); // No packet on this side.
  check(d.awaitingMailPrompt(0)&&!d.awaitingMailPrompt(1)&&!d.canCheckPacket(0)&&!d.canCheckPacket(1),"lane-local prompt");
  d.refused(0,OPEN_PACKET);
  check(d.canCheckPacket(0)&&!d.awaitingMailPrompt(0),"declined touch has no effect");
  packet(d,0,3700,OPEN_PACKET);
  twice(d,1,MAIL_PROMPT,4300,WAIT);
  twice(d,0,MAIL_REWARD,4300,WAIT);
  twice(d,0,MAIL_PROMPT,5400,CONFIRM_MAIL);
  check(!d.awaitingMailPrompt(0)&&d.awaitingMailReward(0),"await mail receipt");
  twice(d,0,MAIL_PROMPT,6500,WAIT);
  twice(d,0,ENTRY,7600,WAIT); // The yard may flash before the receipt.
  twice(d,0,REWARD,8700,WAIT);
  twice(d,0,MAIL_REWARD,9800,DISMISS_MAIL);
  check(!d.awaitingMailReward(0)&&!d.canCheckPacket(0)&&!d.rewardSeen(0)&&d.progress(0)==-1
      &&!d.chestOpened(0)&&!d.authorize(10300,true),"mail is not a Hana receipt");
  packet(d,0,10900,WAIT);
  twice(d,0,ENTRY,12000,ENTER);
  twice(d,0,DailyFinish.View.CLAIM,13100,DailyFinish.Action.CLAIM);
  twice(d,0,MAIL_REWARD,14200,WAIT);
  twice(d,0,REWARD,15300,DISMISS);
  twice(d,0,CLEAR,16400,BACK);
  check(d.rewardSeen(0)&&d.chestOpened(0),"Hana still works after mail");
  check(!d.canCheckPacket(1),"no packet while in Hana");
  twice(d,1,CLEAR,16000,WAIT);
  check(d.observe(1,CLEAR,16900,100,true)==BACK&&!d.canCheckPacket(1),"no late packet on return");
  twice(d,0,YARD,18000,WAIT);
  twice(d,1,YARD,18000,COMPLETE);
  check(d.authorize(18500,true),"verified yards after mail and Hana");

  d=start(true,false);
  twice(d,0,SCROLL,100,OPEN);
  twice(d,0,PACKET,1200,WAIT); // No target location.
  check(d.observe(0,PACKET,1800,-1,false,52,320)==WAIT,"first valid position");
  check(d.observe(0,PACKET,2100,-1,false,52,380)==WAIT,"different row");
  check(d.observe(0,PACKET,2400,-1,false,88,380)==WAIT,"different column");
  check(d.observe(0,PACKET,4500,-1,false,88,380)==WAIT,"stale position");
  check(d.observe(0,PACKET,4500,-1,false,88,380)==WAIT,"duplicate frame");
  check(d.observe(0,PACKET,4900,-1,false,88,380)==OPEN_PACKET,"stable after opening scroll");
  packet(d,1,100,OPEN_PACKET); // Already visible on arrival.
  for(int side=0;side<2;side++){
   twice(d,side,MAIL_PROMPT,6000,CONFIRM_MAIL);
   twice(d,side,MAIL_REWARD,7200,DISMISS_MAIL);
   twice(d,side,SCROLL,8400,OPEN); // Both scrolls collapsed after mail.
   twice(d,side,ENTRY,9600,ENTER);
  }
  d=start(false,true);
  check(!d.canCheckPacket(0),"Hana disabled");
  packet(d,0,100,WAIT);
  d=new DailyFinish(true,false,0,3,12,BINDER,0,105,-1,-1,1);
  check(d.canCheckPacket(0)&&!d.canCheckPacket(1),"owner only");
  packet(d,1,100,WAIT);
  packet(d,0,100,OPEN_PACKET);
 }
 static void bonus(){
  DailyFinish d=new DailyFinish(true,true,3,3,12,BINDER,0,105,900,106);
  for(int side=0;side<2;side++){
   twice(d,side,MAP,100,TREE);
   twice(d,side,SCROLL,1600,OPEN);
   twice(d,side,ENTRY,3200,WAIT);
   twice(d,side,BONUS,4600,SHOW_BONUS);
   check(d.readingBonus(side),"bonus panel only after entry");
  }
  twice(d,0,RED,6100,HIDE_BONUS); // main was off
  twice(d,1,GOLD,6200,DISABLE_BONUS);
  twice(d,1,GOLD,7800,WAIT); // never touch twice
  twice(d,1,UNKNOWN,9100,WAIT);
  twice(d,0,ENTRY,9900,WAIT); // do not collect ahead of the other side
  check(!d.needsBonus(0)&&d.needsBonus(1)&&!d.authorize(10500,true),"wait for red");
  twice(d,1,RED,11000,HIDE_BONUS);
  check(!d.bonusPending()&&!d.readingBonus(1),"both red");
  for(int side=0;side<2;side++)twice(d,side,ENTRY,13200,ENTER);
  check(!d.authorize(13800,true),"Hana still required");
  // Only the clone fought. Even with Hana disabled it must confirm red before returning.
  d=new DailyFinish(false,true,2,3,12,BINDER,0,105,900,106);
  twice(d,0,YARD,100,WAIT);
  twice(d,1,BONUS,500,SHOW_BONUS);
  twice(d,1,GOLD,2200,DISABLE_BONUS);
  twice(d,1,YARD,3900,WAIT);
  check(!d.authorize(4400,true)&&d.bonusPending(),"panel closed without proof");
  twice(d,1,RED,5000,HIDE_BONUS);
  twice(d,0,YARD,6500,WAIT);
  twice(d,1,YARD,6600,COMPLETE);
  check(d.authorize(7100,true),"solo player verified");
  d=start(true,true);
  twice(d,0,BONUS,500,WAIT);
  twice(d,0,GOLD,2100,WAIT);
  check(!d.bonusPending(),"no bonus taps without battle");
 }
 static void blockedChest(){
  DailyFinish d=start(true,true);
  twice(d,0,ENTRY,100,ENTER);
  check(d.observe(0,CLEAR,1600,100,true)==WAIT,"one lid");
  check(d.observe(0,CLEAR,1800,100,false)==WAIT,"lid disappeared");
  check(d.observe(0,CLEAR,2000,40,false)==WAIT,"score changed");
  check(d.observe(0,CLEAR,2200,55,false)==WAIT,"score changed again");
  check(d.observe(0,CLEAR,2400,55,false)==WAIT,"two frames only");
  check(d.observe(0,CLEAR,2600,55,false)==BACK&&!d.hanaComplete(),"55 is partial");
  twice(d,1,ENTRY,100,ENTER);
  for(int i=0;i<5;i++)check(d.observe(1,CLEAR,1600+i*200,100,false)==WAIT,"wait for animation");
  check(d.observe(1,CLEAR,2600,100,false)==BACK&&!d.chestOpened(1),"100 without open box");
  twice(d,0,YARD,4200,WAIT);twice(d,1,YARD,4200,COMPLETE);
  check(d.ready(4650)&&!d.authorize(4650,true),"no shutdown on partial result");
 }
 static void partialScore(){
  for(boolean close:new boolean[]{false,true})for(int score:new int[]{-1,0,45,99,100}){
   DailyFinish d=start(true,close);
   for(int side=0;side<2;side++){
    twice(d,side,ENTRY,100,ENTER);
    int points=side==0?45:score;
    int frames=points<0||points==100?6:3;
    for(int k=0;k<frames;k++)
     check(d.observe(side,CLEAR,1600+200*k,points,false)==(k==frames-1?BACK:WAIT),"wait for stable partial score");
   }
   twice(d,0,YARD,4000,WAIT);
   check(!d.authorize(4500,true),"partial still needs both yards");
   twice(d,1,YARD,4200,COMPLETE);
   check(!d.authorize(4700,false)&&!d.hanaComplete(),"partial progress does not complete Hana");
   boolean allowed=close&&score>=0&&score<100;
   check(d.authorize(4700,true)==allowed&&!d.authorize(4750,true),"partial close decision "+score+" opt-in="+close);
   check(!d.authorized(6400),"shutdown proof expires");
  }
 }
 static void ownerOnly(){
  DailyFinish d=new DailyFinish(true,true,1,3,12,BINDER,0,105,-1,-1,1);
  check(d.dailyMask==1&&d.matches(3,12,BINDER,0,105,-1,-1),"owner without a profile");
  check(d.matches(3,12,BINDER,0,105,900,114),"an unrelated profile is outside the session");
  check(!d.matches(4,12,BINDER,0,105,-1,-1)&&!d.matches(3,13,BINDER,0,105,-1,-1),"single session lifetime");
  check(!d.matches(3,12,new Object(),0,105,-1,-1)&&!d.matches(3,12,BINDER,10,105,-1,-1)
    &&!d.matches(3,12,BINDER,0,106,-1,-1),"owner must stay on its original screen and service");
  twice(d,1,MAP,100,WAIT);twice(d,1,BONUS,1400,WAIT);
  twice(d,1,ENTRY,2800,WAIT);twice(d,1,CLEAR,4200,WAIT);twice(d,1,YARD,5600,WAIT);
  check(!d.readingBonus(1)&&d.bonusPending()&&!d.ready(6050)&&!d.hanaComplete(),"ignore clone frames");
  twice(d,0,MAP,100,TREE);
  twice(d,0,SCROLL,1500,OPEN);
  twice(d,0,BONUS,3000,SHOW_BONUS);
  twice(d,0,GOLD,4500,DISABLE_BONUS);
  twice(d,0,RED,6000,HIDE_BONUS);
  twice(d,0,ENTRY,7500,ENTER);
  twice(d,0,DailyFinish.View.CLAIM,9000,DailyFinish.Action.CLAIM);
  twice(d,0,REWARD,10500,DISMISS);
  check(!d.hanaComplete()&&d.rewardSeen(0)&&!d.rewardSeen(1),"reward alone is insufficient");
  twice(d,0,CLEAR,12000,BACK);
  check(d.hanaComplete()&&!d.chestOpened(1)&&d.progress(1)==-1&&!d.authorize(12500,true),"waiting for owner yard only");
  twice(d,0,YARD,13500,COMPLETE);
  check(!d.authorize(14000,false)&&d.authorize(14000,true),"verified single daily");
  check(!d.authorize(14100,true)&&d.authorized(14100)&&!d.authorized(16600),"one-time, fresh owner shutdown");

  d=new DailyFinish(true,true,0,3,12,BINDER,0,105,-1,-1,1);
  twice(d,0,ENTRY,100,ENTER);
  for(int k=0;k<3;k++)check(d.observe(0,CLEAR,1500+k*300,55,false)==(k==2?BACK:WAIT),"owner partial");
  twice(d,0,YARD,3000,COMPLETE);
  check(d.progress(0)==55&&!d.hanaComplete()&&d.authorize(3500,true),"known single progress permits requested shutdown");

  d=new DailyFinish(false,false,0,3,12,BINDER,0,105,900,106,1);
  twice(d,0,YARD,100,COMPLETE);
  check(!d.authorize(600,true)&&d.user1==-1&&d.display1==-1,"no shutdown consent or clone binding");
  d=new DailyFinish(false,true,0,3,12,BINDER,10,105,-1,-1,1);
  twice(d,0,YARD,100,COMPLETE);
  check(d.authorize(600,true),"close-only nonzero owner");
  d=new DailyFinish(false,true,0,3,12,BINDER,0,0,-1,-1,1);
  twice(d,0,YARD,100,COMPLETE);
  check(!d.authorize(600,true),"main display cannot be authorized");
  d=new DailyFinish(false,true,0,3,12,BINDER,0,105,-1,-1);
  twice(d,0,YARD,100,WAIT);
  check(d.dailyMask==3&&!d.matches(3,12,BINDER,0,105,-1,-1)&&!d.authorize(600,true),"incomplete pair cannot downgrade");
  for(int[] masks:new int[][]{{0,0},{2,0},{4,0},{1,2},{1,3},{3,4}}){
   try{
    new DailyFinish(false,true,masks[1],3,12,BINDER,0,105,-1,-1,masks[0]);
    throw new AssertionError("invalid participants accepted");
   }catch(IllegalArgumentException expected){checks++;}
  }
 }
 static DailyFinish.Action at(DailyFinish d,int side,DailyFinish.View view,long now){
  return d.observe(side,view,now,-1,false,121,232);
 }
 static void navigate(DailyFinish d,int side,DailyFinish.View view,long start,DailyFinish.Action action){
  check(at(d,side,view,start)==WAIT,"first "+view);
  check(at(d,side,view,start+450)==action,"request "+action);
  check(!d.sent(side,action,start+700),"first dispatch "+action);
 }
 static void recovery(){
  DailyFinish.View[] views={MAP,SCROLL,ENTRY,REWARDS_TAB};
  DailyFinish.Action[] actions={TREE,OPEN,ENTER,SELECT_TASK};
  DailyFinish d=start(true,true);
  // The clone is already done. A recovery on the owner must not reopen its chest.
  navigate(d,1,ENTRY,100,ENTER);
  twice(d,1,CLEAR,1200,WAIT);
  check(d.observe(1,CLEAR,2100,100,true)==BACK&&!d.sent(1,BACK,2300),"clone recorded");
  twice(d,1,YARD,3400,WAIT);
  long t=4000;
  for(int i=0;i<views.length;i++){
   DailyFinish.View view=views[i];
   DailyFinish.Action action=actions[i];
   navigate(d,0,view,t,action);
   check(at(d,0,view,t+5699)==WAIT,"wait from dispatch, not frame");
   check(at(d,0,view,t+5700)==WAIT,"first eligible frame");
   check(at(d,0,view,t+5700)==WAIT,"duplicate frame");
   check(at(d,0,view,t+7351)==WAIT,"gap requires new observations");
   check(at(d,0,view,t+7801)==action&&d.sent(0,action,t+7950),"retry once "+action);
   for(int n=0;n<16;n++)check(at(d,0,view,t+8500+n*450)==WAIT,"no further retry "+action);
   check(d.chestOpened(1)&&!d.authorize(t+16000,true),"clone preserved, owner incomplete");
   t+=17000;
  }
  twice(d,0,CLEAR,t,WAIT);
  check(d.observe(0,CLEAR,t+900,100,true)==BACK,"finish after navigation retries");
  check(!d.sent(0,BACK,t+1000),"BACK never retried");
  twice(d,0,CLEAR,t+6500,WAIT);
  twice(d,0,YARD,t+8000,WAIT);
  twice(d,1,YARD,t+8000,COMPLETE);
  check(d.authorize(t+8550,true)&&!d.authorize(t+8551,true),"exactly one shutdown after both yards");

  for(DailyFinish.View interruption:new DailyFinish.View[]{UNKNOWN,YARD,REWARD,REWARDS_TAB}){
   d=start(true,true);
   navigate(d,0,SCROLL,100,OPEN);
   check(at(d,0,SCROLL,5800)==WAIT,"first open retry sample");
   check(at(d,0,interruption,6200)==WAIT,"interrupt open retry");
   for(int n=0;n<16;n++)check(at(d,0,SCROLL,6600+n*450)==WAIT,"no replay after "+interruption);
  }
  for(int x:new int[]{-1,116,126}){
   d=start(true,true);
   navigate(d,0,ENTRY,100,ENTER);
   check(d.observe(0,ENTRY,5800,-1,false,x,232)==WAIT,"missing or moved target");
   check(at(d,0,ENTRY,6250)==WAIT&&at(d,0,ENTRY,6700)==WAIT,"displacement cancels retry");
  }
  d=start(true,true);
  check(at(d,0,MAP,100)==WAIT&&at(d,0,MAP,550)==TREE,"first navigation");
  d.refused(0,TREE);
  navigate(d,0,MAP,900,TREE);
  check(at(d,0,MAP,6600)==WAIT&&at(d,0,MAP,7100)==TREE,"retry after real dispatch only");
  d.refused(0,TREE);
  for(int j=0;j<20;j++)check(at(d,0,MAP,7600+j*450)==WAIT,"refused retry cannot undo prior dispatch");
  navigate(d,0,ENTRY,18000,ENTER);
  check(!d.authorize(19000,true),"no shutdown without receipt");

  d=start(true,true);
  navigate(d,0,SCROLL,100,OPEN);
  navigate(d,1,SCROLL,200,OPEN);
  check(at(d,0,SCROLL,5800)==WAIT&&at(d,1,SCROLL,5900)==WAIT,"independent first samples");
  check(at(d,0,SCROLL,6250)==OPEN&&d.sent(0,OPEN,6300),"owner navigation retried");
  check(at(d,1,SCROLL,6350)==OPEN&&d.sent(1,OPEN,6500),"clone navigation retried");
 }
 static void noResourceReplay(){
  DailyFinish d=new DailyFinish(true,true,1,3,12,BINDER,0,105,-1,-1,1);
  DailyFinish.View[] views={BONUS,GOLD,RED,PACKET,MAIL_PROMPT,MAIL_REWARD,ENTRY,
    DailyFinish.View.CLAIM,REWARD};
  DailyFinish.Action[] actions={SHOW_BONUS,DISABLE_BONUS,HIDE_BONUS,OPEN_PACKET,CONFIRM_MAIL,
    DISMISS_MAIL,ENTER,DailyFinish.Action.CLAIM,DISMISS};
  for(int i=0;i<views.length;i++){
   long time=100+10000*i;
   navigate(d,0,views[i],time,actions[i]);
   if(views[i]==ENTRY)continue;
   for(int j=0;j<17;j++)check(at(d,0,views[i],time+1000+j*500)==WAIT,"must not repeat "+actions[i]);
  }
  check(d.rewardSeen(0)&&!d.bonusPending()&&!d.authorize(90000,true),"no shutdown on receipt alone");
 }
 public static void main(String[] args){
  recovery();
  noResourceReplay();
  dailyMail();
  ownerOnly();
  blockedChest();partialScore();
  bonus();
  DailyFinish d=start(true,true);
  check(d.matches(3,12,BINDER,0,105,900,106),"current session");
  check(!d.matches(4,12,BINDER,0,105,900,106),"cancelled");
  check(!d.matches(3,13,BINDER,0,105,900,106),"different launch");
  check(!d.matches(3,12,new Object(),0,105,900,106),"different service");
  check(!d.matches(3,12,BINDER,0,105,901,106),"changed clone");
  check(!d.matches(3,12,BINDER,0,107,900,106),"reopened display");
  check(!d.authorize(5,true),"no evidence");
  // After battle both can be on the map. Only one side may have rewards.
  for(int i=0;i<2;i++){
   twice(d,i,MAP,500,TREE);
   twice(d,i,SCROLL,1900,OPEN);
   twice(d,i,SCROLL,3500,WAIT);
   twice(d,i,ENTRY,4400,ENTER);
  }
  twice(d,0,DailyFinish.View.CLAIM,6000,DailyFinish.Action.CLAIM);
  twice(d,0,DailyFinish.View.CLAIM,7600,WAIT);
  twice(d,0,CLEAR,9000,WAIT); // An absent button after a tap cannot replace reward evidence.
  twice(d,0,REWARD,10500,DISMISS);
  twice(d,0,REWARD,11900,WAIT);
  twice(d,0,CLEAR,12800,BACK);
  twice(d,0,ENTRY,14200,WAIT);
  check(!d.authorize(14710,true),"only one yard");
  twice(d,1,REWARDS_TAB,6100,SELECT_TASK);
  twice(d,1,REWARDS_TAB,7800,WAIT);
  twice(d,1,REWARD,9500,WAIT);
  twice(d,1,CLEAR,11500,WAIT);
  check(d.observe(1,CLEAR,12400,100,true)==BACK,"stable already claimed");
  twice(d,1,YARD,14400,COMPLETE);
  check(!d.authorize(14900,false),"unverified previous tasks");
  check(d.authorize(14900,true)&&d.authorized(15000),"both fresh");
  check(!d.authorize(14901,true),"one-shot");
  check(!d.authorized(17400),"late queued shutdown");

  d=start(false,true);
  twice(d,0,MAP,100,TREE);
  twice(d,0,SCROLL,1500,WAIT); // no opening when Hana was not chosen
  twice(d,1,YARD,5000,WAIT);
  check(!d.ready(5500),"first yard expired");
  twice(d,0,YARD,5500,COMPLETE);
  check(d.observe(1,UNKNOWN,6100)==WAIT&&!d.ready(6100),"overlay on member");
  check(!d.authorize(6150,true),"uncertain screenshot");
  twice(d,1,ENTRY,6200,COMPLETE);
  check(d.authorize(6760,true),"close only");
  for(boolean hana:new boolean[]{false,true}){
   d=start(hana,false);
   for(int i=0;i<2;i++){
    if(hana){
     twice(d,i,ENTRY,100,ENTER); // expanded on entry, never toggle it
     twice(d,i,CLEAR,1800,WAIT);
     check(d.observe(i,CLEAR,2700,100,true)==BACK,"no claim needed");
    }
    twice(d,i,YARD,4200,i==0?WAIT:COMPLETE);
   }
   check(d.ready(4700)&&!d.authorize(4700,true),"close disabled");
  }
  d=start(true,true);
  twice(d,0,ENTRY,500,ENTER);
  twice(d,0,REWARD,2500,WAIT); // unexpected dialog
  twice(d,0,YARD,3900,WAIT);
  twice(d,1,YARD,3900,WAIT);
  check(!d.authorize(4400,true),"interrupted before Hana");
  d=start(true,true);
  twice(d,0,REWARDS_TAB,100,WAIT);
  twice(d,0,ENTRY,1200,ENTER);
  twice(d,0,REWARDS_TAB,2300,SELECT_TASK);
  twice(d,0,DailyFinish.View.CLAIM,3500,DailyFinish.Action.CLAIM);
  twice(d,0,REWARDS_TAB,4700,WAIT);
  twice(d,0,REWARD,5900,DISMISS);
  twice(d,0,CLEAR,7200,BACK);
  System.out.println("Daily finishing checks passed: "+checks);
 }
}
