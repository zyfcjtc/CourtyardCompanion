package dev.y700.duallab;
import android.content.res.AssetManager;
import android.graphics.*;
import java.io.*;
import java.util.*;
import java.nio.ByteBuffer;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.CvType;
import org.opencv.imgproc.Imgproc;
import org.opencv.android.Utils;
final class Vision {
 static { System.loadLibrary("opencv_java4"); }
 static class Icon { Mat rgb=new Mat();int x,y,w,h;double min; }
 final Map<String,Icon> icons=new HashMap<>();
 final Mat frame=new Mat(),gray=new Mat(),scores=new Mat();
 final Map<String,Point> hits=new HashMap<>();
 Vision(AssetManager assets)throws IOException{
  try(BufferedReader r=new BufferedReader(new InputStreamReader(assets.open("templates.txt")))){
   for(String line;(line=r.readLine())!=null;){
    String[] f=line.split(" +"),a=f[1].split(",");
    Icon b=new Icon();b.x=Integer.parseInt(a[0]);b.y=Integer.parseInt(a[1]);b.w=Integer.parseInt(a[2]);b.h=Integer.parseInt(a[3]);
    b.min=Math.max(.78,Double.parseDouble(f[2]));
    try(InputStream stream=assets.open(f[0]+".png")){
     Bitmap bmp=BitmapFactory.decodeStream(stream);Utils.bitmapToMat(bmp,b.rgb);bmp.recycle();
     Imgproc.cvtColor(b.rgb,b.rgb,Imgproc.COLOR_RGBA2RGB);
    }
    icons.put(f[0],b);
   }
  }
  try(DataInputStream d=new DataInputStream(new BufferedInputStream(assets.open("controls.dat")))){
   while(d.available()>0){
    String name=d.readUTF();
    int x=d.readInt(),y=d.readInt(),w=d.readInt(),h=d.readInt(),dx=d.readInt(),dy=d.readInt();
    Icon b=new Icon();b.min=d.readDouble();
    b.x=x-dx;b.y=y-dy;b.w=w+2*dx;b.h=h+2*dy;
    byte[] pixels=new byte[w*h];d.readFully(pixels);
    b.rgb.create(h,w,CvType.CV_8UC1);b.rgb.put(0,0,pixels);
    icons.put(name,b);
   }
  }
 }
 void load(ByteBuffer data){
  hits.clear();Mat src=new Mat(720,1280,CvType.CV_8UC4,data);
  Imgproc.cvtColor(src,frame,Imgproc.COLOR_RGBA2RGB);Core.flip(frame,frame,0);src.release();Imgproc.cvtColor(frame,gray,Imgproc.COLOR_RGB2GRAY);
 }
 Point find(String n){
  if(hits.containsKey(n))return hits.get(n);
  Icon b=icons.get(n);int x=Math.max(0,b.x-12),y=Math.max(0,b.y-12);
  int endX=Math.min(1280,b.x+b.w+12),endY=Math.min(720,b.y+b.h+12);
  if(n.equals("MAIN_GOTO_EXPLORATION_1")){x=470;y=65;endX=820;endY=240;}
  if(n.equals("MAIN_GOTO_MALL")||n.equals("MAIN_GOTO_FRIENDS")){x=160;y=570;endX=1250;endY=715;}
  Mat roi=(b.rgb.channels()==1?gray:frame).submat(y,endY,x,endX);
  Imgproc.matchTemplate(roi,b.rgb,scores,Imgproc.TM_CCOEFF_NORMED);
  Core.MinMaxLocResult r=Core.minMaxLoc(scores);
  Point p=r.maxVal>=b.min?new Point(x+(int)r.maxLoc.x+b.rgb.cols()/2,y+(int)r.maxLoc.y+b.rgb.rows()/2):null;
  if(n.equals("YARD_NOTE")&&p==null){
   Mat scaled=new Mat();
   for(double size:new double[]{.9,1.1,.8,1.2}){
    Imgproc.resize(b.rgb,scaled,new org.opencv.core.Size(),size,size,Imgproc.INTER_LINEAR);
    Imgproc.matchTemplate(roi,scaled,scores,Imgproc.TM_CCOEFF_NORMED);
    Core.MinMaxLocResult z=Core.minMaxLoc(scores);
    if(z.maxVal>=.82){p=new Point(x+(int)z.maxLoc.x+scaled.cols()/2,y+(int)z.maxLoc.y+scaled.rows()/2);break;}
   }
   scaled.release();
  }
  roi.release();hits.put(n,p);return p;
 }
 Bitmap snapshot(int x,int y,int w,int h){
  Mat area=frame.submat(y,y+h,x,x+w);
  Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  Utils.matToBitmap(area,bmp);area.release();return bmp;
 }
 boolean same(Bitmap ref,int x,int y){
  Mat raw=new Mat(),rgb=new Mat(),area=frame.submat(y,y+ref.getHeight(),x,x+ref.getWidth());
  try{
   Utils.bitmapToMat(ref,raw);Imgproc.cvtColor(raw,rgb,Imgproc.COLOR_RGBA2RGB);
   Imgproc.matchTemplate(area,rgb,scores,Imgproc.TM_CCOEFF_NORMED);
   return scores.get(0,0)[0]>.91;
  }finally{raw.release();rgb.release();area.release();}
 }
 boolean picked(int center){return outline(center,535,65);}
 boolean outline(int center,int left,int height){
  int n=0;
  for(int i=left-13;i<=left+16;i++)for(int k=center-12;k<center+height;k+=2){
   double[] c=frame.get(k,i);if(c!=null&&c[2]>160&&c[2]>c[0]+32&&c[2]>c[1]+44)n++;
  }
  return n>62;
 }
 boolean dungeon(){return has("BATTLE_LIST")&&has("TEAM_BTN","FORM_TEAM")&&has("FIGHT_BTN","OROCHI_FIRE");}
 int level(){
  for(int i=10;i<=13;i++){
   if(!has("TITLE_"+i,"OROCHI_CHECK_"+i))continue;
   // The normal snake title is shared by floors 1–10. Require the selected row too.
   if(i==10){Point p=find("TEN");if(p==null)continue;
    double[] c=frame.get(p.y,204);if(c[0]<90||c[0]-c[1]<40)continue;}
   return i;
  }
  return 0;
 }
 boolean picker(){return has("DEPLOY","SHORT")&&has("BATTLE_LIST");}
 Point rowButton(int y){
  Icon b=icons.get("SWAP");Mat area=gray.submat(y-21,y+22,861,918);
  Imgproc.matchTemplate(area,b.rgb,scores,Imgproc.TM_CCOEFF_NORMED);area.release();
  Core.MinMaxLocResult m=Core.minMaxLoc(scores);
  return m.maxVal>.75?new Point(873+(int)m.maxLoc.x,y-9+(int)m.maxLoc.y):null;
 }
 // The enabled and disabled fire sprites match the same edges. Check gold pixels.
 boolean blueChecked(){
  int blue=0;
  for(int y=495;y<522;y+=2)for(int x=751;x<781;x+=2){
   double[] p=frame.get(y,x);if(p[2]>105&&p[2]-p[0]>45)blue++;
  }
  return blue>24;
 }
 boolean fireEnabled(){
  if(!has("COOP")||!has("CAPTAIN")||!has("GO","FIRE"))return false;
  int gold=0;
  for(int y=602;y<674;y+=3)for(int x=1178;x<1260;x+=3){
   double[] p=frame.get(y,x);if(p[0]>180&&p[1]>110&&p[0]>p[2]+55)gold++;
  }
  return gold>36;
 }
 boolean battleSelected(int center){return outline(center,189,78);}
 int group(boolean battle){
  int best=-1;double contrast=19;
  for(int i=0;i<7;i++){
   int y=battle?269+63*i:181+51*i;
   if(y>650)break;
   Mat tile=frame.submat(y-13,y+13,battle?42:421,battle?56:435);
   double[] mean=Core.mean(tile).val;tile.release();
   double warm=mean[0]-mean[2];
   if(mean[0]>231&&warm>contrast){contrast=warm;best=i;}
  }
  return best;
 }
 // 240x74 live card. The diamond on the left is its list position, not its identity.
 private static final int NAME_X=42,NAME_Y=2;
 private static Mat cardGray(Bitmap ref){
  if(ref==null||ref.getWidth()!=240||ref.getHeight()!=74)return null;
  Mat raw=new Mat(),mono=new Mat();
  try{
   Utils.bitmapToMat(ref,raw);Imgproc.cvtColor(raw,mono,Imgproc.COLOR_RGBA2GRAY);
   return mono;
  }finally{raw.release();}
 }
 private static boolean hasText(Mat title){
  Mat ink=new Mat();
  try{
   Imgproc.threshold(title,ink,110,255,Imgproc.THRESH_BINARY_INV);
   return Core.countNonZero(ink)>=12&&Core.countNonZero(ink)<title.total()/2;
  }finally{ink.release();}
 }
 // A high whole-name score can hide a change in just the last digit.
 private static boolean sameLetters(Mat expected,Mat image,int x,int y){
  Mat actual=image.submat(y,y+expected.rows(),x,x+expected.cols()),diff=new Mat();
  try{
   Core.absdiff(expected,actual,diff);
   Imgproc.threshold(diff,diff,110,255,Imgproc.THRESH_BINARY);
   return Core.countNonZero(diff)<=3;
  }finally{actual.release();diff.release();}
 }
 // Verify each visible portrait separately. Do not let unchanged slots mask a replacement.
 private boolean portraits(Mat card,Mat image,int titleX,int titleY,double scale){
  int tolerance=scale==1?2:5;
  Mat scaled=new Mat();
  try{
   for(int j=0;j<4;j++){
    int left=3+j*61;
    Mat slot=card.submat(32,72,left,left+48);
    try{Imgproc.resize(slot,scaled,new org.opencv.core.Size(),scale,scale,Imgproc.INTER_LINEAR);}
    finally{slot.release();}
    int x=titleX+(int)Math.round((left-NAME_X)*scale);
    int y=titleY+(int)Math.round((32-NAME_Y)*scale);
    int l=Math.max(0,x-tolerance),t=Math.max(0,y-tolerance);
    int r=Math.min(image.cols(),x+scaled.cols()+tolerance),b=Math.min(image.rows(),y+scaled.rows()+tolerance);
    if(r-l<scaled.cols()||b-t<scaled.rows())return false;
    Mat window=image.submat(t,b,l,r);
    try{
     Imgproc.matchTemplate(window,scaled,scores,Imgproc.TM_CCOEFF_NORMED);
     Core.MinMaxLocResult match=Core.minMaxLoc(scores);
     if(!(match.maxVal>=(scale==1?.91:.82)))return false;
     // A flat patch can have a normalized correlation of 1 even when it is blank.
     int dx=(int)match.maxLoc.x,dy=(int)match.maxLoc.y;
     Mat actual=window.submat(dy,dy+scaled.rows(),dx,dx+scaled.cols());
     try{
      if(Core.norm(scaled,actual,Core.NORM_L1)/scaled.total()>24)return false;
     }finally{actual.release();}
    }finally{window.release();}
   }
   return true;
  }finally{scaled.release();}
 }
 // Only offer a unique visible match. A missing or ambiguous result requires a new choice.
 int presetIndex(Bitmap remembered,List<Bitmap> cards){
  if(cards==null||cards.isEmpty())return -1;
  Mat ref=cardGray(remembered);if(ref==null)return -1;
  Mat title=ref.submat(NAME_Y,20,NAME_X,238);
  try{
   if(!hasText(title))return -1;
   int found=-1;
   for(int i=0;i<cards.size();i++){
    Mat candidate=cardGray(cards.get(i));if(candidate==null)return -1;
    try{
     Mat strip=candidate.submat(0,22,40,240);
     try{Imgproc.matchTemplate(strip,title,scores,Imgproc.TM_CCOEFF_NORMED);}
     finally{strip.release();}
     Core.MinMaxLocResult m=Core.minMaxLoc(scores);
     if(m.maxVal<.90)continue;
     if(found!=-1||!(m.maxVal>=.96))return -1;
     int x=40+(int)m.maxLoc.x,y=(int)m.maxLoc.y;
     if(!sameLetters(title,candidate,x,y)||!portraits(ref,candidate,x,y,1))return -1;
     found=i;
    }finally{candidate.release();}
   }
   return found;
  }finally{title.release();ref.release();}
 }
 // Compare the strongest peak on every row across all scales, including runners-up
 // that only match at a different zoom. An ambiguous name is never resolved by row order.
 int formationRow(Bitmap ref){
  Mat card=cardGray(ref);if(card==null)return -1;
  Mat title=card.submat(NAME_Y,20,NAME_X,238),search=gray.submat(232,628,238,545);
  Mat resized=new Mat(),peaks=new Mat();
  try{
   if(!hasText(title))return -1;
   float[] byRow=new float[search.rows()],values=new float[search.rows()];
   double best=0,zoom=0;int x=0,y=0;
   for(double scale:new double[]{1.0,1.05,1.10,1.15,1.20,1.22,1.23,1.24,1.25,1.26}){
    Imgproc.resize(title,resized,new org.opencv.core.Size(),scale,scale,Imgproc.INTER_LINEAR);
    Imgproc.matchTemplate(search,resized,scores,Imgproc.TM_CCOEFF_NORMED);
    Core.reduce(scores,peaks,1,Core.REDUCE_MAX);
    peaks.get(0,0,values);
    for(int i=0;i<peaks.rows();i++)byRow[i]=Math.max(byRow[i],values[i]);
    Core.MinMaxLocResult z=Core.minMaxLoc(scores);
    if(z.maxVal>best){
     best=z.maxVal;zoom=scale;x=(int)z.maxLoc.x;y=(int)z.maxLoc.y;
    }
   }
   if(best<.92)return -1;
   for(int i=0;i<byRow.length;i++)if(Math.abs(i-y)>34&&byRow[i]>=.87)return -1;
   Imgproc.resize(title,resized,new org.opencv.core.Size(),zoom,zoom,Imgproc.INTER_LINEAR);
   if(!sameLetters(resized,search,x,y)||!portraits(card,gray,238+x,232+y,zoom))return -1;
   return 232+y+resized.rows()/2;
  }finally{card.release();title.release();search.release();resized.release();peaks.release();}
 }
 boolean has(String... keys){for(String k:keys)if(find(k)!=null)return true;return false;}
}
