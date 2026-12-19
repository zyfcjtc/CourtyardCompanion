package dev.y700.duallab;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import static dev.y700.duallab.RunSteps.Stage.*;

/** The JVM runner inserts production methods into the two marked classes below.
 * Login completion is simulated. No Android UI, storage, displays or input. */
final class DirectStartRegression {
 private static int checks;
 static void check(boolean ok,String message){
  if(!ok)throw new AssertionError(message);
  checks++;
 }
 private static RunPlan plan(int side,int mode,int level,boolean daily){
  Battle b=new Battle(side,mode,level,mode==Battle.FRIEND?"friend":"");
  return new RunPlan("same-id","Test",b,3,daily,daily,false,new String[]{"",""},
    new boolean[]{b.uses(0),false},RunPlan.scope(0,900,"a","b",b),
    new int[]{b.uses(0)?1:0,0},new int[]{b.uses(0)?2:0,0},15);
 }
 private static RunPlan saved(){return plan(0,Battle.LOCAL,11,true);}
 private static RunPlan dailyPlan(int mask){
  return RunPlan.dailyOnly("same-id","只做日常",mask,RunPlan.dailyScope(0,900,"a","b",mask));
 }
 private static boolean start(Main a,RunPlan p){
  return a.plans.start(p,p.rounds,p.minutes,false,false,false,false,p.dailyMask());
 }
 private static void reject(Consumer<Main> change,String why){
  Main a=new Main();RunPlan p=saved();a.plans.db.record=p.encode();
  change.accept(a);
  check(!start(a,p)&&a.auto.calls==0&&a.launches==0,why+" before login");
 }
 private static void interrupted(Consumer<Main> change,String why){
  interrupted(saved(),change,why);
 }
 private static void interrupted(RunPlan p,Consumer<Main> change,String why){
  Main a=new Main();a.plans.db.record=p.encode();
  check(a.plans.start(p,p.rounds,p.minutes,true,true,p.dailyMask()==3,false,p.dailyMask()),"start before "+why);
  change.accept(a);a.auto.finish();
  check(a.launches==0&&a.panelRun.requests==0,why+" during login");
 }
 private static void invalidation(){
  Consumer<Main> replacement=a->a.plans.db.record=saved().withOptions(4,15,false).encode();
  Consumer<Main> deletion=a->a.plans.db.record=null;
  Consumer<Main> alias=a->a.dashboard.cloneAlias="other";
  Consumer<Main> user=a->a.slots[1].user=901;
  Consumer<Main> lock=a->a.unlocked=false;
  reject(replacement,"same id, different plan");interrupted(replacement,"same id, different plan");
  reject(deletion,"deleted plan");interrupted(deletion,"deleted plan");
  reject(alias,"role alias changed");interrupted(alias,"role alias changed");
  reject(user,"clone changed");interrupted(user,"clone changed");
  reject(lock,"locked");interrupted(lock,"locked");
  reject(a->a.visible=false,"background click");
  reject(a->a.opening=true,"launch in progress");
  reject(a->a.retiring=true,"shutting down");
  reject(a->a.login.busy=true,"manual login");
  reject(a->a.dashboard.current=null,"no inventory");
  interrupted(a->a.dashboard.current=null,"refresh pending");
  reject(a->a.slots[1].user=0,"duplicate users");
  reject(a->a.templates=false,"missing templates");
  reject(a->a.bridge=null,"no service");
  interrupted(a->a.bot.generation++,"old generation");
  interrupted(a->a.bot=new Tasks(a),"replaced task");
  interrupted(a->a.slots[1].id=-1,"missing display");
  interrupted(a->a.active=false,"session ended");
  interrupted(a->a.bridge=null,"lost service");
  interrupted(a->a.templates=false,"templates removed");
  interrupted(a->a.disposed=true,"destroyed");
 }
 private static void savedRun(){
  Main a=new Main();RunPlan p=saved();String record=a.plans.db.record=p.encode();
  check(a.plans.start(p,8,9,true,true,true,false,3),"saved plan with one-time choices");
  RunSteps pending=a.plans.waiting();
  check(pending!=null&&pending.login&&pending.rounds==8&&pending.minutes==9&&
    pending.index(DAILY)>=0&&pending.index(HANA)>=0&&pending.index(CLOSE)>=0,"pending outline");
  check(a.auto.mask==3&&a.launches==0&&a.plans.wantsPanel()&&a.panelRun.requests==0,
    "open displays still require login handoff");
  check(!start(a,p)&&a.auto.calls==1,"double start while login pending");
  p.number[0]=7;
  Runnable replay=a.auto.finish();
  check(a.launches==1&&a.approved.plan.encode().equals(record),"snapshot isolated from editor");
  check(a.approved.rounds==8&&a.approved.minutes==9&&a.approved.hana&&a.approved.closeGames&&
    !a.approved.once&&a.approved.dailyMask==3&&a.panelRun.requests==1,"one-time choices reached task");
  check(a.plans.waiting()==null&&!a.plans.wantsPanel(),"no continuation after login");
  check(!start(a,saved())&&a.auto.calls==1,"double start during task");
  a.bot.running=false;a.panelRun.session=null;
  replay.run();
  check(a.launches==1&&a.panelRun.requests==1,"replayed completion");
  check(start(a,saved()),"start again from saved values");a.auto.finish();
  check(a.launches==2&&a.approved.rounds==3&&a.approved.minutes==15&&!a.approved.hana&&
    !a.approved.closeGames&&a.panelRun.requests==1&&record.equals(a.plans.db.record),"no sticky options");
 }
 private static void daily(){
  Main a=new Main();
  check(a.plans.start(null,1,0,true,true,true,false,3),"plain daily");
  RunSteps pending=a.plans.waiting();
  check(a.auto.mask==3&&!pending.hasBattle&&pending.index(DAILY)>=0&&pending.index(CLOSE)>=0,
    "daily uses both accounts with no battles");
  a.auto.finish();
  check(a.launches==1&&a.approved.plan==null&&a.approved.hana&&a.approved.closeGames&&
    a.panelRun.requests==1,"daily accepted");
  Main changed=new Main();
  check(changed.plans.start(null,1,0,false,false,false,false,3),"queue daily");
  changed.slots[1].user=901;
  Runnable replay=changed.auto.finish();
  changed.slots[1].user=900;replay.run();
  check(changed.launches==0,"failed approval consumed even after restoring the account");
  Main cold=new Main();cold.active=false;cold.slots[0].id=cold.slots[1].id=-1;
  check(cold.plans.start(null,1,0,false,false,false,false,3),"allow cold login");
  cold.active=true;cold.slots[0].id=104;cold.slots[1].id=105;cold.auto.finish();
  check(cold.launches==1,"new displays ready");
 }
 private static void savedDaily(){
  for(int mask:new int[]{1,3}){
   Main a=new Main();PlanManager m=a.plans;
   RunPlan p=dailyPlan(mask);String record=p.encode();
   check(!start(a,p),"unsaved daily cannot bypass the store");
   m.db.record=record;
   for(int[] limits:new int[][]{{1,0},{-1,0},{0,1},{0,-1}})
    check(!m.start(p,limits[0],limits[1],false,false,false,false,mask),"saved daily rejects battle limits");
   check(!m.start(p,0,0,false,false,false,true,mask),"saved daily cannot run as quick battle");
   for(int other:new int[]{0,1,2,3})if(other!=mask)
    check(!m.start(p,0,0,false,false,false,false,other),"saved daily cannot change participants");
   if(mask==1)check(!m.start(p,0,0,false,false,true,false,mask),"owner daily cannot turn display off");
   check(a.auto.calls==0&&m.available(p)&&m.start(p,0,0,true,true,mask==3,false,mask),
     "start a saved daily without battle settings");
   RunSteps pending=m.waiting();
   check(a.auto.mask==mask&&pending.name.equals(p.name)&&!pending.hasBattle&&pending.rounds==0&&pending.minutes==0&&
     Arrays.equals(pending.stages,new RunSteps.Stage[]{LOGIN,DAILY,HANA,HOME,CLOSE}),"only daily stages before login");
   a.auto.finish();
   check(a.launches==1&&record.equals(a.approved.plan.encode())&&a.approved.dailyMask==mask&&
     a.approved.rounds==0&&a.approved.minutes==0&&a.approved.hana&&a.approved.closeGames&&
     !a.approved.once&&a.panelRun.requests==(mask==3?1:0),"saved daily approved without a challenge");
   interrupted(p,t->t.plans.db.record=null,"deleted daily");
   interrupted(p,t->t.plans.db.record=saved().encode(),"daily replaced by battle under same ID");
   interrupted(p,t->t.slots[0].id=-1,"missing owner display for daily");
  }
  RunPlan owner=dailyPlan(1),pair=dailyPlan(3);
  interrupted(pair,t->t.dashboard.cloneAlias="changed","saved daily clone changed");
  interrupted(pair,t->t.slots[1].id=-1,"saved daily clone display missing");
  interrupted(pair,t->t.dashboard.current=t.dashboard.current.withClones(false),"saved daily clone disabled");
  Main disabled=new Main();disabled.dashboard.current=disabled.dashboard.current.withClones(false);
  for(Main a:new Main[]{ownerOnly(),disabled}){
   PlanManager m=a.plans;m.db.record=pair.encode();
   check(!m.available(pair)&&!start(a,pair)&&a.auto.calls==0,"paired daily cannot downgrade to owner");
   m.db.record=owner.encode();
   check(m.available(owner)&&start(a,owner)&&a.auto.mask==1,"owner daily without clone");
   a.auto.finish();
   check(a.launches==1&&Arrays.equals(a.approved.steps.stages,new RunSteps.Stage[]{LOGIN,DAILY,HOME}),
     "both optional finish actions disabled");
  }
 }
 private static void quick(){
  Main a=new Main();String record=a.plans.db.record=saved().encode();
  RunPlan p=plan(1,Battle.SOLO,20,false);
  a.slots[0].id=-1;
  check(a.plans.start(p,1,0,false,false,false,true,0)&&a.auto.mask==2,"unsaved clone-only run");
  a.auto.finish();
  check(a.launches==1&&a.approved.once&&a.approved.plan.encode().equals(p.encode())&&
    a.approved.steps.index(DAILY)<0&&record.equals(a.plans.db.record),"quick does not replace same-id plan");
  Main changed=new Main();
  check(changed.plans.start(p,1,0,false,false,false,true,0),"queue quick");
  changed.slots[1].user=901;changed.auto.finish();
  check(changed.launches==0,"quick still validates scope");
  Main denied=new Main();denied.auto.refuse=true;
  check(!denied.plans.start(p,1,0,false,false,false,true,0)&&denied.auto.calls==1&&
    denied.plans.waiting()==null&&denied.launches==0,"login did not accept continuation");
 }
 private static Main ownerOnly(){
  Main a=new Main();a.dashboard.current=new Instances("0,1");a.slots[1].user=-1;a.slots[1].id=-1;return a;
 }
 private static void inventory(){
  Battle owner=plan(0,Battle.SOLO,11,false).battle;
  Main a=new Main();PlanManager m=a.plans;
  check(m.hasPair()&&m.available(owner)&&m.available(saved().battle),"inventory with both accounts");
  a.bridge=null;
  check(!m.hasPair()&&!m.available(owner),"stale inventory after disconnect");
  a.bridge=new Object();a.dashboard.current=null;
  check(!m.hasPair()&&!m.available(owner),"stale slots during refresh");
  for(String inventory:new String[]{"0,0","10,1,900","0,1,901"}){
   // Keep the original slot IDs to ensure the latest inventory is checked, too.
   a.dashboard.current=new Instances(inventory);
   check(!m.hasPair()&&!m.available(saved().battle),"stale pair "+inventory);
   check(m.hasOwner()==inventory.equals("0,1,901"),"owner validation "+inventory);
   check(!m.start(null,1,0,false,false,false,false,3),"stale paired daily "+inventory);
   interrupted(t->t.dashboard.current=new Instances(inventory),"stale inventory "+inventory);
   Main pending=new Main();
   check(pending.plans.start(null,1,0,true,true,false,false,3),"daily before inventory change");
   pending.dashboard.current=new Instances(inventory);pending.auto.finish();
   check(pending.launches==0,"daily blocked by updated inventory "+inventory);
  }
  Main missing=ownerOnly();missing.slots[0].user=-1;
  missing.dashboard.current=new Instances("0,0");
  check(!missing.plans.start(null,1,0,false,false,false,false,1)&&missing.auto.calls==0,
    "no daily without installed owner");
  Main single=ownerOnly();
  check(!single.plans.hasPair()&&single.plans.available(owner)&&!single.plans.available(saved().battle),
    "single-player inventory");
 }
 private static void cloneToggle(){
  // Leave both slots and displays populated to detect a bypass through stale IDs.
  Consumer<Main> disable=a->a.dashboard.current=a.dashboard.current.withClones(false);
  interrupted(disable,"paired plan disabled during login");
  Main a=new Main();PlanManager m=a.plans;
  RunPlan team=saved();String record=m.db.record=team.encode();
  disable.accept(a);
  check(m.taskMask()==1&&!m.hasPair()&&!start(a,team),"saved team cannot run with clones off");
  check(!m.start(null,1,0,false,false,false,false,3),"paired daily cannot run with clones off");
  for(RunPlan p:new RunPlan[]{plan(1,Battle.SOLO,20,false),plan(0,Battle.BOTH,11,false),
                            plan(0,Battle.LOCAL,11,false),plan(0,Battle.FRIEND,11,false)})
   check(!m.start(p,1,0,false,false,false,true,0),"quick mode blocked with clones off "+p.battle.kind);
  check(a.auto.calls==0&&m.start(null,1,0,true,true,false,false,1)&&a.auto.mask==1,"manual owner daily");
  a.auto.finish();
  check(a.launches==1&&a.approved.dailyMask==1&&a.approved.closeGames&&a.approved.hana,"owner-only finish");
  a.bot.running=false;
  a.dashboard.current=a.dashboard.current.withClones(true);
  check(record.equals(m.db.record)&&start(a,team)&&a.auto.mask==3,"saved team restored without edits");
  a.auto.finish();
  check(a.launches==2&&a.approved.dailyMask==3,"paired finish restored");
 }
 private static void singleAccount(){
  Main daily=ownerOnly();
  check(daily.plans.start(null,1,0,true,true,false,false,1)&&daily.auto.mask==1,"owner-only daily");
  daily.auto.finish();
  check(daily.launches==1&&daily.approved.dailyMask==1&&daily.approved.plan==null&&
    daily.approved.hana&&daily.approved.closeGames&&daily.panelRun.requests==0,"owner-only daily options");
  Main changed=ownerOnly();
  check(changed.plans.start(null,1,0,false,false,false,false,1),"queue owner-only daily");
  changed.slots[0].user=10;changed.auto.finish();
  check(changed.launches==0,"owner changed during login");
  RunPlan solo=plan(0,Battle.SOLO,11,true);
  for(Main a:new Main[]{ownerOnly(),new Main()}){
   a.plans.db.record=solo.encode();
   check(a.plans.start(solo,2,0,true,true,false,false,1)&&a.auto.mask==1,"explicit solo daily");
   a.auto.finish();
   check(a.launches==1&&a.approved.dailyMask==1&&a.approved.hana&&a.approved.closeGames&&
     a.approved.steps.index(DAILY)>=0&&a.approved.steps.index(BATTLE)>=0,"solo never expands to clone");
  }
  Main quick=ownerOnly();
  check(quick.plans.start(plan(0,Battle.SOLO,20,false),1,0,false,false,false,true,0)&&
    quick.auto.mask==1,"owner-only battle");
  quick.auto.finish();
  check(quick.launches==1&&quick.approved.dailyMask==0,"battle without daily");
  Main only=ownerOnly();PlanManager m=only.plans;
  check(!m.start(null,1,0,false,false,true,false,1),"one account cannot switch off panel");
  check(!m.start(null,1,0,false,false,false,false,3),"missing clone cannot downgrade paired daily");
  for(int mode:new int[]{Battle.LOCAL,Battle.BOTH,Battle.FRIEND}){
   RunPlan incompatible=plan(0,mode,11,false);
   m.db.record=incompatible.encode();
   check(!start(only,incompatible),"missing clone blocks saved mode "+mode);
   check(!m.start(incompatible,1,0,false,false,false,true,0),"missing clone blocks quick mode "+mode);
  }
  m.db.record=saved().encode();
  check(!start(only,saved())&&only.auto.calls==0,"saved team daily never becomes solo");
  Main both=new Main();m=both.plans;m.db.record=saved().encode();
  for(int mask:new int[]{0,1,2,4}){
   check(!m.start(null,1,0,false,false,false,false,mask),"invalid paired daily mask "+mask);
   check(!m.start(saved(),3,15,false,false,false,false,mask),"invalid team mask "+mask);
  }
  m.db.record=solo.encode();
  check(!m.start(solo,1,0,false,false,false,false,3),"cannot expand solo daily mask");
  check(!m.start(plan(0,Battle.SOLO,11,false),1,0,false,false,false,true,1)&&both.auto.calls==0,
    "battle-only run cannot request daily");
 }
 private static void badOptions(){
  Main a=new Main();PlanManager m=a.plans;
  RunPlan p=saved(),solo=plan(0,Battle.SOLO,11,false);
  m.db.record=p.encode();
  for(int[] pair:new int[][]{{0,0},{1000,0},{1,-1},{1,1000}})
   check(!m.start(p,pair[0],pair[1],false,false,false,false,3),"bad limits");
  check(!m.start(null,2,0,false,false,false,false,3),"rounds on daily");
  check(!m.start(null,1,1,false,false,false,false,3),"minutes on daily");
  check(!m.start(null,1,0,false,false,false,true,3),"quick requires battle");
  check(!m.start(p,1,0,false,false,false,true,3),"quick cannot include daily");
  check(!m.start(solo,1,0,true,false,false,true,0),"claim without daily");
  check(!m.start(solo,1,0,false,true,false,true,0),"close without daily");
  check(!m.start(solo,1,0,false,false,true,true,0),"solo display off");
  a.panelRun.tested=false;
  check(!m.start(p,1,0,false,false,true,false,3),"panel untested");
  a.panelRun.tested=true;a.panelRun.fullScreen=false;
  check(!m.start(null,1,0,false,false,true,false,3),"split screen");
  check(a.auto.calls==0,"invalid options never start login");
 }
 private static void background(){
  for(boolean resume:new boolean[]{false,true}){
   Main a=new Main();RunPlan p=saved();a.plans.db.record=p.encode();
   check(a.plans.start(p,2,0,false,false,true,false,3),"request panel");
   a.visible=false;a.panelRun.pauses++;
   if(resume)a.visible=true;
   check(!a.plans.wantsPanel(),"pause cancels pending display lease");
   a.auto.finish();
   check(a.launches==1&&a.panelRun.requests==0,"continue approved login without switching off display");
  }
 }
 private static void editorDefaults(){
  Main a=new Main();PlanManager m=a.plans;
  RunPlan p=saved();Battle b=p.battle;
  check(!m.swap(null,b,0,null)&&!m.swap(null,b,1,null),"new and quick plans never opt in");
  check(m.swap(p,b,0,null)&&!m.swap(p,b,1,null),"edit and copy retain each side");
  check(!m.swap(p,b,0,new PlanManager.Draft(false))&&m.swap(null,b,1,new PlanManager.Draft(true)),
    "explicit drafts win over both saved and default choices");
  check(!m.swap(p,plan(0,Battle.LOCAL,12,true).battle,0,null),"different dungeon does not inherit consent");
  a.dashboard.cloneAlias="changed";
  check(!m.swap(p,b,0,null),"changed accounts do not inherit consent");
 }
 private static void endRequests(){
  Main a=new Main();Keep s=new Keep(a);
  check(Keep.requestsEnd(a,s.action)&&!Keep.requestsEnd(a,"END")&&!Keep.requestsEnd(new Main(),s.action),
    "only this session's notification can request confirmation");
  a.requestEnd();AlertDialog first=AlertDialog.last;a.requestEnd();
  check(first!=null&&first==AlertDialog.last&&a.active,"one confirmation without stopping");
  first.dismiss();check(a.active,"cancel preserves displays");
  a.requestEnd();a.queue++;
  check(!Keep.requestsEnd(a,s.action),"expired notification ignored");
  AlertDialog.last.confirm();check(a.active,"old confirmation cannot end new session");
  a.requestEnd();a.retiring=true;AlertDialog.last.confirm();
  check(a.active,"automatic shutdown has priority");
  a.retiring=false;a.requestEnd();AlertDialog.last.confirm();check(!a.active,"confirmed end");
  a=ownerOnly();a.testing=true;a.requestEnd();check(!a.active,"test pad ends immediately");
 }
 public static void main(String[] args){
  editorDefaults();endRequests();
  inventory();invalidation();savedRun();daily();savedDaily();quick();cloneToggle();singleAccount();badOptions();background();
  System.out.println("Direct start and approval checks passed: "+checks);
 }
}

final class PlanManager {
 final Main a;
 final PlanStore db=new PlanStore();
 PlanManager(Main owner){a=owner;}
 static final int POSITION=1;
 static final class Draft {
  int selection=POSITION;String position="1，2";boolean swap;
  Draft(boolean swap){this.swap=swap;}
 }
 boolean swap(RunPlan original,Battle b,int i,Draft draft){
  int mode=b.kind,first=b.leader;
  /* Production editor defaults */
  return swap;
 }
 /* Production start */
}
final class PlanStore {
 String record;
 List<RunPlan> all(){return record==null?Collections.emptyList():Collections.singletonList(RunPlan.decode(record));}
}
final class Main {
 static final class Slot {int user,id;Slot(int u,int d){user=u;id=d;}}
 static final class Dashboard {
  Instances current=new Instances("0,1,900");
  String cloneAlias="b";
  String alias(int user){return user==0?"a":cloneAlias;}
 }
 final Dashboard dashboard=new Dashboard();
 final Slot[] slots={new Slot(0,101),new Slot(900,102)};
 final PlanManager plans=new PlanManager(this);
 final AutoEntry auto=new AutoEntry();
 final PanelRun panelRun=new PanelRun(this);
 static final class Login {boolean busy;boolean busy(){return busy;}}
 final Login login=new Login();
 boolean disposed,closing,retiring,opening,testing,active=true,visible=true,templates=true,unlocked=true;
 Object bridge=new Object();
 Tasks bot;
 int launches;
 PlanManager.Approval approved;
 boolean isFinishing(){return closing;}
 boolean isDestroyed(){return disposed;}
 boolean canAutomate(){return unlocked&&!disposed&&!closing;}
 void note(String ignored){}
 int queue;
 /* Production end request */
 void stopBoth(){dismissEnd();active=false;queue++;}
}
final class Keep {
 static WeakReference<Keep> running;
 static WeakReference<Main> attached;
 final WeakReference<Main> session;
 final int serial;
 final String action="session-specific";
 Keep(Main a){running=new WeakReference<>(this);session=attached=new WeakReference<>(a);serial=a.queue;}
 /* Production notification guard */
}
final class AlertDialog {
 static AlertDialog last;
 boolean shown;
 Consumer<AlertDialog> dismiss;
 java.util.function.BiConsumer<AlertDialog,Integer> accept;
 boolean isShowing(){return shown;}
 void dismiss(){shown=false;dismiss.accept(this);}
 void confirm(){accept.accept(this,1);dismiss();}
 static final class Builder {
  final AlertDialog d=new AlertDialog();
  Builder(Main a){}
  Builder setTitle(String s){return this;}
  Builder setMessage(String s){return this;}
  Builder setNegativeButton(String s,Object unused){return this;}
  Builder setPositiveButton(String s,java.util.function.BiConsumer<AlertDialog,Integer> yes){d.accept=yes;return this;}
  Builder setOnDismissListener(Consumer<AlertDialog> listener){d.dismiss=listener;return this;}
  AlertDialog show(){d.shown=true;return last=d;}
 }
}
final class AutoEntry {
 Runnable then;
 int mask,calls;
 boolean refuse;
 boolean busy(){return mask!=0;}
 void start(int participants,Runnable done){
  calls++;
  if(!refuse){mask=participants;then=done;}
 }
 Runnable finish(){
  // AutoEntry clears its pending state before invoking the continuation.
  Runnable done=then;then=null;mask=0;done.run();return done;
 }
}
final class Tasks {
 final Main a;
 int generation;
 boolean running;
 Tasks(Main owner){a=owner;}
 void launch(PlanManager.Approval approval){
  if(!approval.consume(this))return;
  a.approved=approval;a.launches++;generation++;running=true;
 }
}
final class PanelRun {
 final Main a;
 boolean tested=true,fullScreen=true;
 int pauses,requests;
 Session session;
 PanelRun(Main owner){a=owner;}
 int foreground(){return pauses;}
 boolean tested(){return tested;}
 boolean fullScreen(){return fullScreen;}
 final class Session {
  Session(Tasks task,int ignored){}
  void schedule(long delay){requests++;}
 }
 /* Production panel request */
}
