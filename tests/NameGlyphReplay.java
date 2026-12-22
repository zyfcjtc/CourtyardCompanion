package dev.y700.duallab;

import org.opencv.core.Mat;
import org.opencv.core.Scalar;

/** Local screenshot fixtures only. No matching by account string or previous pairing. */
final class NameGlyphReplay {
 private static void replace(Mat frame,int x,int y,int width,int height,int otherX){
  Mat from=frame.submat(y,y+height,otherX,otherX+width);
  Mat to=frame.submat(y,y+height,x,x+width);
  try{from.copyTo(to);}finally{from.release();to.release();}
 }
 private static void card(NameGlyph member,NameGlyph captain,boolean selected){
  Mat image=Replay.v.frame;
  Replay.check(member.matchesCard(image,353,181,selected),"member on invitation card");
  Replay.check(!member.matchesCard(image,353,181,!selected),"unexpected selection tint");
  Replay.check(!captain.matchesCard(image,353,181,selected),"wrong courtyard role");
  Replay.check(!member.matchesCard(image,646,181,false)&&!member.matchesCard(image,353,277,false),
      "other online friends");
  // Keep the rest of the nickname and the entire avatar. Replace just the
  // last lowercase character with another character of roughly equal width.
  replace(image,521,206,10,13,487);
  Replay.check(!member.matchesCard(image,353,181,selected),"changed single-letter suffix");
 }
 private static void invitation(NameGlyph captain,NameGlyph member,boolean gear){
  Vision v=Replay.v;
  Mat label=v.icons.get("INVITE_SOUL11").rgb;
  java.awt.Point accept=v.find("I_ACCEPT");
  Replay.check(accept!=null,"invitation marker");
  if(accept==null)return;
  int x=accept.x,y=accept.y;
  Replay.check(captain.matchesCaptain(v.frame,x,y,gear)&&!member.matchesCaptain(v.frame,x,y,gear),
      "only captain matches inviter");
  Replay.check(NameGlyph.floor11(v.frame,x,y,gear,label),"soul floor eleven");
  Replay.check(!NameGlyph.floor11(v.frame,x,y,!gear,label)&&!captain.matchesCaptain(v.frame,x,y,!gear),
      "wrong banner layout");
  int shift=gear?90:0;
  replace(v.frame,x+168+shift,y-5,27,29,x+141+shift);
  Replay.check(captain.matchesCaptain(v.frame,x,y,gear)&&!NameGlyph.floor11(v.frame,x,y,gear,label),
      "right inviter, different last dungeon character");
 }
 private static void plateChange(){
  Mat frame=Mat.zeros(720,1280,org.opencv.core.CvType.CV_8UC3);
  try{
   // Synthetic lettering and two thin warm strokes beyond the last letter.
   for(int x=5;x<80;x+=9)for(int y=4;y<18;y++)frame.put(31+y,128+x,217,210,196,217,210,196);
   NameGlyph plain=NameGlyph.yard(frame);
   for(int x=86;x<98;x++)for(int y:new int[]{15,17})frame.put(31+y,128+x,189,183,173);
   NameGlyph decorated=NameGlyph.yard(frame);
   Replay.check(plain!=null&&decorated!=null&&!plain.sameYard(decorated)&&
      plain.sameYardLettering(decorated)&&decorated.sameYardLettering(plain),
      "a thin dim ribbon can qualify for an OCR recheck only");
   frame.put(31+14,128+90,185,179,168);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"dense suffix must block alternate proof");
   frame.put(31+14,128+90,0,0,0);
   frame.put(31+15,128+97,217,210,196);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"even one new bright suffix pixel blocks alternate proof");
   frame.put(31+15,128+97,189,183,173);
   for(int x=6;x<72;x++)frame.put(31+3,128+x,189,183,173);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"widespread dim stroke differences block alternate proof");
   for(int x=6;x<72;x++)frame.put(31+3,128+x,0,0,0);
   frame.put(31+8,128+77,0,0,0);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"a clipped original stroke blocks alternate proof");
   for(int x=5;x<80;x+=9)for(int y=4;y<18;y++)frame.put(31+y,128+x,175,168,154,175,168,154);
   NameGlyph faint=NameGlyph.yard(frame);
   for(int x=86;x<98;x++)for(int y:new int[]{15,17})frame.put(31+y,128+x,0,0,0);
   Replay.check(faint!=null&&!faint.sameYardLettering(NameGlyph.yard(frame)),"no fallback without strong strokes");
  }finally{frame.release();}
 }
 private static void goldPlate(){
  Mat frame=Mat.zeros(720,1280,org.opencv.core.CvType.CV_8UC3);
  Mat band=frame.submat(31,54,128,268);
  Scalar gold=new Scalar(198,165,82);
  try{
   NameGlyph plain=null;
   for(boolean decorated:new boolean[]{false,true}){
    band.setTo(decorated?gold:new Scalar(83,153,149));
    for(int x=5;x<92;x+=10)for(int y=4;y<=18;y++)
     band.put(y,x,217,210,196,217,210,196,165,157,143,155,148,133);
    if(!decorated)plain=NameGlyph.yard(frame);
   }
   // Thin rays, both between characters and beyond the last stroke.
   for(int x:new int[]{31,32,41,111,112,113}){
    int y=7+x%3;
    band.put(y,x,206,200,182);band.put(y+1,x,211,200,188);
   }
   band.put(6,61,158,149,130);band.put(19,71,164,155,146);
   NameGlyph plate=NameGlyph.yard(frame);
   Replay.check(plain!=null&&plate!=null&&!plain.sameYard(plate)&&
      plain.sameYardLettering(plate)&&plate.sameYardLettering(plain),
      "gold highlights qualify for recheck in both directions, never a normal match");
   band.put(7,110,45,30,21);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"outlined bright suffix is not decoration");
   band.put(7,110,198,165,82);
   band.put(10,90,210,202,188);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"new bright stroke next to a character");
   band.put(10,90,165,157,143);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"a dim adjacent stroke mixed with gold highlights");
   band.put(10,90,198,165,82);
   band.put(9,87,198,165,82);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"loss of a dim stroke on the decorated side");
   band.put(9,87,163,155,141);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"shared stroke changed under the gold plate");
   band.put(9,87,165,157,143);
   band.put(7,111,219,212,197);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"full strength suffix on gold");
   band.put(7,111,206,200,182);
   for(int x=117;x<123;x++)band.put(9,x,209,202,188);
   Replay.check(!plain.sameYardLettering(NameGlyph.yard(frame)),"too many bright differences on gold");
   for(int x=117;x<123;x++)band.put(9,x,198,165,82);
   for(int x:new int[]{31,32,41,111,112,113}){
    int y=7+x%3;
    band.put(y,x,198,165,82);band.put(y+1,x,198,165,82);
   }
   Replay.check(!plate.sameYardLettering(NameGlyph.yard(frame)),"bright changes without a plate change");
  }finally{band.release();frame.release();}
 }
 static void checks(){
  plateChange();
  goldPlate();
  Vision v=Replay.v;
  NameGlyph[] pair=new NameGlyph[2];
  for(int side=0;side<2;side++){
   Replay.load("../soul30/manualThreeYards",side);
   pair[side]=NameGlyph.yard(v.frame);
   Replay.check(pair[side]!=null,"courtyard nickname "+side);
  }
  if(pair[0]==null||pair[1]==null)return;
  for(int side=0;side<2;side++){
   for(String name:new String[]{"../soul30/stepHanaBack","../v093/run/r4end-8","../v093/run/r5end-11"}){
    Replay.load(name,side);
    NameGlyph live=NameGlyph.yard(v.frame);
    Replay.check(pair[side].sameYard(live)&&!pair[1-side].sameYard(live)&&
      !pair[1-side].sameYardLettering(live),"same side only "+name);
   }
   Replay.load("../soul30/stepHanaOpen",side);
   Replay.check(NameGlyph.yard(v.frame)==null,"no name from task page");
  }
  Replay.load("home",0);
  Replay.check(pair[0].sameYard(NameGlyph.yard(v.frame)),"animated nameplate decoration");
  for(String shot:new String[]{"invite07","selected07","../soul30/manualThreeInviteList","../soul30/manualThreeRePick"}){
   Replay.load(shot,0);
   card(pair[1],pair[0],shot.equals("selected07")||shot.endsWith("RePick"));
  }
  Replay.load("invite07",0);
  Replay.copyCard(new java.awt.Point(353,181),new java.awt.Point(646,181),281);
  Replay.check(pair[1].matchesCard(v.frame,353,181,false)&&pair[1].matchesCard(v.frame,646,181,false),
      "caller must reject two matching cards");
  for(String shot:new String[]{"accept07","../soul30/manualThreeSent","../soul30/getgear92b","../soul30/manualThreeRetrySent"}){
   Replay.load(shot,1);
   invitation(pair[0],pair[1],shot.contains("gear")||shot.contains("Retry"));
  }
  Mat label=v.icons.get("INVITE_SOUL11").rgb;
  Replay.load("accept07",1);
  replace(v.frame,341,222,27,30,314);
  Replay.check(!pair[0].matchesCaptain(v.frame,145,261,false)&&NameGlyph.floor11(v.frame,145,261,false,label),
      "different captain suffix, correct floor");
  Replay.load("accept07",1);
  Mat blank=v.frame.submat(256,285,231,340);
  try{blank.setTo(new Scalar(184,87,60));}finally{blank.release();}
  Replay.check(!NameGlyph.floor11(v.frame,145,261,false,label),"solid red is not a dungeon");
  for(String shot:new String[]{"../soul30/manualThreeR1Invite","../v093/run/r3renew-4"}){
   Replay.load(shot,1);
   Replay.check(!pair[0].matchesCaptain(v.frame,145,261,true)&&!NameGlyph.floor11(v.frame,145,261,true,label),
       "glare or dimmed invitation");
  }
  Replay.check(NameGlyph.yard(null)==null&&!pair[0].sameYard(null)
      &&!pair[1].matchesCard(v.frame,-1,181,false)&&!pair[0].matchesCaptain(v.frame,145,-80,false)
      &&!NameGlyph.floor11(v.frame,145,261,false,null),"invalid glyph input");
  if(new java.io.File("out/v07/card.png").isFile()&&new java.io.File("out/v07/picked.png").isFile()){
   Replay.loadRaw("card");card(pair[1],pair[0],false);
   Replay.loadRaw("picked");card(pair[1],pair[0],true);
  }
  if(new java.io.File("out/v07/pending1.png").isFile()){
   Replay.loadRaw("pending1");invitation(pair[0],pair[1],false);
  }
 }
}
