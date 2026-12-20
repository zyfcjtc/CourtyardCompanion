package dev.y700.duallab;
import android.graphics.*;
import android.os.*;
import android.util.Log;
import java.util.*;
import dev.y700.duallab.YardRecovery.Route;
import dev.y700.duallab.YardRecovery.Route.Step;

/** Manual review or a verified invitation hands off from preparation to combat. */
final class Preparation {
 final Tasks t; final Main a; final Battle plan;
 final RunPlan saved;
 volatile boolean automatic=true;
 final Bitmap[] squads=new Bitmap[2];
 final int[] groups={-1,-1},numbers=new int[2];
 final Rosters[] positionsBySide={new Rosters(),new Rosters()};
 final YardRecovery[] recovery={new YardRecovery(),new YardRecovery()};
 final Route[] routes={new Route(),new Route()};
 boolean gearConfirmed,contractConfirmed,checkGear,closeRequested,deployed;
 boolean solo(){return plan.kind==Battle.SOLO||plan.kind==Battle.BOTH;}
 final boolean[] geared=new boolean[2],wasCurrent=new boolean[2];
 int privacyFrames;
 int buildStep;

 final String[] rows={"",""};
 final String[] bound={"",""};
 String requestedPosition="";
 final int token;
 volatile int action,side;
 static final int NAV=1,READ=2,PICK=3,SWITCH=4,FRIENDS=5,MARK=6,GEAR=7,BUILD=8,PAIR=9,CLOSE=10,APPLY=11;
 int nextRead,nextPick,nextApply;
 final Bitmap[] matched=new Bitmap[2];
 final int[] centers=new int[2];
 // A transition fixes both the side and the target dungeon until the next reset.
 final TouchTargets.Confirmation confirmation=new TouchTargets.Confirmation();
 final boolean[] ready=new boolean[2];
 final boolean[] bonusOpen=new boolean[2],bonusPressed=new boolean[2],bonusReady=new boolean[2];
 volatile int enabling=-1;
 final long[] explorationSeen=new long[2];
 final int[] lastBonus={-1,-1};
 final int[] tries=new int[2],scrolls=new int[2];
 final long[] waitUntil=new long[2];
 Bitmap reference;
 int cx,cy;
 boolean requestedSwap;
 long earliest;
 Preparation(Tasks tasks,Battle p){
  t=tasks;a=t.a;plan=p;saved=t.config;token=t.generation;
 }
 boolean valid(){return t.prep==this&&t.generation==token&&t.running&&t.phase==Tasks.PREP&&a.active;}
 boolean accepts(int i){return valid()&&!t.manual&&plan.uses(i)&&(action==NAV?!ready[i]:action==PAIR?t.pair!=null&&t.pair.related(i):side==i);}
 boolean readyForFrame(int i,long now){return accepts(i)&&now>=earliest&&now>=waitUntil[i];}
 String gearSummary(){
  StringBuilder result=new StringBuilder();
  for(int i=0;i<2;i++)if(geared[i])
   result.append(Battle.SIDES[i]).append(wasCurrent[i]?"御魂已在用":"已换装").append("  ");
  return result.toString();
 }
 PrepDialogs hold(String msg,boolean dialog){
  if(!valid())return null;
  if(automatic){
   String changed=geared[0]&&geared[1]?"双号":geared[0]?Battle.SIDES[0]:geared[1]?Battle.SIDES[1]:"";
   t.stop(msg+(changed.isEmpty()?"":" · "+changed+"已核对装备")+" · 自动流程已停止");return null;
  }
  int version=t.pauseSnapshot(this,msg);
  if(version<0)return null;
  PrepDialogs review=new PrepDialogs(this,version);
  if(dialog)a.ui.post(review::menu);
  return review;
 }
 void run(int task,int slot){
  if(!valid()||!t.manual)return;
  transition(task,slot);
 }
 void transition(int task,int slot){
  synchronized(t){
   if(!valid()||!automatic&&!t.manual)return;
   applyTransition(task,slot);
  }
 }
 private void applyTransition(int task,int slot){
  confirmation.reset();side=slot;action=task;privacyFrames=0;Arrays.fill(tries,0);Arrays.fill(scrolls,0);Arrays.fill(ready,false);
  earliest=SystemClock.elapsedRealtime()+250;
  t.deadline=earliest+(action==NAV?50000:action==BUILD?65000:action==PAIR?32000:12000);
  if(task==BUILD)buildStep=0;
  if(task==NAV)for(int i=0;i<2;i++){recovery[i].clear();routes[i].restart();}
  t.generationFrame++;t.manual=false;
  String who=Battle.SIDES[slot]+" · ";
  if(task==CLOSE)closeRequested=false;
  a.note(task==NAV?"正在识别副本与层数":task==BUILD?"正在创建队伍":task==PAIR?"正在核对本次庭院昵称":
   who+(task==READ?"核对可见预设":task==PICK?"正在核对选中队伍":task==APPLY?"换装前复核队伍":
   task==CLOSE?(geared[slot]?(wasCurrent[slot]?"已确认全队正在使用预设御魂":"已识别换装成功，正在关闭预设"):"已确认选队，正在关闭预设"):"正在核对当前画面"));
 }
 void menu(){new PrepDialogs(this,t.generationFrame).menu();}
 void handle(int i,long now)throws Exception{
  if(!readyForFrame(i,now))return;
  Vision v=t.v;String who=Battle.SIDES[i];
  if(action==PAIR){t.pair.process(i,now);return;}
  if(v.has("DISABLE_7DAYS_DIFF_SOUL")){hold(who+" · 出现御魂不一致提示，请手动核对",false);return;}
  if(action==CLOSE){
   if(v.has("GEAR_PROMPT","UI_CONFIRM")){hold(who+" · 请核对换装弹窗",false);return;}
   if(closeRequested){
    if(solo()&&v.has("SC_APPLIED"))deployed=true;
    if(v.presetClosed(plan.level)&&(!solo()||deployed)){
     Log.i(Main.TAG,"prep side="+i+" closed floor="+plan.level);
     continueAuto();
    }else if(++tries[i]>6)hold(who+" · 未确认已关闭预设并返回目标层",false);
    return;
   }
   // The success message briefly covers portraits on the first row.
   if(v.gearNotice()){waitUntil[i]=now+600;return;}
   if(!verifyRow(i,true))return;
   // Solo requires the five-person deploy action. Teams select their smaller formations later.
   Point button=solo()?v.tapPoint("SC_DEPLOY"):new Point(334,325);
   if(button==null||solo()&&v.has("SHORT")){hold(who+" · 单刷需选择完整五人队伍，未开战",false);return;}
   if(press(i,button.x,button.y)){closeRequested=true;deployed=false;tries[i]=0;waitUntil[i]=now+(solo()?200:1050);}
   return;
  }
  if(action==BUILD){createRoom(i,now,v);return;}
  if(action==GEAR){
   boolean dialog=v.gearDialog(plan.level),success=v.gearSuccess(plan.level,cy);
   boolean current=(!gearConfirmed||checkGear)&&v.alreadyEquipped(plan.level,cy);
   Log.i(Main.TAG,"prep side="+i+" gear dialog="+dialog+" confirmed="+gearConfirmed+
     " toast="+v.has("GEAR_SUCCESS")+" success="+success+" current="+current+" floor="+v.level());
   boolean contract=gearConfirmed&&!contractConfirmed&&v.contractPrompt(plan.level,cy);
   if(contract||!gearConfirmed&&dialog){
    Point confirm=v.tapPoint("UI_CONFIRM");
    if(confirm==null||!t.fresh()){confirmation.reset();return;}
    if(!confirmation.ready(now,contract?2:1,cy,confirm.x,confirm.y))return;
    if(press(i,confirm.x,confirm.y)){
     confirmation.reset();tries[i]=0;waitUntil[i]=now+230;
     if(contract)contractConfirmed=true;
     else{gearConfirmed=true;a.note(who+" · 已确认换装弹窗，等待游戏成功提示");}
    }
    return;
   }
   confirmation.reset();
   // Contract replacement alone does not confirm the gear. Check the same
   // selected row again after the notification fades. Never confirm twice.
   if(gearConfirmed&&!checkGear&&!success&&v.has("SC_REPLACED")&&v.picker()&&v.targetLevel(plan.level)==plan.level
       &&v.onlyPreset(cy,v.presetRows())&&!v.has("UI_CONFIRM","SC_CONTRACT")){
    checkGear=true;waitUntil[i]=now+1700;tries[i]=0;return;
   }
   if(checkGear&&!current&&!success&&tries[i]==0&&!v.gearNotice()&&!v.has("UI_CONFIRM")){
    if(!verifyRow(i,true))return;
    Point btn=v.rowButton(cy);
    if(press(i,btn.x,btn.y)){tries[i]=1;waitUntil[i]=now+300;}
    return;
   }
   if(current&&checkGear){success=true;current=false;}
   if(gearConfirmed&&success||current){
    if(!t.observed(i,current?RunReport.Fact.GEAR_CURRENT:RunReport.Fact.GEAR_CHANGED))return;
    geared[i]=true;wasCurrent[i]=current;rows[i]=current?(v.has("SPIRIT_SUCCESS")?"（御魂已在用，契灵替换成功）":"（全队正在使用预设御魂）"):"（换装成功）";
    if(automatic){transition(CLOSE,i);return;}
    hold(who+rows[i]+" · 组队阵容将在准备阶段套用",true);return;
   }
   if(++tries[i]>10)hold(who+(gearConfirmed?" · 未确认换装成功，请核对实际装备":" · 未确认换装结果，请核对装备"),false);
   return;
  }
  if(action==NAV){navigate(i,now,v);return;}
  if(action==READ){
   if(v.gearNotice())return;
   if(!v.picker()||v.targetLevel(plan.level)!=plan.level||v.has("GEAR_PROMPT","UI_CONFIRM")){hold(who+" · 请先在目标层打开「队伍预设」，再选择阵容",false);return;}
   if(solo()&&v.has("SHORT")&&!automatic){hold(who+" · 单刷需选择完整五人队伍",false);return;}
   if(!automatic&&!v.presetTop()){hold(who+" · 请将分组列表滑回顶部，露出默认分组",false);return;}
   if(automatic&&!positionsBySide[i].ready(this,i,now,saved.tab[i],saved.number[i]))return;
   ArrayList<Integer> positions=v.presetRows();
   if(automatic){
    groups[i]=saved.tab[i]-1;numbers[i]=saved.number[i];
    centers[i]=positionsBySide[i].center();
    matched[i]=v.snapshot(552,centers[i]-11,240,74);continueAuto();return;
   }
   if(v.group(false)<0||v.group(false)>=RunPlan.MAX_TAB){hold(who+" · 请选中前六个分组之一",false);return;}
   for(int k=0;k<positions.size();k++)if(!v.presetNumber(positions.get(k),k+1)){
    hold(who+" · 请将队伍列表滑回顶部，露出完整的队伍编号",false);return;
   }
   int group=v.group(false);
   ArrayList<Bitmap> cards=snapshots(positions);
   if(cards.isEmpty()){hold(who+" · 没有完整的预设行，请滚动到卡片完整显示后重试",false);return;}
   PrepDialogs review=hold(who+" · 请选择要使用的队伍",false);
   if(review==null)return;
   a.ui.post(()->review.cards(i,cards,positions,group));
   return;
  }
  if(action==FRIENDS){
   if(!v.has("INVITE_ENSURE","LOAD_FRIEND")){hold(who+" · 请先创建队伍，点加号打开邀请列表，再选人",false);return;}
   Bitmap list=v.snapshot(330,160,623,375);
   PrepDialogs review=hold("核对昵称后点选，邀请由你在游戏内发送",false);
   if(review==null)return;
   a.ui.post(()->review.friends(list));return;
  }
  if(action==MARK){
   if(!v.has("INVITE_ENSURE","LOAD_FRIEND")||!v.same(reference,cx,cy)){hold("好友列表已变化，请重新选人",false);return;}
   if(!press(i,cx+61,cy+17))return;
   hold("请在游戏内核对勾选的好友，再点「邀请」。入队后回到副本备战",false);return;
  }
  if(!verifyRow(i,action!=PICK))return;
  if(action==PICK){
   if(!v.picked(cy)&&!press(i,707,cy+36))return;
   action=SWITCH;tries[i]=0;waitUntil[i]=now+750;return;
  }
  if(action==SWITCH){
   if(!t.fresh()||!t.observed(i,RunReport.Fact.TEAM_SELECTED)||!t.fresh())return;
   geared[i]=wasCurrent[i]=false;
   squads[i]=reference;bound[i]=requestedPosition.isEmpty()?"":" · "+requestedPosition;
   rows[i]="（已选卡片）";
   if(automatic){continueAuto();return;}
  }
  if(solo()&&v.has("SHORT")){hold(who+" · 单刷需五人预设，未换装或开战",false);return;}
  if(requestedSwap){
   Point btn=v.rowButton(cy);if(!press(i,btn.x,btn.y))return;
   action=GEAR;gearConfirmed=contractConfirmed=checkGear=false;tries[i]=0;rows[i]="（已请求换装）";
   a.note(who+" · 已确认队伍，等待换装结果");waitUntil[i]=now+300;return;
  }
  hold(who+" · 已记住队伍，组队时将在战斗准备页核对并出战",true);
 }
 ArrayList<Bitmap> snapshots(List<Integer> positions){
  ArrayList<Bitmap> cards=new ArrayList<>();
  for(int y:positions)cards.add(t.v.snapshot(552,y-11,240,74));
  return cards;
 }
 boolean verifyRow(int i,boolean requireSelection){
  Vision v=t.v;String who=Battle.SIDES[i];
  String stage=action==APPLY?"apply":action==CLOSE?"close":action==PICK?"pick":"verify";
  if(!v.picker()||v.targetLevel(plan.level)!=plan.level||v.has("GEAR_PROMPT","UI_CONFIRM")||v.gearNotice()){
   Log.i(Main.TAG,"prep side="+i+" stage="+stage+" floor="+v.level()+" picker="+v.picker()+
    " prompt="+v.has("GEAR_PROMPT","UI_CONFIRM")+" toast="+v.has("GEAR_SUCCESS"));
   hold(who+" · 目标层或预设面板已变化，请重新核对",false);return false;
  }
  ArrayList<Integer> positions=v.presetRows();
  boolean match=positions.contains(cy)&&v.rowButton(cy)!=null;
  if(match){
   if(!v.presetTop()||v.group(false)!=groups[i]||!Rosters.verified(v,cy,numbers[i])){
    hold(who+" · 分组或队伍编号已变化，未继续换装",false);return false;
   }
   match=v.same(reference,552,cy-11);
  }
  boolean selected=v.onlyPreset(cy,positions);
  Log.i(Main.TAG,"prep side="+i+" stage="+stage+" rows="+positions+" target="+cy+
      " match="+match+" selected="+selected+" swap="+requestedSwap);
  if(!match){hold(who+" · 预设内容或位置变化，请重新选队",false);return false;}
  if(requireSelection&&!selected){
   if(++tries[i]>=3)hold(who+" · 未确认唯一选中框，请手动核对队伍",false);
   return false;
  }
  return true;
 }
 boolean slide(int i,int x,int from,int to,int duration)throws Exception{
  return t.input(i,()->accepts(i),x,from,x,to,duration);
 }
 boolean press(int i,int x,int y)throws Exception{
  return t.input(i,()->accepts(i),x,y);
 }
 void createRoom(int i,long now,Vision v)throws Exception{
  if(i!=plan.leader||solo())return;
  if(v.has("INVITE_ENSURE","LOAD_FRIEND")){
   if(t.pair!=null&&buildStep==5){transition(PAIR,i);return;}
   hold("请点副本备战 → 从游戏邀请列表选人",false);return;}
  if(buildStep==0){
   if(!v.presetClosed(plan.level)){
    hold("请先核对队长副本、层数和换装弹窗",false);return;
   }
   Point team=v.find(v.has("TEAM_BTN")?"TEAM_BTN":"FORM_TEAM");
   if(team!=null&&press(i,team.x,team.y))buildStep++;
  }else if(buildStep==1){
   Point p=v.find("ROOM_DIALOG");if(p==null)return;
   if(press(i,p.x,p.y))buildStep++;
  }else if(buildStep==2){
   if(!v.createPanel())return;
   if(v.has("PRIVATE")&&v.blueChecked())buildStep++;
   else if(press(i,765,509))buildStep++;
  }else if(buildStep==3){
   // A scrolling announcement can temporarily obscure just the dialog title.
   if(!v.createPanel()){
    privacyFrames=0;waitUntil[i]=now+550;a.note("正在等待创建队伍界面完整显示，不会重复点选");return;
   }
   if(!v.has("PRIVATE")||!v.blueChecked()){
    hold("无法确认房间为仅邀请，请手动检查并建房",false);return;
   }
   if(++privacyFrames<2)return;
   Point create=v.tapPoint("ROOM_CREATE");
   if(create!=null&&press(i,create.x,create.y)){buildStep++;t.deadline=now+18000;}
  }else if(buildStep==4&&v.has("COOP")&&v.has("ADD_1")&&v.has("ADD_2")){
   if(!v.privateRoom()){if(++tries[i]>4)hold("无法核实不公开房间，未邀请",false);return;}
   Log.i(Main.TAG,"room created private=true");
   if(t.pair!=null&&!(plan.level==Battle.SOUL11?v.soul11Room():v.scrollRoom(plan.level,a.names.reader()))){
    if(++tries[i]>4)hold("无法核实副本或层数，未邀请",false);
    return;
   }
   if(press(i,644,251))buildStep++;
  }
  waitUntil[i]=now+1250;
 }
 void continueAuto(){
  if(!automatic||!valid()||t.manual||t.frameId!=t.generationFrame)return;
  // Check all requested cards before selecting either one. Verify both selections
  // before the first equipment transfer, then re-check the active side before each tap.
  while(nextRead<2){
   int i=nextRead++;
   if(!saved.numbered(i))continue;
   transition(READ,i);return;
  }
  while(nextPick<2){
   int i=nextPick++;
   if(!saved.numbered(i))continue;
   reference=matched[i];cy=centers[i];requestedPosition="第 "+saved.tab[i]+" 组 · 第 "+saved.number[i]+" 队";requestedSwap=saved.swap[i];
   transition(PICK,i);return;
  }
  while(nextApply<2){
   int i=nextApply++;
   if(!saved.numbered(i))continue;
   reference=squads[i];cy=centers[i];requestedSwap=saved.swap[i];
   transition(requestedSwap?APPLY:CLOSE,i);return;
  }
  for(int i=0;i<2;i++){
   if(saved.numbered(i)&&(squads[i]==null||saved.swap[i]&&!geared[i])){
    hold(Battle.SIDES[i]+" · 备战结果不完整，未建房",false);return;
   }
  }
  if(solo()){t.arm();return;}
  if(!plan.autoTeam()){
   synchronized(t){
    if(!valid()||t.manual||t.frameId!=t.generationFrame)return;
    automatic=false;
    if(a.visible)hold("已按方案备战，请核对后手动确认开战",true);
    else t.pausePrep("已按方案备战，返回前台后请核对开战条件");
   }
   return;
  }
  transition(BUILD,plan.leader);
 }
 // Only a daily run that also includes this participant's battle may enable the timer.
 void checkBonus(int i,long now,Vision v)throws Exception{
  if(!bonusOpen[i]){
   Point open=v.yardBonus();
   // The fixed courtyard controls can identify a page without a usable exploration
   // target. Check both participants before spending either account's timed bonus.
   if(open==null||!v.has("LANTERN")){
    explorationSeen[i]=0;
    if(++tries[i]>15)hold(Battle.SIDES[i]+(open==null?" · 未找到庭院加成入口":" · 未找到探索灯笼，请调整庭院视角"),false);
    return;
   }
   explorationSeen[i]=now;
   int peer=1-i;
   if(plan.uses(peer)&&!bonusOpen[peer]&&(explorationSeen[peer]==0||now-explorationSeen[peer]>2000))return;
   if(press(i,open.x,open.y)){
    bonusOpen[i]=true;waitUntil[i]=now+1000;
    tries[i]=0;
    Log.i(Main.TAG,"prep side="+i+" check bonus");
   }
   return;
  }
  if(++tries[i]>15){hold(Battle.SIDES[i]+" · 未确认御魂计时加成，请检查加成面板",false);return;}
  int state=v.soulBonusState();
  if(state<0||lastBonus[i]!=state){lastBonus[i]=state;return;}
  if(state==1){
   if(press(i,1100,420)){
    bonusReady[i]=true;tries[i]=0;waitUntil[i]=now+1100;
    Log.i(Main.TAG,"prep side="+i+" bonus gold enabledByRun="+bonusPressed[i]);
   }
  }else if(!bonusPressed[i]&&(!plan.uses(1-i)||bonusOpen[1-i])){
   Point enable=v.soulBonusEnable();
   if(enable!=null){
    // Publish before entering Binder. An exception may mean the tap arrived.
    enabling=i;
    if(press(i,enable.x,enable.y)){
     bonusPressed[i]=true;waitUntil[i]=now+1100;lastBonus[i]=-1;
    }
    enabling=-1;
   }
  }
 }
 void navigate(int i,long now,Vision v)throws Exception{
  YardRecovery back=recovery[i];
  if(back.expired(now)){hold(Battle.SIDES[i]+" · 未确认回到庭院，导航已停止",false);return;}
  if(v.gearNotice()||v.navigationBlocked()||!t.fresh()||SystemClock.elapsedRealtime()>=t.deadline){
   interruptRoute(i);return;
  }
  if(back.waiting()){
   if(!back.arrived(now,v.recoveryYard()))return;
   tries[i]=scrolls[i]=0;routes[i].restart();
   a.note(Battle.SIDES[i]+" · 已回庭院，重新进入"+Battle.shortTitle(plan.level));
  }
  if(t.mode==0&&plan.orochi()&&!bonusReady[i]){checkBonus(i,now,v);return;}
  if(++tries[i]>19){hold(Battle.SIDES[i]+" · 未能进入"+Battle.shortTitle(plan.level)+"，请检查画面",false);return;}
  boolean current=automatic&&!saved.numbered(i);
  if(!plan.orochi()){navigateScroll(i,now,v,current);return;}
  if(current&&v.picker()){
   if(v.level()>0)navigateTap(i,now,Step.CLOSE,null,new Point(334,325),1200);
   else interruptRoute(i);
   return;
  }
  if(v.picker()||current&&v.presetClosed(plan.level)){
   interruptRoute(i);
   int floor=v.level();
   if(routes[i].waitForFloor(floor))return;
   if(floor!=plan.level){hold("预设页层数不符，请关闭面板再重新选层",false);return;}
   Log.i(Main.TAG,"prep side="+i+" floor="+floor+" picker="+v.picker()+" preset="+!current);
   ready[i]=true;
   for(int n=0;n<2;n++)if(plan.uses(n)&&!ready[n])return;
   if(automatic){continueAuto();return;}
   hold("请逐号选择预设，或回到游戏手动调整分组",true);return;
  }
  Battle.DungeonSpec spec=Battle.spec(Battle.OROCHI);
  if(v.dungeon()){
   if(v.level()==plan.level){
    if(current){interruptRoute(i);return;}
    navigateTap(i,now,Step.PRESET,spec.headerKey,null,2050);
   }else{
    String key=Battle.entryKey(plan.level);
    if(v.find(key)!=null)navigateTap(i,now,Step.FLOOR,key,null,2050);
    else{
     interruptRoute(i);
     if(scrolls[i]>=3){hold(Battle.SIDES[i]+" · 层数未出现，停止滑动",false);return;}
     if(slide(i,164,621,108,350)){scrolls[i]++;waitUntil[i]=now+1300;}
    }
   }
  }else if(v.has(spec.menuKey))navigateTap(i,now,Step.BOSS,spec.menuKey,null,2050);
  else if(v.has("EXPLORATION_GOTO_SOUL_ZONE",spec.mapKey))
   navigateTap(i,now,Step.MAP,v.has(spec.mapKey)?spec.mapKey:"EXPLORATION_GOTO_SOUL_ZONE",null,2050);
  else if(v.recoveryYard())navigateTap(i,now,Step.EXPLORE,"LANTERN",null,2050);
  else recoverRoute(i,now);
 }
 private void interruptRoute(int i){
  recovery[i].clear();routes[i].interrupt();
 }
 private void recoverRoute(int i,long now)throws Exception{
  routes[i].interrupt();
  YardRecovery back=recovery[i];
  if(!back.available()||tries[i]<3)return;
  Point tree=t.v.recoveryTree();
  if(back.observe(now,tree!=null&&t.fresh())&&SystemClock.elapsedRealtime()<t.deadline&&press(i,tree.x,tree.y)){
   back.tapped(now);waitUntil[i]=now+1300;
   Log.i(Main.TAG,"prep side="+i+" 点树回庭院");
   a.note(Battle.SIDES[i]+" · 无法定位副本，点树回庭院");
  }
 }
 private void navigateTap(int i,long now,Step step,String key,Point fixed,int wait)throws Exception{
  Point center=key==null?fixed:t.v.find(key);
  if(center==null||center.y<=0||!t.fresh()){interruptRoute(i);return;}
  Route route=routes[i];
  Route.Decision decision=route.next(step,center.x,center.y,now);
  if(decision==Route.Decision.STUCK){recoverRoute(i,now);return;}
  recovery[i].clear();
  if(decision==Route.Decision.WAIT)return;
  Point p=key==null?fixed:t.target(key);
  if(p!=null&&SystemClock.elapsedRealtime()<t.deadline&&press(i,p.x,p.y)){
   route.sent(step,center.x,center.y,SystemClock.elapsedRealtime());
   waitUntil[i]=now+wait;
   if(decision==Route.Decision.RETRY)a.note(Battle.SIDES[i]+" · 副本导航已重试 1/1");
  }
 }
 void navigateScroll(int i,long now,Vision v,boolean current)throws Exception{
  Battle.DungeonSpec spec=Battle.spec(Battle.dungeon(plan.level));
  if(v.has(spec.headerKey)&&!v.has(spec.menuKey)){
   if(!v.scrollBoss(plan.level)){recoverRoute(i,now);return;}
   if(v.picker()){
    if(current||v.scrollLevel(plan.level)!=plan.level){
     navigateTap(i,now,Step.CLOSE,null,new Point(334,325),1650);
    }else{
     interruptRoute(i);ready[i]=true;
     for(int n=0;n<2;n++)if(plan.uses(n)&&!ready[n])return;
     if(automatic)continueAuto();else hold("请核对预设队伍",true);
     return;
    }
   }else if(v.scrollFire(plan.level)!=null){
    if(v.scrollLevel(plan.level)==plan.level){
     if(current){
      ready[i]=true;
      for(int n=0;n<2;n++)if(plan.uses(n)&&!ready[n])return;
      continueAuto();return;
     }
     navigateTap(i,now,Step.PRESET,v.has("SC_PRESET")?"SC_PRESET":"BATTLE_LIST",null,1650);
    }else{
     int y=ScrollFloor.row(v,plan.level);
     if(y>0)navigateTap(i,now,Step.FLOOR,null,new Point(156,y),1650);
     else if(spec.id==Battle.EVO&&scrolls[i]<3){
      interruptRoute(i);
      boolean later=Battle.floor(plan.level)>spec.floorCount/2;
      if(slide(i,156,later?600:135,later?135:600,370)){scrolls[i]++;waitUntil[i]=now+1100;}
     }else recoverRoute(i,now);
    }
   }else interruptRoute(i);
  }else if(v.has(spec.menuKey)&&v.recoveryTree()!=null){
   // The two four-column menus have separate titles and distinct destinations.
   navigateTap(i,now,Step.BOSS,null,new Point(200+Battle.target(plan.level)*309,270),1650);
  }else if(v.has("EXPLORATION_GOTO_SOUL_ZONE","SOUL_MAP")&&v.recoveryTree()!=null&&v.has(spec.mapKey)){
   navigateTap(i,now,Step.MAP,spec.mapKey,null,1650);
  }else if(v.recoveryYard())navigateTap(i,now,Step.EXPLORE,"LANTERN",null,1650);
  else recoverRoute(i,now);
 }
 void select(int i,Bitmap pic,int y,int group,int number,boolean swap){
  groups[i]=group;numbers[i]=number;reference=pic;cy=y;requestedPosition="";requestedSwap=swap;
  run(PICK,i);
 }
 void mark(Bitmap pic,int x,int y){
  cx=x;cy=y;reference=pic;run(MARK,plan.leader);
 }
}
