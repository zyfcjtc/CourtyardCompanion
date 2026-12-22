package dev.y700.duallab;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import android.content.SharedPreferences;
import java.util.function.Consumer;
import static dev.y700.duallab.RunSteps.Stage.*;

/** The JVM runner inserts production methods into the marked classes below.
 * Login completion is simulated. No Android UI, device storage, displays or input. */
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
 private static PlanDraft.Team teamChoice(boolean swap){
  PlanDraft.Team t=new PlanDraft.Team();t.swap=swap;return t;
 }
 private static RunPlan saved(){return plan(0,Battle.LOCAL,11,true);}
 private static RunPlan dailyPlan(int mask){
  return RunPlan.dailyOnly("same-id","只做日常",mask,RunPlan.dailyScope(0,900,"a","b",mask));
 }
 private static boolean start(Main a,RunPlan p){
  return a.plans.start(p,p.rounds,p.minutes,false,false,false,false,p.dailyMask());
 }
 private static void reject(Consumer<Main> change,String why){
  Main a=new Main();RunPlan p=saved();a.prefs.value=p.encode();
  change.accept(a);
  check(!start(a,p)&&a.auto.calls==0&&a.launches==0,why+" before login");
 }
 private static void interrupted(Consumer<Main> change,String why){
  interrupted(saved(),change,why);
 }
 private static void interrupted(RunPlan p,Consumer<Main> change,String why){
  Main a=new Main();a.prefs.value=p.encode();
  check(a.plans.start(p,p.rounds,p.minutes,true,true,p.dailyMask()==3,false,p.dailyMask()),"start before "+why);
  change.accept(a);a.auto.finish();
  check(a.launches==0&&a.panelRun.requests==0,why+" during login");
 }
 private static void invalidation(){
  Consumer<Main> replacement=a->a.prefs.value=saved().withOptions(4,15,false).encode();
  Consumer<Main> deletion=a->a.prefs.value="";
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
  reject(a->a.loadingResources=true,"cold resource restore pending");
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
  Main a=new Main();RunPlan p=saved();String record=a.prefs.value=p.encode();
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
    !a.approved.closeGames&&a.panelRun.requests==1&&record.equals(a.prefs.value),"no sticky options");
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
   a.prefs.value=record;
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
   interrupted(p,t->t.prefs.value="","deleted daily");
   interrupted(p,t->t.prefs.value=saved().encode(),"daily replaced by battle under same ID");
   interrupted(p,t->t.slots[0].id=-1,"missing owner display for daily");
  }
  RunPlan owner=dailyPlan(1),pair=dailyPlan(3);
  interrupted(pair,t->t.dashboard.cloneAlias="changed","saved daily clone changed");
  interrupted(pair,t->t.slots[1].id=-1,"saved daily clone display missing");
  interrupted(pair,t->t.dashboard.current=t.dashboard.current.withClones(false),"saved daily clone disabled");
  Main disabled=new Main();disabled.dashboard.current=disabled.dashboard.current.withClones(false);
  for(Main a:new Main[]{ownerOnly(),disabled}){
   PlanManager m=a.plans;a.prefs.value=pair.encode();
   check(!m.available(pair)&&!start(a,pair)&&a.auto.calls==0,"paired daily cannot downgrade to owner");
   a.prefs.value=owner.encode();
   check(m.available(owner)&&start(a,owner)&&a.auto.mask==1,"owner daily without clone");
   a.auto.finish();
   check(a.launches==1&&Arrays.equals(a.approved.steps.stages,new RunSteps.Stage[]{LOGIN,DAILY,HOME}),
     "both optional finish actions disabled");
  }
 }
 private static void quick(){
  Main a=new Main();String record=a.prefs.value=saved().encode();
  RunPlan p=plan(1,Battle.SOLO,20,false);
  a.slots[0].id=-1;
  check(a.plans.start(p,1,0,false,false,false,true,0)&&a.auto.mask==2,"unsaved clone-only run");
  a.auto.finish();
  check(a.launches==1&&a.approved.once&&a.approved.plan.encode().equals(p.encode())&&
    a.approved.steps.index(DAILY)<0&&record.equals(a.prefs.value),"quick does not replace same-id plan");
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
  a.bridge=new Main.Bridge();a.dashboard.current=null;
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
  RunPlan team=saved();String record=a.prefs.value=team.encode();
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
  check(record.equals(a.prefs.value)&&start(a,team)&&a.auto.mask==3,"saved team restored without edits");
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
   a.prefs.value=solo.encode();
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
   only.prefs.value=incompatible.encode();
   check(!start(only,incompatible),"missing clone blocks saved mode "+mode);
   check(!m.start(incompatible,1,0,false,false,false,true,0),"missing clone blocks quick mode "+mode);
  }
  only.prefs.value=saved().encode();
  check(!start(only,saved())&&only.auto.calls==0,"saved team daily never becomes solo");
  Main both=new Main();m=both.plans;both.prefs.value=saved().encode();
  for(int mask:new int[]{0,1,2,4}){
   check(!m.start(null,1,0,false,false,false,false,mask),"invalid paired daily mask "+mask);
   check(!m.start(saved(),3,15,false,false,false,false,mask),"invalid team mask "+mask);
  }
  both.prefs.value=solo.encode();
  check(!m.start(solo,1,0,false,false,false,false,3),"cannot expand solo daily mask");
  check(!m.start(plan(0,Battle.SOLO,11,false),1,0,false,false,false,true,1)&&both.auto.calls==0,
    "battle-only run cannot request daily");
 }
 private static void badOptions(){
  Main a=new Main();PlanManager m=a.plans;
  RunPlan p=saved(),solo=plan(0,Battle.SOLO,11,false);
  a.prefs.value=p.encode();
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
   Main a=new Main();RunPlan p=saved();a.prefs.value=p.encode();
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
  check(!m.swap(p,b,0,teamChoice(false))&&m.swap(null,b,1,teamChoice(true)),
    "explicit drafts win over both saved and default choices");
  check(!m.swap(p,plan(0,Battle.LOCAL,12,true).battle,0,null),"different dungeon does not inherit consent");
  a.dashboard.cloneAlias="changed";
  check(!m.swap(p,b,0,null),"changed accounts do not inherit consent");
 }
 private static void editorError(Runnable action,String message,String why){
  try{action.run();throw new AssertionError(why+" was accepted");}
  catch(IllegalArgumentException error){check(message.equals(error.getMessage()),why+": "+error.getMessage());}
 }
 private static void readOnly(Main a,String before,String why){
  check(before.equals(a.prefs.value)&&a.prefs.writes==0&&a.hub.saves==0,why+" wrote or notified");
 }
 private static void quickEditor(){
  Main a=new Main();String before=a.prefs.value=saved().encode();
  a.plans.new EditorSession(null,false,true).store(plan(0,Battle.LOCAL,11,false));
  readOnly(a,before,"T1 quick editor");
 }
 private static void storeError(String before,String message,String why){
  Main a=new Main();a.prefs.value=before;
  PlanManager.EditorSession session=a.plans.new EditorSession(null,false,false);
  editorError(()->session.store(saved()),message,why);
  readOnly(a,before,why);
 }
 private static void editorStore(){
  Main a=new Main();RunPlan p=saved();
  a.plans.new EditorSession(null,false,false).store(p);
  check(a.hub.saves==1&&p.id.equals(a.hub.last)&&a.prefs.writes==1&&p.encode().equals(a.prefs.value),
    "T2 OK must persist and notify once with the saved id");
  String scope=a.plans.dailyScope(3);
  storeError(RunPlan.dailyOnly("another",p.name,3,scope).encode(),"已有同名方案，请换个名称","T2 DUPLICATE");
  String[] full=new String[PlanStore.LIMIT];
  for(int i=0;i<full.length;i++)full[i]=RunPlan.dailyOnly("id"+i,"name"+i,3,scope).encode();
  storeError(String.join("\n",full),"最多可保存 "+PlanStore.LIMIT+" 个方案","T2 FULL");
  storeError("invalid","原方案存在损坏，已保留原记录","T2 DAMAGED");
  Main failed=new Main();failed.prefs.fail=true;
  editorError(()->failed.plans.new EditorSession(null,false,false).store(p),"未能保存方案，请重试","T2 FAILED");
  check(failed.prefs.value.isEmpty()&&failed.prefs.writes==1&&failed.hub.saves==0,"T2 failed commit");
 }
 private static void changedEditor(Consumer<Main> change,String message,String why){
  Main a=new Main();RunPlan p=saved();String before=a.prefs.value=p.encode();
  PlanManager.EditorSession session=a.plans.new EditorSession(p,false,false);
  session.check();
  change.accept(a);
  editorError(session::check,message,why);
  editorError(()->session.store(p.withOptions(4,15,false)),message,why+" store");
  readOnly(a,before,why);
 }
 private static void editorIdentity(){
  String identity="游戏实例或备注已变化，请重新打开方案",busy="请先结束当前操作";
  // Keep both users valid so a changed clone cannot hide behind a failed inventory check.
  changedEditor(a->{a.slots[1].user=901;a.dashboard.current=new Instances("0,1,901");},identity,"T3 clone user");
  changedEditor(a->a.dashboard.cloneAlias="new",identity,"T3 clone alias");
  changedEditor(a->a.dashboard.ownerAlias="new",identity,"T3 owner alias");
  changedEditor(a->a.bridge=new Main.Bridge(),identity,"T3 replaced bridge");
  changedEditor(a->a.bridge=null,identity,"T3 disconnected bridge");
  changedEditor(a->a.bridge.alive=false,identity,"T3 dead bridge");
  changedEditor(a->a.dashboard.current=a.dashboard.current.withClones(false),identity,"T3 clone mode");
  changedEditor(a->a.visible=false,busy,"T3 hidden");
  changedEditor(a->a.focused=false,busy,"T3 unfocused");
  changedEditor(a->a.login.busy=true,busy,"T3 busy");
 }
 private static void editorConflict(){
  Main a=new Main();RunPlan p=saved();a.prefs.value=p.encode();
  PlanManager.EditorSession session=a.plans.new EditorSession(p,false,false);
  String before=a.prefs.value=p.withOptions(9,15,false).encode();
  editorError(()->session.store(p.withOptions(4,15,false)),"方案已变化，请重新编辑","T4 concurrent edit");
  readOnly(a,before,"T4 concurrent edit");
 }
 private static void editorRetry(RunPlan original,boolean copy){
  Main a=new Main();
  if(original!=null)a.prefs.value=original.encode();
  PlanManager.EditorSession session=a.plans.new EditorSession(original,copy,false);
  PlanDraft d=new PlanDraft(original,copy,false,session.paired);
  String scope=a.plans.scope(d.selection(false));
  d.rounds="4";
  RunPlan first=d.build(scope);
  session.store(first);
  // After a failed launch, save the same draft again without losing conflict checks.
  d.rounds="5";
  RunPlan retry=d.build(scope);
  session.store(retry);
  String prefix=copy?original.encode()+"\n":"";
  check(first.id.equals(retry.id)&&a.prefs.writes==2&&a.hub.saves==2&&
    (prefix+retry.encode()).equals(a.prefs.value),"T13 retry must update one plan");
  String changed=a.prefs.value=prefix+retry.withOptions(6,15,false).encode();
  editorError(()->session.store(retry),"方案已变化，请重新编辑","T13 external edit after retry");
  check(a.prefs.writes==2&&a.hub.saves==2&&changed.equals(a.prefs.value),"T13 preserve external edit");
 }
 private static void previewGate(){
  Main a=new Main();RunPlan p=saved();a.prefs.value=p.encode();
  a.uiPreview=true;
  check(!start(a,p)&&a.auto.calls==0&&a.launches==0,"T9 preview must not queue or launch");
  a.uiPreview=false;
  check(start(a,p)&&a.auto.calls==1,"T9 normal build queues login");
  a.auto.finish();
  check(a.launches==1,"T9 normal build launches after login");
  interrupted(t->t.uiPreview=true,"T9 preview at handoff");
 }
 private static Main cold(RunPlan p){
  Main a=new Main();a.active=false;a.slots[0].id=a.slots[1].id=-1;a.prefs.value=p.encode();return a;
 }
 private static void renewal(){
  RealmOptions.Rule rule=new RealmOptions.Rule(RealmOptions.TAIKO,4,true);
  RealmOptions.Side side=new RealmOptions.Side(rule,rule,RealmOptions.PEER);
  RunPlan pair=saved().withRealm(new RealmOptions(side,side,true));
  RealmDue request=RealmDue.create(pair,1,"clone","owner",true,5000,1000,100,1).delivered();
  retryAlert(pair,request);interruptedAlert(pair,request);
  repeatedTap(pair,request);overlappingTaps(pair,request);expiryDuringProbe(pair,request);
  reminderClicks(pair,request);renewalStart(pair,request);
  Main a=cold(pair);
  check(!a.plans.renew(null)&&!a.plans.renew(RealmDue.create(pair,0,"owner","clone",false,5000,1000,100,1))&&
    !a.plans.renew(RealmDue.create(pair,0,"owner","clone",true,5000,1000,100,1))&&a.auto.calls==0,"only posted reminders");
  for(int i=0;i<2;i++){
   RealmDue card=RealmDue.create(pair,i,i==0?"owner":"clone",i==0?"clone":"owner",false,5000,1000,100,1).delivered();
   reminderClicks(pair,card);renewalStart(pair,card);
   Main onlyCard=cold(pair);
   check(onlyCard.plans.renew(card)&&onlyCard.auto.mask==3,"pair card renewal checks both identities");
   RunSteps steps=onlyCard.plans.waiting();
   check(steps.name.equals(Battle.SIDES[i]+"结界检查")&&Arrays.equals(steps.stages,
      new RunSteps.Stage[]{LOGIN,NAMES,REALM,HOME,CLOSE})&&!steps.hasBattle,"the card notification authorizes a realm check only");
   onlyCard.active=true;onlyCard.slots[0].id=104;onlyCard.slots[1].id=105;
   onlyCard.auto.finish();
   check(onlyCard.launches==1&&onlyCard.approved.renewal==card&&!onlyCard.approved.hana&&
     onlyCard.approved.closeGames&&onlyCard.approved.rounds==0,"typed approval survives cold login");
  }
  dueAlerts(pair);
  check(a.plans.renew(request)&&a.auto.mask==3,"peer renewal logs into both accounts");
  check(!a.plans.renew(request)&&a.auto.calls==1,"no concurrent renewal");
  RunSteps outline=a.plans.waiting();
  check(outline.name.equals("分身结界检查")&&Arrays.equals(outline.stages,new RunSteps.Stage[]{LOGIN,NAMES,REALM,HOME,CLOSE})&&
    !outline.hasBattle&&outline.minutes==0&&outline.rounds==0,"renewal never runs the source battle or daily");
  a.active=true;a.slots[0].id=104;a.slots[1].id=105;Runnable replay=a.auto.finish();
  check(a.launches==1&&a.approved.renewal==request&&a.approved.renewal.side==1&&a.approved.dailyMask==3&&
    a.approved.rounds==0&&a.approved.minutes==0&&!a.approved.hana&&a.approved.closeGames&&!a.approved.once&&
    a.panelRun.requests==0,"renew only the requesting side and close the new games");
  a.bot.running=false;replay.run();
  check(a.launches==1,"renewal continuation cannot replay");
  RunPlan owner=dailyPlan(1).withRealm(new RealmOptions(
    new RealmOptions.Side(null,rule,RealmOptions.FRIENDS),RealmOptions.Side.OFF,true));
  Main solo=cold(owner);
  check(solo.plans.renew(RealmDue.create(owner,0,"owner",true,5000,1000,100,1).delivered())&&
    solo.auto.mask==1,"single-account renewal logs into the owner only");
  for(Consumer<Main> change:Arrays.<Consumer<Main>>asList(m->m.active=true,m->m.slots[0].id=89,m->m.visible=false,
    m->m.focused=false,m->m.unlocked=false,m->m.bridge=null,m->m.bridge.alive=false,m->m.uiPreview=true,
    m->m.dashboard.cloneAlias="new",m->m.dashboard.current=null,m->m.prefs.value="",
    m->m.prefs.value=pair.withOptions(2,10,false).encode(),m->m.prefs.value=pair.withRealm(RealmOptions.OFF).encode())){
   Main invalid=cold(pair);change.accept(invalid);
   check(!invalid.plans.renew(request)&&invalid.auto.calls==0,"renewal requires the saved snapshot and unlocked idle foreground");
  }
  for(Consumer<Main> change:Arrays.<Consumer<Main>>asList(m->m.bridge=new Main.Bridge(),m->m.bridge.alive=false,
    m->m.prefs.value="",m->m.unlocked=false,m->m.dashboard.cloneAlias="new")){
   Main pending=cold(pair);check(pending.plans.renew(request),"queue renewal for interruption test");
   pending.active=true;pending.slots[0].id=53;pending.slots[1].id=54;
   change.accept(pending);pending.auto.finish();
   check(pending.launches==0,"revalidate approval before acting on renewal");
  }
  Main normal=cold(pair);
  check(start(normal,pair)&&!normal.auto.renewal&&normal.plans.waiting().index(REALM)>=0,"regular saved runs keep the realm stage");
  normal.active=true;normal.slots[0].id=54;normal.slots[1].id=55;normal.auto.finish();
  check(normal.approved.renewal==null&&normal.approved.rounds==3,"renewal authority never leaks into normal runs");
  Main edit=cold(pair);
  PlanManager.EditorSession session=edit.plans.new EditorSession(pair,false,false);
  session.store(pair);check(edit.cancelled==null,"unchanged plan keeps alarms");
  session.store(pair.withRealm(RealmOptions.OFF));check(pair.id.equals(edit.cancelled),"editing cancels old alarms");
 }
 private static void failureNotices(){
  Main a=new Main();
  NotificationManager n=a.notifications;
  a.alarm.records.put("sentinel","existing renewal");
  a.uiPreview=true;
  check(!RealmReminders.failure(a,0,"挂卡","未确认",true),"preview cannot post alerts");
  a.uiPreview=false;a.disposed=true;
  check(!RealmReminders.failure(a,0,"挂卡","未确认",true),"disposed session cannot post alerts");
  a.disposed=false;a.notifyEnabled=false;
  check(!RealmReminders.failureEnabled(a)&&!RealmReminders.failure(a,1,"寄养","未确认",true),
    "app notifications disabled");
  a.notifyEnabled=true;n.blocked="realm_failure";
  check(!RealmReminders.failureEnabled(a)&&!RealmReminders.failure(a,1,"寄养","未确认",true)&&n.posts==0,
    "failure channel disabled");
  n.blocked=null;n.missing=true;
  check(!RealmReminders.failure(a,1,"寄养","未确认",true)&&n.posts==0,"channel creation can fail silently");
  n.restoreBlocked=true;
  check(!RealmReminders.failure(a,1,"寄养","未确认",true)&&n.posts==0,"new channel restores previous disabled state");
  n.blocked="realm_due";
  check(!RealmReminders.enabled(a)&&RealmReminders.failureEnabled(a)&&
    RealmReminders.failure(a,1,"寄养","页面超时",true),"alerts independent of renewal reminders");
  Notification alert=n.posted;
  check(n.posts==1&&n.id!=41&&n.id!=7&&"realm_failure".equals(alert.channel)&&
    alert.title.contains("分身")&&alert.title.contains("寄养")&&alert.text.contains("继续")&&
    alert.text.contains("页面超时"),"failure and next step visible");
  check(alert.hidden&&alert.intent.immutable&&alert.intent.click.target==Main.class&&
    alert.intent.click.getAction().equals(Keep.CONSOLE)&&RealmReminders.consume(a,alert.intent.click)==null,
    "private status notification can only open the console");
  String tag=n.tag;
  check(RealmReminders.failure(a,0,"挂卡","无法回庭院",false)&&
    !tag.equals(n.tag)&&n.posted.title.contains("本体")&&n.posted.text.contains("停止"),
    "stopped and recovered notices use separate account slots");
  check(RealmReminders.failure(a,-1,"结界管理","无法识别角色",false)&&
    !n.posted.title.contains("分身")&&!n.posted.title.contains("本体"),"unknown account stays anonymous");
  String detail="返回庭院时无法确认本体昵称。寄养提醒已登记。分身寄养尚未检查";
  check(RealmReminders.failure(a,0,"已寄养，返回庭院",detail,false)&&
    n.posted.title.equals("本体 · 已寄养，返回庭院异常")&&n.posted.text.contains(detail)&&
    n.posted.text.contains("已停止")&&n.posted.intent.click.getAction().equals(Keep.CONSOLE)&&
    n.posted.hidden&&"realm_failure".equals(n.posted.channel),
    "a confirmed foster result remains visible in a private return failure alert");
  n.deny=true;
  check(!RealmReminders.failure(a,0,"育成","提示",true)&&n.posts==4,"notification dispatch failure is isolated");
  check(a.alarm.records.get("sentinel").equals("existing renewal")&&a.alarm.writes==0&&a.auto.calls==0&&a.launches==0,
    "posting and reading failure notices never modify renewals or start a game");
 }
 private static void fixedColumnAlarms(RunPlan pair){
  RealmOptions.Side fixed=new RealmOptions.Side(null,pair.realm.side(0).foster,RealmOptions.PEER,
    RealmOptions.N,4,false,false,RealmOptions.N,false,false);
  RunPlan p=pair.withRealm(new RealmOptions(fixed,fixed,true));
  Main a=cold(p);a.left=600000;
  String id="0B2"+new String(new char[90]).replace('\0','R'),key=RealmDue.key(p.id,1,true);
  check(RealmReminders.schedule(a,p,1,"clone","owner",true,600000,id)&&
    RealmDue.decode(a.alarm.records.get(key)).matchesPortrait(id),"verified fixed slot saves a digest");
  check(RealmReminders.schedule(a,p,1,"clone","owner",true,600000,null)&&
    RealmDue.decode(a.alarm.records.get(key)).matchesPortrait(id),"same active timer retains the proof");
  check(RealmReminders.schedule(a,p,1,"clone","replacement",true,600000,null)&&
    !RealmDue.decode(a.alarm.records.get(key)).hasPortrait(),"do not transfer fixed slot proof to another partner");
  check(RealmReminders.schedule(a,pair,1,"clone","owner",true,600000,id)&&
    !RealmDue.decode(a.alarm.records.get(key)).hasPortrait(),"automatic choice is never pinned");
 }
 private static void dueAlerts(RunPlan pair){
  fixedColumnAlarms(pair);
  for(boolean foster:new boolean[]{false,true})for(int side=0;side<2;side++){
   Main a=cold(pair);
   RealmDue d=RealmDue.create(pair,side,"role","peer",foster,5000,1000,100,1);
   a.alarm.save(d);
   Intent alarm=new Intent().setAction("dev.y700.duallab.REALM_DUE").setIdentifier(d.key());
   RealmReminders receiver=new RealmReminders();
   receiver.onReceive(a,alarm);
   check(a.notifications.posts==0,"alarm without a token");
   alarm.token=d.nonce;
   receiver.onReceive(a,alarm);receiver.onReceive(a,alarm);
   Notification n=a.notifications.posted;
   check(a.notifications.posts==1&&a.auto.calls==0&&a.launches==0,"alarm posts once and cannot start a game");
   check(n.hidden&&n.title.equals(Battle.SIDES[side]+(foster?"寄养":"结界卡")+"预计已到期")&&
     n.text.equals("点此执行该账号已开启的结界任务")&&
     n.action!=null&&n.action.title.equals("检查"+Battle.SIDES[side]+"结界"),"both alerts describe the full account check");
   check(n.intent.click.getAction().equals("dev.y700.duallab.REALM_CHECK"),"new scope has a separate click action");
   check(n.action.auth&&n.intent==n.action.intent&&n.intent.immutable&&n.intent.once&&
     n.intent.click.target==Main.class&&n.intent.click.id.equals(d.key()),"locked one-shot notification");
   RealmDue consumed=RealmReminders.consume(a,n.intent.click);
   check(consumed!=null&&consumed.side==side&&consumed.foster==foster&&
     RealmReminders.consume(a,n.intent.click)==null,"typed tap is consumed once");
  }
 }
 private static Intent tap(RealmDue d){
  return new Intent().setAction(RealmReminders.CHECK).setIdentifier(d.key()).putExtra("nonce",d.nonce);
 }
 private static void repeatedTap(RunPlan pair,RealmDue d){
  Main a=cold(pair);a.alarm.save(d);
  a.onNewIntent(tap(d));a.onNewIntent(tap(d));
  check(a.probes==0&&a.auto.calls==0,"no game probe before resume");
  a.onResume();if(!a.ui.actions.isEmpty())a.ui.next();
  check(a.auto.calls==1&&a.ui.actions.isEmpty()&&a.alarm.records.isEmpty(),
    "duplicate delivery before resume must still launch exactly once");
  Main stopped=cold(pair);stopped.alarm.save(d);
  for(int i=0;i<4*PlanStore.LIMIT+1;i++)stopped.onNewIntent(tap(d));
  check(stopped.pendingClicks()==4*PlanStore.LIMIT,"exported activity bounds the resume queue");
  stopped.cancelClick();stopped.onResume();
  check(stopped.pendingClicks()==0&&stopped.probes==0,"lifecycle cancellation drops queued clicks");
 }
 private static void overlappingTaps(RunPlan pair,RealmDue first){
  RealmDue second=RealmDue.create(pair,0,"owner","clone",false,5000,1000,100,1).delivered();
  for(int phase=0;phase<3;phase++){
   Main a=cold(pair);a.alarm.save(first);a.alarm.save(second);
   a.onNewIntent(tap(first));
   if(phase!=1)a.onResume();
   a.onNewIntent(tap(second));
   // A callback may run before the next resume, after it, or both taps may arrive together.
   if(phase==0)a.ui.next();
   a.onResume();
   if(phase!=0)a.ui.next();
   check(a.auto.calls==1&&!a.alarm.records.containsKey(first.key())&&a.alarm.records.size()==1,
     "first reminder starts alone, phase "+phase);
   Intent retry=a.notifications.posted.intent.click;
   check(second.key().equals(retry.id)&&!second.nonce.equals(retry.token)&&
     RealmReminders.consume(a,tap(second))==null,"second reminder has a fresh action, phase "+phase);
   a.auto.finish();
   a.onNewIntent(retry);a.onResume();a.ui.next();
   check(a.auto.calls==2&&a.alarm.records.isEmpty(),"second reminder works after first login, phase "+phase);
  }
 }
 private static void expiryDuringProbe(RunPlan pair,RealmDue d){
  Main a=cold(pair);a.alarm.save(d);a.left=1-RealmDue.WINDOW;
  a.onNewIntent(tap(d));a.onResume();
  check(a.notifications.posted.timeout==1,"retry keeps the original expiry");
  a.left--;a.ui.next();
  check(a.auto.calls==0&&RealmReminders.consume(a,a.notifications.posted.intent.click)==null,
    "expiry during a game probe prevents launch and retry");
 }
 private static void interruptedAlert(RunPlan pair,RealmDue d){
  for(int phase=0;phase<3;phase++){
   Main a=cold(pair);a.alarm.save(d);a.onNewIntent(tap(d));
   if(phase==0)a.cancelClick();
   if(phase==1)a.unlocked=false;
   if(phase==2)a.visible=false;
   a.onResume();
   check(a.auto.calls==0&&a.probes==0&&a.notifications.posted!=null,
     "interrupted system tap needs a fresh notification, phase "+phase);
   a.visible=a.unlocked=true;
   check(RealmReminders.consume(a,tap(d))==null,"interrupted tap cannot be reused");
   a.onNewIntent(a.notifications.posted.intent.click);a.onResume();a.ui.next();
   check(a.auto.calls==1&&a.alarm.records.isEmpty(),"explicit retry after interruption");
  }
  Main failed=cold(pair);failed.alarm.save(d);failed.notifications.deny=true;
  failed.onNewIntent(tap(d));failed.onResume();
  RealmDue fallback=failed.alarm.armed;
  check(fallback!=null&&!fallback.posted&&!fallback.nonce.equals(d.nonce)&&failed.probes==0,
    "a failed re-post arms one notification-only retry");
  failed.notifications.deny=false;
  new RealmReminders().onReceive(failed,new Intent().setAction("dev.y700.duallab.REALM_DUE")
     .setIdentifier(fallback.key()).putExtra("nonce",fallback.nonce));
  check(failed.notifications.posts==1&&failed.auto.calls==0,"re-post recovery cannot start login");
 }
 private static void retryAlert(RunPlan pair,RealmDue d){
  Main a=cold(pair);a.alarm.save(d);
  Intent click=tap(d);
  a.busyMask=2;
  a.onNewIntent(click);a.onResume();a.ui.next();
  check(a.auto.calls==0&&a.notifications.posted!=null&&!a.alarm.records.isEmpty(),
    "a game already open must leave a retryable notification");
  check(a.lastNote.contains("提醒已保留"),"tell users that a rejected reminder is still available");
  Intent again=a.notifications.posted.intent.click;
  check(!again.token.equals(d.nonce)&&RealmReminders.consume(a,click)==null,
    "failed startup invalidates the original tap");
  a.busyMask=0;
  a.onNewIntent(again);a.onResume();a.ui.next();
  check(a.auto.calls==1&&a.alarm.records.isEmpty()&&RealmReminders.consume(a,again)==null,
    "retry launches exactly once and retires the alert");
 }
 private static void reminderClicks(RunPlan pair,RealmDue request){
  Main a=cold(pair);
  Intent click=new Intent();click.id=request.key();a.alarm.save(request);
  check(RealmReminders.consume(a,click)==null&&a.alarm.writes==0,"forged explicit intent cannot consume a reminder");
  click.token=request.nonce;
  click.setAction("dev.y700.duallab.REALM_RENEW");
  check(RealmReminders.consume(a,click)==null&&a.alarm.writes==0,"legacy single-task clicks cannot start additional tasks");
  click.setAction("dev.y700.duallab.REALM_CHECK");
  click.flags=Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY;
  check(RealmReminders.consume(a,click)==null,"no replay from recents");
  click.flags=0;click.id=RealmDue.key(pair.id,request.side,!request.foster);
  check(RealmReminders.consume(a,click)==null,"a token is bound to its action");
  click.id=RealmDue.key(pair.id,1-request.side,request.foster);
  check(RealmReminders.consume(a,click)==null,"a token is bound to its slot");
  click.id=request.key();a.notifyEnabled=false;
  check(RealmReminders.consume(a,click)==null&&a.alarm.writes==0,"notification channel disabled");
  a.notifyEnabled=true;a.alarm.fail=true;
  check(RealmReminders.consume(a,click)==null,"cannot authorize when replacing the one-shot token failed");
  a.alarm.fail=false;
  RealmDue used=RealmReminders.consume(a,click);
  check(used!=null&&!used.nonce.equals(request.nonce)&&used.encode().equals(a.alarm.records.get(used.key()))&&
    RealmReminders.consume(a,click)==null,"consume and persistently invalidate a click before dispatch");
  a.prefs.value="";a.alarm.save(request);
  check(RealmReminders.consume(a,click)==null,"deleted plan cannot be renewed");
 }
 private static void renewalStart(RunPlan pair,RealmDue request){
  Main ready=cold(pair);ready.bridge=null;
  ready.click(request);
  check(ready.auto.calls==0&&ready.probes==0,"cold notification waits for Shizuku");
  Object firstPending=ready.pendingProbe();
  ready.onNewIntent(new Intent().setAction("dev.y700.duallab.REALM_CHECK")
    .setIdentifier(RealmDue.key(pair.id,request.side,!request.foster)));
  ready.onResume();
  check(firstPending!=null&&firstPending==ready.pendingProbe()&&ready.pendingClicks()==0,
     "second notification cannot replace a pending login");
  ready.bridge=new Main.Bridge();ready.ui.next();
  check(ready.probes==3&&ready.auto.calls==0,"check both processes before login");
  ready.ui.next();
  check(ready.auto.mask==3&&ready.auto.calls==1&&ready.auto.renewal,"notification login requires a fresh process check for each launch");
  Main timeout=cold(pair);timeout.dashboard.current=null;timeout.click(request);
  SystemClock.now+=16000;timeout.dashboard.current=new Instances("0,1,900");timeout.ui.next();
  check(timeout.auto.calls==0&&timeout.probes==0,"no delayed renewal after startup timeout");
  check(timeout.lastNote.contains("提醒已保留"),"cold start timeout tells users they can retry");
  for(int mask:new int[]{1,2}){
   Main busy=cold(pair);busy.busyMask=mask;busy.click(request);busy.ui.next();
   check(busy.auto.calls==0,"do not close an already running game");
  }
  for(Consumer<Main> change:Arrays.<Consumer<Main>>asList(m->m.queue++,m->m.dashboard.revision++,
     m->m.bridge=new Main.Bridge(),m->m.focused=false,m->m.unlocked=false,m->m.visible=false,
     m->m.prefs.value="",m->m.active=true,m->m.hub.tab=Main.Hub.EDITOR,Main::cancelClick)){
   Main pending=cold(pair);pending.click(request);change.accept(pending);pending.ui.next();
   check(pending.auto.calls==0,"stale or cancelled foreground probe");
  }
 }
 private static void gameProbe()throws Exception{
  Probe p=new Probe();
  check("absent".equals(p.absent(0,0))&&"absent".equals(p.absent(1,900)),"verified users with no game process");
  check("unknown".equals(p.absent(1,0))&&"unknown".equals(p.absent(0,900))&&
    "unknown".equals(p.absent(1,901))&&"unknown".equals(p.absent(2,900))&&p.probes==2,
    "cannot query arbitrary users or the wrong side");
  for(String s:new String[]{"","2 (TOP)","16 (CACHED_ACTIVITY)","20","20 (NONEXISTENT) extra"}){
   p.state=s;check("unknown".equals(p.absent(0,0)),"fail closed for running or ambiguous state");
  }
 }
 private static void delayedGameLaunch()throws Exception{
  int renewal=Probe.launchMode(true),normal=Probe.launchMode(false);
  check(renewal!=normal&&normal==1,"legacy game launches preserve their mode");
  for(String state:new String[]{"2 (TOP)","16 (CACHED_ACTIVITY)","","20"}){
   Probe service=new Probe();
   check(service.absent(0,0).equals("absent")&&service.absent(1,900).equals("absent"),"preflight");
   service.launch(0,renewal,0);
   check(service.starts==1&&service.probes==3&&service.launched[0]==0,"owner rechecked and launched");
   service.duringDisplayLookup=()->service.state=state;
   try{service.launch(1,renewal,900);throw new AssertionError("took over an existing clone");}
   catch(IOException denied){
    check(service.starts==1&&service.probes==4&&service.lastUser==900&&service.launched[1]==-1,
      "refuse a running or ambiguous clone immediately before start-activity");
   }
   service.launch(1,normal,900);
   check(service.probes==4&&service.starts==2&&service.launched[1]==900,"normal login still accepts existing games");
  }
  Probe existing=new Probe();existing.state="2 (TOP)";
  try{existing.launch(0,renewal,0);throw new AssertionError("took over an existing owner");}
  catch(IOException denied){check(existing.starts==0&&existing.launched[0]==-1,"no owner takeover");}
  Probe clean=new Probe();
  clean.launch(1,renewal,900);
  check(clean.probes==1&&clean.starts==1&&clean.launched[1]==900,"a clean clone is still accepted");
  // A previous launch request only opened the system picker. A separate manual
  // launch races with its retry and must not inherit the earlier close permission.
  clean.state="2 (TOP)";
  try{clean.launch(1,renewal,900);throw new AssertionError("picker retry took over a manual launch");}
  catch(IOException denied){check(clean.starts==1&&clean.launched[1]==-1,"discard stale launch record on a refused retry");}
  try{clean.launch(0,0,0);throw new AssertionError("invalid launch mode");}
  catch(IOException denied){check(clean.starts==1&&clean.launched[0]==-1,"unknown launch mode fails closed");}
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
 public static void main(String[] args)throws Exception{
  renewal();failureNotices();gameProbe();delayedGameLaunch();
  editorDefaults();quickEditor();editorStore();editorIdentity();editorConflict();previewGate();endRequests();
  editorRetry(saved(),false);editorRetry(null,false);editorRetry(saved(),true);
  inventory();invalidation();savedRun();daily();savedDaily();quick();cloneToggle();singleAccount();badOptions();background();
  System.out.println("Direct start and approval checks passed: "+checks);
 }
}

class SystemClock { static long now; static long elapsedRealtime(){return now;} }
final class Probe {
 String state="20 (NONEXISTENT)";
 int probes,starts,lastUser;
 final int[] launched={-1,-1};
 Runnable duringDisplayLookup;
 String component(int user){return "game/.Main";}
 int targetScreen(int side){
  if(duringDisplayLookup!=null)duringDisplayLookup.run();
  return 101+side;
 }
 void run(String... args){
  if(!args[2].equals("start-activity"))throw new AssertionError("unexpected command");
  starts++;
 }
 int current(){return 0;}
 int[] profiles(int owner){return new int[]{owner,900};}
 String gameState(int user){lastUser=user;probes++;return state;}
 /* Production game probe */
}
class Intent {
 static final String ACTION_MAIN="android.intent.action.MAIN";
 static final int FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY=0x100000;
 String token,id;int flags;
 static final int FLAG_ACTIVITY_CLEAR_TOP=1,FLAG_ACTIVITY_SINGLE_TOP=2;
 Class<?> target;
 String action="dev.y700.duallab.REALM_CHECK";
 Intent(){}
 Intent(Context c,Class<?> target){this.target=target;}
 Intent setAction(String value){action=value;return this;}
 Intent setIdentifier(String value){id=value;return this;}
 Intent putExtra(String key,String value){if(key.equals("nonce"))token=value;return this;}
 Intent addFlags(int more){flags|=more;return this;}
 String getAction(){return action;}
 String getIdentifier(){return id;}
 String getStringExtra(String key){return "nonce".equals(key)?token:null;}
 int getFlags(){return flags;}
}
class PendingIntent {
 static final int FLAG_IMMUTABLE=1,FLAG_NO_CREATE=2,FLAG_CANCEL_CURRENT=4,FLAG_ONE_SHOT=8;
 Intent click;boolean immutable,once;
 static PendingIntent getBroadcast(Context c,int code,Intent i,int flags){return getActivity(c,code,i,flags);}
 static PendingIntent getActivity(Context c,int code,Intent i,int flags){
  PendingIntent p=new PendingIntent();p.click=i;p.immutable=(flags&FLAG_IMMUTABLE)!=0;
  p.once=(flags&FLAG_ONE_SHOT)!=0;return p;
 }
}
class Notification {
 static final int VISIBILITY_PRIVATE=0;
 static final String CATEGORY_ERROR="err",CATEGORY_REMINDER="reminder";
 Action action;
 static class Action {
  String title;PendingIntent intent;boolean auth;
  static class Builder {
   final Action action=new Action();
   Builder(Object icon,String title,PendingIntent p){action.title=title;action.intent=p;}
   Builder setAuthenticationRequired(boolean value){action.auth=value;return this;}
   Action build(){return action;}
  }
 }
 String channel,title,text;boolean hidden,autoCancel,onlyAlertOnce;long timeout;
 PendingIntent intent;
 static class BigTextStyle {BigTextStyle bigText(String text){return this;}}
 static class Builder {
  final Notification n=new Notification();
  Builder(Context c,String channel){n.channel=channel;}
  Builder setSmallIcon(int icon){return this;}
  Builder setContentTitle(String title){n.title=title;return this;}
  Builder setContentText(String text){n.text=text;return this;}
  Builder setStyle(BigTextStyle style){return this;}
  Builder setVisibility(int v){n.hidden=v==VISIBILITY_PRIVATE;return this;}
  Builder setCategory(String category){return this;}
  Builder setAutoCancel(boolean cancel){n.autoCancel=cancel;return this;}
  Builder setOnlyAlertOnce(boolean once){n.onlyAlertOnce=once;return this;}
  Builder setTimeoutAfter(long timeout){n.timeout=timeout;return this;}
  Builder addAction(Action action){n.action=action;return this;}
  Builder setContentIntent(PendingIntent intent){n.intent=intent;return this;}
  Notification build(){return n;}
 }
}
class NotificationChannel {
 final int importance;
 NotificationChannel(String id,String name,int value){importance=value;}
 int getImportance(){return importance;}
}
class NotificationManager {
 static final int IMPORTANCE_DEFAULT=3,IMPORTANCE_NONE=0;
 final Context c;
 int posts,id;String tag,blocked;boolean deny;
 Notification posted;boolean missing,restoreBlocked;
 NotificationManager(Context owner){c=owner;}
 void cancel(String key,int id){}
 boolean areNotificationsEnabled(){return c.notifyEnabled;}
 NotificationChannel getNotificationChannel(String channel){
  if(missing)return null;
  return new NotificationChannel(channel,channel,channel.equals(blocked)?IMPORTANCE_NONE:IMPORTANCE_DEFAULT);
 }
 void createNotificationChannel(NotificationChannel channel){
  if(missing&&restoreBlocked){missing=false;blocked="realm_failure";}
 }
 void notify(String tag,int id,Notification n){
  if(deny)throw new SecurityException();
  posts++;this.tag=tag;this.id=id;posted=n;
 }
}
class AlarmPrefs {
 final java.util.Map<String,String> records=new java.util.HashMap<>();
 String pending,next;int writes;boolean fail;RealmDue armed;
 void save(RealmDue d){records.put(d.key(),d.encode());}
 String getString(String key,String fallback){return records.getOrDefault(key,fallback);}
 AlarmPrefs edit(){return this;}
 AlarmPrefs putString(String key,String data){pending=key;next=data;return this;}
 boolean commit(){writes++;if(fail)return false;records.put(pending,next);return true;}
}
class Context {
 final AlarmPrefs alarm=new AlarmPrefs();long left;
 boolean notifyEnabled=true;
 final NotificationManager notifications=new NotificationManager(this);
 NotificationManager getSystemService(Class<NotificationManager> type){return notifications;}
}
final class RealmReminders {
 static void cancel(Main a,String id){a.cancelled=id;}
 private static void clear(Context c,String key){c.alarm.records.remove(key);}
 private static int boot(Context c){return 1;}
 private static void arm(Context c,RealmDue due,long left){if(left<=0)throw new AssertionError("unexpected early alarm");c.alarm.armed=due;}
 private static final int ID=41;
 private static AlarmPrefs db(Context c){return c.alarm;}
 private static long remaining(Context c,RealmDue d){return c.left;}
 /* Production realm alerts */
 /* Production reminder click */
}
final class PlanManager {
 final Main a;
 final PlanStore db;
 PlanManager(Main owner){a=owner;db=new PlanStore(a);}
 boolean swap(RunPlan original,Battle b,int i,PlanDraft.Team draft){
  return PlanDraft.defaults(original,b,i,scope(b),draft).swap;
 }
 void toast(String ignored){}
 /* Production start */
}
/* In-memory preferences */
final class Main extends Context {
 final Prefs prefs=new Prefs();
 SharedPreferences getSharedPreferences(String name,int mode){return prefs.getSharedPreferences(name,mode);}
 static final class Hub {
  static final int EDITOR=6,HOME=0;
  int saves,tab;
  void show(int page){tab=page;}
  void started(){}
  String last;
  void planSaved(String id){saves++;last=id;}
 }
 final Hub hub=new Hub();
 interface IBinder {}
 static final class Bridge implements IBinder {
  /* Production probe opcode */
  boolean alive=true;
  boolean isBinderAlive(){return alive;}
 }
 final java.util.concurrent.Executor work=Runnable::run;
 static final class Ui {
  java.util.ArrayDeque<Runnable> actions=new java.util.ArrayDeque<>();
  void postDelayed(Runnable r,long delay){post(r);}
  void removeCallbacks(Runnable r){actions.remove(r);}
  void post(Runnable r){actions.add(r);}
  void next(){actions.remove().run();}
 }
 final Ui ui=new Ui();
 int probes,busyMask;
 String checked(java.util.function.BooleanSupplier valid,int op,int i,int user){
  if(op!=15||user!=slots[i].user||!valid.getAsBoolean())throw new AssertionError("incorrect game probe");
  probes|=1<<i;
  return (busyMask&(1<<i))==0?"absent":"unknown";
 }
 final Updates updates=new Updates();
 static final class Updates {void resumed(){}}
 int pendingClicks(){return reminderIntents.size();}
 Object pendingProbe(){return reminder;}
 void click(RealmDue d){alarm.save(d);reminder=new RenewalStart(d);reminder.run();}
 void cancelClick(){cancelReminder();}
 /* Production renewal start */
 static final class Slot {int user,id;Slot(int u,int d){user=u;id=d;}}
 static final class Dashboard {
  int revision;
  boolean failed;
  Instances current=new Instances("0,1,900");
  String ownerAlias="a",cloneAlias="b";
  String alias(int user){return user==0?ownerAlias:cloneAlias;}
 }
 final Dashboard dashboard=new Dashboard();
 final Slot[] slots={new Slot(0,101),new Slot(900,102)};
 final PlanManager plans=new PlanManager(this);
 final AutoEntry auto=new AutoEntry();
 final PanelRun panelRun=new PanelRun(this);
 static final class Login {boolean busy;boolean busy(){return busy;}}
 final Login login=new Login();
 boolean disposed,closing,retiring,opening,testing,active=true,visible=true,templates=true,unlocked=true;
 boolean loadingResources,uiPreview,focused=true,interactive=true;
 Bridge bridge=new Bridge();
 final class Power {boolean isInteractive(){return interactive;}}
 final class Keys {boolean isKeyguardLocked(){return !unlocked;}}
 final Power power=new Power();
 final Keys keys=new Keys();
 Tasks bot;
 int launches;
 String cancelled;
 PlanManager.Approval approved;
 boolean isFinishing(){return closing;}
 boolean isDestroyed(){return disposed;}
 boolean hasWindowFocus(){return focused;}
 /* Production automation gate */
 String sessionTitle(boolean ignored){return "session";}
 String lastNote="";
 void note(String message){lastNote=message;}
 int queue;
 /* Production end request */
 void stopBoth(){dismissEnd();active=false;queue++;}
}
final class Keep {
 static final String CONSOLE="dev.y700.duallab.OPEN_CONSOLE";
 static WeakReference<Keep> running=new WeakReference<>(null);
 static WeakReference<Main> attached=new WeakReference<>(null);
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
 boolean refuse,renewal;
 boolean busy(){return mask!=0;}
 void start(int participants,Runnable done){start(participants,done,false);}
 void start(int participants,Runnable done,boolean renewal){
  this.renewal=renewal;calls++;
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
