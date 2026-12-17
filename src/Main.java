package dev.y700.duallab;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.view.*;
import android.media.*;
import android.widget.*;
import android.util.Log;
import rikka.shizuku.Shizuku;
import java.util.concurrent.*;
public class Main extends Activity implements ServiceConnection {
 final ExecutorService work=Executors.newSingleThreadExecutor();
 final HandlerThread capture=new HandlerThread("frames");
 final Handler ui=new Handler(Looper.getMainLooper());
 volatile IBinder bridge;
 volatile boolean visible,active;
 volatile int limit=30,queue;
 volatile Tasks bot;
 boolean testing;
 Button tasks;
 TextView status;
 final Button[] launch=new Button[2]; volatile boolean opening;
 final Slot[] slots=new Slot[Instances.LIMIT];
 LinearLayout more;
 Dashboard dashboard;
 EntryLogin login;
 boolean templates;

 final Shizuku.OnBinderReceivedListener ready=()->connect(true);
 final Shizuku.OnRequestPermissionResultListener perm=(r,g)->connect(false);
 void connect(boolean ask){
  if(!Shizuku.pingBinder()){note("等待 Shizuku 服务");return;}
  if(Shizuku.checkSelfPermission()!=0){
   note("请允许 Shizuku 授权");if(ask)Shizuku.requestPermission(42);return;
  }
  note("正在连接双屏服务…");
  Shizuku.bindUserService(new Shizuku.UserServiceArgs(new ComponentName(this,Bridge.class)).daemon(false).processNameSuffix("dual").version(9),this);
 }
 public void onServiceConnected(ComponentName n,IBinder b){bridge=b;dashboard.refresh(false);}
 public void onServiceDisconnected(ComponentName n){bridge=null;stopBoth();note("连接已断开");}
 void note(String s){ui.post(()->status.setText(s));}
 String call(int op,int i,Surface surf,int... args)throws Exception{
  Parcel p=Parcel.obtain(),q=Parcel.obtain();
  try{p.writeInt(i);if(surf!=null)surf.writeToParcel(p,0);for(int a:args)p.writeInt(a);
   if(bridge==null||!bridge.transact(op,p,q,0))throw new Exception("服务未连接");
   q.readException();return q.readString();
  }finally{p.recycle();q.recycle();}
 }
 class Slot implements SurfaceHolder.Callback{
  int i; volatile int user=-1; LinearLayout panel; SurfaceView view; TextView label; volatile Preview preview;
  volatile int id=-1; int before,delivered;long last;
  Slot(int num){i=num;}
  void open(boolean game)throws Exception{
   Preview p=new Preview(Main.this,i,new Handler(capture.getLooper()));
   preview=p; before=delivered=0;last=SystemClock.elapsedRealtime();
   FutureTask<Void> f=new FutureTask<>(()->{p.init();p.window(view.getHolder().getSurface());return null;});
   p.h.post(f);f.get(5,TimeUnit.SECONDS);
   id=Integer.parseInt(call(1,i,p.source));
   note("屏幕 "+id+"   "+call(2,i,null,game?1:0,user));
  }
  public void surfaceCreated(SurfaceHolder h){}
  public void surfaceChanged(SurfaceHolder h,int fmt,int w,int ht){
   Preview p=preview;if(p!=null)p.h.post(()->p.window(h.getSurface()));
  }
  public void surfaceDestroyed(SurfaceHolder h){
   Preview p=preview;if(p==null)return;
   FutureTask<Void> f=new FutureTask<>(()->{p.window(null);return null;});p.h.post(f);
   try{f.get(1,TimeUnit.SECONDS);}catch(Exception ignored){}
  }
  String rate(){
   Preview p=preview;if(p==null||id<0)return "待机";
   long now=SystemClock.elapsedRealtime(),dt=Math.max(1,now-last);
   int a=p.received,b=p.shown;
   String line="采集 "+Math.round(1000f*(a-before)/dt)+"   预览 "+Math.round(1000f*(b-delivered)/dt)+" FPS";
   before=a;delivered=b;last=now;return line;
  }
  float x0,y0;long down;
  boolean touch(MotionEvent e){
   if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
    x0=e.getX();y0=e.getY();down=e.getEventTime();return true;
   }
   if(e.getActionMasked()!=MotionEvent.ACTION_UP)return true;
   int d=id;if(d<0||!active)return true;
   if(login.onTap(i,(int)(x0*1280/view.getWidth()),(int)(y0*720/view.getHeight())))return true;
   if(bot!=null&&bot.running&&!bot.manual&&bot.controls(i)&&!bot.manualMember(i)){bot.interrupt();return true;}
   float sx=1280f/view.getWidth(),sy=720f/view.getHeight();
   int x=Math.min(1279,Math.max(0,(int)(x0*sx))),y=Math.min(719,Math.max(0,(int)(y0*sy)));
   int x1=Math.min(1279,Math.max(0,(int)(e.getX()*sx))),y1=Math.min(719,Math.max(0,(int)(e.getY()*sy)));
   int duration=(int)Math.min(1200,Math.max(140,e.getEventTime()-down));
   int version=bot==null?-1:bot.generationFrame;
   work.execute(()->{try{
    if(d!=id||!active||bot!=null&&(bot.generationFrame!=version||bot.running&&!bot.manual&&bot.controls(i)&&!bot.manualMember(i)))return;
    if(Math.abs(x-x1)+Math.abs(y-y1)>22)call(5,i,null,x,y,x1,y1,duration);else call(3,i,null,x,y);
   }catch(Exception ex){note(ex.toString());}});
   return true;
  }
  void close(){
   try{if(id>=0&&bridge!=null)call(4,i,null);}catch(Exception e){note(e.toString());}
   id=-1;Preview p=preview;preview=null;if(p!=null)p.h.post(p::close);
  }
 }
 void stopBoth(){
  queue++;opening=false;
  if(bot!=null)bot.stop("任务已停止");login.cancel();active=false;
  work.execute(()->{for(Slot s:slots)s.close();stopService(new Intent(this,Keep.class));ui.post(()->layoutExtras(0));note("全部画面已结束");});
 }
 void start(int side){
  if(side>=0&&slots[side].user<0){dashboard.refresh(true);return;}
  openSet(side<0?3:1<<side,side<0);
 }
 void layoutExtras(int mask){
  boolean any=false;
  for(int i=2;i<slots.length;i++){
   boolean show=(mask&(1<<i))!=0||slots[i].id>=0;
   slots[i].panel.setVisibility(show?View.VISIBLE:View.GONE);any|=show;
  }
  more.setVisibility(any?View.VISIBLE:View.GONE);
 }
 void openSet(int mask,boolean test){
  if(bridge==null){connect(true);return;}
  if(opening||bot!=null&&bot.running||login.busy()){note("请先结束任务或等待启动完成");return;}
  if(active&&(test||testing)){note("请先结束当前画面");return;}
  opening=true;testing=test;active=true;int serial=++queue;layoutExtras(mask);
  startForegroundService(new Intent(this,Keep.class));
  work.execute(()->advance(mask,test,serial));
 }
 void advance(int mask,boolean test,int serial){
  if(serial!=queue||!active){opening=false;return;}
  for(Slot s:slots)if((mask&(1<<s.i))!=0&&s.id<0){
   try{s.open(!test);}
   catch(Exception ex){
    s.close();finishLaunch("启动失败，请重新检测游戏或检查 Shizuku");return;
   }
   if(!test&&(mask>>(s.i+1))!=0){
    note("请先为"+dashboard.name(s.i)+"选择对应实例。游戏打开后自动启动下一个。");
    waitForGame(s,mask&~(1<<s.i),serial,SystemClock.elapsedRealtime()+60000);
    return;
   }
  }
  finishLaunch(test?"分别点击两侧检查触控":"请核对系统选择器与角色，已登录可在「实例与登录」学习入口");
 }
 void waitForGame(Slot s,int remaining,int serial,long until){
  ui.postDelayed(()->work.execute(()->{
   if(!active||serial!=queue)return;
   if(SystemClock.elapsedRealtime()>=until){finishLaunch("未确认上一屏已打开，请检查选择器并单独启动剩余实例");return;}
   try{
    if(s.preview!=null&&s.preview.received>0&&"1".equals(call(7,s.i,null))){
     advance(remaining,false,serial);return;
    }
   }catch(Exception unsupported){finishLaunch("系统无法确认游戏状态，请手动启动剩余实例");return;}
   waitForGame(s,remaining,serial,until);
  }),900);
 }
 void finishLaunch(String message){
  boolean any=false;for(Slot s:slots)if(s.id>=0)any=true;
  if(!any){active=false;stopService(new Intent(this,Keep.class));}
  opening=false;ui.post(()->layoutExtras(0));note(message);
 }
 TextView txt(String t,int size,int color){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setPadding(16,8,16,8);return v;}
 void button(LinearLayout row,String name,Runnable action){
  Button b=new Button(this);b.setText(name);b.setTextSize(15);b.setOnClickListener(v->action.run());row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
 }
 public void onCreate(Bundle state){
  super.onCreate(state);capture.start();
  for(int i=0;i<slots.length;i++)slots[i]=new Slot(i);
  dashboard=new Dashboard(this);login=new EntryLogin(this);
  try{java.util.List<String> files=java.util.Arrays.asList(getAssets().list(""));
   templates=files.contains("templates.txt")&&files.contains("controls.dat")&&files.contains("FIRE.png");
  }catch(Exception ignored){}

  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff0c1622);root.setPadding(24,24,24,24);
  root.setOnApplyWindowInsetsListener((v,w)->{Insets a=w.getInsets(WindowInsets.Type.systemBars());v.setPadding(24+a.left,20+a.top,24+a.right,20+a.bottom);return w;});
  LinearLayout top=new LinearLayout(this);root.addView(top);
  top.addView(txt("双屏实验室",21,-1),new LinearLayout.LayoutParams(0,-2,1));
  button(top,"实例与登录",()->dashboard.refresh(true));
  button(top,"预览 30 FPS",()->{
   limit=limit==30?60:limit==60?15:30;
   ((Button)top.getChildAt(2)).setText("预览 "+limit+" FPS");
  });
  button(top,"任务中心",()->{
   if(login.busy()){login.cancel();note("已停止入口识别");return;}
   if(!templates){new AlertDialog.Builder(this).setTitle("当前为基础版").setMessage("可使用多开、触控和学习「进入游戏」按钮。日常和御魂任务需要自备识图素材，请参阅仓库中的 CALIBRATION.md。").setPositiveButton("知道了",null).show();return;}
   if(bot!=null&&bot.running){if(bot.manual){bot.confirm();return;}bot.interrupt();return;}
   if(!active||testing||opening||slots[0].id<0&&slots[1].id<0){note("请先启动要使用的账号");return;}
   if(bot==null)bot=new Tasks(this);
   bot.menu();
  });tasks=(Button)top.getChildAt(3);tasks.setTextColor(0xff74ecd2);
  status=txt("等待 Shizuku…",14,0xff6edfc9);status.setMaxLines(2);root.addView(status);
  LinearLayout views=new LinearLayout(this);root.addView(views,new LinearLayout.LayoutParams(-1,0,1));
  more=new LinearLayout(this);root.addView(more,new LinearLayout.LayoutParams(-1,0,1));more.setVisibility(View.GONE);
  for(Slot s:slots){
   LinearLayout col=s.panel=new LinearLayout(this);col.setOrientation(1);col.setPadding(10,10,10,10);(s.i<2?views:more).addView(col,new LinearLayout.LayoutParams(0,-1,1));
   s.label=txt("",14,-1);col.addView(s.label);s.view=new SurfaceView(this);
   s.view.getHolder().setFixedSize(1280,720);s.view.getHolder().addCallback(s);
   FrameLayout box=new FrameLayout(this);box.setBackgroundColor(0xff162738);
   box.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
    int w=Math.min(r-l,(b-t)*16/9);s.view.setLayoutParams(new FrameLayout.LayoutParams(w,w*9/16,Gravity.CENTER));
   });
   s.view.setOnTouchListener((v,e)->s.touch(e));
   box.addView(s.view);col.addView(box,new LinearLayout.LayoutParams(-1,0,1));
  }
  LinearLayout row=new LinearLayout(this);root.addView(row);
  button(row,"启动本体",()->start(0));button(row,"启动分身",()->start(1));
  launch[0]=(Button)row.getChildAt(0);launch[1]=(Button)row.getChildAt(1);
  button(row,"触控测试",()->start(-1));button(row,"转入后台",()->moveTaskToBack(true));button(row,"全部结束",this::stopBoth);
  setContentView(root);
  ui.post(new Runnable(){public void run(){
   if(isDestroyed())return;
   for(Slot s:slots){
    if(s.i<2)launch[s.i].setEnabled(!opening&&s.id<0);
    s.label.setText((active&&testing?"触控测试":dashboard.name(s.i))+(s.id<0?"   待机":"    Display "+s.id+"    "+s.rate()));
    s.label.setSingleLine(true);
   }
   ui.postDelayed(this,1000);
  }});
  Shizuku.addRequestPermissionResultListener(perm);Shizuku.addBinderReceivedListenerSticky(ready);
 }
 protected void onStart(){super.onStart();visible=true;}
 protected void onStop(){visible=false;login.cancel();super.onStop();}
 public void onBackPressed(){moveTaskToBack(true);}
 protected void onDestroy(){Shizuku.removeBinderReceivedListener(ready);Shizuku.removeRequestPermissionResultListener(perm);stopBoth();capture.quitSafely();super.onDestroy();}
}
