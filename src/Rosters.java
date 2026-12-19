package dev.y700.duallab;

import android.os.SystemClock;
import android.util.Log;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/** Only the numbered diamond on a complete card identifies its absolute position. */
final class Rosters {
 private static final String[] DIGITS=new String[RunPlan.MAX_NUMBER+1];
 static {for(int i=1;i<DIGITS.length;i++)DIGITS[i]="PRESET_NUM"+i;}
 private int moves,changes,slides,reads;
 private int center=-1,pending=-1,pendingTab,pendingNumber;
 private long observedAt;
 int center(){return center;}

 private static Vision.Icon template(Vision v,int n){
  Vision.Icon icon=n>0&&n<DIGITS.length?v.icons.get(DIGITS[n]):null;
  return icon!=null&&icon.rgb.channels()==1&&icon.rgb.cols()==9&&icon.rgb.rows()==13?icon:null;
 }
 // Scroll positions land between pixels. Match at half-pixel intervals within
 // the diamond, never across the team name or another row.
 private static int digit(Vision v,int y){
  Mat patch=v.gray().submat(y-8,y+9,570,585),area=new Mat(),ref=new Mat();
  try{
   Imgproc.resize(patch,area,new Size(30,34));
   Size size=new Size(18,26);
   double best=0,second=0,minimum=1;
   int result=0;
   for(int n=1;n<DIGITS.length;n++){
    Vision.Icon icon=template(v,n);if(icon==null)continue;
    Imgproc.resize(icon.rgb,ref,size);
    Imgproc.matchTemplate(area,ref,v.scores,Imgproc.TM_CCOEFF_NORMED);
    Core.MinMaxLocResult score=Core.minMaxLoc(v.scores);
    if(score.maxVal>best){
     second=best;best=score.maxVal;minimum=Math.max(.87,icon.min);
     result=score.maxLoc.x>=2&&score.maxLoc.x<=10?n:0;
    }else second=Math.max(second,score.maxVal);
   }
   return best>=minimum&&best-second>=.08?result:0;
  }finally{patch.release();area.release();ref.release();}
 }

 private static final class Page {
  int first,last,target=-1;
  boolean conflict;
  Page(Vision v,int wanted){
   int previousY=0;
   for(int y:v.presetRows()){
    // The card snapshot spans y-11 to y+62. Ignore clipped edge rows.
    if(y<169||y>405)continue;
    int n=digit(v,y);if(n==0)continue;
    // Spacing is only a veto. Never infer an unreadable number from its neighbors.
    if(last>0&&(n<=last||Math.abs(y-previousY-96*(n-last))>3)){
     conflict=true;target=-1;return;
    }
    if(first==0)first=n;
    if(n==wanted)target=y;
    last=n;previousY=y;
   }
   // Require a second legible diamond for a scrolled list. The original fixed
   // anchors still cover short lists with a single complete row at the top.
   if(target>=0&&first==last&&!v.presetNumber(target,wanted))target=-1;
  }
 }

 static boolean verified(Vision v,int y,int absolute){
  return y>=169&&y<=405&&template(v,absolute)!=null&&v.presetTop()
    &&new Page(v,absolute).target==y;
 }

 boolean ready(Preparation prep,int i,long now,int tab,int number)throws Exception{
  Tasks t=prep.t;
  Vision v=t.v;
  String who=Battle.SIDES[i]+" · ";
  center=-1;
  if(!t.fresh()||!prep.accepts(i)){pending=-1;return false;}
  if(tab<1||tab>RunPlan.MAX_TAB||number<1||number>RunPlan.MAX_NUMBER){
   prep.hold(who+"分组或队伍编号超出范围，未换装",false);return false;
  }
  if(template(v,number)==null){prep.hold(who+"缺少第 "+number+" 队的编号模板，未换装",false);return false;}
  if(!v.presetTop()){
   pending=-1;
   if(!v.picker()||moves>=3){prep.hold(who+"未找到默认分组，未按可见顺序换装",false);return false;}
   if(prep.slide(i,470,232,480,470)){moves++;prep.waitUntil[i]=SystemClock.elapsedRealtime()+600;}
   return false;
  }
  if(v.group(false)!=tab-1){
   pending=-1;
   if(changes>=2){prep.hold(who+"无法选中第 "+tab+" 组",false);return false;}
   if(prep.press(i,470,181+51*(tab-1))){changes++;prep.waitUntil[i]=now+820;}
   return false;
  }
  Page page=new Page(v,number);
  if(page.target>0){
   reads=0;
   if(pending!=page.target||pendingTab!=tab||pendingNumber!=number||now-observedAt>1650){
    pending=page.target;pendingTab=tab;pendingNumber=number;observedAt=now;
    prep.waitUntil[i]=now+150;return false;
   }
   if(now-observedAt<150)return false;
   center=page.target;
   Log.i("DualLab","prep side="+i+" tab="+tab+" number="+number+" center="+center+" verified");
   return true;
  }
  pending=-1;
  if(page.conflict||page.first==0||number>=page.first&&number<=page.last){
   if(++reads>=3)prep.hold(who+"无法确认第 "+number+" 队的编号，未换装",false);
   else prep.waitUntil[i]=now+220;
   return false;
  }
  reads=0;
  if(slides>=5){prep.hold(who+"未找到完整的第 "+number+" 队，未换装",false);return false;}
  boolean later=number>page.last;
  int gap=later?number-page.last:page.first-number;
  int distance=gap==1?96:180;
  int from=later?400:210,to=later?from-distance:from+distance;
  if(prep.slide(i,713,from,to,430)){slides++;prep.waitUntil[i]=SystemClock.elapsedRealtime()+650;}
  return false;
 }
}
