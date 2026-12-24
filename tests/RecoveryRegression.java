package dev.y700.duallab;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import static dev.y700.duallab.LimitRegression.require;
import static dev.y700.duallab.DailyFinish.View.*;

/** Production daily lanes with a fake clock, recognizer and input sink. */
final class RecoveryRegression {
 private final LimitRegression r=new LimitRegression();
 private final int[] sent=r.input.deliveries;
 private final Tasks t=r.t;
 private static final String[] NOTE={"MAIN_SCROLL_CLOSE","YARD_NOTE"};
 RecoveryRegression(boolean hana){this(hana,DailyRules.DEFAULT);}
 RecoveryRegression(boolean hana,DailyRules rules){
  r.a.activeRules=rules;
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
 static void receiptAnimation(int id){
  RecoveryRegression f=new RecoveryRegression(false);
  f.enter();
  f.r.both(1100,"YARD_PAGE","YARD_COMPLETE_TASKS");
  long deadline=f.t.deadline;
  f.sample(id,2700,"YARD_SUCCESS_CLAIMED");
  f.sample(1-id,150,"YARD_SUCCESS_CLAIMED");
  for(int i=0;i<3;i++)f.sample(id,1100,"YARD_SUCCESS_CLAIMED","YARD_CLOSE","TREE");
  require(f.t.running&&f.r.input.receipts==2&&f.sent[id]==3&&f.sent[1-id]==3,
      "an expanding receipt must not spend the retry budget or close the page");
  f.sample(id,450,"PARTIAL_SIGN","YARD_SUCCESS_CLAIMED","UI_REWARD");
  f.sample(id,450,"FORTUNE","YARD_SUCCESS_CLAIMED");
  f.sample(id,450,"PARTIAL_SIGN","YARD_SUCCESS_CLAIMED");
  f.sample(id,450,"FORTUNE","YARD_SUCCESS_CLAIMED");
  require(f.sent[id]==3,"partial signs block the receipt and break the pair");
  f.sample(id,450,"FORTUNE","YARD_SUCCESS_CLAIMED");
  require(f.r.input.fortunes==1&&f.t.deadline==deadline,"late sign closes without extending the stage");
  f.sample(id,1100,"YARD_SUCCESS_CLAIMED");
  f.r.both(1100,"MAIN_SCROLL_CLOSE");
  require(!f.t.running&&f.r.input.receipts==3&&f.r.a.report.journal.status==RunJournal.Status.COMPLETE,
      "each side verifies its own receipt and returns");
 }
 static void stuckReceipt(){
  RecoveryRegression f=new RecoveryRegression(false);
  f.enter();
  f.sample(0,1100,"YARD_PAGE","YARD_COMPLETE_TASKS");
  f.sample(0,2700,"YARD_SUCCESS_CLAIMED");
  for(int n=1;n<=3;n++){
   f.sample(0,3499,"YARD_SUCCESS_CLAIMED");
   require(f.t.running&&f.r.input.receipts==n,"wait for the full retry interval");
   f.sample(0,1,"YARD_SUCCESS_CLAIMED");
  }
  require(!f.t.running&&f.r.input.receipts==3&&f.r.a.message.contains("3 次未能关闭「领取成功」"),
      "a frozen receipt still stops before a fourth tap and identifies the action");
 }
 static void staleSign(){
  RecoveryRegression f=new RecoveryRegression(false);f.enter();
  f.sample(0,1100,"YARD_PAGE","YARD_COMPLETE_TASKS");
  f.sample(0,2700,"YARD_SUCCESS_CLAIMED");
  f.sample(0,1000,"FORTUNE");
  f.r.input.delay=1300;
  f.sample(0,450,"FORTUNE");
  f.sample(0,450,"YARD_SUCCESS_CLAIMED");
  require(f.r.input.fortunes==0&&f.r.input.receipts==1,"a stale close cannot reset receipt cooldown");
  for(int i=0;i<3;i++)f.sample(0,3600,"YARD_SUCCESS_CLAIMED");
  require(!f.t.running&&f.r.input.receipts==3,"a stale close cannot reset receipt retries");
 }
 static void delayedSign(){
  RecoveryRegression f=new RecoveryRegression(false);f.enter();f.ready(1);
  f.sample(0,1100,"YARD_PAGE","YARD_COMPLETE_TASKS");
  for(int i=0;i<5;i++)f.sample(0,i==0?2600:450,"WAIT");
  for(int n=1;n<=3;n++){
   f.sample(0,450,"YARD_SUCCESS_CLAIMED");
   f.sample(0,1000,"YARD_SUCCESS_CLAIMED");
   for(int j=0;j<5;j++)f.sample(0,450,"YARD_SUCCESS_CLAIMED");
   require(f.t.running&&f.r.input.receipts==n,"ordinary frame cadence preserves receipt budget");
  }
  f.sample(0,450,"FORTUNE");f.sample(0,450,"FORTUNE");
  require(f.r.input.fortunes==1&&f.r.input.receipts==3,"sign at the next retry has priority");
  f.sample(0,1100,"MAIN_SCROLL_CLOSE");
  require(f.r.a.report.journal.status==RunJournal.Status.COMPLETE,"late receipt must not exhaust unknown frames");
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
 static void flicker()throws IOException{
  // A courtyard note and a back arrow are mutually exclusive in Vision. A daily
  // tab that flickers in the presence of both navigation controls is possible.
  String stock=new String(Files.readAllBytes(Paths.get("assets/daily.rules")),StandardCharsets.US_ASCII);
  RecoveryRegression f=new RecoveryRegression(false,DailyRules.parse(
      stock.replace("SELECT_DAILY 1","SELECT_DAILY 3").getBytes(StandardCharsets.US_ASCII)));
  f.enter();
  for(int i=0;i<15&&f.sent[0]==1;i++)
   f.sample(0,i==0?1100:450,"TREE","YARD_PAGE","SPECIAL_TAB",i%2==0?"YARD_DAILY":"UNKNOWN");
  require(f.sent[0]==2&&f.sent[1]==1,"a flickering tab must not suppress a stable tree forever");
  for(int i=0;i<3;i++)f.sample(0,450,"TREE");
  require(f.sent[0]==2,"only one recovery tap while waiting for arrival");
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
 static void updatedRules()throws IOException{
  String source=new String(Files.readAllBytes(Paths.get("assets/daily.rules")),StandardCharsets.US_ASCII);
  byte[] update=source.replace("CLAIM CLAIM 2","CLAIM CLAIM 4")
      .replace("CHECK_TAB WAIT","CHECK_TAB SELECT_TASK").getBytes(StandardCharsets.US_ASCII);
  RecoveryRegression f=new RecoveryRegression(true,DailyRules.parse(update));
  f.r.a.activeRules=DailyRules.DEFAULT; // A later update cannot change an active run.
  f.enter();f.ready(1);f.ready(0);
  f.show(ENTRY,1500);f.show(ENTRY,450);
  f.show(CLAIM,1500);f.show(CLAIM,450);f.show(CLAIM,450);
  require(f.r.input.claims==0,"new claim rule must be pinned at launch");
  f.show(CLAIM,450);require(f.r.input.claims==1,"claim after four matches");
  f.show(REWARD,1500);f.show(REWARD,450);
  int before=f.sent[0];
  f.show(REWARDS_TAB,1500);f.show(REWARDS_TAB,450);
  f.show(REWARDS_TAB,5500);f.show(REWARDS_TAB,450);
  f.show(CLAIM,1500);f.show(CLAIM,450);f.show(CLAIM,450);f.show(CLAIM,450);
  require(f.sent[0]==before+1&&f.r.input.claims==1,"one tab selection, no second claim");
  f.show(CLEAR,1500);f.show(CLEAR,450);
  require(f.r.a.report.journal.chestOpened(0)&&!f.r.a.report.journal.hanaConfirmed(1)
      &&f.r.a.closes==0&&f.t.running,"normal evidence gate remains in control");
 }
 static void yardRules()throws IOException{
  String source=new String(Files.readAllBytes(Paths.get("assets/daily.rules")),StandardCharsets.US_ASCII);
  byte[] update=source.replace("OPEN_NOTE 2 5000","OPEN_NOTE 3 7000")
      .replace("SELECT_DAILY 1","SELECT_DAILY 2").replace("ONE_CLICK 1","ONE_CLICK 2")
      .replace("CLOSE_FORTUNE 2","CLOSE_FORTUNE 3").replace("PICK_RIGHTMOST 1","PICK_RIGHTMOST 2")
      .replace("EXTRACT 1","EXTRACT 2").replace("CLOSE_CARD 1","CLOSE_CARD 2")
      .replace("SKIP_CARD 1","SKIP_CARD 2").getBytes(StandardCharsets.US_ASCII);
  RecoveryRegression f=new RecoveryRegression(false,DailyRules.parse(update));
  f.r.a.activeRules=DailyRules.DEFAULT;
  f.r.both(400,NOTE);f.r.both(400,NOTE);
  require(f.sent[0]==0&&f.sent[1]==0,"yard-only run must use the selected rules");
  f.sample(1,100,"I_ACCEPT");f.r.both(400,NOTE);
  require(f.sent[0]==1&&f.sent[1]==0,"interrupted peer must not inherit proof");
  f.sample(1,250,NOTE);f.sample(1,250,NOTE);
  require(f.sent[1]==1,"rebuild evidence on peer");
  f.ready(1);
  long before=f.t.deadline;
  f.sample(0,3800,NOTE);f.sample(0,400,NOTE);f.sample(0,400,NOTE); // 6800 ms from owner dispatch
  f.sample(0,200,NOTE);f.sample(0,400,NOTE);
  require(f.sent[0]==1,"configured delay and full proof after delay");
  f.sample(0,400,NOTE);f.sample(0,8000,NOTE);f.sample(0,400,NOTE);f.sample(0,400,NOTE);
  require(f.sent[0]==2&&f.t.deadline==before,"one delayed entrance retry, no extension");
  f.sample(0,500,"YARD_PAGE","YARD_DAILY","SPECIAL_TAB");
  require(f.sent[0]==2,"tab sample");
  f.sample(0,400,"YARD_PAGE","YARD_DAILY","SPECIAL_TAB");
  f.sample(0,1100,"YARD_PAGE","YARD_COMPLETE_TASKS");
  require(f.sent[0]==3,"tab selected, one-click still pending");
  f.sample(0,400,"YARD_PAGE","YARD_COMPLETE_TASKS");
  require(f.sent[0]==4,"one click only after confirming daily");
  f.sample(0,2600,"SIX_PROMPT","VERIFIED_SIX");
  f.sample(0,400,"SIX_PROMPT");f.sample(0,400,"SIX_PROMPT","VERIFIED_SIX");
  require(f.sent[0]==4,"unverified six-star prompt interrupts evidence");
  f.sample(0,400,"SIX_PROMPT","VERIFIED_SIX");
  f.sample(0,1700,"SIX_PROMPT","VERIFIED_SIX");f.sample(0,400,"SIX_PROMPT","VERIFIED_SIX");
  require(f.sent[0]==5,"rightmost once");
  f.sample(0,400,"MAX_CONFIRM","VERIFIED_EXTRACTION");
  f.sample(0,400,"MAX_CONFIRM");f.sample(0,400,"MAX_CONFIRM","VERIFIED_EXTRACTION");
  require(f.sent[0]==5,"generic button cannot count as extraction");
  f.sample(0,400,"MAX_CONFIRM","VERIFIED_EXTRACTION");
  f.sample(0,1700,"MAX_CONFIRM","VERIFIED_EXTRACTION");f.sample(0,400,"MAX_CONFIRM","VERIFIED_EXTRACTION");
  require(f.sent[0]==6,"single max-level confirmation");
  f.sample(0,400,"VERIFIED_SKIP");f.sample(0,400,"VERIFIED_SKIP");
  f.sample(0,1100,"CARD_RESULT","UI_BACK_RED");
  require(f.sent[0]==7,"skip confirmed, result pending");
  f.sample(0,400,"CARD_RESULT","UI_BACK_RED");
  require(f.sent[0]==8,"verified card result only");
  f.sample(0,1100,"SIGN_BAG");
  f.sample(0,250,"SIGN_BAG","UI_CONFIRM","YARD_SUCCESS_CLAIMED");
  f.sample(0,250,"SIGN_BAG","UI_REWARD");
  f.sample(0,250,"SIGN_BAG","FADING","YARD_SUCCESS_CLAIMED");
  require(f.sent[0]==8&&f.r.input.receipts==0,"a blocked sign bag must not expose the underlying receipt");
  f.sample(0,250,"SIGN_BAG");f.sample(0,250,"SIGN_BAG");
  require(f.sent[0]==8,"covered or short-lived sign bag cannot dismiss");
  f.sample(0,300,"SIGN_BAG","YARD_SUCCESS_CLAIMED");
  f.sample(0,1200,"SIGN_BAG","YARD_SUCCESS_CLAIMED");
  require(f.r.input.bags==1&&f.r.input.receipts==0&&f.r.input.fortunes==0,"one bag dismissal, no receipt or sign tap");
  f.sample(0,1100,"FORTUNE");f.sample(0,400,"FORTUNE");
  f.sample(0,1550,"FORTUNE");f.sample(0,400,"FORTUNE");
  require(f.sent[0]==9,"fortune proof expires after 1500ms");
  f.sample(0,400,"FORTUNE","YARD_SUCCESS_CLAIMED");
  require(f.r.input.fortunes==1&&f.r.input.receipts==0,"new fortune threshold, no tap through");
  f.sample(0,1100,"YARD_SUCCESS_CLAIMED");f.sample(0,1100,"MAIN_SCROLL_CLOSE");
  require(f.r.input.receipts==1&&!f.t.running&&f.sent[1]==1,"receipt still required");
  RecoveryRegression off=new RecoveryRegression(false,DailyRules.parse(
      source.replace("OPEN_NOTE 2 5000","OPEN_NOTE 2 0").getBytes(StandardCharsets.US_ASCII)));
  off.enter();
  for(int n=0;n<10;n++)off.sample(0,1250,NOTE);
  require(off.sent[0]==1,"entry retry disabled");
  RecoveryRegression slow=new RecoveryRegression(false,DailyRules.parse(source.replace("SELECT_DAILY 1","SELECT_DAILY 6")
      .replace("ONE_CLICK 1","ONE_CLICK 6").getBytes(StandardCharsets.US_ASCII)));
  slow.enter();
  for(int i=0;i<6;i++)slow.sample(0,i==0?1100:450,"YARD_PAGE","SPECIAL_TAB","YARD_DAILY","TREE");
  for(int i=0;i<5;i++)slow.sample(0,i==0?1100:450,"YARD_PAGE","YARD_COMPLETE_TASKS","TREE");
  require(slow.sent[0]==2,"do not recover via tree while confirming a valid daily action");
  slow.sample(0,450,"YARD_PAGE","YARD_COMPLETE_TASKS","TREE");
  require(slow.sent[0]==3,"confirm one click after six matches");
 }
 public static void main(String[] args)throws IOException{
  missed(0);missed(1);
  for(String blocked:new String[]{"UI_CONFIRM","I_ACCEPT","UI_REWARD","SHIFTED_NOTE","STOP","TIMEOUT"})
   cancelled(blocked);
  receiptAnimation(0);receiptAnimation(1);stuckReceipt();delayedSign();staleSign();
  tree();flicker();lateDaily();finishNavigation();updatedRules();yardRules();
  System.out.println("Daily recovery: independent retry, interruption, tree, finish navigation and pinned daily rules passed");
 }
}
