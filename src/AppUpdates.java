package dev.y700.duallab;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.util.Log;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.*;

/** One foreground activity owns the dialog. Network and APK checks never run on its UI thread. */
final class AppUpdates {
 private final Main a;
 private final String current;
 private final SharedPreferences prefs;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Runnable startup=this::automatic;
 private AlertDialog dialog;
 private TextView status,notes;
 private ProgressBar progress;
 private boolean checking,returning;
 private volatile int operation;
 private UpdateRelease release,pending;

 AppUpdates(Main a,String version){
  this.a=a;current=version;prefs=a.getSharedPreferences("app_updates",0);
 }
 void schedule(){
  if(a.uiPreview)return;
  a.ui.removeCallbacks(startup);
  if(!checking&&dialog==null&&(pending!=null||due()))a.ui.postDelayed(startup,1500);
 }
 private boolean due(){return UpdateRelease.due(System.currentTimeMillis(),prefs.getLong("last_check",0));}
 private boolean idle(){
  return a.visible&&!a.isFinishing()&&!a.isDestroyed()&&!a.active&&!a.plans.blocked()&&
    !a.panelRun.running()&&a.interactiveUnlocked();
 }
 private void automatic(){
  if(!idle()||!a.hasWindowFocus()||dialog!=null||checking)return;
  if(a.hub.tab!=Hub.HOME&&a.hub.tab!=Hub.OPTIONS)return;
  if(due())query();
  else if(pending!=null){open();offer(pending);}
 }
 void check(){
  if(a.uiPreview){a.plans.toast("界面预览不检查应用更新");return;}
  if(a.disposed||dialog!=null)return;
  open();
  if(!checking)query();
 }
 private void query(){
  int id=operation;
  pending=null;checking=true;
  prefs.edit().putLong("last_check",System.currentTimeMillis()).apply();
  if(dialog!=null)display("检查应用更新","正在检查应用版本…",null,null);
  worker.execute(()->{
   try{
    String json=UpdateDownload.metadata(UpdateDownload.LATEST);
    UpdateRelease found=UpdateJson.parse(json,current);
    a.ui.post(()->result(id,found,json==null?"还没有正式发布的版本":"应用已是最新版本  "+current+(a.hot.enabled()?"。识图素材请单独检查。":""),false));
   }catch(IOException|RuntimeException e){
    a.ui.post(()->result(id,null,"无法获取有效版本信息，请检查网络或稍后重试。",true));
   }
  });
 }
 private void result(int id,UpdateRelease found,String message,boolean failed){
  checking=false;
  if(a.disposed)return;
  Log.i("CompanionUpdate",failed?"check failed":found==null?"no update":"update available");
  if(dialog==null){
   // A closed manual check must never reopen itself.
   if(id==operation&&found!=null){pending=found;automatic();}
   return;
  }
  if(!dialog.isShowing())return;
  if(found==null){
   display("检查应用更新",message,failed?"重试":null,this::query);
   return;
  }
  offer(found);
 }
 private void offer(UpdateRelease found){
  pending=null;release=found;
  notes.setText(found.notes);
  notes.setVisibility(found.notes.isEmpty()?View.GONE:View.VISIBLE);
  display("发现新版本 "+found.version,String.format(Locale.ROOT,"当前 %s  ·  %.1f MB",current,found.size/1048576.0),
    "下载更新",()->download(false));
 }
 private void open(){
  Hub h=a.hub;
  LinearLayout box=h.col();h.pad(box,24,12);
  status=h.text("正在检查应用版本…",16,Hub.WHITE);
  box.addView(status);
  progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
  progress.setMax(100);progress.setVisibility(View.GONE);
  box.addView(progress,-1,-2);
  notes=h.text("",15,Hub.MUTED);notes.setVisibility(View.GONE);
  notes.setPadding(0,h.dp(14),0,0);
  box.addView(notes);
  ScrollView body=new ScrollView(a);body.addView(box);
  AlertDialog d=new AlertDialog.Builder(a).setTitle("检查应用更新").setView(body)
    .setNegativeButton("关闭",null).setPositiveButton("下载更新",null).create();
  dialog=d;
  d.setOnDismissListener(x->{
   if(dialog==d){operation++;returning=false;dialog=null;release=null;notes=status=null;progress=null;}
  });
  d.show();
  d.getButton(AlertDialog.BUTTON_POSITIVE).setVisibility(View.GONE);
  d.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Hub.MUTED);
 }
 private void display(String title,String message,String action,Runnable click){
  dialog.setTitle(title);status.setText(message);progress.setVisibility(View.GONE);
  dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(action==null?"关闭":"稍后");
  Button next=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
  next.setVisibility(action==null?View.GONE:View.VISIBLE);
  next.setTextColor(Hub.MINT);next.setText(action);
  next.setOnClickListener(v->{if(click!=null)click.run();});
 }
 private boolean showing(int id){
  return id==operation&&!a.disposed&&dialog!=null&&dialog.isShowing();
 }
 private void download(boolean install){
  int id=++operation;
  UpdateRelease r=release;
  display("更新至 "+r.version,install?"正在复核安装包…":"正在准备下载…",null,null);
  dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(install?"取消":"暂停");
  progress.setVisibility(View.VISIBLE);progress.setProgress(0);
  worker.execute(()->{
   boolean verifying=false;
   try{
    File directory=new File(a.getCacheDir(),"updates");
    UpdateDownload.Progress report=new UpdateDownload.Progress(){
     int previous=-1;
     public boolean update(long bytes,long total){
      if(id!=operation)return false;
      int percent=(int)(100*bytes/total);
      if(previous!=percent){
       previous=percent;
       a.ui.post(()->{
        if(!showing(id))return;
        progress.setProgress(percent);
        status.setText(percent==100?"正在验证安装包和签名…":"正在下载  "+percent+"%");
       });
      }
      return true;
     }
    };
    File apk=install?UpdateDownload.recheck(directory,r.size,r.sha256):
      UpdateDownload.fetch(directory,r.url,r.size,r.sha256,report);
    if(id!=operation)return;
    verifying=true;
    UpdateInstaller.verify(a,apk,r.version);
    a.ui.post(()->{
     if(!showing(id))return;
     if(install)launch(apk);else ready();
    });
   }catch(IOException|RuntimeException e){
    String reason=verifying&&e instanceof IOException?e.getMessage():install?
      "缓存中的安装包已丢失或损坏，请重新下载。":"下载或完整性校验失败。请检查网络和存储空间，重试时会尝试续传。";
    a.ui.post(()->{
     if(!showing(id))return;
     display("更新未完成",reason,"重试",()->download(false));
    });
   }
  });
 }
 private void ready(){
  if(!idle()){
   display("已下载 "+release.version,"请先结束任务和游戏预览，再回到设置检查应用更新。",null,null);
  }else if(!UpdateInstaller.allowed(a)){
   display("允许安装更新","安装包已通过校验。请在系统设置中允许庭院小助手安装应用，返回后再确认安装。","前往设置",()->launch(null));
  }else{
   display("准备安装 "+release.version,"已验证安装包和签名。覆盖安装会保留方案、设置和历史记录。","安装更新",()->download(true));
  }
 }
 private void launch(File apk){
  if(!idle()||!dialog.getWindow().getDecorView().hasWindowFocus()){
   display("已暂缓安装","请在助手前台且没有任务或游戏预览时重试。","重试",this::ready);
   return;
  }
  try{
   if(apk==null){
    returning=true;UpdateInstaller.settings(a);
   }else if(UpdateInstaller.allowed(a)){
    UpdateInstaller.install(a,apk);dialog.dismiss();
   }else ready();
  }catch(RuntimeException e){
   returning=false;
   display("无法打开系统安装界面","请检查系统是否允许庭院小助手安装应用。","重试",this::ready);
  }
 }
 void resumed(){
  if(returning&&dialog!=null){returning=false;ready();}
 }
 void destroy(){
  operation++;a.ui.removeCallbacks(startup);worker.shutdownNow();
  if(dialog!=null)dialog.dismiss();
 }
}
