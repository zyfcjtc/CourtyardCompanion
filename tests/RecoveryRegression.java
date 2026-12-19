package dev.y700.duallab;

import static dev.y700.duallab.LimitRegression.require;
import static dev.y700.duallab.DailyFinish.View.*;

/** Production daily lanes with a fake clock, recognizer and input sink. */
final class RecoveryRegression {
 private final LimitRegression r=new LimitRegression();
 private final int[] sent=r.input.deliveries;
 private final Tasks t=r.t;
 private static final String[] NOTE={"MAIN_SCROLL_CLOSE","YARD_NOTE"};
 RecoveryRegression(boolean hana){
  SystemClock.now=100000;
  RunPlan p=RunPlan.dailyOnly("daily","日常",3,RunPlan.dailyScope(0,900,"","",3));
  t.launch(new PlanManager.Approval(p,hana,false));
 }
 void sample(int id,long wait,String... labels){
  SystemClock.now+=wait;r.frame(id,labels);
 }
 void ready(int id){
  sample(id,1200,"YARD_PAGE","YARD_NO_TASKS");
  sample(id,500,"MAIN_SCROLL_CLOSE");
  require(t.lanes[id].daily.done(),"arrival confirmed");
 }
 void enter(){
  r.both(450,NOTE);r.both(450,NOTE);
  require(sent[0]==1&&sent[1]==1,"one initial entrance per side");
 }
 static void missed(int id){
  RecoveryRegression f=new RecoveryRegression(false);
  f.enter();long initial=SystemClock.now;
  f.ready(1-id);
  long limit=f.t.deadline;
  SystemClock.now=initial+4999;
  f.sample(id,0,NOTE);f.sample(id,1,NOTE);
  require(f.sent[id]==1,"need two fresh samples after five seconds");
  f.sample(id,1800,NOTE);
  require(f.sent[id]==1,"expired sample cannot count");
  f.sample(id,450,NOTE);
  require(f.sent[id]==2&&f.sent[1-id]==1&&f.t.deadline==limit,"isolated, no extension");
  f.sample(id,5500,NOTE);f.sample(id,450,NOTE);
  require(f.sent[id]==2,"no third entrance");
  f.ready(id);
  require(!f.t.running&&f.r.a.report.journal.status==RunJournal.Status.COMPLETE,"recover only the missing side");
 }
 static void cancelled(String marker){
  RecoveryRegression f=new RecoveryRegression(false);f.enter();
  f.sample(0,5100,NOTE);
  if(marker.equals("STOP"))f.t.cancel("stop");
  else if(marker.equals("TIMEOUT")){SystemClock.now=f.t.deadline+1;f.r.a.watchdog.run();}
  else f.sample(0,450,"MAIN_SCROLL_CLOSE","YARD_NOTE",marker);
  f.sample(0,450,NOTE);f.sample(0,450,NOTE);
  require(f.sent[0]==1&&f.sent[1]==1&&f.r.a.closes==0,"stale entry "+marker);
 }
 static void lateDaily(){
  RecoveryRegression f=new RecoveryRegression(false);f.enter();
  for(int k=0;k<6;k++)f.sample(1,1100,NOTE);
  require(f.sent[1]==2,"late entry replayed once");
  f.sample(1,1100,"YARD_PAGE","YARD_DAILY","SPECIAL_TAB");
  require(f.sent[1]==3,"late opening must still switch to daily");
  f.sample(1,1100,"YARD_PAGE","YARD_COMPLETE_TASKS");
  require(f.sent[1]==4,"one daily action");
  f.sample(1,2700,"UI_BACK_RED");
  f.sample(1,450,"CARD_RESULT","UI_BACK_RED","I_ACCEPT");
  require(f.sent[1]==4,"unverified close button, or invite over card");
  f.sample(1,450,"CARD_RESULT","UI_BACK_RED");
  require(f.sent[1]==5&&f.sent[0]==1,"the verified card close may match the red X");
 }
 static void tree(){
  RecoveryRegression f=new RecoveryRegression(false);
  f.sample(1,450,NOTE);f.sample(1,450,NOTE);f.ready(1);
  for(int i=0;i<8;i++)f.sample(0,450,"TREE");
  f.sample(0,700,"TREE","I_ACCEPT");f.sample(0,450,"TREE");
  require(f.sent[0]==0,"obstruction cancels tree proof");
  f.sample(0,1100,"TREE");require(f.sent[0]==1,"one recovery");
  f.sample(0,1100,NOTE);f.sample(0,450,"UI_CONFIRM");
  f.sample(0,500,NOTE);f.sample(0,450,NOTE);
  require(f.sent[0]==1,"return requires two unobstructed frames before opening");
  f.sample(0,450,NOTE);f.ready(0);
  require(f.sent[0]==2&&f.sent[1]==1&&!f.t.running,"tree then note, peer untouched");
 }
 void show(DailyFinish.View v,long delay){
  r.v.view=v;sample(0,delay,"UI_BACK_YELLOW");
 }
 static void finishNavigation(){
  RecoveryRegression f=new RecoveryRegression(true);f.enter();f.ready(1);f.ready(0);
  for(DailyFinish.View view:new DailyFinish.View[]{MAP,SCROLL,ENTRY,REWARDS_TAB}){
   int before=f.sent[0];
   f.show(view,1500);f.show(view,450);
   long limit=f.t.deadline;
   f.show(view,5000);require(f.sent[0]==before+1,"no early retry "+view);
   f.show(view,450);f.show(view,5500);f.show(view,450);
   require(f.sent[0]==before+2&&f.t.deadline==limit,"one retry only "+view);
  }
  f.show(CLAIM,1500);f.show(CLAIM,450);
  f.show(CLAIM,6000);f.show(CLAIM,450);
  require(f.r.input.claims==1&&f.sent[1]==1&&f.r.a.closes==0,"do not replay claims, alter peer or close");
 }
 public static void main(String[] args){
  missed(0);missed(1);
  for(String blocked:new String[]{"UI_CONFIRM","I_ACCEPT","UI_REWARD","SHIFTED_NOTE","STOP","TIMEOUT"})
   cancelled(blocked);
  tree();lateDaily();finishNavigation();
  System.out.println("Daily recovery: independent retry, interruption, tree and finish navigation passed");
 }
}
