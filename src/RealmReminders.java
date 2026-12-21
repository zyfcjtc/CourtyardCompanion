package dev.y700.duallab;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.List;

/** An alarm can only post a notification. No service or game is started by this receiver. */
public final class RealmReminders extends BroadcastReceiver {
 private static final String CHANNEL="realm_due",PREFS="realm_due_v1";
 // Alarms survive the upgrade. Older one-action clicks cannot start a broader check.
 private static final String DUE="dev.y700.duallab.REALM_DUE";
 static final String CHECK="dev.y700.duallab.REALM_CHECK";
 private static final int ID=41;
 private static final String FAILURE="realm_failure";
 private static final int FAILURE_ID=42;
 private static SharedPreferences db(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 private static int boot(Context c){
  try{return Settings.Global.getInt(c.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
  catch(SecurityException unavailable){return -1;}
 }
 private static long remaining(Context c,RealmDue d){
  return d.remaining(System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot(c));
 }
 static boolean enabled(Context c){return enabled(c,CHANNEL);}
 static boolean failureEnabled(Context c){return enabled(c,FAILURE);}
 private static boolean enabled(Context c,String channel){
  try{
   NotificationManager n=c.getSystemService(NotificationManager.class);
   NotificationChannel ch=n.getNotificationChannel(channel);
   return n.areNotificationsEnabled()&&(ch==null||ch.getImportance()!=NotificationManager.IMPORTANCE_NONE);
  }catch(RuntimeException e){return false;}
 }
 // A channel must exist to be manageable from the system settings. Recreating
 // a channel can also restore a prior opt-out, so check the result.
 static boolean prepareFailureChannel(Main a){
  if(a.uiPreview||a.disposed)return false;
  try{
   NotificationManager n=a.getSystemService(NotificationManager.class);
   n.createNotificationChannel(new NotificationChannel(FAILURE,"结界异常",NotificationManager.IMPORTANCE_DEFAULT));
   NotificationChannel ch=n.getNotificationChannel(FAILURE);
   return n.areNotificationsEnabled()&&ch!=null&&ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
  }catch(RuntimeException e){return false;}
 }
 // Status only. Never share a renewal token, alarm slot or action with a failure.
 static boolean failure(Main a,int side,String job,String reason,boolean continued){
  if(!prepareFailureChannel(a))return false;
  try{
   NotificationManager n=a.getSystemService(NotificationManager.class);
   String title=(side==0?"本体 · ":side==1?"分身 · ":"")+job+"异常";
   String text=(continued?"已回庭院，继续日常。":"任务已停止，请检查游戏画面。")+reason;
   Intent open=new Intent(a,Main.class).setAction(Keep.CONSOLE)
     .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   PendingIntent console=PendingIntent.getActivity(a,FAILURE_ID,open,PendingIntent.FLAG_IMMUTABLE);
   Notification alert=new Notification.Builder(a,FAILURE)
     .setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle(title).setContentText(text)
     .setStyle(new Notification.BigTextStyle().bigText(text)).setVisibility(Notification.VISIBILITY_PRIVATE)
     .setCategory(Notification.CATEGORY_ERROR).setContentIntent(console).setAutoCancel(true).build();
   n.notify(FAILURE+"."+side,FAILURE_ID,alert);
   return true;
  }catch(RuntimeException e){return false;}
 }
 private static RealmDue read(Context c,String key){
  if(key==null||key.length()>70)return null;
  RealmDue d=RealmDue.decode(db(c).getString(key,null));
  return d!=null&&key.equals(d.key())?d:null;
 }
 // The identifier separates plans, accounts and actions. Keep the secret out of
 // the action, identifier and URI, including when Main is launched from recents.
 private static PendingIntent pending(Context c,String key,String nonce,boolean click){
  Intent i=new Intent(c,click?Main.class:RealmReminders.class)
    .setAction(click?CHECK:DUE).setIdentifier(key);
  int flags=PendingIntent.FLAG_IMMUTABLE;
  if(nonce==null)flags|=PendingIntent.FLAG_NO_CREATE;
  else{i.putExtra("nonce",nonce);flags|=PendingIntent.FLAG_CANCEL_CURRENT;}
  if(!click)return PendingIntent.getBroadcast(c,ID,i,flags);
  i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  return PendingIntent.getActivity(c,ID,i,flags|PendingIntent.FLAG_ONE_SHOT);
 }
 private static void clear(Context c,String key){
  db(c).edit().remove(key).apply();
  try{
   PendingIntent alarm=pending(c,key,null,false),click=pending(c,key,null,true);
   if(alarm!=null){c.getSystemService(AlarmManager.class).cancel(alarm);alarm.cancel();}
   if(click!=null)click.cancel();
   c.getSystemService(NotificationManager.class).cancel(key,ID);
  }catch(RuntimeException ignored){} // A lingering intent no longer has a matching record.
 }
 static synchronized void cancel(Context c,String id,int side,boolean foster){
  clear(c,RealmDue.key(id,side,foster));
 }
 static synchronized void cancel(Context c,String id){
  for(String key:db(c).getAll().keySet())if(key.startsWith(id+"."))clear(c,key);
 }
 static synchronized void cancelAll(Context c){
  for(String key:db(c).getAll().keySet())clear(c,key);
 }
 private static void arm(Context c,RealmDue d,long left){
  c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
    SystemClock.elapsedRealtime()+Math.max(0,left),pending(c,d.key(),d.nonce,false));
 }
 // A card check can borrow the same account's due foster evidence, never consume it.
 static synchronized RealmDue fixedDue(Main a,RealmDue request){
  if(request.foster)return request.hasPortrait()?request:null;
  RealmDue d=read(a,RealmDue.key(request.planId,request.side,true));
  if(!request.sameAccount(d)||!d.hasPortrait())return null;
  long left=remaining(a,d);
  return left<=0&&!d.expired(left)?d:null;
 }
 static synchronized boolean schedule(Context c,RunPlan p,int side,String nickname,String peer,boolean foster,
                                      long remainingMs,String portrait){
  if(p==null||side<0||side>1)return false;
  String key=RealmDue.key(p.id,side,foster);
  try{
   boolean fixed=foster&&p.realm.side(side).position!=0;
   RealmDue prior=fixed?read(c,key):null;
   clear(c,key);
   if(!enabled(c))return false;
   RealmDue d=RealmDue.create(p,side,nickname,peer,foster,remainingMs,
     System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot(c));
   if(fixed)d=d.bindPortrait(portrait,prior);
   if(!db(c).edit().putString(key,d.encode()).commit()){clear(c,key);return false;}
   arm(c,d,remaining(c,d));return true;
  }catch(RuntimeException e){clear(c,key);return false;}
 }
 private static boolean current(List<RunPlan> plans,RealmDue d){
  RealmDue posted=d.posted?d:d.delivered();
  for(RunPlan p:plans)if(posted.authorizes(p))return true;
  return false;
 }
 // Re-arm after a reboot on the next manual launch. No boot or exact-alarm permission.
 static synchronized void restore(Main a){
  if(a.uiPreview||db(a).getAll().isEmpty())return;
  List<RunPlan> plans=a.plans.db.all();
  for(String key:db(a).getAll().keySet()){
   try{
    RealmDue d=read(a,key);
    if(d==null||!enabled(a)||!current(plans,d)){clear(a,key);continue;}
    long left=remaining(a,d);
    if(d.expired(left))clear(a,key);
    else if(!d.posted)arm(a,d,left);
   }catch(RuntimeException e){clear(a,key);}
  }
 }
 @Override public void onReceive(Context c,Intent i){
  if(i==null||!DUE.equals(i.getAction()))return;
  synchronized(RealmReminders.class){
   String key=i.getIdentifier();
   try{
    RealmDue d=read(c,key);
    if(d==null||d.posted||!d.nonce.equals(i.getStringExtra("nonce")))return;
    long left=remaining(c,d);
    if(d.expired(left)||!enabled(c)){clear(c,key);return;}
    if(left>0){arm(c,d,left);return;}
    if(!d.ready(i.getStringExtra("nonce"),left))return;
    if(!post(c,d.delivered(),left))clear(c,key);
   }catch(RuntimeException failed){if(key!=null)clear(c,key);}
  }
 }
 private static boolean post(Context c,RealmDue d,long left){
  String key=d.key();
  NotificationManager n=c.getSystemService(NotificationManager.class);
  n.createNotificationChannel(new NotificationChannel(CHANNEL,"结界到期提醒",NotificationManager.IMPORTANCE_DEFAULT));
  Notification.Builder b=new Notification.Builder(c,CHANNEL)
   .setSmallIcon(android.R.drawable.ic_popup_reminder)
   .setContentTitle((d.side==0?"本体":"分身")+(d.foster?"寄养预计已到期":"结界卡预计已到期"))
   .setContentText("点此执行该账号已开启的结界任务")
   .setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_REMINDER)
   .setAutoCancel(false).setOnlyAlertOnce(true).setTimeoutAfter(RealmDue.WINDOW+left);
  PendingIntent click=pending(c,key,d.nonce,true);
  b.setContentIntent(click).addAction(new Notification.Action.Builder(null,"检查"+Battle.SIDES[d.side]+"结界",click)
    .setAuthenticationRequired(true).build());
  if(!db(c).edit().putString(key,d.encode()).commit())return false;
  n.notify(key,ID,b.build());
  return true;
 }
 // Main is exported. Only the immutable notification intent can supply a live nonce.
 // The caller must also verify the saved plan and the current character before acting.
 static synchronized RealmDue consume(Main a,Intent i){
  if(i==null||!CHECK.equals(i.getAction())||a.uiPreview||
     (i.getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)!=0)return null;
  try{
   String key=i.getIdentifier();
   RealmDue d=read(a,key);
   if(d==null||!enabled(a))return null;
   long left=remaining(a,d);
   if(!d.canRenew(i.getStringExtra("nonce"),left))return null;
   if(!current(a.plans.db.all(),d)){clear(a,key);return null;}
   // Consume the tap, not the reminder. Rebind both notification actions
   // before asynchronous checks, without extending the original deadline.
   RealmDue ticket=d.retry();
   try{
    if(!post(a,ticket,left))return null;
   }catch(RuntimeException failed){
    // One alarm-only retry if the notification service rejected the replacement.
    // onReceive never launches a game or repeats a failed delivery.
    RealmDue alarm=ticket.rearm();
    if(enabled(a)&&db(a).edit().putString(key,alarm.encode()).commit())arm(a,alarm,3000);
    return null;
   }
   return a.visible&&!a.disposed&&!a.isFinishing()&&!a.isDestroyed()&&a.interactiveUnlocked()?ticket:null;
  }catch(RuntimeException untrusted){return null;}
 }
 // Only the latest tap may hand off to login. A newer timer with the
 // same key must survive a stale probe, even when the plan is unchanged.
 static synchronized boolean pendingRetry(Main a,RealmDue ticket){
  RealmDue current=read(a,ticket.key());
  return current!=null&&current.canRenew(ticket.nonce,remaining(a,current))&&enabled(a);
 }
 static synchronized boolean launch(Main a,RealmDue ticket){
  if(!pendingRetry(a,ticket)||!a.plans.renew(ticket))return false;
  clear(a,ticket.key());
  return true;
 }
}
