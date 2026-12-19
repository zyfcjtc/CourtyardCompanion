package dev.y700.duallab;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Base64;
import android.widget.ImageView;
import java.nio.ByteBuffer;
import java.util.ArrayList;

/** User-taught title button only. No account fields, password entry, or challenge handling. */
final class EntryLogin {
 final Main a;
 final SharedPreferences prefs;
 final LearnedButton[] buttons=new LearnedButton[Instances.LIMIT];
 final boolean[] sent=new boolean[Instances.LIMIT];
 final EntryAnchors.ServerLabel[] servers=new EntryAnchors.ServerLabel[Instances.LIMIT];
 volatile int mask,epoch,teach=-1,preview=-1;
 volatile int x,y;
 private volatile int failedEpoch=-1;
 volatile long deadline;
 EntryLogin(Main main){
  a=main;prefs=a.getSharedPreferences("entry",0);
 }
 boolean busy(){return mask!=0||teach>=0||preview>=0;}
 boolean needs(int i){return epoch!=failedEpoch&&a.active&&a.visible&&(mask&(1<<i))!=0&&SystemClock.elapsedRealtime()<deadline;}
 void cancel(){
  boolean reading=busy();
  epoch++;mask=0;teach=preview=-1;
  java.util.Arrays.fill(servers,null);
  if(reading)a.frames.releaseIfIdle();
 }
 void clear(){cancel();prefs.edit().clear().apply();}
 String key(int i){return "button."+a.slots[i].user;}
 LearnedButton read(int i){
  try{return LearnedButton.decode(Base64.decode(prefs.getString(key(i),""),Base64.NO_WRAP));}
  catch(IllegalArgumentException ex){return null;}
 }
 void menu(){
  if(busy()){cancel();a.note("已取消入口操作",RunSteps.Notice.LOGIN_STOPPED);return;}
  ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
  int saved=0;
  for(Main.Slot s:a.slots)if(s.id>=0){
   int i=s.i;String name=a.dashboard.instance(i);
   if(read(i)!=null){
    saved|=1<<i;labels.add(name+" · 进入游戏");actions.add(()->resume(1<<i));
   }
   labels.add(name+" · 学习「进入游戏」按钮");actions.add(()->learn(i));
  }
  if(Integer.bitCount(saved)>1){
   int group=saved;labels.add(0,"全部已学习的实例 · 进入游戏");actions.add(0,()->resume(group));
  }
  new AlertDialog.Builder(a).setTitle("使用游戏已登录的账号").setItems(labels.toArray(new String[0]),(d,n)->actions.get(n).run()).setNegativeButton("取消",null).show();
 }
 void begin(String label){
  cancel();int token=epoch;deadline=SystemClock.elapsedRealtime()+25000;
  a.note(label,RunSteps.Notice.IDLE);
  a.ui.postDelayed(()->{if(epoch==token&&busy()){cancel();a.note("入口识别已超时，请手动登录或重新学习",RunSteps.Notice.LOGIN_TIMEOUT);}},25000);
 }
 void learn(int i){
  begin("请在"+a.dashboard.instance(i)+"画面内点「进入游戏」文字中心。只预览按钮，请勿点账号或密码。");
  teach=i;
 }
 boolean onTap(int i,int px,int py){
  if(!busy())return false;
  if(i!=teach){cancel();a.note("已取消入口操作，本次触摸未发送",RunSteps.Notice.LOGIN_STOPPED);return true;}
  if(!EntryAnchors.enterPoint(px,py)){cancel();a.note("请在标题页点底部中央的「进入游戏」文字");return true;}
  teach=-1;preview=i;x=px;y=py;mask=1<<i;return true;
 }
 void resume(int selected){
  if(a.bot!=null&&a.bot.running||!a.visible||!a.active)return;
  begin("在前台等待各自的默认区服加载完成，再点「进入游戏」。选角和验证请手动完成。");
  int use=0;
  for(Main.Slot s:a.slots)if(s.id>=0&&(selected&(1<<s.i))!=0){
   buttons[s.i]=read(s.i);servers[s.i]=new EntryAnchors.ServerLabel();sent[s.i]=false;
   if(buttons[s.i]!=null)use|=1<<s.i;
  }
  mask=use;if(mask==0){cancel();a.note("请先学习入口按钮");}
 }
 void frame(int i,ByteBuffer frame,long now,int token){
  try{
   if(!valid(i,token,now))return;
   if(preview==i){
    LearnedButton b=LearnedButton.teach(frame,x,y);
    a.ui.post(()->{if(valid(i,token,now)){cancel();show(i,b);}});
    return;
   }
   EntryAnchors.ServerLabel server=servers[i];
   int screen=a.slots[i].id;
   int[] hit=buttons[i].find(frame);
   if(!valid(i,token,now)||server==null||!server.learned(frame,hit,now))return;
   if(!valid(i,token,now)||sent[i])return;
   long until=deadline,expiry=now+1200;
   String result=a.checked(()->valid(i,token,now)&&servers[i]==server&&a.slots[i].id==screen,
       3,i,hit[0],hit[1],screen,(int)(until>>>32),(int)until,(int)SystemClock.elapsedRealtime(),
       (int)(expiry>>>32),(int)expiry);
   if("stale".equals(result)||"expired".equals(result)){server.reset();return;}
   if(!"sent".equals(result)){fail(token,"未确认登录操作，已停止");return;}
   if(epoch!=token)return;
   sent[i]=true;
   a.ui.post(()->{
    if(epoch!=token)return;
    int remaining=mask&~(1<<i);
    if(remaining==0){cancel();a.note("已点进入游戏，请在游戏内确认角色或验证",RunSteps.Notice.WAIT);}
    else mask=remaining;
   });
  }catch(Exception e){
   android.util.Log.w("DualLab","entry button failed",e);
   fail(token,"入口操作未确认，请手动检查游戏画面");
  }
 }
 void fail(int token,String message){
  if(epoch!=token||failedEpoch==token)return;
  failedEpoch=token;
  a.ui.post(()->{if(epoch==token){cancel();a.note(message,RunSteps.Notice.WAIT);}});
 }
 boolean valid(int i,int token,long now){
  long time=SystemClock.elapsedRealtime();
  return epoch==token&&failedEpoch!=token&&a.active&&a.visible&&a.slots[i].id>=0&&(mask&(1<<i))!=0&&time<deadline&&time-now<1200;
 }
 void show(int i,LearnedButton b){
  int w=LearnedButton.W,h=LearnedButton.H;
  int[] colors=new int[w*h];
  for(int j=0;j<colors.length;j++)colors[j]=0xff000000|(b.gray[j]&255)*0x010101;
  Bitmap image=Bitmap.createBitmap(colors,w,h,Bitmap.Config.ARGB_8888);
  ImageView iv=new ImageView(a);iv.setImageBitmap(image);iv.setMinimumHeight(180);iv.setAdjustViewBounds(true);
  new AlertDialog.Builder(a).setTitle("确认只包含「进入游戏」按钮？").setView(iv)
    .setMessage("仅在此设备为该实例保存灰度小图。若含个人信息或并非入口按钮，请取消。")
    .setPositiveButton("保存",(d,n)->{prefs.edit().putString(key(i),Base64.encodeToString(b.encode(),Base64.NO_WRAP)).apply();a.note("入口已保存。在「实例与登录」中使用。");})
    .setNegativeButton("取消",null).show();
 }
}
