package dev.y700.duallab;
import android.content.*;
import android.hardware.display.*;
import android.os.*;
import android.view.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;
public class Bridge extends Binder {

 final int[] launched=new int[Instances.LIMIT];
 final VirtualDisplay[] screens=new VirtualDisplay[Instances.LIMIT];
 private Context base;
 public Bridge(){}
 public Bridge(Context ctx){base=ctx;}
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
  screens[i]=manager().createVirtualDisplay("DualLab-"+i,1280,720,240,s,flags);
  return screens[i].getDisplay().getDisplayId();
 }
 static String run(String... args)throws Exception{
  java.lang.Process p=new ProcessBuilder(args).redirectErrorStream(true).start();
  if(!p.waitFor(10,TimeUnit.SECONDS)){p.destroy();throw new IOException("执行超时");}
  BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()));
  StringBuilder result=new StringBuilder();
  for(String line;(line=r.readLine())!=null;)result.append(line).append("\n");
  String msg=result.toString();
  if(p.exitValue()!=0||msg.contains("Error:")||msg.contains("Exception"))throw new IOException("系统不支持该操作或权限不足");
  return msg;
 }
 int current() throws Exception{
  return Integer.parseInt(run("/system/bin/cmd","activity","get-current-user").trim());
 }
 int[] profiles(int owner){
  try{return Instances.profiles(owner,run("/system/bin/cmd","user","list","-v"));}
  catch(Exception unavailable){return new int[]{owner};}
 }
 String component(int user)throws Exception{
  return Instances.launcher(run("/system/bin/cmd","package","query-activities","--components","--user",String.valueOf(user),
    "-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p",Instances.GAME));
 }
 String inventory()throws Exception{
  int owner=current();StringBuilder result=new StringBuilder().append(owner).append(component(owner)==null?",0":",1");
  for(int user:profiles(owner))if(user!=owner){
   try{if(component(user)!=null)result.append(",").append(user);}catch(Exception unavailable){}
  }
  return result.toString();
 }
 boolean gameVisible(int user)throws Exception{
  String list=run("/system/bin/cmd","package","list","packages","-U","--user",String.valueOf(user),Instances.GAME);
  Matcher m=Pattern.compile("(?m)^package:"+Pattern.quote(Instances.GAME)+"\\s+uid:(\\d+)\\s*$").matcher(list);
  if(!m.find())return false;
  String state=run("/system/bin/cmd","activity","get-uid-state",m.group(1)).trim();
  return state.equals("2")||state.startsWith("2 (TOP)");
 }
 String launch(int i,boolean game,int user)throws Exception{
  int owner=current();
  String activity="dev.y700.duallab/.Pad";
  if(game){
   boolean allowed=false;
   for(int id:profiles(owner))if(id==user&&(i==0)==(user==owner))allowed=true;
   if(!allowed)throw new IOException("实例已变更，请重新检测");
   activity=component(user);
   if(activity==null)throw new IOException("未检测到唯一游戏入口");
  }else user=owner;
  String d=""+screens[i].getDisplay().getDisplayId();
  run("/system/bin/cmd","activity","start-activity","--user",String.valueOf(user),"--display",d,"-f","0x18000000",
    "-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-n",activity);
  launched[i]=game?user:-1;
  return "已发送启动请求";
 }
 void release(int i){if(screens[i]!=null){screens[i].release();screens[i]=null;}}
 protected synchronized boolean onTransact(int op,Parcel in,Parcel out,int flags)throws RemoteException{
  if(op==16777115){for(int i=0;i<screens.length;i++)release(i);System.exit(0);}
  if(op<1||op>7)return super.onTransact(op,in,out,flags);
  long ident=Binder.clearCallingIdentity();
  try{
   int i=in.readInt();
   if(i<0||i>=screens.length)throw new IllegalArgumentException("无效实例");
   String result="";
   if(op==7)result=screens[i]!=null&&launched[i]>=0&&gameVisible(launched[i])?"1":"0";
   else if(op==6)result=inventory();
   else if(op==1){
    if(screens[i]!=null)throw new IllegalStateException("实例正在运行");
    Surface s=Surface.CREATOR.createFromParcel(in);
    try{result=""+create(i,s);}finally{s.release();}
   }else if(op==2)result=launch(i,in.readInt()==1,in.readInt());
   else if(op==3){
    int d=screens[i].getDisplay().getDisplayId();
    run("/system/bin/input","-d",""+d,"tap",""+in.readInt(),""+in.readInt());
   }else if(op==5){
    int d=screens[i].getDisplay().getDisplayId();
    run("/system/bin/input","-d",""+d,"swipe",""+in.readInt(),""+in.readInt(),""+in.readInt(),""+in.readInt(),""+in.readInt());
   }else release(i);
   out.writeNoException();out.writeString(result);
  }catch(Throwable e){android.util.Log.e("DualLab","bridge",e);out.writeException(new IllegalStateException(e.toString()));}
  finally{Binder.restoreCallingIdentity(ident);}
  return true;
 }
}
