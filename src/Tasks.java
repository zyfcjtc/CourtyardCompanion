package dev.y700.duallab;
import android.graphics.Point;
import android.os.*;
import android.util.Log;
import java.nio.ByteBuffer;

final class Tasks {
 final Main a;
 Vision v;
 volatile boolean running,manual;
 volatile int generation;
 volatile int total,round,results,mode;
 volatile BattleLimit timer=new BattleLimit(0);
 volatile boolean timedOut,automaticPrep;
 IBinder battleService;int battleQueue;
 final int[] battleScreens=new int[2];
 volatile long beganAt;
 volatile RunSteps steps;
 boolean mayRenew(){return timer.mayRenew(round,total,SystemClock.elapsedRealtime());}
 boolean mayStart(){return timer.mayStart(round,total,SystemClock.elapsedRealtime());}
 // Only an active, automatic pair can shorten a run. Never carry this request
 // into the next run. Publish immediately, even if the frame thread is blocked
 // reserving a challenge. Any challenge already in flight must still settle.
 boolean canWrap(BattleLimit expected){
  Pairing session=pair;
  return running&&!manual&&expected!=null&&expected==timer&&expected.started()&&
   session!=null&&session.autoTeam()&&!expected.closed(SystemClock.elapsedRealtime())&&
   (phase==FIGHT&&round+1<total||phase==ROOM&&round>0&&round<total);
 }
 void requestWrap(BattleLimit expected){
  if(!canWrap(expected))return;
  int serial=generation;
  if(expected.requestWrap(SystemClock.elapsedRealtime())&&running&&serial==generation&&timer==expected)
   a.note("不再发送新挑战，已发出的战斗结算后收尾");
 }
 private volatile int hanaSides,dailyMask;
 boolean wantHana(){DailyFinish end=finish;return end!=null&&end.hana&&hanaSides!=dailyMask;}
 boolean hanaPending(){DailyFinish end=finish;return end!=null&&hanaSides==dailyMask&&!end.hanaComplete();}
 boolean bonusPending(){DailyFinish end=finish;return end!=null&&end.bonusPending();}
 volatile long deadline;
 private long stageCap;
 // Only confirmed progress can extend a phase. The independent battle limit never moves.
 void stage(long now,int initial,int maximum){
  stageCap=now+maximum;deadline=now+initial;
 }
 void advanced(long now){
  long end=deadline;
  if(fresh()&&now<end&&end<stageCap)deadline=Math.min(stageCap,end+5000);
 }
 volatile int generationFrame;
 volatile Battle plan;
 RunPlan config;
 volatile Pairing pair;
 volatile Preparation prep;
 Battle.Gate gate;
 int frameToken,frameId;
 long sampled;
 static final int PREP=5,FINISH=6,HANA=7,SHUTDOWN=8,IDENTIFY=9,REALM=10;
 volatile RealmFlow realm;
 volatile boolean realmRecovering;
 private final int[] realmUsers=new int[2];
 private RealmDue renewal;
 private boolean renewedHome;
 private volatile DailyFinish finish;
 private volatile RunHistory history;
 private String finalSummary;
 long endedAt;
 boolean fresh(){return frameToken==generation&&frameId==generationFrame&&running&&!manual&&a.active&&SystemClock.elapsedRealtime()-sampled<1300;}
 // Recheck ordinary taps and swipes once the bridge holds its dispatch lock.
 // Do not apply the battle limit here: settlement and wrap-up must still run.
 boolean input(int i,java.util.function.BooleanSupplier allowed,int... points)throws Exception{
  if(!fresh()||!allowed.getAsBoolean())return false;
  int n=points.length,screen=battleScreens[i];
  if(n!=2&&n!=5)throw new IllegalArgumentException();
  int[] args=java.util.Arrays.copyOf(points,n+4);
  long expiry=sampled+1300;
  args[n]=screen;args[n+1]=(int)SystemClock.elapsedRealtime();
  args[n+2]=(int)(expiry>>>32);args[n+3]=(int)expiry;
  String result=a.checked(()->a.bot==this&&fresh()&&allowed.getAsBoolean()&&a.bridge==battleService&&
    a.queue==battleQueue&&a.slots[i].id==screen,n==2?3:5,i,args);
  if("stale".equals(result))return false;
  if(!"sent".equals(result))throw new java.io.IOException("未确认触控结果，请检查画面");
  return true;
 }
 boolean controls(int i){
  if(i<0||i>=2)return false;
  if(phase==DAILY||phase==REALM||phase==HANA||phase==SHUTDOWN)return (dailyMask&(1<<i))!=0;
  return plan!=null&&plan.uses(i);
 }
 private boolean yardsVerified(){return renewal!=null?renewedHome:lanes[0].verified()&&(dailyMask==1||lanes[1].verified());}
 String summary="";
 final Lane[] lanes={new Lane(0),new Lane(1)};
 static final int DAILY=1,ROOM=2,FIGHT=3;
 volatile int phase;
 volatile boolean allowMember;
 boolean manualMember(int i){return running&&allowMember&&plan!=null&&i!=plan.leader&&plan.kind==Battle.LOCAL;}

 Tasks(Main main){a=main;}
 void launch(PlanManager.Approval reviewed){
  if(!reviewed.consume(this))return;
  steps=reviewed.steps;dailyMask=reviewed.dailyMask;
  RunPlan p=config=reviewed.plan;
  renewal=reviewed.renewal;renewedHome=false;
  if(renewal!=null){
   if(!renewal.authorizes(p)||dailyMask!=p.dailyMask())return;
   plan=null;pair=null;begin(1,1,false,true,0);return;
  }
  if(p==null||p.dailyOnly()){plan=null;pair=null;begin(1,1,reviewed.hana,reviewed.closeGames,0);return;}
  plan=p.battle;pair=plan.autoTeam()?new Pairing(this,p):null;
  begin(p.daily?0:2,reviewed.rounds,reviewed.hana,reviewed.closeGames,reviewed.minutes);
 }
 private void begin(int selected,int runs,boolean hana,boolean close,int minutes){
  int token=++generation;
  final RunHistory run=new RunHistory(a,token,RunReport.start(
    renewal!=null?RunJournal.renew(System.currentTimeMillis(),dailyMask,renewal.side,renewal.foster,
        config.realm.side(renewal.side).jobMask()):
    RunJournal.start(System.currentTimeMillis(),selected,selected==1?0:plan.level,selected==1?0:runs,selected<2&&hana,selected<2&&close,dailyMask),
    selected==1?null:plan,steps!=null&&steps.login),System::nanoTime);
  history=run;
  int bonusMask=selected==0&&plan.orochi()?plan.mask:0;
  DailyRules rules=a.hot.rules();
  finish=selected<2&&(hana||close||selected==0)?new DailyFinish(hana,close,bonusMask,token,a.queue,a.bridge,
    a.slots[0].user,a.slots[0].id,a.slots[1].user,a.slots[1].id,dailyMask,rules):null;
  if(pair!=null)pair.begin(token);
  mode=selected;total=selected==1?0:runs;round=results=0;
  timer=new BattleLimit(minutes);beganAt=SystemClock.elapsedRealtime();
  battleService=a.bridge;battleQueue=a.queue;
  for(int i=0;i<2;i++){battleScreens[i]=a.slots[i].id;realmUsers[i]=a.slots[i].user;}
  timedOut=automaticPrep=false;hanaSides=0;
  manual=true;phase=0;running=true;
  a.work.execute(()->{
   try{
    if(token!=generation)return;
    if(!a.active){stop("画面已结束，未启动任务");return;}
    if(!run.start()){
     if(token==generation)stop("运行记录写入失败，未启动任务");
     return;
    }
    if(token!=generation)return;
    if(!a.active){stop("画面已结束，未启动任务");return;}
    v=a.frames.vision();
    if(token!=generation)return;
    if(!a.active){stop("画面已结束，未启动任务");return;}
    summary="";endedAt=0;
    for(Lane l:lanes)l.reset(rules);
    if(pair!=null){
     a.names.start(3);
     phase=IDENTIFY;generationFrame++;manual=false;
     a.note("核对两个庭院左上角的昵称");watchdog(token);return;
    }
    if(renewal!=null){
     startRealm(SystemClock.elapsedRealtime());watchdog(token);return;
    }
    if(selected==2){prepare();watchdog(token);return;}
    phase=DAILY;
    generationFrame++;manual=false;
    a.note("正在检查庭院");
    watchdog(token);
   }catch(Throwable t){if(token==generation)stop("识别库加载失败 "+t);Log.e(Main.TAG,"init",t);}
  });
 }
 void watchdog(int token){
  long start=SystemClock.elapsedRealtime();
  if(phase==DAILY)stage(start,100000,140000);
  else if(phase!=PREP&&phase!=REALM)deadline=start+30000;
  a.ui.postDelayed(new Runnable(){public void run(){
   if(checkDeadline(token))a.ui.postDelayed(this,1000);
  }},1000);
 }
 // Check timeout and act under the same lock as preparation, pause and arm.
 private synchronized boolean checkDeadline(int token){
  if(!running||generation!=token||phase==SHUTDOWN)return false;
  if(manual)return true;
  Pairing session=pair;
  long now=SystemClock.elapsedRealtime();
  if(session!=null&&(phase==PREP||phase==ROOM||phase==FIGHT)&&
     (session.banners[0].expired(now)||session.banners[1].expired(now))){
   stop("邀请持续遮挡，未接受 · "+progress());return false;
  }
  if(now<=deadline)return true;
  // The watchdog only retires the in-flight frame. All recovery gestures and
  // observations stay on the recognition worker, within one bounded window.
  if(phase==REALM&&!realmRecovering&&requestRealmRecovery(realm,now))return true;
  if(phase!=PREP)stop("超时，已停止 · "+progress());
  else if(prep==null||prep.automatic)stop("备战识别超时，请检查游戏画面");
  else pausePrep("备战已暂停，请检查游戏画面");
  return running;
 }
 String progress(){
  RealmFlow flow=realm;
  if(phase==REALM&&flow!=null)return flow.progress();
  if(phase==IDENTIFY)return "无法确认两个庭院的昵称，请从双号庭院开始";
  DailyFinish end=finish;
  if(phase==HANA){
   if(end!=null&&end.bonusPending())return "未确认御魂计时加成关闭，请检查加成开关";
   if(end!=null&&end.hana){
    for(int i=0;i<2;i++){
     if(end.awaitingMailPrompt(i))return lanes[i].who+" · 未识别到每日邮件领取提示，保留游戏";
     if(end.awaitingMailReward(i))return lanes[i].who+" · 每日邮件领取结果待核对，保留游戏";
    }
    return "花合战领奖或返回庭院待核对，保留游戏";
   }
   return (renewal!=null?renewal.title():"日常收尾")+"，尚未确认返回庭院";
  }
  if(phase==SHUTDOWN)return "正在关闭游戏";
  if(phase==FIGHT)return "第 "+(round+1)+" 轮"+(results>round?"等待返回副本":"等待战斗结算")+" · 已确认 "+results+" / "+total+" 轮";
  return phase==DAILY?lanes[0].daily.progress()+(dailyMask==3?" / "+lanes[1].daily.progress():""):"已确认 "+results+" / "+total+" 轮";
 }
 // A result can be known before the players return to their room. Only
 // Gate.takeCompleted advances round and unlocks the next start.
 void recordResult(){
  if(results>round||phase!=FIGHT||!fresh())return;
  for(Lane side:lanes)if(plan.uses(side.id)&&!side.evidence.settled())return;
  if(!checkpoint(RunJournal.Event.SETTLED,round+1))return;
  results=round+1;advanced(SystemClock.elapsedRealtime());
  Log.i(Main.TAG,"result round="+results+"/"+total);
  a.note(progress()+" · 正在处理战后画面");
 }
 boolean observed(int side,RunReport.Fact fact){
  RunHistory run=history;
  if(run==null||run.token!=frameToken||generation!=frameToken||!running)return false;
  if(!run.observe(side,fact)){
   if(frameToken==generation&&running)stop("账号结果写入失败，已停止。请核对游戏进度");
   return false;
  }
  return frameToken==generation&&running;
 }
 private boolean checkpoint(RunJournal.Event event,int n){
  RunHistory run=history;
  if(run==null||run.token!=frameToken||generation!=frameToken||!running)return false;
  if(!run.advance(event,n)){
   if(frameToken==generation&&running)stop("进度写入失败，已停止。请核对本轮结果");
   return false;
  }
  return frameToken==generation&&running;
 }
 void stop(String msg){end(msg,RunJournal.Status.FAILED);}
 void cancel(String msg){end(msg,RunJournal.Status.STOPPED);}
 void finishShutdown(String msg,int closedMask){
  boolean all=dailyMask!=0&&closedMask==dailyMask;
  RunJournal.Status result=hanaPending()
    ?(all?RunJournal.Status.PARTIAL_CLOSED:RunJournal.Status.PARTIAL_CLOSE_UNCLEAR)
    :(all?RunJournal.Status.CLOSED:RunJournal.Status.CLOSE_UNCLEAR);
  end(msg,result,closedMask);
 }
 private void complete(String msg){end(msg,RunJournal.Status.COMPLETE);}
 private void end(String msg,RunJournal.Status status){end(msg,status,0);}
 private synchronized void end(String msg,RunJournal.Status status,int closedMask){
  if(!running)return;
  if(status==RunJournal.Status.STOPPED||status==RunJournal.Status.FAILED)msg+=bonusLeftOn();
  int stopped=++generation;
  RunHistory run=history;
  RealmFlow visit=phase==REALM?realm:null;
  if(run!=null&&run.token==stopped-1){
   if(visit==null)run.finish(a,status,closedMask);
   else run.finish(a,status,closedMask,visit.failureSide(),visit.failureFact());
  }
  generationFrame++;running=false;allowMember=false;manual=false;finish=null;
  if(visit!=null){
   if(status==RunJournal.Status.FAILED)a.work.execute(()->visit.announce(false));
   else if(status==RunJournal.Status.COMPLETE&&visit.recovered())a.work.execute(()->visit.announce(true));
  }
  releaseRealm();
  a.taskEnded(msg,status);
  a.frames.releaseIfIdle();
 }
 // This run turned the soul timer bonus on and the wrap-up never confirmed it off.
 private String bonusLeftOn(){
  Preparation p=prep;DailyFinish end=finish;
  // prep survives a finished run until the next prepare(); only this run's counts.
  if(p==null||p.token!=generation)return "";
  int sending=p.enabling;
  for(int i=0;i<2;i++)if((sending==i||p.bonusPressed[i])&&(end==null||end.needsBonus(i)))
   return " · 御魂计时加成可能仍开启，请在游戏内手动关闭";
  return "";
 }
 // Enter preparation on the recognition worker. The UI never runs navigation.
 void prepare(){
  Preparation start;
  synchronized(this){
   if(!running||!a.active)return;
   automaticPrep=true;manual=true;
   start=prep=new Preparation(this,plan);
   phase=PREP;generationFrame++;
  }
  start.run(Preparation.NAV,plan.leader);
  if(prep==start)automaticPrep=false;
 }
 // Dialogs are snapshots. Validate again on the worker after queued frame work.
 synchronized int pauseSnapshot(Preparation from,String message){
  if(!running||phase!=PREP||manual||from!=prep||from==null||!from.valid()||from.automatic||
     generation!=frameToken||generationFrame!=frameId||!a.visible)return -1;
  pausePrep(message);
  return generationFrame;
 }
 synchronized void onHidden(){
  Preparation p=prep;
  if(running&&phase==PREP&&p!=null&&!p.automatic)pausePrep("手动备战已暂停，返回后请重新核对");
 }
 boolean liveDialog(Preparation from,int version){
  return running&&phase==PREP&&from!=null&&prep==from&&from.valid()&&!from.automatic&&
    manual&&generationFrame==version&&a.visible&&!a.disposed&&!a.closing&&a.active;
 }
 void submitPrep(Preparation from,int version,Runnable command){
  if(!liveDialog(from,version))return;
  a.work.execute(()->{
   synchronized(this){
    if(liveDialog(from,version))command.run();
   }
  });
 }
 synchronized void arm(){
  if(!running||phase!=PREP||prep==null||!prep.valid())return;
  if(!prep.automatic&&!a.visible){stop("手动备战需要在前台确认，已停止，未开战");return;}
  long now=SystemClock.elapsedRealtime();
  if(plan.kind==Battle.BOTH){
   if(mode!=2){stop("双号单刷需要独立执行，未开战");return;}
   gate=null;
   for(Lane l:lanes)l.resetSolo(now+300);
  }else{
   gate=new Battle.Gate(plan);gate.reset(now+300);
   for(Lane l:lanes){l.tries=0;l.after=pair==null?0:now+1400;l.stable=0;}
  }
  phase=ROOM;generationFrame++;deadline=SystemClock.elapsedRealtime()+30000;
  manual=false;a.note(plan.title()+" · 核对开战条件");
 }
 // Pause and cancellation invalidate outstanding frames immediately, even
 // while the worker is blocked in OCR. Resuming requires a new UI command.
 synchronized void pausePrep(String msg){
  if(!running||phase!=PREP||prep==null||prep.automatic)return;
  manual=true;generationFrame++;a.note(msg);
 }
 void confirm(){
  if(phase==PREP&&prep!=null&&!prep.automatic)prep.menu();
  else cancel("已结束");
 }
 synchronized void interrupt(){
  if(phase==PREP&&prep!=null&&!prep.automatic)pausePrep("备战已暂停，可手动调整");
  else cancel("已中断 · "+progress());
 }
 boolean needs(int i,long now){
  if(!running||manual||phase==SHUTDOWN||!controls(i)||a.slots[i].id<0)return false;
  if(phase==REALM){RealmFlow flow=realm;return flow!=null&&flow.needs(i,now);}
  if(phase==PREP){Preparation p=prep;return p!=null&&p.readyForFrame(i,now);}
  Lane lane=lanes[i];
  return now>=lane.after&&(phase!=DAILY||!lane.daily.done());
 }
 void accept(int side,ByteBuffer data,long now,int token,int version){
  try{
   frameToken=token;frameId=version;sampled=now;
   if(!fresh()||!needs(side,now))return;
   v.load(data);
   if(!fresh())return;
   if(phase==IDENTIFY){
    if(pair!=null&&pair.capture(side,now)&&fresh()){
     if(!observed(0,RunReport.Fact.NAMES)||!observed(1,RunReport.Fact.NAMES))return;
     if(mode==2){prepare();return;}
     stage(now,100000,140000);phase=DAILY;generationFrame++;a.note("已核对本次双号昵称，开始日常");
    }
    return;
   }
   if(phase==REALM){RealmFlow flow=realm;if(flow!=null)flow.step(side,now);return;}
   if(phase==PREP)prep.handle(side,now);
   else lanes[side].step(now);
  }catch(Throwable e){
   Log.e(Main.TAG,"task",e);
   if(token==generation&&phase==REALM&&realm!=null&&e instanceof Exception){
    RealmFlow flow=realm;
    if(flow!=null&&version==generationFrame)flow.recognitionFailed(now);
    return;
   }
   String reason=e.getMessage();
   if(token==generation)stop("识别异常，已停止 · "+(reason==null||reason.isEmpty()?e.getClass().getSimpleName():reason));
  }
 }
 Point target(String key){
  Point p=v.find(key);if(p==null)return null;
  Vision.Icon icon=v.icons.get(key);
  int[] pos=TouchTargets.inside(key,p.x,p.y,icon.rgb.cols(),icon.rgb.rows());
  return v.checkedTap(key,new Point(pos[0],pos[1]));
 }
 boolean current(DailyFinish end){
  return end!=null&&end==finish&&a.bot==this&&running&&!manual&&a.active&&!a.testing&&!a.opening
    &&a.canAutomate()&&!a.auto.busy()&&!a.login.busy()
    &&end.matches(generation,a.queue,a.bridge,a.slots[0].user,a.slots[0].id,a.slots[1].user,a.slots[1].id);
 }
 void yardFinished(long now){
  if(!yardsVerified()||!checkpoint(RunJournal.Event.YARD,0))return;
  if(!fresh()){stop("庭院事务已核对，画面已过期，未继续执行");return;}
  summary="本体"+lanes[0].daily.summary()+(dailyMask==3?" · 分身"+lanes[1].daily.summary():"")+"  ";
  if(config!=null&&config.realm.enabled()){startRealm(now);return;}
  afterRealm(now);
 }
 boolean realmCurrent(){
  if(!a.canAutomate()||phase!=REALM||!running||manual||a.bot!=this||!a.active||a.testing||a.opening||
     a.bridge!=battleService||a.queue!=battleQueue||a.auto.busy()||a.login.busy()||
     realmRecovering&&SystemClock.elapsedRealtime()>deadline)return false;
  for(int i=0;i<2;i++)if((dailyMask&(1<<i))!=0&&
     (a.slots[i].id!=battleScreens[i]||a.slots[i].user!=realmUsers[i]))return false;
  return true;
 }
 synchronized boolean requestRealmRecovery(RealmFlow flow,long now){
  if(!running||manual||phase!=REALM||flow==null||realm!=flow||renewal!=null)return false;
  if(!realmRecovering){
   stage(now,22000,22000);
   generationFrame++;
   realmRecovering=true;
  }
  return now<=deadline;
 }
 private void startRealm(long now){
  try{
   int token=generation;
   RealmFlow next=new RealmFlow(this,dailyMask,renewal,now);
   synchronized(this){
    if(!running||token!=generation){next.close();return;}
    realmRecovering=false;realm=next;stage(now,45000,900000);
    phase=REALM;generationFrame++;manual=false;
   }
   a.note(renewal!=null?renewal.title()+" · 核对角色":"结界管理 · 核对角色");
  }catch(Exception e){stop("结界识别初始化失败，未继续执行");}
 }
 private synchronized void releaseRealm(){
  RealmFlow old=realm;realm=null;
  if(old!=null)a.work.execute(old::close);
 }
 void realmFinished(long now){
  RealmFlow completed=realm;
  if(phase!=REALM||!fresh()||completed==null)return;
  boolean isolated=realmRecovering;
  if(isolated&&(!completed.recovered()||renewal!=null||!realmCurrent()||SystemClock.elapsedRealtime()>deadline)){
   stop("结界异常后未确认安全返回，已停止");return;
  }
  if(renewal!=null){
   RunHistory run=history;
   if(run==null||!run.renewalReady()){stop("结界任务结果不完整，请核对游戏画面");return;}
   if(!checkpoint(RunJournal.Event.YARD,0))return;
   renewedHome=true;
  }
  if(!fresh()){if(realm==completed)stop("结界已检查，画面已过期，未继续执行");return;}
  afterRealm(now);
  synchronized(this){
   if(realm==completed&&phase!=REALM)releaseRealm();
   if(isolated&&phase!=REALM)a.work.execute(()->completed.announce(true));
  }
 }
 private void afterRealm(long now){
  if(mode==1)completeDaily(renewal!=null?renewal.title()+"结束":"日常已完成 · "+summary.trim(),now);
  else prepare();
 }
 private void completeDaily(String message,long now){
  if(!fresh())return;
  DailyFinish end=finish;
  if(end==null){complete(message);return;}
  if(!current(end)||!yardsVerified()||
    !(mode==1||mode==0&&(round==total||timedOut||timer.wrapRequested())&&results==round)){
   stop("日常进度或实例待核对，未关闭游戏");return;
  }
  finalSummary=message;
  allowMember=false;generationFrame++;stage(now,65000,125000);
  for(Lane lane:lanes){lane.after=now+350;lane.taps=0;lane.repeated="";}
  phase=HANA;
  a.note(renewal!=null?renewal.title()+" · 正在确认已返回庭院":end.bonusPending()?"日常收尾 · 将关闭参战账号的御魂计时加成":
    end.hana?"日常收尾 · 正在检查每日红包和花合战":"日常收尾 · 正在确认已返回庭院");
 }
 private void finishAtYard(DailyFinish end){
  if(!fresh())return;
  if(!current(end)){stop("实例状态已变化，未关闭游戏");return;}
  boolean partial=!end.hanaComplete();
  if(partial&&(!end.closeGames||!end.hanaRead())){
   end("花合战未完成 · 已回庭院，保留游戏。请查看任务结果",RunJournal.Status.PARTIAL);
   return;
  }
  String message=(partial?"花合战未满 100 点，已记录进度":finalSummary)
    +(end.bonusMask!=0?" · 御魂计时加成已关闭":"")+(end.hana&&!partial?" · 花合战 100 点宝箱已开启":"")+" · 已回庭院";
  if(!end.closeGames){complete(message);return;}
  boolean verified=yardsVerified();
  if(!end.authorize(SystemClock.elapsedRealtime(),verified)){
   stop(message+" · "+(verified?"画面已过期":"日常奖励待核对")+"，未关闭游戏");return;
  }
  phase=SHUTDOWN;generationFrame++;
  a.note(partial?"已记录花合战进度，正在关闭游戏":renewal!=null?renewal.title()+"结束，正在关闭游戏":"日常已完成，正在关闭游戏");
  a.ui.post(()->a.finishGames(this,end,message));
 }
 class Lane{
  final int id;final String who;
  int stable,tries,formationTries,unlockTries;
  volatile long after;
  boolean deployed,invited;
  // Only this lane, this run. A deploy tap alone is not enough to reuse a team.
  boolean formationApplied;
  DailyLane daily;
  boolean verified(){return daily!=null&&daily.verified();}
  long exitRequested;
  boolean exitConfirmed;
  final Battle.RoundEvidence evidence=new Battle.RoundEvidence();
  String repeated="";
  int taps;
  int groupTried=-1,formationSlides,formationMisses,pendingFormation=-1;
  Lane(int i){id=i;who=id==0?"本体":"分身";}
  void reset(DailyRules rules){
   daily=mode==2?null:new DailyLane(Tasks.this,this,rules);
   tries=0;after=exitRequested=0;exitConfirmed=deployed=invited=formationApplied=false;
   evidence.reset();stable=0;repeated="";taps=0;unlockTries=0;
  }
  boolean renewTap(String key,Point p)throws Exception{
   if(!fresh()||!controls(id)||p==null||!(phase==ROOM?round>0&&mayStart():phase==FIGHT&&mayRenew()))return false;
   return inviteTap(key,p,timer.deadline());
  }
  boolean inviteTap(String key,Point p,long limit)throws Exception{
   if(!fresh()||!controls(id)||p==null)return false;
   long issued=SystemClock.elapsedRealtime();
   String sent=a.timed(Tasks.this,id,p.x,p.y,issued,limit,sampled+1300);
   if(!running||frameToken!=generation||"expired".equals(sent)||"wrapped".equals(sent))return false;
   // A first acceptance rejected before dispatch may be re-observed once.
   // Never replay an invitation, a renewal or a command with unknown delivery.
   if("stale".equals(sent)&&pair!=null&&id==pair.member&&pair.retryFirst(limit))return false;
   if(!"sent".equals(sent)){stop("邀请指令未确认，请核对当前队伍");return false;}
   Log.i(Main.TAG,who+" "+key);after=SystemClock.elapsedRealtime()+1000;
   return true;
  }
  boolean click(String key)throws Exception{
   Point p=target(key);if(p==null)return false;
   if(phase==FIGHT&&key.equals("YES_BUTTON"))return renewTap(key,p);
   return tap(key,p.x,p.y);
  }
  boolean tap(String key,int x,int y)throws Exception{
   if(!fresh()||!controls(id)||a.slots[id].id<0)return false;
   int next=key.equals(repeated)?taps+1:1;
   if(next>3){
    Log.i(Main.TAG,who+" 重复操作已停止 "+key);
    if(DailyLane.RECEIPT.equals(key))stop(who+" · 3 次未能关闭「领取成功」，任务已停止，请查看游戏预览");
    else stop(who+" · 同一操作未生效，请检查弹窗或验证 · "+progress());
    return false;
   }
   // A stale alternative action must not erase the previous target's retry budget.
   if(!input(id,()->controls(id),x,y))return false;
   repeated=key;taps=next;
   Log.i(Main.TAG,who+" "+key);
   after=SystemClock.elapsedRealtime()+1000;
   return true;
  }
  // Victory and reward animations can outlast three taps. Bound the entire
  // settlement (including alternating animations), not unrelated controls.
  long resultUntil,coveredAt;
  void dismissResult(long now,boolean win)throws Exception{
   if(resultUntil==0)resultUntil=now+12000;
   if(now>=resultUntil){stop(who+" · 战斗结算画面未退出，已停止");return;}
   taps=0;
   tap(win?"胜利":"结算",win?1033:660,win?526:623);
  }
  void step(long now)throws Exception{
   if(now<after)return;
   if(phase==DAILY)daily.step(now);
   else if(phase==HANA)wrapUp(now);
   else battle(now);
  }
  void wrapUp(long now)throws Exception{
   DailyFinish end=finish;
   if(!current(end)){if(fresh())stop("日常实例已变更，未关闭游戏");return;}
   DailyFinish.View seen=v.finishView(end,id);
   boolean clear=seen==DailyFinish.View.CLEAR;
   int points=clear?v.hanaProgress():-1;
   boolean opened=clear&&v.hanaChestOpen();
   if(!fresh()||SystemClock.elapsedRealtime()>=deadline)return;
   Point hit;
   switch(seen){
    case MAP:hit=v.recoveryTree();break;
    case SCROLL:hit=v.dailyScroll();break;
    case ENTRY:hit=v.hanaEntry();break;
    case REWARDS_TAB:hit=v.hanaTaskTab();break;
    case PACKET:hit=v.dailyPacket();break;
    default:hit=null;
   }
   DailyFinish.Action action=end.observe(id,seen,now,points,opened,hit==null?-1:hit.x,hit==null?-1:hit.y);
   String label;Point point;
   switch(action){
    case TREE:label="回庭院";point=hit;break;
    case OPEN:label="展开卷轴";point=hit;break;
    case SHOW_BONUS:label="检查御魂计时加成";point=v.yardBonus();break;
    case DISABLE_BONUS:label="关闭御魂计时加成";point=v.soulBonusToggle();break;
    case HIDE_BONUS:label="御魂计时加成已关闭，收起面板";point=new Point(1100,420);break;
    case OPEN_PACKET:label="打开每日红包";point=hit;break;
    case CONFIRM_MAIL:label="领取全部每日邮件奖励";point=v.tapPoint("MAX_CONFIRM");break;
    case DISMISS_MAIL:label="关闭每日邮件奖励";point=new Point(255,430);break;
    case ENTER:label="打开花合战";point=hit;break;
    case SELECT_TASK:label="切换花合战任务";point=hit;break;
    case CLAIM:label="花合战全部领取";point=v.hanaClaim();break;
    case DISMISS:label="关闭花合战奖励";point=new Point(255,430);break;
    case BACK:label="退出花合战";point=v.find("UI_BACK_YELLOW");break;
    case COMPLETE:if(checkpoint(RunJournal.Event.HOME,0))finishAtYard(end);return;
    default:return;
   }
   if(action==DailyFinish.Action.BACK){
    RunHistory run=history;
    if(run==null||run.token!=frameToken||generation!=frameToken||!running)return;
    if(!run.recordHana(id,end.rewardSeen(id),end.progress(id),end.chestOpened(id))){
     if(frameToken==generation&&running)stop("花合战进度写入失败，已保留游戏");
     return;
    }
    if(frameToken!=generation||!running)return;
    Log.i(Main.TAG,who+" 花合战 progress="+end.progress(id)+" opened="+end.chestOpened(id));
    if(!fresh()||!current(end)||SystemClock.elapsedRealtime()>=deadline){
     stop("已记录花合战，返回画面已过期，保留游戏");return;
    }
    hanaSides|=1<<id;
   }
   if(point==null||!tap(label,point.x,point.y)){
    if(frameToken!=generation||!running)return;
    if(action==DailyFinish.Action.BACK||fresh())stop("日常收尾未确认，已保留游戏");
    else end.refused(id,action);
    return;
   }
   if(action==DailyFinish.Action.HIDE_BONUS){
    if(!observed(id,RunReport.Fact.BONUS_OFF))return;
    if(!end.bonusPending()&&!checkpoint(RunJournal.Event.BONUS_OFF,0))return;
   }
   long sentAt=SystemClock.elapsedRealtime();
   if(end.sent(id,action,sentAt))a.note(who+" · "+label+"（重试 1/1）");
   else{advanced(sentAt);a.note(who+" · "+label);}
  }
  boolean isRoom(){return v.has("GI_EMOJI_1","GI_EMOJI_2","GI_SPEAK");}
  boolean canLeaveRoom(){
   if(!continuingTeam())return v.exitPrivateRoom(id!=plan.leader);
   // Either player may be alone after the other has left. The last slot
   // stays empty even if the game transfers leadership to the member.
   return v.has("ADD_2")&&!v.blockedBy("ROOM_LEAVE","AGAIN","GEAR_PROMPT","UI_REWARD","TREASURE","AD_CLOSE_RED");
  }
  void finishSession(long now,boolean in,boolean home)throws Exception{
   // This phase has no path back to FIRE. A default invitation may have put us
   // back in the room before the result on the other side was processed.
   boolean clear=home&&!in&&!v.has("COOP","I_ACCEPT","UI_CONFIRM","ROOM_LEAVE");
   if(exitRequested!=0&&!exitConfirmed&&now-exitRequested<5000){
    Point ok=v.leaveRoomConfirm();
    if(ok!=null)exitConfirmed=tap("确认退出组队面板",ok.x,ok.y);
   }else if(in&&exitRequested==0&&!v.blockedBy("UI_CONFIRM","I_ACCEPT")&&canLeaveRoom()&&
      (id==plan.leader?v.has("CAPTAIN")&&now-endedAt>1200:now-endedAt>3600)){
    Point back=v.find("UI_BACK_YELLOW");
    if(back!=null&&back.x<95&&back.y<95&&tap("结束默认续邀并离队",back.x,back.y))exitRequested=now;
   }
   stable=clear?stable+1:0;
   gate.observe(id,now,stable>=2,true);
   if(now-endedAt>3800&&gate.together(now)){Log.i(Main.TAG,"both left room");completeDaily(finished(),now);}
   else if(now-endedAt>12000)stop(finished()+" · 未确认离队，请检查房间倒计时");
  }
  String reason(){return timedOut?"达到时限":timer.wrapRequested()?"手动收尾":"";}
  String finished(){return summary+prep.gearSummary()+plan.title()+(reason().isEmpty()?"":" · "+reason())+" · 已确认 "+round+" / "+total+" 轮结算";}
  // Only enter after the last battle has evidence and every participant returned.
  void endRounds(long now,boolean reserved){
   if(!running||frameToken!=generation||round<1||round!=results)return;
   if(round<total){
    if(timer.wrapRequested()){
     if(!checkpoint(reserved?RunJournal.Event.WRAP_BEFORE_TAP:RunJournal.Event.WRAP_UP,round))return;
     Log.i(Main.TAG,"wrap returned="+round+" planned="+total);
    }else{
     if(!timer.expired(now)||!checkpoint(reserved?RunJournal.Event.LIMIT_BEFORE_TAP:RunJournal.Event.LIMIT,round))return;
     timedOut=true;
     Log.i(Main.TAG,"limit returned="+round+" planned="+total+" beforeTap="+reserved);
    }
   }
   allowMember=false;
   if(pair==null&&finish==null){complete(finished());return;}
   if(pair==null&&plan.kind!=Battle.LOCAL){completeDaily(finished(),now);return;}
   phase=FINISH;endedAt=now;deadline=now+15000;generationFrame++;gate.reset(now);
   for(Lane l:lanes)l.stable=0;
   a.note((reason().isEmpty()?"":reason()+" · ")+"已结算 "+round+" 轮，正在退出续邀房间");
  }
  boolean continuingTeam(){
   return round>0&&plan.autoTeam()&&pair!=null&&pair.automatic();
  }
  boolean canFire(long now,boolean ok,boolean vacant,int layer,boolean continuing){
   return continuing?continuingTeam()&&gate.challengeReady(id,now,ok,vacant):
     gate.canStart(id,now,ok,vacant,layer);
  }
  // Resolve the target first, then durably reserve this round before any input.
  // A storage stall must not turn an old team observation into a fresh start.
  boolean fire(String key,boolean ok,boolean vacant,int layer,boolean continuing)throws Exception{
   Point p=target(key);
   if(p==null||!fresh()||!mayStart()||!checkpoint(RunJournal.Event.ARM,round+1))return false;
   long dispatch=SystemClock.elapsedRealtime();
   if(frameToken!=generation||!running)return false;
   if(timer.closed(dispatch)){endRounds(dispatch,true);return false;}
   if(!fresh()||!controls(id)||!canFire(dispatch,ok,vacant,layer,continuing)||
     (pair!=null&&(!pair.current()||!pair.valid()))){
    if(frameToken==generation&&running)stop("开战条件已变化，未继续开战");
    return false;
   }
   timer.beforeFirstTap(dispatch);
   long until=timer.deadline();
   if(!fresh()){
    if(frameToken==generation&&running)stop("挑战画面已过期，已停止");
    return false;
   }
   String reply=a.timed(Tasks.this,id,p.x,p.y,dispatch,until,Math.min(sampled+1300,gate.validUntil()));
   if(frameToken!=generation||!running)return false;
   if("expired".equals(reply)||"wrapped".equals(reply)){endRounds(SystemClock.elapsedRealtime(),true);return false;}
   if(!"sent".equals(reply)){stop("未能确认挑战指令，已停止");return false;}
   Log.i(Main.TAG,who+" "+key);
   after=SystemClock.elapsedRealtime()+1000;
   return true;
  }
  // Independent challenges share a round reservation, never a team gate or invitation.
  boolean soloStarted,soloReturned;
  long soloSeen,roomSeen,challengeAt,unchangedAt;
  boolean enteredFight;
  void challengeSent(long now){
   challengeAt=now;unchangedAt=resultUntil=coveredAt=0;enteredFight=false;
  }
  // Stop only on fresh consecutive evidence of the unchanged original room.
  // Never resend a challenge, even if the game appeared to ignore the first.
  boolean missedChallenge(long now,boolean original){
   if(!original||enteredFight||evidence.settled()){unchangedAt=0;return false;}
   boolean again=unchangedAt>0&&now>unchangedAt&&now-unchangedAt<=1650;
   unchangedAt=now;
   return again&&now-challengeAt>=15000;
  }
  void resetSolo(long earliest){
   after=earliest;soloSeen=0;soloStarted=soloReturned=deployed=false;
   stable=tries=taps=formationTries=0;repeated="";groupTried=-1;evidence.reset();
  }
  boolean soloReady(long now){
   return stable>=2&&now>=soloSeen&&now-soloSeen<=1650;
  }
  // An incomplete round stays reserved. Only the account already in battle may finish.
  void stopPartial(){
   timedOut=true;
   cancel("达到时限 · 第 "+(round+1)+" 轮仅"+who+"已结算并返回，另一账号未开战");
  }
  void startSolo(Lane other,String key)throws Exception{
   long now=SystemClock.elapsedRealtime();
   boolean first=!other.soloStarted;
   if(!mayStart()||!soloReady(now)||first&&!other.soloReady(now))return;
   Point p=target(key);
   if(p==null||!fresh()||!mayStart())return;
   if(first&&!checkpoint(RunJournal.Event.ARM,round+1))return;
   long dispatch=SystemClock.elapsedRealtime();
   if(frameToken!=generation||!running)return;
   // The first challenge also depends on the other account's most recent screen.
   long expiry=first?Math.min(sampled+1300,other.soloSeen+1651):sampled+1300;
   if(!fresh()||dispatch>=expiry||!controls(id)||battleScreens[0]!=a.slots[0].id||battleScreens[1]!=a.slots[1].id){
    stop(who+" · 单刷画面已变化，未继续挑战");return;
   }
   if(!timer.closed(dispatch)){
    timer.beforeFirstTap(dispatch);
    String reply=a.timed(Tasks.this,id,p.x,p.y,dispatch,timer.deadline(),expiry);
    if(frameToken!=generation||!running)return;
    if("sent".equals(reply)){
     if(!observed(id,RunReport.Fact.SOLO_STARTED))return;
     soloStarted=true;stable=0;
     Log.i(Main.TAG,"solo side="+id+" start round="+(round+1)+"/"+total);
     phase=FIGHT;challengeSent(SystemClock.elapsedRealtime());
     after=challengeAt+1000;
     if(first)stage(challengeAt,240000,270000);else advanced(challengeAt);
     generationFrame++;
     a.note(who+" · "+Battle.shortTitle(plan.level)+"单刷第 "+(round+1)+" / "+total+" 轮");
     return;
    }
    if(!"expired".equals(reply)&&!"wrapped".equals(reply)){stop(who+" · 单刷开战指令未确认，已停止");return;}
   }
   if(first&&round>0)endRounds(SystemClock.elapsedRealtime(),true);
   else if(first)stop("首轮单刷指令已过期，未开战");
   else if(other.soloReturned)other.stopPartial();
  }
  void soloBack(Lane other){
   if(!observed(id,RunReport.Fact.SOLO_RETURNED))return;
   soloReturned=true;
   Log.i(Main.TAG,"solo side="+id+" returned round="+(round+1)+"/"+total);
   long now=SystemClock.elapsedRealtime();
   if(!other.soloReturned){
    if(!other.soloStarted&&timer.closed(now))stopPartial();
    else{
     // Do not keep sampling a finished account while waiting on the other.
     after=other.soloStarted?Long.MAX_VALUE:timer.deadline();
     a.note(who+"已返回副本，等待"+other.who);
    }
    return;
   }
   if(!checkpoint(RunJournal.Event.RETURNED,round+1))return;
   round++;
   now=SystemClock.elapsedRealtime();
   if(round>=total||timer.closed(now)){endRounds(now,false);return;}
   for(Lane lane:lanes)lane.resetSolo(now+300);
   phase=ROOM;generationFrame++;deadline=now+60000;
   a.note("双号单刷已完成 "+round+" 轮，正在核对双方副本");
  }
  String challengeKey(boolean solo){
   if(!solo)return "FIRE";
   return plan.orochi()?(v.has("FIGHT_BTN")?"FIGHT_BTN":"OROCHI_FIRE"):v.scrollFire(plan.level);
  }
  boolean soloBlocked(boolean started){
   return v.blockedBy("I_ACCEPT","UI_CONFIRM","GEAR_PROMPT","AGAIN","INVITE_ENSURE","LOAD_FRIEND")||
      !started&&v.blockedBy("VICTORY","WIN","REWARD","REWARD_STATISTICS","TREASURE","FALSE","UI_REWARD","AD_CLOSE_RED");
  }
  // A covered screen invalidates both seats, not the recorded result of a fight.
  void clearRoomProof(long now){
   for(Lane side:lanes){
    side.stable=0;side.roomSeen=0;
    if(pair!=null)pair.roomAt[side.id]=0;
    gate.observe(side.id,now,false,false);
   }
  }
  void bothSolo(long now)throws Exception{
   Lane other=lanes[1-id];
   if(timer.closed(SystemClock.elapsedRealtime())&&(!soloStarted||!other.soloStarted)){
    if(!soloStarted&&!other.soloStarted){endRounds(SystemClock.elapsedRealtime(),false);return;}
    if(soloReturned||other.soloReturned){(soloReturned?this:other).stopPartial();return;}
    if(!soloStarted)return;
   }
   if(soloReturned){after=Long.MAX_VALUE;return;}
   if(v.has("DISABLE_7DAYS_DIFF_SOUL")){stop(who+" · 请检查御魂不一致提示");return;}
   if(v.has("COOP")&&isRoom()){stop(who+" · 检测到组队房间，已停止双号单刷");return;}
   if(soloBlocked(soloStarted)){stable=0;return;}
   if(soloStarted){
    if(v.has("FALSE")){stop(who+"疑似战败 · "+progress());return;}
    if(v.has("TREASURE")){evidence.treasure();tap("关闭发现宝藏",1101,505);return;}
    boolean win=v.has("VICTORY","WIN");
    if(win||v.has("REWARD","REWARD_STATISTICS")){
     if(!evidence.settled()){
      if(!observed(id,RunReport.Fact.SOLO_WON))return;
      if(win)evidence.victory();else evidence.reward();
      if(other.evidence.settled()){
       if(!checkpoint(RunJournal.Event.SETTLED,round+1))return;
       results=round+1;advanced(now);
      }
     }
     stable=0;
     dismissResult(now,win);
     return;
    }
    if(!evidence.settled()){
     String key=challengeKey(true);
     boolean unchanged=key!=null&&v.has(key)&&!v.picker()&&
       (plan.orochi()?v.dungeon()&&v.level()==plan.level:v.scrollLevel(plan.level)==plan.level);
     if(missedChallenge(now,unchanged)){stop(who+" · 挑战后仍在副本页，未重复开战");return;}
     lineup();return;
    }
   }
   boolean snake=plan.orochi();
   String key=challengeKey(true);
   if(key==null||!v.has(key)||v.picker()||snake&&!v.dungeon()){stable=0;return;}
   int layer=snake?v.level():v.scrollLevel(plan.level);
   if(layer!=plan.level){
    stable=0;
    if(layer>0||++tries>=5)stop(who+" · 未确认"+Battle.shortTitle(plan.level)+"，已停止双号单刷");
    return;
   }
   if(!fresh()||now<=soloSeen)return;
   stable=now-soloSeen>1650?1:stable+1;
   soloSeen=now;tries=0;
   if(stable<2)return;
   if(soloStarted)soloBack(other);else startSolo(other,key);
  }
  void battle(long now)throws Exception{
   if(!plan.uses(id)||!fresh())return;
   if(plan.kind==Battle.BOTH){bothSolo(now);return;}
   boolean solo=plan.kind==Battle.SOLO;
   if(phase==ROOM&&round>0&&timer.closed(SystemClock.elapsedRealtime())){
    endRounds(SystemClock.elapsedRealtime(),false);return;
   }
   if(pair!=null&&phase!=FINISH&&pair.waitForDismissal(id,now))return;
   if(v.has("DISABLE_7DAYS_DIFF_SOUL")){stop(who+" · 请检查御魂不一致提示");return;}
   if(solo&&soloBlocked(phase==FIGHT)){clearRoomProof(now);return;}
   boolean incoming=!solo&&v.blockedBy("I_ACCEPT");
   if(pair!=null&&phase!=FINISH){
    Renewal.Banner banner=pair.banners[id];
    if(!banner.observe(now,incoming)){stop(who+" · 邀请持续遮挡，未接受 · "+progress());return;}
    if(incoming){
     if(resultUntil!=0&&coveredAt==0)coveredAt=now;
     clearRoomProof(now);
     if(!pair.current()){stop("昵称或实例已变化，未继续邀请");return;}
     boolean window=phase==ROOM?round>0&&mayStart():phase==FIGHT&&evidence.settled()&&mayRenew();
     if(id!=pair.member||invited||!window){banner.resetMatch();return;}
     if(pair.inviteChecked&&pair.step!=Pairing.Step.RENEW)pair.renew(now);
     if(pair.step==Pairing.Step.RENEW&&pair.accept(now,true)){
      invited=true;a.note(pair.acceptChecked?"已选择默认接受，等待自动回房":"已接受匹配的续邀，等待回房");
     }
     return;
    }
   }
   if(coveredAt!=0){
    resultUntil=Math.min(deadline,resultUntil+Math.max(0,now-coveredAt));coveredAt=0;
   }
   if(phase==ROOM&&!solo&&(incoming||v.blockedBy("UI_CONFIRM","AGAIN","INVITE_ENSURE","LOAD_FRIEND","GEAR_PROMPT","UI_REWARD","AD_CLOSE_RED","ROOM_LEAVE","TREASURE"))){
    clearRoomProof(now);
    if(!incoming||id==plan.leader||invited)return;
   }
   if(phase==FIGHT&&v.has("AGAIN")&&v.has("YES_BUTTON")&&v.has("CANCEL_BUTTON")){
    if(id==plan.leader&&!solo&&evidence.settled()&&!invited){
     boolean more=mayRenew();
     if(more&&pair!=null&&!pair.inviteReady())return;
     more=more&&mayRenew();
     if(click(more?"YES_BUTTON":"CANCEL_BUTTON")){
      invited=true;
      if(pair!=null&&more)pair.renew(now);
     }
    }
    return;
   }
   boolean snake=plan.orochi();
   String challenge=challengeKey(solo);
   // A pending invitation may cover an old room. It cannot prove a return
   // or a new start. Only the verified invitation handler may act on it.
   boolean in=solo?(snake?v.dungeon():challenge!=null)&&!v.picker():
       !incoming&&v.has("COOP")&&isRoom()&&!v.has("INVITE_ENSURE","LOAD_FRIEND");
   boolean home=!solo&&!incoming&&v.has("SOUL_MAP","EXPLORATION_GOTO_SOUL_ZONE","MAIN_SCROLL_CLOSE","YARD_NOTE");
   if(phase==FINISH){finishSession(now,in,home);return;}
   // Only a new room needs title, privacy and reciprocal identity checks.
   // A post-battle return establishes progress, never permission to fire.
   boolean nativeReturn=continuingTeam();
   if(phase==ROOM&&round>0&&pair!=null&&!nativeReturn&&
       (pair.awaitingGear||pair.step==Pairing.Step.RENEW&&now<pair.expires)){
    clearRoomProof(now);return;
   }
   boolean verifyRoom=!solo&&!nativeReturn&&(phase==ROOM||pair==null);
   int layer=0;
   if(in&&solo)layer=snake?v.level():v.scrollLevel(plan.level);
   if(in&&verifyRoom&&plan.readsRoomTitle()&&v.scrollRoom(plan.level,a.names.reader()))layer=plan.level;
   if(in&&(solo||verifyRoom&&plan.readsRoomTitle())&&layer!=plan.level){
    clearRoomProof(now);
    if(solo&&layer>0||++tries>=5)stop(who+" · 未确认"+Battle.shortTitle(plan.level)+"，不再挑战");
    return;
   }
   if(!solo&&in&&id!=plan.leader)allowMember=false;
   if(pair==null&&incoming&&id!=plan.leader&&lanes[plan.leader].invited&&!invited&&
     (phase==ROOM?mayStart():mayRenew())){
    allowMember=true;invited=true;a.note("请手动核对并接受续邀，双方回房后自动继续");
   }
   if(phase==ROOM&&verifyRoom&&in&&plan.level==Battle.SOUL11&&!v.soul11Room()){
    clearRoomProof(now);
    if(++tries>=12)stop(who+" · 未确认房间的悲鸣标记，未开战");
    return;
   }
   if(verifyRoom&&in&&plan.level!=Battle.SOUL11&&v.has("ROOM11")){stop("房间是悲鸣，与方案不符");return;}
   if(phase==ROOM){
    if(verifyRoom&&in&&!v.privateRoom()){
     clearRoomProof(now);
     if(++tries>=6)stop(who+" · 无法确认房间为不公开，未开战");
     return;
    }
    tries=0;
    boolean vacant=!solo&&in&&v.has("ADD_1")&&v.has("ADD_2");
    boolean role=solo||(id==plan.leader)==v.has("CAPTAIN");
    boolean okRoom=in&&role&&!vacant;
    if(pair!=null)okRoom=nativeReturn?pair.continuedRoom(id,okRoom):pair.room(id,now,okRoom);
    if(!solo&&okRoom&&prep.squads[id]!=null&&!reuseFormation()&&v.has("LOCKED")){
     if(v.has("UNLOCKED")){
      gate.observe(id,now,false,false);stable=0;return;
     }
     gate.observe(id,now,false,false);stable=0;
     if(unlockTries++==0)click("LOCKED");
     else if(unlockTries>3)stop(who+" · 请手动解锁组队阵容");
     return;
    }
    if(now<=roomSeen||now-roomSeen>1650)stable=0;
    roomSeen=now;
    stable=okRoom?stable+1:0;
    gate.observe(id,now,stable>=2,false);
    boolean ok=in&&(solo?challenge!=null&&v.has(challenge):v.fireEnabled());
    if(mayStart()&&canFire(now,ok,vacant,layer,nativeReturn)&&fire(challenge,ok,vacant,layer,nativeReturn)){
     Log.i(Main.TAG,"start round="+(round+1)+"/"+total+" private="+(nativeReturn?"carried":String.valueOf(!solo))+" native="+nativeReturn);
     long sentAt=SystemClock.elapsedRealtime();
     allowMember=false;phase=FIGHT;stage(sentAt,240000,270000);generationFrame++;gate.reset(sentAt);
     if(pair!=null)pair.resetRoom(nativeReturn);
     for(Lane l:lanes){
      if(!nativeReturn)l.formationApplied=false;
      l.challengeSent(sentAt);l.evidence.reset();l.repeated="";l.taps=0;l.invited=l.deployed=false;
      l.stable=l.formationTries=l.formationSlides=l.formationMisses=l.unlockTries=0;
      l.groupTried=l.pendingFormation=-1;
     }
     a.note(plan.title()+" · 第 "+(round+1)+" / "+total+" 轮");
    }
    return;
   }
   if(v.has("FALSE")){stop(who+"疑似战败 · "+progress());return;}
   if(v.has("TREASURE")){
    evidence.treasure();tap("关闭发现宝藏",1101,505);return;
   }
   if(v.has("VICTORY","WIN")){evidence.victory();recordResult();dismissResult(now,true);return;}
   if(v.has("REWARD","REWARD_STATISTICS")){evidence.reward();recordResult();dismissResult(now,false);return;}
   if(!evidence.settled()&&!enteredFight&&now-challengeAt>=12500){
    boolean original=in&&(solo?challenge!=null&&v.has(challenge):
      (id==plan.leader?v.has("CAPTAIN")&&v.fireEnabled():!v.has("CAPTAIN"))&&
        (pair!=null||v.privateRoom()&&(plan.level!=Battle.SOUL11||v.soul11Room())));
    if(missedChallenge(now,original)){
     Lane peer=lanes[1-id];
     if((!plan.uses(1-id)||!peer.enteredFight&&!peer.evidence.settled()&&peer.unchangedAt>0
         &&now>=peer.unchangedAt&&now-peer.unchangedAt<=1650)&&fresh()){
      stop("挑战后仍在原副本页，已停止，未重复开战");return;
     }
    }
   }
   gate.observe(id,now,in||home,evidence.settled());
   if(in||home){
    if(gate.takeCompleted(now)){
     if(!checkpoint(RunJournal.Event.RETURNED,round+1))return;
     round++;results=round;
     Log.i(Main.TAG,"complete round="+round+"/"+total);
     long returnedAt=SystemClock.elapsedRealtime();
     if(round>=total||timer.closed(returnedAt)){endRounds(returnedAt,false);return;}
     phase=ROOM;deadline=now+60000;generationFrame++;gate.reset(now);
     for(Lane other:lanes)other.stable=0;
     a.note("已完成 "+round+" 轮 · "+(solo?"正在核对下一轮副本":"等待同队回房"));
    }
    return;
   }
   if(!evidence.settled())lineup();
  }
  boolean reuseFormation(){
   return formationApplied&&continuingTeam();
  }
  void lineup()throws Exception{
   if(!enteredFight&&v.has("FORMATION","PRESET_ENSURE","READY","PREPARE_HIGHLIGHT")){
    enteredFight=true;advanced(SystemClock.elapsedRealtime());
   }
   boolean selected=plan.kind!=Battle.BOTH&&plan.kind!=Battle.SOLO&&prep.squads[id]!=null;
   if(v.has("FORMATION","PRESET_ENSURE")){
    if(!selected)return;
    if(!deployed&&reuseFormation()){stop(who+" · 续战时预设面板意外打开，请核对阵容");return;}
    if(++formationTries>16){stop(who+" · 阵容未匹配，请手动核对并出战");return;}
    int group=prep.groups[id];
    if(v.group(true)!=group){
     pendingFormation=-1;
     if(groupTried!=group){
      if(tap("定位预设分组",89,269+63*group))groupTried=group;
      else formationTries--;
     }
     else if(formationTries>=5)stop(who+" · 未能定位指定的战斗分组");
     return;
    }
    int pos=v.numberedFormation(prep.squads[id],prep.numbers[id]);
    if(pos<0){
     pendingFormation=-1;
     int direction=v.formationScroll(prep.numbers[id]);
     if(direction!=0&&formationSlides<5&&fresh()&&controls(id)){
      int from=direction>0?536:335;
      if(!input(id,()->controls(id),410,from,410,871-from,380)){
       formationTries--;return;
      }
      formationSlides++;formationMisses=0;after=SystemClock.elapsedRealtime()+1050;
      Log.i(Main.TAG,"formation side="+id+" slide="+direction);
     }else if(++formationMisses>=4)stop(who+" · 阵容未匹配，请在游戏倒计时结束前手动核对");
     else after=SystemClock.elapsedRealtime()+260;
     return;
    }
    formationMisses=0;
    if(pos!=pendingFormation){pendingFormation=pos;return;}
    if(!v.battleSelected(pos)){tap("选择对应阵容",410,pos+35);return;}
    if(!deployed&&click(v.has("FORMATION")?"FORMATION":"PRESET_ENSURE")){
     deployed=true;
     Log.i(Main.TAG,"formation side="+id+" deployed tab="+(group+1)+" number="+prep.numbers[id]);
    }
    return;
   }
   if(!v.has("READY","PREPARE_HIGHLIGHT"))return;
   if(selected&&!deployed&&!reuseFormation()){
    if(v.has("PREP_ICON","PRESET","PRESET_WIT_NUMBER")&&formationTries++<4)click(v.has("PREP_ICON")?"PREP_ICON":v.has("PRESET")?"PRESET":"PRESET_WIT_NUMBER");
    else if(++formationTries>6)stop(who+" · 未找到战斗预设入口，请手动确认");
    return;
   }
   if(click(v.has("READY")?"READY":"PREPARE_HIGHLIGHT")&&selected&&deployed&&plan.autoTeam()){
    formationApplied=true;
   }
  }
 }
}
