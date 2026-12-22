package dev.y700.duallab;

import android.graphics.Point;
import java.util.*;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.BooleanSupplier;
import static dev.y700.duallab.RunReport.Fact.*;

/** Frames describe observations, not decisions. Every gesture comes from RealmFlow. */
final class RealmFlowRegression {
 private static int checks;
 static void check(boolean ok,String message){
  if(!ok)throw new AssertionError(message);
  checks++;
 }
 static final RealmOptions.Rule rule=new RealmOptions.Rule(RealmOptions.TAIKO,4,true);
 static final RealmOptions.Side both=new RealmOptions.Side(rule,rule,RealmOptions.PEER);
 static final RealmOptions.Side card=new RealmOptions.Side(rule,null,RealmOptions.PEER);
 static final RealmOptions.Side peer=new RealmOptions.Side(null,rule,RealmOptions.PEER);
 static final RealmOptions.Side foster=new RealmOptions.Side(null,rule,RealmOptions.FRIENDS);
 static RunPlan plan(RealmOptions.Side side,boolean pair,boolean remind){
  int mask=pair?3:1;
  return RunPlan.dailyOnly("flow","日常",mask,RunPlan.dailyScope(0,900,"","",mask))
     .withRealm(new RealmOptions(side,pair?side:RealmOptions.Side.OFF,remind));
 }
 static Screen screen(String... keys){return new Screen(keys);}
 static final class Rig implements AutoCloseable {
  final Tasks t;
  final RealmFlow flow;
  final Screen[] views={yard(),yard()};
  long now=10000;
  Rig(RunPlan p,RealmDue request)throws Exception{
   this(p,request,false);
  }
  Rig(RunPlan p,RealmDue request,boolean paired)throws Exception{
   t=new Tasks(p,request);
   if(paired){
    t.a.names.start(3);
    for(int i=0;i<2;i++)for(int pass=0;pass<2;pass++){
     now+=290;frame(i);
     check(t.a.names.observe(i,t.v,now)==(pass==1),"pairing requires two original samples");
    }
    t.pair=t.new Pairing();
   }
   flow=t.realm=new RealmFlow(t,p.dailyMask(),request,now);
  }
  Rig(RealmOptions.Side side)throws Exception{this(plan(side,false,true),null);}
  public void close(){flow.close();}
  void frame(int i){
   SystemClock.ms=now;
   t.v.frame=views[i];views[i].side=i;views[i].text=t.a.names.labels[i];
  }
  void tick()throws Exception{
   now+=290;
   for(int i=0;i<2;i++)if(t.running&&flow.needs(i,now)){
    frame(i);flow.step(i,now);now=SystemClock.ms;
   }
  }
  void waitFor(BooleanSupplier done)throws Exception{
   for(int i=0;i<32&&!done.getAsBoolean()&&t.running;i++)tick();
   if(!done.getAsBoolean())throw new AssertionError(flow.progress()+" "+t.a.last+" "+t.inputs);
  }
  void tap(int side,String key)throws Exception{
   int n=t.inputs.size();waitFor(()->t.inputs.size()>n);
   check(t.inputs.size()==n+1&&t.inputs.get(n).equals(side+":"+key),"expected "+side+":"+key+", got "+t.inputs);
  }
  void swipe(int side,boolean up)throws Exception{
   tap(side,"swipe");
   check(up?t.vertical<0:t.vertical>0,"wrong swipe direction "+t.inputs);
  }
  void nextRoster(int side)throws Exception{
   tap(side,"swipe");
   check(t.horizontal<0&&Math.abs(t.vertical)<Math.abs(t.horizontal),"expected horizontal roster swipe");
  }
  void only(int side,Screen view,int samples)throws Exception{
   int n=t.inputs.size(),target=view.reads+samples;
   views[side]=view;
   waitFor(()->view.reads>=target);
   check(n==t.inputs.size(),"unexpected input "+t.inputs);
  }
  void enter(int i,boolean nursery)throws Exception{
   tap(i,"MAIN_GOTO_GUILD");
   views[i]=screen("CHECK_GUILD","GUILD_REALM");tap(i,"GUILD_REALM");
   views[i]=room();tap(i,nursery?"SHI_GROWN":"SHI_CARD");
  }
  void back(int i,boolean nursery)throws Exception{
   tap(i,nursery?"UI_BACK_BLUE":"UI_BACK_RED");
   views[i]=room();tap(i,"YARD_TREE");
   views[i]=yard();
  }
  void cardToNursery(int i)throws Exception{
   tap(i,"UI_BACK_RED");
   views[i]=room();tap(i,"SHI_GROWN");
  }
  void friends(int side)throws Exception{
   enter(side,true);
   openList(side);
  }
  void openList(int side)throws Exception{
   views[side]=nursery("UTILIZE_ADD");
   tap(side,"UTILIZE_ADD");
  }
  void quiet(int frames)throws Exception{
   int n=t.inputs.size();
   for(int i=0;i<frames;i++)tick();
   check(n==t.inputs.size(),"unexpected input "+t.inputs);
  }
 }
 static Screen yard(){return screen("YARD","MAIN_GOTO_GUILD","MAIN_GOTO_FRIENDS","MAIN_SCROLL_CLOSE");}
 static Screen room(){return screen("SHI_CARD","SHI_GROWN","YARD_TREE");}
 static Screen activeCard(){return screen("A_CHECK_CARD","A_INVITE","UI_BACK_RED");}
 static Screen nursery(String... keys){
  List<String> labels=new ArrayList<>(Arrays.asList(keys));
  labels.add("RS_RECORDS_SHIKI");labels.add("UI_BACK_BLUE");
  Screen view=screen(labels.toArray(new String[0]));view.own=true;return view;
 }
 static RealmDue renewal(RunPlan p,String role){
  return RealmDue.create(p,1,role,"甲",true,10000,1000,1000,1).delivered();
 }
 static void fixedColumnRenewal()throws Exception{
  for(boolean fosterDue:new boolean[]{true,false}){
   RealmOptions.Side fixed=new RealmOptions.Side(fosterDue?null:rule,rule,RealmOptions.PEER,
      RealmOptions.N,4,false,false,RealmOptions.N,true,false);
   RunPlan p=plan(fixed,true,true);
   RealmDue request=RealmDue.create(p,1,"乙","甲",fosterDue,5000,1000,100,1).delivered();
   try(Rig r=new Rig(p,request)){
    if(!fosterDue){
     r.enter(1,false);
     Screen active=activeCard();active.cardSeconds=7200;r.only(1,active,2);r.cardToNursery(1);
    }else r.enter(1,true);
    r.only(1,nursery("UTILIZE_ADD"),2);
    check(r.t.report.has(1,FOSTER_SKIP)&&r.t.a.last.contains("指定格")&&r.t.a.cancels==0,
      "renewal must skip unbound fixed slots without consuming another timer");
    r.only(1,home(0,0,"RS_N_SELECTED"),2);r.back(1,true);
    r.waitFor(()->r.t.finished);
    check(r.t.report.has(1,GROW_SKIP)&&r.t.report.renewalReady()&&r.t.inputs.size()==(fosterDue?5:7),
      "skip only the unverified fixed slot and keep the same home roster");
   }
  }
 }
 static void fixedColumnPortrait()throws Exception{
  String portrait="0B2"+new String(new char[90]).replace('\0','R');
  for(boolean fromCard:new boolean[]{false,true}){
   RealmOptions.Side fixed=new RealmOptions.Side(fromCard?rule:null,rule,RealmOptions.PEER,
      RealmOptions.N,4,false,false,RealmOptions.N,false,false);
   RunPlan p=plan(fixed,true,true);
   RealmDue previous=RealmDue.create(p,1,"乙","甲",true,5000,1000,100,1).bindPortrait(portrait,null).delivered();
   RealmDue request=fromCard?RealmDue.create(p,1,"乙","甲",false,5000,1000,100,1).delivered():previous;
   for(boolean changed:new boolean[]{true,false})try(Rig r=new Rig(p,RealmDue.decode(request.retry().encode()))){
    if(fromCard){
     r.t.a.sibling=previous;
     r.enter(1,false);
     Screen active=activeCard();active.cardSeconds=7200;r.only(1,active,2);r.cardToNursery(1);
    }else r.enter(1,true);
    visitFromNursery(r);Screen selected=visitor("甲");
    selected.portrait=changed?portrait.substring(0,92)+"S":"0L2"+portrait.substring(3);
    r.only(1,selected,1);
    if(changed){
     r.only(1,selected,1);
     check(r.t.report.has(1,FOSTER_SKIP)&&r.t.a.last.contains("指定格")&&r.t.a.cancels==0,
       "a different portrait at the same column must not be tapped");
    }else{
     r.tap(1,"CANDIDATE");
     check(selected.candidatePosition==4,"allow the same portrait after level gain");
    }
   }
   if(fromCard)try(Rig r=new Rig(p,request)){
    r.t.a.sibling=previous;
    for(long left:new long[]{1,-RealmDue.WINDOW}){
     r.t.a.left=left;
     check(RealmReminders.fixedDue(r.t.a,request)==null,"ignore early or expired foster timers");
    }
    r.t.a.left=0;
    r.t.a.sibling=RealmDue.create(p,1,"乙","丙",true,5000,1000,100,1).bindPortrait(portrait,null);
    check(RealmReminders.fixedDue(r.t.a,request)==null,"ignore another partner's foster proof");
   }
  }
 }
 static void reminderPartners()throws Exception{
  for(int target:new int[]{RealmOptions.PEER,RealmOptions.PEER_FIRST}){
   RunPlan p=plan(new RealmOptions.Side(rule,rule,target),true,true);
   for(int side=0;side<2;side++)for(boolean source:new boolean[]{false,true}){
    String self=side==0?"甲":"乙",other=side==0?"乙":"甲";
    RealmDue request=RealmDue.create(p,side,self,other,source,10000,1000,1000,1).delivered().retry();
    try(Rig r=new Rig(p,RealmDue.decode(request.encode()))){
     r.t.a.names.labels[1-side]="新角色";
     r.quiet(6);
     check(!r.t.running&&!r.t.finished&&r.t.a.last.contains("寄养对象")&&r.t.a.reminders.isEmpty(),
       "changed peer must block both kinds of renewal before any input");
    }
   }
  }
  RunPlan any=plan(foster,true,true);
  try(Rig r=new Rig(any,RealmDue.create(any,0,"甲","乙",true,10000,1000,1000,1).delivered())){
   r.t.a.names.labels[1]="新角色";
   r.friends(0);r.views[0]=page("local",false,"丙",0,70);r.tap(0,"U_ENTER_REALM");
  }
  try(Rig r=new Rig(plan(peer,true,true),null)){
   r.t.a.names.labels[1]="新角色";
   r.friends(0);r.views[0]=page("local",false,"新角色",0,70);r.tap(0,"U_ENTER_REALM");
  }
 }
 static void identity()throws Exception{
  RunPlan p=plan(both,true,true);
  try(Rig r=new Rig(p,renewal(p,"原来的分身"))){
   r.waitFor(()->!r.t.running);
   check(!r.t.finished&&r.t.inputs.isEmpty()&&r.t.a.reminders.isEmpty(),
     "a changed nickname must stop the entire renewal before navigation");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.t.a.names.labels[0]=null;
   r.quiet(7);
   check(!r.t.finished&&r.t.a.reminders.isEmpty(),"peer identity cannot be skipped");
  }
  try(Rig r=new Rig(card)){
   r.t.realm=null;
   r.quiet(7);
   check(!r.t.finished,"a detached flow cannot take control");
  }
 }
 static void returnAfterFlicker()throws Exception{
  RealmOptions.Side all=new RealmOptions.Side(rule,rule,RealmOptions.PEER,
    RealmOptions.N,0,false,false,RealmOptions.N,true,true);
  try(Rig r=new Rig(plan(all,true,true),null)){
   for(int i=0;i<2;i++){
    r.enter(i,false);
    Screen active=activeCard();active.cardSeconds=65000;r.only(i,active,2);r.back(i,false);
   }
   r.enter(0,true);
   Screen occupied=nursery();occupied.fosterSeconds=21455;r.only(0,occupied,2);
   check(r.t.a.reminders.size()==3&&r.t.report.has(0,FOSTER_ACTIVE),"owner timer registered before training");
   r.only(0,home(0,0,"RS_N_SELECTED"),2);r.back(0,true);
   check(r.t.report.has(0,GROW_SKIP)&&!r.t.report.has(1,FOSTER_ACTIVE),
     "complete owner training before switching accounts");
   LiveNames.Identity owner=r.t.a.names.identity(0);
   Screen back=r.views[0];
   back.glyph=1;r.only(0,back,1); // One distorted frame, even though OCR would read the same name.
   r.views[0]=yard();r.quiet(2);
   check(r.t.running&&owner==r.t.a.names.identity(0)&&r.views[0].nameReads.equals(Arrays.asList(false,true)),
     "recheck the original identity on two independent readings");
   r.enter(1,true);
   Screen clone=nursery();clone.fosterSeconds=21560;r.only(1,clone,2);
   r.only(1,home(0,0,"RS_N_SELECTED"),2);r.back(1,true);
   r.waitFor(()->r.t.finished);
   check(r.t.inputs.size()==20&&r.t.a.alerts.isEmpty()&&r.t.a.cancels==0&&
      r.t.a.reminders.equals(Arrays.asList("0:甲:false:65000000","1:乙:false:65000000",
        "0:甲:true:21455000","1:乙:true:21560000"))&&r.t.report.has(1,FOSTER_ACTIVE)&&
      r.t.report.has(0,GROW_SKIP)&&r.t.report.has(1,GROW_SKIP),
      "finish both home checks with four timers and no duplicated jobs after a single bad frame");
  }
  try(Rig r=new Rig(plan(both,true,true),null,true)){
   r.views[0].glyph=-1;r.quiet(1);
   r.views[0]=yard();r.enter(0,false);
   check(r.t.pair.current(),"rechecking at entry preserves both pre-verified pairing objects");
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);r.flow.recognitionFailed(r.now);
   Screen back=yard();back.glyph=-1;r.only(0,back,1);
   back.glyph=0;r.waitFor(()->r.t.finished);
   check(r.flow.recovered()&&r.t.inputs.size()==3&&r.t.report.has(0,REALM_RESUMED)&&
      r.t.report.has(0,CARD_FAILED),"recheck a recovery yard without restarting failed work");
  }
 }
 static void nameplateChanges()throws Exception{
  for(boolean borrowed:new boolean[]{true,false})try(Rig r=new Rig(plan(both,true,true),null,true)){
   Screen[] back=new Screen[2];
   for(int i=0;i<2;i++){
    r.enter(i,false);
    Screen active=activeCard();active.cardSeconds=4500;
    r.only(i,active,2);r.back(i,false);
    back[i]=r.views[i];back[i].glyph=2+i;
   }
   if(borrowed){
    // Show the owner's already accepted new appearance on the clone display.
    // Even an OCR result that agrees with the clone must not admit these strokes.
    back[1].glyphSide=0;back[1].glyph=2;r.quiet(32);
    check(!r.t.running&&!r.t.finished&&r.t.a.alerts.equals(Collections.singletonList("1:挂卡:false"))
      &&r.t.a.reminders.size()==2,"a verified appearance must never cross accounts");
    continue;
   }
   r.enter(0,true);
   Screen active=nursery();active.fosterSeconds=3500;r.only(0,active,2);r.back(0,true);
   r.views[0].glyph=2;r.enter(1,true);
   check(r.t.pair.current()&&r.views[0].nameReads.isEmpty()&&
     back[0].nameReads.equals(Arrays.asList(false,true))&&back[1].nameReads.equals(Arrays.asList(false,true)),
     "reuse each double-checked nameplate for its account on return and re-entry: "+
       back[0].nameReads+" / "+back[1].nameReads);
  }
  try(Rig r=new Rig(card)){
   r.waitFor(()->r.t.a.names.identity(0)!=null);
   r.views[0]=yard();r.views[0].glyph=2;r.quiet(2);
   r.views[0].glyph=3;r.quiet(1);
   check(r.flow.progress().contains("正在复核"),"different appearances cannot jointly prove a name");
   Screen stable=yard();stable.glyph=3;r.views[0]=stable;r.enter(0,false);
   check(stable.nameReads.equals(Arrays.asList(false,true)),"two matching samples can finish the recheck");
  }
  try(Rig r=new Rig(card)){
   r.waitFor(()->r.t.a.names.identity(0)!=null);
   r.views[0]=yard();r.views[0].glyph=2;r.t.a.names.labels[0]="新角色";r.quiet(22);
   check(!r.t.running&&!r.t.finished&&!r.views[0].nameReads.isEmpty()&&r.t.a.reminders.isEmpty(),
     "matching lettering on a changed nameplate cannot override different OCR text");
  }
 }
 static void recheckGuards()throws Exception{
  try(Rig r=new Rig(plan(both,true,true),null,true)){
   // The clone delivers the first frame. Neither side has completed NAMES.
   r.views[1].glyph=1;r.now+=290;r.frame(1);r.flow.step(1,r.now);
   check(r.flow.progress().equals("分身 · 正在复核庭院昵称"),"show the account under recheck");
   check(!r.flow.needs(0,r.now)&&r.flow.needs(1,r.now),"only the uncertain clone may be sampled");
   r.quiet(22);
   check(!r.t.running&&!r.t.finished&&r.t.a.alerts.equals(Collections.singletonList("1:结界检查:false")),
     "a failed paired entry check belongs to the clone even when the first job targets the owner");
  }
  try(Rig r=new Rig(card)){
   r.waitFor(()->r.t.a.names.identity(0)!=null);
   r.views[0].glyph=1;r.quiet(1);
   r.views[0]=yard();r.quiet(1);
   r.views[0].ocrMillis=1101;r.quiet(1);
   check(r.views[0].nameReads.equals(Arrays.asList(false,true)),"second matching OCR result arrives late");
   r.views[0]=room();r.quiet(3);
   Screen fresh=yard();r.views[0]=fresh;r.enter(0,false);
   check(fresh.nameReads.equals(Arrays.asList(false,true)),"require two fresh readings after late OCR");
  }
  for(String interruption:new String[]{"room","dialog","late","stale"})try(Rig r=new Rig(card)){
   r.waitFor(()->r.t.a.names.identity(0)!=null);
   r.views[0].glyph=1;r.quiet(1);
   r.views[0]=yard();r.quiet(1);
   switch(interruption){
    case "room":r.views[0]=room();r.quiet(3);break;
    case "dialog":r.views[0]=screen("YARD","UI_CONFIRM");r.quiet(3);break;
    case "late":r.now+=1700;break;
    case "stale":r.t.fresh=false;r.quiet(1);r.t.fresh=true;break;
   }
   if(!interruption.equals("stale")){r.views[0]=yard();r.quiet(1);}
   // A room would normally accept an entry tap after two samples. A pending
   // identity check must own the entire flow, even away from the courtyard.
   r.views[0]=room();r.quiet(3);
   check(r.t.running&&!r.t.realmRecovering,"interrupted proof stays passive: "+interruption);
   r.views[0]=yard();r.enter(0,false);
  }
  for(boolean watchdog:new boolean[]{false,true})try(Rig r=new Rig(card)){
   r.waitFor(()->r.t.a.names.identity(0)!=null);
   r.views[0].glyph=1;r.quiet(1);
   if(watchdog)r.t.requestRealmRecovery(r.flow,r.now);
   else r.flow.recognitionFailed(r.now);
   r.views[0]=room();r.quiet(22);
   check(!r.t.running&&!r.t.finished&&!r.t.report.has(0,REALM_RESUMED),
     "neither a watchdog timeout nor a recognition failure may authorize recovery taps during recheck");
  }
  for(String failure:new String[]{"strokes","missing","text","late","display","peer","inactive"})
   try(Rig r=new Rig(plan(both,true,true),null)){
    r.waitFor(()->r.t.a.names.identity(1)!=null);
    r.views[0].glyph=1;r.quiet(1);
    r.views[0]=yard();
    switch(failure){
     case "strokes":r.views[0].glyph=1;break;
     case "missing":r.views[0].glyph=-1;break;
     case "text":r.t.a.names.labels[0]="另一个角色";break;
     case "late":r.now+=6001;break;
     case "display":r.t.a.slots[0].id++;break;
     case "peer":r.t.a.names.clear(1);break;
     case "inactive":r.t.a.active=false;break;
    }
    r.quiet(22);
    check(!r.t.running&&!r.t.finished&&!r.t.realmRecovering&&r.t.a.reminders.isEmpty()&&
       r.t.a.alerts.size()==1,"unverified identity stops without recovery input or receipts: "+failure);
   }
 }
 static void cancelRecheck()throws Exception{
  for(boolean restarted:new boolean[]{false,true}){
   LiveNames names;
   LiveNames.Identity peer,next=null;
   try(Rig r=new Rig(plan(both,true,true),null)){
    names=r.t.a.names;
    r.waitFor(()->names.identity(1)!=null);
    peer=names.identity(1);
    r.views[0].glyph=1;r.quiet(1);
    r.t.running=false;r.t.realm=null;
    if(restarted){
     // Another scan of the same role may finish before the old worker closes.
     names.start(1);r.views[0]=yard();
     for(int pass=0;pass<2;pass++){
      r.now+=290;r.frame(0);names.observe(0,r.t.v,r.now);
     }
     next=names.identity(0);
     check(next!=null,"a new scan has replaced the original binding");
    }
   }
   check(names.identity(0)==next&&names.identity(1)==peer,
      "closing a pending recheck discards only its own uncertain identity");
  }
 }
 static void occupied()throws Exception{
  try(Rig r=new Rig(plan(both,true,true),null)){
   for(int i=0;i<2;i++){
    r.enter(i,false);
    Screen active=activeCard();active.cardSeconds=9000;
    r.only(i,active,1);
    check(!r.t.report.has(i,CARD_ACTIVE),"one timer cannot prove an active card");
    active.cardSeconds=8999;
    r.only(i,active,1);
    check(r.t.report.has(i,CARD_ACTIVE)&&!r.t.report.has(i,CARD_SET),"keep the existing card");
    r.back(i,false);
   }
   for(int i=0;i<2;i++){
    r.enter(i,true);
    Screen active=nursery();active.fosterSeconds=765;
    r.only(i,active,2);
    check(r.t.report.has(i,FOSTER_ACTIVE)&&!r.t.report.has(i,FOSTER_SET),"do not replace current foster");
    r.back(i,true);
   }
   r.waitFor(()->r.t.finished);
   check(r.t.a.reminders.equals(Arrays.asList("0:甲:false:8999000","1:乙:false:8999000",
     "0:甲:true:765000","1:乙:true:765000")),"independent side/action reminders "+r.t.a.reminders);
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);
   r.only(0,screen("A_CHECK_CARD","A_DEMOUNT","A_ACTIVATE_YELLOW","UI_BACK_RED"),2);
   check(r.t.report.has(0,CARD_SKIP)&&r.t.a.reminders.isEmpty(),"a user-selected card is untouched");
   check(r.t.a.last.contains("已保留")&&!r.t.a.last.contains("未找到"),"retained selection needs its own message");
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);
   r.only(0,screen("A_CHECK_CARD","A_ACTIVATE_GRAY","UI_BACK_RED"),2);
   check(r.t.a.cancels==0&&!r.t.report.has(0,CARD_SKIP),
     "uncertain card slot must not cancel a reminder or record an empty stock");
   Screen active=activeCard();active.cardSeconds=9000;
   r.only(0,active,2);
   check(r.t.report.has(0,CARD_ACTIVE)&&r.t.a.cancels==0,"wait for the active timer after a partial frame");
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);
   r.views[0]=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_YELLOW","UI_BACK_RED");
   r.waitFor(()->r.t.realmRecovering);
   check(r.t.a.last.contains("卡槽")&&r.t.a.cancels==0&&r.t.report.has(0,CARD_FAILED)&&!r.t.report.has(0,CARD_SKIP),
     "persistent conflicting markers must not cancel an outstanding reminder");
  }
  try(Rig r=new Rig(plan(foster,false,false),null)){
   r.enter(0,true);
   Screen active=nursery();active.fosterSeconds=1500;
   r.only(0,active,2);
   check(r.t.report.has(0,FOSTER_ACTIVE)&&r.t.a.reminders.isEmpty(),"reminders are optional");
  }
 }
 static void renewalOnly()throws Exception{
  RunPlan p=plan(peer,true,true);
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.enter(1,true);
   check(r.t.a.names.identity(0)!=null&&r.t.a.names.identity(1)!=null,"peer identities are checked");
   Screen conflict=nursery("UTILIZE_ADD");conflict.fosterSeconds=1900;
   r.only(1,conflict,4);
   check(r.t.a.reminders.isEmpty(),"conflicting timer and free slot");
   Screen active=nursery();active.fosterSeconds=1700;
   r.t.a.notify=false;r.only(1,active,2);
   r.back(1,true);r.waitFor(()->r.t.finished);
   check(r.t.report.has(1,FOSTER_ACTIVE)&&r.t.report.has(1,NOTIFY_FAILED),"report refused notifications");
   check(r.t.a.reminders.equals(Collections.singletonList("1:乙:true:1700000")),"only one reminder updated");
   for(String input:r.t.inputs)check(input.startsWith("1:")&&!input.endsWith("SHI_CARD"),
       "foster-only plan must not operate on the other account or activate a card");
  }
 }
 static Screen expiredTaiko(){return expiredCard(RealmOptions.TAIKO,6);}
 static Screen expiredCard(int kind,int stars){
  Screen s=screen("A_CHECK_CARD","A_INVITE","A_DEMOUNT","UI_BACK_RED");
  boolean drum=kind==RealmOptions.TAIKO;
  s.expired=new RealmVision.Card(kind,stars,738,317,drum?8:15,drum?"太鼓":"斗鱼",false);
  return s;
 }
 static Screen harvestHall(String marker){
  return screen("SHI_CARD","SHI_GROWN","YARD_TREE",marker);
 }
 static void harvestThenTaiko(RunPlan p,RealmDue request,Screen expired,String icon)throws Exception{
  try(Rig r=new Rig(p,request)){
   r.enter(1,false);
   r.only(1,expired,1);r.tap(1,"UI_BACK_RED");
   Screen hall=harvestHall(icon);
   r.only(1,hall,1);
   r.only(1,screen("SHI_CARD","SHI_GROWN",icon,"UI_REWARD"),2);
   r.only(1,hall,1);r.tap(1,icon);
   r.only(1,hall,2);
   r.only(1,room(),1);r.tap(1,"SHI_CARD");
   check(!r.t.report.has(1,CARD_SET)&&r.t.a.reminders.isEmpty(),"harvesting is not activation");
   Screen inventory=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
   inventory.stock.add(new RealmVision.Card(0,6,220,310,8,"",false));
   r.only(1,inventory,1);r.tap(1,"220,310");
   Screen selected=screen("A_CHECK_CARD","A_ACTIVATE_YELLOW");selected.selected=true;
   r.only(1,selected,1);r.tap(1,"A_ACTIVATE_YELLOW");
   Screen prompt=screen("UI_CONFIRM","CARD_OK");
   r.only(1,prompt,1);r.tap(1,"CARD_OK");r.only(1,prompt,3);
   check(prompt.expectedKind==RealmOptions.TAIKO&&prompt.expectedAmount==8,
     "use the saved drum rule after collecting "+icon);
   Screen active=activeCard();active.cardSeconds=86399;r.only(1,active,1);
   check(r.t.a.reminders.isEmpty(),"wait for a verified new timer");
   active.cardSeconds--;r.only(1,active,1);
   r.back(1,false);r.waitFor(()->r.t.finished);
   check(r.t.report.has(1,CARD_SET)&&r.t.report.renewalReady()&&
     r.t.a.reminders.equals(Collections.singletonList("1:乙:false:86398000")),
     "only the clone receives a new drum and one reminder");
  }
 }
 static void rewardsOnEntry()throws Exception{
  String box="A_HARVEST_EXP",fish="A_HARVEST_FISH_6";
  try(Rig r=new Rig(plan(foster,true,true),null)){
   for(int i=0;i<2;i++){
    String icon=i==0?box:fish;
    r.tap(i,"MAIN_GOTO_GUILD");r.views[i]=screen("CHECK_GUILD","GUILD_REALM");r.tap(i,"GUILD_REALM");
    Screen guest=harvestHall(icon);guest.owner="其他";r.only(i,guest,3);
    r.only(i,screen("SHI_CARD","SHI_GROWN",icon),3);
    Screen hall=harvestHall(icon);r.only(i,hall,1);
    for(String block:new String[]{"BLOCKED","UI_CONFIRM","UI_REWARD","U_CIRCLE_ALTERNATE","RS_N"}){
     r.only(i,screen("SHI_CARD","SHI_GROWN","YARD_TREE",icon,block),2);
     r.only(i,hall,1);
    }
    r.only(i,harvestHall(i==0?fish:box),1);
    r.only(i,hall,1);r.tap(i,icon);
    // The gold chest can remain in place after the floating receipt.
    r.tap(i,"SHI_GROWN");
    Screen active=nursery();active.fosterSeconds=7200;r.only(i,active,2);
    r.tap(i,"UI_BACK_BLUE");r.views[i]=hall;r.tap(i,"YARD_TREE");r.views[i]=yard();
    check(Collections.frequency(r.t.inputs,i+":"+icon)==1&&!r.t.inputs.contains(i+":SHI_CARD"),
       "only one reward attempt in this visit, no extra card operations");
   }
   r.waitFor(()->r.t.finished);
   check(r.t.a.reminders.size()==2&&r.t.a.cancels==0,"only foster timers scheduled");
  }
  try(Rig r=new Rig(card)){
   r.tap(0,"MAIN_GOTO_GUILD");r.views[0]=screen("CHECK_GUILD","GUILD_REALM");r.tap(0,"GUILD_REALM");
   r.views[0]=harvestHall(box);r.tap(0,"SHI_CARD");
   Screen active=activeCard();active.cardSeconds=3600;r.only(0,active,2);
   r.tap(0,"UI_BACK_RED");r.views[0]=harvestHall(box);r.tap(0,box);
   r.tap(0,"YARD_TREE");r.views[0]=yard();r.waitFor(()->r.t.finished);
   check(r.t.report.has(0,CARD_ACTIVE)&&r.t.a.reminders.equals(Collections.singletonList("0:甲:false:3600000")),
     "an active reward preserves the confirmed countdown");
  }
  try(Rig r=new Rig(foster)){
   r.tap(0,"MAIN_GOTO_GUILD");r.views[0]=screen("CHECK_GUILD","GUILD_REALM");r.tap(0,"GUILD_REALM");
   r.views[0]=harvestHall(box);r.tap(0,box);
   r.flow.recognitionFailed(r.now);r.tap(0,"YARD_TREE");
   check(Collections.frequency(r.t.inputs,"0:"+box)==1,"no re-claim during recovery");
  }
 }
 static void expiredRenewal()throws Exception{
  RealmOptions.Rule six=new RealmOptions.Rule(RealmOptions.TAIKO_ONLY,6,true);
  RunPlan p=plan(new RealmOptions.Side(six,null,RealmOptions.PEER),true,true);
  RealmDue request=RealmDue.create(p,1,"乙","甲",false,10000,1000,1000,1).delivered();
  String icon="A_HARVEST_KAIKO_6";
  harvestThenTaiko(p,request,expiredTaiko(),icon);
  harvestThenTaiko(p,request,expiredCard(RealmOptions.FISH,6),"A_HARVEST_FISH_6");
  harvestThenTaiko(p,request,expiredCard(RealmOptions.FISH,4),"A_HARVEST_FISH4");
  for(int kind:new int[]{RealmOptions.TAIKO,RealmOptions.FISH}){
   try(Rig r=new Rig(p,request)){
    r.enter(1,false);r.views[1]=expiredCard(kind,5);r.quiet(180);
    check(!r.t.finished&&!r.t.report.has(1,CARD_SET)&&r.t.a.reminders.isEmpty(),
      "missing five-star harvest template must not trigger collection or activation");
   }
  }
  try(Rig r=new Rig(p,request)){
   r.enter(1,false);
   r.only(1,expiredTaiko(),1);
   Screen unknown=screen("A_CHECK_CARD","A_INVITE","A_DEMOUNT","UI_BACK_RED");
   r.only(1,unknown,3);
   unknown.cardSeconds=428;
   r.only(1,unknown,2);r.back(1,false);r.waitFor(()->r.t.finished);
   check(r.t.report.has(1,CARD_ACTIVE)&&!r.t.report.has(1,CARD_SET)&&
      r.t.a.reminders.equals(Collections.singletonList("1:乙:false:428000")),
      "one expired reading or an unreadable timer must not harvest a running card");
  }
  for(String marker:new String[]{"A_HARVEST_FISH_6","A_HARVEST_KAIKO_4","A_HARVEST_EXP"}){
   try(Rig r=new Rig(p,request)){
    r.enter(1,false);r.views[1]=expiredTaiko();r.tap(1,"UI_BACK_RED");
    r.views[1]=harvestHall(marker);r.quiet(180);
    check(!r.t.finished&&r.t.a.reminders.isEmpty(),"no substitute harvest for "+marker);
   }
  }
  for(boolean reopen:new boolean[]{false,true}){
   try(Rig r=new Rig(p,request)){
    r.enter(1,false);r.views[1]=expiredTaiko();r.tap(1,"UI_BACK_RED");
    r.views[1]=harvestHall(icon);r.tap(1,icon);
    if(reopen){
     r.views[1]=room();r.tap(1,"SHI_CARD");
     r.views[1]=expiredTaiko();
    }
    r.quiet(180);
    check(!r.t.finished&&!r.t.report.has(1,CARD_SET)&&r.t.a.reminders.isEmpty(),
      reopen?"still showing the old card after harvest":"harvest icon did not disappear");
   }
  }
 }
 static void cardRenewal()throws Exception{
  RealmOptions.Rule fish=new RealmOptions.Rule(RealmOptions.FISH_ONLY,5,true,0,6);
  RealmOptions.Side all=new RealmOptions.Side(fish,rule,RealmOptions.PEER,
     RealmOptions.N,0,false,false,RealmOptions.SR,true,true);
  RunPlan p=plan(both,true,true).withRealm(new RealmOptions(both,all,true));
  RealmDue pending=RealmDue.create(p,1,"乙","甲",false,10000,1000,1000,1);
  RealmDue request=pending.delivered();
  try(Rig r=new Rig(p,request)){
   r.enter(1,false);
   check(r.t.a.names.identity(0)!=null&&r.t.a.names.identity(1)!=null,"card renewal verifies both identities");
   Screen stock=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
   stock.filter="斗鱼";
   stock.stock.add(new RealmVision.Card(1,6,215,305,5,"",false));
   stock.stock.add(new RealmVision.Card(1,5,237,415,7,"",false));
   r.only(1,stock,1);r.tap(1,"237,415");
   Screen selected=screen("A_CHECK_CARD","A_ACTIVATE_YELLOW");selected.selected=true;
   r.only(1,selected,1);r.tap(1,"A_ACTIVATE_YELLOW");
   Screen prompt=screen("UI_CONFIRM","CARD_OK");
   r.only(1,prompt,1);r.tap(1,"CARD_OK");r.only(1,prompt,4);
   check(prompt.expectedKind==1&&prompt.expectedAmount==7,"clone card follows only its own saved rule");
   Screen active=activeCard();active.cardSeconds=28700;
   r.only(1,active,1);
   check(!r.t.report.has(1,CARD_SET)&&r.t.a.reminders.isEmpty(),"one timer cannot renew");
   active.cardSeconds--;r.only(1,active,1);
   r.cardToNursery(1);
   check(r.t.inputs.size()==8&&r.t.report.has(1,CARD_SET)&&
     r.t.a.reminders.equals(Collections.singletonList("1:乙:false:28699000")),
     "activate one card and refresh its alarm before starting foster");
   Screen ongoing=nursery();ongoing.fosterSeconds=7200;
   r.only(1,ongoing,1);check(!r.t.report.has(1,FOSTER_ACTIVE),"the next timer needs fresh proof");
   r.only(1,ongoing,1);
   check(!r.t.report.renewalReady(),"two active timers do not complete enabled training");
   r.only(1,home(0,0,"RS_SR_SELECTED"),2);r.back(1,true);
   r.waitFor(()->r.t.finished);
   check(r.t.report.renewalReady()&&r.t.inputs.size()==10&&r.t.report.has(1,FOSTER_ACTIVE)&&!r.t.report.has(1,FOSTER_SET)&&
     r.t.report.has(1,GROW_SKIP)&&r.t.a.reminders.equals(Arrays.asList("1:乙:false:28699000","1:乙:true:7200000")),
     "the card commit does not leak into an already active foster or the subsequent home check");
  }
  RunPlan solo=plan(card,false,true);
  RealmDue owner=RealmDue.create(solo,0,"甲",false,10000,1000,1000,1).delivered();
  for(boolean active:new boolean[]{true,false}){
   try(Rig r=new Rig(solo,owner)){
    r.enter(0,false);
    Screen existing=active?activeCard():screen("A_CHECK_CARD","A_DEMOUNT","A_ACTIVATE_YELLOW","UI_BACK_RED");
    if(active)existing.cardSeconds=4000;
    r.only(0,existing,2);r.back(0,false);r.waitFor(()->r.t.finished);
    check(r.t.inputs.size()==5&&r.t.report.has(0,active?CARD_ACTIVE:CARD_SKIP)&&
      (active?r.t.a.reminders.equals(Collections.singletonList("0:甲:false:4000000")):r.t.a.reminders.isEmpty()),
      "preserve active and manually selected cards on single-account renewal");
   }
  }
  try(Rig r=new Rig(p,request)){
   r.t.a.names.labels[1]="新分身";
   r.waitFor(()->!r.t.running);
   check(!r.t.finished&&!r.t.realmRecovering&&r.t.inputs.isEmpty()&&r.t.a.last.contains("角色与到期提醒不一致"),
     "changed character prevents any card renewal input or daily fallback");
  }
  for(RealmDue invalid:new RealmDue[]{pending,RealmDue.create(plan(both,true,true),1,"乙","甲",false,10000,1000,1000,1).delivered()}){
   try(Rig ignored=new Rig(p,invalid)){throw new AssertionError("unposted or modified card plan");}
   catch(IllegalArgumentException expected){checks++;}
  }
  // A solo card rule is valid under either mask, but its notification cannot approve dual login.
  try(RealmFlow ignored=new RealmFlow(new Tasks(solo,owner),3,owner,0)){
   throw new AssertionError("wrong login mask for a card notification");
  }catch(IllegalArgumentException expected){checks++;}
 }
 static void activate()throws Exception{
  try(Rig r=new Rig(card)){
   r.enter(0,false);
   Screen inventory=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
   inventory.stock.add(new RealmVision.Card(0,3,212,193,9,"",false));
   inventory.stock.add(new RealmVision.Card(0,5,237,304,7,"",false));
   inventory.stock.add(new RealmVision.Card(0,6,232,425,6,"",false));
   r.only(0,inventory,1);r.tap(0,"237,304");
   Screen selection=screen("A_CHECK_CARD","A_ACTIVATE_YELLOW");
   r.only(0,selection,3); // Visible button, but the detail panel does not match.
   selection.selected=true;r.only(0,selection,1);
   r.only(0,screen("UI_CONFIRM","CARD_OK"),2); // No submission yet.
   r.only(0,selection,1);r.tap(0,"A_ACTIVATE_YELLOW");
   r.only(0,selection,5);
   r.only(0,screen("UI_CONFIRM"),4);
   r.only(0,screen("UI_CONFIRM","FOSTER_OK"),3);
   Screen prompt=screen("UI_CONFIRM","CARD_OK");
   r.only(0,prompt,1);
   r.only(0,screen("UI_CONFIRM","CARD_OK","UI_REWARD"),2);
   r.only(0,prompt,1);r.tap(0,"CARD_OK");
   r.only(0,prompt,5);
   check(!r.t.report.has(0,CARD_SET)&&r.t.a.reminders.isEmpty(),"a tap is not success");
   Screen active=activeCard();
   active.cardSeconds=12600;r.only(0,active,1);
   active.cardSeconds=12900;r.only(0,active,1);
   check(!r.t.report.has(0,CARD_SET),"an increasing timer is insufficient");
   active.cardSeconds=12899;r.only(0,active,1);
   check(r.t.report.has(0,CARD_SET)&&r.t.a.reminders.equals(Collections.singletonList("0:甲:false:12899000")),
     "two consistent samples after activation");
   r.back(0,false);r.waitFor(()->r.t.finished);
  }
 }
 static Screen friendList(){
  Screen list=screen("UTILIZE_FRIEND_GROUP","U_ENTER_REALM");
  list.friends.add(new RealmVision.Card(0,6,580,220,-1,"丙",true));
  list.friends.add(new RealmVision.Card(0,5,580,325,-1,"甲",true));
  return list;
 }
 static Screen visitor(String name){
  Screen view=nursery("RS_N_SELECTED","U_ADD_1","CANDIDATE");
  view.own=false;view.owner=name;return view;
 }
 static void visit(Rig r)throws Exception{
  r.enter(1,true);visitFromNursery(r);
 }
 static void visitFromNursery(Rig r)throws Exception{
  r.openList(1);
  Screen list=friendList();r.views[1]=list;r.tap(1,"580,325");
  list.selected=true;list.amount=7;
  r.only(1,list,3);r.tap(1,"U_ENTER_REALM");
 }
 static void fosterReturnNotices()throws Exception{
  RunPlan p=plan(peer,true,true);
  try(Rig r=new Rig(p,null)){
   r.friends(0);r.views[0]=page("local",false,"乙",0,60);r.tap(0,"U_ENTER_REALM");
   r.views[0]=visitor("乙");r.tap(0,"CANDIDATE");
   Screen prompt=screen("U_CONFIRM_SMALL","FOSTER_OK");prompt.owner="乙";
   r.views[0]=prompt;r.tap(0,"FOSTER_OK");
   Screen active=nursery();active.fosterSeconds=21599;r.only(0,active,2);r.back(0,true);
   r.t.a.notify=false; // Failure notification refused after the renewal was scheduled.
   r.views[0].glyph=-1;r.quiet(30);
   check(!r.t.running&&r.t.report.has(0,FOSTER_SET)&&!r.t.report.has(1,FOSTER_SET)&&
     r.t.a.reminders.equals(Collections.singletonList("0:甲:true:21599000"))&&r.t.a.cancels==0,
     "a failed return keeps the confirmed placement and alarm");
   check(r.t.a.last.contains("本体已寄养")&&r.t.a.last.contains("返回庭院时无法确认本体昵称")&&
     r.t.a.last.contains("寄养提醒已登记")&&r.t.a.last.contains("本次异常通知未送出")&&
     r.t.a.alerts.equals(Collections.singletonList("0:已寄养，返回庭院:false"))&&
     r.t.a.alertReason.contains("寄养提醒已登记")&&r.t.a.alertReason.contains("分身寄养尚未检查"),
     "show the completed action and unvisited sibling on a failed return: "+r.t.a.last);
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.enter(1,true);r.t.a.notify=false;
   Screen active=nursery();active.fosterSeconds=900;r.only(1,active,2);r.back(1,true);
   r.t.a.notify=true;r.views[1].glyph=-1;r.quiet(30);
   check(r.t.report.has(1,NOTIFY_FAILED)&&r.t.a.last.contains("分身寄养中")&&
     !r.t.a.last.contains("已寄养")&&r.t.a.alertReason.contains("寄养提醒设置失败")&&
     !r.t.a.alertReason.contains("已登记")&&!r.t.a.alertReason.contains("尚未检查"),
     "an existing timer is not a new placement or a successful alarm");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   visit(r);Screen full=nursery();full.own=false;full.owner="甲";full.full=true;
   r.only(1,full,2);r.back(1,true);r.views[1].glyph=-1;r.quiet(30);
   check(r.t.report.has(1,FOSTER_SKIP)&&r.t.a.last.contains("分身已跳过寄养")&&
     !r.t.a.alertReason.contains("寄养提醒")&&!r.t.a.last.contains("已寄养"),
     "a skipped placement stays skipped when the return fails");
  }
  try(Rig r=new Rig(plan(foster,false,false),null)){
   r.enter(0,true);Screen active=nursery();active.fosterSeconds=900;r.only(0,active,2);
   r.flow.recognitionFailed(r.now);
   check(r.t.a.last.contains("本体寄养中")&&r.t.a.last.contains("正在尝试返回庭院"),"recovery preserves receipt");
   r.views[0]=yard();r.waitFor(()->r.t.finished);
   check(r.t.a.last.contains("继续日常")&&!r.t.a.alertReason.contains("寄养提醒")&&
     !r.t.a.alertReason.contains("分身")&&r.t.a.alerts.equals(Collections.singletonList("0:寄养中，返回庭院:true")),
     "continued daily run must not claim reminders or another account");
  }
  try(Rig r=new Rig(p,null)){
   r.enter(0,true);Screen active=nursery();active.fosterSeconds=900;r.only(0,active,2);r.back(0,true);
   r.enter(1,true);r.flow.recognitionFailed(r.now);
   check(r.t.a.last.contains("分身寄养异常")&&!r.t.a.last.contains("寄养中"),
     "the next job has no return receipt until its own countdown is confirmed");
  }
 }
 static void foster()throws Exception{
  RunPlan p=plan(peer,true,true);
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   visit(r);r.views[1]=visitor("丙");
   r.waitFor(()->!r.t.running);
   check(!r.t.finished&&!r.t.report.has(1,FOSTER_SET)&&!r.t.inputs.contains("1:CANDIDATE"),"wrong friend's realm");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.friends(1);
   Screen duplicate=friendList();
   duplicate.friends.add(new RealmVision.Card(1,4,569,510,-1,"甲",true));
   r.views[1]=duplicate;r.waitFor(()->!r.t.running);
   check(!r.t.finished&&!r.t.inputs.contains("1:U_ENTER_REALM"),"duplicate friend names");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   visit(r);r.views[1]=visitor("甲");r.tap(1,"CANDIDATE");
   Screen wrong=screen("U_CONFIRM_SMALL","FOSTER_OK");wrong.owner="丙";
   r.views[1]=wrong;r.quiet(12);
   check(!r.t.report.has(1,FOSTER_SET),"do not confirm in a changed friend's realm");
  }
  RealmOptions.Side train=new RealmOptions.Side(rule,rule,RealmOptions.PEER,
    RealmOptions.N,0,false,false,RealmOptions.SR,true,false);
  RunPlan combined=plan(train,true,true);
  RealmDue cardDue=RealmDue.create(combined,1,"乙","甲",false,10000,1000,1000,1).delivered();
  try(Rig r=new Rig(combined,cardDue)){
   r.enter(1,false);
   r.only(1,screen("A_CHECK_CARD","A_DEMOUNT","A_ACTIVATE_YELLOW","UI_BACK_RED"),2);
   check(r.t.report.has(1,CARD_SKIP),"keep the manually selected card and proceed to foster");
   r.cardToNursery(1);
   visitFromNursery(r);
   Screen visit=visitor("甲");
   r.only(1,visit,1);r.tap(1,"CANDIDATE");
   Screen uncertain=screen("U_CONFIRM_SMALL");uncertain.owner="甲";
   r.only(1,uncertain,3);
   Screen prompt=screen("U_CONFIRM_SMALL","FOSTER_OK");prompt.owner="甲";
   r.only(1,prompt,1);r.tap(1,"FOSTER_OK");r.only(1,prompt,4);
   check(prompt.expectedKind==0&&prompt.expectedAmount==7,"recheck the selected six-hour yield at confirmation");
   check(!r.t.report.has(1,FOSTER_SET),"wait for the user's own countdown");
   r.views[1]=visit;r.tap(1,"UI_BACK_BLUE");
   Screen hall=screen("SHI_CARD","SHI_GROWN","UI_BACK_YELLOW");
   r.only(1,hall,2); // Guest hall with an unreadable title and no tree.
   hall.owner="甲";r.tap(1,"UI_BACK_YELLOW");
   r.views[1]=room();r.tap(1,"SHI_GROWN");
   Screen unverified=nursery();unverified.own=false;unverified.fosterSeconds=8000;
   r.only(1,unverified,3);
   check(!r.t.report.has(1,FOSTER_SET)&&r.t.a.reminders.isEmpty(),"missing 寄养记录 plaque");
   Screen active=nursery();active.fosterSeconds=21600;
   r.only(1,active,2);
   check(r.t.report.has(1,FOSTER_SET)&&r.t.a.reminders.equals(Collections.singletonList("1:乙:true:21600000")),
      "verified foster and reminder");
   Screen vacancy=home(1,0,"RS_SR_SELECTED","CANDIDATE");vacancy.portrait="home";
   r.views[1]=vacancy;r.tap(1,"CANDIDATE");
   Screen filled=home(0,0,"RS_SR_SELECTED");filled.placed=true;r.only(1,filled,2);
   r.back(1,true);r.waitFor(()->r.t.finished);
   check(visit.candidateCategory==RealmOptions.N&&vacancy.candidateCategory==RealmOptions.SR&&
      "home".equals(filled.checkedPortrait)&&r.t.report.has(1,GROW_FILLED)&&r.t.report.renewalReady()&&
      Collections.frequency(r.t.inputs,"1:SHI_GROWN")==2&&r.t.a.reminders.size()==1,
      "use the reopened home roster and its own candidate after a confirmed new placement");
  }
 }
 static void noVacancy()throws Exception{
  RealmOptions.Side prefer=new RealmOptions.Side(null,rule,RealmOptions.PEER_FIRST);
  for(RealmOptions.Side pref:new RealmOptions.Side[]{peer,prefer}){
   RunPlan p=plan(pref,true,true);
   try(Rig r=new Rig(p,renewal(p,"乙"))){
    check(r.flow.renewalIdentifying(),"renewal starts in the identity stage");
    visit(r);
    check(!r.flow.renewalIdentifying(),"identity step ended");
    Screen full=nursery();full.own=false;full.owner="甲";
    r.only(1,full,2);
    check(!r.t.report.has(1,FOSTER_SKIP),"absence of the add control is not proof of a full realm");
    full.full=true;r.only(1,full,2);
    if(pref.target==RealmOptions.PEER){
     check(r.t.report.has(1,FOSTER_SKIP),"peer only does not try other friends");
    }else{
     check(!r.t.report.has(1,FOSTER_SKIP),"peer first continues after full peer");
     r.tap(1,"UI_BACK_BLUE");
     Screen hall=screen("SHI_CARD","SHI_GROWN","UI_BACK_YELLOW");
     hall.owner="甲";r.views[1]=hall;r.tap(1,"UI_BACK_YELLOW");
     r.views[1]=room();r.tap(1,"SHI_GROWN");
     r.views[1]=nursery("UTILIZE_ADD");r.tap(1,"UTILIZE_ADD");
     r.views[1]=friendList();r.tap(1,"580,220");
     check(Collections.frequency(r.t.inputs,"1:580,325")==1,"exclude previously full peer");
    }
   }
  }
 }
 static void friendSelection()throws Exception{
  RunPlan p=plan(peer,true,true);
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.friends(1);
   Screen list=friendList();list.friends.remove(1);r.views[1]=list;
   r.swipe(1,true);r.swipe(1,true);
   r.waitFor(()->r.t.report.has(1,FOSTER_SKIP));
   check(r.t.inputs.size()==6,"peer-only must not fall back to a different friend");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.friends(1);r.views[1]=friendList();r.tap(1,"580,325");
   r.waitFor(()->!r.t.running);
   check(!r.t.finished&&Collections.frequency(r.t.inputs,"1:580,325")==1,
     "a failed selection may not repeatedly tap a row");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.friends(1);
   Screen list=friendList();list.selected=true;list.amount=7;
   r.only(1,list,3);
   list.amount=6;r.waitFor(()->!r.t.running);
   check(!r.t.finished&&!r.t.inputs.contains("1:U_ENTER_REALM"),"yield changed before entering");
  }
 }
 static void guardedReturn()throws Exception{
  Main.missingAssets=true;
  try(Rig r=new Rig(card)){
   r.waitFor(()->r.t.finished);
   check(r.t.inputs.isEmpty()&&r.t.report.has(0,REALM_FAILED)&&r.t.report.has(0,REALM_RESUMED)&&
    r.t.a.alerts.equals(Collections.singletonList("0:结界检查:true")),"skip unavailable realm templates while already home");
  }finally{Main.missingAssets=false;}
  try(Rig r=new Rig(card)){
   r.enter(0,false);r.views[0]=room();r.now+=46000;r.tick();
   check(r.t.report.has(0,CARD_FAILED)&&r.t.a.alerts.isEmpty(),"no premature success or alert");
   for(String blocker:new String[]{"UI_CONFIRM","U_CONFIRM_SMALL","U_CONFIRM_ALTERNATE","BLOCKED","UI_REWARD","NO_ARROW","RS_N"}){
    r.only(0,screen("YARD_TREE",blocker),3);
   }
   r.only(0,screen("YARD_TREE"),1);
   r.only(0,screen("UI_CONFIRM","YARD_TREE"),1);
   r.only(0,screen("YARD_TREE"),1);
   r.tap(0,"YARD_TREE");
   r.views[0]=room();r.quiet(8);
   r.views[0]=screen("YARD","U_CONFIRM_SMALL");
   r.quiet(4);check(r.t.running,"a small confirmation hides the yard");
   r.views[0]=yard();r.tick();check(!r.t.finished,"one yard sample is not enough");
   r.waitFor(()->r.t.finished);
   check(r.flow.recovered()&&r.t.report.has(0,REALM_RESUMED)&&!r.t.report.has(0,CARD_SKIP)&&
     r.t.a.alerts.equals(Collections.singletonList("0:挂卡:true")),"one successful recovery receipt");
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);r.views[0]=room();r.now+=46000;r.tick();
   r.t.beforeInput=()->r.t.a.names.clear(0);
   r.waitFor(()->!r.t.running);
   check(!r.t.inputs.contains("0:YARD_TREE")&&!r.t.finished&&
     r.t.a.alerts.equals(Collections.singletonList("0:挂卡:false")),"changed role before dispatch");
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);r.t.a.notify=false;r.flow.recognitionFailed(r.now);
   r.views[0]=yard();r.waitFor(()->r.t.finished);r.flow.announce(true);
   check(r.t.inputs.size()==3&&r.t.a.alerts.size()==1&&r.t.a.last.contains("本次异常通知未送出"),
     "missing notification access never blocks the task or posts twice");
  }
  try(Rig r=new Rig(plan(both,true,true),null)){
   r.enter(0,false);Screen active=activeCard();active.cardSeconds=3500;
   r.only(0,active,2);r.back(0,false);r.enter(1,false);
   r.views[0]=room();r.views[1]=room();r.now+=46000;r.tick();
   r.tap(1,"YARD_TREE");r.views[1]=yard();r.quiet(6);
   check(r.t.running&&!r.t.finished&&Collections.frequency(r.t.inputs,"0:YARD_TREE")==1,
      "only verify, never navigate the passive account");
   r.views[0]=yard();r.waitFor(()->r.t.finished);
   check(r.t.report.has(0,CARD_ACTIVE)&&!r.t.report.has(0,CARD_FAILED)&&r.t.report.has(1,CARD_FAILED)
      &&r.t.report.has(1,REALM_RESUMED)&&!r.t.report.has(1,CARD_SET)
      &&r.t.a.alerts.equals(Collections.singletonList("1:挂卡:true")),"account-specific recovery");
  }
  try(Rig r=new Rig(foster)){
   r.friends(0);
   Screen list=page("local",false,"丙",0,60);r.only(0,list,3);
   list.amount=77;r.waitFor(()->r.t.realmRecovering);
   r.tap(0,"96,186");r.views[0]=nursery("UTILIZE_ADD");r.tap(0,"UI_BACK_BLUE");
   r.views[0]=room();r.tap(0,"YARD_TREE");r.views[0]=yard();r.waitFor(()->r.t.finished);
   check(r.t.report.has(0,FOSTER_FAILED)&&!r.t.inputs.contains("0:U_ENTER_REALM")&&
     r.t.a.alerts.equals(Collections.singletonList("0:寄养:true")),"close a verified list, no re-entry");
  }
  try(Rig r=new Rig(plan(growth(1,true,false),false,false),null)){
   r.enter(0,true);r.views[0]=home(1,0,"RS_R_SELECTED","CANDIDATE");r.tap(0,"CANDIDATE");
   r.now+=46000;r.tick();r.tap(0,"UI_BACK_BLUE");
   r.views[0]=room();r.tap(0,"YARD_TREE");r.views[0]=yard();r.waitFor(()->r.t.finished);
   check(r.t.report.has(0,GROW_FAILED)&&!r.t.report.has(0,GROW_FILLED)&&
     Collections.frequency(r.t.inputs,"0:CANDIDATE")==1,"never retry or credit uncertain placement");
  }
  RunPlan p=plan(both,true,true);
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.enter(1,false);
   Screen active=activeCard();active.cardSeconds=1500;
   r.only(1,active,2);r.cardToNursery(1);
   r.now+=46000;r.tick();
   check(!r.t.realmRecovering&&!r.t.finished&&!r.t.running&&r.t.report.has(1,CARD_ACTIVE)&&
     r.t.a.alerts.equals(Collections.singletonList("1:寄养:false")),
     "a failed second job preserves the first receipt and cannot launch daily tasks");
  }
 }
 static void recoverCard()throws Exception{
  try(Rig r=new Rig(plan(both,true,true),null)){
   r.enter(0,false);
   Screen active=activeCard();active.cardSeconds=500;
   r.only(0,active,1);r.now+=46000;r.tick();
   check(r.t.running,"optional realm timeout should not end the daily plan");
   r.tap(0,"UI_BACK_RED");
   r.views[0]=room();r.tap(0,"YARD_TREE");
   r.views[0]=yard();r.waitFor(()->r.t.finished);
   check(r.t.inputs.size()==5&&r.t.a.reminders.isEmpty(),"do not replay actions or start the next realm job");
  }
 }
 static void interruption()throws Exception{
  try(Rig r=new Rig(card)){
   r.t.beforeInput=()->r.t.a.names.clear(0);
   r.waitFor(()->!r.t.running);
   check(r.t.inputs.isEmpty()&&!r.t.finished,"revalidate identity at dispatch, not just at recognition");
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);
   Screen pending=activeCard();pending.cardSeconds=3000;
   r.only(0,pending,1);
   r.now+=46000;r.tick();
   check(r.t.realmRecovering&&!r.t.finished&&r.t.a.reminders.isEmpty(),"stale timer and timeout cannot finish a job");
  }
  try(Rig r=new Rig(card)){
   r.enter(0,false);
   Screen empty=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
   empty.stock.add(new RealmVision.Card(0,6,222,332,7,"",false));
   r.views[0]=empty;r.tap(0,"222,332");
   Screen view=screen("A_CHECK_CARD","A_ACTIVATE_YELLOW");view.selected=true;
   r.only(0,view,1);
   Point p=view.marks.get("A_ACTIVATE_YELLOW");
   view.marks.put("A_ACTIVATE_YELLOW",new Point(p.x+5,p.y));
   r.only(0,view,1);
   r.t.beforeInput=()->r.t.a.active=false;
   r.waitFor(()->!r.t.running);
   check(!r.t.inputs.contains("0:A_ACTIVATE_YELLOW")&&!r.t.report.has(0,CARD_SET),
     "changed location and loss of permission before submission");
  }
  RunPlan p=plan(peer,true,true);
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   visit(r);
   Screen noCandidate=nursery("RS_N_SELECTED","U_ADD_1");noCandidate.own=false;noCandidate.owner="甲";
   r.only(1,noCandidate,4);
   check(r.t.report.has(1,FOSTER_SKIP)&&r.t.a.reminders.isEmpty(),"no eligible N card, no foster command");
  }
 }
 static RealmOptions.Side guests(RealmOptions.Rule settings,int category,int position,boolean cross,boolean all){
  return new RealmOptions.Side(null,settings,RealmOptions.FRIENDS,category,position,cross,all,RealmOptions.N,false,false);
 }
 static Screen page(String id,boolean cross,String name,int kind,int amount){
  Screen s=screen(cross?"UTILIZE_ZONES_GROUP":"UTILIZE_FRIEND_GROUP",cross?"TO_LOCAL":"TO_CROSS","U_ENTER_REALM");
  s.page=id;s.selected=true;s.amount=amount;
  s.friends.add(new RealmVision.Card(kind,6,580,220,-1,name,true));
  return s;
 }
 static void categories()throws Exception{
  String[] labels={"RS_N","RS_R","RS_SR","RS_SSR","RS_SP","RS_UR","RS_MATERIAL"};
  for(int cat=0;cat<labels.length;cat++){
   int position=cat+1;
   try(Rig r=new Rig(guests(rule,cat,position,false,false))){
    r.friends(0);
    r.views[0]=page("same",false,"丙",0,65);r.tap(0,"U_ENTER_REALM");
    Screen all=nursery("U_ADD_2","FILTER","CANDIDATE");
    all.own=false;all.owner="丙";r.only(0,all,1);r.tap(0,"FILTER");
    Screen menu=nursery("U_ADD_2","RS_N",labels[cat],"CANDIDATE");
    menu.own=false;menu.owner="丙";r.only(0,menu,1);r.tap(0,labels[cat]);
    Screen ready=nursery("U_ADD_2",labels[cat]+"_SELECTED","CANDIDATE");
    ready.own=false;ready.owner="丙";
    r.only(0,ready,1);
    ready.portrait="another";r.only(0,ready,1);
    r.tap(0,"CANDIDATE");
    check(ready.candidateCategory==cat&&ready.candidatePosition==position,"wrong roster or slot");
    Screen confirm=screen("U_CONFIRM_SMALL","FOSTER_OK");confirm.owner="丙";
    r.only(0,confirm,1);r.tap(0,"FOSTER_OK");
    check(confirm.confirmCategory==cat&&"another".equals(confirm.confirmedPortrait)&&
      confirm.expectedKind==0&&confirm.expectedAmount==65,"confirm original portrait, category, card and yield");
    r.only(0,confirm,3);
   }
  }
  try(Rig r=new Rig(guests(rule,RealmOptions.SR,7,false,false))){
   r.friends(0);r.views[0]=page("same",false,"丙",0,65);r.tap(0,"U_ENTER_REALM");
   Screen noSlot=nursery("U_ADD_1","RS_SR_SELECTED");
   noSlot.own=false;noSlot.owner="丙";noSlot.roster="seven";r.only(0,noSlot,4);
   check(r.t.report.has(0,FOSTER_SKIP)&&noSlot.candidateCategory==RealmOptions.SR&&noSlot.candidatePosition==7,
     "missing requested slot must not fall back");
  }
 }
 static void friendTabs()throws Exception{
  for(boolean cross:new boolean[]{true,false}){
   try(Rig r=new Rig(guests(rule,RealmOptions.N,0,cross,false))){
    r.friends(0);
    Screen ambiguous=screen("UTILIZE_FRIEND_GROUP","UTILIZE_ZONES_GROUP","U_ENTER_REALM");
    r.only(0,ambiguous,3);
    Screen wrong=page("wrong",!cross,"错区",0,77);
    r.only(0,wrong,1);r.tap(0,cross?"TO_CROSS":"TO_LOCAL");
    Screen right=page("right",cross,"好友",0,40);
    r.only(0,right,1);r.tap(0,"U_ENTER_REALM");
    r.views[0]=visitor("好友");r.tap(0,"CANDIDATE");
    check(!r.t.report.has(0,FOSTER_SET),"entering the intended zone is not a receipt");
   }
  }
 }
 static Screen stock(String id,int kind,int amount,int y){
  Screen s=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
  s.page=id;s.stock.add(new RealmVision.Card(kind,6,220,y,amount,"",false));
  return s;
 }
 static void inventoryPages()throws Exception{
  RealmOptions.Rule thresholds=new RealmOptions.Rule(RealmOptions.TAIKO,4,true,7,20);
  RealmOptions.Side side=new RealmOptions.Side(thresholds,null,RealmOptions.PEER);
  try(Rig r=new Rig(side)){
   r.enter(0,false);
   Screen first=stock("one",1,80,211);first.filter="全部";
   r.views[0]=first;r.tap(0,"438,125");
   r.only(0,first,3);
   Screen options=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY","A_CARD_ALL","A_CARD_FISH","A_CARD_KAIKO");
   options.filter="全部";r.views[0]=options;r.tap(0,"A_CARD_KAIKO");
   r.only(0,options,3);
   r.only(0,first,3);
   first.filter="太鼓";r.only(0,first,1);
   first.filter="全部";r.only(0,first,2); // stale title returns during refresh
   first.filter="太鼓";r.only(0,first,3); // old fish rows are still visible
   r.views[0]=stock("two",0,6,250);r.swipe(0,true);
   r.views[0]=stock("three",0,7,391);r.tap(0,"220,391");
   check(!r.t.report.has(0,CARD_SET),"first qualified preferred page still needs confirmation");
  }
  try(Rig r=new Rig(side)){
   r.enter(0,false);
   r.views[0]=stock("first",0,6,280);r.swipe(0,true);r.swipe(0,true);
   r.tap(0,"438,125");
   r.views[0]=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY","A_CARD_ALL","A_CARD_FISH","A_CARD_KAIKO");
   r.tap(0,"A_CARD_FISH");
   Screen fish=stock("fresh",1,35,290);fish.filter="斗鱼";
   r.views[0]=fish;r.tap(0,"220,290");
  }
  try(Rig r=new Rig(side)){
   r.enter(0,false);
   Screen unknown=stock("stock",0,7,233);unknown.filter="";r.only(0,unknown,3);
   Screen partial=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY","A_CARD_FISH");
   partial.stock.addAll(unknown.stock);r.only(0,partial,4);
   Screen expanded=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY","A_CARD_ALL","A_CARD_FISH","A_CARD_KAIKO");
   r.only(0,expanded,1);
   Screen occupied=activeCard();occupied.cardSeconds=3600;r.only(0,occupied,2);
   check(r.t.report.has(0,CARD_ACTIVE),"new active card interrupts filter selection");
  }
  try(Rig r=new Rig(side)){
   r.enter(0,false);
   Screen empty=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");empty.page=null;empty.zeroStock=true;
   r.views[0]=empty;r.tap(0,"438,125");
   r.views[0]=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY","A_CARD_ALL","A_CARD_FISH","A_CARD_KAIKO");
   r.tap(0,"A_CARD_FISH");
   Screen fish=stock("second",1,25,239);fish.filter="斗鱼";r.views[0]=fish;r.tap(0,"220,239");
  }
  try(Rig r=new Rig(side)){
   r.enter(0,false);
   Screen stale=stock("unfiltered",0,8,234);stale.filter="全部";
   r.views[0]=stale;r.tap(0,"438,125");r.now+=8500;
   r.only(0,stale,1);
   check(r.t.realmRecovering&&r.t.report.has(0,CARD_FAILED),"stalled filter stops early without blind repeat");
  }
  RealmOptions.Rule fishFirst=new RealmOptions.Rule(RealmOptions.FISH,6,true);
  try(Rig r=new Rig(new RealmOptions.Side(fishFirst,null,0))){
   r.enter(0,false);
   Screen first=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
   first.filter="斗鱼";first.descending=true;first.stock.add(new RealmVision.Card(1,5,236,233,17,"",false));
   r.views[0]=first;r.tap(0,"438,125");
   r.views[0]=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY","A_CARD_ALL","A_CARD_FISH","A_CARD_KAIKO");
   r.tap(0,"A_CARD_KAIKO");r.views[0]=stock("drum",0,8,234);r.tap(0,"220,234");
  }
  RealmOptions.Rule exact=new RealmOptions.Rule(RealmOptions.TAIKO_ONLY,6,true);
  try(Rig r=new Rig(new RealmOptions.Side(exact,null,0))){
   r.enter(0,false);
   Screen low=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
   low.stock.add(new RealmVision.Card(0,5,236,233,8,"",false));low.descending=true;
   r.only(0,low,2);
   check(r.t.report.has(0,CARD_SKIP),"descending stock below minimum, no scroll or fallback for only mode");
  }
  try(Rig r=new Rig(new RealmOptions.Side(exact,null,0))){
   r.enter(0,false);
   Screen low=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");
   low.stock.add(new RealmVision.Card(0,5,236,233,8,"",false));r.views[0]=low;
   r.swipe(0,true);
   Screen noRead=screen("A_CHECK_CARD","A_EMPTY","A_ACTIVATE_GRAY");noRead.page=null;
   r.only(0,noRead,4);
   check(r.t.report.has(0,CARD_SKIP),"unreadable list must not select another kind");
  }
 }
 static void scan(Rig r,Screen first,Screen last)throws Exception{
  r.friends(0);
  r.views[0]=first;r.swipe(0,true);
  r.views[0]=last;r.swipe(0,true);r.swipe(0,true);
  check(!r.t.report.has(0,FOSTER_SKIP)&&!r.t.report.has(0,FOSTER_SET),"no receipt before proving end");
 }
 static void scanPages()throws Exception{
  RealmOptions.Rule min=new RealmOptions.Rule(RealmOptions.TAIKO,4,true,55,90);
  RealmOptions.Side all=guests(min,RealmOptions.N,0,false,true);
  try(Rig r=new Rig(all)){
   Screen first=page("A",false,"丙",0,71);
   scan(r,first,page("B",false,"丁",0,65));
   r.swipe(0,false);r.views[0]=first;r.tap(0,"U_ENTER_REALM");
   r.views[0]=visitor("丙");r.tap(0,"CANDIDATE");
  }
  try(Rig r=new Rig(all)){
   scan(r,page("A",false,"丙",0,65),page("B",false,"丁",0,71));
   r.tap(0,"U_ENTER_REALM");r.views[0]=visitor("丁");r.tap(0,"CANDIDATE");
  }
  try(Rig r=new Rig(all)){
   scan(r,page("A",false,"丙",0,54),page("B",false,"丁",1,89));
   r.waitFor(()->r.t.report.has(0,FOSTER_SKIP));
   check(!r.t.inputs.contains("0:U_ENTER_REALM")&&r.t.a.reminders.isEmpty(),
      "independent jade and stamina thresholds exclude every page");
  }
  try(Rig r=new Rig(all)){
   scan(r,page("A",false,"丙",0,71),page("B",false,"丁",0,65));
   r.swipe(0,false);r.views[0]=page("A",false,"丙",0,70);
   r.waitFor(()->r.t.realmRecovering||r.t.report.has(0,FOSTER_SKIP));
   check(!r.t.inputs.contains("0:U_ENTER_REALM")&&!r.t.report.has(0,FOSTER_SET),
     "winning friend's yield changed on return");
  }
 }
 static void fullThenAlternative()throws Exception{
  RealmOptions.Side all=guests(rule,RealmOptions.N,0,false,true);
  try(Rig r=new Rig(all)){
   Screen first=page("A",false,"丙",0,71),last=page("B",false,"丁",0,65);
   scan(r,first,last);
   r.swipe(0,false);r.views[0]=first;r.tap(0,"U_ENTER_REALM");
   Screen occupied=nursery();occupied.own=false;occupied.owner="丙";occupied.full=true;
   r.only(0,occupied,2);r.tap(0,"UI_BACK_BLUE");
   Screen hall=screen("SHI_CARD","SHI_GROWN","UI_BACK_YELLOW");
   hall.owner="丙";r.views[0]=hall;r.tap(0,"UI_BACK_YELLOW");
   r.views[0]=room();r.tap(0,"SHI_GROWN");
   r.views[0]=nursery("UTILIZE_ADD");r.tap(0,"UTILIZE_ADD");
   r.views[0]=first;r.swipe(0,true);
   r.views[0]=last;r.swipe(0,true);r.swipe(0,true);
   r.tap(0,"U_ENTER_REALM");r.views[0]=visitor("丁");r.tap(0,"CANDIDATE");
   check(Collections.frequency(r.t.inputs,"0:U_ENTER_REALM")==2,"retry another eligible friend only");
  }
 }
 static RealmOptions.Side growth(int category,boolean fill,boolean replace){
  return new RealmOptions.Side(null,null,RealmOptions.PEER,RealmOptions.N,0,false,false,category,fill,replace);
 }
 static Screen home(int vacant,int maximum,String... keys){
  Screen s=nursery(keys);s.empty=vacant;s.max=maximum;
  return s;
 }
 static void noGrowth()throws Exception{
  RealmOptions.Side fill=growth(RealmOptions.SR,true,false),replace=growth(RealmOptions.SR,false,true);
  try(Rig r=new Rig(plan(fill,false,false),null)){
   r.enter(0,true);r.views[0]=home(0,4,"RS_SR_SELECTED","MAX_2","CANDIDATE");
   r.waitFor(()->r.t.report.has(0,GROW_SKIP));
   check(r.t.inputs.size()==3,"fill-only must never evict a max-level occupant");
  }
  try(Rig r=new Rig(plan(replace,false,false),null)){
   r.enter(0,true);
   Screen other=home(0,4,"RS_SR_SELECTED","MAX_2","CANDIDATE");
   other.own=false;other.owner="丙";r.only(0,other,3);
   r.only(0,home(-1,-1,"RS_SR_SELECTED","MAX_2","CANDIDATE"),3);
   r.views[0]=home(0,4,"RS_SR_SELECTED","MAX_2");
   r.waitFor(()->r.t.report.has(0,GROW_SKIP));
   check(r.t.inputs.size()==3,"without a confirmed replacement do not vacate the slot");
  }
 }
 static void homeTraining()throws Exception{
  RealmOptions.Side train=growth(RealmOptions.SR,true,true);
  try(Rig r=new Rig(plan(train,false,false),null)){
   r.enter(0,true);
   Screen vacancy=home(2,32,"RS_SR_SELECTED","MAX_5","CANDIDATE");
   r.only(0,vacancy,1);r.tap(0,"CANDIDATE");r.only(0,vacancy,3);
   check(vacancy.candidateCategory==RealmOptions.SR&&vacancy.candidatePosition==0,
     "growth uses the home category, not the foster category");
   Screen filled=home(0,32,"RS_SR_SELECTED","MAX_5","CANDIDATE");
   filled.portrait="second";r.only(0,filled,1);
   filled.placed=true;r.only(0,filled,1);
   check(!r.t.report.has(0,GROW_FILLED),"one identity match cannot confirm a placement");
   r.waitFor(()->r.t.report.has(0,GROW_FILLED));
   check(filled.checkedSlot==1&&filled.checkedCategory==RealmOptions.SR&&"first".equals(filled.checkedPortrait),
     "confirm identity at original vacancy");
   r.tap(0,"MAX_5");r.only(0,filled,3);
   check(!r.t.report.has(0,GROW_REPLACED),"removal is not replacement");
   Screen vacated=home(32,0,"RS_SR_SELECTED","CANDIDATE");
   vacated.portrait="second";r.only(0,vacated,1);
   vacated.portrait="second-shifted";r.only(0,vacated,1);
   check(Collections.frequency(r.t.inputs,"0:CANDIDATE")==1,"recheck the shifted card before placement");
   r.tap(0,"CANDIDATE");
   r.only(0,vacated,3);
   Screen after=home(0,0,"RS_SR_SELECTED");after.placed=true;r.only(0,after,1);
   check(!r.t.report.has(0,GROW_REPLACED),"one post-replacement frame cannot prove success");
   r.waitFor(()->r.t.report.has(0,GROW_REPLACED));
   check(after.checkedSlot==5&&after.checkedCategory==RealmOptions.SR&&"second-shifted".equals(after.checkedPortrait),
     "verify the replacement at the exact newly vacant slot");
   r.back(0,true);r.waitFor(()->r.t.finished);
   check(!r.t.report.has(0,GROW_SKIP)&&r.t.a.reminders.isEmpty()&&
      Collections.frequency(r.t.inputs,"0:CANDIDATE")==2&&Collections.frequency(r.t.inputs,"0:MAX_5")==1,
      "both home actions recorded once without timers");
  }
 }
 static void independentGrowth()throws Exception{
  RealmOptions.Side left=growth(RealmOptions.N,true,false),right=growth(RealmOptions.SP,false,true);
  RunPlan p=plan(left,true,false).withRealm(new RealmOptions(left,right,false));
  try(Rig r=new Rig(p,null)){
   r.enter(0,true);r.views[0]=home(0,4,"RS_N_SELECTED","MAX_2","CANDIDATE");
   r.waitFor(()->r.t.report.has(0,GROW_SKIP));r.back(0,true);
   r.enter(1,true);
   Screen full=home(0,4,"RS_SP_SELECTED","MAX_2","CANDIDATE");
   r.only(1,full,1);r.tap(1,"MAX_2");r.only(1,full,3);
   check(full.candidateCategory==RealmOptions.SP,"confirm the clone's roster before vacating");
   Screen empty=home(4,0,"RS_SP_SELECTED","CANDIDATE");
   r.only(1,empty,1);r.tap(1,"CANDIDATE");
   Screen occupied=home(0,0,"RS_SP_SELECTED");occupied.placed=true;r.views[1]=occupied;
   r.waitFor(()->r.t.report.has(1,GROW_REPLACED));r.back(1,true);r.waitFor(()->r.t.finished);
   check(!r.t.report.has(0,GROW_REPLACED)&&!r.t.report.has(1,GROW_SKIP)&&!r.t.report.has(1,GROW_FILLED),
     "only the clone replaced a max-level occupant");
  }
 }
 static void sharedVisit()throws Exception{
  RealmOptions.Side all=new RealmOptions.Side(rule,rule,RealmOptions.FRIENDS,
    RealmOptions.R,0,false,false,RealmOptions.N,true,true);
  try(Rig r=new Rig(all)){
   r.enter(0,false);
   Screen active=activeCard();active.cardSeconds=7200;r.only(0,active,2);r.tap(0,"UI_BACK_RED");
   check(r.flow.progress().contains("准备检查寄养"),"do not announce a return between card and foster");
   r.only(0,room(),1);
   Screen guest=room();guest.owner="丙";r.only(0,guest,3);
   r.only(0,screen("SHI_CARD","SHI_GROWN"),3);
   r.only(0,room(),1);r.tap(0,"SHI_GROWN");
   int max=63;
   for(int i=0;i<6;i++){
    Screen ready=home(0,max,"RS_N_SELECTED","MAX_"+i,"CANDIDATE");
    ready.portrait="n"+i;ready.fosterSeconds=3600;
    if(i==0){
     r.only(0,ready,2);
     check(r.t.report.has(0,FOSTER_ACTIVE)&&r.t.a.reminders.size()==2,"both timers precede home changes");
     check(r.flow.progress().contains("准备检查自家育成"),"do not announce a return during the roster handoff");
     r.only(0,ready,2);
     check(ready.candidateCategory==-1,"confirm our roster twice before looking for replacements");
    }
    r.views[0]=ready;r.tap(0,"MAX_"+i);
    max^=1<<i;
    Screen vacant=home(1<<i,max,"RS_N_SELECTED","CANDIDATE");vacant.portrait=ready.portrait;
    r.views[0]=vacant;r.tap(0,"CANDIDATE");
    Screen filled=home(0,max,"RS_N_SELECTED");filled.placed=true;r.only(0,filled,2);
    check(filled.checkedSlot==i&&filled.checkedCategory==RealmOptions.N&&ready.portrait.equals(filled.checkedPortrait),
       "confirm the new N in each of the six home slots");
   }
   r.back(0,true);r.waitFor(()->r.t.finished);
   check(r.t.inputs.size()==19&&r.t.report.has(0,CARD_ACTIVE)&&r.t.report.has(0,GROW_REPLACED)&&
     !r.t.report.has(0,GROW_SKIP)&&r.t.a.cancels==0&&
     r.t.a.reminders.equals(Arrays.asList("0:甲:false:7200000","0:甲:true:3600000")),
     "one daily visit covers both timers and six replacements");
  }
  try(Rig r=new Rig(all)){
   r.enter(0,false);
   Screen active=activeCard();active.cardSeconds=7200;r.only(0,active,2);r.tap(0,"UI_BACK_RED");
   r.only(0,room(),1);r.t.beforeInput=()->r.t.a.slots[0].id++;
   r.waitFor(()->!r.t.running);
   check(!r.t.finished&&r.t.inputs.size()==4&&r.t.a.reminders.size()==1&&!r.t.report.has(0,FOSTER_ACTIVE),
     "check the bound display again at the in-place card to nursery tap");
  }
 }
 static void sharedVisitGuards()throws Exception{
  RealmOptions.Side side=new RealmOptions.Side(null,rule,RealmOptions.PEER,
    RealmOptions.N,0,false,false,RealmOptions.N,true,true);
  RunPlan p=plan(side,true,true);
  try(Rig r=new Rig(p,null)){
   r.enter(0,true);
   Screen active=home(0,0,"RS_N_SELECTED");active.fosterSeconds=3600;
   r.only(0,active,6);r.back(0,true);r.views[0].glyph=-1;r.quiet(30);
   check(r.t.report.has(0,GROW_SKIP)&&r.t.a.last.contains("育成检查后返回庭院异常")&&
     r.t.a.last.contains("寄养提醒已登记")&&r.t.a.last.contains("分身寄养尚未检查"),
     "completed home inspection is separate from a failed return");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   visit(r);
   Screen guest=home(1,0,"RS_N_SELECTED","CANDIDATE");
   guest.own=false;guest.owner="甲";guest.full=true;
   r.only(1,guest,2);r.tap(1,"UI_BACK_BLUE");
   Screen hall=screen("SHI_CARD","SHI_GROWN","UI_BACK_YELLOW");
   r.only(1,hall,3);hall.owner="甲";r.tap(1,"UI_BACK_YELLOW");
   r.views[1]=room();r.tap(1,"SHI_GROWN");
   Screen unclear=home(1,0,"RS_N_SELECTED","CANDIDATE");unclear.own=false;
   r.only(1,unclear,4);
   Screen vacancy=home(1,0,"RS_N_SELECTED","CANDIDATE");
   r.only(1,vacancy,1);r.tap(1,"CANDIDATE");
   Screen filled=home(0,0,"RS_N_SELECTED");filled.placed=true;r.only(1,filled,2);
   r.back(1,true);r.waitFor(()->r.t.finished);
   check(r.t.report.has(1,FOSTER_SKIP)&&r.t.report.has(1,GROW_FILLED)&&r.t.report.renewalReady()&&
     guest.candidateCategory==-1&&unclear.candidateCategory==-1&&vacancy.candidateCategory==RealmOptions.N&&
     Collections.frequency(r.t.inputs,"1:YARD_TREE")==1&&r.t.a.reminders.isEmpty(),
     "after a full peer, leave the guest hall and fill a slot only on the verified home roster");
  }
  try(Rig r=new Rig(p,null)){
   r.enter(0,true);
   Screen active=home(1,0,"RS_N_SELECTED","CANDIDATE");active.fosterSeconds=3600;
   r.only(0,active,2);r.tap(0,"CANDIDATE");
   r.now+=46000;r.tick();r.back(0,true);r.waitFor(()->r.t.finished);
   check(r.t.report.has(0,FOSTER_ACTIVE)&&r.t.report.has(0,GROW_FAILED)&&r.t.report.has(0,REALM_RESUMED)&&
     !r.t.report.has(0,GROW_FILLED)&&r.t.inputs.size()==6&&!r.t.inputs.contains("1:MAIN_GOTO_GUILD")&&
     r.t.a.cancels==0&&r.t.a.reminders.equals(Collections.singletonList("0:甲:true:3600000"))&&
     r.t.a.alertReason.contains("本体寄养中")&&r.t.a.alertReason.contains("寄养提醒已登记")&&
     r.t.a.alertReason.contains("分身寄养尚未检查"),
     "training recovery preserves the timer and stops before touching the other account");
  }
 }
 static void renewalWithGrowth()throws Exception{
  RealmOptions.Side all=new RealmOptions.Side(rule,rule,RealmOptions.PEER,
    RealmOptions.N,0,false,false,RealmOptions.SR,true,true);
  RunPlan p=plan(all,true,true);
  for(int i=0;i<2;i++)for(boolean source:new boolean[]{true,false}){
   String role=i==0?"甲":"乙";
   RealmDue request=RealmDue.create(p,i,role,i==0?"乙":"甲",source,10000,1000,1000,1).delivered();
   try(Rig r=new Rig(p,request)){
    r.enter(i,false);
    Screen existing=activeCard();existing.cardSeconds=7200;
    r.only(i,existing,2);r.cardToNursery(i);
    Screen active=home(1,0,"RS_SR_SELECTED","CANDIDATE");active.fosterSeconds=3600;
    r.only(i,active,2);
    r.only(i,active,1);r.tap(i,"CANDIDATE");r.only(i,active,3);
    Screen filled=home(0,0,"RS_SR_SELECTED");filled.placed=true;
    r.only(i,filled,2);r.back(i,true);r.waitFor(()->r.t.finished);
    check(r.t.report.renewalReady()&&r.t.inputs.size()==8&&r.t.report.has(i,CARD_ACTIVE)&&r.t.report.has(i,FOSTER_ACTIVE)&&
       r.t.report.has(i,GROW_FILLED)&&!r.t.report.includes(1-i)&&
       r.t.a.reminders.equals(Arrays.asList(i+":"+role+":false:7200000",i+":"+role+":true:3600000")),
       "each notification checks card, foster and home only on the selected account");
   }
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.enter(1,false);
   Screen active=activeCard();active.cardSeconds=3600;
   r.only(1,active,2);r.tap(1,"UI_BACK_RED");
   r.t.a.names.labels[1]="新分身";r.views[1]=yard();r.views[1].glyph=1;
   r.waitFor(()->!r.t.running);
   check(!r.t.finished&&!r.t.realmRecovering&&r.t.inputs.size()==4&&!r.t.report.renewalReady()&&
      r.t.a.last.contains("返回庭院时无法确认分身昵称")&&r.t.a.reminders.size()==1&&
      r.t.report.has(1,CARD_ACTIVE)&&!r.t.report.has(1,FOSTER_ACTIVE),
      "identity change between jobs stops dispatch and keeps the first receipt");
  }
  for(boolean source:new boolean[]{true,false}){
   RealmOptions.Side subset=new RealmOptions.Side(source?null:rule,source?rule:null,RealmOptions.FRIENDS,
     RealmOptions.N,0,false,false,RealmOptions.N,true,false);
   RunPlan solo=plan(subset,false,true);
   RealmDue request=RealmDue.create(solo,0,"甲",source,10000,1000,1000,1).delivered();
   try(Rig r=new Rig(solo,request)){
    if(source){
     r.friends(0);
     Screen list=home(1,0,"UTILIZE_FRIEND_GROUP","U_ENTER_REALM","RS_N_SELECTED","CANDIDATE");list.page=null;
     r.only(0,list,4);r.tap(0,"96,186");
     check(r.t.report.has(0,FOSTER_SKIP)&&list.candidateCategory==-1,"close the list before home training");
    }else{
     r.enter(0,false);
     r.only(0,screen("A_CHECK_CARD","A_DEMOUNT","A_ACTIVATE_YELLOW","UI_BACK_RED"),2);
     r.cardToNursery(0);
    }
    r.only(0,home(0,0,"RS_N_SELECTED"),2);r.back(0,true);
    r.waitFor(()->r.t.finished);
    check(r.t.report.renewalReady()&&r.t.report.has(0,source?FOSTER_SKIP:CARD_SKIP)&&r.t.report.has(0,GROW_SKIP)&&
       r.t.inputs.size()==7&&r.t.a.reminders.isEmpty(),
       "an ordinary skip still checks enabled training and never adds a disabled job");
   }
  }
 }
 static void peerBeforeCrossZone()throws Exception{
  RealmOptions.Rule min=new RealmOptions.Rule(RealmOptions.TAIKO,4,true,55,80);
  RealmOptions.Side pref=new RealmOptions.Side(null,min,RealmOptions.PEER_FIRST,
    RealmOptions.N,0,true,false,RealmOptions.N,false,false);
  RunPlan p=plan(pref,true,true);
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.friends(1);
   r.views[1]=page("initial",true,"甲",0,72);r.tap(1,"TO_LOCAL");
   Screen local=page("local",false,"甲",0,70);
   r.views[1]=local;r.tap(1,"U_ENTER_REALM");r.views[1]=visitor("甲");r.tap(1,"CANDIDATE");
   check(!r.t.inputs.contains("1:TO_CROSS"),"a qualifying same-zone peer has priority");
  }
  try(Rig r=new Rig(p,renewal(p,"乙"))){
   r.friends(1);
   Screen local=page("local",false,"甲",0,54);
   r.views[1]=local;r.swipe(1,true);r.swipe(1,true);r.tap(1,"96,186");
   r.views[1]=nursery("UTILIZE_ADD");r.tap(1,"UTILIZE_ADD");
   r.views[1]=local;r.tap(1,"TO_CROSS");
   r.views[1]=page("cross",true,"丁",0,55);r.tap(1,"U_ENTER_REALM");
   r.views[1]=visitor("丁");r.tap(1,"CANDIDATE");
   check(Collections.frequency(r.t.inputs,"1:U_ENTER_REALM")==1,"below-threshold peer not entered");
  }
 }
 static void nextRoster()throws Exception{
  try(Rig r=new Rig(foster)){
   r.friends(0);r.views[0]=page("local",false,"丙",0,60);r.tap(0,"U_ENTER_REALM");
   Screen busy=nursery("U_ADD_2","RS_N_SELECTED");busy.own=false;busy.owner="丙";busy.roster="busy";
   r.only(0,busy,3);r.nextRoster(0);
   Screen ready=visitor("丙");ready.roster="next";
   r.only(0,ready,1);r.tap(0,"CANDIDATE");
   check(ready.candidatePosition==0,"auto foster can use the next roster page");
  }
  RealmOptions.Side replace=growth(RealmOptions.SR,false,true);
  try(Rig r=new Rig(plan(replace,false,false),null)){
   r.enter(0,true);
   Screen busy=home(0,4,"RS_SR_SELECTED","MAX_2");busy.roster="busy";
   r.only(0,busy,3);r.nextRoster(0);
   Screen ready=home(0,4,"RS_SR_SELECTED","MAX_2","CANDIDATE");ready.roster="next";
   r.only(0,ready,1);r.tap(0,"MAX_2");
   check(ready.candidateCategory==RealmOptions.SR,"wait for a confirmed home replacement on the next page");
  }
 }
 static void lateScroll()throws Exception{
  // The first frame after the second swipe still shows the old page. The list
  // then moves. A single stale frame must not terminate a full-list search.
  try(Rig r=new Rig(guests(rule,RealmOptions.N,0,false,true))){
   r.friends(0);
   Screen before=page("one",false,"丙",0,54);
   r.views[0]=before;r.swipe(0,true);r.swipe(0,true);
   r.only(0,before,1);
   r.views[0]=page("two",false,"丁",0,55);r.swipe(0,true);
   check(!r.t.inputs.contains("0:U_ENTER_REALM"),"page movement invalidates a tentative end");
  }
 }
 static void interruptedGrowth()throws Exception{
  RealmOptions.Side replace=growth(RealmOptions.SR,false,true);
  try(Rig r=new Rig(plan(replace,false,false),null)){
   r.enter(0,true);
   Screen full=home(0,4,"RS_SR_SELECTED","MAX_2","CANDIDATE");
   r.only(0,full,1);full.portrait="other";r.only(0,full,1);r.tap(0,"MAX_2");
   r.only(0,full,4);
   r.only(0,home(1,0,"RS_SR_SELECTED","CANDIDATE"),4);
   r.only(0,home(4,0,"RS_SR_SELECTED","CANDIDATE","UI_CONFIRM"),4);
   r.views[0]=home(4,0,"RS_SR_SELECTED","CANDIDATE"); // original portrait is gone
   r.waitFor(()->r.t.realmRecovering);
   check(!r.t.finished&&!r.t.report.has(0,GROW_REPLACED)&&!r.t.report.has(0,GROW_SKIP)&&
     !r.t.inputs.contains("0:CANDIDATE")&&Collections.frequency(r.t.inputs,"0:MAX_2")==1,
     "after removal do not repeat the tap, substitute a different candidate or claim success");
  }
  try(Rig r=new Rig(plan(replace,false,false),null)){
   r.enter(0,true);
   r.views[0]=home(0,4,"RS_SR_SELECTED","MAX_2","CANDIDATE");
   r.t.beforeInput=()->r.t.a.names.clear(0);
   r.waitFor(()->!r.t.running);
   check(!r.t.inputs.contains("0:MAX_2"),"stop before removal if account changes during dispatch");
  }
  try(Rig r=new Rig(plan(replace,false,false),null)){
   r.enter(0,true);
   r.views[0]=home(4,2,"RS_SR_SELECTED","MAX_1","CANDIDATE");
   r.waitFor(()->r.t.report.has(0,GROW_SKIP));
   check(r.t.inputs.size()==3,"replace-only must not consume an old vacancy or create another");
  }
 }
 static void mismatchedPlacement()throws Exception{
  try(Rig r=new Rig(plan(growth(RealmOptions.SR,true,false),false,false),null)){
   r.enter(0,true);
   r.views[0]=home(3,4,"RS_SR_SELECTED","CANDIDATE");r.tap(0,"CANDIDATE");
   Screen mismatch=home(0,4,"RS_SR_SELECTED");mismatch.placed=true;
   r.only(0,mismatch,3); // Two vacancies changed after a single tap.
   r.only(0,home(2,4,"RS_SR_SELECTED"),3); // Occupant differs from the selected portrait.
   check(!r.t.report.has(0,GROW_FILLED),"never accept the wrong placement");
   r.now+=46000;r.tick();
   check(r.t.realmRecovering&&!r.t.finished&&!r.t.report.has(0,GROW_SKIP),"unclear outcome is not a skip");
  }
 }
 static void interruptedTabs()throws Exception{
  try(Rig r=new Rig(guests(rule,RealmOptions.N,0,true,false))){
   r.friends(0);
   Screen cross=page("cross",true,"丙",0,60);
   r.only(0,cross,3);
   r.only(0,page("local",false,"丙",0,60),3);
   r.only(0,cross,1);
   r.tap(0,"U_ENTER_REALM");
   check(!r.t.inputs.contains("0:TO_CROSS"),"a changed tab cannot reuse a pending entry tap");
  }
 }
 static void perAccountReminders()throws Exception{
  for(int side=0;side<2;side++){
   RunPlan p=plan(both,true,true).withRealm(new RealmOptions(both,both,1<<side));
   try(Rig r=new Rig(p,null)){
    for(int i=0;i<2;i++){
     r.enter(i,false);Screen active=activeCard();active.cardSeconds=8000;
     r.only(i,active,2);r.back(i,false);
    }
    for(int i=0;i<2;i++){
     r.enter(i,true);Screen active=nursery();active.fosterSeconds=7000;
     r.only(i,active,2);r.back(i,true);
    }
    r.waitFor(()->r.t.finished);
    String who=side+":"+r.t.a.names.labels[side];
    check(r.t.a.reminders.equals(Arrays.asList(who+":false:8000000",who+":true:7000000")),
      "only opted-in account may schedule reminders "+r.t.a.reminders);
   }
  }
 }
 static void stuckFilter()throws Exception{
  try(Rig r=new Rig(foster)){
   r.friends(0);r.views[0]=page("local",false,"丙",0,60);r.tap(0,"U_ENTER_REALM");
   Screen stuck=nursery("U_ADD_2","FILTER");stuck.own=false;stuck.owner="丙";
   r.views[0]=stuck;r.tap(0,"FILTER");r.tap(0,"FILTER");
   r.waitFor(()->r.t.realmRecovering);
   check(Collections.frequency(r.t.inputs,"0:FILTER")==2,"do not tap a stuck filter indefinitely");
  }
 }
 static void skipGuest()throws Exception{
  // No eligible card in another player's nursery. The first hall is still
  // theirs, with a yellow Back button instead of our courtyard shortcut.
  try(Rig r=new Rig(foster)){
   r.friends(0);r.views[0]=page("local",false,"丙",0,60);r.tap(0,"U_ENTER_REALM");
   Screen roster=nursery("U_ADD_2","RS_N_SELECTED");roster.own=false;roster.owner="丙";
   r.only(0,roster,4);r.tap(0,"UI_BACK_BLUE");
   Screen guest=screen("SHI_CARD","SHI_GROWN","UI_BACK_YELLOW");
   guest.owner="丁";r.only(0,guest,3);
   guest.owner="丙";r.tap(0,"UI_BACK_YELLOW");
   r.views[0]=room();r.tap(0,"YARD_TREE");
   r.views[0]=yard();r.waitFor(()->r.t.finished);
   check(r.t.report.has(0,FOSTER_SKIP)&&r.t.a.reminders.isEmpty(),"return from a skipped visit");
  }
 }
 static void rosterLimit()throws Exception{
  for(int pages:new int[]{1,16}){
   try(Rig r=new Rig(foster)){
    r.friends(0);r.views[0]=page("local",false,"丙",0,60);r.tap(0,"U_ENTER_REALM");
    Screen busy=nursery("U_ADD_2","RS_N_SELECTED");busy.own=false;busy.owner="丙";
    r.views[0]=busy;
    for(int i=0;i<pages;i++){
     busy.roster="row"+i;r.nextRoster(0);
    }
    if(pages==16)busy.roster="further";
    r.waitFor(()->r.t.report.has(0,FOSTER_SKIP));
    check(Collections.frequency(r.t.inputs,"0:swipe")==pages,"bound roster scrolling after "+pages+" page(s)");
   }
  }
 }
 static void conflictingViews()throws Exception{
  try(Rig r=new Rig(foster)){
   r.enter(0,true);
   Screen other=nursery();other.own=false;other.owner="并非本人";other.fosterSeconds=2222;
   r.only(0,other,2);
   check(!r.t.report.has(0,FOSTER_ACTIVE)&&r.t.a.reminders.isEmpty(),
     "another account's realm countdown cannot become my reminder");
  }
 }
 public static void main(String[] args)throws Exception{
  rewardsOnEntry();
  returnAfterFlicker();nameplateChanges();recheckGuards();cancelRecheck();fosterReturnNotices();
  fixedColumnRenewal();fixedColumnPortrait();reminderPartners();recoverCard();guardedReturn();identity();occupied();noVacancy();renewalOnly();expiredRenewal();cardRenewal();activate();foster();friendSelection();interruption();conflictingViews();
  categories();friendTabs();
  inventoryPages();scanPages();fullThenAlternative();
  noGrowth();homeTraining();independentGrowth();sharedVisit();sharedVisitGuards();renewalWithGrowth();
  peerBeforeCrossZone();
  nextRoster();
  lateScroll();rosterLimit();skipGuest();stuckFilter();
  interruptedGrowth();mismatchedPlacement();interruptedTabs();
  perAccountReminders();
  System.out.println("RealmFlowRegression "+checks+" checks passed");
 }
}

final class Screen {
 int side,glyph,glyphSide=-1,ocrMillis;
 String text;
 final List<Boolean> nameReads=new ArrayList<>();
 private static final Map<String,Point> anchors=new HashMap<>();
 final Map<String,Point> marks=new LinkedHashMap<>();
 final List<RealmVision.Card> stock=new ArrayList<>(),friends=new ArrayList<>();
 String owner="",page="single",portrait="first",confirmedPortrait,roster;
 String filter="太鼓";
 boolean descending,zeroStock;
 int candidateCategory=-1,candidatePosition=-1,confirmCategory=-1;
 int empty=-1,max=-1,checkedSlot=-1,checkedCategory=-1;
 boolean placed;
 String checkedPortrait;
 RealmVision.Card expired;
 int cardSeconds=-1,fosterSeconds=-1,amount=-1;
 int reads,expectedKind=-1,expectedAmount=-1;boolean selected,own,full;
 Screen(String... keys){
  for(String key:keys){
   int n=anchors.size();
   marks.put(key,anchors.computeIfAbsent(key,k->new Point(70+(n%11)*102,75+(n/11)*96)));
  }
 }
 String hit(int x,int y){
  for(Map.Entry<String,Point> m:marks.entrySet())if(x==m.getValue().x&&y==m.getValue().y)return m.getKey();
  return x+","+y;
 }
}

final class Vision {
 Screen frame;
 Point find(String key){return frame.marks.get(key);}
 Point dailyScroll(){return find("SCROLL");}
 boolean has(String... keys){for(String key:keys)if(find(key)!=null)return true;return false;}
 boolean blockedBy(String... keys){return has(keys);}
 boolean atCourtyard(){return has("YARD");}
 boolean dailyYard(){return has("YARD");}
 Point realmTree(){return find("YARD_TREE");}
 boolean navigationBlocked(boolean allowCard){return has("BLOCKED","UI_CONFIRM","I_ACCEPT","UI_REWARD")||!allowCard&&has("UI_BACK_RED");}
 boolean recoveryYard(){return has("YARD")&&!navigationBlocked(false);}
 Point realmRecoveryTree(){return has("NO_ARROW")?null:realmTree();}
}
final class RealmVision {
 /* Production observations */
 Screen screen;
 RealmVision(Object assets)throws java.io.IOException{if(assets==null)throw new java.io.IOException();}
 void load(Screen frame,Object reader){screen=frame;screen.reads++;}
 void close(){}
 Point find(String key){return screen.marks.get(key);}
 boolean has(String key){return find(key)!=null;}
 boolean ownNursery(){return screen.own;}
 boolean bothOccupied(){return screen.full;}
 Point harvest(){return find("HARVEST");}
 String roomReward(){
  for(String k:screen.marks.keySet())if(k.startsWith("A_HARVEST_")||k.equals("CARD_EXP"))return k;
  return null;
 }
 Card expiredCard(){return screen.expired;}
 int emptyMask(){return screen.empty;}
 int fullLevelMask(){return screen.max;}
 Point maxTarget(int index){return find("MAX_"+index);}
 boolean placed(int slot,int category,String id){
  screen.checkedSlot=slot;screen.checkedCategory=category;screen.checkedPortrait=id;
  return screen.placed;
 }
 Point friendTabTarget(boolean cross){return find(cross?"TO_CROSS":"TO_LOCAL");}
 String listId(boolean friends){return screen.page;}
 String stockFilter(){return screen.filter;}
 boolean descendingStock(){return screen.descending;}
 boolean zeroStock(){return screen.zeroStock;}
 String rosterId(int cat){return screen.roster;}
 Point confirm(boolean foster,int kind,int amount,int category,String portrait){
  screen.confirmCategory=category;screen.confirmedPortrait=portrait;
  return confirm(foster,kind,amount);
 }
 Point confirm(boolean foster,int kind,int amount){
  screen.expectedKind=kind;screen.expectedAmount=amount;
  return find(foster?"FOSTER_OK":"CARD_OK");
 }
 int timer(boolean foster){return foster?screen.fosterSeconds:screen.cardSeconds;}
 List<Card> cards(boolean friends){return friends?screen.friends:screen.stock;}
 boolean selected(Card c){return screen.selected;}
 int friendAmount(int kind){return screen.amount;}
 String friendName(){return screen.owner;}
 Point candidate(int cat,int position){
  screen.candidateCategory=cat;screen.candidatePosition=position;
  return find("CANDIDATE");
 }
 String candidateId(Point p){return p==null?null:screen.portrait;}
 static boolean sameCandidate(int cat,String before,String after){
  return before.equals(after)||"second".equals(before)&&"second-shifted".equals(after);
 }
 Point nCandidate(){return candidate(0,0);}
 Point filter(){return find("FILTER");}
}

final class Main {
 static final String TAG="test";
 static final class Slot {
  int user,id;
  Slot(int i){user=i==0?0:900;id=377+i;}
 }
 final Slot[] slots={new Slot(0),new Slot(1)};
 final LiveNames names=new LiveNames(this);
 final List<String> reminders=new ArrayList<>(),alerts=new ArrayList<>();
 int cancels;RealmDue sibling;long left;
 boolean active=true,notify=true;
 String last="",alertReason="";
 boolean canAutomate(){return active;}
 static boolean missingAssets;
 Object getAssets(){return missingAssets?null:this;}
 void note(String message){last=message;}
}
final class SystemClock {
 static long ms;
 static long elapsedRealtime(){return ms;}
}
final class Log {static void i(String tag,String message){}}
final class NameGlyph {
 final int side,strokes;
 NameGlyph(Screen s){side=s.glyphSide<0?s.side:s.glyphSide;strokes=s.glyph;}
 static NameGlyph yard(Screen s){return s.glyph<0?null:new NameGlyph(s);}
 boolean sameYard(NameGlyph other){return other!=null&&side==other.side&&strokes==other.strokes;}
 // 2 and 3 differ from 0 only in decoration. 1 is a different character.
 private int letters(){return strokes==2||strokes==3?0:strokes;}
 boolean sameYardLettering(NameGlyph other){return other!=null&&side==other.side&&letters()==other.letters();}
}
final class NameReader {
 String yard(Screen s,boolean second){
  SystemClock.ms+=s.ocrMillis;s.nameReads.add(second);return s.text;
 }
}
final class LiveNames {
 /* Production name scan */
 final String[] labels={"甲","乙"};
 NameReader reader(){if(reader==null)reader=new NameReader();return reader;}
 private void refresh(){}
}
final class RealmReminders {
 static boolean failure(Main a,int side,String job,String reason,boolean continued){
  a.alertReason=reason;
  a.alerts.add(side+":"+job+":"+continued);return a.notify;
 }
 private static RealmDue read(Main a,String key){return a.sibling;}
 private static long remaining(Main a,RealmDue due){return a.left;}
 /* Production fixed proof */
 static boolean schedule(Main a,RunPlan p,int i,String name,String peer,boolean foster,long remaining,String portrait){
  if(p.dailyMask()==3)RealmFlowRegression.check(a.names.labels[1-i].equals(peer),"schedule the paired character");
  a.reminders.add(i+":"+name+":"+foster+":"+remaining);return a.notify;
 }
 static void cancel(Main a,String id,int side,boolean foster){a.cancels++;}
}
final class Tasks {
 static final int REALM=10;
 final Main a=new Main();
 final Vision v=new Vision();
 final RunPlan config;
 final List<String> inputs=new ArrayList<>();
 int vertical,horizontal;
 RunReport report;
 RealmFlow realm;
 Pairing pair;
 final class Pairing {
  final LiveNames.Identity owner=a.names.identity(0),clone=a.names.identity(1);
  boolean current(){return owner!=null&&clone!=null&&owner==a.names.identity(0)&&clone==a.names.identity(1);}
 }
 void advanced(long now){}
 boolean running=true,manual,finished,fresh=true;
 int phase=REALM,generation=1;
 Tasks(RunPlan plan,RealmDue request){
  config=plan;
  int mask=plan.dailyMask();
  RunJournal j=request==null?RunJournal.start(1,1,0,0,false,false,mask):RunJournal.renew(1,mask,request.side,request.foster,plan.realm.side(request.side).jobMask());
  report=RunReport.start(j,null,true);
 }
 boolean fresh(){return fresh&&running;}
 boolean realmRecovering;
 boolean realmCurrent(){return running&&a.active;}
 boolean requestRealmRecovery(RealmFlow f,long now){realmRecovering=true;return true;}
 Runnable beforeInput;
 boolean input(int i,BooleanSupplier allowed,int... points){
  if(beforeInput!=null)beforeInput.run();
  if(!allowed.getAsBoolean())return false;
  if(points.length>2){vertical=points[3]-points[1];horizontal=points[2]-points[0];}
  inputs.add(i+":"+(points.length==2?v.frame.hit(points[0],points[1]):"swipe"));
  return true;
 }
 boolean observed(int i,RunReport.Fact fact){report=report.observe(i,fact);return true;}
 void stop(String message){running=false;a.note(message);realm.announce(false);}
 void realmFinished(long now){finished=true;running=false;if(realmRecovering)realm.announce(true);}
}
