package dev.y700.duallab;
import org.opencv.core.*;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;
import java.util.Arrays;
class Replay {
 static Vision v;
 static void load(String name,int side){
  Mat img=Imgcodecs.imread("out/fixtures/"+name+".png");
  Mat tile=img.submat(645,1475,34+1496*side,1510+1496*side);
  Imgproc.resize(tile,v.frame,new Size(1280,720));tile.release();img.release();
  Imgproc.cvtColor(v.frame,v.frame,Imgproc.COLOR_BGR2RGB);
  Imgproc.cvtColor(v.frame,v.gray,Imgproc.COLOR_RGB2GRAY);v.hits.clear();
 }
 static int failed=0,checks=0;
 static void check(boolean ok,String msg){checks++;if(!ok){System.err.println("FAILED "+msg);failed++;}}
 static void presetChecks(int side,Mat ref){
  load("duo",side);
  Mat first=v.snapshot(552,v.rowButton(176).y-11,240,74);
  Mat last=v.snapshot(552,v.rowButton(369).y-11,240,74);
  Mat numbered=ref.clone(),renamed=ref.clone(),changed=ref.clone(),blank=ref.clone();
  // Keep image variations in memory. Neither the tests nor the public source need real names.
  Imgproc.rectangle(numbered,new Point(0,0),new Point(39,22),Scalar.all(220),-1);
  Imgproc.rectangle(renamed,new Point(204,6),new Point(205,15),Scalar.all(25),-1);
  Imgproc.rectangle(changed,new Point(186,32),new Point(233,71),Scalar.all(150),-1);
  Imgproc.rectangle(blank,new Point(42,0),new Point(239,21),Scalar.all(220),-1);
  check(v.presetIndex(ref,Arrays.asList(last,first,numbered))==2,"reordered and renumbered "+side);
  check(v.presetIndex(ref,Arrays.asList(first,last))<0,"missing title "+side);
  check(v.presetIndex(ref,Arrays.asList(ref,numbered,last))<0,"duplicate title "+side);
  check(v.presetIndex(ref,Arrays.asList(changed))<0,"changed fourth slot "+side);
  check(v.presetIndex(ref,Arrays.asList(renamed))<0,"changed suffix "+side);
  check(v.presetIndex(blank,Arrays.asList(blank))<0,"blank title "+side);
  check(v.presetIndex(ref,Arrays.asList(blank,null))<0,"malformed card "+side);
  load("geared",side);
  Mat fresh=v.snapshot(552,v.rowButton(274).y-11,240,74);
  check(v.presetIndex(ref,Arrays.asList(first,fresh,last))==1,"remembered across frames "+side);
  load("team2",side);
  check(Math.abs(v.formationRow(first)-256)<5,"short title "+side);
  check(Math.abs(v.formationRow(last)-497)<5,"third row "+side);
  check(v.formationRow(changed)<0,"wrong battle portrait "+side);
  check(v.formationRow(renamed)<0,"changed battle suffix "+side);
  // A second plausible title at another scale must disqualify both rows.
  Mat area=v.gray.submat(243,317,216,456);
  Imgproc.cvtColor(ref,area,Imgproc.COLOR_RGB2GRAY);area.release();
  check(v.formationRow(ref)<0,"cross-scale duplicate "+side);
  for(Mat m:Arrays.asList(first,last,numbered,renamed,changed,blank,fresh))m.release();
 }
 public static void main(String[] args)throws Exception{
  v=new Vision();
  for(String name:"home nine ten eleven twelve thirteen room unlock empty gear geared prebattle team2 ready win treasure repeat map private team".split(" ")){
   load(name,0);StringBuilder line=new StringBuilder(name+" "+v.level()+" ");
   for(String k:v.icons.keySet())if(v.has(k))line.append(k+" ");
   System.out.println(line);
  }
  int n=9;
  for(String f:"nine ten eleven twelve thirteen".split(" ")){
   load(f,0);check(v.dungeon()&&v.level()==(n==9?0:n),"level "+f);n++;
  }
  load("empty",0);check(!v.fireEnabled(),"empty room");
  load("private",0);check(v.blueChecked()&&v.has("PRIVATE")&&v.has("CREATE_TITLE"),"private");
  load("gear",0);check(v.has("GEAR_PROMPT")&&v.has("UI_CONFIRM")&&v.has("CANCEL_BUTTON"),"gear");
  load("repeat",0);check(v.has("AGAIN")&&v.has("YES_BUTTON")&&v.has("CANCEL_BUTTON"),"repeat");
  for(int i=0;i<2;i++){
   load("duo",i);check(v.picker()&&v.level()==11,"preset"+i);
   int y=v.rowButton(274).y;Mat ref=v.snapshot(552,y-11,240,74);
   check(!v.picked(y),"wrong purple "+i);
   load("geared",i);check(v.picker()&&v.picked(y)&&v.same(ref,552,y-11),"confirm "+i);
   check(v.has("GEAR_SUCCESS"),"gear toast "+i);
   presetChecks(i,ref);
   load("room",i);check(v.has("COOP")&&v.has("ROOM11")&&v.has("GI_EMOJI_1","GI_EMOJI_2","GI_SPEAK"),"room"+i);
   check(v.has("CAPTAIN")== (i==0)&&v.fireEnabled()==(i==0),"leader "+i);
   check(v.has("LOCKED"),"lock "+i);
   load("unlock",i);check(!v.has("LOCKED")&&v.has("UNLOCKED"),"unlock "+i);
   load("prebattle",i);check(v.has("FORMATION")&&v.formationRow(ref)<0,"wrong roster "+i);
   load("team2",i);int pos=v.formationRow(ref);check(pos>0&&v.battleSelected(pos),"deploy "+i);
   load("ready",i);check(v.has("READY")&&v.has("PREP_ICON")&&!v.has("FORMATION"),"prepare "+i);
   load("win",i);check(v.has("VICTORY")&&!v.has("FALSE"),"victory "+i);
   load("treasure",i);check(v.has("TREASURE")&&!v.has("FALSE"),"treasure "+i);
   load("map",i);check(v.has("SOUL_MAP","EXPLORATION_GOTO_SOUL_ZONE")&&!v.has("FALSE","REWARD","WIN"),"end "+i);
  }
  System.out.println(checks+" checks, "+failed+" failures");
  if(failed!=0)System.exit(1);
 }
}
