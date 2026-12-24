package dev.y700.duallab;
import org.opencv.core.*;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;
import java.nio.ByteBuffer;
import java.util.Arrays;
class Replay {
 static Vision v;
 static final ByteBuffer rgba=ByteBuffer.allocateDirect(1280*720*4);
 static Mat wire;
 // Route every new frame through the production loader, including its cache reset.
 static void upload(Mat image,int conversion){
  Imgproc.cvtColor(image,wire,conversion);Core.flip(wire,wire,0);
  v.load(rgba);
 }
 static void load(String name,int side){
  Mat img=Imgcodecs.imread("out/fixtures/"+name+".png");
  Mat tile=img.submat(645,1475,34+1496*side,1510+1496*side);
  Mat scaled=new Mat();
  try{
   Imgproc.resize(tile,scaled,new Size(1280,720));
   upload(scaled,Imgproc.COLOR_BGR2RGBA);
  }finally{scaled.release();tile.release();img.release();}
 }
 static int failed=0,checks=0;
 static void check(boolean ok,String msg){checks++;if(!ok){System.err.println("FAILED "+msg);failed++;}}
 static void overwriteDigit(int x,int y,int w,int h,int offset){
  Mat other=v.frame.submat(y+offset,y+offset+h,x,x+w),target=v.frame.submat(y,y+h,x,x+w);
  try{other.copyTo(target);}finally{other.release();target.release();}
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
 }
 // Shift the real card strip, retaining its four portraits and deploy button.
 // Use the game's visible (clipped) fourth diamond, then the larger preset digits.
 static void shiftedBattleList(int side,int first,int shift){
  load("team2",side);
  int top=234+shift,height=Math.min(359,630-top);
  Mat strip=v.snapshot(188,234,480,height),four=v.snapshot(231,609,14,18);
  Mat target=v.frame.submat(top,top+height,188,668),digit=new Mat();
  try{
   Imgproc.rectangle(v.frame,new Point(188,234),new Point(667,629),Scalar.all(50),-1);
   strip.copyTo(target);
   for(int row=0;row<3;row++){
    int n=first+row,y=256+shift+120*row;
    if(n==4){
     Mat label=v.frame.submat(y-9,y+9,231,245);
     try{four.copyTo(label);}finally{label.release();}
    }else{
     Mat label=v.frame.submat(y-8,y+8,232,243);
     try{
      Imgproc.resize(v.icons.get("PRESET_NUM"+n).rgb,digit,new Size(11,16));
      Imgproc.cvtColor(digit,label,Imgproc.COLOR_GRAY2RGB);
     }finally{label.release();}
    }
   }
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  }finally{target.release();strip.release();four.release();digit.release();}
 }
 static void formationChecks(int side,Mat[] cards){
  if(!v.icons.containsKey("PRESET_NUM7")){
   check(v.formationScroll(7)==0,"missing battle digit templates "+side);
   return;
  }
  check(v.formationScroll(4)==1&&v.formationScroll(7)==1&&v.formationScroll(1)==0,"scroll past clipped fourth card "+side);
  shiftedBattleList(side,4,15);
  check(Math.abs(v.numberedFormation(cards[0],4)-271)<=2,"fourth battle diamond "+side);
  check(v.formationScroll(2)==-1&&v.formationScroll(7)==1,"scroll intermediate battle rows "+side);
  shiftedBattleList(side,4,48);
  Imgproc.rectangle(v.frame,new Point(231,414),new Point(244,434),Scalar.all(45),-1);
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  check(v.numberedFormation(cards[2],6)<0&&v.formationScroll(7)==1,"clipped card can guide scrolling only "+side);
  shiftedBattleList(side,5,30);
  for(int i=0;i<3;i++){
   int n=5+i;
   check(v.numberedFormation(cards[i],n)==286+120*i&&v.formationScroll(n)==0,"shifted battle row "+side+"/"+n);
  }
  check(v.formationScroll(4)==-1&&v.formationScroll(8)==0,"return from bottom or reject invalid number "+side);
  check(v.numberedFormation(cards[0],7)<0,"matching number with wrong portraits "+side);
  overwriteDigit(232,398,11,16,120);
  check(v.numberedFormation(cards[2],7)<0&&v.formationScroll(4)==0,"duplicate battle number "+side);
  shiftedBattleList(side,5,30);
  Imgproc.rectangle(v.frame,new Point(231,518),new Point(244,534),Scalar.all(45),-1);
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  check(v.numberedFormation(cards[2],7)<0&&v.formationScroll(7)==0,"do not extrapolate a hidden seventh diamond "+side);
  shiftedBattleList(side,5,43);
  check(v.numberedFormation(cards[2],7)==539,"seventh card at lower edge "+side);
  load("team2",side);
 }
 // Optional private frames. Verify each side against its own pre-transfer card.
 static void awakeningFormationChecks(){
  String root="out/v013/";
  String[] names={"evoSelected","evoRefMember35b"};
  for(int side=0;side<2;side++){
   if(!new java.io.File(root+names[side]+".png").isFile())return;
   for(int i=4;i<=9;i++)if(!new java.io.File(root+"evo35_0"+i+"_"+side+".png").isFile())return;
  }
  Mat[] refs=new Mat[2];
  try{
   for(int side=0;side<2;side++){
    loadRaw(root,names[side]);
    check(v.group(false)==2&&v.onlyPreset(402,v.presetRows()),"awakening preset 3,7 "+side);
    refs[side]=v.snapshot(552,391,240,74);
   }
   for(int side=0;side<2;side++)for(int i=4;i<=9;i++){
    String frame="evo35_0"+i+"_"+side;
    loadRaw(root,frame);
    check(v.group(true)==2,"awakening group "+frame);
    int pos=v.numberedFormation(refs[side],7);
    if(i<7){
     check(pos<0&&v.formationScroll(7)==1,"continue toward seventh card "+frame);
     continue;
    }
    check(pos==537&&v.battleSelected(pos)==(i==9),"seventh card and selection glow "+frame);
    check(v.formationScroll(7)==0&&v.formationScroll(4)==-1,"bottom of battle list "+frame);
    check(v.numberedFormation(refs[1-side],7)<0,"reject other account's portraits "+frame);
    check(v.numberedFormation(refs[side],5)<0&&v.numberedFormation(refs[side],6)<0,"reject wrong number "+frame);
   }
   // On a subsequent run the two accounts stopped at different scroll offsets.
   if(new java.io.File(root+"warmfail0.png").isFile()&&new java.io.File(root+"warmfail1.png").isFile()){
    loadRaw(root,"warmfail0");
    check(v.numberedFormation(refs[0],7)==537&&v.formationScroll(7)==0,"leader is already at seven");
    loadRaw(root,"warmfail1");
    check(v.numberedFormation(refs[1],7)<0&&v.formationScroll(7)==1,"use visible four and six to scroll further");
    check(v.formationScroll(6)==1&&v.formationScroll(4)==0,"sixth card is clipped, fourth is fully visible");
   }
  }finally{for(Mat ref:refs)if(ref!=null)ref.release();}
 }
 static void ordinalChecks(){
  load("../soul30/rosterBefore",1);check(!v.presetTop(),"scrolled group header");
  load("../soul30/topScroll",1);check(v.presetTop()&&v.group(false)==1,"default header unselected");
  load("../soul30/defaultGroup",1);check(v.presetTop()&&v.group(false)==0,"default header selected");
  Mat ref=v.snapshot(552,165,240,74);
  load("prebattle",1);
  check(v.group(true)==0&&v.numberedFormation(ref,1)==256,"default first squad");
  load("prebattle",0);
  check(v.numberedFormation(ref,1)<0,"same number and name but different portrait");
  ref.release();
  for(int side=0;side<2;side++){
   load("duo",side);Mat[] cards=new Mat[3];
   for(int i=0;i<3;i++){
    int cy=176+i*96;
    check(v.presetNumber(cy,i+1)&&!v.presetNumber(cy,i+2)&&!v.presetNumber(cy+8,i+1),"preset number "+side+"/"+i);
    cards[i]=v.snapshot(552,cy-11,240,74);
   }
   overwriteDigit(574,170,9,13,96);
   check(!v.presetNumber(176,1),"wrong diamond in first preset "+side);
   load("team2",side);
   for(int i=0;i<3;i++)check(v.numberedFormation(cards[i],i+1)==256+i*120,"battle number "+side+"/"+i);
   check(v.numberedFormation(cards[1],0)<0&&v.numberedFormation(cards[1],4)<0,"invalid or clipped battle row "+side);
   formationChecks(side,cards);
   Imgproc.rectangle(cards[1],new Point(42,0),new Point(239,21),Scalar.all(220),-1);
   check(v.numberedFormation(cards[1],2)==376,"title immaterial "+side);
   Imgproc.rectangle(cards[1],new Point(186,32),new Point(233,71),Scalar.all(150),-1);
   check(v.numberedFormation(cards[1],2)<0,"changed portrait in second team "+side);
   overwriteDigit(232,248,11,17,120);
   check(v.numberedFormation(cards[0],1)<0,"wrong diamond in first battle row "+side);
   for(Mat card:cards)card.release();
  }
 }
 static void dimControl(String key){
  java.awt.Point p=v.find(key);
  Mat ref=v.icons.get(key).rgb;
  int x=p.x-ref.cols()/2,y=p.y-ref.rows()/2;
  Mat area=v.frame.submat(y,y+ref.rows(),x,x+ref.cols());
  try{area.convertTo(area,-1,.55);}finally{area.release();}
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  check(v.find(key)!=null,"dimmed control still matches "+key);
 }
 static void noticeCrossChecks(String name,int cx,int cy,java.util.function.Supplier<java.awt.Point> cross){
  Mat scene=Mat.zeros(720,1280,CvType.CV_8UC3);
  try{
   for(String key:new String[]{"YARD_CLOSE","UI_BACK_RED"}){
    Mat crop=v.icons.get(key).rgb;
    int x=cx-crop.cols()/2,y=cy+(key.equals("YARD_CLOSE")?10:0)-crop.rows()/2;
    Mat target=scene.submat(y,y+crop.rows(),x,x+crop.cols());
    try{crop.copyTo(target);}finally{target.release();}
   }
   upload(scene,Imgproc.COLOR_RGB2RGBA);
   check(new java.awt.Point(cx,cy).equals(cross.get()),"full screen "+name+" notice cross");
   check((v.duelCross()==null)!=(v.skinCross()==null),name+" notice corner identifies only one layout");
   v.hits.put("UI_CONFIRM",new java.awt.Point(701,461));
   check(cross.get()==null,"dialog over "+name+" notice");
   v.hits.put("UI_CONFIRM",null);v.hits.put("UI_BACK_RED",new java.awt.Point(cx,cy+6));
   check(cross.get()==null,"disagreeing "+name+" notice crops");
   v.hits.put("UI_BACK_RED",new java.awt.Point(1186,64));v.hits.put("YARD_CLOSE",new java.awt.Point(1186,74));
   check(cross.get()==null,"card pack corner does not identify the "+name+" notice");
   scene.convertTo(scene,-1,.55);upload(scene,Imgproc.COLOR_RGB2RGBA);
   check(v.find("YARD_CLOSE")!=null&&v.find("UI_BACK_RED")!=null&&cross.get()==null,"dim "+name+" notice");
  }finally{scene.release();}
 }
 static void tapChecks(){
  load("gear",0);
  check(v.tapPoint("UI_CONFIRM")!=null,"allow the observed transfer dialog");
  v.hits.put("UI_CONFIRM",new java.awt.Point(804,440));
  check(v.tapPoint("UI_CONFIRM")!=null,"confirmation at +8");
  v.hits.put("UI_CONFIRM",new java.awt.Point(805,440));
  check(v.tapPoint("UI_CONFIRM")==null&&v.blockedBy("UI_CONFIRM"),"unsafe confirm still blocks");
  load("room",0);
  check(v.tapPoint("FIRE")!=null,"allow the observed challenge");
  v.hits.put("FIRE",new java.awt.Point(1198,639));
  check(v.tapPoint("FIRE")==null,"reject fire at -9");
  for(int y:new int[]{249,481}){
   check(v.checkedTap("I_ACCEPT",new java.awt.Point(124,y))!=null,"invitation band "+y);
   check(v.checkedTap("I_ACCEPT",new java.awt.Point(258,y),94,0)!=null,"gear at +8 "+y);
   check(v.checkedTap("I_ACCEPT",new java.awt.Point(259,y),94,0)==null,"gear at +9 "+y);
  }
  check(v.checkedTap("I_ACCEPT",new java.awt.Point(145,482))==null,"no vertical invite drift");
  check(v.checkedTap("HANA_CLAIM",new java.awt.Point(938,659))==null,"reward below its range");
  check(v.checkedTap("MAX_CONFIRM",new java.awt.Point(764,423))==null,"mail confirm too far right");
 }
 static void gearChecks(){
  for(int side=0;side<2;side++){
   load("duo",side);
   check(v.presetRows().equals(Arrays.asList(176,272,368)),"complete preset rows "+side);
   check(v.onlyPreset(176,v.presetRows())&&!v.onlyPreset(272,v.presetRows()),"initial selected row "+side);
   check(!v.presetClosed(11)&&!v.gearDialog(11)&&!v.gearSuccess(11,176),"picker alone "+side);
   Mat ref=v.snapshot(552,261,240,74);
   load("short",side);
   check(v.onlyPreset(side==0?272:176,v.presetRows()),"independent selection "+side);
   check(!v.gearSuccess(11,272)&&v.same(ref,552,261),"selection alone is not a transfer "+side);
   load("gear",side);
   check(v.gearDialog(11)==(side==0)&&!v.gearDialog(12)&&!v.presetClosed(11),"floor specific modal "+side);
   check(!v.gearSuccess(11,272),"confirmation alone is not success "+side);
   if(side==0){
    java.awt.Point cancel=v.find("CANCEL_BUTTON");
    v.hits.put("CANCEL_BUTTON",new java.awt.Point(cancel.x,cancel.y+10));
    check(!v.gearDialog(11),"unrelated cancel button");
    v.hits.put("CANCEL_BUTTON",null);check(!v.gearDialog(11),"incomplete transfer dialog");
    for(String key:new String[]{"UI_CONFIRM","CANCEL_BUTTON","GEAR_PROMPT"}){
     load("gear",0);dimControl(key);
     check(!v.gearDialog(11),"dim transfer "+key);
    }
   }
   load("geared",side);
   check(v.gearSuccess(11,272)&&!v.gearSuccess(11,176)&&!v.gearSuccess(12,272),"transfer confirmation "+side);
   check(!v.gearDialog(11)&&!v.presetClosed(11),"wait for picker to close "+side);
   v.hits.put("UI_CONFIRM",new java.awt.Point(754,440));
   check(!v.gearSuccess(11,272),"stale notification over another prompt "+side);
   ref.release();
  }
  load("eleven",0);
  check(v.presetClosed(11)&&!v.presetClosed(12),"back to expected floor");
  load("equipped",0);
  check(v.alreadyEquipped(11,272)&&!v.alreadyEquipped(11,176)&&!v.alreadyEquipped(12,272),"already worn, right side and floor");
  check(!v.gearSuccess(11,272)&&!v.gearDialog(11),"no transfer dialog for already worn");
  v.hits.put("SPIRIT_SUCCESS",null);check(!v.alreadyEquipped(11,272),"missing spirit confirmation");
  load("equipped",0);v.hits.put("GEAR_CURRENT",null);check(!v.alreadyEquipped(11,272),"missing gear confirmation");
  load("equipped",0);v.hits.put("UI_CONFIRM",new java.awt.Point(747,438));check(!v.alreadyEquipped(11,272),"fresh dialog");
  load("equipped",1);check(!v.alreadyEquipped(11,272)&&!v.gearNotice(),"no message on the other side");
  load("worn",1);
  check(v.alreadyEquipped(11,272)&&!v.alreadyEquipped(11,176)&&!v.alreadyEquipped(12,272),"only soul is already worn");
  check(!v.has("SPIRIT_SUCCESS")&&!v.gearSuccess(11,272),"one-line message is not a transfer");
  v.hits.put("SOUL_CURRENT",new java.awt.Point(610,240));
  check(!v.alreadyEquipped(11,272),"truncated long message");
  load("worn",0);check(!v.gearNotice(),"no confirmation in other window");
  load("repeat",0);
  check(!v.gearDialog(11)&&!v.presetClosed(11),"reinvite dialog is not transfer prompt");
 }
 static void copyCard(java.awt.Point from,java.awt.Point to,int width){
  Mat src=v.frame.submat(from.y,from.y+90,from.x,from.x+width);
  Mat dst=v.frame.submat(to.y,to.y+90,to.x,to.x+width);
  src.copyTo(dst);src.release();dst.release();
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
 }
 static void loadRaw(String name){loadRaw("out/v07/",name);}
 static void loadRaw(String root,String name){
  Mat image=Imgcodecs.imread(root+name+".png");
  try{upload(image,Imgproc.COLOR_BGR2RGBA);}finally{image.release();}
 }
 // The sign decoration can cover the right part of the receipt title. The
 // exposed characters must still be present at the original receipt position.
 static void partialReceiptChecks(String name,boolean bag){
  String label=(bag?"bag ":"sign ")+name;
  Imgproc.rectangle(v.frame,new Point(384,36),new Point(415,68),Scalar.all(226),-1);
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  if(bag)check(v.fortuneBagVisible()&&new java.awt.Point(640,692).equals(v.fortuneBagContinue())
      &&v.dailyFortuneClose()==null,"partly covered receipt under "+label);
  else check(!v.fortuneBagVisible()&&new java.awt.Point(871,107).equals(v.dailyFortuneClose()),
      "partly covered receipt under "+label);
  Mat prefix=v.snapshot(302,23,72,64),shifted=v.frame.submat(23,87,322,394);
  try{
   Imgproc.rectangle(v.frame,new Point(344,23),new Point(415,86),Scalar.all(0),-1);
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(!v.fortuneBagVisible()&&v.dailyFortuneClose()==null,"one receipt character under "+label);
   Imgproc.rectangle(v.frame,new Point(298,23),new Point(415,86),Scalar.all(0),-1);
   prefix.copyTo(shifted);
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(!v.fortuneBagVisible()&&v.dailyFortuneClose()==null,"misplaced receipt under "+label);
  }finally{prefix.release();shifted.release();}
 }
 // Reconstruct the observed layers with a real sign, the same full-size
 // bag and its six-character prompt from a battle reward, minus the blue tint.
 static void signBagChecks(String root,String name){
  if(!new java.io.File(root+"evo35_21_1.png").isFile())return;
  loadRaw(root,"evo35_21_1");
  check(!v.fortuneBagVisible(),"battle feedback is not a sign-in bag");
  Mat text=v.snapshot(550,678,180,32),bag=v.snapshot(491,378,304,272);
  loadRaw(root,name);
  Mat base=v.frame.clone();
  Mat body=v.frame.submat(378,650,491,795),prompt=v.frame.submat(678,710,550,730);
  try{
   Core.subtract(text,new Scalar(28,50,65),text);
   for(double dim:new double[]{.44,.54}){
    base.convertTo(v.frame,-1,dim);
    bag.copyTo(body);
    text.copyTo(prompt);
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(v.fortuneBagVisible()&&new java.awt.Point(640,692).equals(v.fortuneBagContinue()),"cumulative sign bag "+name+" dim="+dim);
    check(v.dailyFortuneClose()==null,"bag blocks sign X");
   }
   Mat overlay=v.frame.clone();
   try{
    partialReceiptChecks(name,true);
    for(int[] b:new int[][]{{840,78,900,140},{290,22,417,88},{460,230,798,320},
        {510,388,590,470},{510,470,620,550},{681,454,776,535},{565,516,714,599},
        {540,675,735,712},{637,675,670,712}}){
     overlay.copyTo(v.frame);
     Imgproc.rectangle(v.frame,new Point(b[0],b[1]),new Point(b[2],b[3]),Scalar.all(0),-1);
     upload(v.frame,Imgproc.COLOR_RGB2RGBA);
     if(b[1]==675||b[1]==230)check(v.fortuneBagVisible()&&v.fortuneBagContinue()==null,"obscured bag still covers receipt");
     else check(!v.fortuneBagVisible(),"missing sign bag evidence "+Arrays.toString(b));
    }
    for(String key:new String[]{"UI_CONFIRM","I_ACCEPT","UI_REWARD","YARD_CLOSE"}){
     upload(overlay,Imgproc.COLOR_RGB2RGBA);
     v.hits.put(key,new java.awt.Point(741,423));
     check(v.fortuneBagVisible()&&v.fortuneBagContinue()==null,"sign bag blocked by "+key);
    }
   }finally{overlay.release();}
  }finally{body.release();prompt.release();bag.release();text.release();base.release();}
 }
 static void fortuneChecks(){
  String root="out/v013/",negative=root+"daily30/a/";
  String[] frames=new java.io.File(negative).list((file,name)->name.endsWith(".png"));
  if(frames!=null)for(String name:frames){
   loadRaw(negative,name.substring(0,name.length()-4));
   check(v.dailyFortuneClose()==null,"no fortune above "+name);
   check(!v.fortuneCover(),"no sign blocking an ordinary list or receipt "+name);
   check(!v.fortuneBagVisible(),"no sign bag above "+name);
  }
  java.awt.Point expected=new java.awt.Point(871,107);
  String captures=System.getenv("CC_FORTUNE_FRAMES");
  if(captures!=null&&!captures.isEmpty())for(String account:new String[]{"main","clone"})for(int i=1;i<=3;i++){
   String name=account+i;
   loadRaw(captures+java.io.File.separator,name);
   check(v.fortuneCover()&&!v.fortuneBagVisible()&&expected.equals(v.dailyFortuneClose()),"live sign close "+name);
   v.hits.put("UI_CONFIRM",new java.awt.Point(740,420));
   check(v.dailyFortuneClose()==null,"modal over live sign "+name);
  }
  for(String name:new String[]{"d30rec0","d30rec1"}){
   if(!new java.io.File(root+name+".png").isFile())continue;
   signBagChecks(root,name);
   loadRaw(root,name);
   check(!v.fortuneBagVisible(),"ordinary sign is not a cumulative bag");
   check(expected.equals(v.dailyFortuneClose()),"fortune close only "+name);
   Mat original=v.frame.clone();
   try{
    partialReceiptChecks(name,false);
    original.copyTo(v.frame);
    // Do not bind to the serial, luck, item, accumulated prizes or guide.
    for(int[] b:new int[][]{{509,109,788,159},{582,359,695,466},{467,530,791,620},{824,360,1020,640}})
     Imgproc.rectangle(v.frame,new Point(b[0],b[1]),new Point(b[2],b[3]),Scalar.all(56),-1);
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(expected.equals(v.dailyFortuneClose()),"variable fortune content "+name);
    for(int[] b:new int[][]{{845,80,898,137},{300,21,416,82},{468,106,509,164},{469,335,522,369},
        {469,488,570,527},{457,236,793,306},{458,375,580,473},{949,150,1101,464}}){
     original.copyTo(v.frame);
     Imgproc.rectangle(v.frame,new Point(b[0],b[1]),new Point(b[2],b[3]),Scalar.all(0),-1);
     upload(v.frame,Imgproc.COLOR_RGB2RGBA);
     check(v.fortuneCover()&&v.dailyFortuneClose()==null,"masked fortune blocks receipt "+name+" "+Arrays.toString(b));
    }
    upload(original,Imgproc.COLOR_RGB2RGBA);
    v.hits.put("UI_CONFIRM",new java.awt.Point(740,420));
    check(v.dailyFortuneClose()==null,"modal over fortune "+name);
   }finally{original.release();}
  }
 }
 // Panning the courtyard moves the exploration lantern, not the bottom menu.
 static void shiftedCourtyard(){
  load("../soul30/stepYardScrollOpen",0);
  java.awt.Point p=v.find("LANTERN");
  if(p==null){check(false,"source courtyard lantern");return;}
  Mat icon=v.icons.get("LANTERN").rgb,base=v.frame.clone();
  int w=icon.cols(),h=icon.rows(),top=p.y-h/2;
  Mat old=base.submat(new Rect(p.x-w/2,top,w,h)),lamp=old.clone();
  try{
   old.setTo(Scalar.all(0));upload(base,Imgproc.COLOR_RGB2RGBA);
   check(v.atCourtyard()&&v.dailyYard()&&v.find("LANTERN")==null&&v.hanaEntry()!=null,
         "expanded courtyard without lantern, no invented target");
   for(int x:new int[]{495,912}){
    Mat target=base.submat(new Rect(x-w/2,top,w,h));
    try{
     lamp.copyTo(target);upload(base,Imgproc.COLOR_RGB2RGBA);
     check(new java.awt.Point(x,p.y).equals(v.find("LANTERN"))&&v.atCourtyard()&&v.dailyYard(),
           "shifted courtyard and navigation target "+x);
     target.convertTo(target,-1,.5);upload(base,Imgproc.COLOR_RGB2RGBA);
     check(!v.dailyYard(),"dimmed shifted lantern "+x);
     target.setTo(Scalar.all(0));
    }finally{target.release();}
   }
   base.setTo(Scalar.all(0));lamp.copyTo(old);upload(base,Imgproc.COLOR_RGB2RGBA);
   check(v.has("LANTERN")&&!v.atCourtyard()&&!v.dailyYard(),"lantern without courtyard controls");
  }finally{lamp.release();old.release();base.release();}
  for(int side=0;side<2;side++){
   String root="out/v013/",shot="yard48raw"+side;
   if(!new java.io.File(root+shot+".png").isFile())continue;
   loadRaw(root,shot);
   check(v.atCourtyard()&&v.dailyYard()&&(side==0?v.hanaEntry()!=null:v.dailyScroll()!=null),
         "native courtyard menu "+side);
  }
 }
 // Simulate a user-calibrated PNG that only covers one vertical position.
 // Its moved copy must veto the action without becoming an ordinary tap target.
 static void movedOverlay(String key,int x,int y,int initialY,java.util.function.BooleanSupplier allowed){
  Vision.Icon b=v.icons.get(key);
  int oldX=b.x,oldY=b.y,oldW=b.w,oldH=b.h;
  Mat base=v.frame.clone();
  try{
   b.x=x;b.y=initialY;b.w=b.rgb.cols();b.h=b.rgb.rows();
   upload(base,Imgproc.COLOR_RGB2RGBA);
   check(allowed.getAsBoolean(),"clear before "+key);
   Mat dest=v.frame.submat(y,y+b.h,x,x+b.w);
   try{b.rgb.copyTo(dest);}finally{dest.release();}
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.find(key)==null&&!allowed.getAsBoolean()&&v.find(key)==null,"veto only "+key);
   upload(base,Imgproc.COLOR_RGB2RGBA);
   check(allowed.getAsBoolean(),"clear after "+key);
  }finally{
   b.x=oldX;b.y=oldY;b.w=oldW;b.h=oldH;
   base.release();
  }
 }
 static void noteChecks(){
  String yard="../soul30/manualThreeYards";
  load(yard,0);
  check(v.find("YARD_NOTE")!=null&&v.find("YARD_NOTE").equals(v.dailyNote()),"live courtyard note");
  dimControl("YARD_NOTE");
  check(v.dailyYard()&&v.dailyNote()==null,"only the note is dimmed");
  load(yard,0);
  v.hits.put("MAIN_SCROLL_CLOSE",null);
  check(v.dailyYard()&&v.dailyNote()==null,"no lower courtyard control");
  load(yard,0);
  movedOverlay("UI_CONFIRM",665,449,360,()->v.dailyNote()!=null);
  movedOverlay("UI_REWARD",500,230,90,()->v.dailyNote()!=null);
  movedOverlay("I_ACCEPT",113,360,260,()->v.dailyNote()!=null);
  movedOverlay("AD_CLOSE_RED",975,145,100,()->v.dailyNote()!=null);
  movedOverlay("UI_BACK_RED",1080,157,80,()->v.dailyNote()!=null);
  movedOverlay("YARD_CLOSE",1180,109,33,()->v.dailyNote()!=null);
  load("map",0);
  movedOverlay("UI_CONFIRM",665,449,360,()->v.courtyardTree()!=null);
  // At the frame edge a smaller match cannot be sampled using the original width.
  load(yard,0);
  Vision.Icon note=v.icons.get("YARD_NOTE");
  int x=note.x,y=note.y,w=note.w,h=note.h;
  Mat small=new Mat();
  try{
   note.x=0;note.y=270;note.w=note.rgb.cols();note.h=note.rgb.rows();
   Imgproc.resize(note.rgb,small,new Size(),.8,.8,Imgproc.INTER_LINEAR);
   Mat area=v.frame.submat(270,270+small.rows(),0,small.cols());
   try{small.copyTo(area);}finally{area.release();}
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(new java.awt.Point(small.cols()/2,270+small.rows()/2).equals(v.dailyNote()),"scaled note at left edge");
  }finally{
   note.x=x;note.y=y;note.w=w;note.h=h;small.release();
  }
 }
 static void courtyardControls(){
  for(int side=0;side<2;side++){
   String root="out/v013/",shot="yard49both"+side;
   if(!new java.io.File(root+shot+".png").isFile())continue;
   loadRaw(root,shot);
   check(v.atCourtyard()&&v.dailyYard()&&v.has("LANTERN"),"both panned "+side);
   if(side==1)check(!v.has("YARD_NOTE")&&v.dailyScroll()!=null,"character covers note");
  }
  for(boolean open:new boolean[]{false,true}){
   String name=open?"../soul30/stepYardScrollOpen":"../soul30/manualThreeYards";
   load(name,0);
   v.hits.put("YARD_NOTE",null);
   check(v.atCourtyard()&&v.dailyYard()&&v.dailyNote()==null,"covered note "+open);
   if(!open){
    v.hits.put("UI_CONFIRM",new java.awt.Point(40,40));
    check(!v.atCourtyard()&&!v.dailyYard(),"blocked with covered note");
    v.hits.remove("UI_CONFIRM");
    v.hits.put("YARD_BONUS",null);
    check(!v.atCourtyard()&&!v.dailyYard(),"covered note without bonus");
    v.hits.remove("YARD_BONUS");
   }
   v.hits.remove("YARD_NOTE");
   v.hits.put("LANTERN",null);
   check(v.atCourtyard()&&v.dailyYard()&&v.yardBonus()!=null,"yard by controls "+open);
   check(open?v.hanaEntry()!=null&&v.dailyScroll()==null:v.hanaEntry()==null&&v.dailyScroll()!=null,
         "correct menu state "+open);
   for(String bad:new String[]{"I_ACCEPT","UI_BACK_YELLOW","UI_CONFIRM","UI_REWARD","YARD_PAGE","SOUL_TALISMAN"}){
    v.hits.put(bad,new java.awt.Point(40,40));
    check(!v.atCourtyard()&&!v.dailyYard(),"blocked fallback "+bad);
    v.hits.remove(bad);
   }
   for(String key:open?new String[]{"MAIN_GOTO_MALL","HANA_ENTRY","MAIN_GOTO_FRIENDS","MAIN_GOTO_SHIKIGAMI_RECORDS"}
                      :new String[]{"YARD_NOTE","MAIN_SCROLL_CLOSE"}){
    v.hits.put(key,null);
    check(!v.atCourtyard()&&!v.dailyYard(),"incomplete courtyard controls "+key);
    v.hits.remove(key);
   }
   if(open){
    v.hits.put("HANA_ENTRY",new java.awt.Point(690,670));
    check(!v.atCourtyard()&&!v.dailyYard(),"misaligned courtyard labels");
    v.hits.remove("HANA_ENTRY");
   }
   v.hits.put("YARD_BONUS",null);
   check(!v.atCourtyard()&&!v.dailyYard(),"no lantern or bonus "+open);
   v.frame.convertTo(v.frame,-1,.5);upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   v.hits.put("LANTERN",null);
   check(!v.atCourtyard()&&!v.dailyYard(),"dimmed courtyard controls "+open);
  }
 }
 static void recoveryChecks(){
  load("home",0);
  check(v.recoveryYard(),"unobstructed illuminated courtyard");
  load("eleven",0);
  for(String key:new String[]{"GEAR_CURRENT","SPIRIT_SUCCESS","SOUL_CURRENT","SC_REPLACED"}){
   v.hits.put(key,new java.awt.Point(640,300));
   check(v.recoveryTree()==null,"do not leave during change "+key);
   v.hits.remove(key);
  }
  load("home",0);
  for(String obstruction:new String[]{"I_ACCEPT","UI_REWARD","UI_CONFIRM","GEAR_PROMPT","VICTORY","COOP","AD_CLOSE_RED"}){
   v.hits.put(obstruction,new java.awt.Point(150,320));
   check(!v.recoveryYard(),"covered courtyard must not resume "+obstruction);
   v.hits.remove(obstruction);
  }
  for(String name:new String[]{"map","list","eleven"}){
   load(name,0);
   check(v.recoveryTree()!=null&&!v.navigationBlocked(),"safe tree page "+name);
   check(v.recoveryTree().equals(v.realmRecoveryTree()),"realm can use ordinary shortcut on "+name);
  }
  for(String name:new String[]{"duo","gear","geared","room","team","private","ready","win","repeat","treasure"}){
   load(name,0);
   check(v.recoveryTree()==null,"no recovery through action "+name);
   check(v.realmRecoveryTree()==null,"no realm shortcut through action "+name);
  }
  // Reproduce the offset of the guild's back + tree pair using the actual
  // control pixels. Keep the ordinary dungeon recovery contract unchanged.
  load("map",0);
  Mat header=v.snapshot(0,0,160,86),shift=v.frame.submat(0,86,10,170);
  try{header.copyTo(shift);}finally{shift.release();header.release();}
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  check(v.recoveryTree()==null&&new java.awt.Point(126,37).equals(v.realmRecoveryTree()),"guild offset only in realm recovery");
  v.hits.put("UI_BACK_YELLOW",null);
  check(v.realmRecoveryTree()==null,"missing guild arrow");
  load("map",0);
  v.hits.put("UI_BACK_RED",new java.awt.Point(990,130));
  check(v.navigationBlocked()&&!v.navigationBlocked(true)&&v.realmRecoveryTree()==null,"red back only for verified inventory");
  v.hits.put("UI_CONFIRM",new java.awt.Point(720,440));
  check(v.navigationBlocked(true),"card back never bypasses a confirmation");
  // An invitation can leave a readable challenge underneath it.
  load("eleven",0);
  Mat banner=v.icons.get("I_ACCEPT").rgb;
  Mat dst=v.frame.submat(310,310+banner.rows(),113,113+banner.cols());
  try{banner.copyTo(dst);}finally{dst.release();}
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  check(v.dungeon()&&v.level()==11&&v.has("I_ACCEPT")&&v.navigationBlocked()&&v.recoveryTree()==null,
        "invite above visible solo challenge");
  load("eleven",0);
  movedOverlay("I_ACCEPT",113,360,260,()->!v.navigationBlocked());
 }
 static void courtyardChecks(){
  recoveryChecks();
  shiftedCourtyard();
  noteChecks();
  courtyardControls();
  java.awt.Point tree=new java.awt.Point(116,37);
  for(String name:new String[]{"map","list","eleven","duo"}){
   load(name,0);check(!v.atCourtyard()&&tree.equals(v.courtyardTree()),"tree on "+name);
  }
  for(String name:new String[]{"room","team","private","gear","ready","repeat","treasure","win"}){
   load(name,0);check(v.courtyardTree()==null,"no shortcut on "+name);
  }
  load("home",0);check(v.atCourtyard()&&v.courtyardTree()==null,"already in courtyard");
  v.hits.put("LANTERN",null);v.hits.put("YARD_BONUS",null);
  check(!v.atCourtyard(),"missing courtyard lantern and fallback");
  load("home",1);check(v.has("UI_BACK_YELLOW")&&v.courtyardTree()==null,"arrow without tree");
  for(int x:new int[]{21,96}){
   load("map",1);
   Mat icon=v.frame.submat(17,57,x,x+40);
   try{icon.convertTo(icon,-1,.5);}finally{icon.release();}
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.courtyardTree()==null,"dimmed icon "+x);
  }
  load("map",0);v.hits.put("UI_BACK_YELLOW",null);
  check(v.courtyardTree()==null,"tree without arrow");
  load("map",1);v.hits.put("YARD_TREE",new java.awt.Point(126,37));
  check(v.courtyardTree()==null,"tree displaced");
  if(new java.io.File("out/v07/pre1.png").isFile()){
   loadRaw("pre1");check(tree.equals(v.courtyardTree()),"native arrow and tree");
   loadRaw("pending1");check(v.has("I_ACCEPT")&&v.courtyardTree()==null,"invitation above tree");
  }
 }
 static void dailySequence(){
  String[] frames={"manualThreeR3Left","manualThreeYards","stepYardScrollOpen",
    "stepBonusSoulTapped","stepBonusSoulCheck","stepYardScrollOpen","stepHanaOpen",
    "stepHanaCollect","stepHanaOff","stepHanaBack"};
  String[] expected={"TREE","OPEN","SHOW_BONUS","DISABLE_BONUS","HIDE_BONUS","ENTER","CLAIM","DISMISS","BACK","COMPLETE"};
  for(boolean close:new boolean[]{false,true}){
   DailyFinish end=new DailyFinish(true,close,3,3,12,new Object(),0,105,900,106);
   long now=0;
   for(int step=0;step<frames.length;step++){
    for(int side=0;side<2;side++){
     load("../soul30/"+frames[step],side);
     now=step*2000L+500+side*100;
     DailyFinish.View screen=v.finishView(end,side);
     int points=screen==DailyFinish.View.CLEAR?v.hanaProgress():-1;
     boolean open=screen==DailyFinish.View.CLEAR&&v.hanaChestOpen();
     check(end.observe(side,screen,now,points,open)==DailyFinish.Action.WAIT,"reject single sample "+frames[step]);
     String result=end.observe(side,screen,now+450,points,open).name();
     String want=side==0&&step==frames.length-1?"WAIT":expected[step];
     check(result.equals(want),frames[step]+" "+side+" "+screen+" saw "+result+" expected "+want);
     if(!want.equals("COMPLETE"))check(!end.authorize(now+450,true),"do not close early");
    }
   }
   check(end.authorize(now+500,true)==close,"both yards, run option "+close);
  }
 }
 static void hanaResult(int points,boolean open,String msg){
  int actual=v.hanaProgress();
  check(actual==points,msg+" points "+actual+" expected "+points);
  check(v.hanaChestOpen()==open,msg+" rightmost chest");
 }
 // Compose intermediate scores from local, same-font numerals. This tests
 // the stroke reader and the length boundary, not actual daily task payouts.
 static void hanaNumbers(String root){
  Mat[] digits=new Mat[10];
  Mat patch=new Mat();
  try{
   load("../soul30/stepHanaOff",0);digits[9]=v.snapshot(1140,190,10,14);
   loadRaw(root,"021-0-hana");digits[0]=v.snapshot(1150,190,10,14);
   loadRaw(root,"025-0-hanadone");
   digits[1]=v.snapshot(1130,190,10,14);
   digits[3]=v.snapshot(1140,190,10,14);
   digits[5]=v.snapshot(1150,190,10,14);
   // Milestone labels and the larger pass counter use a brighter text tint.
   int[] left={641,763,886,1008,681};
   for(int i=0;i<left.length;i++){
    boolean seven=i==4;
    Mat crop=v.gray().submat(seven?120:576,seven?136:590,left[i],left[i]+10);
    try{Imgproc.resize(crop,patch,new Size(10,14));}finally{crop.release();}
    Imgproc.threshold(patch,patch,seven?127:149,170,Imgproc.THRESH_BINARY);
    Mat glyph=digits[seven?7:2*i+2]=new Mat();
    Imgproc.cvtColor(patch,glyph,Imgproc.COLOR_GRAY2RGB);
   }
   for(int n=0;n<=100;n++){
    if(n==0)loadRaw(root,"021-0-hana");
    if(n==10)load("../soul30/stepHanaOpen",1);
    if(n==100)loadRaw(root,"025-0-hanadone");
    int value=n;
    for(int x=1150;x>=1130;x-=10){
     Mat cell=v.frame.submat(190,204,x,x+10);
     try{digits[value%10].copyTo(cell);}finally{cell.release();}
     value/=10;
     if(value==0)break;
    }
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    int actual=v.hanaProgress();
    check(actual==n,"composed daily score "+n+" read "+actual);
   }
  }finally{patch.release();for(Mat m:digits)if(m!=null)m.release();}
 }
 static void hanaEvidence(){
  // Keep the full progress bar, receipt, and four open chests. Only the last
  // chest changes. The lower-progress account supplies a real closed chest.
  load("../soul30/stepHanaOpen",1);
  Mat closed=v.snapshot(1117,538,50,38);
  try{
   load("../soul30/stepHanaOff",0);
   Mat target=v.frame.submat(538,576,1117,1167);
   try{closed.copyTo(target);}finally{target.release();}
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   hanaResult(100,false,"full bar with closed final chest");
  }finally{closed.release();}
  for(int[] mask:new int[][]{{1128,538,1160,545},{1131,548,1154,551},{1118,558,1128,564},{1142,559,1153,566}}){
   load("../soul30/stepHanaOff",0);
   Imgproc.rectangle(v.frame,new Point(mask[0],mask[1]),new Point(mask[2],mask[3]),Scalar.all(60),-1);
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   hanaResult(100,false,"incomplete chest "+mask[0]);
  }
  for(int x:new int[]{1125,1130,1140,1150}){
   load("../soul30/stepHanaOff",0);
   Imgproc.rectangle(v.frame,new Point(x,190),new Point(x+(x==1125?4:9),203),Scalar.all(40),-1);
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   hanaResult(-1,true,"missing colon or digit "+x);
  }
  String root="out/v013/daily30/b/";
  String[] names={"021-0-hana","022-1-hana","023-0-hanaprice","024-1-hanaprice","025-0-hanadone","026-1-hanadone"};
  for(int i=0;i<names.length;i++){
   if(!new java.io.File(root+names[i]+".png").isFile())continue;
   loadRaw(root,names[i]);
   hanaResult(i<2?0:i<4?-1:100,i>=4,names[i]);
  }
  if(new java.io.File(root+names[0]+".png").isFile()&&new java.io.File(root+names[4]+".png").isFile())
   hanaNumbers(root);
 }
 static void dailyMailChecks(){
  String root="out/v013/";
  if(!new java.io.File(root+"red51raw0.png").isFile())return;
  DailyFinish end=new DailyFinish(true,false,0,3,12,new Object(),0,105,900,106);
  for(int side=0;side<2;side++){
   loadRaw(root,"red51raw"+side);
   check(v.finishView(end,side)==DailyFinish.View.PACKET
     &&new java.awt.Point(262,523).equals(v.dailyPacket()),"bag with different carrier "+side);
  }
  if(new java.io.File(root+"yard49both1.png").isFile()){
   loadRaw(root,"yard49both1");
   check(v.finishView(end,1)==DailyFinish.View.PACKET
      &&new java.awt.Point(127,523).equals(v.dailyPacket()),"pan follows the packet");
   loadRaw(root,"yard49both0");
   check(v.finishView(end,0)==DailyFinish.View.ENTRY,"off-screen bag does not block Hana");
   loadRaw(root,"red51raw1");
  }
  Vision.Icon prompt=v.icons.remove("MAIL_PROMPT");
  try{check(v.finishView(end,0)==DailyFinish.View.SCROLL,"skip if prompt template missing");}
  finally{v.icons.put("MAIL_PROMPT",prompt);}
  Mat bag=v.snapshot(247,507,30,32);
  try{
   loadRaw(root,"red51back1");
   check(v.dailyYard()&&v.dailyPacket()==null&&v.finishView(end,0)==DailyFinish.View.SCROLL,
     "carrier without packet is not a target");
   for(int x:new int[]{83,425}){
    Mat dst=v.frame.submat(455,487,x,x+30);
    try{bag.copyTo(dst);}finally{dst.release();}
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    if(x==83)check(v.finishView(end,0)==DailyFinish.View.PACKET
       &&new java.awt.Point(98,471).equals(v.dailyPacket()),"only bag pixels on unrelated background");
    else check(v.dailyPacket()==null,"reject two matching bags");
   }
   for(int i=0;i<2;i++){
    loadRaw(root,"red51raw0");
    int x=247+i*7,y=507+i*13;
    Imgproc.rectangle(v.frame,new Point(x,y),new Point(x+13,y+15),Scalar.all(230),-1);
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(v.dailyPacket()==null,"missing tag character "+i);
   }
  }finally{bag.release();}
  loadRaw(root,"red51opened3");
  check(v.finishView(end,0)!=DailyFinish.View.MAIL_PROMPT&&v.dailyPacket()==null,"unsolicited prompt or dim bag");
  end.observe(0,DailyFinish.View.PACKET,100,-1,false,262,523);
  check(end.observe(0,DailyFinish.View.PACKET,500,-1,false,262,523)==DailyFinish.Action.OPEN_PACKET,"open mail");
  for(int x:new int[]{453,703,804,611}){
   loadRaw(root,"red51opened3");
   int y=x==611?318:283;
   Imgproc.rectangle(v.frame,new Point(x,y),new Point(x+24,y+31),new Scalar(200,180,155),-1);
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.finishView(end,0)==DailyFinish.View.UNKNOWN,"altered mail message "+x);
  }
  loadRaw(root,"red51opened3");
  check(v.finishView(end,0)==DailyFinish.View.MAIL_PROMPT&&!v.maxLevelExtraction(),"exact daily mail prompt");
  v.hits.put("MAX_CANCEL",null);
  check(v.finishView(end,0)==DailyFinish.View.UNKNOWN,"both mail controls required");
  end.observe(0,DailyFinish.View.MAIL_PROMPT,1700);
  check(end.observe(0,DailyFinish.View.MAIL_PROMPT,2100)==DailyFinish.Action.CONFIRM_MAIL,"confirm mail");
  loadRaw(root,"red51got0");
  check(v.finishView(end,0)==DailyFinish.View.UNKNOWN,"intermediate courtyard after confirm");
  load("../soul30/stepHanaCollect",0);
  check(v.finishView(end,0)==DailyFinish.View.UNKNOWN,"Hana receipt cannot substitute for mail");
  loadRaw(root,"red51got2");
  check(v.finishView(end,0)==DailyFinish.View.MAIL_REWARD&&!v.hanaReward(),"mail receipt on dark yard");
  if(new java.io.File(root+"red51live3_1.png").isFile()){
   DailyFinish.View[] views={DailyFinish.View.PACKET,DailyFinish.View.MAIL_PROMPT,DailyFinish.View.MAIL_REWARD};
   DailyFinish.Action[] actions={DailyFinish.Action.OPEN_PACKET,DailyFinish.Action.CONFIRM_MAIL,DailyFinish.Action.DISMISS_MAIL};
   for(int i=0;i<views.length;i++)for(int frame=0;frame<2;frame++){
    loadRaw(root,"red51live"+i+"_"+frame);
    DailyFinish.View view=v.finishView(end,1);
    java.awt.Point p=view==DailyFinish.View.PACKET?v.dailyPacket():null;
    DailyFinish.Action action=end.observe(1,view,100+i*2000+frame*500,-1,false,p==null?-1:p.x,p==null?-1:p.y);
    check(view==views[i]&&action==(frame==0?DailyFinish.Action.WAIT:actions[i]),"clone packet "+i+"/"+frame);
   }
   loadRaw(root,"red51live3_1");
   check(v.dailyPacket()==null&&v.finishView(end,1)==DailyFinish.View.SCROLL&&end.awaitingMailReward(0)
      &&!end.rewardSeen(1)&&end.progress(1)==-1,"clone receipt leaves owner and Hana unchanged");
  }
 }
 static void hanaChecks(){
  dailySequence();
  hanaEvidence();
  for(int side=0;side<2;side++){
   load("../soul30/manualThreeR3Left",side);
   check(!v.dailyYard()&&v.courtyardTree()!=null,"return from map "+side);
   load("../soul30/manualThreeYards",side);
   check(v.dailyYard()&&v.dailyScroll()!=null&&v.hanaEntry()==null,"collapsed courtyard "+side);
   v.hits.put("MAIN_SCROLL_CLOSE",null);
   check(v.dailyScroll()==null,"unknown scroll skin "+side);
   for(String shot:new String[]{"stepYardScrollOpen","stepHanaBack"}){
    load("../soul30/"+shot,side);
    check(v.dailyYard()&&v.dailyScroll()==null&&new java.awt.Point(794,637).equals(v.hanaEntry()),shot+" menu "+side);
    check(!v.hanaToday()&&v.hanaClaim()==null&&!v.hanaClaimed(),"not a task page "+side);
    Imgproc.rectangle(v.frame,new Point(753,590),new Point(832,657),Scalar.all(190),-1);
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(v.hanaEntry()!=null,"changed illustration "+side);
    v.hits.put("MAIN_GOTO_FRIENDS",null);
    check(v.hanaEntry()==null&&v.dailyScroll()==null,"incomplete menu "+side);
    v.hits.put("I_ACCEPT",new java.awt.Point(150,320));
    check(!v.dailyYard(),"invitation over courtyard "+side);
   }
   for(int frame:new int[]{11,12}){
    load("../v093/run/r4end-"+frame,side);
    DailyFinish task=new DailyFinish(true,true,0,3,12,new Object(),0,105,900,106);
    check(v.finishView(task,side)==DailyFinish.View.REWARDS_TAB&&v.hanaTaskTab()!=null&&v.hanaClaim()==null,"rewards tab "+frame+"/"+side);
    hanaResult(-1,false,"rewards tab "+frame+"/"+side);
    v.hits.put("I_ACCEPT",new java.awt.Point(150,320));
    check(v.hanaTaskTab()==null,"invitation blocks task switch");
   }
   load("../soul30/stepHanaOpen",side);
   check(v.hanaTaskTab()==null,"already on task list "+side);
   check(!v.dailyYard()&&v.hanaToday()&&!v.hanaReward()&&!v.hanaClaimed(),"today before claim "+side);
   hanaResult(side==0?100:55,side==0,"before claim "+side);
   check(new java.awt.Point(938,633).equals(v.hanaClaim()),"claim target "+side);
   v.hits.put("HANA_CLAIM",null);
   check(!v.hanaClaimed(),"missing button is insufficient "+side);
   v.hits.put("HANA_FIRST_GO",new java.awt.Point(1036,269));
   check(!v.hanaClaimed(),"unresolved badge "+side);
   load("../soul30/stepHanaCollect",side);
   check(v.hanaTaskTab()==null,"reward popup not rewards tab "+side);
   check(v.hanaReward()&&!v.hanaToday()&&!v.hanaClaimed()&&v.hanaClaim()==null,"reward modal "+side);
   hanaResult(-1,false,"reward modal "+side);
   v.hits.put("UI_REWARD",null);
   check(!v.hanaToday()&&!v.hanaClaimed(),"unknown dark overlay "+side);
   load("../soul30/stepHanaOff",side);
   check(v.hanaToday()&&!v.hanaReward()&&v.hanaClaim()==null&&v.hanaClaimed(),"claimed "+side);
   hanaResult(100,true,"after claim "+side);
   check(v.find("UI_BACK_YELLOW")!=null&&v.courtyardTree()==null,"normal back only "+side);
   v.hits.put("HANA_TODAY",null);check(!v.hanaClaimed(),"missing today tab "+side);
   hanaResult(-1,false,"missing today tab "+side);
   load("../v093/run/45taskTab",side);
   check(v.hanaTaskTab()==null&&v.hanaToday()&&v.hanaClaimed()&&v.hanaClaim()==null,"today after changing tabs "+side);
   hanaResult(100,true,"after changing tabs "+side);
   v.hits.put("I_ACCEPT",new java.awt.Point(150,320));
   hanaResult(-1,false,"invitation over chest page "+side);
   for(String shot:new String[]{"manualThreeYards","stepHanaOpen","stepHanaOff"}){
    load("../soul30/"+shot,side);
    v.frame.convertTo(v.frame,-1,.6);upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(!v.dailyYard()&&!v.hanaToday()&&!v.hanaClaimed()&&v.hanaClaim()==null,"dimmed "+shot+" "+side);
    hanaResult(-1,false,"dimmed "+shot+" "+side);
   }
   for(String shot:new String[]{"stepDailyTabsLit","stepSoulChallengePage","stepDailyBothResult","manualThreeR3Left"}){
    load("../soul30/"+shot,side);
    check(!v.dailyYard()&&v.dailyScroll()==null&&v.hanaEntry()==null&&!v.hanaToday()&&v.hanaClaim()==null
      &&!v.hanaClaimed()&&!v.hanaReward(),"unrelated page "+shot+" "+side);
   }
  }
 }
 static void bonusChecks(){
  for(int side=0;side<2;side++){
   load("../soul30/stepYardScrollOpen",side);
   check(new java.awt.Point(377,55).equals(v.yardBonus()),"yard bonus "+side);
   check(v.soulBonusState()==-1&&v.soulBonusToggle()==null,"closed bonus panel "+side);
   v.hits.put("UI_CONFIRM",new java.awt.Point(730,460));
   check(v.yardBonus()==null,"covered yard "+side);
   load("../soul30/stepBonusSoulCheck",side);
   check(v.yardBonus()==null&&v.soulBonusState()==0&&v.soulBonusToggle()==null,"red bonus "+side);
   Mat redWheel=v.snapshot(855,136,36,36);
   load("../soul30/stepBonusSoulTapped",side);
   Mat wheel=v.frame.submat(136,172,855,891);
   try{redWheel.copyTo(wheel);}finally{redWheel.release();wheel.release();}
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.soulBonusState()==-1&&v.soulBonusToggle()==null,"gold strip, unlit wheel "+side);
   // The live panel captures were recorded over the dungeon. Vary the
   // surrounding page synthetically without changing the actual panel.
   load("../soul30/stepBonusSoulTapped",side);
   Mat panel=v.snapshot(355,112,570,430);
   load("../soul30/stepYardScrollOpen",side);
   v.frame.convertTo(v.frame,-1,.55);
   Mat overYard=v.frame.submat(112,542,355,925);
   try{panel.copyTo(overYard);}finally{panel.release();overYard.release();}
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.yardBonus()==null&&v.soulBonusState()==1&&v.soulBonusToggle()!=null,"synthetic courtyard backdrop "+side);
   for(String shot:new String[]{"stepBonusSoulTapped","stepBonusBeforeDismiss"}){
    load("../soul30/"+shot,side);
    check(v.soulBonusState()==1&&new java.awt.Point(873,154).equals(v.soulBonusToggle()),shot+" wheel "+side);
   }
   v.hits.put("I_ACCEPT",new java.awt.Point(140,320));
   check(v.soulBonusState()==-1&&v.soulBonusToggle()==null,"covered bonus "+side);
   load("../soul30/stepBonusSoulTapped",side);
   Mat row=v.frame.submat(123,185,360,915),other=v.frame.submat(257,319,360,915);
   try{row.copyTo(other);}finally{row.release();other.release();}
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.soulBonusState()==-1&&v.soulBonusToggle()==null,"two timed rows "+side);
   Imgproc.rectangle(v.frame,new Point(355,118),new Point(919,188),Scalar.all(44),-1);
   upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.soulBonusState()==1&&new java.awt.Point(873,288).equals(v.soulBonusToggle()),"shifted row "+side);
   for(int[] patch:new int[][]{{375,130,423,178},{730,140,751,166},{855,136,890,172},{775,146,789,162}}){
    load("../soul30/stepBonusSoulTapped",side);
    Imgproc.rectangle(v.frame,new Point(patch[0],patch[1]),new Point(patch[2],patch[3]),Scalar.all(210),-1);
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(v.soulBonusState()==-1&&v.soulBonusToggle()==null,"missing row evidence "+patch[0]+" "+side);
   }
   load("../soul30/stepBonusSoulTapped",side);
   v.frame.convertTo(v.frame,-1,.55);upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   check(v.soulBonusState()==-1&&v.soulBonusToggle()==null,"dimmed bonus "+side);
  }
 }
 static void leaveChecks(){
  load("../soul30/leave1",0);
  check(new java.awt.Point(762,439).equals(v.leaveRoomConfirm()),"room exit button");
  for(String key:new String[]{"COOP","CANCEL_BUTTON","YES_BUTTON","UI_CONFIRM"}){
   java.awt.Point p=v.hits.put(key,null);
   check(v.leaveRoomConfirm()==null,"missing "+key+" on exit");
   v.hits.put(key,p);
  }
  v.hits.put("CANCEL_BUTTON",new java.awt.Point(526,449));
  check(v.leaveRoomConfirm()==null,"misaligned exit buttons");
  load("../soul30/leave1",0);
  Imgproc.rectangle(v.frame,new Point(568,301),new Point(593,329),Scalar.all(198),-1);
  upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  check(v.leaveRoomConfirm()==null,"missing character in exit prompt");
  load("../soul30/leave1",0);v.frame.convertTo(v.frame,-1,.55);upload(v.frame,Imgproc.COLOR_RGB2RGBA);
  check(v.leaveRoomConfirm()==null,"dimmed exit dialog");
  for(String name:new String[]{"repeat","gear","room","private","invite07","team"})
   {load(name,0);check(v.leaveRoomConfirm()==null,"not room exit "+name);}
 }
 static void joinedRoom(String label,int side){
  boolean captain=side==0;
  check(v.pairedRoom()&&v.privateRoom()&&v.soul11Room(),label+" private floor 11 pair");
  check(v.has("GI_EMOJI_1","GI_EMOJI_2","GI_SPEAK")&&!v.has("I_ACCEPT","UI_CONFIRM","AGAIN",
        "INVITE_ENSURE","LOAD_FRIEND","DISABLE_7DAYS_DIFF_SOUL"),label+" unobstructed room");
  check(v.has("CAPTAIN")==captain&&v.fireEnabled()==captain&&v.has("FIRE")==captain,label+" challenge role");
  check(new java.awt.Point(966+55*side,666).equals(v.find("ROOM11")),label+" floor title center");
  check(new java.awt.Point(525+55*side,657).equals(v.find("ROOM_PRIVATE")),label+" privacy center");
 }
 static void roomFloorChecks(){
  for(String name:new String[]{"empty07","accept07"}){
   load(name,0);
   check(v.has("CAPTAIN")&&v.has("ADD_1")&&v.has("ADD_2")&&v.soul11Room()&&v.privateRoom()
         &&!v.pairedRoom()&&!v.fireEnabled(),name+" empty room permits inviting but not challenging");
  }
  for(int side=0;side<2;side++){
   for(String name:new String[]{"room","unlock","../soul30/manualThreeJoined","../soul30/manualThreeR2Joined",
       "../v093/run/r3renew-5","../v093/run/r3end-1","../v093/run/r4end-1","../v093/run/r5end-1"}){
    if(name.startsWith("../")&&!new java.io.File("out/fixtures/"+name+".png").isFile())continue;
    load(name,side);joinedRoom(name+" "+side,side);
   }
   for(String prefix:new String[]{"room","repeatRoom"}){
    if(!new java.io.File("out/v07/"+prefix+side+".png").isFile())continue;
    loadRaw(prefix+side);joinedRoom("native "+prefix+side,side);
   }
   // Test the native title in memory. The ordinary search still finds text
   // at the other seat's location and even tolerates a missing character.
   if(new java.io.File("out/v07/repeatRoom"+side+".png").isFile())loadRaw("repeatRoom"+side);
   else load("unlock",side);
   int x=913+55*side,y=656;
   Mat original=v.frame.clone(),title=original.submat(y,y+20,x,x+107);
   try{
    for(int[] shift:new int[][]{{4,-4},{-4,4},{0,5},{-5,0},{side==0?55:-55,0},{-130,0},{120,0}}){
     original.copyTo(v.frame);
     Imgproc.rectangle(v.frame,new Point(x,y),new Point(x+106,y+19),Scalar.all(30),-1);
     int dx=x+shift[0],dy=y+shift[1];
     Mat dest=v.frame.submat(dy,dy+20,dx,dx+107);
     try{title.copyTo(dest);}finally{dest.release();}
     upload(v.frame,Imgproc.COLOR_RGB2RGBA);
     boolean close=Math.max(Math.abs(shift[0]),Math.abs(shift[1]))<=4;
     check(v.has("ROOM11")&&v.soul11Room()==close&&v.privateRoom()&&v.pairedRoom(),
           "floor offset "+side+" "+Arrays.toString(shift));
    }
    for(int left:new int[]{0,18,36,54,72,89}){
     original.copyTo(v.frame);
     Imgproc.rectangle(v.frame,new Point(x+left,y),new Point(x+left+17,y+19),Scalar.all(30),-1);
     upload(v.frame,Imgproc.COLOR_RGB2RGBA);
     check(!v.soul11Room()&&v.privateRoom()&&v.pairedRoom(),"partially hidden floor "+side+"/"+left);
    }
   }finally{title.release();original.release();}
  }
  load("room",0);Vision.Icon floor=v.icons.remove("ROOM11");
  try{check(!v.soul11Room(),"missing room floor template");}finally{v.icons.put("ROOM11",floor);}
 }
 static void roomPrivacy(){
  for(int side=0;side<2;side++){
   load("room",side);check(v.privateRoom(),"invitation-only room "+side);
   int x=429+side*55;
   // Omit 不 in 不公开 while retaining the rest, then mask the invite-only suffix.
   for(int k=0;k<2;k++){
    load("room",side);
    Imgproc.rectangle(v.frame,new Point(x+(k==0?0:82),643),new Point(x+(k==0?25:191),671),Scalar.all(12),-1);
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(!v.privateRoom(),"partial permission label "+side+" "+k);
   }
   load("room",side);
   Mat label=v.frame.submat(643,672,x,x+192),copy=label.clone();
   try{
    label.convertTo(label,-1,.3);upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(!v.privateRoom(),"permission obscured by modal "+side);
    Mat shifted=v.frame.submat(643,672,x+10,x+202);
    try{copy.copyTo(shifted);}finally{shifted.release();}
    upload(v.frame,Imgproc.COLOR_RGB2RGBA);
    check(!v.privateRoom()&&v.has("ROOM_PRIVATE"),"misplaced permission label "+side);
   }finally{copy.release();label.release();}
  }
  load("empty07",0);check(v.privateRoom()&&!v.pairedRoom(),"invitation-only before invitation");
  load("accept07",0);check(v.privateRoom(),"invitation pending");
  load("invite07",0);check(!v.privateRoom(),"friend list overlays permission");
  load("private",0);check(!v.privateRoom(),"radio button alone is not room proof");
  load("room",0);Vision.Icon removed=v.icons.remove("ROOM_PRIVATE");
  try{check(!v.privateRoom(),"missing room permission template");}
  finally{v.icons.put("ROOM_PRIVATE",removed);}
 }
 static void rawInviteChecks(){
  if(!new java.io.File("out/v07/card.png").isFile()||!new java.io.File("out/v07/picked.png").isFile())return;
  java.awt.Point p=new java.awt.Point(353,181);
  loadRaw("card");
  Mat card=v.inviteCard(p);
  check(p.equals(v.inviteSlot(485,219))&&p.equals(v.locateInvite(card)),"native friend card");
  loadRaw("picked");
  check(v.onlyPicked(p,card)&&v.locateInvite(card)==null,"native selection glow and moving portrait");
  copyCard(new java.awt.Point(646,181),p,78);
  check(!v.onlyPicked(p,card),"replaced native portrait");
  if(card!=null)card.release();
 }
 static void inviteChecks(){
  java.awt.Point a=new java.awt.Point(353,181),b=new java.awt.Point(646,181);
  load("invite07",0);
  check(!v.pairedRoom()&&v.has("INVITE_ENSURE"),"friend list hides first plus");
  check(!v.blockedBy("I_ACCEPT","UI_CONFIRM","GEAR_PROMPT"),"visible friend list is not an overlay");
  check(a.equals(v.inviteSlot(485,219))&&b.equals(v.inviteSlot(778,219)),"tap friend name");
  check(v.inviteSlot(485,315)!=null&&v.inviteSlot(778,315)==null,"populated and empty slots");
  check(v.inviteSlot(368,219)==null&&v.inviteSlot(485,506)==null,"avatar or partial row");
  check(v.inviteCard(null)==null&&v.inviteCard(new java.awt.Point(646,277))==null,"invalid friend card");
  Mat card=v.inviteCard(a),other=v.inviteCard(b);
  check(a.equals(v.locateInvite(card))&&b.equals(v.locateInvite(other)),"locate friend");
  check(!v.onlyPicked(a,card)&&v.locateInvite(null)==null,"unselected or missing reference");
  Mat face=card.clone(),name=card.clone();
  Imgproc.rectangle(face,new Point(5,7),new Point(63,61),Scalar.all(200),-1);
  Imgproc.rectangle(name,new Point(217,12),new Point(220,31),Scalar.all(30),-1);
  check(v.locateInvite(face)==null&&v.locateInvite(name)==null,"changed avatar or suffix");
  copyCard(a,b,281);
  check(v.locateInvite(card)==null,"duplicate friend");
  copyCard(new java.awt.Point(353,277),a,281);
  check(b.equals(v.locateInvite(card)),"friend changed column");
  load("invite07",0);copyCard(b,a,281);
  check(v.locateInvite(card)==null,"friend disappeared");
  load("selected07",0);
  check(v.inviteSlot(778,219)==null&&v.locateInvite(card)==null&&v.inviteCard(b)==null,"preselection blocked");
  check(v.onlyPicked(a,card)&&!v.onlyPicked(b,card)&&!v.onlyPicked(a,other),"only expected friend selected");
  check(!v.onlyPicked(a,face)&&!v.onlyPicked(a,name),"selected card still verified");
  copyCard(a,b,240);
  check(!v.onlyPicked(a,card),"additional selection tint without check");
  load("selected07",0);copyCard(new java.awt.Point(602,181),new java.awt.Point(895,181),33);
  check(!v.onlyPicked(a,card),"additional check without tint");
  load("selected07",0);copyCard(a,b,281);
  check(!v.onlyPicked(a,card),"multiple selected");
  load("accept07",0);
  check(!v.pairedRoom()&&v.incoming()==null&&v.locateInvite(card)==null,"empty leader room");
  load("accept07",1);
  Mat invite=v.incoming();
  check(invite!=null&&v.sameIncoming(invite),"incoming invite");
  check(!v.sameIncoming(card)&&!v.sameIncoming(null)&&v.locateInvite(invite)==null,"malformed reference");
  for(int y:new int[]{5,38}){
   Mat altered=invite.clone();
   Imgproc.rectangle(altered,new Point(172,y),new Point(176,y+19),Scalar.all(60),-1);
   check(!v.sameIncoming(altered),"changed invitation line "+y);altered.release();
  }
  Mat grayZone=v.gray().submat(254,287,228,448),zone=v.frame.submat(254,287,228,448);
  Imgproc.cvtColor(grayZone,zone,Imgproc.COLOR_GRAY2RGB);grayZone.release();zone.release();
  check(v.incoming()==null&&!v.sameIncoming(invite),"no dungeon color");
  load("invite07",1);
  check(v.incoming()==null&&!v.sameIncoming(invite),"expired invite");
  for(Mat m:Arrays.asList(card,other,face,name,invite))m.release();
 }
 static void frames(){
  load("home",0);
  check(v.has("MAIN_GOTO_MALL")&&v.gray.empty(),"color-only query skips grayscale");
  Mat expected=new Mat();
  try{
   Imgproc.cvtColor(v.frame,expected,Imgproc.COLOR_RGB2GRAY);
   wire.setTo(Scalar.all(0));
   check(v.has("LANTERN")&&Core.norm(expected,v.gray(),Core.NORM_INF)==0,"independent frame, exact grayscale");
   load("duo",0);
   v.presetRows().clear();
   check(v.presetRows().equals(Arrays.asList(176,272,368)),"cached rows resist caller mutation");
   load("home",0);
   check(v.presetRows().isEmpty(),"invalidated preset rows");
  }finally{expected.release();}
 }
 static void colors(){
  // Keep one last sample at each strict cutoff, then change it by one channel value.
  v.frame.setTo(Scalar.all(0));
  for(int i=0;i<62;i++)v.frame.put(260+2*(i/30),522+i%30,128,116,161);
  v.frame.put(336,551,128,116,160);
  check(!v.picked(272),"62 outline pixels");
  v.frame.put(336,551,128,116,161);
  check(v.picked(272),"63 outline pixels");
  for(int i=0;i<24;i++)v.frame.put(495+2*(i/15),751+2*(i%15),60,0,106);
  v.frame.put(521,779,60,0,105);
  check(!v.blueChecked(),"24 private pixels");
  v.frame.put(521,779,60,0,106);
  check(v.blueChecked(),"25 private pixels");
  for(String key:new String[]{"COOP","CAPTAIN","GO"})v.hits.put(key,new java.awt.Point(1,1));
  for(int i=0;i<36;i++)v.frame.put(602+3*(i/28),1178+3*(i%28),181,111,125);
  v.frame.put(671,1259,181,111,126);
  check(!v.fireEnabled(),"36 gold pixels");
  v.frame.put(671,1259,181,111,125);
  check(v.fireEnabled(),"37 gold pixels");
 }
 static byte[] patch(int x,int y,int w,int h){
  Mat part=v.frame.submat(y-h/2,y-h/2+h,x-w/2,x-w/2+w);
  byte[] rgb=new byte[w*h*3];
  try{part.get(0,0,rgb);return rgb;}finally{part.release();}
 }
 static void renewalChecks(){
  for(String file:new String[]{"repeat","../soul30/first03"}){
   load(file,0);
   java.awt.Point label=v.find("AGAIN");
   check(label!=null&&Renewal.circle(patch(label.x-66,label.y+57,25,25))==
     (file.equals("repeat")?Renewal.EMPTY:Renewal.CHECKED),"repeat check "+file);
  }
  load("accept07",1);
  Mat invite=v.incoming();
  java.awt.Point normal=v.find("I_ACCEPT");
  check(!Renewal.acceptGear(patch(normal.x+94,normal.y,60,66)),"normal invitation");
  load("../soul30/getgear92b",1);
  normal=v.find("I_ACCEPT");
  check(Renewal.acceptGear(patch(normal.x+94,normal.y,60,66)),"default cog");
  check(!v.sameIncoming(invite)&&v.shiftedIncoming(invite,normal),"shifted text");
  for(int y:new int[]{5,38}){
   Mat changed=invite.clone();
   Imgproc.rectangle(changed,new Point(164,y),new Point(168,y+20),Scalar.all(60),-1);
   check(!v.shiftedIncoming(changed,normal),"changed continuation "+y);
   changed.release();
  }
  invite.release();
 }
 static void replay(){
  frames();
  noticeCrossChecks("duel",1215,59,v::duelCross);
  noticeCrossChecks("skin",1194,52,v::skinCross);
  DailyShopReplay.checks();
  renewalChecks();
  colors();
  gearChecks();
  ordinalChecks();
  awakeningFormationChecks();
  fortuneChecks();
  courtyardChecks();
  bonusChecks();
  hanaChecks();
  dailyMailChecks();
  leaveChecks();
  roomPrivacy();
  roomFloorChecks();
  inviteChecks();
  rawInviteChecks();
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
   load("room",i);check(v.has("COOP")&&v.has("ROOM11")&&v.has("GI_EMOJI_1","GI_EMOJI_2","GI_SPEAK"),"room"+i);
   check(v.pairedRoom(),"two players "+i);
   check(v.has("CAPTAIN")== (i==0)&&v.fireEnabled()==(i==0),"leader "+i);
   check(v.has("LOCKED"),"lock "+i);
   load("unlock",i);check(!v.has("LOCKED")&&v.has("UNLOCKED"),"unlock "+i);
   load("prebattle",i);check(v.has("FORMATION")&&v.numberedFormation(ref,2)<0,"wrong roster "+i);
   load("team2",i);int pos=v.numberedFormation(ref,2);check(v.group(true)==1&&pos>0&&v.battleSelected(pos),"deploy "+i);
   load("ready",i);check(v.has("READY")&&v.has("PREP_ICON")&&!v.has("FORMATION"),"prepare "+i);
   load("win",i);check(v.has("VICTORY")&&!v.has("FALSE"),"victory "+i);
   load("treasure",i);check(v.has("TREASURE")&&!v.has("FALSE"),"treasure "+i);
   load("map",i);check(v.has("SOUL_MAP","EXPLORATION_GOTO_SOUL_ZONE")&&!v.has("FALSE","REWARD","WIN"),"end "+i);
   ref.release();
  }
 }
 public static void main(String[] args)throws Exception{
  v=new Vision();
  wire=new Mat(720,1280,CvType.CV_8UC4,rgba);
  Mat icon=v.icons.get("YARD_NOTE").rgb;
  try{tapChecks();replay();NameReaderReplay.checks();NameGlyphReplay.checks();}finally{wire.release();v.close();}
  v.close();
  check(v.frame.empty()&&v.gray.empty()&&v.scores.empty()&&icon.empty()&&v.icons.isEmpty(),"release native storage");
  try{v.load(rgba);check(false,"load after close");}catch(IllegalStateException expected){check(true,"closed");}
  System.out.println(checks+" checks, "+failed+" failures");
  if(failed!=0)System.exit(1);
 }
}
