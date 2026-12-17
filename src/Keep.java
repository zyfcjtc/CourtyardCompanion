package dev.y700.duallab;
import android.app.*;
import android.content.*;
import android.os.*;
public class Keep extends Service{
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int f,int n){
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("dual","双屏运行",2));
  startForeground(7,new Notification.Builder(this,"dual").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("双屏实验室运行中").setContentText("点按返回控制台，可结束双屏").setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
  return START_NOT_STICKY;
 }
}
