package dev.y700.duallab;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;
import static dev.y700.duallab.Battle.*;

/** Optional raw-frame replay. Never use the scaled previews or generate templates from the inputs. */
final class ScrollReplay extends Replay {
 static final int[] SPIRIT_ROWS={134,257,379};
 static final int[] TOP={126,230,333,437,540,645,-1,-1,-1,-1};
 static final int[] BOTTOM={-1,-1,-1,-1,131,235,338,442,545,649};
 static Path directory;
 static String scene;

 static void raw(String name){
  scene=name;
  Path file=directory.resolve(name+".png");
  if(!Files.isRegularFile(file))throw new IllegalArgumentException("Missing raw frame "+file);
  Mat image=Imgcodecs.imread(file.toString());
  try{
   if(image.cols()!=1280||image.rows()!=720)throw new IllegalArgumentException("Expected 1280x720 PNG "+file);
   upload(image,Imgproc.COLOR_BGR2RGBA);
  }finally{image.release();}
 }
 static void verify(boolean ok,String what){check(ok,scene+" "+what);}
 static void noChallenge(int expected){
  for(int family:new int[]{SPIRIT,EVO}){
   int level=expected!=0&&dungeon(expected)==family?expected:code(family,0,1);
   verify(v.scrollFire(level)==null,"challenge hidden for "+DUNGEONS[family]);
  }
 }
 static void navigation(){
  raw("explore");
  verify(v.recoveryTree()!=null&&!v.navigationBlocked(),"unobstructed map");
  noChallenge(0);
  verify(v.courtyardTree()!=null&&v.has("SOUL_MAP","EXPLORATION_GOTO_SOUL_ZONE"),"map anchors");
  for(int d:new int[]{SPIRIT,EVO})verify(v.has("SC_MAP"+d),"entrance "+DUNGEONS[d]);
  for(int d:new int[]{SPIRIT,EVO}){
   raw(d==SPIRIT?"spiritPick":"evoPick");
   verify(v.has("SC_MENU"+d)&&v.courtyardTree()!=null,"four-column menu");
   noChallenge(0);
   verify(!v.navigationBlocked()&&v.recoveryTree()!=null,"menu navigation");
   for(int i=0;i<4;i++)verify(!v.scrollBoss(code(d,i,1)),"menu cannot identify a selected boss "+i);
  }
 }
 static void page(String name,int d,int target,int floor,int[] rows){
  raw(name);
  int wanted=code(d,target,Math.max(1,floor));
  verify(!v.has("SC_MENU"+d)&&v.scrollBoss(wanted),"selected boss");
  verify(ScrollFloor.selected(v,wanted)==floor,"selected row "+floor);
  for(int n=1;n<=rows.length;n++){
   int y=ScrollFloor.row(v,code(d,target,n)),expected=rows[n-1];
   verify(expected<0?y<0:Math.abs(y-expected)<=3,"row "+n+" expected y="+expected+", got "+y);
  }
  // A challenge button is shared by several bosses and layers. Only the full target code authorizes it.
  for(int family:new int[]{SPIRIT,EVO})for(int i=0;i<4;i++){
   boolean boss=family==d&&i==target;
   verify(v.scrollBoss(code(family,i,1))==boss,"boss "+family+"/"+i);
   for(int n=1;n<=(family==SPIRIT?3:10);n++){
    int candidate=code(family,i,n);
    verify(v.scrollLevel(candidate)==(boss&&floor==n?candidate:0),"target "+shortTitle(candidate));
   }
  }
  if(floor>0){
   verify(("SC_FIRE"+d).equals(v.scrollFire(wanted))&&!v.picker(),"visible challenge");
   verify(v.tapPoint("SC_FIRE"+d)!=null,"challenge within APK bounds");
   verify(v.presetClosed(wanted),"unobstructed challenge page");
   verify(!v.navigationBlocked(),"legitimate destination");
   if(name.equals("spiritLv3"))movedOverlay("UI_CONFIRM",665,449,360,()->v.scrollFire(wanted)!=null);
  }
 }
 static void overlays(){
  int first=code(SPIRIT,0,1),third=code(SPIRIT,0,3),ten=code(EVO,3,10);
  for(String name:new String[]{"spiritPreset","spiritGear","spiritGeared","spiritDone",
                                "evoPreset","evoSelected","evoGear","evoGeared"}){
   raw(name);
   int wanted=name.startsWith("evo")?ten:name.equals("spiritPreset")?first:third;
   noChallenge(wanted);
   verify(v.targetLevel(wanted)==wanted&&!v.presetClosed(wanted),"overlay retains selected target");
   boolean transfer=name.endsWith("Gear"),contract=name.equals("spiritGeared");
   verify(v.gearDialog(wanted)==transfer,"equipment confirmation");
   verify(v.contractPrompt(wanted,305)==contract,"contract confirmation");
   int wrong=wanted==first?third:first;
   verify(!v.gearDialog(wrong)&&!v.contractPrompt(wrong,305),"wrong floor cannot confirm");
   if(transfer||contract){
    verify(v.tapPoint("UI_CONFIRM")!=null,"confirmation within APK bounds");
    verify(v.navigationBlocked()&&v.recoveryTree()==null,"no navigation during confirmation");
    dimControl("UI_CONFIRM");
    verify(!v.gearDialog(wanted)&&!v.contractPrompt(wanted,305),"covered confirmation");
    raw(name);
    dimControl(contract?"SC_CONTRACT":"CANCEL_BUTTON");
    verify(!v.gearDialog(wanted)&&!v.contractPrompt(wanted,305),"incomplete transfer prompt");
   }
   if(!transfer&&!contract)verify(v.picker(),"preset still visible");
   if(name.equals("spiritDone"))verify(v.has("SC_REPLACED")&&v.onlyPreset(305,v.presetRows()),"contract receipt");
   if(name.equals("evoSelected"))verify(v.has("SHORT")&&!v.has("SC_DEPLOY"),"incomplete preset");
  }
  raw("evoTeamCreate");
  verify(v.createPanel()&&v.has("PRIVATE")&&v.blueChecked(),"invitation-only room");
  v.hits.put("CREATE_TITLE",null);
  verify(v.createPanel(),"fields visible under announcement");
  v.hits.put("ROOM_CREATE",null);
  verify(!v.createPanel(),"no create button");
  raw("spiritDeploy");
  verify(!v.createPanel(),"unrelated page");
  verify(v.has("SC_APPLIED")&&!v.picker()&&v.targetLevel(third)==third,"deployment receipt");
 }
 public static void main(String[] args)throws Exception{
  directory=Paths.get(args[0]);
  v=new Vision();
  wire=new Mat(720,1280,CvType.CV_8UC4,rgba);
  try{
   navigation();
   for(int i=0;i<4;i++){
    page("spirit"+i,SPIRIT,i,1,SPIRIT_ROWS);
    page("evo"+i,EVO,i,1,TOP);
   }
   page("spiritLv3",SPIRIT,0,3,SPIRIT_ROWS);
   page("evoBottom",EVO,3,0,BOTTOM); // The selected row is off screen.
   page("evoTen",EVO,3,10,BOTTOM);
   overlays();
  }finally{wire.release();v.close();}
  System.out.println("Scroll dungeon replay: "+checks+" checks, "+failed+" failures");
  if(failed!=0)System.exit(1);
 }
}
