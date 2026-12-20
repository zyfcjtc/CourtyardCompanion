package dev.y700.duallab;

import java.lang.ref.WeakReference;
import java.util.Arrays;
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
  editorDefaults();quickEditor();editorStore();editorIdentity();editorConflict();previewGate();endRequests();
  editorRetry(saved(),false);editorRetry(null,false);editorRetry(saved(),true);
  inventory();invalidation();savedRun();daily();savedDaily();quick();cloneToggle();singleAccount();badOptions();background();
  System.out.println("Direct start and approval checks passed: "+checks);
 }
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
final class Main {
 final Prefs prefs=new Prefs();
 SharedPreferences getSharedPreferences(String name,int mode){return prefs.getSharedPreferences(name,mode);}
 static final class Hub {
  int saves;
  String last;
  void planSaved(String id){saves++;last=id;}
 }
 final Hub hub=new Hub();
 static final class Bridge {boolean alive=true;boolean isBinderAlive(){return alive;}}
 static final class Slot {int user,id;Slot(int u,int d){user=u;id=d;}}
 static final class Dashboard {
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
 PlanManager.Approval approved;
 boolean isFinishing(){return closing;}
 boolean isDestroyed(){return disposed;}
 boolean hasWindowFocus(){return focused;}
 /* Production automation gate */
 String sessionTitle(boolean ignored){return "session";}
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
