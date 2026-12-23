package dev.y700.duallab;

import java.nio.file.*;
import java.nio.FloatBuffer;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

/** Offline-only local fixtures. Avoid encoding a particular account in the tests. */
final class NameReaderReplay {
 private static void copyPart(Mat source,Mat target,int x,int y,int w,int h,int dx,int dy){
  Mat from=source.submat(y,y+h,x,x+w),to=target.submat(y+dy,y+h+dy,x+dx,x+w+dx);
  try{from.copyTo(to);}finally{from.release();to.release();}
 }
 private static void entryControls(NameReader reader)throws Exception{
  for(String name:new String[]{"title","titlelive","server","region","role","role2","role3","movie"}){
   if(!Files.isRegularFile(Paths.get("out/v08",name+".png")))continue;
   Replay.loadRaw("out/v08/",name);
   Mat frame=Replay.v.frame;
   boolean title=name.equals("title")||name.equals("titlelive");
   Replay.check(reader.gameTitle(frame)==title,"entry controls on "+name);
   boolean role=name.equals("role")||name.equals("role3");
   Replay.check(reader.rolePrompt(frame)==role,"default role prompt on "+name);
   if(role){
    Mat mask=frame.submat(601,643,526,636);
    try{mask.setTo(Scalar.all(32));}finally{mask.release();}
    Replay.check(!reader.rolePrompt(frame),"partial default role prompt on "+name);
   }
   if(!name.equals("title"))continue;
   Mat sample=frame.clone();
   try{
    for(Scalar background:new Scalar[]{new Scalar(18,55,90),new Scalar(255,240,210)}){
     sample.setTo(background);
     copyPart(frame,sample,1195,137,62,76,0,0);
     copyPart(frame,sample,540,560,194,70,0,0);
     Replay.check(reader.gameTitle(sample),"title controls on a different background");
    }
    frame.convertTo(sample,-1,.4);
    Replay.check(!reader.gameTitle(sample),"dimmed controls behind a modal");
    for(int[] box:new int[][]{{1207,149,38,35},{1202,186,48,23},{1208,166,35,5},
        {556,575,40,42},{596,575,40,42},{636,575,40,42},{676,575,40,42}}){
     frame.copyTo(sample);
     Mat mask=sample.submat(box[1],box[1]+box[3],box[0],box[0]+box[2]);
     try{mask.setTo(Scalar.all(32));}finally{mask.release();}
     Replay.check(!reader.gameTitle(sample),"missing title detail at "+box[0]+","+box[1]);
    }
    frame.copyTo(sample);
    copyPart(frame,sample,556,575,40,42,40,0);
    Replay.check(!reader.gameTitle(sample),"four bright glyphs with a wrong character");
    sample.setTo(Scalar.all(32));
    copyPart(frame,sample,1195,137,62,76,0,0);
    copyPart(frame,sample,540,560,194,70,0,-80);
    Replay.check(!reader.gameTitle(sample),"enter moved to the server strip");
   }finally{sample.release();}
  }
  entrySequence(reader,"CC_TITLE_FRAMES");
  entrySequence(reader,"CC_ROLE_FRAMES");
  entrySequence(reader,"CC_SKIN_FRAMES");
 }
 private static boolean skinFrame(NameReader reader,boolean first)throws Exception{
  Vision v=Replay.v;
  if(!new java.awt.Point(1194,52).equals(v.skinCross())||v.duelCross()!=null||!v.skinNotice(reader))return false;
  if(first)for(int[] b:new int[][]{{8,39,10,184},{612,649,900,1028}}){
   Mat mask=v.frame.submat(b[0],b[1],b[2],b[3]),saved=mask.clone();
   try{
    mask.setTo(Scalar.all(32));
    Replay.check(!v.skinNotice(reader),"skin notice requires caption at "+b[2]+","+b[0]);
   }finally{saved.copyTo(mask);saved.release();mask.release();}
  }
  return true;
 }
 // Optional local sequences 1.png, 2.png, ... in capture order. Test the
 // text fallback independently of any matching illustration in entry.dat.
 private static void entrySequence(NameReader reader,String key)throws Exception{
  String directory=System.getenv(key);
  if(directory==null||directory.isEmpty())return;
  boolean role=key.equals("CC_ROLE_FRAMES"),skin=key.equals("CC_SKIN_FRAMES");
  EntryAnchors anchors;
  try(java.io.InputStream data=Replay.v.assets.open("entry.dat")){anchors=new EntryAnchors(data);}
  EntryAnchors.ServerLabel server=new EntryAnchors.ServerLabel();
  boolean previous=false,pair=false;
  int hits=0,total=0;
  for(int i=1;;i++){
   Path path=Paths.get(directory,i+".png");
   if(!Files.isRegularFile(path))break;
   Mat image=Imgcodecs.imread(path.toString());
   try{
    if(image.cols()!=1280||image.rows()!=720)throw new IllegalArgumentException(key+" frame "+i);
    Replay.upload(image,Imgproc.COLOR_BGR2RGBA);
   }finally{image.release();}
   boolean hit;
   if(role||skin){
    hit=skin?skinFrame(reader,hits==0)
        :anchors.roleBack(Replay.rgba)&&reader.rolePrompt(Replay.v.frame)
          &&anchors.uniqueCheckedRow(Replay.rgba)==1; // Second row in the supplied sequence.
    pair|=previous&&hit;
    previous=hit;
   }else{
    hit=anchors.serverReady(Replay.rgba)&&reader.gameTitle(Replay.v.frame);
    // Replay adjacent observations at a synthetic interval above the 680 ms gate.
    if(hit)pair|=server.observe(Replay.rgba,700L*i);
    else server.reset();
   }
   if(hit)hits++;
   total++;
  }
  System.out.println(key+" usable frames "+hits+"/"+total);
  Replay.check(hits*2>total,key+" majority of frames usable");
  Replay.check(pair,key+" consecutive stable observations");
 }
 private static void rooms(NameReader reader)throws Exception{
  for(int side=0;side<2;side++){
   boolean captain=side==0;
   for(String prefix:new String[]{"room","repeatRoom"}){
    String name=prefix+side;
    if(Files.isRegularFile(Paths.get("out/v07/"+name+".png")))Replay.loadRaw(name);
    else Replay.load(prefix.equals("room")?"room":"unlock",side);
    Mat frame=Replay.v.frame;
    Replay.check("御魂悲鸣".equals(reader.roomTitle(frame,captain)),"room title "+name);
    Replay.check(reader.roomTitle(frame,!captain)==null,"wrong room seat "+name);
    int x=851+55*side;
    boolean label=prefix.equals("room");
    Mat covered=frame.submat(639,675,label?x:x+60,label?x+60:x+284);
    try{covered.setTo(Scalar.all(30));}finally{covered.release();}
    Replay.check(reader.roomTitle(frame,captain)==null,"missing room label or title "+name);
   }
  }
 }
 private static boolean optionalRaw(String scene){
  Path path=Paths.get("out/v013/"+scene+".png");
  if(!Files.isRegularFile(path))return false;
  Mat source=Imgcodecs.imread(path.toString());
  try{Replay.upload(source,Imgproc.COLOR_BGR2RGBA);}finally{source.release();}
  return true;
 }
 // These are synthetic layouts, not live fights. Borrow the difficulty
 // labels from the local create-team panel and place each in a real room
 // and invitation to exercise both seats, both offsets, and wrong floors.
 private static void snakeLayouts(NameReader reader)throws Exception{
  Vision v=Replay.v;
  Replay.load("../soul30/manualThreeYards",0);
  NameGlyph captain=NameGlyph.yard(v.frame);
  String name=reader.yard(v.frame,false);
  for(int level:new int[]{10,12,13}){
   Replay.load("private",0);
   Mat label=v.snapshot(607,238+(level-10)*45,64,36);
   try{
    for(int side=0;side<2;side++){
     Replay.load("room",side);
     replaceDifficulty(label,969+55*side,639,true);
     for(int other:new int[]{10,12,13})
      Replay.check(v.scrollRoom(other,reader)==(level==other),"synthetic room "+level+"/"+other+"/"+side);
     Replay.check(!v.soul11Room(),"different room cannot prove Soul 11 "+level);
    }
    for(boolean gear:new boolean[]{false,true}){
     Replay.load(gear?"../soul30/manualThreeRetrySent":"../soul30/manualThreeSent",1);
     java.awt.Point p=v.find("I_ACCEPT");
     Replay.check(p!=null,"invitation anchor "+gear);
     if(p==null)continue;
     replaceDifficulty(label,p.x+141+(gear?90:0),p.y-7,false);
     String text=reader.inviteTitle(v.frame,p.x,p.y,gear);
     for(int other:new int[]{10,12,13})
      Replay.check(Battle.matchesTeamTitle(other,text)==(level==other),"synthetic invite "+level+"/"+other+"/"+gear);
     // The wide title crop can read a shifted four-character title. Pairing
     // independently checks the position and strokes of the inviter's name.
     Replay.check(captain!=null&&captain.matchesCaptain(v.frame,p.x,p.y,gear)
        &&name!=null&&name.equals(reader.captain(v.frame,p.x,p.y,gear)),"correct captain "+level+"/"+gear);
     Replay.check(captain!=null&&!captain.matchesCaptain(v.frame,p.x,p.y,!gear),"reject wrong layout "+level+"/"+gear);
    }
    Replay.load("../soul30/manualThreeR1Invite",1);
    replaceDifficulty(label,376,254,false);
    Replay.check(captain!=null&&!captain.matchesCaptain(v.frame,145,261,true),"reject dimmed inviter "+level);
   }finally{label.release();}
  }
 }
 private static void replaceDifficulty(Mat label,int x,int y,boolean room){
  Mat frame=Replay.v.frame,area=frame.submat(y,y+(room?36:33),x,x+55);
  try{
   Imgproc.resize(label,area,area.size());
   if(room)org.opencv.core.Core.bitwise_not(area,area);
  }finally{area.release();}
  Replay.upload(frame,Imgproc.COLOR_RGB2RGBA);
 }
 private static void snakeTeam(NameReader reader)throws Exception{
  Vision v=Replay.v;
  if(optionalRaw("shen52a/rejoin0")){
   Replay.check(v.privateRoom()&&v.has("CAPTAIN")&&v.scrollRoom(12,reader),"Shenfa captain and title");
   Replay.check(!v.scrollRoom(10,reader)&&!v.scrollRoom(13,reader)&&!v.soul11Room(),"Shenfa rejects other rooms");
   Replay.check(reader.roomTitle(v.frame,false)==null,"wrong Shenfa seat");
   v.hits.put("I_ACCEPT",new java.awt.Point(145,261));
   Replay.check(!v.scrollRoom(12,reader),"invitation cannot prove a return");
  }
  if(optionalRaw("shen52a/accept")){
   java.awt.Point p=v.find("I_ACCEPT");
   Replay.check(p!=null&&Battle.matchesTeamTitle(12,reader.inviteTitle(v.frame,p.x,p.y,false)),"Shenfa invitation");
   if(p==null)return;
   Replay.check(!Battle.matchesTeamTitle(12,reader.inviteTitle(v.frame,p.x,p.y,true)),"wrong Shenfa invitation layout");
   // Exercise both invite offsets with the same real four-character strip.
   Mat text=v.snapshot(p.x+83,p.y-7,205,33);
   Mat shifted=v.frame.submat(p.y-7,p.y+26,p.x+173,p.x+378);
   try{text.copyTo(shifted);}finally{text.release();shifted.release();}
   Replay.check(Battle.matchesTeamTitle(12,reader.inviteTitle(v.frame,p.x,p.y,true)),"Shenfa cog offset");
  }
  Replay.load("room",0);
  Replay.check(!v.scrollRoom(12,reader)&&!v.scrollRoom(10,reader)&&!v.scrollRoom(13,reader),"reject a real Soul 11 room");
 }
 private static void awakening(NameReader reader)throws Exception{
  String expected="觉醒天雷鼓拾层";
  for(String scene:new String[]{"Room","Member","Invite"}){
   if(!optionalRaw("evoTeam"+scene))continue;
   Mat frame=Replay.v.frame;
   if(scene.equals("Invite")){
    java.awt.Point p=Replay.v.find("I_ACCEPT");
    Replay.check(p!=null&&expected.equals(reader.inviteTitle(frame,p.x,p.y,false)),"awakening invitation");
    Replay.check(p!=null&&!expected.equals(reader.inviteTitle(frame,p.x,p.y,true)),"wrong invitation layout");
   }else{
    boolean captain=scene.equals("Room");
    Replay.check(expected.equals(reader.roomTitle(frame,captain)),"awakening room "+scene);
    Replay.check(reader.roomTitle(frame,!captain)==null,"wrong awakening seat "+scene);
   }
  }
 }
 private static void goldPlate(NameReader reader,String expected)throws Exception{
  if(!optionalRaw("name34"))return;
  Vision v=Replay.v;
  NameGlyph captain=NameGlyph.yard(v.frame);
  Replay.check(expected!=null&&expected.equals(reader.yard(v.frame,false))
      &&expected.equals(reader.yard(v.frame,true)),"gold plate nickname in both samples");
  for(int side=0;side<2;side++){
   Replay.load("../soul30/manualThreeYards",side);
   Replay.check(captain!=null&&captain.sameYard(NameGlyph.yard(v.frame))==(side==0),"gold plate identity "+side);
  }
  Replay.load("accept07",1);
  java.awt.Point p=v.find("I_ACCEPT");
  Replay.check(captain!=null&&p!=null&&captain.matchesCaptain(v.frame,p.x,p.y,false)
      &&!captain.matchesCaptain(v.frame,p.x,p.y,true),"gold plate inviter proof");
 }
 // Emulate another account by exchanging two nickname glyphs. No stored
 // role or username is supplied to the matcher.
 private static void swap(int x,int y,int width,int height){
  org.opencv.core.Mat frame=Replay.v.frame;
  org.opencv.core.Mat a=frame.submat(y,y+height,x,x+width),b=frame.submat(y,y+height,x+width,x+width*2),copy=a.clone();
  try{b.copyTo(a);copy.copyTo(b);}finally{a.release();b.release();copy.release();}
  Replay.upload(frame,org.opencv.imgproc.Imgproc.COLOR_RGB2RGBA);
 }
 // A static room must not rerun inference, and any changed input pixel must.
 private static void memo(NameReader reader)throws Exception{
  Replay.load("room",0);
  Mat frame=Replay.v.frame;
  String first=reader.roomTitle(frame,true);
  int before=reader.inferences;
  String again=reader.roomTitle(frame,true);
  Replay.check(first!=null&&first.equals(again)&&reader.inferences==before,"memo reuses identical room title");
  Mat cell=frame.submat(650,651,1000,1001);
  try{cell.setTo(Scalar.all(255));}finally{cell.release();}
  reader.roomTitle(frame,true);
  Replay.check(reader.inferences==before+1,"memo reruns after one pixel changes");
  try(NameReader fresh=new NameReader(Files.readAllBytes(Paths.get("tools/names.onnx")))){
   Replay.load("room",1);
   Replay.check(java.util.Objects.equals(fresh.roomTitle(Replay.v.frame,false),reader.roomTitle(Replay.v.frame,false))
     &&java.util.Objects.equals(fresh.roomTitle(Replay.v.frame,false),reader.roomTitle(Replay.v.frame,false)),"memo matches a fresh reader");
  }
 }
 static void checks()throws Exception{
  Vision v=Replay.v;
  try(NameReader r=new NameReader(Files.readAllBytes(Paths.get("tools/names.onnx")))){
   entryControls(r);
   memo(r);
   rooms(r);
   awakening(r);
   snakeTeam(r);
   snakeLayouts(r);
   String[] yard=new String[2];
   for(int i=0;i<2;i++){
    for(String f:new String[]{"manualThreeYards","stepYardScrollOpen","stepHanaBack"}){
     Replay.load("../soul30/"+f,i);
     if(yard[i]==null)yard[i]=r.yard(v.frame,false);
     Replay.check(yard[i]!=null&&yard[i].equals(r.yard(v.frame,true)),"yard text "+i+" "+f);
    }
   }
   Replay.check(yard[0]!=null&&yard[1]!=null&&!yard[0].equals(yard[1]),"distinct current names");
   goldPlate(r,yard[0]);
   for(String file:new String[]{"manualThreeInviteList","manualThreeSelected","manualThreeReList","manualThreeRePick"}){
    Replay.load("../soul30/"+file,0);
    for(int i=0;i<6;i++){
     String name=r.friend(v.frame,353+293*(i%2),181+96*(i/2));
     Replay.check((name!=null&&name.equals(yard[1]))==(i==0),"member match "+file+" "+i);
    }
   }
   Replay.load("../soul30/manualThreeYards",1);
   NameGlyph member=NameGlyph.yard(v.frame);
   Replay.load("invite07",0);
   java.awt.Point candidate=new java.awt.Point(353,181);
   Replay.check(candidate.equals(v.findMember(yard[1],member,r)),"unique member without saved pair");
   Replay.check(v.findMember(yard[0],member,r)==null,"disagreeing text and glyph rejected");
   Replay.copyCard(candidate,new java.awt.Point(646,181),281);
   Replay.check(v.findMember(yard[1],member,r)==null,"duplicate member rejected");
   for(int i=1;i<6;i++){
    Replay.load("invite07",0);
    java.awt.Point next=new java.awt.Point(353+293*(i%2),181+96*(i/2));
    Replay.copyCard(candidate,next,281);
    Replay.copyCard(new java.awt.Point(646,469),candidate,281);
    Replay.check(next.equals(v.findMember(yard[1],member,r)),"match follows moved name "+i);
   }
   Replay.load("../soul30/manualThreeYards",1);
   swap(130,31,20,23);
   String changed=r.yard(v.frame,false);
   NameGlyph newMember=NameGlyph.yard(v.frame);
   Replay.check(changed!=null&&!changed.equals(yard[1])&&changed.equals(r.yard(v.frame,true))&&
       newMember!=null&&!newMember.sameYard(member),"different current account");
   Replay.load("invite07",0);
   Replay.check(v.findMember(changed,newMember,r)==null,"old card cannot authorize a new name");
   java.awt.Point second=new java.awt.Point(646,181);
   swap(444,200,22,24);
   // Move the edited name to the second card, leaving the previous name first.
   Replay.copyCard(candidate,second,281);
   swap(444,200,22,24);
   Replay.check(second.equals(v.findMember(changed,newMember,r)),"invite changed account even with old one visible");
   Replay.check(candidate.equals(v.findMember(yard[1],member,r)),"original account still distinguishable");
   Replay.load("selected07",0);
   Replay.check(v.findMember(yard[1],member,r)==null,"preselected list rejected");
   for(String f:new String[]{"manualThreeSent","manualThreeR1Invite","manualThreeRetrySent"}){
    Replay.load("../soul30/"+f,1);
    java.awt.Point p=v.find("I_ACCEPT");
    Replay.check(p!=null&&yard[0]!=null&&yard[0].equals(r.captain(v.frame,p.x,p.y,!f.equals("manualThreeSent"))),"incoming captain "+f);
    Replay.check(p!=null&&"御魂悲鸣".equals(r.inviteTitle(v.frame,p.x,p.y,!f.equals("manualThreeSent"))),"incoming title "+f);
   }
  }
  String[] dictionary={"甲","B"};
  Replay.check("甲甲B".equals(NameReader.decode(FloatBuffer.wrap(new float[]{
     0,1,0,0, 0,1,0,0, 1,0,0,0, 0,1,0,0, 0,0,1,0}),dictionary)),"CTC repetition and blank");
  for(float[] invalid:new float[][]{{.10f,.90f,0,0},{0,0,0,1},{1,0,0,0},{.1f,.6f,.3f,0},{1,1}})
   Replay.check(NameReader.decode(FloatBuffer.wrap(invalid),dictionary)==null,"reject incomplete/uncertain name");
 }
 public static void main(String[] args)throws Exception{
  System.loadLibrary("opencv_java490");
  Replay.wire=new org.opencv.core.Mat(720,1280,org.opencv.core.CvType.CV_8UC4,Replay.rgba);
  Replay.v=new Vision();checks();
  System.out.println(Replay.checks+" name checks, "+Replay.failed+" failures");
  if(Replay.failed!=0)System.exit(1);
 }
}
