package dev.y700.duallab;

import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.view.*;
import java.io.*;
import java.nio.ByteBuffer;

/** User-started continuation of signed-in sessions on the original virtual displays. */
final class AutoEntry {
 final Main a;
 volatile int epoch,mask;
 private volatile int failedEpoch=-1;
 private int openedQueue=-1;
 volatile long changedAt;
 volatile EntryWindow window=new EntryWindow(0);
 volatile IBinder service;
 volatile Side[] lanes;
 Runnable then;
 EntryAnchors anchors;
 AutoEntry(Main owner){a=owner;}
 boolean busy(){return mask!=0;}
 void log(String step){android.util.Log.i(Main.TAG,"entry "+step+" bg="+!a.visible);}
 private void reset(){
  epoch++;mask=0;then=null;lanes=null;openedQueue=-1;
 }
 void cancel(String why){cancel(why,RunSteps.Notice.LOGIN_STOPPED);}
 void cancel(String why,RunSteps.Notice next){
  if(!busy())return;
  int serial=openedQueue;
  reset();if(serial!=-1)a.cancelLaunch(serial);
  a.frames.releaseIfIdle();
  if(why!=null){log("stopped");a.note(why,next);}
 }
 // Visibility changes invalidate all observations taken before the transition.
 void onHidden(){
  if(!busy())return;
  changedAt=SystemClock.elapsedRealtime();
  if(!alive()){cancel("登录已停止，请检查屏幕和游戏实例");return;}
  log("hidden");a.note("已转入后台，沿用游戏当前区服");
 }
 void onShown(){
  if(!busy())return;
  changedAt=SystemClock.elapsedRealtime();
  if(!alive()){cancel("登录已停止，请检查屏幕和游戏实例");return;}
  log("shown");a.note("正在重新识别当前游戏入口");
 }
 boolean alive(){
  return a.active&&!a.isDestroyed()&&!a.isFinishing()&&a.bridge==service&&service!=null&&
    service.isBinderAlive()&&window.open(SystemClock.elapsedRealtime())&&a.canAutomate();
 }
 // Legacy choice images are ignored. Remove them only on an explicit data reset.
 void clear(){cancel(null);a.getSharedPreferences("entry_roles",0).edit().clear().apply();}
 String prefix(int i){
  int user=a.slots[i].user;return user+"/"+a.dashboard.alias(user);
 }
 void start(int participants,Runnable done){start(participants,done,false);}
 void start(int participants,Runnable done,boolean renewal){
  if(participants<1||participants>3||!a.visible||a.isDestroyed()||a.isFinishing()||!a.canAutomate()||a.opening||busy()||a.login.busy()||a.bot!=null&&a.bot.running||a.active&&a.testing){
   a.note("请先结束当前操作");return;
  }
  if(!a.plans.hasOwner()||(participants&2)!=0&&!a.plans.hasPair()){a.note("请先连接 Shizuku 并检测实例");return;}
  if(!a.templates){a.note("缺少庭院识图素材，请手动进入");return;}
  try(InputStream in=a.hot.source().open("entry.dat")){anchors=new EntryAnchors(in);}
  catch(Exception missing){a.note("缺少入口识图素材，请手动进入或学习标题按钮");return;}
  Side[] sides=new Side[2];int need=0;
  try{
   for(int i=0;i<2;i++)if((participants&(1<<i))!=0){
    if(a.slots[i].user<0){a.note("请先配置实例");return;}
    sides[i]=new Side(i,renewal);if(a.slots[i].id<0)need|=1<<i;
   }
  }catch(Exception bad){a.note("游戏实例已变化，请重新检测");return;}
  if(need!=0){
   int before=a.queue;
   a.openSet(need,false,renewal);
   if(before==a.queue||!a.active)return;
   openedQueue=a.queue;
  }
  if(!a.active)return;
  a.names.start(participants);
  lanes=sides;service=a.bridge;changedAt=SystemClock.elapsedRealtime();window=new EntryWindow(changedAt);
  then=done;int serial=++epoch;mask=participants;
  log("start");a.note("使用游戏当前区服，触摸预览可停止",RunSteps.Notice.IDLE);
  a.ui.postDelayed(new Runnable(){
   int first;
   public void run(){
    if(epoch!=serial||!busy())return;
    if(!window.open(SystemClock.elapsedRealtime())){cancel("登录超时，未启动任务。请检查游戏验证或默认角色",RunSteps.Notice.LOGIN_TIMEOUT);return;}
    if(!alive()){cancel("登录已停止，请检查屏幕和游戏实例");return;}
    for(Side lane:sides)if(lane!=null){
     if(lane.recovery.expired(SystemClock.elapsedRealtime())){
      cancel(Battle.SIDES[lane.index]+" · 回庭院超时，请检查游戏页面");return;
     }
     if(lane.display<0&&a.opening)continue;
     if(!lane.attached()){cancel("对应游戏未启动或显示器已变化，请检查实例");return;}
    }
    // Alternate priority when two static pickers share the one readback slot.
    first^=1;
    for(int j=0;j<2;j++){
     Side lane=sides[first^j];
     if(lane==null||lane.picked||!needs(lane.index,SystemClock.elapsedRealtime()))continue;
     Preview p=a.slots[lane.index].preview;if(p!=null)p.h.post(p::recheckEntry);
    }
    a.ui.postDelayed(this,490);
  }},1000);
 }
 boolean needs(int i,long now){
  Side[] current=lanes;
  return epoch!=failedEpoch&&i>=0&&i<2&&(mask&(1<<i))!=0&&a.active&&a.slots[i].id>0&&
    current!=null&&current[i]!=null&&now>=current[i].after;
 }
 boolean fresh(int id,int token,long now){
  if(token!=epoch||token==failedEpoch||(mask&(1<<id))==0||!alive())return false;
  Side[] current=lanes;
  Side lane=current==null?null:current[id];
  return lane!=null&&lane.current()&&now>changedAt&&
    SystemClock.elapsedRealtime()-now<1200&&epoch==token;
 }
 // Stop this login on the worker before another frame can overtake UI cancellation.
 void fail(int token,String why){
  if(token!=epoch||token==failedEpoch)return;
  failedEpoch=token;
  a.ui.post(()->{if(epoch==token)cancel(why);});
 }
 void frame(int i,ByteBuffer data,long now,int token,boolean pickerOnly){
  Side[] current=lanes;
  if(current==null||!fresh(i,token,now))return;
  Side lane=current[i];
  try{
   if(lane.observed!=changedAt){
    lane.observed=changedAt;lane.page="";lane.stable=0;lane.lastMatch=-1;
    lane.moving=null;lane.changes=lane.nameFrames=0;lane.recovery.clear();
   }
   lane.handle(token,now,data,pickerOnly);
  }catch(Exception|LinkageError e){
   android.util.Log.e(Main.TAG,"entry step failed bg="+!a.visible,e);
   fail(token,"登录识别停止，请手动核对当前画面");
  }
 }
 void completed(int token,int i,long sampled){
  a.ui.post(()->{
   if(!fresh(i,token,sampled))return;
   int remaining=mask&~(1<<i);
   if(remaining==0&&a.opening)return; // Recheck a new frame once opening finishes.
   for(Side lane:lanes)if(lane!=null&&(remaining&(1<<lane.index))==0&&
      (!lane.attached()||!lane.key.equals(prefix(lane.index)))){
    cancel("实例、角色或显示器已变化，请重新启动方案");return;
   }
   if(!fresh(i,token,sampled))return;
   boolean refreshed=lanes[i].yardAt!=0;
   lanes[i].yardAt=sampled;
   log("side="+i+(refreshed?" 庭院已复核":" 庭院已确认"));
   // When a plan follows login, refresh an earlier arrival before handing off.
   Side other=lanes[1-i];
   if(then!=null&&remaining==0&&other!=null&&
      (other.yardAt<=changedAt||sampled-other.yardAt>2000)){
    mask=1<<other.index;return;
   }
   if(remaining!=0){mask=remaining;a.note(Battle.SIDES[i]+"已进入庭院，等待另一侧");return;}
   Runnable cont=then;reset();log("complete");a.note("已确认参与账号的庭院",cont==null?RunSteps.Notice.LOGGED_IN:RunSteps.Notice.IDLE);
   try{if(cont!=null)cont.run();}finally{a.frames.releaseIfIdle();}
  });
 }
 final class Side {
  final YardRecovery recovery=new YardRecovery();
  final EntryAnchors.ServerLabel server=new EntryAnchors.ServerLabel();
  final int index;
  final String key;
  volatile int display=-1;
  Preview source;
  long observed;
  volatile long after,yardAt;
  long since,movieAt,firstTitle;
  int[] moving;
  int changes;
  // Detect the transition from the known opening splash into moving video.
  // Never tap a static prompt, a black transition, or an unrecognized cold start.
  boolean playing(long now,ByteBuffer buffer){
   if(movieAt==0||now-movieAt>6800||movieTap||entered||firstTitle!=0)return false;
   int[] next=moving!=null?moving:new int[240];int k=0,diff=0,bright=0;
   for(int y=30;y<720;y+=60)for(int x=32;x<1280;x+=64){
    int offset=((719-y)*1280+x)*4;
    int val=((buffer.get(offset)&255)+2*(buffer.get(offset+1)&255)+(buffer.get(offset+2)&255))/4;
    if(val>=28)bright++;
    if(moving!=null&&Math.abs(val-moving[k])>=12)diff++;
    next[k++]=val;
   }
   moving=next;
   changes=bright>=25&&diff>=22?changes+1:0;
   return changes>=2&&now-movieAt>=700;
  }
  String page="";
  int stable,lastMatch=-1;
  volatile int attempts;
  int nameFrames;
  volatile boolean picked;
  final boolean newLaunch,renewal;
  volatile int requireAfter=-1;
  boolean movieTap,entered,confirmed,reportedLoading;
  Side(int i,boolean renewal){
   this.renewal=renewal;index=i;key=prefix(i);newLaunch=a.slots[i].id<0;
   if(a.slots[i].id>=0&&!current())throw new IllegalArgumentException();
  }
  synchronized boolean current(){
   Main.Slot slot=a.slots[index];int d=slot.id;Preview p=slot.preview;
   if(d<=Display.DEFAULT_DISPLAY||p==null)return false;
   if(display<0){source=p;display=d;}
   return d==display&&source==p&&p.source!=null&&p.source.isValid();
  }
  boolean attached(){
   if(!current())return false;
   try{
    DisplayManager manager=a.getSystemService(DisplayManager.class);
    Display target=manager==null?null:manager.getDisplay(display);
    return target!=null&&target.isValid()&&target.getDisplayId()==display;
   }catch(SecurityException unavailable){return false;}
  }
  long retryAt,lastChecked,lastNotice;
  boolean duelClosed,skinClosed;
  boolean seen(String what,long now){
   if(!what.equals(page)){page=what;stable=0;since=now;lastMatch=-1;retryAt=0;}
   return ++stable>=2;
  }
  // One retry per step, only while the original label/checkmark stays visible.
  // A rejected retry also spends the allowance. Never reopen a completed step.
  boolean submit(int token,long now,boolean sent,String label,int y)throws Exception{
   if(!sent){
    if(!tap(token,now,label,640,y))return false;
    retryAt=SystemClock.elapsedRealtime()+8000;lastChecked=now;
    return true;
   }
   if(now<=lastChecked||now-lastChecked>1500)retryAt=0;
   lastChecked=now;
   if(retryAt!=0&&now>=retryAt){
    retryAt=0;
    tap(token,now,label+"（重试）",640,y);
   }
   return true;
  }
  // Recheck after the power/keyguard calls, without another blocking Binder query.
  boolean readyToSend(int token,long sampled,int screen){
   if(!key.equals(prefix(index))||!current())return false;
   long now=SystemClock.elapsedRealtime();
   return token==epoch&&token!=failedEpoch&&a.active&&!a.disposed&&!a.closing&&a.bridge==service&&
      screen==display&&a.slots[index].id==screen&&(mask&(1<<index))!=0&&
      sampled>changedAt&&sampled<=now&&now-sampled<1200&&window.open(now);
  }
  boolean tap(int token,long now,String label,int x,int y)throws Exception{
   if(!fresh(index,token,now))return false;
   if(!attached()||!key.equals(prefix(index))){fail(token,"游戏实例或显示器已变化，已停止登录");return false;}
   if(!fresh(index,token,now))return false;
   if(++attempts>9){fail(token,"登录操作超出预期，请手动核对");return false;}
   boolean background=!a.visible;
   int screen=display;
   long issued=SystemClock.elapsedRealtime(),until=window.deadline(),expiry=now+1200;
   String sent=a.checked(()->readyToSend(token,now,screen),3,index,x,y,screen,(int)(until>>>32),(int)until,
      (int)issued,(int)(expiry>>>32),(int)expiry);
   if(!"sent".equals(sent)){
    if(!"stale".equals(sent)&&!"expired".equals(sent))fail(token,"未确认登录操作，已停止");
    return false;
   }
   after=SystemClock.elapsedRealtime()+820;stable=0;
   android.util.Log.i(Main.TAG,"entry side="+index+" "+label+" bg="+background);
   if(token==epoch)a.note(Battle.SIDES[index]+" · "+label);
   return true;
  }
  void handle(int token,long now,ByteBuffer buffer,boolean pickerOnly)throws Exception{
   if(!key.equals(prefix(index))){fail(token,"切换实例或角色后请重新启动方案");return;}
   if(yardAt!=0||recovery.waiting()){if(!pickerOnly)checkYard(token,now,buffer);return;}
   if(anchors.picker(buffer)){
    recovery.clear();
    retryAt=0;server.reset();
    if(picked||source.received<=requireAfter||!seen("picker",now))return;
    Instances ins=a.dashboard.current;
    if(ins==null||ins.clones.length!=1||index==1&&ins.clones[0]!=a.slots[1].user){fail(token,"无法确认系统分身顺序，请手动选择");return;}
    picked=tap(token,now,"选择游戏实例",index==0?505:775,325);
    if(picked&&newLaunch&&attempts==1){
     int screen=display,user=a.slots[index].user;
     a.ui.postDelayed(()->{
      if(token==epoch&&busy())a.work.execute(()->retryPicker(token,now,screen,user));
     },4500);
    }
    return;
   }
   // A repeated texture is evidence only for the static Android picker.
   if(pickerOnly)return;
   if(anchors.movie(buffer)){
    recovery.clear();
    retryAt=0;server.reset();
    if(!movieTap&&!entered&&seen("movie",now)){movieAt=now;changes=0;moving=null;}
    return;
   }
   if(anchors.region(buffer)){
    if(seen("region",now))fail(token,"游戏已打开区服列表，请手动选择区服后重新启动");
    return;
   }
   // The old footer patch includes seasonal artwork. Require the same back
   // button plus the complete prompt if that decoration no longer matches.
   if(anchors.role(buffer)||(anchors.roleBack(buffer)&&roleText(buffer))){
    boolean ready=seen("role",now);
    if(confirmed?retryAt==0:!ready||now-since<650)return;
    int checked=anchors.uniqueCheckedRow(buffer);
    if(confirmed&&checked!=lastMatch){retryAt=0;return;}
    if(checked<0){
     lastMatch=-1;
     if(now-since>11000)fail(token,"未找到唯一勾选的角色，请在游戏中确认");
     return;
    }
    if(checked!=lastMatch){lastMatch=checked;return;}
    confirmed=submit(token,now,confirmed,"已核对默认角色，继续进入",623);
    return;
   }
   // A new title illustration can change all three translucent patches.
   // Keep the original path for calibrated controls. The text path also
   // needs the populated server strip, then the same timed observations.
   if(anchors.title(buffer)||(anchors.serverReady(buffer)&&titleText(buffer))){
    if(firstTitle==0)firstTitle=now;
    if(!"title".equals(page))server.reset();
    seen("title",now);
    if(confirmed||entered&&retryAt==0)return;
    if(!server.observe(buffer,now)){
     retryAt=0;
     if(!entered&&!reportedLoading){
      reportedLoading=true;
      log("side="+index+" 等待区服名称加载");a.note(Battle.SIDES[index]+" · 等待区服名称加载");
     }
     return;
    }
    if(now-firstTitle<1500)return;
    entered=submit(token,now,entered,"进入游戏",596);
    return;
   }
   retryAt=0;server.reset();
   if(!checkYard(token,now,buffer)&&playing(now,buffer))
    movieTap=tap(token,now,"跳过开场动画",640,360);
  }
  boolean titleText(ByteBuffer buffer)throws Exception{
   Vision title=a.frames.vision();
   title.load(buffer);
   return a.names.reader().gameTitle(title.frame);
  }
  boolean roleText(ByteBuffer buffer)throws Exception{
   Vision role=a.frames.vision();
   role.load(buffer);
   return a.names.reader().rolePrompt(role.frame);
  }
  // Home can dismiss Android's instance chooser while its first tap is in flight.
  boolean interruptedPicker(int token,long sampled,int screen){
   return newLaunch&&picked&&!a.visible&&attempts==1&&changedAt>window.start&&
     Math.abs(changedAt-sampled)<=1500&&token==epoch&&token!=failedEpoch&&(mask&(1<<index))!=0&&
     screen==display&&key.equals(prefix(index))&&current()&&a.bridge==service&&
     a.active&&!a.disposed&&!a.closing&&window.open(SystemClock.elapsedRealtime());
  }
  void retryPicker(int token,long sampled,int screen,int user){
   java.util.function.BooleanSupplier valid=()->interruptedPicker(token,sampled,screen)&&a.slots[index].user==user;
   try{
    if(!valid.getAsBoolean()||!"absent".equals(a.checked(valid,7,index,screen,user)))return;
    int before=source.received;
    if(!Bridge.LAUNCHED.equals(a.checked(valid,2,index,Bridge.launchMode(renewal),user)))return;
    requireAfter=before; // The old picker texture is not a fresh observation.
    picked=false;
    if(token==epoch)log("side="+index+" 重新打开系统实例选择器");
   }catch(Exception ignored){ /* An inconclusive check cannot authorize another attempt. */ }
  }
  boolean checkYard(int token,long now,ByteBuffer buffer)throws Exception{
   Vision vision=a.frames.vision();
   vision.load(buffer);
   // Only after entering the game. The notice's action label is evidence, never a target.
   if(entered&&yardAt==0&&!recovery.waiting()){
    Point close=duelClosed?null:vision.duelCross();
    boolean skin=close==null;
    if(skin&&!skinClosed)close=vision.skinCross();
    if(close!=null&&(skin?vision.skinNotice(a.names.reader()):"前往斗技".equals(vision.duelCaption(a.names.reader())))){
     recovery.clear();nameFrames=0;
     if(seen((skin?"skin/":"duel/")+close.x+"/"+close.y,now)&&now>lastNotice&&now-lastNotice<=1500){
      if(skin)skinClosed=tap(token,now,"关闭皮肤公告",close.x,close.y);
      else duelClosed=tap(token,now,"关闭斗技公告",close.x,close.y);
     }
     lastNotice=now;
     return true;
    }
   }
   if(!recovery.waiting()&&!page.equals("waiting")&&!page.equals("yard"))recovery.clear();
   boolean yard=vision.recoveryYard();
   if(!fresh(index,token,now)){recovery.clear();return true;}
   if(recovery.expired(now)){fail(token,Battle.SIDES[index]+" · 回庭院超时，请检查游戏页面");return true;}
   boolean stableYard=recovery.waiting()?recovery.arrived(now,yard):recovery.confirmed(now,yard);
   if(!stableYard)nameFrames=0;
   if(recovery.waiting())return true;
   if(yard){
    boolean named=false;
    try{named=a.names.observe(index,vision,now);}
    catch(Exception|LinkageError failure){fail(token,"昵称识别不可用，请检查本地识别组件");return true;}
    seen("yard",now);
    if(stableYard&&fresh(index,token,now)&&(named||++nameFrames>=6))completed(token,index,now);
   }else{
    seen("waiting",now);
    if(recovery.available()&&now-since>=1200){
     Point tree=vision.recoveryTree();
     if(recovery.observe(now,tree!=null)&&tap(token,now,"点树回庭院",tree.x,tree.y)){
      recovery.tapped(now);return true;
     }
    }
   }
   return yard||vision.atCourtyard()||movieAt!=0&&vision.navigationBlocked();
  }
 }
}
