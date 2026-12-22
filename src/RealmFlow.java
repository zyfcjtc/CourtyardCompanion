package dev.y700.duallab;

import android.graphics.Point;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Recognition worker only. Confirm the courtyard before changing accounts or leaving the visit. */
final class RealmFlow implements AutoCloseable {
 private enum Step { NAMES, NAVIGATE, CARD, HARVEST, REOPEN_CARD, ACTIVATE, NURSERY, FRIENDS, VISIT, RETRY, VERIFY, GROW, UNLOADING, FILLING, RETURN, RECOVER }
 private final Tasks t;
 private final Main a;
 private final RealmVision view;
 private final RealmDue renewal;
 private RealmDue fixedDue;
 private final int mask;
 private final int[] jobs;
 private final String[] roles=new String[2];
 private final RealmEngine.Proof proof=new RealmEngine.Proof();
 private static final class Recheck {
  final int side;
  final LiveNames.Identity expected;
  final long started;
  long first;
  NameGlyph sample;
  Recheck(int i,LiveNames.Identity id,long now){side=i;expected=id;started=now;}
  String account(){return side==0?"本体":"分身";}
 }
 private volatile Recheck recheck;
 private final LiveNames.Identity[] verifiedRole=new LiveNames.Identity[2];
 private final NameGlyph[] verifiedPlate=new NameGlyph[2];
 private final Map<String,Integer> amounts=new HashMap<>();
 private final HashSet<String> full=new HashSet<>();
 private RealmEngine.Commit commit;
 private volatile Step step=Step.NAMES;
 private volatile int side;
 private volatile long after;
 private int seen,index,inputs,emptyFrames;
 private long since;
 private boolean foster,fallback,grow,tabSent;
 private Search search;
 private enum Filter { READY, OPENING, APPLYING }
 private Filter filter;
 private int stockKind;
 private String candidateId;
 private int changed,priorEmpty,priorMax,replacing;
 private RealmOptions.Side options;
 private RealmOptions.Rule rule;
 private RealmVision.Card chosen;
 private int selectedAmount;
 private String rewardIcon;
 private boolean entryReward,growthChecked;
 private String lastSelection,lastInput,previousRoster;
 private int repeats,rosterSwipes;

 RealmFlow(Tasks owner,int dailyMask,RealmDue request,long now)throws Exception{
  t=owner;a=t.a;mask=dailyMask;renewal=request;
  if(request!=null&&(mask!=t.config.dailyMask()||!request.authorizes(t.config)))throw new IllegalArgumentException();
  jobs=new RealmEngine(t.config.realm.checked(mask),request==null?-1:request.side,request!=null&&request.foster).jobs;
  if(jobs.length==0)throw new IllegalArgumentException();
  RealmVision loaded;
  try{loaded=new RealmVision(a.getAssets());}
  catch(java.io.IOException|RuntimeException unavailable){loaded=null;}
  view=loaded;
  if(t.pair==null)a.names.start(mask);
  since=now;
 }
 @Override public void close(){
  Recheck pending=recheck;
  if(pending!=null)a.names.discard(pending.side,pending.expected);
  if(view!=null)view.close();
 }
 boolean needs(int i,long now){
  Recheck pending=recheck;
  if(pending!=null)return i==pending.side;
  return now>=after&&(step==Step.NAMES?(mask&(1<<i))!=0&&(seen&(1<<i))==0:side==i);
 }
 boolean renewalIdentifying(){return renewal!=null&&step==Step.NAMES;}
 String progress(){
  Recheck pending=recheck;
  if(pending!=null)return pending.account()+" · 正在复核庭院昵称";
  if(step==Step.RECOVER)return "结界异常 · 正在核对庭院";
  if(step==Step.NAMES)return "正在核对庭院昵称";
  String label=side==0?"本体":"分身";
  switch(step){
   case CARD:case ACTIVATE:return label+" · 核对结界卡";
   case HARVEST:return label+" · 领取到期结界卡收益";
   case REOPEN_CARD:return label+" · 复查结界卡位";
   case NURSERY:return label+" · 检查我的寄养";
   case FRIENDS:return label+" · 查找可寄养的好友";
   case VISIT:return label+" · 核对好友与寄养式神";
   case GROW:case UNLOADING:case FILLING:return label+" · 核对自家育成";
   case RETRY:return label+" · 查找其他好友";
   case VERIFY:return label+" · 等待"+(foster?"寄养":"结界卡")+"倒计时";
   case RETURN:
    int next=nextHere();
    if(next>=0)return label+(next/2==1?" · 准备检查寄养":" · 准备检查自家育成");
    return label+" · 返回庭院";
   default:return label+" · 进入结界";
  }
 }
 // A failed visit may only navigate home. Normal jobs are never re-entered,
 // even when the failed action's receipt was missing.
 private int failedSide=-1,homeMask,exitMask;
 private RunReport.Fact failure;
 private String reason;
 // Presentation only. Keep the current foster receipt through RETURN and RECOVER.
 private String fosterReturn,fosterReminder;
 private boolean reported,announced;
 private long firstHome;
 private static final int TREE=1, STOCK=2, LIST=4, ROSTER=8, GUEST=16;
 int failureSide(){
  if(failedSide>=0)return failedSide;
  if(renewal!=null)return renewal.side;
  if(step!=Step.NAMES)return side;
  Recheck pending=recheck;
  if(pending!=null)return pending.side;
  int missing=mask&~seen;
  return missing==2?1:missing==1?0:jobs[0]%2;
 }
 RunReport.Fact failureFact(){
  if(failure!=null)return failure;
  if(step==Step.NAMES)return RunReport.Fact.REALM_FAILED;
  return grow?RunReport.Fact.GROW_FAILED:foster?RunReport.Fact.FOSTER_FAILED:RunReport.Fact.CARD_FAILED;
 }
 private String job(){
  switch(failureFact()){
   case CARD_FAILED:return "挂卡";
   case FOSTER_FAILED:return fosterReturn==null?"寄养":fosterReturn+"，返回庭院";
   case GROW_FAILED:return growthChecked?"育成检查后返回庭院":"育成";
   default:return "结界检查";
  }
 }
 void announce(boolean continued){
  if(announced)return;
  announced=true;
  String why=reason==null?"未能确认结界进度":reason;
  int account=failureSide();
  if(fosterReturn!=null){
   if(grow)why+="。"+(account==0?"本体":"分身")+fosterReturn;
   if(fosterReminder!=null)why+="。"+fosterReminder;
   if(account==0)for(int i=index+1;i<jobs.length;i++)
    if(jobs[i]==3){why+="。分身寄养尚未检查";break;}
  }
  boolean delivered=RealmReminders.failure(a,account,job(),why,continued);
  a.note((account==0?"本体":"分身")+job()+"异常 · "+why+
    (continued?" · 已回庭院，跳过剩余结界任务，继续日常":" · 未继续，请核对游戏画面")+
    (delivered?"":" · 本次异常通知未送出"));
 }
 boolean recovered(){return step==Step.RECOVER&&homeMask==mask&&reported;}
 void recognitionFailed(long now){
  if(t.realm!=this||t.phase!=Tasks.REALM)return;
  if(recheck!=null){fatal(recheckReason(recheck));return;}
  if(step==Step.RECOVER){t.stop("返回庭院时识别异常，已停止");return;}
  recover("结界画面识别异常",now);
 }
 private void fatal(String why){
  if(t.realm!=this)return;
  reason=why;t.stop(why);
 }
 private void recover(String why,long now){
  if(t.realm!=this||t.phase!=Tasks.REALM)return;
  reason=why;
  if(renewal!=null||step==Step.RECOVER||!t.requestRealmRecovery(this,now)){
   t.stop(why);return;
  }
  failedSide=failureSide();failure=failureFact();
  side=failedSide;step=Step.RECOVER;proof.clear();after=now+250;
  if(!t.observed(failedSide,failure))return;
  a.note((side==0?"本体":"分身")+job()+"异常 · "+why+" · 正在尝试返回庭院");
 }
 private boolean stableSession(){
  if(!t.realmCurrent()||t.pair!=null&&!t.pair.current())return false;
  for(int i=0;i<2;i++)if(roles[i]!=null&&!roles[i].equals(a.names.label(i)))return false;
  return true;
 }
 private boolean canExit(){
  return recheck==null&&t.realm==this&&t.realmRecovering&&step==Step.RECOVER&&side==failedSide&&
    seen==mask&&t.fresh()&&stableSession();
 }
 private void exitOnce(int action,Point point,long now)throws Exception{
  if(point==null||(exitMask&action)!=0||point.x<0||point.x>=1280||point.y<0||point.y>=720){
   proof.clear();return;
  }
  if(!proof.same("exit"+action,point.x,point.y,now))return;
  if(t.input(side,this::canExit,point.x,point.y)){
   exitMask|=action;after=now+1000;
  }
 }
 private void returnSafely(long now)throws Exception{
  if(!stableSession()){fatal("账号或游戏实例已变化");return;}
  if(view!=null){
   view.load(t.v.frame,a.names.reader());
   if(!t.fresh()||dialog()||view.has("UI_REWARD")||view.has("U_CIRCLE_ALTERNATE")||view.menu()){
    proof.clear();return;
   }
  }
  if(t.v.recoveryYard()){
   if(!verifyYard(side,now)||!t.fresh()){proof.clear();return;}
   String role=a.names.label(side);
   if(role==null||role.isEmpty()||!stableSession()||role.equals(roles[1-side])){
    fatal("庭院角色与本次任务不一致");return;
   }
   roles[side]=role;
   if(!proof.same("yard"+side,0,0,now))return;
   // After dual login, require recent yard evidence from both displays.
   if(homeMask!=0&&now-firstHome>5000)homeMask=0;
   if(homeMask==0)firstHome=now;
   homeMask|=1<<side;
   if(homeMask!=mask){side=1-side;return;}
   if(!reported){
    if(!t.observed(failedSide,RunReport.Fact.REALM_RESUMED))return;
    reported=true;
   }
   if(t.fresh()&&stableSession())t.realmFinished(now);
   return;
  }
  // A passive second account, an unidentified account and a screen after a
  // tree tap must never receive any more navigation input.
  if(!canExit()||(exitMask&TREE)!=0||view==null){proof.clear();return;}
  boolean card=view.has("A_CHECK_CARD")&&view.has("UI_BACK_RED");
  if(t.v.navigationBlocked(card)){proof.clear();return;}
  if(card){exitOnce(STOCK,view.find("UI_BACK_RED"),now);return;}
  if(list()){
   Point dismiss=view.friendTab()>=0&&view.has("U_ENTER_REALM")?new Point(96,186):null;
   exitOnce(LIST,dismiss,now);return;
  }
  if(nursery()){
   boolean known=own()||foster&&chosen!=null&&chosen.name.equals(view.friendName());
   exitOnce(ROSTER,known?view.find("UI_BACK_BLUE"):null,now);return;
  }
  if(room()&&foster&&chosen!=null&&chosen.name.equals(view.friendName())){
   exitOnce(GUEST,view.find("UI_BACK_YELLOW"),now);return;
  }
  exitOnce(TREE,t.v.realmRecoveryTree(),now);
 }
 private void move(Step next,long now){
  step=next;proof.clear();lastInput=null;emptyFrames=0;since=now;t.advanced(now);
 }
 private void startJob(long now){
  fosterReturn=fosterReminder=null;
  if(index>=jobs.length){t.realmFinished(now);return;}
  beginJob(Step.NAVIGATE,now);
 }
 private void beginJob(Step first,long now){
  side=jobs[index]%2;foster=jobs[index]/2==1;grow=jobs[index]/2==2;
  options=t.config.realm.side(side);rule=foster?options.foster:options.card;
  if(!foster&&!grow){stockKind=rule.kind%2;filter=Filter.READY;}
  full.clear();inputs=0;fallback=false;chosen=null;rewardIcon=null;candidateId=null;fixedDue=null;
  selectedAmount=priorEmpty=priorMax=0;
  changed=replacing=rosterSwipes=0;previousRoster=null;resetSearch();
  commit=new RealmEngine.Commit();entryReward=growthChecked=false;
  move(first,now);a.note(progress());
 }
 private boolean identityCurrent(){
  if(t.pair!=null&&!t.pair.current())return false;
  for(int i=0;i<2;i++)if((mask&(1<<i))!=0&&(roles[i]==null||!roles[i].equals(a.names.label(i))))return false;
  return true;
 }
 private boolean valid(){
  return recheck==null&&t.realm==this&&!t.realmRecovering&&t.fresh()&&t.realmCurrent()&&identityCurrent();
 }
 // Only the first scan may establish an identity. A transient effect on the
 // nameplate must not erase the object also used by the active pairing.
 private boolean verifyYard(int i,long now)throws Exception{
  if(roles[i]==null&&t.pair==null)return a.names.observe(i,t.v,now);
  if(!yard())return false;
  LiveNames.Identity expected=a.names.identity(i);
  if(expected==null||!stableSession()){fatal("结界账号或设备状态已变化");return false;}
  NameGlyph current=NameGlyph.yard(t.v.frame);
  if(expected.glyph.sameYard(current)||expected==verifiedRole[i]&&verifiedPlate[i].sameYard(current))return true;
  proof.clear();
  recheck=new Recheck(i,expected,now);
  return false;
 }
 private String recheckReason(Recheck pending){
  boolean returning=step==Step.RETURN||step==Step.RECOVER;
  return (returning?"返回庭院时无法确认":"无法确认")+pending.account()+"昵称";
 }
 // While uncertain, even navigation and recovery are read-only. Resume the
 // same step on a later frame, with no tap evidence from before the mismatch.
 private void recheckYard(Recheck pending,long now)throws Exception{
  int i=pending.side;
  if(!stableSession()||pending.expected!=a.names.identity(i)||t.realmRecovering!=(step==Step.RECOVER)){
   fatal("结界账号或设备状态已变化");return;
  }
  if(now-pending.started>=6000){fatal(recheckReason(pending));return;}
  boolean second=pending.first!=0&&now>pending.first&&now-pending.first<=1650;
  pending.first=0;
  if(!t.v.recoveryYard())return;
  if(view!=null){
   view.load(t.v.frame,a.names.reader());
   if(dialog()||view.has("UI_REWARD")||view.has("U_CIRCLE_ALTERNATE")||view.menu())return;
  }
  if(!t.fresh())return;
  NameGlyph current=a.names.reread(i,pending.expected,t.v,now,second);
  if(current==null||!t.fresh())return;
  if(!second){pending.first=now;pending.sample=current;return;}
  if(!pending.sample.sameYard(current))return;
  // Remember this appearance only for its original identity. Pairing keeps
  // the exact same object and all subsequent frames use the strict matcher.
  verifiedRole[i]=pending.expected;verifiedPlate[i]=current;recheck=null;
 }
 private void identify(int i,long now)throws Exception{
  if(!verifyYard(i,now)||!t.fresh())return;
  String name=a.names.label(i);
  if(name==null||name.isEmpty())return;
  if(renewal!=null&&i==renewal.side&&!renewal.matchesRole(name)){
   fatal("角色与到期提醒不一致，未执行结界任务");return;
  }
  if(renewal!=null&&i!=renewal.side&&!renewal.matchesPeer(name)){
   fatal("寄养对象与到期提醒不一致，未执行结界任务");return;
  }
  roles[i]=name;seen|=1<<i;
  if(seen!=mask)return;
  if(!identityCurrent()||mask==3&&roles[0].equals(roles[1])){
   fatal("结界账号无法区分或实例已变化");return;
  }
  startJob(now);
 }
 private boolean send(String key,Point p,long now,int... swipe)throws Exception{
  if(p==null||p.x<0||p.x>=1280||p.y<0||p.y>=720){proof.clear();return false;}
  if(!proof.same(step+"/"+key,p.x,p.y,now))return false;
  // An unchanged view may recover on one retry. Extra search budget is
  // for new pages and candidates, not repeated input on a stuck screen.
  if(key.equals(lastInput)&&repeats>=2){recover("结界页面没有响应",now);return false;}
  if(inputs>=180){recover("结界操作次数已达上限",now);return false;}
  try{
   if(!t.input(side,this::valid,swipe.length==0?new int[]{p.x,p.y}:swipe))return false;
  }catch(Exception uncertain){
   fatal("触控结果不确定，请核对游戏画面");return false;
  }
  repeats=key.equals(lastInput)?repeats+1:1;lastInput=key;
  inputs++;since=now;after=now+(swipe.length==0?900:1450);emptyFrames=0;
  t.advanced(now);return true;
 }
 private boolean list(){return view.has("UTILIZE_FRIEND_GROUP")||view.has("UTILIZE_ZONES_GROUP")||view.has("U_ENTER_REALM");}
 private boolean friend(){return view.has("U_ADD_1")||view.has("U_ADD_2");}
 private boolean nursery(){return view.has("RS_RECORDS_SHIKI")&&view.has("UI_BACK_BLUE")&&!list();}
 private boolean own()throws Exception{
  if(!nursery()||friend()||!view.ownNursery())return false;
  String title=view.friendName();
  return title.isEmpty()||title.equals(roles[side]);
 }
 private boolean room(){return view.has("SHI_CARD")&&view.has("SHI_GROWN");}
 private boolean guild(){return view.has("CHECK_GUILD")&&view.has("GUILD_REALM");}
 private boolean yard(){return t.v.atCourtyard()&&t.v.dailyYard();}
 private boolean dialog(){
  return view.has("UI_CONFIRM")||view.has("UI_CONFIRM_SAMLL")||view.has("U_CONFIRM_SMALL")||
    view.has("U_CONFIRM_ALTERNATE")||t.v.blockedBy("UI_CONFIRM");
 }
 void step(int i,long now)throws Exception{
  if(!needs(i,now)||t.realm!=this||!t.fresh())return;
  if(recheck!=null){recheckYard(recheck,now);return;}
  if(step==Step.RECOVER){returnSafely(now);return;}
  if(t.realmRecovering||now-since>45000){recover("结界页面超时",now);return;}
  if(view==null){recover("结界识别初始化失败",now);return;}
  if(step==Step.NAMES){identify(i,now);return;}
  if(!valid()){if(t.fresh())fatal("结界账号或设备状态已变化");return;}
  view.load(t.v.frame,a.names.reader());
  if(!t.fresh())return;
  if(t.v.blockedBy("I_ACCEPT","AD_CLOSE_RED","GEAR_PROMPT","UI_REWARD")||view.has("UI_REWARD")){
   proof.clear();return;
  }
  if(dialog()){
   if(step!=Step.VERIFY||!commit.mayConfirm()){proof.clear();return;}
   if(foster&&!chosen.name.equals(view.friendName())){proof.clear();return;}
   Point ok=view.confirm(foster,chosen.kind,foster?selectedAmount:chosen.amount,options.category,candidateId);
   if(ok==null){proof.clear();return;}
   if(send("确认"+signature(chosen),ok,now))commit.confirmed();
   return;
  }
  switch(step){
   case NAVIGATE:navigate(now);break;
   case CARD:card(now);break;
   case HARVEST:case REOPEN_CARD:harvest(now);break;
   case ACTIVATE:
    if(stockMenu()||!view.selected(chosen)){proof.clear();return;}
    if(commit.maySend()&&send("激活"+signature(chosen),view.find("A_ACTIVATE_YELLOW"),now)){
     commit.sent();move(Step.VERIFY,now);
    }
    break;
   case NURSERY:nursery(now);break;
   case GROW:case UNLOADING:case FILLING:training(now);break;
   case FRIENDS:friends(now);break;
   case VISIT:visit(now);break;
   case RETRY:leaveVisit(now,true);break;
   case VERIFY:
    if(!foster){
     if(view.has("A_CHECK_CARD")&&view.has("A_INVITE"))timed(now);else proof.clear();
    }else if(!commit.mayConfirm())leaveVisit(now,false);
    else proof.clear();
    break;
   case RETURN:back(now);break;
   default:break;
  }
 }
 private void navigate(long now)throws Exception{
  if(room()){
   if(!ownHall()){proof.clear();return;}
   if((foster||grow)&&collectEntryReward(now))return;
   if(send("进入结界功能",view.find(foster||grow?"SHI_GROWN":"SHI_CARD"),now))
    move(grow?Step.GROW:foster?Step.NURSERY:Step.CARD,now);
  }else if(guild()){
   if(send("进入结界",view.find("GUILD_REALM"),now))entryReward=true;
  }else if(yard()){
   if(!verifyYard(side,now)||!identityCurrent()){proof.clear();return;}
   Point guild=view.find("MAIN_GOTO_GUILD");
   if(guild!=null)send("进入阴阳寮",guild,now);
   else send("卷轴",t.v.dailyScroll(),now);
  }else proof.clear();
 }
 // Never infer ownership just from a missing guest title. Only a bright
 // arrow/tree pair in our hall permits a reward or an in-place transition.
 private boolean ownHall()throws Exception{
  return room()&&t.v.realmTree()!=null&&!view.has("A_CHECK_CARD")&&!list()&&!nursery()&&
    !view.has("U_CIRCLE_ALTERNATE")&&!view.menu()&&!t.v.navigationBlocked(false)&&view.friendName().isEmpty();
 }
 // A running card's chest stays on screen even after a successful claim.
 // One attempt per guild entry. Never retry or treat it as an expiry receipt.
 private boolean collectEntryReward(long now)throws Exception{
  if(!entryReward)return false;
  String marker=view.roomReward();
  if(marker==null)return false;
  if(send("领取结界收益"+marker,view.find(marker),now)){
   entryReward=false;
   after=now+2200;
   a.note((side==0?"本体":"分身")+" · 已点击结界收益图标");
  }
  return true;
 }
 private static String signature(RealmVision.Card c){return c.kind+"/"+c.stars+"/"+c.amount+"/"+c.name;}
 private void finish(long now,int seconds)throws Exception{
  finish(now,seconds,"未找到可用选项，已跳过");
 }
 private void finish(long now,int seconds,String skipped)throws Exception{
  boolean active=seconds>0,created=commit.mayReport(active);
  if(!valid())return;
  RunReport.Fact result=foster?
    (created?RunReport.Fact.FOSTER_SET:active?RunReport.Fact.FOSTER_ACTIVE:RunReport.Fact.FOSTER_SKIP):
    (created?RunReport.Fact.CARD_SET:active?RunReport.Fact.CARD_ACTIVE:RunReport.Fact.CARD_SKIP);
  if(!t.observed(side,result))return;
  if(active&&t.config.realm.remind(side)){
   boolean scheduled=RealmReminders.schedule(a,t.config,side,roles[side],roles[1-side],foster,seconds*1000L,
        created&&foster&&options.position!=0?candidateId:null);
   if(!scheduled&&!t.observed(side,RunReport.Fact.NOTIFY_FAILED))return;
   if(foster)fosterReminder=scheduled?"寄养提醒已登记":"寄养提醒设置失败";
  }else if(renewal==null||!foster||options.position==0){
   // A skipped fixed-slot check must not clear a separate foster reminder.
   RealmReminders.cancel(a,t.config.id,side,foster);
  }
  if(foster)fosterReturn=created?"已寄养":active?"寄养中":"已跳过寄养";
  // Card jobs first establish an active countdown. Expired cards have their
  // own settlement proof, and a newly activated card has no accrued rewards.
  entryReward=entryReward&&!foster&&active&&!created&&rewardIcon==null;
  move(Step.RETURN,now);
  a.note((side==0?"本体":"分身")+(foster?"寄养":"结界卡")+
    (created?"已生效":active?"正在生效，已保留":skipped));
 }
 private void timed(long now)throws Exception{
  int seconds=view.timer(foster);
  if(proof.timer(foster,seconds,now))finish(now,seconds);
 }
 // Only a matching, in-room card reward is actionable. Never substitute an
 // experience box, a different card, or the Demount button.
 private void harvest(long now)throws Exception{
  if(now-since>10000){
   recover(step==Step.HARVEST?"未确认到期卡收益图标":"领取结果未确认，不再重复领取",now);return;
  }
  if(!room()||view.has("A_CHECK_CARD")||!view.friendName().isEmpty()){proof.clear();return;}
  Point reward=view.find(rewardIcon);
  if(step==Step.HARVEST){
   if(send("领取到期收益"+rewardIcon,reward,now))move(Step.REOPEN_CARD,now);
  }else if(reward!=null)proof.clear();
  else if(send("复查结界卡",view.find("SHI_CARD"),now))move(Step.CARD,now);
 }
 private void card(long now)throws Exception{
  if(!view.has("A_CHECK_CARD")){proof.clear();return;}
  if(view.has("A_INVITE")){
   if(view.timer(false)>0){timed(now);return;}
   if(now-since>10000){
    recover(rewardIcon==null?"结界卡剩余时间未确认":"领取后卡位未清空，不再重复领取",now);return;
   }
   RealmVision.Card old=rewardIcon==null?view.expiredCard():null;
   if(old==null||stockMenu()){proof.clear();return;}
   // Only use tiers with a dedicated, pinned reward template.
   if(old.stars==5){recover("缺少五星到期收益图标，未领取",now);return;}
   if(send("到期卡"+signature(old),view.find("UI_BACK_RED"),now)){
    rewardIcon=old.kind==RealmOptions.TAIKO?"A_HARVEST_KAIKO_"+old.stars:
      old.stars==4?"A_HARVEST_FISH4":"A_HARVEST_FISH_"+old.stars;
    move(Step.HARVEST,now);
   }
   return;
  }
  // A card selected before we arrived belongs to the user. Never demount or activate it.
  boolean empty=view.has("A_EMPTY"),grey=view.has("A_ACTIVATE_GRAY"),yellow=view.has("A_ACTIVATE_YELLOW");
  if(yellow&&!grey&&!empty){
   if(proof.same("保留原卡",0,0,now))finish(now,0,"已保留手动选中的卡，未激活");
   return;
  }
  // Missing or contradictory markers can be a partial frame of an active card.
  if(!empty||!grey||yellow||view.has("A_DEMOUNT")){
   proof.clear();
   if(now-since>8000)recover("结界卡槽状态无法确认，未操作",now);
   return;
  }
  if(!filtered(now)){
   if(now-since>8000)recover("结界卡筛选未能确认",now);
   return;
  }
  List<RealmVision.Card> cards=view.cards(false);
  RealmVision.Card best=null;int score=-1;
  for(RealmVision.Card c:cards){
   // The title can change before the old rows disappear.
   if(c.kind!=stockKind){
    proof.clear();
    if(now-since>8000)recover("结界卡列表与筛选不一致",now);
    return;
   }
   int n=RealmEngine.score(rule,c.kind,c.stars,c.amount);
   if(n>score){score=n;best=c;}
  }
  if(best==null){
   String page=view.listId(false);
   search.observe(page);
   // On a descending list, a verified top row below the limit rules out all later rows.
   RealmVision.Card first=cards.isEmpty()?null:cards.get(0);
   boolean below=first!=null&&first.y<=265&&first.amount>0&&first.stars<rule.stars&&view.descendingStock();
   if(below||first==null&&page==null&&view.zeroStock()){
    stockEnd(now,below?"星级不足"+signature(first)+page:"库存为零");return;
   }
   page(page,now);return;
  }
  if(send("选卡"+signature(best),new Point(best.x,best.y),now)){
   chosen=best;move(Step.ACTIVATE,now);
  }
 }
 private boolean stockMenu(){
  return view.has("A_CARD_ALL")||view.has("A_CARD_KAIKO")||view.has("A_CARD_FISH");
 }
 private boolean filtered(long now)throws Exception{
  String wanted=stockKind==RealmOptions.TAIKO?"太鼓":"斗鱼";
  if(stockMenu()){
   // A partial or lingering menu can cover the old stock. Never tap through it.
   if(filter==Filter.APPLYING||!view.has("A_CARD_ALL")||!view.has("A_CARD_KAIKO")||!view.has("A_CARD_FISH")){
    proof.clear();return false;
   }
   Point row=view.find(stockKind==RealmOptions.TAIKO?"A_CARD_KAIKO":"A_CARD_FISH");
   if(send("筛选"+wanted,row,now)){filter=Filter.APPLYING;resetSearch();}
   return false;
  }
  String label=view.stockFilter();
  if(filter==Filter.OPENING||label.isEmpty()){proof.clear();return false;}
  if(wanted.equals(label)){
   if(filter==Filter.APPLYING&&!proof.same("已筛选"+wanted,0,0,now))return false;
   filter=Filter.READY;return true;
  }
  if(filter==Filter.APPLYING){proof.clear();return false;}
  if(send("展开卡种"+label+"/"+wanted,new Point(438,125),now))filter=Filter.OPENING;
  return false;
 }
 private void stockEnd(long now,String evidence)throws Exception{
  if(!proof.same("无合适库存"+stockKind+"/"+evidence,0,0,now))return;
  if(rule.kind==stockKind){ // Only the original preferred kind permits a switch.
   stockKind=1-stockKind;resetSearch();emptyFrames=0;
  }else finish(now,0);
 }
 private void nursery(long now)throws Exception{
  if(!own()){proof.clear();return;}
  Point plus=view.find("UTILIZE_ADD");
  if(plus==null){timed(now);return;}
  if(view.timer(true)>0){proof.clear();return;}
  if(renewal!=null&&options.position!=0){
   fixedDue=RealmReminders.fixedDue(a,renewal);
   if(fixedDue==null){
    if(proof.same("缺少指定格记录",plus.x,plus.y,now))finish(now,0,"无法核对上次指定格的式神，已跳过");
    return;
   }
  }
  if(send("我的寄养",plus,now))move(Step.FRIENDS,now);
 }
 // Keep the winning row's identity and yield, never its old screen coordinates.
 // Two stationary swipes delimit an end. A guard limit is not evidence of an end.
 private static final class Search {
  String winner,previous;
  int amount,best=-1,swipes,stays;
  boolean returning,pending;
  void consider(String id,int value,int score,boolean all){
   if(score>best&&(all||winner==null)){
    winner=id;best=score;amount=value;
   }
  }
  void observe(String page){
   if(page==null||!page.equals(previous))stays=0;
   else if(pending)stays++;
   pending=false;
  }
 }
 private void resetSearch(){
  search=new Search();tabSent=false;lastSelection=null;amounts.clear();
 }
 private boolean peerOnly(){return options.target!=RealmOptions.FRIENDS&&!fallback;}
 private void skip(long now)throws Exception{
  if(foster&&options.target==RealmOptions.PEER_FIRST&&!fallback){
   if(send("重新从好友首行查找",new Point(96,186),now)){
    fallback=true;resetSearch();move(Step.NURSERY,now);
   }
  }else if(proof.same("无合适选项",0,0,now))finish(now,0);
 }
 private void page(String page,long now)throws Exception{
  if(page==null){
   proof.clear();
   if(++emptyFrames>=4)finish(now,0);
   return;
  }
  if(search.swipes>=64){
   if(proof.same("达到翻页上限",0,0,now))finish(now,0);
   return;
  }
  if(search.stays>=2){
   if(!foster){stockEnd(now,page);return;}
   if(search.returning||search.winner==null){skip(now);return;}
   if(proof.same("已到底"+page,0,0,now)){
    search.returning=true;search.stays=0;
   }
   return;
  }
  int x=foster?433:382,from=search.returning?255:530,to=search.returning?530:255;
  if(send("翻页"+search.swipes+"/"+page,new Point(x,from),now,x,from,x,to,430)){
   search.previous=page;search.pending=true;search.swipes++;
   lastSelection=null;amounts.clear();
  }
 }
 private boolean allowed(RealmVision.Card c){
  return !full.contains(c.name)&&RealmEngine.eligible(rule,c.kind,c.stars)&&
    RealmEngine.accepts(options.target,roles[side],roles[1-side],c.name,fallback);
 }
 private void select(RealmVision.Card c,long now)throws Exception{
  String id=signature(c);
  if(id.equals(lastSelection)){
   if(++emptyFrames>=4)recover("好友详情无法核对，未寄养",now);
   return;
  }
  if(send("查看"+id,new Point(c.x,c.y),now))lastSelection=id;
 }
 private void friends(long now)throws Exception{
  int tab=view.friendTab();
  if(tab<0||!view.has("U_ENTER_REALM")){proof.clear();return;}
  boolean cross=!peerOnly()&&options.cross;
  if(tab!=(cross?1:0)){
   if(tabSent||search.swipes>0||lastSelection!=null||!amounts.isEmpty()){
    proof.clear();return;
   }
   if(send("切换好友范围"+cross,view.friendTabTarget(cross),now))tabSent=true;
   return;
  }
  String page=view.listId(true);search.observe(page);
  boolean all=!peerOnly()&&options.scanAll;
  List<RealmVision.Card> cards=view.cards(true);
  RealmVision.Card best=null;int score=-1;
  for(RealmVision.Card c:cards){
   if(!allowed(c))continue;
   String id=signature(c);
   if(search.returning&&!id.equals(search.winner))continue;
   for(RealmVision.Card other:cards)if(other!=c&&other.name.equals(c.name)){recover("好友昵称有重名，未寄养",now);return;}
   if(search.returning){best=c;break;}
   if(!amounts.containsKey(id)){
    if(!view.selected(c)){select(c,now);return;}
    int amount=view.friendAmount(c.kind);
    if(amount<=0){proof.clear();return;}
    if(!proof.same("详情"+id+"/"+amount,c.x,c.y,now))return;
    amounts.put(id,amount);lastSelection=null;emptyFrames=0;return;
   }
   int n=RealmEngine.score(rule,c.kind,c.stars,amounts.get(id));
   if(n>score){best=c;score=n;}
  }
  if(best==null){page(page,now);return;}
  if(!search.returning&&!peerOnly()&&(all||best.kind!=rule.kind%2)){
   String id=signature(best);
   search.consider(id,amounts.get(id),score,all);
   page(page,now);return;
  }
  if(!view.selected(best)){select(best,now);return;}
  selectedAmount=search.returning?search.amount:amounts.get(signature(best));
  if(selectedAmount!=view.friendAmount(best.kind)){recover("好友结界卡已变化，未寄养",now);return;}
  String key=signature(best)+"/"+selectedAmount+"/"+best.y;
  if(send("进入"+key,view.find("U_ENTER_REALM"),now)){chosen=best;move(Step.VISIT,now);}
 }
 private boolean filtered(int category,long now)throws Exception{
  if(view.category(category))return true;
  String key=view.filterKey(category);
  Point choice=view.find(key);
  if(choice!=null)send("选择筛选"+key,choice,now);
  else send("展开筛选"+key,view.filter(),now);
  return false;
 }
 private void visit(long now)throws Exception{
  if(!nursery()){proof.clear();return;}
  String name=view.friendName();
  if(name.isEmpty()){proof.clear();return;}
  if(!chosen.name.equals(name)||!allowed(chosen)){recover("进入的好友与所选角色不一致，未寄养",now);return;}
  if(!friend()){
   if(!view.bothOccupied()){proof.clear();return;}
   if(!proof.same("已满"+name,0,0,now))return;
   if(options.target==RealmOptions.PEER||full.size()>=2){finish(now,0);return;}
   full.add(name);fallback=true;resetSearch();
   move(Step.RETRY,now);return;
  }
  if(!filtered(options.category,now))return;
  Point p=view.candidate(options.category,options.position);
  String id=view.candidateId(p);
  if(p==null||id==null){noCandidate(options.category,options.position,now);return;}
  if(fixedDue!=null&&!fixedDue.matchesPortrait(id)){
   if(proof.same("指定格已变化"+id,p.x,p.y,now))finish(now,0,"指定格的式神与上次不符，已跳过");
   return;
  }
  emptyFrames=0;
  if(commit.maySend()&&send("寄养"+signature(chosen)+"/"+selectedAmount+"/"+id,p,now)){
   candidateId=id;commit.sent();move(Step.VERIFY,now);
  }
 }
 private void noCandidate(int category,int position,long now)throws Exception{
  if(++emptyFrames<4){proof.clear();return;}
  String roster=position==0?view.rosterId(category):null;
  if(roster!=null&&!roster.equals(previousRoster)&&rosterSwipes<16){
   if(send("浏览式神"+roster,new Point(961,588),now,961,588,421,588,900)){
    previousRoster=roster;rosterSwipes++;
   }
   return;
  }
  if(grow)endTraining(now);else finish(now,0);
 }
 private void endTraining(long now){
  if(!valid())return;
  if(changed==0&&!t.observed(side,RunReport.Fact.GROW_SKIP))return;
  growthChecked=true;
  move(Step.RETURN,now);
 }
 private void training(long now)throws Exception{
  if(!own()){proof.clear();return;}
  int cat=options.growCategory;
  if(step==Step.GROW&&!filtered(cat,now))return;
  int empty=view.emptyMask(),max=view.fullLevelMask();
  if(empty<0||max<0||(empty&max)!=0||((empty|max)&~63)!=0||!view.category(cat)){
   proof.clear();return;
  }
  if(step==Step.FILLING){
   int filled=priorEmpty^empty;
   if(Integer.bitCount(filled)!=1||(filled&priorEmpty)==0||max!=priorMax||
      !view.placed(Integer.numberOfTrailingZeros(filled),cat,candidateId)){
    proof.clear();return;
   }
   if(!proof.same("核对新式神"+filled,0,0,now)||!valid())return;
   if(!t.observed(side,replacing==0?RunReport.Fact.GROW_FILLED:RunReport.Fact.GROW_REPLACED))return;
   changed|=filled;replacing=0;previousRoster=null;candidateId=null;
   move(Step.GROW,now);return;
  }
  if(step==Step.UNLOADING){
   // No second removal or blind fill. Only the intended slot may have become vacant.
   if(empty!=replacing||max!=(priorMax&~replacing)){proof.clear();return;}
   Point p=view.candidate(cat,0);
   String current=view.candidateId(p);
   if(p==null||!RealmVision.sameCandidate(cat,candidateId,current)){
    proof.clear();
    if(++emptyFrames>=5)recover("满级式神已卸下，候选有变化，请检查空位",now);
    return;
   }
   place(p,current,empty,max,now);return;
  }
  if((changed&(empty|max))!=0){recover("已处理的育成位置发生变化，请检查",now);return;}
  // A normal tap always uses the first free slot. Never vacate an additional
  // slot while one is still empty, especially in replacement-only mode.
  if(empty!=0?!options.fill:max==0||!options.replaceMax){
   if(proof.same("育成结束"+empty+"/"+max,0,0,now))endTraining(now);
   return;
  }
  Point p=view.candidate(cat,0);
  String id=view.candidateId(p);
  if(p==null||id==null){noCandidate(cat,0,now);return;}
  emptyFrames=0;
  if(empty!=0){place(p,id,empty,max,now);return;}
  int slot=Integer.numberOfTrailingZeros(max);
  if(send("卸满级"+max+"/"+id+"/"+p.x+"/"+p.y,view.maxTarget(slot),now)){
   candidateId=id;priorMax=max;replacing=1<<slot;move(Step.UNLOADING,now);
  }
 }
 private void place(Point p,String id,int empty,int max,long now)throws Exception{
  if(send("放入"+empty+"/"+max+"/"+id,p,now)){
   priorEmpty=empty;priorMax=max;candidateId=id;move(Step.FILLING,now);
  }
 }
 private void leaveVisit(long now,boolean retry)throws Exception{
  if(list())send("关闭好友列表",new Point(96,186),now);
  else if(nursery()){
   if(chosen.name.equals(view.friendName()))send("返回自己的育成",view.find("UI_BACK_BLUE"),now);
   else if(own()&&retry)move(Step.NURSERY,now);
   else if(own()&&!view.has("UTILIZE_ADD"))timed(now);
   else proof.clear();
  }else if(room()){
   // After returning from the visiting roster there are two nearly identical
   // halls. Verify the title before leaving the peer, then reopen our own roster.
   String title=view.friendName();
   if(chosen.name.equals(title))send("离开好友结界",view.find("UI_BACK_YELLOW"),now);
   else if(title.isEmpty()&&t.v.realmTree()!=null)send("核对我的寄养",view.find("SHI_GROWN"),now);
   else proof.clear();
  }else proof.clear();
 }
 private int nextHere(){
  int at=index+1;
  return at<jobs.length&&jobs[at]%2==side?jobs[at]:-1;
 }
 private void back(long now)throws Exception{
  int next=nextHere();
  if(view.has("A_CHECK_CARD"))send("退出结界卡",view.find("UI_BACK_RED"),now);
  else if(list())send("关闭好友列表",new Point(96,186),now);
  else if(nursery()){
   if(foster&&next==4+side&&own()){
    if(view.menu()||view.has("U_CIRCLE_ALTERNATE")){proof.clear();return;}
    if(proof.same("自家育成"+side,0,0,now)&&valid()){index++;beginJob(Step.GROW,now);}
   }else send("退出育成",view.find("UI_BACK_BLUE"),now);
  }else if(room()){
   if(foster&&chosen!=null&&chosen.name.equals(view.friendName())){
    send("离开好友结界",view.find("UI_BACK_YELLOW"),now);return;
   }
   if(!ownHall()){proof.clear();return;}
   if(!foster&&!grow&&collectEntryReward(now))return;
   if(next>=0){
    if(send("进入自家式神育成",view.find("SHI_GROWN"),now)){
     index++;beginJob(next/2==1?Step.NURSERY:Step.GROW,now);
    }
   }else send("回庭院",t.v.realmTree(),now);
  }else if(guild())send("回庭院",t.v.realmTree(),now);
  else if(yard()&&verifyYard(side,now)&&identityCurrent()){
   if(proof.same("庭院"+roles[side],0,0,now)){index++;startJob(now);}
  }else proof.clear();
 }
}
