package dev.y700.duallab;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.view.*;
import android.hardware.display.DisplayManager;
import android.widget.*;
import android.util.Log;
import rikka.shizuku.Shizuku;
import java.util.concurrent.*;
public class Main extends androidx.activity.ComponentActivity implements ServiceConnection {
 static final String TAG="CourtyardCompanion";
 final ExecutorService work=Executors.newSingleThreadExecutor();
 final LiveNames names=new LiveNames(this);
 final Frames frames=new Frames(this);
 final Preview.Renderer renderer=new Preview.Renderer();
 final HandlerThread capture=new HandlerThread("frames");
 final Handler ui=new Handler(Looper.getMainLooper());
 volatile IBinder bridge;
 volatile boolean visible,active,closing,disposed,retiring,loadingResources;
 Hub hub;
 AppUpdates updates;
 HotUpdates hot;
 PanelRun panelRun;
 private PowerManager power;
 private KeyguardManager keys;
 private final BroadcastReceiver off=new BroadcastReceiver(){
  public void onReceive(Context context,Intent event){
   if(!Intent.ACTION_SCREEN_OFF.equals(event.getAction()))return;
   cancelReminder();panelRun.restore();
   if(opening){stopBoth();note("锁屏已取消排队中的启动操作");return;}
   if(auto.busy())auto.cancel("屏幕已关闭，自动登录停止，请亮屏后重新启动");
   login.cancel();
   if(bot!=null&&bot.running)bot.cancel("屏幕已关闭，已停止自动操作，请核对当前游戏进度");
  }
 };
 boolean interactiveUnlocked(){return power.isInteractive()&&!keys.isKeyguardLocked();}
 boolean canAutomate(){return !uiPreview&&!loadingResources&&!disposed&&!closing&&interactiveUnlocked();}
 void openPreview(){if(hub!=null)hub.preview();}

 volatile int limit=30,queue;
 volatile Tasks bot;
 boolean testing;
 private RunSteps.Notice notice=RunSteps.Notice.IDLE;
 volatile boolean opening;
 private volatile int cancelledLaunch=-1;
 final Slot[] slots=new Slot[Instances.LIMIT];
 PreviewPanel previewPanel;
 Dashboard dashboard;
 EntryLogin login;
 AutoEntry auto;PlanManager plans;
 boolean templates,uiPreview;

 // The preparation page explains the permission before the user asks for it.
 final Shizuku.OnBinderReceivedListener ready=()->connect(hub==null||hub.tab!=Hub.GUIDE);
 final Shizuku.OnRequestPermissionResultListener perm=(r,g)->connect(false);
 void connect(boolean ask){
  if(uiPreview)return;
  if(!Shizuku.pingBinder()){
   note("等待 Shizuku 服务");
   if(ask&&hub!=null&&hub.tab==Hub.GUIDE)plans.toast("请先启动 Shizuku，再回来连接");
   return;
  }
  if(Shizuku.checkSelfPermission()!=0){
   note("请允许 Shizuku 授权");if(ask)Shizuku.requestPermission(42);return;
  }
  note("正在连接预览服务…");
  try{
   int version=(int)getPackageManager().getPackageInfo(getPackageName(),0).getLongVersionCode();
   Shizuku.bindUserService(new Shizuku.UserServiceArgs(new ComponentName(this,Bridge.class))
     .daemon(false).processNameSuffix("dual").version(version),this);
  }catch(android.content.pm.PackageManager.NameNotFoundException e){note("无法读取助手版本，请重新安装");}
 }
 public void onServiceConnected(ComponentName n,IBinder b){
  if(disposed)return;
  IBinder old=bridge;bridge=b;
  if(closing||old!=null&&old!=b&&(active||opening||retiring)){
   dashboard.invalidate();stopBoth();return;
  }
  dashboard.refresh(false);
 }
 public void onServiceDisconnected(ComponentName n){
  bridge=null;if(disposed)return;
  if(active||opening||retiring)stopBoth();
  dashboard.invalidate();note("连接已断开");
 }
 // Lifecycle updates and the foreground service read the same status. Raw
 // notes stay in the local preview/log and never determine task outcomes.
 static RunSteps.Stage taskStage(Tasks task){
  switch(task.phase){
   case Tasks.IDENTIFY:return RunSteps.Stage.NAMES;
   case Tasks.DAILY:return RunSteps.Stage.DAILY;
   case Tasks.REALM:
    RealmFlow flow=task.realm;
    return flow!=null&&flow.renewalIdentifying()?RunSteps.Stage.NAMES:RunSteps.Stage.REALM;
   case Tasks.PREP:return RunSteps.Stage.PREP;
   case Tasks.ROOM:return RunSteps.Stage.ROOMS;
   case Tasks.FIGHT:return RunSteps.Stage.BATTLE;
   case Tasks.FINISH:return RunSteps.Stage.LEAVE;
   case Tasks.HANA:return task.bonusPending()?RunSteps.Stage.BONUS:task.wantHana()?RunSteps.Stage.HANA:RunSteps.Stage.HOME;
   case Tasks.SHUTDOWN:return RunSteps.Stage.CLOSE;
   default:return null;
  }
 }
 static boolean waiting(Tasks task){
  return task.allowMember||task.manual&&!task.automaticPrep&&task.phase!=0;
 }
 String sessionTitle(boolean notification){
  if(closing)return "正在结束所有画面";
  if(retiring)return RunSteps.Stage.CLOSE.active;
  if(auto.busy())return notification&&!visible?"正在后台自动登录":RunSteps.Stage.LOGIN.active;
  if(opening)return notice==RunSteps.Notice.WAIT?notice.title(notification):"正在启动游戏";
  if(active&&testing)return "正在测试触控";
  if(login.busy())return "正在识别游戏入口";
  Tasks task=bot;
  if(task!=null&&task.running){
   if(waiting(task))return RunSteps.Notice.WAIT.title(notification);
   RunSteps.Stage step=taskStage(task);
   return step==null?"任务进行中":step.running(task.plan,notification,task.timer.expired(SystemClock.elapsedRealtime()),task.results,task.total);
  }
  if(notice==RunSteps.Notice.COMPLETE&&RunHistory.writeFailed())return RunSteps.Notice.CHECK.title(notification);
  return notice.title(notification);
 }
 void taskEnded(String message,RunJournal.Status outcome){
  RunSteps.Notice result;
  switch(outcome){
   case COMPLETE:case CLOSED:result=RunSteps.Notice.COMPLETE;break;
   case STOPPED:result=RunSteps.Notice.STOPPED;break;
   case PARTIAL:case PARTIAL_CLOSED:result=RunSteps.Notice.PARTIAL;break;
   case CLOSE_UNCLEAR:case PARTIAL_CLOSE_UNCLEAR:result=RunSteps.Notice.CHECK;break;
   default:result=RunSteps.Notice.FAILED;
  }
  note(message,result);
 }
 void note(String s){note(s,null);}
 void note(String s,RunSteps.Notice next){
  int serial=queue;
  ui.post(()->{
   if(disposed)return;
   if(next!=null&&serial==queue)notice=next;
   previewPanel.message(s,serial==queue?next:null);
   if(hub!=null)hub.record(s);
   if(visible&&hub!=null&&hub.tab==Hub.PREVIEW){
    if(active)previewPanel.updateControls();else updateMeter();
   }
   Keep.update(this);
  });
 }
 String call(int op,int i,Surface surf,int... args)throws Exception{
  return transaction(null,null,op,i,surf,args);
 }
 String timed(Tasks task,int i,int x,int y,long issued,long until,long frameExpiry)throws Exception{
  return transaction(task,null,3,i,null,x,y,slots[i].id,(int)(until>>>32),(int)until,(int)issued,(int)(frameExpiry>>>32),(int)frameExpiry);
 }
 String checked(java.util.function.BooleanSupplier valid,int op,int i,int... args)throws Exception{
  return transaction(null,valid,op,i,null,args);
 }
 private String transaction(Tasks source,java.util.function.BooleanSupplier valid,int op,int i,Surface surf,int... args)throws Exception{
  Parcel p=Parcel.obtain(),q=Parcel.obtain();
  try{p.writeInt(i);if(surf!=null)surf.writeToParcel(p,0);for(int a:args)p.writeInt(a);
   IBinder service=bridge;
   if((op==2||op==3||op==5||op==8||op==DailyFinish.STOP_OWNER||op==PanelLease.BEGIN||op==PanelLease.PULSE||op==PanelLease.PROBE)
      &&(!active||!canAutomate()||slots[i].id<=0))throw new IllegalStateException("当前虚拟屏无法操作");
   // Power and keyguard checks may block. Revalidate the exact run and frame immediately before sending.
   if(source!=null&&(source!=bot||source.generation!=source.frameToken||!source.fresh()||
     service!=bridge||source.battleService!=service||source.battleQueue!=queue||
     source.battleScreens[i]!=slots[i].id||args[2]!=slots[i].id||disposed||closing))
    return "stale";
   if(valid!=null&&(service!=bridge||!valid.getAsBoolean()))return "stale";
   if(source!=null&&source.timer.wrapRequested())return "wrapped";
   long started=System.nanoTime();
   if(service==null||!service.transact(op,p,q,0))throw new Exception("服务未连接");
   q.readException();
   String response=q.readString();
   if((op==3||op==5)&&("sent".equals(response)||"".equals(response)))
    Log.i(Main.TAG,"input op="+op+" us="+((System.nanoTime()-started)/1000));
   return response;
  }finally{p.recycle();q.recycle();}
 }
 class Slot implements SurfaceHolder.Callback{
  int i; volatile int user=-1; PreviewPanel.Card panel; SurfaceView view; Pad pad; volatile Preview preview;
  private IBinder screenService;
  volatile int id=-1; int before,delivered;long last;
  Slot(int num){i=num;}
  void open(boolean game,int serial,boolean renewal)throws Exception{
   Preview p=new Preview(Main.this,i,new Handler(capture.getLooper()));
   preview=p; before=delivered=0;last=SystemClock.elapsedRealtime();
   FutureTask<Void> f=new FutureTask<>(()->{p.init();p.window(view.getHolder().getSurface());return null;});
   p.h.post(f);f.get(5,TimeUnit.SECONDS);
   if(!launching(serial)){close();return;}
   screenService=bridge;
   id=Integer.parseInt(transaction(null,()->launching(serial)&&bridge==screenService,1,i,p.source));
   if(!launching(serial)){close();return;}
   if(game){
    int original=user,screen=id;
    String response=checked(()->launching(serial)&&bridge==screenService&&user==original&&id==screen,2,i,Bridge.launchMode(renewal),original);
    if("stale".equals(response)){close();return;}
    note("屏幕 "+id+"   "+response);return;
   }
   FutureTask<Void> test=new FutureTask<>(()->{
    if(launching(serial)&&preview==p){
     Display display=getSystemService(DisplayManager.class).getDisplay(id);
     if(display==null||id<=0)throw new IllegalStateException("测试屏不可用");
     pad=new Pad(Main.this,display,i,panelRun.probing());pad.show(); // Dismissed automatically on display removal.
    }
    return null;
   });
   ui.post(test);test.get(5,TimeUnit.SECONDS);
  }
  public void surfaceCreated(SurfaceHolder h){}
  public void surfaceChanged(SurfaceHolder h,int fmt,int w,int ht){
   Preview p=preview;if(p!=null)p.h.post(()->p.window(h.getSurface()));
  }
  public void surfaceDestroyed(SurfaceHolder h){
   gesture.cancel();
   Preview p=preview;if(p==null)return;
   FutureTask<Void> f=new FutureTask<>(()->{p.window(null);return null;});p.h.post(f);
   try{f.get(1,TimeUnit.SECONDS);}catch(Exception ignored){}
  }
  String rate(){
   Preview p=preview;if(p==null||id<0)return "待机";
   long now=SystemClock.elapsedRealtime(),dt=Math.max(1,now-last);
   int a=p.received,b=p.shown;
   if(dt<250)return "正在采样…";
   String line="采集 "+Math.round(1000f*(a-before)/dt)+"   预览 "+Math.round(1000f*(b-delivered)/dt)+" FPS";
   before=a;delivered=b;last=now;return line;
  }
  final PreviewGesture gesture=new PreviewGesture();
  boolean blockedByTask(Tasks owner){
   return owner!=null&&owner.running&&!owner.manual&&owner.controls(i)&&!owner.manualMember(i);
  }
  boolean touch(MotionEvent e){
   if(retiring){gesture.cancel();return true;}
   if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
    Tasks owner=bot;
    int version=owner==null?-1:owner.generationFrame,entryId=auto.epoch,buttonId=login.epoch;
    boolean blocked=blockedByTask(owner);
    gesture.begin(id,view.getWidth(),view.getHeight(),e.getX(),e.getY(),e.getEventTime(),
     ()->owner==bot&&entryId==auto.epoch&&buttonId==login.epoch&&
       (owner==null||owner.generationFrame==version&&blocked==blockedByTask(owner)));
    return true;
   }
   if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)gesture.cancel();
   if(e.getActionMasked()!=MotionEvent.ACTION_UP)return true;
   int d=id;
   java.util.function.BooleanSupplier session=gesture.session();
   if(!gesture.end(d,view.getWidth(),view.getHeight(),e.getX(),e.getY())||!active)return true;
   if(auto.busy()){auto.cancel("触摸已中止自动登录");return true;}
   if(login.onTap(i,gesture.x,gesture.y))return true;
   if(blockedByTask(bot)){bot.interrupt();return true;}
   int x=gesture.x,y=gesture.y,x1=gesture.x1,y1=gesture.y1;
   int duration=(int)Math.min(1200,Math.max(140,e.getEventTime()-gesture.down));
   work.execute(()->{try{
    java.util.function.BooleanSupplier current=()->d==id&&active&&session.getAsBoolean()&&!blockedByTask(bot);
    if(!current.getAsBoolean())return;
    if(Math.abs(x-x1)+Math.abs(y-y1)>22)checked(current,5,i,x,y,x1,y1,duration);
    else checked(current,3,i,x,y);
   }catch(Exception ex){note(ex.toString());}});
   return true;
  }
  void close(){
   try{if(id>=0&&screenService!=null)checked(()->bridge==screenService,4,i);}catch(Exception e){note(e.toString());}
   screenService=null;
   names.clear(i);id=-1;Preview p=preview;preview=null;if(p!=null)p.h.post(p::close);
  }
 }
 private AlertDialog endDialog;
 private boolean canEnd(int serial){
  return active&&queue==serial&&!closing&&!retiring&&!disposed&&!isFinishing()&&!isDestroyed();
 }
 private void dismissEnd(){
  if(endDialog!=null){endDialog.dismiss();endDialog=null;}
 }
 // Only a user request to release the displays needs confirmation. Interrupts stay immediate.
 void requestEnd(){
  int serial=queue;
  if(!canEnd(serial)||endDialog!=null&&endDialog.isShowing())return;
  if(testing){stopBoth();return;}
  String action=plans.hasPair()?"全部结束":"结束预览";
  endDialog=new AlertDialog.Builder(this).setTitle(action+"？")
   .setMessage("将停止当前任务并关闭所有游戏画面，进行中的战斗可能中断。")
   .setNegativeButton("取消",null)
   .setPositiveButton(action,(d,k)->{if(d==endDialog&&canEnd(serial))stopBoth();})
   .setOnDismissListener(d->{if(d==endDialog)endDialog=null;}).show();
 }
 void stopBoth(){
  dismissEnd();names.cancelExpiry();
  if(closing)return;
  panelRun.restore();closing=true;auto.cancel(null);queue++;opening=false;
  boolean interrupted=bot!=null&&bot.running;
  if(interrupted)bot.cancel("任务已停止，正在关闭游戏画面");login.cancel();active=false;
  frames.releaseIfIdle();
  work.execute(()->{for(Slot s:slots)s.close();stopService(new Intent(this,Keep.class));ui.post(()->{
   if(bot!=null){bot.prep=null;bot.pair=null;bot.gate=null;}
   closing=false;
   if(!disposed){
    layoutExtras(0);for(Slot s:slots){s.pad=null;s.panel.showScreen(false);}
    if(bridge!=null&&dashboard.current==null&&!dashboard.failed)dashboard.refresh(false);
   }
  });if(!interrupted)note("全部画面已结束",RunSteps.Notice.IDLE);});
 }
 // Only the slots selected for this run may be retired after verified cleanup.
 void finishGames(Tasks source,DailyFinish end,String message){
  if(source.generation!=end.generation||source.phase!=Tasks.SHUTDOWN||!source.running)return;
  boolean ownerOnly=end.dailyMask==1;
  panelRun.restore();
  if(retiring||!source.current(end)||!end.authorized(SystemClock.elapsedRealtime())){
   source.stop((ownerOnly?"本体":"双号")+"状态已变化，未关闭游戏");return;
  }
  dismissEnd();retiring=true;
  for(Slot slot:slots)if((end.dailyMask&(1<<slot.i))!=0)slot.gesture.cancel();
  hub.refresh();
  work.execute(()->{
   int stopped=0;
   try{
    if(source.current(end)&&end.authorized(SystemClock.elapsedRealtime())){
     java.util.function.BooleanSupplier valid=()->retiring&&source.current(end)&&end.authorized(SystemClock.elapsedRealtime());
     int mask=Integer.parseInt(ownerOnly?checked(valid,DailyFinish.STOP_OWNER,0,end.user0,end.display0)
       :checked(valid,8,0,end.user0,end.display0,end.user1,end.display1));
     if(mask>0&&(mask&~end.dailyMask)==0&&bridge==end.service&&queue==end.serial){
      stopped=mask;
      for(int i=0;i<2;i++)if((mask&(1<<i))!=0)slots[i].close();
     }
    }
   }catch(Exception ex){Log.w(Main.TAG,"daily shutdown failed",ex);}
   int mask=stopped;
   ui.post(()->{
    retiring=false;
    if(disposed||closing||queue!=end.serial)return;
    for(int i=0;i<2;i++)if((mask&(1<<i))!=0&&slots[i].id<0)slots[i].panel.showScreen(false);
    boolean any=false;
    for(Slot slot:slots)if(slot.id>=0)any=true;
    if(!any){active=false;stopService(new Intent(this,Keep.class));}
    if(source.generation==end.generation&&source.running){
     String outcome=mask==3?"已关闭本体和分身":mask==1?(ownerOnly?"已关闭本体":"已关闭本体，分身待核对"):
       mask==2?"已关闭分身，本体待核对":"未确认关闭，请检查 Shizuku 和实例状态";
     Log.i(Main.TAG,"daily shutdown mask="+mask+" "+outcome);
     source.finishShutdown(message+" · "+outcome,mask);
     source.prep=null;source.pair=null;source.gate=null;
    }
    updateMeter();hub.refresh();
   });
  });
 }
 void start(int side){
  if(side< -1||side>=slots.length)return;
  openSet(side<0?plans.taskMask():1<<side,side<0);
 }
 void layoutExtras(int mask){
  boolean any=false;
  for(int i=2;i<slots.length;i++){
   boolean show=(mask&(1<<i))!=0||slots[i].id>=0;
   slots[i].panel.setVisibility(show?View.VISIBLE:View.GONE);any|=show;
  }
  previewPanel.extras.setVisibility(any?View.VISIBLE:View.GONE);
 }
 void openSet(int mask,boolean test){openSet(mask,test,false);}
 void openSet(int mask,boolean test,boolean renewal){
  if(uiPreview){plans.toast("界面预览不会启动游戏");return;}
  if(loadingResources){plans.toast("正在读取本机资源，请稍后重试");return;}
  if(!canAutomate()||!visible||retiring){note("请等所有画面结束后再启动");return;}
  if(bridge==null){connect(true);return;}
  if(opening||bot!=null&&bot.running||login.busy()||auto.busy()){note("请先结束任务或等待启动完成");return;}
  if(active&&(test||testing)){note("请先结束当前画面");return;}
  if(!dashboard.canLaunch(mask,test)){note("无法确认所选实例，请在设置中重新检测");return;}
  dismissEnd();names.open(mask,test);notice=RunSteps.Notice.IDLE;
  opening=true;testing=test;active=true;int serial=++queue;layoutExtras(mask);
  previewPanel.message(sessionTitle(false),null);
  for(Slot s:slots)if((mask&(1<<s.i))!=0)s.panel.showScreen(true);
  try{startForegroundService(new Intent(this,Keep.class));}
  catch(RuntimeException ex){
   finishLaunch("无法启动前台服务，请返回助手检查后台运行设置",RunSteps.Notice.FAILED);return;
  }
  updateMeter();
  work.execute(()->advance(mask,test,serial,renewal));
 }
 boolean launching(int serial){return serial==queue&&serial!=cancelledLaunch&&active&&!closing&&!disposed;}
 // Cancel just the queue started by this login. Already running displays belong to the user.
 void cancelLaunch(int serial){
  if(!opening||!launching(serial))return;
  cancelledLaunch=serial;
  work.execute(()->{
   if(serial==queue&&opening&&active&&!closing&&!disposed)
    finishLaunch("已停止登录，未继续启动剩余实例",null); // AutoEntry has already reported the reason.
  });
 }
 void advance(int mask,boolean test,int serial,boolean renewal){
  if(!launching(serial))return;
  for(Slot s:slots)if((mask&(1<<s.i))!=0&&s.id<0){
   try{s.open(!test,serial,renewal);}
   catch(Exception ex){
    s.close();if(launching(serial))finishLaunch("启动失败，请重新检测游戏或检查 Shizuku",RunSteps.Notice.FAILED);return;
   }
   if(!launching(serial))return; // stopBoth has already queued the releases.
   if(!test&&(mask>>(s.i+1))!=0){
    if(!auto.busy())note("请先为"+dashboard.instance(s.i)+"选择对应实例。游戏打开后自动启动下一个。",RunSteps.Notice.WAIT);
    waitForGame(s,mask&~(1<<s.i),serial,SystemClock.elapsedRealtime()+60000,renewal);
    return;
   }
  }
  finishLaunch(test?(mask==1?"点击本体画面检查触控":"分别点击两个画面检查触控"):"请核对系统选择器与角色，已登录可在「实例与登录」学习入口",RunSteps.Notice.IDLE);
 }
 void waitForGame(Slot s,int remaining,int serial,long until,boolean renewal){
  ui.postDelayed(()->{
   if(!launching(serial))return;
   work.execute(()->{
    if(!launching(serial))return;
    if(SystemClock.elapsedRealtime()>=until){finishLaunch("未确认上一屏已打开，请检查选择器并单独启动剩余实例",RunSteps.Notice.WAIT);return;}
    try{
     if(s.preview!=null&&s.preview.received>0&&"1".equals(call(7,s.i,null))){
      advance(remaining,false,serial,renewal);return;
     }
    }catch(Exception unsupported){finishLaunch("系统无法确认游戏状态，请手动启动剩余实例",RunSteps.Notice.WAIT);return;}
    waitForGame(s,remaining,serial,until,renewal);
   });
  },900);
 }
 void finishLaunch(String message,RunSteps.Notice next){
  boolean any=false;for(Slot s:slots)if(s.id>=0)any=true;
  if(!any){active=false;stopService(new Intent(this,Keep.class));}
  opening=false;
  ui.post(()->{
   if(disposed||opening)return;
   if(!active)dismissEnd();
   layoutExtras(0);
   for(Slot s:slots)if(s.id<0)s.panel.showScreen(false);
   updateMeter();
  });
  if(!auto.busy())note(message,next);
 }
 TextView txt(String t,int size,int color){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setPadding(16,8,16,8);return v;}
 void controlCurrent(){
   if(retiring){note("正在关闭游戏，请稍候");return;}
   if(auto.busy()){auto.cancel("已停止自动登录");return;}
   if(login.busy()){login.cancel();note("已停止入口识别",RunSteps.Notice.LOGIN_STOPPED);return;}
   if(bot!=null&&bot.running){if(bot.manual)bot.confirm();else bot.interrupt();}
 }
 public void onCreate(Bundle state){
  super.onCreate(state);
  androidx.activity.EdgeToEdge.enable(this);
  capture.start();
  uiPreview=getPackageName().endsWith(".preview");
  if(uiPreview&&"landscape".equals(getIntent().getStringExtra("layout")))
   setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
  getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
   @Override public void handleOnBackPressed(){navigateBack();}
  });
  power=getSystemService(PowerManager.class);keys=getSystemService(KeyguardManager.class);
  registerReceiver(off,new IntentFilter(Intent.ACTION_SCREEN_OFF));
  for(int i=0;i<slots.length;i++)slots[i]=new Slot(i);
  dashboard=new Dashboard(this);login=new EntryLogin(this);auto=new AutoEntry(this);plans=new PlanManager(this);
  try{java.util.List<String> files=java.util.Arrays.asList(getAssets().list(""));
   templates=files.contains("templates.txt")&&files.contains("controls.dat")&&files.contains("FIRE.png");
  }catch(Exception ignored){}

  panelRun=new PanelRun(this);
  previewPanel=new PreviewPanel(this);
  hot=new HotUpdates(this);
  hub=new Hub(this,previewPanel);
  updates=new AppUpdates(this,hub.version());
  setContentView(hub.base);
  Keep.attach(this);
  hot.restore();
  hub.openInitial(getIntent()==null?null:getIntent().getAction());
  if(uiPreview){
   // A separate, unprivileged design build. No service listener or game launch.
   String page=getIntent().getStringExtra("page");
   boolean offline="guide-offline".equals(page);
   if(!offline){bridge=new Binder();dashboard.refresh(false);}
   if(offline||"guide".equals(page))hub.openGuide();
   note("界面预览 · 模拟账号，未连接游戏");
   return;
  }
  RealmReminders.restore(this);
  if(state==null&&getIntent()!=null)reminderIntents.add(getIntent());
  Shizuku.addRequestPermissionResultListener(perm);Shizuku.addBinderReceivedListenerSticky(ready);
 }
 private final Runnable meter=this::refreshMeter;
 void updateMeter(){
  ui.removeCallbacks(meter);
  for(Slot s:slots)s.last=0;
  refreshMeter();
 }
 private void refreshMeter(){
  if(!visible||disposed||hub.tab!=Hub.PREVIEW)return;
  for(Slot s:slots){
   if(s.i>=2&&s.id<0)continue;
   Preview p=s.preview;
   if(p!=null&&s.last==0){s.before=p.received;s.delivered=p.shown;s.last=SystemClock.elapsedRealtime();}
   s.panel.update();
  }
  previewPanel.updateControls();
  if(active||closing)ui.postDelayed(meter,1000);
 }
 @Override protected void onStart(){
  super.onStart();visible=true;auto.onShown();
  if(bridge!=null&&!active&&!opening&&!closing&&!retiring)dashboard.refresh(false);
  hub.refresh();updateMeter();
  if(active)Keep.update(this);
 }
 @Override public boolean dispatchTouchEvent(MotionEvent e){
  return panelRun!=null&&panelRun.touch(e)||super.dispatchTouchEvent(e);
 }
 @Override public boolean dispatchKeyEvent(KeyEvent e){
  if(panelRun!=null&&panelRun.key(e))return true;
  return super.dispatchKeyEvent(e);
 }
 @Override protected void onResume(){
  super.onResume();updates.resumed();
  // Android can deliver several intents before one resume. Rebind each valid
  // one-shot action, but only start the first eligible check (or its retry).
  String key=reminder!=null&&reminder.current()?reminder.request.key():null;
  RealmDue request=null;
  boolean held=false;
  while(!reminderIntents.isEmpty()){
   RealmDue next=RealmReminders.consume(this,reminderIntents.remove());
   if(next==null)continue;
   if(key==null)key=next.key();
   if(key.equals(next.key()))request=next;else held=true;
  }
  if(held)plans.toast("正在准备结界检查，另一条提醒已保留");
  if(request!=null){
   cancelProbe();
   reminder=new RenewalStart(request);
   reminder.run();
  }
 }
 @Override protected void onPause(){panelRun.paused();super.onPause();}
 @Override protected void onStop(){
  cancelReminder();dismissEnd();visible=false;ui.removeCallbacks(meter);auto.onHidden();if(login.busy())login.cancel();
  if(bot!=null)bot.onHidden();
  frames.releaseIfIdle();
  if(active){Keep.update(this);Log.i(Main.TAG,"console background · login="+auto.busy());}
  super.onStop();
 }
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(hub==null||disposed)return;
  if(focused){hub.refresh();if(updates!=null)updates.schedule();hot.schedule();}
  else if(panelRun.off())panelRun.restore();
  if(active)Keep.update(this);
 }
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
  super.onRequestPermissionsResult(request,permissions,results);
  if(hub!=null&&!disposed)hub.refresh();
  if(active)Keep.update(this);
 }
 @Override public void onConfigurationChanged(android.content.res.Configuration c){
  super.onConfigurationChanged(c);
  for(Slot s:slots)s.gesture.cancel();
  if(hub!=null)hub.resize();
 }
 @Override protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);
  if(!uiPreview&&RealmReminders.CHECK.equals(intent.getAction())){
   // Main is exported. Each saved plan has at most two timers per account.
   if(reminderIntents.size()<4*PlanStore.LIMIT)reminderIntents.add(intent);
   return;
  }
  cancelReminder();
  if(Keep.requestsEnd(this,intent.getAction()))requestEnd();
  else if(hub!=null&&hub.tab!=Hub.EDITOR&&Keep.CONSOLE.equals(intent.getAction()))hub.show(Hub.HOME);
 }
 private final java.util.ArrayDeque<Intent> reminderIntents=new java.util.ArrayDeque<>();
 private volatile RenewalStart reminder;
 private void cancelReminder(){
  cancelProbe();
  // Android has spent the one-shot actions even if we stop before onResume.
  // Rotate valid taps without passing any ticket to RenewalStart.
  while(!reminderIntents.isEmpty())RealmReminders.consume(this,reminderIntents.remove());
 }
 // A completed probe does not own newer clicks waiting for onResume.
 private void cancelProbe(){
  if(reminder!=null)ui.removeCallbacks(reminder);
  reminder=null;
 }
 // Cold launches may still be binding Shizuku and loading game instances.
 // This continuation is never persisted, and is dropped on stop or screen off.
 private final class RenewalStart implements Runnable {
  final RealmDue request;
  final int serial=queue;
  final long until=SystemClock.elapsedRealtime()+15000;
  RenewalStart(RealmDue request){this.request=request;}
  boolean current(){
   return reminder==this&&queue==serial&&visible&&!disposed&&!active&&!closing&&SystemClock.elapsedRealtime()<until;
  }
  void reject(String message){
   if(reminder!=this)return;
   cancelProbe();
   if(visible&&!disposed){
    if(RealmReminders.pendingRetry(Main.this,request))message+="。提醒已保留，可稍后再点";
    note(message);plans.toast(message);
   }
  }
  public void run(){
   if(reminder!=this)return;
   if(!current()||!interactiveUnlocked()||plans.blocked()||hub.tab==Hub.EDITOR||dashboard.failed){
    reject("请保持助手在前台并检查服务和游戏状态，未启动"+request.title());return;
   }
   if(!hasWindowFocus()||bridge==null||dashboard.current==null||loadingResources){
    ui.postDelayed(this,200);return;
   }
   RunPlan p=plans.renewable(request);
   if(p==null){reject("请核对方案和游戏实例，未启动"+request.title());return;}
   IBinder service=bridge;
   int revision=dashboard.revision;
   int[] users={slots[0].user,slots[1].user};
   note("正在检查游戏是否已关闭…");
   work.execute(()->{
    boolean absent=true;
    try{
     for(int i=0;i<2;i++)if((p.dailyMask()&(1<<i))!=0&&
       !"absent".equals(checked(()->current()&&service==bridge,Bridge.GAME_ABSENT,i,users[i]))){
      absent=false;break;
     }
    }catch(Exception unavailable){absent=false;}
    boolean ready=absent;
    ui.post(()->{
     if(reminder!=this)return;
     if(!current()||revision!=dashboard.revision||service!=bridge||hub.tab==Hub.EDITOR){
      reject("运行条件已变化，未启动"+request.title());return;
     }
     if(!ready){reject("无法确认游戏已关闭，未启动"+request.title());return;}
     cancelProbe();
     if(RealmReminders.launch(Main.this,request)){hub.started();hub.show(Hub.HOME);}
     else note("提醒或启动条件已变化，未启动"+request.title());
    });
   });
  }
 }
 void navigateBack(){
  if(panelRun.running()){panelRun.restore();return;}
  if(hub.tab==Hub.GUIDE)hub.finishGuide();
  else if(hub.tab==Hub.EDITOR)hub.cancelEditor();
  else if(hub.tab==Hub.RESULTS)hub.backFromResults();
  else if(hub.tab!=Hub.HOME)hub.show(Hub.HOME);else moveTaskToBack(true);
 }
 @Override protected void onDestroy(){
  cancelReminder();disposed=true;hot.destroy();updates.destroy();panelRun.destroy();unregisterReceiver(off);Keep.detach(this);hub.dispose();ui.removeCallbacks(meter);
  if(!uiPreview){Shizuku.removeBinderReceivedListener(ready);Shizuku.removeRequestPermissionResultListener(perm);}
  stopBoth();
  // stopBoth queues the display releases before the last capture callback.
  work.execute(()->new Handler(capture.getLooper()).post(()->{
   capture.quitSafely();work.shutdown();
  }));
  super.onDestroy();
 }
}
