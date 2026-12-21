package dev.y700.duallab;
import android.content.*;
import android.hardware.display.*;
import android.os.*;
import android.view.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.regex.*;
public class Bridge extends Binder implements DailyGameStop.Session {

 static final String LAUNCHED="已发送启动请求";
 final int[] launched=new int[Instances.LIMIT];
 final VirtualDisplay[] screens=new VirtualDisplay[Instances.LIMIT];
 private Context base;
 private final PanelLease panel=new PanelLease();
 public Bridge(){java.util.Arrays.fill(launched,-1);}
 public Bridge(Context ctx){this();base=ctx;}
 DisplayManager manager() throws Exception{
  if(base==null){
   Class<?> c=Class.forName("android.app.ActivityThread");
   Object t=c.getMethod("currentActivityThread").invoke(null);
   if(t==null)t=c.getMethod("systemMain").invoke(null);
   base=(Context)c.getMethod("getSystemContext").invoke(t);
  }
  Context shell=new ContextWrapper(base){
   public String getPackageName(){return "com.android.shell";}
   public String getOpPackageName(){return getPackageName();}
   public Context getApplicationContext(){return this;}
   public AttributionSource getAttributionSource(){return new AttributionSource.Builder(2000).setPackageName(getPackageName()).build();}
   public int getDeviceId(){return 0;}
   public int getUserId(){return 0;}
  };
  return DisplayManager.class.getConstructor(Context.class).newInstance(shell);
 }
 int create(int i,Surface s)throws Exception{
  if(Looper.myLooper()==null)Looper.prepare();
  int flags=1|2|8|64|128|256|1024|2048|4096|8192|16384|32768|65536;
  screens[i]=manager().createVirtualDisplay(Main.TAG+"-"+i,1280,720,240,s,flags);
  return screens[i].getDisplay().getDisplayId();
 }
 private static final boolean DIRECT_INPUT=BridgeCommand.forwards(
   new File(BridgeCommand.INPUT),new File(BridgeCommand.CMD));
 static String run(String... args)throws Exception{
  return BridgeCommand.execute(BridgeCommand.route(DIRECT_INPUT,args),10000);
 }
 public int current() throws Exception{
  return Integer.parseInt(run("/system/bin/cmd","activity","get-current-user").trim());
 }
 public int[] profiles(int owner){
  try{return Instances.profiles(owner,run("/system/bin/cmd","user","list","-v"));}
  catch(Exception unavailable){return new int[]{owner};}
 }
 String component(int user)throws Exception{
  return Instances.launcher(run("/system/bin/cmd","package","query-activities","--components","--user",String.valueOf(user),
    "-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p",Instances.GAME));
 }
 String inventory()throws Exception{
  int owner=current();boolean installed=component(owner)!=null;
  StringBuilder result=new StringBuilder().append(owner).append(installed?",1":",0");
  if(installed)for(int user:profiles(owner))if(user!=owner){
   try{if(component(user)!=null)result.append(",").append(user);}catch(Exception unavailable){}
  }
  if(current()!=owner)throw new IOException("主用户已切换，请重新检测");
  return result.toString();
 }
 // Probe before a notification-initiated login. Only an explicit negative result
 // allows opening a game that this task will later close.
 static final int GAME_ABSENT=15;
 // Reuse op 2's mode field. An older service accepts only 1 and rejects a renewal.
 private static final int NORMAL=1,RENEWAL=2;
 static int launchMode(boolean renewal){return renewal?RENEWAL:NORMAL;}
 private boolean stopped(int user)throws Exception{return "20 (NONEXISTENT)".equals(gameState(user));}
 String absent(int i,int user)throws Exception{
  if(i<0||i>1||user<0)return "unknown";
  int owner=current();
  if((i==0)!=(user==owner))return "unknown";
  for(int id:profiles(owner))if(id==user)
   return stopped(user)&&owner==current()?"absent":"unknown";
  return "unknown";
 }
 String gameState(int user)throws Exception{
  String list=run("/system/bin/cmd","package","list","packages","-U","--user",String.valueOf(user),Instances.GAME);
  Matcher m=Pattern.compile("(?m)^package:"+Pattern.quote(Instances.GAME)+"\\s+uid:(\\d+)\\s*$").matcher(list);
  if(!m.find())return "";
  return run("/system/bin/cmd","activity","get-uid-state",m.group(1)).trim();
 }
 boolean gameVisible(int user)throws Exception{
  String state=gameState(user);
  return state.equals("2")||state.startsWith("2 (TOP)");
 }
 String launch(int i,int mode,int user)throws Exception{
  // A picker retry must earn a new launch record before this run can close it.
  if(mode==RENEWAL&&launched[i]==user)launched[i]=-1;
  int owner=current();
  boolean allowed=false;
  for(int id:profiles(owner))if(id==user&&(i==0)==(user==owner))allowed=true;
  if((mode!=NORMAL&&mode!=RENEWAL)||!allowed||i!=0&&component(owner)==null)throw new IOException("实例已变更，请重新检测");
  String activity=component(user);
  if(activity==null)throw new IOException("未检测到唯一游戏入口");
  String d=""+targetScreen(i);
  // The other display's picker can take a minute. Probe again after resolving
  // this display and launcher, including retries of an interrupted picker.
  if(mode==RENEWAL&&(i>1||owner!=current()||!stopped(user)))
   throw new IOException("无法确认游戏已关闭，未启动结界任务");
  run("/system/bin/cmd","activity","start-activity","--user",String.valueOf(user),"--display",d,"-f","0x18000000",
    "-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-n",activity);
  launched[i]=user;
  return LAUNCHED;
 }
 public int targetScreen(int i)throws IOException{
  Display d=screens[i]==null?null:screens[i].getDisplay();
  if(d==null||!d.isValid()||d.getDisplayId()<=Display.DEFAULT_DISPLAY)throw new IOException("虚拟屏已关闭");
  return d.getDisplayId();
 }
 void release(int i){
  if(i<2)panel.release();
  launched[i]=-1;
  if(screens[i]!=null){screens[i].release();screens[i]=null;}
 }
 protected synchronized boolean onTransact(int op,Parcel in,Parcel out,int flags)throws RemoteException{
  if(op==16777115){for(int i=0;i<screens.length;i++)release(i);System.exit(0);}
  if(op<1||op>PanelLease.RESET&&op!=DailyFinish.STOP_OWNER&&op!=GAME_ABSENT)return super.onTransact(op,in,out,flags);
  long ident=Binder.clearCallingIdentity();
  try{
   int i=in.readInt();
   if(i<0||i>=screens.length)throw new IllegalArgumentException("无效实例");
   String result="";
   if(op==GAME_ABSENT){
    result=in.dataAvail()==4&&screens[i]==null?absent(i,in.readInt()):"unknown";
   }else if(op==DailyFinish.STOP_OWNER){
    result=i==0&&in.dataAvail()==8?String.valueOf(DailyGameStop.stopOwner(this,launched,
      in.readInt(),in.readInt(),Bridge::run)):"0";
   }else if(op>=PanelLease.BEGIN){
    if((i!=0&&(op!=PanelLease.PROBE||i!=1))||in.dataAvail()!=16)throw new IOException("无效关屏请求");
    int nonce=in.readInt(),first=in.readInt(),second=in.readInt(),issued=in.readInt();
    if(op!=PanelLease.END&&op!=PanelLease.RESET&&(first!=targetScreen(0)||second!=targetScreen(1)||first==second))
     throw new IOException("两个画面已变化");
    panel.change(op,nonce,issued);
    if(op==PanelLease.PROBE){
     if(launched[0]>=0||launched[1]>=0)throw new IOException("自检仅允许测试屏");
     run("/system/bin/input","-d",""+targetScreen(i),"tap","640","360");
    }
   }else if(op==8){
    // Only the daily pair. The caller releases successful displays separately via op 4.
    result=i==0&&in.dataAvail()==16?String.valueOf(DailyGameStop.stop(this,launched,
     in.readInt(),in.readInt(),in.readInt(),in.readInt(),Bridge::run)):"0";
   }else if(op==7){
    if(in.dataAvail()==0)result=screens[i]!=null&&launched[i]>=0&&gameVisible(launched[i])?"1":"0";
    else if(in.dataAvail()==8&&in.readInt()==targetScreen(i)&&launched[i]>=0&&in.readInt()==launched[i])
     result=stopped(launched[i])?"absent":"unknown";
    else throw new IOException("启动实例已变化");
   }
   else if(op==6)result=inventory();
   else if(op==1){
    if(screens[i]!=null)throw new IllegalStateException("实例正在运行");
    Surface s=Surface.CREATOR.createFromParcel(in);
    try{result=""+create(i,s);}finally{s.release();}
   }else if(op==2)result=launch(i,in.readInt(),in.readInt());
   else if(op==3||op==5){
    int d=targetScreen(i);
    int x=in.readInt(),y=in.readInt();
    int endX=x,endY=y,duration=0;
    if(op==5){endX=in.readInt();endY=in.readInt();duration=in.readInt();}
    // Manual preview carries no frame. Automation always names its display and
    // frame expiry. Login, invitation and challenge also carry a hard deadline.
    int bytes=in.dataAvail();
    if(bytes!=0){
     if((bytes!=16&&(bytes!=24||op!=3))||in.readInt()!=d||launched[i]<0||
        x<0||x>=1280||y<0||y>=720||endX<0||endX>=1280||endY<0||endY>=720)
      throw new IOException("目标画面已变化");
     long until=bytes==24?BattleLimit.absolute(in.readInt(),in.readInt()):Long.MAX_VALUE;
     int issued=in.readInt();
     long expiry=BattleLimit.absolute(in.readInt(),in.readInt());
     long now=SystemClock.elapsedRealtime();
     if(!BattleLimit.allows(now,until))result="expired";
     else if(!PanelPolicy.fresh(issued,now)||now>=expiry)result="stale";
    }
    if(result.isEmpty()){
     if(op==3)run("/system/bin/input","-d",""+d,"tap",""+x,""+y);
     else run("/system/bin/input","-d",""+d,"swipe",""+x,""+y,""+endX,""+endY,""+duration);
     if(bytes!=0)result="sent";
    }
   }else release(i);
   out.writeNoException();out.writeString(result);
  }catch(Throwable e){android.util.Log.e(Main.TAG,"bridge",e);out.writeException(new IllegalStateException(e.toString()));}
  finally{Binder.restoreCallingIdentity(ident);}
  return true;
 }
}
