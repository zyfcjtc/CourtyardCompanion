package dev.y700.duallab;
import android.app.*;
import android.content.*;
import android.os.*;
import java.lang.ref.WeakReference;
import java.util.UUID;

public class Keep extends Service{
 static final String CONSOLE="dev.y700.duallab.OPEN_CONSOLE";
 private static final String CHANNEL="dual";
 private static final int ID=7;
 // Activity, service and notification callbacks all run on the main thread.
 private static WeakReference<Main> attached=new WeakReference<>(null);
 private static WeakReference<Keep> running=new WeakReference<>(null);
 private WeakReference<Main> session;
 private int serial;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private NotificationManager notifications;
 private PendingIntent console,end;
 private String action,last;
 private long nextUpdate;
 private boolean queued;

 static void attach(Main owner){
  if(attached.get()!=owner)attached=new WeakReference<>(owner);
 }
 static void detach(Main owner){
  if(attached.get()!=owner)return;
  attached.clear();
  Keep s=running.get();
  if(s!=null&&s.session==attached){s.release();s.stopSelf();}
 }
 static void update(Main owner){
  Keep s=running.get();
  if(owner==null||s==null||s.owner()!=owner)return;
  if(s.queued||s.status(owner).equals(s.last))return;
  s.queued=true;
  s.ui.postDelayed(s.refresh,Math.max(0,s.nextUpdate-SystemClock.uptimeMillis()));
 }
 private Main owner(){
  Main a=session==attached?attached.get():null;
  return a!=null&&a.active&&!a.closing&&!a.disposed&&a.queue==serial&&!a.isFinishing()&&!a.isDestroyed()?a:null;
 }
 private String status(Main a){return a.sessionTitle(true);}
 // Main is exported. Only a notification for this live session can request its dialog.
 static boolean requestsEnd(Main owner,String command){
  Keep s=running.get();
  return s!=null&&s.action!=null&&s.action.equals(command)&&s.owner()==owner;
 }
 private PendingIntent open(int code,String command){
  return PendingIntent.getActivity(this,code,new Intent(this,Main.class).setAction(command)
    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_CANCEL_CURRENT);
 }
 private void controls(){
  console=open(0,CONSOLE);
  action=getPackageName()+".END."+UUID.randomUUID();
  end=open(1,action);
 }
 private void release(){
  ui.removeCallbacks(refresh);queued=false;
  action=null;
  if(console!=null){console.cancel();console=null;}
  if(end!=null){end.cancel();end=null;}
  session=null;last=null;
 }
 private Notification build(String phase){
  Notification.Builder b=new Notification.Builder(this,CHANNEL)
    .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle(getApplicationInfo().loadLabel(getPackageManager()))
    .setContentText(phase).setCategory(Notification.CATEGORY_SERVICE)
    .setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false)
    .setVisibility(Notification.VISIBILITY_PRIVATE)
    .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
  if(console!=null)b.setContentIntent(console)
    .addAction(new Notification.Action.Builder(null,"返回助手",console).build())
    .addAction(new Notification.Action.Builder(null,"全部结束",end).build());
  return b.build();
 }
 private boolean enabled(){
  try{return notifications.areNotificationsEnabled();}
  catch(SecurityException denied){return false;}
 }
 // At most one pending update. Idle sessions and denied permissions never start a timer loop.
 private final Runnable refresh=()->{
  queued=false;
  Main a=owner();if(a==null)return;
  String next=status(a);if(next.equals(last))return;
  nextUpdate=SystemClock.uptimeMillis()+1500;
  if(!enabled()){last=null;return;}
  try{
   notifications.notify(ID,build(next));last=next;
  }catch(SecurityException denied){last=null;}
 };
 public void onCreate(){
  super.onCreate();running=new WeakReference<>(this);
  notifications=getSystemService(NotificationManager.class);
  notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"助手运行状态",NotificationManager.IMPORTANCE_LOW));
 }
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int f,int n){
  if(owner()!=null)return START_NOT_STICKY;
  release();
  session=attached;Main a=attached.get();
  if(a!=null)serial=a.queue;
  a=owner();
  if(a!=null)controls();
  String phase=a==null?"正在结束所有画面":status(a);
  // Promotion is still required if notification permission has been declined.
  startForeground(ID,build(phase));
  if(a==null)stopSelf(n);
  else{
   nextUpdate=SystemClock.uptimeMillis()+1500;
   if(enabled())last=phase;
  }
  return START_NOT_STICKY;
 }
 public void onDestroy(){
  if(running.get()==this)running.clear();
  release();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
 }
}
