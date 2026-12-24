package dev.y700.duallab;
import dev.y700.duallab.AssetSource.TapArea;
import android.graphics.*;
import java.io.*;
import java.util.*;
import java.nio.ByteBuffer;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.CvType;
import org.opencv.core.Scalar;
import org.opencv.imgproc.Imgproc;
import org.opencv.android.Utils;
/** Owned by one recognition worker. Load, query and close on that worker. */
final class Vision implements AutoCloseable {
 static { System.loadLibrary("opencv_java4"); }
 static class Icon { Mat rgb=new Mat();int x,y,w,h;double min;TapArea taps; }
 final Map<String,Icon> icons=new HashMap<>();
 final Mat frame=new Mat(),gray=new Mat(),scores=new Mat();
 final Map<String,Point> hits=new HashMap<>();
 private final Map<String,Boolean> wideHits=new HashMap<>();
 private static final double[] YARD_SIZES={.9,1.1,.8,1.2};
 private final Mat[] yardNotes=new Mat[YARD_SIZES.length];
 private Mat scaledNote;
 private final byte[] colors=new byte[82*3];
 private boolean grayReady,closed;
 private ArrayList<Integer> rows;
 private Boolean noSelection;
 final AssetSource assets;
 Vision(AssetSource assets)throws IOException{
  this.assets=assets;
  try{read();}
  catch(IOException|RuntimeException|Error failure){close();throw failure;}
 }
 private Icon icon(String name){
  Icon b=new Icon(),previous=icons.put(name,b);
  if(previous!=null)previous.rgb.release();
  return b;
 }
 private void read()throws IOException{
  try(BufferedReader r=new BufferedReader(new InputStreamReader(assets.open("templates.txt")))){
   for(String line;(line=r.readLine())!=null;){
    String[] f=line.split(" +"),a=f[1].split(",");
    Icon b=icon(f[0]);b.x=Integer.parseInt(a[0]);b.y=Integer.parseInt(a[1]);b.w=Integer.parseInt(a[2]);b.h=Integer.parseInt(a[3]);
    b.min=Math.max(.78,Double.parseDouble(f[2]));
    try(InputStream stream=assets.open(f[0]+".png")){
     Bitmap bmp=BitmapFactory.decodeStream(stream);
     if(bmp==null)throw new IOException("无法读取模板 "+f[0]);
     try{Utils.bitmapToMat(bmp,b.rgb);}finally{bmp.recycle();}
     Imgproc.cvtColor(b.rgb,b.rgb,Imgproc.COLOR_RGBA2RGB);
    }
   }
  }
  try(DataInputStream d=new DataInputStream(new BufferedInputStream(assets.open("controls.dat")))){
   while(d.available()>0){
    String name=d.readUTF();
    int x=d.readInt(),y=d.readInt(),w=d.readInt(),h=d.readInt(),dx=d.readInt(),dy=d.readInt();
    Icon b=icon(name);b.min=Math.max(.75,d.readDouble());
    b.x=x-dx;b.y=y-dy;b.w=w+2*dx;b.h=h+2*dy;
    byte[] pixels=new byte[w*h];d.readFully(pixels);
    b.rgb.create(h,w,CvType.CV_8UC1);b.rgb.put(0,0,pixels);
   }
  }
  for(Map.Entry<String,Icon> entry:icons.entrySet()){
   String key=entry.getKey();
   if(!TapArea.guarded(key))continue;
   Icon b=entry.getValue();
   TapArea actual=TapArea.centers(b.x,b.y,b.w,b.h,b.rgb.cols(),b.rgb.rows());
   b.taps=assets.tapLimit(key,actual.limit(key));
   if(b.taps==null||!b.taps.contains(actual))throw new IOException("控件超出内置范围 "+key);
  }
  Icon yard=icons.get("YARD_NOTE");
  if(yard!=null)for(int i=0;i<yardNotes.length;i++){
   double size=YARD_SIZES[i];yardNotes[i]=new Mat();
   Imgproc.resize(yard.rgb,yardNotes[i],new org.opencv.core.Size(),size,size,Imgproc.INTER_LINEAR);
  }
 }
 @Override public void close(){
  if(closed)return;
  closed=true;
  frame.release();gray.release();scores.release();
  for(Icon b:icons.values())b.rgb.release();
  for(Mat m:yardNotes)if(m!=null)m.release();
  icons.clear();hits.clear();wideHits.clear();scaledNote=null;rows=null;noSelection=null;Arrays.fill(colors,(byte)0);
 }
 void load(ByteBuffer data){
  if(closed)throw new IllegalStateException("识图已关闭");
  hits.clear();wideHits.clear();scaledNote=null;rows=null;noSelection=null;grayReady=false;
  Mat src=new Mat(720,1280,CvType.CV_8UC4,data);
  try{Imgproc.cvtColor(src,frame,Imgproc.COLOR_RGBA2RGB);}
  finally{src.release();}
  Core.flip(frame,frame,0);
 }
 // Retain an independent RGB snapshot, even if the caller immediately clears its GL buffer.
 Mat gray(){
  if(!grayReady){Imgproc.cvtColor(frame,gray,Imgproc.COLOR_RGB2GRAY);grayReady=true;}
  return gray;
 }
 // Recognition (including an overlay veto) must still see an unsafe match.
 // Only the final touch is gated. Offsets belong to the APK, never to the pack.
 Point tapPoint(String key){return checkedTap(key,find(key));}
 Point checkedTap(String key,Point p){return checkedTap(key,p,0,0);}
 Point checkedTap(String key,Point p,int dx,int dy){
  if(p==null||p.x<0||p.x>=1280||p.y<0||p.y>=720)return null;
  if(!TapArea.guarded(key))return p;
  Icon b=icons.get(key);
  return b!=null&&b.taps!=null&&b.taps.contains(p.x-dx,p.y-dy)?p:null;
 }
 Point find(String n){
  if(hits.containsKey(n))return hits.get(n);
  Icon b=icons.get(n);
  if(b==null)return null; // Older local packs can omit scroll controls.
  int x=Math.max(0,b.x-TapArea.PAD),y=Math.max(0,b.y-TapArea.PAD);
  int endX=Math.min(1280,b.x+b.w+TapArea.PAD),endY=Math.min(720,b.y+b.h+TapArea.PAD);
  if(n.equals("DAILY_PACKET")){x=0;y=350;endX=640;endY=630;}
  if(n.equals("MAIN_GOTO_EXPLORATION_1")){x=470;y=65;endX=820;endY=240;}
  if(n.equals("MAIN_GOTO_MALL")||n.equals("MAIN_GOTO_FRIENDS")){x=160;y=570;endX=1250;endY=715;}
  Mat roi=(b.rgb.channels()==1?gray():frame).submat(y,endY,x,endX);
  try{
   Point p=match(roi,b.rgb,x,y,b.min);
   // A horizontal pan moves the exploration lantern, including its touch target.
   // Keep the calibrated search first, then try a narrow strip at the same height.
   if(p==null&&n.equals("LANTERN")){
    int cy=b.y+b.h/2,half=b.rgb.rows()/2+18;
    int top=Math.max(0,cy-half),bottom=Math.min(720,cy+half);
    Mat strip=gray().submat(top,bottom,220,1140);
    try{p=match(strip,b.rgb,220,top,b.min);}finally{strip.release();}
   }
   if(n.equals("DAILY_PACKET")&&p!=null){
    // Only one bag is expected. Ignore the immediate neighbours of this peak.
    int px=p.x-x-b.rgb.cols()/2,py=p.y-y-b.rgb.rows()/2;
    Mat peak=scores.submat(Math.max(0,py-4),Math.min(scores.rows(),py+5),
                           Math.max(0,px-4),Math.min(scores.cols(),px+5));
    try{peak.setTo(Scalar.all(0));}finally{peak.release();}
    if(Core.minMaxLoc(scores).maxVal>=b.min)p=null;
   }
   if(n.equals("SOUL_TALISMAN")&&p!=null){
    // A second blue ticket in another row makes this target ambiguous.
    int top=p.y-y-b.rgb.rows()/2;
    Mat peak=scores.rowRange(Math.max(0,top-4),Math.min(scores.rows(),top+5));
    try{peak.setTo(Scalar.all(0));}finally{peak.release();}
    if(Core.minMaxLoc(scores).maxVal>=b.min)p=null;
   }
   if(n.equals("YARD_NOTE")&&p==null)for(Mat scaled:yardNotes){
    if(scaled.cols()>roi.cols()||scaled.rows()>roi.rows())continue;
    p=match(roi,scaled,x,y,.82);
    if(p!=null){scaledNote=scaled;break;}
   }
   hits.put(n,p);return p;
  }finally{roi.release();}
 }
 private Point match(Mat area,Mat template,int x,int y,double min){
  Imgproc.matchTemplate(area,template,scores,Imgproc.TM_CCOEFF_NORMED);
  Core.MinMaxLocResult r=Core.minMaxLoc(scores);
  return r.maxVal>=min?new Point(x+(int)r.maxLoc.x+template.cols()/2,y+(int)r.maxLoc.y+template.rows()/2):null;
 }
 // A custom PNG may describe only the crop, so a moving overlay can leave
 // the normal search area. Wider matches can veto an action, never supply a tap.
 boolean blockedBy(String... keys){
  for(String key:keys){
   if(find(key)!=null)return true;
   switch(key){
    case "UI_CONFIRM":if(wider(key,640,340,880,670))return true;break;
    case "I_ACCEPT":if(wider(key,104,216,184,512))return true;break;
    case "UI_REWARD":if(wider(key,460,64,820,380))return true;break;
    // The sign's own close button at (871,107) must remain outside these regions.
    case "AD_CLOSE_RED":if(wider(key,950,80,1176,220))return true;break;
    case "UI_BACK_RED":if(wider(key,880,8,1268,280))return true;break;
    case "YARD_CLOSE":if(wider(key,1100,0,1280,168))return true;break;
   }
  }
  return false;
 }
 private boolean wider(String key,int x,int y,int right,int bottom){
  Icon b=icons.get(key);
  if(b==null||b.x-TapArea.PAD<=x&&b.y-TapArea.PAD<=y&&b.x+b.w+TapArea.PAD>=right&&b.y+b.h+TapArea.PAD>=bottom)return false;
  if(b.rgb.cols()>right-x||b.rgb.rows()>bottom-y)return false;
  Boolean cached=wideHits.get(key);
  if(cached!=null)return cached;
  Mat region=frame.submat(y,bottom,x,right);
  try{
   boolean seen=match(region,b.rgb,x,y,b.min)!=null;
   wideHits.put(key,seen);
   return seen;
  }finally{region.release();}
 }
 Bitmap snapshot(int x,int y,int w,int h){
  Mat area=frame.submat(y,y+h,x,x+w);
  try{
   Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   Utils.matToBitmap(area,bmp);return bmp;
  }finally{area.release();}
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
 // Bulk row reads preserve the exact RGB tests without a JNI call and double[] per pixel.
 boolean outline(int center,int left,int height){
  int n=0;
  for(int k=center-12;k<center+height;k+=2){
   if(k<0||k>=720)continue;
   frame.get(k,left-13,colors);
   for(int i=0;i<30*3;i+=3){
    int blue=colors[i+2]&255;
    if(blue>160&&blue>(colors[i]&255)+32&&blue>(colors[i+1]&255)+44&&++n>62)return true;
   }
  }
  return false;
 }
 // Buttons are shared by unrelated challenges. Confirm both title and selected row.
 boolean scrollBoss(int code){
  Battle.DungeonSpec spec=Battle.spec(Battle.dungeon(code));
  if(spec.id==Battle.OROCHI||!has(spec.headerKey)||has(spec.menuKey))return false;
  int t=Battle.target(code);
  if(!has(spec.entryKey(t)))return false;
  // Kirin names share the last two characters. Cross-check the selected left tab.
  if(spec.id==Battle.EVO){
   double active=tabLight(t);
   for(int i=0;i<spec.targetCount();i++)if(i!=t&&active<1.45*tabLight(i))return false;
   return active>30;
  }
  for(int i=0;i<spec.targetCount();i++)if(i!=t&&has(spec.entryKey(i)))return false;
  return true;
 }
 private double tabLight(int index){
  int y=159+156*index;
  Mat tab=gray().submat(y-49,y+49,31,63);
  try{return Core.mean(tab).val[0];}finally{tab.release();}
 }
 int scrollLevel(int code){
  return scrollBoss(code)&&ScrollFloor.selected(this,code)==Battle.floor(code)?code:0;
 }
 int targetLevel(int code){return Battle.dungeon(code)==Battle.OROCHI?level():scrollLevel(code);}
 String scrollFire(int code){
  Battle.DungeonSpec spec=Battle.spec(Battle.dungeon(code));
  if(spec.id==Battle.OROCHI||!has(spec.headerKey)||!has("SC_PRESET","BATTLE_LIST")||picker()||
    blockedBy("UI_CONFIRM","I_ACCEPT","GEAR_PROMPT","SC_CONTRACT","TREASURE","UI_REWARD","AD_CLOSE_RED","COOP"))return null;
  return controlLight(spec.fireKey)>110&&controlLight(spec.headerKey)>52?spec.fireKey:null;
 }
 boolean scrollRoom(int code,NameReader reader)throws Exception{
  return has("COOP")&&!blockedBy("ROOM11","UI_CONFIRM","I_ACCEPT","INVITE_ENSURE","LOAD_FRIEND")
     &&Battle.matchesTeamTitle(code,reader.roomTitle(frame,has("CAPTAIN")));
 }
 boolean contractPrompt(int code,int center){
  return controlLight("SC_CONTRACT")>=125&&has("SC_PRESET","BATTLE_LIST")
    &&!has("GEAR_PROMPT","SC_GEAR")&&transferControls(code);
 }
 boolean dungeon(){
  Battle.DungeonSpec spec=Battle.spec(Battle.OROCHI);
  return has(spec.headerKey)&&has("TEAM_BTN","FORM_TEAM")&&has("FIGHT_BTN",spec.fireKey);
 }
 int level(){
  Battle.DungeonSpec spec=Battle.spec(Battle.OROCHI);
  for(int target=0;target<spec.targetCount();target++){
   int i=Battle.code(spec.id,target,0);
   if(!has("TITLE_"+i,"OROCHI_CHECK_"+i))continue;
   // The normal snake title is shared by floors 1–10. Require the selected row too.
   if(i==10){Point p=find(spec.entryKey(target));if(p==null)continue;
    double[] c=frame.get(p.y,204);if(c[0]<90||c[0]-c[1]<40)continue;}
   return i;
  }
  return 0;
 }
 // A possible courtyard behind a popup is not evidence of a safe arrival.
 boolean recoveryYard(){
  return atCourtyard()&&dailyYard()&&!navigationBlocked();
 }
 boolean navigationBlocked(){return navigationBlocked(false);}
 // Only the verified card inventory may use its own red back arrow.
 boolean navigationBlocked(boolean cardBack){
  return !cardBack&&blockedBy("UI_BACK_RED")||blockedBy("I_ACCEPT","UI_CONFIRM","UI_REWARD","AD_CLOSE_RED",
     "GEAR_PROMPT","SC_CONTRACT","COOP","INVITE_ENSURE","LOAD_FRIEND","AGAIN",
     "READY","FORMATION","VICTORY","WIN","REWARD","REWARD_STATISTICS","TREASURE","FALSE",
     "DISABLE_7DAYS_DIFF_SOUL","ROOM_LEAVE","SIX_PROMPT","MAX_PROMPT");
 }
 // Recovery may abandon a navigation page, never a pending action or a formation.
 Point recoveryTree(){return safeTree(courtyardTree());}
 // A guild arrow sits ten pixels farther right. Both layouts require an
 // aligned, bright arrow and tree; no fixed-coordinate fallback is allowed.
 Point realmRecoveryTree(){
  Point tree=courtyardTree(true);
  return safeTree(tree!=null?tree:courtyardTree());
 }
 private Point safeTree(Point tree){
  return tree==null||picker()||gearNotice()||has("ROOM_CREATE","CREATE_TITLE","ROOM_DIALOG")||
      navigationBlocked()?null:tree;
 }
 boolean atCourtyard(){
  return has("LANTERN")&&has("YARD_NOTE","MAIN_GOTO_MALL","MAIN_GOTO_FRIENDS")||yardByControls();
 }
 // A character can cover the courtyard note as the camera pans. The fixed
 // controls verify the page, never a touch position for a missing button.
 private boolean yardByControls(){
  if(!aligned("YARD_BONUS")||controlLight("YARD_BONUS")<145
      ||has("UI_BACK_YELLOW","YARD_PAGE","SOUL_TALISMAN")||dailyBlocked())return false;
  if(has("MAIN_SCROLL_CLOSE"))return scrollClosed()&&(has("YARD_NOTE")||controlLight("LANTERN")>=165);
  return has("MAIN_GOTO_SHIKIGAMI_RECORDS")&&hanaMenuLabel()!=null;
 }
 // Correlation also matches dimmed text behind a dialog. Check the brightness
 // of the matched control itself before using it to advance the daily flow.
 private double controlLight(String key){
  Point p=find(key);if(p==null)return -1;
  Mat ref=scaledNote!=null&&key.equals("YARD_NOTE")?scaledNote:icons.get(key).rgb;
  int x=p.x-ref.cols()/2,y=p.y-ref.rows()/2;
  if(x<0||y<0||x+ref.cols()>frame.cols()||y+ref.rows()>frame.rows())return -1;
  Mat area=gray().submat(y,y+ref.rows(),x,x+ref.cols());
  try{return Core.mean(area).val[0];}finally{area.release();}
 }
 private boolean dailyBlocked(){
  return blockedBy("UI_REWARD","I_ACCEPT","UI_CONFIRM","TREASURE","AD_CLOSE_RED","UI_BACK_RED","YARD_CLOSE");
 }
 // Both pages share the same trailing text and reuse controls found on
 // unrelated screens. Require all five title characters and the correct corner.
 private boolean cardPackTitle(String key){
  if(!aligned(key)||controlLight(key)<93||blockedBy("UI_CONFIRM","UI_REWARD","I_ACCEPT","AD_CLOSE_RED"))return false;
  Point title=find(key);
  Mat prompt=icons.get(key).rgb;
  for(int i=0;i<270;i+=54){
   int x=title.x-135+i;
   Mat ref=prompt.colRange(i,i+54),actual=gray().submat(title.y-29,title.y+29,x,x+54);
   try{if(!(correlation(ref,actual)>=.78))return false;}
   finally{ref.release();actual.release();}
  }
  return true;
 }
 Point cardPackSkip(){
  if(!cardPackTitle("CARD_OPEN_TITLE")||blockedBy("YARD_CLOSE"))return null;
  Point p=find("YARD_SKIP");
  return p!=null&&Math.abs(p.x-1198)<=5&&Math.abs(p.y-50)<=5&&controlLight("YARD_SKIP")>=45?p:null;
 }
 Point cardPackClose(){
  if(!cardPackTitle("CARD_RESULT_TITLE")||has("YARD_SKIP"))return null;
  Point p=find("YARD_CLOSE");
  if(p==null||Math.abs(p.x-1186)>6||Math.abs(p.y-74)>6)return null;
  return pinkCross(p);
 }
 // The same pink cross appears on other pages. Require both overlapping crops
 // at the full-screen notice corner, then let login verify its caption.
 Point duelCross(){return noticeCross(1215,59);}
 Point skinCross(){return noticeCross(1194,52);}
 private Point noticeCross(int x,int y){
  Point lower=tapPoint("YARD_CLOSE");
  if(lower==null||Math.abs(lower.x-x)>3||Math.abs(lower.y-(y+10))>3)return null;
  Point center=tapPoint("UI_BACK_RED");
  if(center==null||Math.abs(center.x-lower.x)>2||Math.abs(center.y+10-lower.y)>2||
    blockedBy("UI_CONFIRM","UI_REWARD","I_ACCEPT","AD_CLOSE_RED","COOP"))return null;
  return pinkCross(center);
 }
 String duelCaption(NameReader reader)throws Exception{
  return reader.readBox(frame,1055,620,140,34);
 }
 boolean skinNotice(NameReader reader)throws Exception{
  return "活动限定皮肤下架".equals(reader.readBox(frame,10,8,174,31))&&
    "首发活动价".equals(reader.readBox(frame,900,612,128,37));
 }
 private Point pinkCross(Point p){
  Mat cross=frame.submat(p.y-11,p.y+12,p.x-20,p.x+20);
  try{
   double[] c=Core.mean(cross).val;
   return c[0]>130&&c[0]-c[1]>35&&c[2]-c[1]>12?p:null;
  }finally{cross.release();}
 }
 // The sign covers the receipt. Never use a close button from a different
 // corner, the character's speech bubble or the receipt's dismiss area.
 private Point fortuneCross(){
  Icon cross=icons.get("AD_CLOSE_RED");
  if(cross==null||cross.rgb.cols()>54||cross.rgb.rows()>56)return null;
  Mat corner=frame.submat(79,135,844,898);
  Point p;
  try{p=match(corner,cross.rgb,844,79,Math.max(.91,cross.min));}
  finally{corner.release();}
  return p!=null&&Math.abs(p.x-871)<=3&&Math.abs(p.y-107)<=3?p:null;
 }
 // A cumulative prize covers the sign. Its large bag has a gold tag, blue
 // beads, a gold fan and a red pouch. The small timeline icons cannot qualify.
 boolean fortuneBagVisible(){
  Scalar gold=new Scalar(165,88,0),amber=new Scalar(255,224,115);
  if(fortunePixels(528,396,48,72,gold,amber)<750
     ||fortunePixels(514,477,96,67,new Scalar(0,75,158),new Scalar(159,225,255))<570
     ||fortunePixels(688,472,78,49,gold,amber)<820
     ||fortunePixels(570,521,130,68,new Scalar(110,0,0),new Scalar(255,75,65))<1500)return false;
  // Battle rewards use the same bag. The sign and courtyard receipt distinguish it.
  return fortuneCross()!=null&&fortuneReceipt();
 }
 // Only called on a verified sign bag. A fading or blocked prompt still
 // covers the underlying receipt, even when no tap is possible.
 Point fortuneBagContinue(){
  if(fortunePixels(520,239,260,65,Scalar.all(78),Scalar.all(151))<9500
     ||fortunePixels(550,678,180,32,Scalar.all(0),Scalar.all(44))<2880||dailyBlocked())return null;
  for(int x=556;x<724;x+=28){
   int ink=fortunePixels(x,680,28,28,Scalar.all(122),Scalar.all(255));
   if(ink<24||ink>355)return null;
  }
  return new Point(640,692);
 }
 // Veto only. A partial match must never authorize tapping the sign or the receipt below it.
 boolean fortuneCover(){
  return fortuneCross()!=null||fortuneLabel(471,337,49,30)&&fortuneLabel(470,493,97,31);
 }
 Point dailyFortuneClose(){
  Point p=fortuneCross();
  if(p==null)return null;
  Scalar paper=new Scalar(178,161,141),white=Scalar.all(255);
  // Stable orange labels on pale paper: 第, 奖励, 累计奖励. The serial,
  // prediction, reward contents and the character at right may all change.
  if(fortunePixels(845,82,52,51,new Scalar(110,0,89),new Scalar(255,115,247))<450
     ||!fortuneLabel(470,110,39,51)||!fortuneLabel(471,337,49,30)||!fortuneLabel(470,493,97,31)
     ||fortunePixels(470,239,311,65,paper,white)<11500
     ||fortunePixels(470,239,311,65,Scalar.all(0),Scalar.all(135))<1000
     ||fortunePixels(460,375,105,93,paper,white)<7200
     ||fortunePixels(698,375,89,93,paper,white)<6100)return null;
  Scalar low=new Scalar(16,10,6),dim=new Scalar(95,89,83);
  if(fortunePixels(286,163,110,262,low,dim)<21500
     ||fortunePixels(961,160,133,297,low,dim)<29000||!fortuneReceipt())return null;
  return dailyBlocked()?null:p;
 }
 private boolean fortuneLabel(int x,int y,int w,int h){
  int ink=fortunePixels(x,y,w,h,new Scalar(135,15,0),new Scalar(208,115,75));
  return ink>w*h*.115&&ink<w*h*.36
      &&fortunePixels(x,y,w,h,new Scalar(178,161,141),Scalar.all(255))>w*h*.48;
 }
 private int fortunePixels(int x,int y,int w,int h,Scalar low,Scalar high){
  Mat area=frame.submat(y,y+h,x,x+w),mask=new Mat();
  try{Core.inRange(area,low,high,mask);return Core.countNonZero(mask);}
  finally{area.release();mask.release();}
 }
 private boolean fortuneReceipt(){
  // The golden animation crosses 领取成功, and the paper covers its last
  // character. Compare vertical gradients of only the exposed title.
  Icon title=icons.get("YARD_SUCCESS_CLAIMED");
  if(title==null||title.rgb.cols()<110||title.rgb.rows()<38||title.rgb.rows()>60)return false;
  Mat ref=title.rgb.colRange(0,110),area=gray().submat(23,87,298,416);
  Mat mono=new Mat(),expected=new Mat(),actual=new Mat();
  try{
   Imgproc.cvtColor(ref,mono,Imgproc.COLOR_RGB2GRAY);
   Imgproc.Sobel(mono,expected,CvType.CV_32F,0,1,5);
   Imgproc.Sobel(area,actual,CvType.CV_32F,0,1,5);
   if(match(actual,expected,298,23,.83)!=null)return true;
   // The sign's fan can cover 成 as well. Require a stronger match on
   // 领取 alone, without widening the allowed position of the title.
   int width=72;
   Mat prefix=expected.colRange(0,width),window=actual.colRange(0,width+actual.cols()-expected.cols());
   try{return match(window,prefix,298,23,.94)!=null;}
   finally{prefix.release();window.release();}
  }finally{ref.release();area.release();mono.release();expected.release();actual.release();}
 }
 boolean maxLevelExtraction(){
  // Only the two-line max-level prompt over the dimmed daily tab.
  if(!has("YARD_PAGE")||dailyBlocked())return false;
  Point tab=find("YARD_DAILY");
  return tab!=null&&Math.abs(tab.x-1180)<=4&&Math.abs(tab.y-159)<=4
      &&controlLight("YARD_PAGE")<=90&&controlLight("YARD_DAILY")<=100
      &&twoLinePrompt("MAX_PROMPT",1);
 }
 // These two dialogs share the same buttons. Require the complete, expected
 // two-line message as well as both live controls at their original positions.
 private boolean twoLinePrompt(String key,int secondLineInset){
  if(!aligned(key)||controlLight(key)<140||!aligned("MAX_CANCEL")||!aligned("MAX_CONFIRM"))return false;
  Point cancel=find("MAX_CANCEL"),ok=find("MAX_CONFIRM");
  if(Math.abs(cancel.x-536)>3||Math.abs(ok.x-741)>3||Math.abs(cancel.y-423)>3
      ||Math.abs(ok.y-cancel.y)>2||!promptMatches(key,secondLineInset))return false;
  Mat left=frame.submat(cancel.y-18,cancel.y+18,cancel.x-38,cancel.x+38);
  Mat right=frame.submat(ok.y-18,ok.y+18,ok.x-38,ok.x+38);
  try{
   double[] a=Core.mean(left).val,b=Core.mean(right).val;
   return a[0]>155&&a[0]-a[1]>70&&a[1]<120&&b[0]>180&&b[1]>135&&b[1]-b[2]>45;
  }finally{left.release();right.release();}
 }
 private boolean promptMatches(String key,int secondLineInset){
  Point title=find(key);
  Mat prompt=icons.get(key).rgb,screen=prompt.channels()==1?gray():frame;
  if(prompt.cols()!=378||prompt.rows()!=68||Math.abs(title.x-639)>4||Math.abs(title.y-317)>4)return false;
  for(int line=0;line<2;line++)for(int i=line*secondLineInset;i<12-line*secondLineInset;i++){
   int x=i*378/12,y=line*34;
   Mat ref=prompt.submat(y,y+34,x,x+31);
   int left=title.x-189+x,top=title.y-34+y;
   Mat actual=screen.submat(top,top+34,left,left+31);
   try{if(!(correlation(ref,actual)>=.76))return false;}
   finally{ref.release();actual.release();}
  }
  return true;
 }
 boolean dailyTabLit(){
  // The inactive tab still matches the lettering, but is darker and inset.
  Point tab=find("YARD_DAILY");
  return tab!=null&&Math.abs(tab.x-1180)<=4&&Math.abs(tab.y-159)<=4
      &&controlLight("YARD_PAGE")>=130&&controlLight("YARD_DAILY")>=150&&!dailyBlocked();
 }
 private double yardButtonLight(){
  Point p=find("YARD_COMPLETE_TASKS");
  return p!=null&&Math.abs(p.x-1161)<=5&&Math.abs(p.y-638)<=5?controlLight("YARD_COMPLETE_TASKS"):-1;
 }
 boolean yardCanClaim(){
  return dailyTabLit()&&yardButtonLight()>=145&&!has("YARD_NO_TASKS");
 }
 boolean yardInactive(){
  if(!dailyTabLit())return false;
  double value=yardButtonLight();
  return value>=65&&value<=110&&has("YARD_DONE_STAMP","YARD_NO_TASKS");
 }
 private static final String[] SIX_CHOICES={"SIX_LEFT","SIX_CENTER","SIX_RIGHT"};
 Point rightmostSixStar(){
  // Names cycle. Require every character of the specific prompt and all
  // three live choice buttons, with the same geometry as the reviewed dialog.
  if(!aligned("SIX_PROMPT")||dailyBlocked())return null;
  Point title=find("SIX_PROMPT");
  if(Math.abs(title.x-638)>3||Math.abs(title.y-149)>3)return null;
  Mat prompt=icons.get("SIX_PROMPT").rgb;
  for(int i=0;i<410;i+=41){
   int x=title.x-205+i;
   Mat ref=prompt.colRange(i,i+41),actual=gray().submat(title.y-22,title.y+23,x,x+41);
   try{if(!(correlation(ref,actual)>=.78))return null;}
   finally{ref.release();actual.release();}
  }
  Point last=null;
  for(String key:SIX_CHOICES){
   if(!aligned(key))return null;
   Point p=find(key);
   if(Math.abs(p.y-588)>3||Math.abs(p.x-(last==null?246:last.x+394))>3)return null;
   Mat region=frame.submat(p.y-16,p.y+16,p.x-32,p.x+32);
   try{
    double[] c=Core.mean(region).val;
    if(c[0]<190||c[1]<140||c[0]-c[1]<30||c[1]-c[2]<45)return null;
   }finally{region.release();}
   last=p;
  }
  return checkedTap("SIX_RIGHT",last);
 }
 boolean dailyYard(){
  if(!has("LANTERN"))return yardByControls();
  if(controlLight("LANTERN")<165)return false;
  if(!has("YARD_NOTE","MAIN_GOTO_SHIKIGAMI_RECORDS"))return yardByControls();
  return !has("UI_BACK_YELLOW","YARD_PAGE")&&!dailyBlocked();
 }
 Point dailyNote(){
  return has("MAIN_SCROLL_CLOSE","MAIN_GOTO_MALL","MAIN_GOTO_FRIENDS")&&dailyYard()
    &&controlLight("YARD_NOTE")>=130?find("YARD_NOTE"):null;
 }
 private boolean scrollClosed(){
  return has("MAIN_SCROLL_CLOSE")&&!has("HANA_ENTRY","MAIN_GOTO_SHIKIGAMI_RECORDS",
      "MAIN_GOTO_MALL","MAIN_GOTO_FRIENDS");
 }
 Point dailyScroll(){
  return scrollClosed()&&dailyYard()?find("MAIN_SCROLL_CLOSE"):null;
 }
 Point yardBonus(){
  return dailyYard()&&controlLight("YARD_BONUS")>=145?find("YARD_BONUS"):null;
 }
 // The pink use-count bonus has identical text. Locate a unique blue ticket
 // first, then verify the entire label at the same height, character by character.
 private boolean soulBonusRow(Point ticket){
  if(ticket==null||Math.abs(ticket.x-399)>4)return false;
  int x=ticket.x,y=ticket.y,blue=0;
  for(int j=y-22;j<=y+22;j+=2){
   frame.get(j,x-22,colors);
   for(int i=0;i<45*3;i+=3){
    int r=colors[i]&255,g=colors[i+1]&255,b=colors[i+2]&255;
    if(b>115&&b-r>55&&g-r>30)blue++;
   }
  }
  if(blue<155)return false;
  Icon label=icons.get("SOUL_BONUS_LABEL");
  Mat region=gray().submat(y-13,y+14,x+29,x+354);
  try{
   if(Core.mean(region).val[0]<148||!(correlation(label.rgb,region)>=label.min))return false;
   for(int i=0;i<325;i+=25){
    Mat letter=label.rgb.colRange(i,i+25),actual=region.colRange(i,i+25);
    try{if(!(correlation(letter,actual)>=.75))return false;}
    finally{letter.release();actual.release();}
   }
   return true;
  }finally{region.release();}
 }
 // The wheel rotates. Its dark rim, bright spokes and the timer's colored
 // margins are stable, unlike the digits, animation angle or panel position.
 int soulBonusState(){
  Point ticket=find("SOUL_TALISMAN");
  if(!soulBonusRow(ticket)||dailyBlocked())return -1;
  int x=ticket.x+474,y=ticket.y+1,ring=0,lit=0,shade=0;
  for(int j=-16;j<=16;j++){
   gray().get(y+j,x-16,colors);
   for(int i=-16;i<=16;i++){
    int distance=i*i+j*j,value=colors[i+16]&255;
    if(distance>=196&&distance<=272&&value<125)ring++;
    if(distance<=144){if(value>=210)lit++;if(value<=110)shade++;}
   }
  }
  if(ring<175||shade<32)return -1;
  int red=0,gold=0;
  for(int edge:new int[]{x-96,x-25}){
   Mat strip=frame.submat(y-8,y+8,edge,edge+7);
   double[] c;
   try{c=Core.mean(strip).val;}finally{strip.release();}
   if(c[0]>195&&c[1]>115&&c[0]-c[1]>23&&c[2]<55)gold++;
   if(c[0]>145&&c[1]<65&&c[2]<75)red++;
  }
  return gold==2&&lit>115?1:red==2&&lit<15?0:-1;
 }
 Point soulBonusToggle(){
  if(soulBonusState()!=1)return null;
  return bonusSwitch();
 }
 Point soulBonusEnable(){
  if(soulBonusState()!=0)return null;
  return bonusSwitch();
 }
 private Point bonusSwitch(){
  Point ticket=find("SOUL_TALISMAN");
  return checkedTap("SOUL_TALISMAN",new Point(ticket.x+474,ticket.y+1),474,1);
 }
 private Point hanaMenuLabel(){
  // Read the label between the two adjacent entries, ignoring its illustration and red dot.
  Point label=find("HANA_ENTRY");
  if(label==null||has("MAIN_SCROLL_CLOSE"))return null;
  Point shop=find("MAIN_GOTO_MALL"),friend=find("MAIN_GOTO_FRIENDS");
  if(shop==null||friend==null||Math.abs(label.x-shop.x-110)>20
      ||Math.abs(friend.x-label.x-114)>20||Math.abs(label.y-shop.y)>10
      ||Math.abs(label.y-friend.y-24)>12)return null;
  return label;
 }
 Point hanaEntry(){
  Point label=hanaMenuLabel();
  return label!=null&&dailyYard()?new Point(label.x,label.y-34):null;
 }
 private boolean hanaPage(){
  return aligned("HANA_TITLE")&&aligned("HANA_TASK")&&has("UI_BACK_YELLOW");
 }
 boolean hanaReward(){
  return hanaPage()&&controlLight("HANA_TASK")<90&&has("UI_REWARD");
 }
 // The pass can open on its rewards track. Only target the inactive Tasks
 // tab after both labels are in place. Never interact with the reward grid.
 Point hanaTaskTab(){
  if(!aligned("HANA_TITLE")||!aligned("HANA_REWARDS")||!aligned("HANA_TASK_DARK")
      ||!has("UI_BACK_YELLOW")||has("HANA_TASK")||dailyBlocked())return null;
  Point rewards=find("HANA_REWARDS"),task=find("HANA_TASK_DARK");
  double light=controlLight("HANA_TASK_DARK");
  return controlLight("HANA_TITLE")>=95&&controlLight("HANA_REWARDS")>=155
      &&light>=60&&light<=110&&Math.abs(task.x-rewards.x-3)<=3
      &&Math.abs(task.y-rewards.y-133)<=3?task:null;
 }
 boolean hanaToday(){
  return hanaPage()&&aligned("HANA_TODAY")&&controlLight("HANA_TASK")>=155
      &&controlLight("HANA_TODAY")>=125&&!dailyBlocked();
 }
 // Today's XP is right-aligned. Its colon moves one 10px cell per digit.
 // Do not infer missing digits from the progress bar or from any chest.
 int hanaProgress(){
  if(!hanaToday())return -1;
  byte[] text=new byte[35*14];
  Mat label=gray().submat(190,204,1125,1160);
  try{if(label.get(0,0,text)!=text.length)return -1;}finally{label.release();}
  int start=-1;
  for(int x=5;x<=25;x+=10){
   int colon=x-4;
   if(hanaInk(text,colon,0,3,4)!=0||hanaInk(text,colon,8,3,3)!=0||
      hanaInk(text,colon,5,3,2)<2||hanaInk(text,colon,11,3,3)<2)continue;
   if(start>=0)return -1;
   start=x;
  }
  if(start<0)return -1;
  int value=0;
  for(int x=start;x<=25;x+=10){
   int digit=hanaDigit(text,x);
   if(digit<0||x==start&&x<25&&digit==0)return -1;
   value=value*10+digit;
  }
  return Math.min(value,100);
 }
 private static int hanaInk(byte[] text,int x,int y,int w,int h){
  int count=0;
  for(int row=y;row<y+h;row++)for(int i=row*35+x;i<row*35+x+w;i++)
   if((text[i]&255)>=100)count++;
  return count;
 }
 // Stroke geometry in one numeral cell. A clipped, blank or filled cell is unknown.
 private static int hanaDigit(byte[] text,int x){
  int ink=hanaInk(text,x,0,10,14);
  if(ink<22||ink>75)return -1;
  for(int y=1;y<=12;y++)if(hanaInk(text,x,y,10,1)==0)return -1;
  int top=hanaInk(text,x,1,10,1),bottom=hanaInk(text,x,12,10,1);
  int ul=hanaInk(text,x,3,4,3),ur=hanaInk(text,x+6,3,4,3);
  int ll=hanaInk(text,x,8,4,3),lr=hanaInk(text,x+6,8,4,3);
  int mid=hanaInk(text,x+3,5,4,4),low=hanaInk(text,x+3,9,4,2);
  if(top<=3&&bottom<=3){
   if(ink<=39&&hanaInk(text,x+3,4,4,9)>=16&&hanaInk(text,x,3,10,1)>top)return 1;
   if(ur>=5&&lr>=5&&hanaInk(text,x,9,10,1)>=6)return 4;
   return -1;
  }
  if(top>=5&&bottom<=3&&ul<=2&&ur>=3&&lr<=2&&low>=3)return 7;
  if(ink<36||top<3||bottom<3)return -1;
  if(mid<=1&&ul>=4&&ur>=3&&ll>=4&&lr>=3)return 0;
  if(bottom>=6&&ul<=3&&ur>=3&&ll<=3&&mid<=5&&low>=4)return 2;
  if(mid<4||low>3||lr<3)return -1;
  if(ll>=4&&ul>=4)return ur>=3?8:ur<=1?6:-1;
  if(ll>1)return -1;
  if(ul>=4&&ur<=1)return 5;
  if(ur>=3)return ul>=4?9:ul<=2?3:-1;
  return -1;
 }
 boolean hanaChestOpen(){
  if(!hanaToday())return false;
  // Only the rightmost chest. Require the raised red lid, the dark hollow
  // underneath it, and exposed gold on both sides of the open front.
  int lid=0,hollow=0,left=0,right=0;
  for(int y=540;y<=565;y++){
   if(y>544&&y<548||y>551&&y<559)continue;
   frame.get(y,1119,colors);
   for(int x=1119,i=0;x<=1156;x++,i+=3){
    int r=colors[i]&255,g=colors[i+1]&255,b=colors[i+2]&255;
    if(y<=544&&x>=1130&&r>=130&&r>g+55&&g>=b)lid++;
    if(y>=548&&y<=551&&x>=1132&&x<=1153&&r<100&&g<45&&b<50&&r>g+12)hollow++;
    if(y>=559&&r>176&&g>126&&r>g+16&&g>b+47){
     if(y<=563&&x<=1127)left++;
     if(y>=560&&x>=1143&&x<=1152)right++;
    }
   }
  }
  return lid>=46&&hollow>=62&&left>=22&&right>=24;
 }
 Point hanaClaim(){
  return hanaToday()&&controlLight("HANA_CLAIM")>=155?tapPoint("HANA_CLAIM"):null;
 }
 boolean hanaClaimed(){
  // Require a visible first-row navigation button and a clear Today tab.
  // A missing claim template alone could mean an animation or a new skin.
  if(!hanaToday()||has("HANA_CLAIM")||!aligned("HANA_FIRST_GO")||controlLight("HANA_FIRST_GO")<95)return false;
  Point today=find("HANA_TODAY");
  if(today.y<26||today.x+113>frame.cols())return false;
  Mat badge=frame.submat(today.y-26,today.y-16,today.x+103,today.x+113);
  try{double[] c=Core.mean(badge).val;return c[0]-c[1]<60;}
  finally{badge.release();}
 }
 // Only the interior of the bag is sampled. The carrier, costume and
 // background can all change without affecting the tilted 每日 tag.
 Point dailyPacket(){
  Icon bag=icons.get("DAILY_PACKET"),prompt=icons.get("MAIL_PROMPT");
  if(bag==null||prompt==null||bag.rgb.cols()!=30||bag.rgb.rows()!=32
     ||prompt.rgb.cols()!=378||prompt.rgb.rows()!=68)return null;
  Point p=find("DAILY_PACKET");
  if(p==null||controlLight("DAILY_PACKET")<125)return null;
  int x=p.x-15,y=p.y-16;
  // Check both characters independently. A red bag or a blank white tag alone is insufficient.
  for(int line=0;line<2;line++){
   int l=line*7,t=line*13;
   Mat ref=bag.rgb.submat(t,t+16,l,l+14),glyph=frame.submat(y+t,y+t+16,x+l,x+l+14);
   try{if(!(correlation(ref,glyph)>=.80))return null;}
   finally{ref.release();glyph.release();}
  }
  return p;
 }
 private boolean mailReward(){
  if(!has("UI_REWARD")||blockedBy("UI_BACK_YELLOW","YARD_PAGE","I_ACCEPT"))return false;
  double light=controlLight("YARD_BONUS");
  return light>0&&light<115;
 }
 // "前往" remains visible through rewards. Check the overlay before task controls.
 DailyFinish.View finishView(DailyFinish end,int side){
  if(end.readingBonus(side)){
   int bonus=soulBonusState();
   return bonus==1?DailyFinish.View.GOLD:bonus==0?DailyFinish.View.RED:DailyFinish.View.UNKNOWN;
  }
  if(end.awaitingMailPrompt(side))
   return !dailyBlocked()&&twoLinePrompt("MAIL_PROMPT",5)?DailyFinish.View.MAIL_PROMPT:DailyFinish.View.UNKNOWN;
  if(end.awaitingMailReward(side))
   return mailReward()?DailyFinish.View.MAIL_REWARD:DailyFinish.View.UNKNOWN;
  boolean hana=end.hana;
  if(blockedBy("I_ACCEPT","UI_CONFIRM","AD_CLOSE_RED","UI_BACK_RED","GEAR_PROMPT"))
   return DailyFinish.View.UNKNOWN;
  if(hana&&hanaReward())return DailyFinish.View.REWARD;
  if(hana&&hanaTaskTab()!=null)return DailyFinish.View.REWARDS_TAB;
  if(dailyYard()){
   if(end.needsBonus(side)){
    if(dailyScroll()!=null)return DailyFinish.View.SCROLL;
    if(yardBonus()!=null&&!has("MAIN_SCROLL_CLOSE")&&has("MAIN_GOTO_SHIKIGAMI_RECORDS","MAIN_GOTO_MALL","MAIN_GOTO_FRIENDS"))
     return DailyFinish.View.BONUS;
    return DailyFinish.View.UNKNOWN;
   }
   if(end.canCheckPacket(side)&&dailyPacket()!=null)return DailyFinish.View.PACKET;
   if(hana&&hanaEntry()!=null)return DailyFinish.View.ENTRY;
   if(hana&&dailyScroll()!=null)return DailyFinish.View.SCROLL;
   return DailyFinish.View.YARD;
  }
  if(hana&&hanaToday()){
   if(hanaClaim()!=null)return DailyFinish.View.CLAIM;
   Point back=find("UI_BACK_YELLOW");
   if(back!=null&&back.x<95&&back.y<95&&hanaClaimed())return DailyFinish.View.CLEAR;
   return DailyFinish.View.UNKNOWN;
  }
  return recoveryTree()!=null?DailyFinish.View.MAP:DailyFinish.View.UNKNOWN;
 }
 Point courtyardTree(){return courtyardTree(false);}
 // Only used after both guild/realm anchors have been independently confirmed.
 Point realmTree(){return courtyardTree(true);}
 private Point courtyardTree(boolean realm){
  if(!icons.containsKey("UI_BACK_YELLOW")||!icons.containsKey("YARD_TREE"))return null;
  Point back=find("UI_BACK_YELLOW");
  if(back==null||Math.abs(back.x-(realm?51:41))>4||Math.abs(back.y-39)>4)return null;
  Point tree=find("YARD_TREE");
  if(tree==null||Math.abs(tree.x-back.x-75)>3||Math.abs(tree.y-back.y+(realm?0:2))>3)return null;
  // Correlation alone also matches both icons through a dark modal backdrop.
  Mat arrow=gray().submat(back.y-20,back.y+20,back.x-20,back.x+20);
  Mat crown=gray().submat(tree.y-20,tree.y+20,tree.x-20,tree.x+20);
  try{if(Core.mean(arrow).val[0]<135||Core.mean(crown).val[0]<148)return null;}
  finally{arrow.release();crown.release();}
  return blockedBy("I_ACCEPT","UI_CONFIRM","GEAR_PROMPT","UI_REWARD","COOP","YES_BUTTON","AGAIN",
             "READY","FORMATION","VICTORY","REWARD","TREASURE","AD_CLOSE_RED","UI_BACK_RED")?null:tree;
 }
 boolean picker(){return has("DEPLOY","SHORT","SC_DEPLOY")&&has("BATTLE_LIST","SC_PRESET");}
 private static final String[] PRESET_NUMBERS={"PRESET_NUM1","PRESET_NUM2","PRESET_NUM3"};
 private static final String[] BATTLE_NUMBERS={"BATTLE_NUM1","BATTLE_NUM2","BATTLE_NUM3"};
 // find() searches a padded region. A list that is still scrolling is not aligned.
 private boolean aligned(String key){
  Icon b=icons.get(key);if(b==null)return false;
  Point p=find(key);
  return p!=null&&Math.abs(p.x-(b.x+b.w/2))<=2&&Math.abs(p.y-(b.y+b.h/2))<=2;
 }
 boolean presetTop(){return picker()&&aligned("PRESET_TOP");}
 boolean presetNumber(int center,int number){
  return number>=1&&number<=PRESET_NUMBERS.length&&Math.abs(center-(176+96*(number-1)))<=2
      &&picker()&&presetRows().contains(center)&&aligned(PRESET_NUMBERS[number-1]);
 }
 ArrayList<Integer> presetRows(){
  if(rows==null){
   ArrayList<Integer> found=new ArrayList<>();
   for(int y=165;y<=408;y+=12){
    Point p=rowButton(y);if(p==null||p.y<165||p.y>405)continue;
    found.add(p.y);y=p.y+75;
   }
   rows=found;
  }
  return new ArrayList<>(rows);
 }
 boolean onlyPreset(int center,List<Integer> rows){
  if(!rows.contains(center)||!picked(center))return false;
  for(int y:rows)if(y!=center&&picked(y))return false;
  return true;
 }
 boolean gearDialog(int floor){
  return (controlLight("GEAR_PROMPT")>=125||controlLight("SC_GEAR")>=125)
      &&!has("SC_CONTRACT","GEAR_SUCCESS")&&transferControls(floor);
 }
 private boolean transferControls(int floor){
  Point ok=find("UI_CONFIRM"),cancel=find("CANCEL_BUTTON");
  return ok!=null&&cancel!=null&&Math.abs(ok.y-cancel.y)<=5&&Math.abs(ok.x-cancel.x-230)<=16
     &&controlLight("UI_CONFIRM")>=125&&controlLight("CANCEL_BUTTON")>=92
     &&targetLevel(floor)==floor&&!blockedBy("DISABLE_7DAYS_DIFF_SOUL","I_ACCEPT","UI_REWARD","AD_CLOSE_RED");
 }
 boolean gearSuccess(int floor,int center){
  return has("GEAR_SUCCESS")&&picker()&&targetLevel(floor)==floor&&onlyPreset(center,presetRows())
      &&!blockedBy("GEAR_PROMPT","UI_CONFIRM","DISABLE_7DAYS_DIFF_SOUL");
 }
 boolean gearNotice(){
  return has("GEAR_SUCCESS","GEAR_CURRENT","SPIRIT_SUCCESS","SOUL_CURRENT","SC_REPLACED");
 }
 boolean alreadyEquipped(int floor,int center){
  Point use=find("GEAR_CURRENT"),spirit=find("SPIRIT_SUCCESS"),only=find("SOUL_CURRENT");
  boolean both=use!=null&&spirit!=null&&Math.abs(use.x-spirit.x)<12 && spirit.y-use.y>=42 && spirit.y-use.y<=62;
  // The shorter wording is also a prefix of the longer notification. Require a centered, separate line.
  boolean single=use==null&&spirit==null&&only!=null&&Math.abs(only.x-640)<=6;
  return (single||both)&&picker()&&targetLevel(floor)==floor&&onlyPreset(center,presetRows())
    &&!blockedBy("GEAR_PROMPT","UI_CONFIRM","DISABLE_7DAYS_DIFF_SOUL");
 }
 boolean presetClosed(int floor){
  // The floor title and team button are still visible behind the picker and its modal.
  return (Battle.dungeon(floor)==Battle.OROCHI?dungeon():scrollFire(floor)!=null)&&targetLevel(floor)==floor&&!picker()&&!blockedBy("GEAR_PROMPT","UI_CONFIRM")&&!gearNotice()
      &&presetRows().isEmpty();
 }
 Point rowButton(int y){
  Icon b=icons.get("SWAP");Mat area=gray().submat(y-21,y+22,861,918);
  try{Imgproc.matchTemplate(area,b.rgb,scores,Imgproc.TM_CCOEFF_NORMED);}
  finally{area.release();}
  Core.MinMaxLocResult m=Core.minMaxLoc(scores);
  return m.maxVal>.75?new Point(873+(int)m.maxLoc.x,y-9+(int)m.maxLoc.y):null;
 }
 // The enabled and disabled fire sprites match the same edges. Check gold pixels.
 boolean blueChecked(){
  int blue=0;
  for(int y=495;y<522;y+=2){
   frame.get(y,751,colors);
   for(int i=0;i<30*3;i+=6){
    int b=colors[i+2]&255;
    if(b>105&&b-(colors[i]&255)>45&&++blue>24)return true;
   }
  }
  return false;
 }
 boolean fireEnabled(){
  if(!has("COOP")||!has("CAPTAIN")||!has("GO","FIRE"))return false;
  int gold=0;
  for(int y=602;y<674;y+=3){
   frame.get(y,1178,colors);
   for(int i=0;i<82*3;i+=9){
    int r=colors[i]&255;
    if(r>180&&(colors[i+1]&255)>110&&r>(colors[i+2]&255)+55&&++gold>36)return true;
   }
  }
  return false;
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
  return mono(ref,240,74);
 }
 private static Mat mono(Bitmap ref,int width,int height){
  if(ref==null||ref.getWidth()!=width||ref.getHeight()!=height)return null;
  Mat raw=new Mat(),mono=new Mat();
  try{
   Utils.bitmapToMat(ref,raw);Imgproc.cvtColor(raw,mono,Imgproc.COLOR_RGBA2GRAY);
   return mono;
  }finally{raw.release();}
 }
 private static boolean hasText(Mat title){
  return hasText(title,110);
 }
 private static boolean hasText(Mat title,int threshold){
  Mat ink=new Mat();
  try{
   Imgproc.threshold(title,ink,threshold,255,Imgproc.THRESH_BINARY_INV);
   int count=Core.countNonZero(ink);
   return count>=12&&count<title.total()/2;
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
 private static final int LAST_FORMATION=7,FIRST_CENTER=254,LAST_CENTER=541;
 // A complete digit on a clipped card can guide scrolling. Only complete
 // cards may provide evidence for selecting a team.
 private int[] formationRows(boolean scrolling){
  int top=scrolling?234:FIRST_CENTER-8,bottom=scrolling?629:LAST_CENTER+8;
  Mat area=gray().submat(top,bottom,231,245),digit=new Mat();
  int[] centers=new int[LAST_FORMATION+1];
  int last=0,count=0;
  try{
   for(int n=1;n<=LAST_FORMATION;n++){
    Icon icon=icons.get("PRESET_NUM"+n);
    if(icon==null||icon.rgb.channels()!=1||icon.rgb.cols()!=9||icon.rgb.rows()!=13)return null;
    Imgproc.resize(icon.rgb,digit,new org.opencv.core.Size(11,16));
    Imgproc.matchTemplate(area,digit,scores,Imgproc.TM_CCOEFF_NORMED);
    Core.MinMaxLocResult match=Core.minMaxLoc(scores);
    double threshold=Math.max(.87,icon.min);
    if(match.maxVal<threshold)continue;
    int y=(int)match.maxLoc.y;
    Mat peak=scores.rowRange(Math.max(0,y-8),Math.min(scores.rows(),y+9));
    try{peak.setTo(Scalar.all(0));}finally{peak.release();}
    if(Core.minMaxLoc(scores).maxVal>=threshold)return null;
    int center=top+y+8;
    // Spacing can reject inconsistent readings, never fill in an unreadable digit.
    if(last>0&&Math.abs(center-centers[last]-120*(n-last))>4)return null;
    centers[n]=center;last=n;count++;
   }
   return count>=2?centers:null;
  }finally{area.release();digit.release();}
 }
 int formationScroll(int number){
  if(number<1||number>LAST_FORMATION||!has("FORMATION","PRESET_ENSURE"))return 0;
  int[] centers=formationRows(true);
  if(centers==null)return 0;
  for(int n=1;n<=LAST_FORMATION;n++)if(centers[n]>0){
   // Restore the original fixed anchors for the first three. For later rows
   // use the expected position only to scroll, never to select a card.
   if(number<=BATTLE_NUMBERS.length)return centers[n]<256+120*(n-1)-4?-1:0;
   int expected=centers[number]>0?centers[number]:centers[n]+120*(number-n);
   return expected<FIRST_CENTER?-1:expected>LAST_CENTER?1:0;
  }
  return 0;
 }
 // The caller verifies the selected group. The battle list renders cards at 125%.
 int numberedFormation(Bitmap ref,int number){
  if(number<1||number>LAST_FORMATION||!has("FORMATION","PRESET_ENSURE"))return -1;
  int center;
  if(number<=BATTLE_NUMBERS.length){
   if(!aligned(BATTLE_NUMBERS[number-1]))return -1;
   center=256+120*(number-1);
  }else{
   int[] centers=formationRows(false);
   if(centers==null||centers[number]==0)return -1;
   center=centers[number];
  }
  Mat card=cardGray(ref);if(card==null)return -1;
  try{return portraits(card,gray(),258,center-11,1.25)?center:-1;}
  finally{card.release();}
 }
 // Only complete cards on the two-column friends page are eligible for selection.
 private static Point friendSlot(int i){return new Point(353+293*(i%2),181+96*(i/2));}
 private static boolean validSlot(Point p){
  for(int i=0;i<6;i++)if(friendSlot(i).equals(p))return true;
  return false;
 }
 private boolean friendList(){return has("INVITE_ENSURE")&&has("LOAD_FRIEND");}
 // Several dialogs share the same buttons. Only the exit prompt over a room qualifies.
 Point leaveRoomConfirm(){
  if(!aligned("ROOM_LEAVE")||!has("COOP")||blockedBy("AGAIN","GEAR_PROMPT","I_ACCEPT","UI_REWARD","INVITE_ENSURE"))return null;
  Point title=find("ROOM_LEAVE"),cancel=find("CANCEL_BUTTON"),ok=find("YES_BUTTON"),confirm=find("UI_CONFIRM");
  if(cancel==null||ok==null||confirm==null||Math.abs(ok.x-confirm.x)>12||Math.abs(ok.y-confirm.y)>3
      ||Math.abs(ok.x-cancel.x-236)>5||Math.abs(ok.y-cancel.y)>3
      ||Math.abs(ok.x-title.x-121)>5||Math.abs(ok.y-title.y-124)>5)return null;
  Mat text=gray().submat(title.y-15,title.y+16,title.x-130,title.x+130);
  try{return Core.mean(text).val[0]>=150?checkedTap("YES_BUTTON",ok):null;}
  finally{text.release();}
 }
 // The broad room search tolerates other layouts. Only an intact title at
 // the correct seat-specific position is evidence for an automatic challenge.
 boolean soul11Room(){
  Icon room=icons.get("ROOM11");
  if(room==null||!has("COOP"))return false;
  int cx=has("CAPTAIN")?966:1021,cy=666;
  Mat reference=room.rgb;
  int x=cx-reference.cols()/2-4,y=cy-reference.rows()/2-4;
  int endX=x+reference.cols()+8,endY=y+reference.rows()+8;
  if(x<0||y<0||endX>frame.cols()||endY>frame.rows())return false;
  Mat area=(reference.channels()==1?gray():frame).submat(y,endY,x,endX);
  try{return match(area,reference,x,y,.95)!=null;}finally{area.release();}
 }
 // The room's permission label is distinct from the create-dialog checkbox.
 // Members have no edit pencil, so their label is shifted 55 pixels to the right.
 boolean createPanel(){
  // A scrolling banner can obscure the dialog title. The three field labels
  // are fixed below it. Neither route replaces the two-frame privacy check.
  return has("ROOM_CREATE")&&(has("CREATE_TITLE")||aligned("SC_CREATE_FIELDS")&&controlLight("SC_CREATE_FIELDS")>115);
 }
 boolean privateRoom(){return privateRoom(false);}
 boolean exitPrivateRoom(boolean originallyMember){return privateRoom(originallyMember);}
 private boolean privateRoom(boolean allowTransfer){
  Icon label=icons.get("ROOM_PRIVATE");
  if(label==null||!has("COOP")||has("INVITE_ENSURE","LOAD_FRIEND"))return false;
  Point p=find("ROOM_PRIVATE");
  if(p==null||Math.abs(p.y-(label.y+label.h/2))>4)return false;
  boolean captain=has("CAPTAIN");
  int offset=p.x-(label.x+label.w/2);
  if(Math.abs(offset-(captain?0:55))>5){
   // After a transfer the remaining player can retain the member label.
   // Accept this layout only when exiting an otherwise empty private room.
   if(!allowTransfer||!captain||Math.abs(offset-55)>5||!has("ADD_1")||!has("ADD_2")
       ||blockedBy("I_ACCEPT","UI_CONFIRM","ROOM_LEAVE","AGAIN","GEAR_PROMPT","UI_REWARD","TREASURE","AD_CLOSE_RED"))return false;
  }
  int x=p.x-label.rgb.cols()/2,y=p.y-label.rgb.rows()/2;
  Mat text=gray().submat(y,y+label.rgb.rows(),x,x+label.rgb.cols()),bright=new Mat();
  try{
   // Normalized correlation also matches a dimmed room behind a modal dialog.
   Imgproc.threshold(text,bright,135,255,Imgproc.THRESH_BINARY);
   return Core.countNonZero(bright)>=500;
  }finally{text.release();bright.release();}
 }
 // The invitation overlay hides ADD_1 while ADD_2 and the room header remain visible.
 boolean pairedRoom(){return has("COOP")&&has("ADD_2")&&!has("ADD_1","INVITE_ENSURE","LOAD_FRIEND");}
 private boolean selection(Point expected){
  if(!friendList())return false;
  if(expected!=null)return checkSelection(expected);
  if(noSelection==null)noSelection=checkSelection(null);
  return noSelection;
 }
 private boolean checkSelection(Point expected){
  Icon tick=icons.get("SELECTED");if(tick==null)return false;
  // Look for selection tint and the checkmark independently, including partial rows.
  for(int x:new int[]{353,646}){
   boolean here=expected!=null&&expected.x==x;
   Mat band=frame.submat(172,521,x+88,x+220),mask=new Mat();
   Mat checks=(tick.rgb.channels()==1?gray():frame).submat(172,521,x+241,x+291);
   try{
    Core.inRange(band,new Scalar(130,175,180),new Scalar(192,240,238),mask);
    if(here){
     // The glow extends above the card and down to the start of the next row.
     Mat selected=mask.submat(expected.y-172-7,expected.y-172+96,0,mask.cols());
     try{if(Core.countNonZero(selected)<6000)return false;selected.setTo(Scalar.all(0));}
     finally{selected.release();}
    }
    if(Core.countNonZero(mask)>150||tick.rgb.cols()>checks.cols()||tick.rgb.rows()>checks.rows())return false;
    Imgproc.matchTemplate(checks,tick.rgb,scores,Imgproc.TM_CCOEFF_NORMED);
    if(here){
     Core.MinMaxLocResult m=Core.minMaxLoc(scores);
     if(!(m.maxVal>=tick.min)||Math.abs(172+m.maxLoc.y-expected.y-1)>4)return false;
     int y=(int)m.maxLoc.y;
     Mat peak=scores.rowRange(Math.max(0,y-5),Math.min(scores.rows(),y+6));
     try{peak.setTo(Scalar.all(0));}finally{peak.release();}
    }
    if(Core.minMaxLoc(scores).maxVal>=tick.min)return false;
   }finally{band.release();mask.release();checks.release();}
  }
  return true;
 }
 private boolean friendPresent(Point p,boolean selected){
  Mat name=gray().submat(p.y+18,p.y+43,p.x+88,p.x+245);
  Mat strip=frame.submat(p.y+53,p.y+65,p.x+90,p.x+225);
  try{
   double[] c=Core.mean(strip).val;
   return (selected?c[2]-c[0]>22:c[0]-c[2]>55)&&hasText(name,selected?163:110);
  }finally{name.release();strip.release();}
 }
 Point inviteSlot(int x,int y){
  for(int i=0;i<6;i++){
   Point p=friendSlot(i);
   if(x>=p.x+84&&x<p.x+248&&y>=p.y+16&&y<p.y+55)
    return selection(null)&&friendPresent(p,false)?p:null;
  }
  return null;
 }
 // Read all populated slots, requiring an exact, unique text match and
 // independent agreement with the strokes seen in this session's yard.
 Point findMember(String name,NameGlyph yard,NameReader reader)throws Exception{
  if(name==null||name.isEmpty()||yard==null||!selection(null))return null;
  Point result=null;
  for(int i=0;i<6;i++){
   Point p=friendSlot(i);
   if(!friendPresent(p,false))continue;
   boolean same=yard.matchesCard(frame,p.x,p.y,false);
   boolean text=name.equals(reader.friend(frame,p.x,p.y));
   if(same!=text)return null;
   if(text){
    if(result!=null)return null;
    result=p;
   }
  }
  return result;
 }
 Bitmap inviteCard(Point p){
  return validSlot(p)&&selection(null)&&friendPresent(p,false)?snapshot(p.x+8,p.y+8,240,74):null;
 }
 private double correlation(Mat expected,Mat actual){
  Imgproc.matchTemplate(actual,expected,scores,Imgproc.TM_CCOEFF_NORMED);
  return scores.get(0,0)[0];
 }
 private boolean sameAvatar(Mat expected,Mat actual){
  // Animated details can shift even between adjacent frames. Check both raw
  // structure and the larger shapes, without smoothing the nickname.
  if(!(correlation(expected,actual)>=.60))return false;
  Mat a=new Mat(),b=new Mat();
  try{
   org.opencv.core.Size kernel=new org.opencv.core.Size(0,0);
   int border=Core.BORDER_DEFAULT|Core.BORDER_ISOLATED;
   Imgproc.GaussianBlur(expected,a,kernel,3,3,border);
   Imgproc.GaussianBlur(actual,b,kernel,3,3,border);
   return correlation(a,b)>=.86;
  }finally{a.release();b.release();}
 }
 private Point matchInvite(Bitmap ref,Point picked){
  if(!selection(picked))return null;
  Mat card=cardGray(ref);if(card==null)return null;
  Mat title=card.submat(10,35,80,237),face=card.submat(7,62,5,64);
  try{
   Core.MinMaxLocResult contrast=Core.minMaxLoc(face);
   if(!hasText(title)||contrast.maxVal-contrast.minVal<40)return null;
   Point found=null;
   for(int i=0;i<6;i++){
    Point p=friendSlot(i);boolean selected=p.equals(picked);
    if(!friendPresent(p,selected))continue;
    Mat name=gray().submat(p.y+18,p.y+43,p.x+88,p.x+245);
    Mat avatar=gray().submat(p.y+15,p.y+70,p.x+13,p.x+72);
    try{
     double similarity=correlation(title,name);
     if(similarity<.89)continue;
     // A checkmark tints the whole card. Require both name and face despite the tint.
     if(found!=null||!(similarity>=.97)||!sameAvatar(face,avatar))return null;
     if(selected){
      // The overlay halves glyph contrast. Compare the predicted luminance directly
      // so a one-character suffix change is not hidden by the rest of the name.
      Mat tinted=new Mat();
      try{
       title.convertTo(tinted,-1,.5,91);
       Core.absdiff(tinted,name,tinted);Imgproc.threshold(tinted,tinted,43,255,Imgproc.THRESH_BINARY);
       if(Core.countNonZero(tinted)>3)return null;
      }finally{tinted.release();}
     }else if(!sameLetters(title,name,0,0))return null;
     found=p;
    }finally{name.release();avatar.release();}
   }
   return found;
  }finally{title.release();face.release();card.release();}
 }
 Point locateInvite(Bitmap ref){return matchInvite(ref,null);}
 boolean onlyPicked(Point p,Bitmap ref){return validSlot(p)&&p.equals(matchInvite(ref,p));}
 private Point invitationText(){
  Point accept=find("I_ACCEPT");if(accept==null)return null;
  int x=accept.x+83,y=accept.y-40;
  if(x<0||x+220>frame.cols()||y<0||y+66>frame.rows())return null;
  Mat name=gray().submat(y,y+33,x,x+220),zone=gray().submat(y+33,y+66,x,x+220);
  Mat color=frame.submat(y+33,y+66,x,x+220),red=new Mat();
  try{
   Core.inRange(color,new Scalar(165,0,0),new Scalar(255,135,135),red);
   return hasText(name)&&hasText(zone,165)&&Core.countNonZero(red)>=25?new Point(x,y):null;
  }finally{name.release();zone.release();color.release();red.release();}
 }
 Bitmap incoming(){
  Point p=invitationText();return p==null?null:snapshot(p.x,p.y,220,66);
 }
 // The cog adds 90 px before both lines. The last 15 px now contain the
 // animated invite marker, so compare each text line up to that margin.
 boolean shiftedIncoming(Bitmap ref,Point accept){
  return sameLines(ref,new Point(accept.x+173,accept.y-40),205);
 }
 boolean sameIncoming(Bitmap ref){
  return sameLines(ref,invitationText(),220);
 }
 private boolean sameLines(Bitmap ref,Point p,int width){
  if(p==null||p.x<0||p.y<0||p.x+width>1280||p.y+66>720)return false;
  Mat card=mono(ref,220,66);if(card==null)return false;
  try{
   for(int y:new int[]{0,33}){
    Mat expected=card.submat(y,y+33,0,width),actual=gray().submat(p.y+y,p.y+y+33,p.x,p.x+width);
    try{
     if(!hasText(expected,y==0?110:165)||!(correlation(expected,actual)>=.97)
        ||!sameLetters(expected,actual,0,0))return false;
    }finally{expected.release();actual.release();}
   }
   return true;
  }finally{card.release();}
 }
 boolean has(String... keys){for(String k:keys)if(find(k)!=null)return true;return false;}
}
