// Combined with LimitRegression's fake Binder and clock by check_time_limit.py.
package dev.y700.duallab;

import java.nio.ByteBuffer;
import static dev.y700.duallab.LimitRegression.require;

final class EntryDispatchRegression {
 static final class Delayed extends Main {
  final java.util.Queue<Runnable> pending=new java.util.ArrayDeque<>();
  boolean delayed;
  @Override void post(Runnable r){if(delayed)pending.add(r);else r.run();}
  void flush(){while(!pending.isEmpty())pending.remove().run();}
 }
 final Delayed a=new Delayed();
 IBinder service=a.bridge;
 final String key;
 String activeKey="test";
 final int index=0;
 int display=101,epoch=1,mask=1,attempts,stable;
 boolean failed;
 long changedAt,after;
 EntryWindow window;
 EntryDispatchRegression(){
  SystemClock.now=0x1_ffff_fff0L;
  window=new EntryWindow(SystemClock.now-1500);
  key=lanes[index].key;
 }
 boolean current(){return display==a.slots[index].id;}
 boolean attached(){return current();}
 String prefix(int id){return activeKey;}
 int failedEpoch=-1;
 enum View { LOADING, TITLE, CHANGED, THEME, EMPTY_THEME, OBSCURED, REGIONS, NO_DEFAULT, FIRST, THIRD,
             BACK_ONLY, PROMPT_ONLY, THEME_UNCHECKED, THEME_SECOND }
 // Keep real label pixels and time gates in the otherwise label-only harness.
 static java.nio.ByteBuffer title(int offset){
  java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(1280*720*4);
  for(int y=515;y<=533;y++){
   int row=(719-y)*1280;
   for(int x=684;x<695;x++)b.putInt(4*(row+x),0x947454ff);
   for(int x=734;x<752;x++)b.putInt(4*(row+x),0x947454ff);
   if(offset>=0)for(int x=540+offset;x<651;x+=7)b.putInt(4*(row+x),0xddddddff);
  }
  return b;
 }
 static final java.nio.ByteBuffer loading=title(-1),original=title(0),changed=title(3);
 static final class Label {
  final EntryAnchors.ServerLabel actual=new EntryAnchors.ServerLabel();
  void reset(){actual.reset();}
  boolean observe(View v,long now){return actual.observe(v==View.TITLE||v==View.THEME?original:v==View.CHANGED?changed:loading,now);}
 }
 // Simulate recognition results only. A missing or ambiguous checkmark gives -1.
 static final class Anchors {
  boolean region(View v){return v==View.REGIONS;}
  boolean role(View v){return v==View.NO_DEFAULT||v==View.FIRST||v==View.THIRD;}
  boolean roleBack(View v){return v==View.BACK_ONLY||v==View.THEME_UNCHECKED||v==View.THEME_SECOND;}
  int uniqueCheckedRow(View v){
   if(v==View.FIRST)return 0;
   if(v==View.THIRD)return 2;
   return v==View.THEME_SECOND||v==View.BACK_ONLY||v==View.PROMPT_ONLY?1:-1;
  }
  boolean title(View v){return v==View.LOADING||v==View.TITLE||v==View.CHANGED;}
  boolean serverReady(View v){return v==View.THEME||v==View.OBSCURED;}
 }
 // No saved server or role is available. Only the game instance is identified.
 final class Side {
  final int index;
  final String key;
  final boolean newLaunch,renewal;
  boolean picked;
  /* Entry identity */
  boolean current(){return EntryDispatchRegression.this.current();}
  /* Interrupted picker */
  final Anchors anchors=new Anchors();
  final Label server=new Label();
  int titleReads;
  boolean titleText(View v){titleReads++;return v==View.THEME||v==View.EMPTY_THEME;}
  boolean roleText(View v){return v==View.PROMPT_ONLY||v==View.THEME_UNCHECKED||v==View.THEME_SECOND;}
  String page="";
  long since,firstTitle;
  int lastMatch=-1,taps,x,y,stable;
  boolean reportedLoading,entered,confirmed,checkDispatch;
  /* Entry seen */
  final YardRecovery recovery=new YardRecovery();
  long yardAt;int nameFrames;
  // Only the two visual observations are supplied by the fixture.
  boolean notice(int elapsed,Point p,String text)throws Exception{
   int token=epoch;
   long now=SystemClock.now+=elapsed;
   class Notice {
    Point duelCross(){return p!=null&&p.x>1200?p:null;}
    String duelCaption(Main reader){return text;}
    Point skinCross(){return p!=null&&p.x<=1200?p:null;}
    boolean skinNotice(Main reader){return "皮肤公告".equals(text);}
   }
   Notice vision=new Notice();
   /* Entry notices */
   seen("waiting",now);
   return false;
  }
  boolean tap(int token,long now,String label,int x,int y)throws Exception{
   if(checkDispatch&&!EntryDispatchRegression.this.tap(token,now,label,x,y))return false;
   taps++;this.x=x;this.y=y;stable=0;
   return true;
  }
  void sample(int delay,View buffer){
   int token=epoch;
   SystemClock.now+=delay;
   long now=SystemClock.now;
   try{
    /* Entry selection */
    if(buffer==View.EMPTY_THEME||buffer==View.OBSCURED||buffer==View.BACK_ONLY||buffer==View.PROMPT_ONLY){
     seen("waiting",now);return;
    }
   }catch(Exception e){throw new AssertionError("login selection",e);}
   throw new AssertionError("unhandled login view "+buffer);
  }
  void hold(View page,int seconds){
   for(int i=0;i<seconds;i++)sample(1000,page);
  }
  void enter(){
   sample(0,View.TITLE);sample(1000,View.TITLE);sample(500,View.TITLE);
   expectTap(1,640,596);
  }
  void confirm(){
   sample(1000,View.FIRST);sample(650,View.FIRST);sample(100,View.FIRST);
  }
  void expectTap(int count,int x,int y){
   require(!failed&&taps==count&&this.x==x&&this.y==y,"expected tap #"+count+" at "+x+","+y);
  }
 }
 final Side[] lanes={new Side(0,false),new Side(1,false)};
 boolean busy(){return mask!=0;}
 void cancel(String why){failed=true;}
 void log(String step){}
 boolean alive(){return true;} // The power-change hook runs inside Main.transaction.
 /* Entry visibility */
 /* Entry frame */
 /* Entry dispatch */
 void send(boolean expected,int expectedAttempts)throws Exception{
  boolean ok=tap(1,SystemClock.now,"test",801,10);
  require(expected==ok&&a.bridge.fires==(ok?1:0)&&service.attempts==expectedAttempts&&!failed,
      "entry dispatch "+ok+" / "+expected+" attempts="+service.attempts);
 }
 static final class Learned {
  final Delayed a=new Delayed();
  int epoch=1,mask=1,preview=-1,x,y,failedEpoch=-1;
  final long deadline=SystemClock.now+25000;
  final boolean[] sent={false};
  final EntryAnchors.ServerLabel[] servers={new EntryAnchors.ServerLabel()};
  final LearnedButton[] buttons={new LearnedButton()};
  void cancel(){mask=0;epoch++;}
  void show(int i,LearnedButton b){throw new AssertionError("unexpected preview");}
  static final class LearnedButton {
   static LearnedButton teach(ByteBuffer frame,int x,int y){throw new AssertionError("unexpected teach");}
   int[] find(ByteBuffer frame){return new int[]{640,596};}
  }
  /* Learned frame */
 }
 static void noReplayBeforeCancel(boolean learned,boolean lost)throws Exception{
  EntryDispatchRegression f=new EntryDispatchRegression();
  Learned button=new Learned();
  Delayed ui=learned?button.a:f.a;
  ui.delayed=true;
  ui.bridge.uncertain=!lost;
  ui.bridge.lostReply=lost;
  for(int j=0;j<5;j++){
   SystemClock.now+=810;
   if(learned)button.frame(0,original,SystemClock.now,1);
   else try{f.tap(1,SystemClock.now,"entry",640,596);}
   catch(java.io.IOException e){f.fail(1,"no reply");}
  }
  require(ui.bridge.attempts==1&&ui.bridge.tappedMask==1&&ui.pending.size()==1,
    "only one dispatch while cancel pending, learned="+learned+" lost="+lost+" attempts="+ui.bridge.attempts);
  ui.flush();
  require(learned?button.mask==0:f.failed,"stop after uncertain input");
 }
 static void visibilityChange(boolean shown)throws Exception{
  EntryDispatchRegression f=new EntryDispatchRegression();
  f.a.visible=!shown;
  f.a.onPower=()->{
   f.a.visible=shown;
   SystemClock.now++;
   if(shown)f.onShown();else f.onHidden();
  };
  f.send(false,0); // The old frame was fresh before the change.
  f.send(false,0); // A sample from the transition millisecond is also stale.
  require(f.attempts==1,"discard the second sample before dispatch");
  SystemClock.now++;
  f.send(true,1); // A new sample can continue in either visibility state.
 }
 static void currentServer(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side side=f.lanes[0];
  side.sample(0,View.LOADING);side.sample(1800,View.LOADING);side.sample(5000,View.LOADING);
  require(!f.failed&&side.taps==0,"no tap while the server name is loading");
  side.sample(100,View.TITLE);side.sample(679,View.TITLE);
  require(side.taps==0,"wait for a stable server label");
  side.sample(1,View.TITLE);side.expectTap(1,640,596);
  side.sample(1000,View.TITLE);side.sample(7000,View.TITLE);
  side.expectTap(1,640,596); // An observation gap cannot authorize a retry.
 }
 static void independentServers(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side left=f.lanes[0],right=f.lanes[1];
  left.sample(0,View.TITLE);right.sample(0,View.LOADING);
  left.sample(900,View.TITLE);right.sample(0,View.TITLE);
  left.sample(600,View.TITLE);right.sample(0,View.CHANGED);
  left.expectTap(1,640,596);
  right.sample(679,View.CHANGED);
  require(right.taps==0,"changed default must settle independently");
  right.sample(1,View.LOADING);right.sample(900,View.CHANGED);
  require(right.taps==0,"loading interrupts a formerly stable title");
  right.sample(680,View.CHANGED);right.expectTap(1,640,596);
 }
 static void seasonalTitle(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side side=f.lanes[0];
  side.hold(View.EMPTY_THEME,3);
  require(side.titleReads==0&&side.taps==0,"a glowing button cannot replace a loaded server");
  side.sample(100,View.THEME);side.sample(800,View.THEME);
  require(side.taps==0&&side.titleReads==2,"keep the initial wait on a themed title");
  side.sample(400,View.OBSCURED);side.sample(300,View.THEME);
  side.sample(679,View.THEME);
  require(side.taps==0,"a missing caption breaks consecutive title evidence");
  side.sample(1,View.THEME);side.expectTap(1,640,596);
  side.sample(1000,View.OBSCURED);side.hold(View.THEME,10);
  side.expectTap(1,640,596);
  side.confirm();side.expectTap(2,640,623);
 }
 static void seasonalRole(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side side=f.lanes[0];
  side.hold(View.BACK_ONLY,3);side.hold(View.PROMPT_ONLY,3);
  side.hold(View.THEME_UNCHECKED,3);
  side.sample(100,View.THEME_SECOND);side.sample(100,View.BACK_ONLY);
  side.sample(100,View.THEME_SECOND);side.sample(650,View.THEME_SECOND);
  require(side.taps==0,"back, prompt and unique selection must hold together");
  side.sample(100,View.THEME_SECOND);side.expectTap(1,640,623);
  side.sample(1000,View.THEME_UNCHECKED);side.hold(View.THEME_SECOND,10);
  side.expectTap(1,640,623);
 }
 static void openServerList(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side side=f.lanes[0];
  side.sample(0,View.REGIONS);
  require(!f.failed&&side.taps==0,"ignore a transient list");
  side.sample(3000,View.REGIONS);
  require(f.failed&&side.taps==0,"stop at an open server list without picking a server");
 }
 static void missingDefault(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side side=f.lanes[0];
  side.sample(0,View.NO_DEFAULT);side.sample(800,View.NO_DEFAULT);side.sample(10200,View.NO_DEFAULT);
  require(!f.failed&&side.taps==0,"no automatic role selection");
  side.sample(1,View.NO_DEFAULT);
  require(f.failed&&side.taps==0,"stop if the default stays ambiguous");
 }
 static void currentRole(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side side=f.lanes[0];
  side.sample(0,View.TITLE);side.sample(1499,View.TITLE);
  require(side.taps==0,"wait for the title even when already populated");
  side.sample(1,View.TITLE);side.expectTap(1,640,596);
  side.sample(1000,View.FIRST);side.sample(650,View.FIRST);side.sample(100,View.THIRD);
  side.expectTap(1,640,596); // A changed default requires a fresh match.
  side.sample(100,View.NO_DEFAULT);side.sample(100,View.THIRD);
  side.expectTap(1,640,596); // Never carry a match across an ambiguous frame.
  side.sample(100,View.THIRD);side.expectTap(2,640,623);
  side.sample(1000,View.THIRD);side.sample(1000,View.THIRD);
  side.expectTap(2,640,623);
 }
 static void duelNotice()throws Exception{
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side s=f.lanes[0];s.checkDispatch=true;
  Point x=new Point(1215,59);
  String caption="前往斗技";
  require(!s.notice(500,x,caption)&&!s.notice(500,x,caption),"announcement before entering is ignored");
  s.enter();
  s.notice(1000,x,caption);s.expectTap(1,640,596);
  s.notice(500,null,caption);s.notice(500,x,caption);
  s.notice(500,x,"前往挑战");s.notice(500,x,caption);
  s.notice(1501,x,caption);s.notice(500,new Point(1216,59),caption);
  s.notice(500,x,caption);s.expectTap(1,640,596);
  s.notice(500,x,caption);s.expectTap(2,1215,59);
  s.notice(1000,x,caption);s.notice(500,x,caption);s.expectTap(2,1215,59);
  require(f.service.attempts==2,"only the enter and close buttons");
 }
 static void skinNotice()throws Exception{
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side s=f.lanes[0];s.checkDispatch=true;
  Point x=new Point(1194,52),duel=new Point(1215,59);
  String caption="皮肤公告";
  require(!s.notice(500,x,caption)&&!s.notice(500,x,caption),"ignore skin offers before login");
  s.enter();
  s.notice(1000,x,caption);s.notice(500,x,"前往斗技");s.notice(500,x,caption);
  s.notice(500,duel,caption);s.notice(500,x,caption);
  s.notice(1501,x,caption);s.notice(500,new Point(1193,52),caption);
  s.notice(500,x,caption);s.expectTap(1,640,596);
  s.notice(500,x,caption);s.expectTap(2,1194,52);
  s.notice(1000,x,caption);s.notice(500,x,caption);s.expectTap(2,1194,52);
  s.notice(500,duel,"前往斗技");s.notice(500,duel,"前往斗技");s.expectTap(3,1215,59);
  require(f.service.attempts==3,"each known notice can close only once");
 }
 static void retryBothSteps(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side s=f.lanes[0];s.checkDispatch=true;
  long deadline=f.window.deadline();
  s.enter();
  s.hold(View.TITLE,7);s.sample(999,View.TITLE);s.expectTap(1,640,596);
  s.sample(1,View.TITLE);s.hold(View.TITLE,9);s.expectTap(2,640,596);
  s.confirm();s.expectTap(3,640,623);
  s.hold(View.FIRST,7);s.sample(999,View.FIRST);s.expectTap(3,640,623);
  s.sample(1,View.FIRST);s.hold(View.FIRST,9);s.expectTap(4,640,623);
  require(f.attempts==4&&f.service.attempts==4&&f.window.deadline()==deadline,
      "one retry per step, using the same dispatch checks and deadline");
 }
 static void interruptedRetry(View interruption){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side s=f.lanes[0];
  if(interruption==View.NO_DEFAULT||interruption==View.THIRD||interruption==View.FIRST){
   s.confirm();s.expectTap(1,640,623);
   s.sample(interruption==View.FIRST?1501:1000,interruption);
   s.hold(View.FIRST,10);s.expectTap(1,640,623);
  }else{
   s.enter();s.sample(1000,interruption);
   s.hold(View.TITLE,10);s.expectTap(1,640,596);
  }
 }
 static void retryBudget(int limit){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side s=f.lanes[0];s.checkDispatch=true;
  if(limit==0)f.attempts=8;
  if(limit==1)f.window=new EntryWindow(SystemClock.now+9500-EntryWindow.ACTIVE);
  s.enter();s.hold(View.TITLE,7);
  if(limit==2)f.a.onPower=()->f.activeKey="different instance";
  s.sample(1000,View.TITLE);
  require(s.taps==1&&f.service.attempts==1&&f.failed==(limit==0),
      "retry respects the attempt cap, login window and instance identity");
  if(limit==2){
   f.activeKey="test";s.hold(View.TITLE,10);s.expectTap(1,640,596);
   require(f.attempts==2,"a stale retry cannot be replayed");
  }
 }
 Side newPickerAtHome(){
  a.slots[index].id=-1;
  Side first=lanes[index]=new Side(index,false);
  a.slots[index].id=display;
  first.picked=true;attempts=1;
  a.visible=false;
  SystemClock.now+=500;onHidden();
  return first;
 }
 // Eligibility to query a missing picker only. No process lookup or launch here.
 static void interruptedPicker(){
  EntryDispatchRegression f=new EntryDispatchRegression();
  Side existing=f.lanes[0];
  existing.picked=true;
  Side first=f.newPickerAtHome();
  long home=f.changedAt;
  SystemClock.now+=1600;
  require(first.interruptedPicker(1,home-1500,101)&&first.interruptedPicker(1,home+1500,101),
    "new launch and first picker tap near Home");
  require(!first.interruptedPicker(1,home-1501,101)&&!first.interruptedPicker(1,home+1501,101),
    "Home outside the picker interval");
  require(!existing.interruptedPicker(1,home,101),"preserve an existing display");
  require(!first.interruptedPicker(2,home,101)&&!first.interruptedPicker(1,home,102),"wrong run or display");
  for(int i=0;i<13;i++){
   f=new EntryDispatchRegression();
   first=f.newPickerAtHome();
   long sample=f.changedAt;
   switch(i){
    case 0:first.picked=false;break;
    case 1:f.attempts=0;break;
    case 2:f.attempts=2;break;
    case 3:f.a.visible=true;f.onShown();break;
    case 4:f.window=new EntryWindow(sample);break;
    case 5:f.mask=0;break;
    case 6:f.activeKey="different instance";break;
    case 7:f.a.slots[0].id++;break;
    case 8:f.service=new IBinder();break;
    case 9:f.a.active=false;break;
    case 10:f.a.disposed=true;break;
    case 11:f.a.closing=true;break;
    case 12:SystemClock.now=f.window.deadline();break;
   }
   require(!first.interruptedPicker(1,sample,101),"ineligible picker query "+i);
  }
 }
 // Stub only display creation, UI callbacks and op 7 (is game visible?).
 static final class Boot extends Main {
  int cancelledLaunch=-1,opened,done;
  final boolean protectedLaunch;
  final Boot auto=this,ui=this,dashboard=this;
  Runnable later,duringQuery;
  final Slot[] slots={new Slot(0),new Slot(1)};
  class Slot {
   int i,id=-1,received=1;
   final Slot preview=this;
   Slot(int i){this.i=i;}
   void open(boolean game,int serial,boolean renewal){
    require(protectedLaunch==renewal,"preserve launch guard across the wait for the other game");
    id=101+i;opened++;
   }
   void close(){id=-1;}
  }
  String instance(int i){return "test";}
  void postDelayed(Runnable r,int ms){later=r;}
  RunSteps.Notice notice;
  void note(String message,RunSteps.Notice state){notice=state;note(message);}
  void finishLaunch(String message,RunSteps.Notice state){if(state!=null)notice=state;opening=false;done++;}
  String call(int op,int i,Surface surface,int... args){
   require(op==7,"unexpected op");
   if(duringQuery!=null)duringQuery.run();
   return "1";
  }
  /* Launch queue */
  Boot(){this(false);}
  Boot(boolean renewal){
   protectedLaunch=renewal;opening=true;queue=7;advance(3,false,queue,renewal);
   require(later!=null&&opened==1&&opening,"second launch should be queued");
   require(notice==RunSteps.Notice.WAIT,"await manual instance selection");
  }
  void check(int expected){
   later.run();
   require(done==1&&!opening&&opened==expected&&slots[0].id==101,"preserve running game");
   require(slots[1].id==(expected==1?-1:102),"queued display");
   if(expected==2)require(notice==RunSteps.Notice.IDLE,"clear waiting notice when launch finishes");
  }
 }
 public static void main(String[] args)throws Exception{
  EntryDispatchRegression ok=new EntryDispatchRegression();ok.send(true,1);
  EntryDispatchRegression hidden=new EntryDispatchRegression();hidden.a.visible=false;hidden.send(true,1);
  visibilityChange(false);visibilityChange(true);
  for(boolean learned:new boolean[]{false,true})for(boolean lost:new boolean[]{false,true})noReplayBeforeCancel(learned,lost);
  currentServer();independentServers();seasonalTitle();seasonalRole();openServerList();missingDefault();currentRole();
  duelNotice();skinNotice();retryBothSteps();
  for(View v:new View[]{View.LOADING,View.CHANGED,View.REGIONS,View.FIRST,View.NO_DEFAULT,View.THIRD})
   interruptedRetry(v);
  for(int i=0;i<3;i++)retryBudget(i);
  interruptedPicker();
  for(int i=0;i<8;i++){
   EntryDispatchRegression f=new EntryDispatchRegression();
   int change=i;
   f.a.onPower=()->{
    switch(change){
     case 0:f.epoch++;break;
     case 1:f.activeKey="different instance";break;
     case 2:f.a.slots[0].id++;break;
     case 3:f.changedAt=SystemClock.now;break;
     case 4:f.a.disposed=true;break;
     case 5:f.mask=0;break;
     case 6:SystemClock.now+=1200;break;
     case 7:f.a.closing=true;break;
    }
   };
   f.send(false,0);
  }
  EntryDispatchRegression slow=new EntryDispatchRegression();slow.service.delay=851;slow.send(false,1);
  EntryDispatchRegression frame=new EntryDispatchRegression();
  frame.a.onPower=()->SystemClock.now+=600;frame.service.delay=600;frame.send(false,1);
  EntryDispatchRegression deadline=new EntryDispatchRegression();
  deadline.window=new EntryWindow(SystemClock.now-EntryWindow.ACTIVE+10);deadline.service.delay=10;deadline.send(false,1);
  Boot stopped=new Boot();stopped.notice=RunSteps.Notice.LOGIN_TIMEOUT;
  stopped.cancelLaunch(7);stopped.check(1);
  require(stopped.notice==RunSteps.Notice.LOGIN_TIMEOUT,"queued launch cannot erase login timeout");
  Boot active=new Boot();active.cancelLaunch(6);active.check(2);
  Boot renewal=new Boot(true);renewal.check(2);
  Boot blocked=new Boot();blocked.duringQuery=()->blocked.cancelLaunch(7);blocked.check(1);
  System.out.println("Default login, entry dispatch, picker and launch cancellation passed (56 offline scenarios)");
 }
}
