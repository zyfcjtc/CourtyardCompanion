package dev.y700.duallab;

import java.awt.Point;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import org.opencv.core.*;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

/** Composite the licensed control crops. Pass only known OCR inputs into the production recognizer. */
final class RealmVisionReplay {
 private static final String DIR="realm-assets/realm/";
 private static final Map<String,Rect> areas=new LinkedHashMap<>();
 private static int checks;
 private static Mat frame;
 private static void expect(boolean b,String reason){
  if(!b)throw new AssertionError(reason);checks++;
 }
 private static Point put(String key){return put(key,-1,-1);}
 private static Point put(String key,int x,int y){
  Rect bounds=areas.get(key);
  Mat patch=Imgcodecs.imread(DIR+key+".png");
  try{
   Imgproc.cvtColor(patch,patch,Imgproc.COLOR_BGR2RGB);
   if(x<0)x=bounds.x+(bounds.width-patch.cols())/2;
   if(y<0)y=bounds.y+(bounds.height-patch.rows())/2;
   Mat target=frame.submat(new Rect(x,y,patch.cols(),patch.rows()));
   try{patch.copyTo(target);}finally{target.release();}
   return new Point(x+patch.cols()/2,y+patch.rows()/2);
  }finally{patch.release();}
 }
 private static void reset(RealmVision rv){
  frame.setTo(Scalar.all(0));rv.bind(frame,(m,x,y,w,h)->null);
 }
 private static void templates(RealmVision rv) throws Exception {
  reset(rv);
  for(String key:areas.keySet())expect(!rv.has(key),"blank "+key);
  for(String key:areas.keySet()){
   reset(rv);
   Point expected=put(key);
   expect(expected.equals(rv.find(key)),"missing center "+key);
   if(key.startsWith("A_HARVEST_"))expect(rv.harvest()!=null,"harvest "+key);
   if(key.equals("A_ACTIVATE_GRAY"))expect(!rv.has("A_ACTIVATE_YELLOW"),"grey activation");
   if(key.equals("A_ACTIVATE_YELLOW"))expect(!rv.has("A_ACTIVATE_GRAY"),"yellow activation");
   if(key.startsWith("SHI_GROWN"))expect(rv.has("SHI_GROWN"),"skin "+key);
  }
  reset(rv);put("UI_CONFIRM",68,470);
  expect(!rv.has("UI_CONFIRM"),"outside pinned bounds");
  reset(rv);put("U_ENTER_REALM");
  Imgproc.cvtColor(frame,frame,Imgproc.COLOR_RGB2GRAY);
  Imgproc.cvtColor(frame,frame,Imgproc.COLOR_GRAY2RGB);
  expect(!rv.has("U_ENTER_REALM"),"disabled enter");
 }
 private static void inventory(RealmVision rv) throws Exception {
  reset(rv);
  for(String label:new String[]{"全部","太鼓","斗鱼","伞室内","太阴符咒","特殊变异"}){
   rv.bind(frame,(m,x,y,w,h)->x==364&&y==105&&w==122&&h==38?label:null);
   expect(label.equals(rv.stockFilter()),"stock filter "+label);
  }
  rv.bind(frame,(m,x,y,w,h)->x==364?"斗":x==218?"星级升序":"590/10000");
  expect(rv.stockFilter().isEmpty()&&!rv.descendingStock()&&!rv.zeroStock(),"unknown, ascending or non-empty stock");
  rv.bind(frame,(m,x,y,w,h)->x==218&&y==104?"星级降序":x==359&&y==639?"0/10000":null);
  expect(rv.descendingStock()&&rv.zeroStock(),"descending and explicit empty count");
  reset(rv);put("CARDS_KAIKO_4",194,200);
  expect(rv.cards(false).isEmpty(),"4-star type cannot come from star strip alone");
  for(String prefix:new String[]{"CARDS_KAIKO_","CARDS_FISH_"})for(int i=3;i<=6;i++){
   reset(rv);put(prefix+i,194,270);
   String amount=prefix.contains("FISH")?"体力+12/h":"勾玉+5/H";
   rv.bind(frame,(m,x,y,w,h)->amount);
   List<RealmVision.Card> result=rv.cards(false);
   expect(result.size()==1&&result.get(0).stars==i&&result.get(0).kind==(prefix.contains("FISH")?1:0),"tier "+prefix+i);
  }
  // Y700 has a different star strip below the same five-star drum artwork.
  reset(rv);put("CARDS_KAIKO_5",190,209);
  box(190,253,90,30,Scalar.all(0));
  for(int i=0;i<6;i++)box(196+15*i,264,6,6,i==5?Scalar.all(130):new Scalar(220,116,40));
  rv.bind(frame,(m,x,y,w,h)->x==301&&y==196?"太鼓":x==301&&y==249?"勾玉+7/h":null);
  List<RealmVision.Card> variant=rv.cards(false);
  expect(variant.size()==1&&variant.get(0).kind==0&&variant.get(0).stars==5&&variant.get(0).amount==7,"variant five-star drum");
  rv.bind(frame,(m,x,y,w,h)->y==196?"斗鱼":"勾玉+7/h");
  expect(rv.cards(false).isEmpty(),"drum art but wrong title");
  rv.bind(frame,(m,x,y,w,h)->y==196?"太鼓":"体力+7/h");
  expect(rv.cards(false).isEmpty(),"drum art but wrong resource");
  box(271,264,6,6,new Scalar(220,116,40));rv.bind(frame,(m,x,y,w,h)->y==196?"太鼓":"勾玉+7/h");
  expect(rv.cards(false).isEmpty(),"drum art but not five stars");
  reset(rv);put("CARDS_KAIKO_5",194,196);put("CARDS_KAIKO_5",194,308);
  rv.bind(frame,(m,x,y,w,h)->"体力+8");
  expect(rv.cards(false).isEmpty(),"conflicting resource");
  rv.bind(frame,(m,x,y,w,h)->x==301&&y<300?"勾玉+6":"勾玉+5");
  List<RealmVision.Card> cards=rv.cards(false);
  expect(cards.size()==2&&cards.get(0).amount==6&&cards.get(1).amount==5,"repeated rows ordered");
  RealmVision.Card selected=cards.get(1);
  expect(!rv.selected(selected),"missing activation");
  put("A_CHECK_CARD");put("A_ACTIVATE_YELLOW");put("CARDS_KAIKO_5",693,305);
  rv.bind(frame,(m,x,y,w,h)->x==807?"太鼓":"勾玉+5");
  expect(rv.selected(selected),"activation");
  // Moving the last copy into the socket closes the gap in the stock list.
  reset(rv);put("CARDS_FISH_6",194,308);
  put("A_CHECK_CARD");put("A_ACTIVATE_YELLOW");put("CARDS_KAIKO_5",693,305);
  rv.bind(frame,(m,x,y,w,h)->x==807?"太鼓":x==301?"体力+15/h":"勾玉+5/h");
  expect(rv.cards(false).size()==1&&rv.cards(false).get(0).kind==1,"remaining row is a fish");
  expect(rv.selected(selected),"selected taiko moved from stock to socket");
  expect(!rv.selected(new RealmVision.Card(0,6,selected.x,selected.y,5,"",false)),"detail stars changed");
  rv.bind(frame,(m,x,y,w,h)->x==807?"太鼓":x==301?"勾玉+5/h":"勾玉+8/h");
  expect(!rv.selected(selected),"detail amount changed");
  rv.bind(frame,(m,x,y,w,h)->x==807?"斗鱼":"勾玉+5");
  expect(!rv.selected(selected),"detail title changed");
  put("A_ACTIVATE_GRAY");
  rv.bind(frame,(m,x,y,w,h)->x==807?"太鼓":"勾玉+5");
  expect(!rv.selected(selected),"disabled activation");
  reset(rv);put("A_CHECK_CARD");put("A_ACTIVATE_YELLOW");put("CARDS_KAIKO_5",693,305);
  rv.bind(frame,(m,x,y,w,h)->x==807?"太鼓":"勾玉+5/h");
  expect(rv.selected(selected),"empty stock after selection");
  put("A_INVITE");rv.bind(frame,(m,x,y,w,h)->x==807?"太鼓":"勾玉+5/h");
  expect(!rv.selected(selected),"already active card must not be activated again");
 }
 private static void roomRewards(RealmVision rv){
  reset(rv);put("A_HARVEST_EXP",892,154);
  expect(rv.roomReward()==null,"floating icon without right banner");
  reset(rv);put("SHI_CARD",891,300);
  expect(rv.roomReward()==null,"the banner itself is not a reward");
  for(String key:areas.keySet())if(key.startsWith("A_HARVEST_")||key.equals("CARD_EXP")){
   reset(rv);put("SHI_CARD",891,300);
   Point center=put(key,892,154);
   String chosen=rv.roomReward();
   expect((key.equals("CARD_EXP")?"A_HARVEST_EXP":key).equals(chosen),"specific reward "+key);
   Point p=rv.find(chosen);
   expect(p!=null&&Math.abs(center.x-p.x)<=4&&Math.abs(center.y-p.y)<=4,"reward center "+key);
  }
  for(String flag:new String[]{"SHI_CARD","SHI_CARD_1","SHI_CARD_2","SHI_CARD_3"}){
   reset(rv);put(flag,891,300);put("CARD_EXP",889,151);
   expect(rv.has("A_HARVEST_EXP")&&rv.has("CARD_EXP")&&"A_HARVEST_EXP".equals(rv.roomReward()),
      "two overlapping gold box templates above "+flag);
  }
  for(int[] xy:new int[][]{{803,155},{944,155},{893,92},{893,235}}){
   reset(rv);put("SHI_CARD",891,300);put("A_HARVEST_KAIKO_6",xy[0],xy[1]);
   expect(rv.has("A_HARVEST_KAIKO_6")&&rv.roomReward()==null,"misaligned icon "+Arrays.toString(xy));
  }
  for(String other:new String[]{"A_HARVEST_KAIKO_6","A_HARVEST_FISH_6"}){
   reset(rv);put("SHI_CARD",891,300);
   put("A_HARVEST_KAIKO_6",871,155);put(other,917,155);
   expect(rv.has("A_HARVEST_KAIKO_6")&&rv.has(other)&&rv.roomReward()==null,
      "two distinct icons at the same height "+other);
  }
  reset(rv);put("SHI_CARD",891,300);
  put("A_HARVEST_FISH_6",894,131);put("CARD_EXP",889,175);
  expect(rv.has("A_HARVEST_FISH_6")&&rv.has("CARD_EXP")&&rv.roomReward()==null,
     "a gold box cannot mask a conflicting fish");
 }
 private static void expiredRewards(RealmVision rv)throws Exception{
  reset(rv);put("A_CHECK_CARD");put("A_INVITE");put("A_DEMOUNT");
  box(694,353,81,6,new Scalar(240,121,28));
  String[] fields={"00:00:00","太鼓","勾玉+8/h"};
  RealmVision.Text read=(m,x,y,w,h)->x==926?fields[0]:x==807?fields[1]:x==804?fields[2]:null;
  rv.bind(frame,read);
  RealmVision.Card old=rv.expiredCard();
  expect(rv.timer(false)==-1&&old!=null&&old.kind==0&&old.stars==6&&old.amount==8,"expired six-star drum");
  for(String time:new String[]{null,"","00:00:01","00:00:0","00:60:00","O0:00:00","00:00:00停"}){
   fields[0]=time;rv.bind(frame,read);
   expect(rv.expiredCard()==null,"no harvest for active or ambiguous time "+time);
  }
  fields[0]="00：00：00";fields[1]="斗鱼";rv.bind(frame,read);
  expect(rv.expiredCard()==null,"wrong resource for title");
  fields[2]="体力+15/h";rv.bind(frame,read);
  expect(rv.expiredCard()!=null&&rv.expiredCard().kind==1,"fullwidth clock and matching fish");
  put("A_ACTIVATE_GRAY");rv.bind(frame,read);
  expect(rv.expiredCard()==null,"no harvest on empty slot transition");
  reset(rv);put("A_CHECK_CARD");put("A_INVITE");box(694,353,81,6,new Scalar(240,121,28));rv.bind(frame,read);
  expect(rv.expiredCard()==null,"missing occupied marker");
 }
 private static void friends(RealmVision rv) throws Exception {
  // The first Y700 row scored .964 for a 5-star drum and .940 for
  // 4 stars. Reproduce that narrow gap with just the two fixed crops.
  reset(rv);put("U_TAIKO_5",543,201);
  Mat four=Imgcodecs.imread(DIR+"U_TAIKO_4.png"),overlap=frame.submat(209,252,543,603);
  try{
   Imgproc.cvtColor(four,four,Imgproc.COLOR_BGR2RGB);
   Core.addWeighted(overlap,.70,four,.30,0,overlap);
  }finally{four.release();overlap.release();}
  put("SELECT_REALM_ON_1");put("U_ENTER_REALM");put("U_BIG_5");
  RealmVision.Text detail=(m,x,y,w,h)->x==328?"测试昵称":"勾玉+67";
  rv.bind(frame,detail);
  List<RealmVision.Card> tied=rv.cards(true);
  expect(tied.size()==1&&tied.get(0).stars==5&&rv.selected(tied.get(0)),"five lit hooks on a near-tie drum");
  put("U_BIG_4");rv.bind(frame,detail);
  expect(!rv.selected(tied.get(0)),"small icon cannot overrule four-star detail");
  for(int i:new int[]{4,5}){
   Mat hook=frame.submat(242,247,552+8*i,557+8*i),saved=hook.clone();
   try{
    hook.setTo(i==4?Scalar.all(125):new Scalar(216,102,36));
    rv.bind(frame,detail);
    expect(rv.cards(true).isEmpty(),"ambiguous drum with changed hook "+i);
   }finally{saved.copyTo(hook);saved.release();hook.release();}
  }
  for(String prefix:new String[]{"U_TAIKO_","U_FISH_"})for(int i=3;i<=6;i++){
   reset(rv);put(prefix+i,541,216);put("U_ENTER_REALM");put("U_BIG_"+i);
   String amount=prefix.contains("FISH")?"体力＋151":"勾玉+76";
   RealmVision.Text ocr=(m,x,y,w,h)->x==328?"测试昵称":amount;
   rv.bind(frame,ocr);
   List<RealmVision.Card> cards=rv.cards(true);
   expect(cards.size()==1&&cards.get(0).stars==i&&cards.get(0).kind==(prefix.contains("FISH")?1:0),"tier "+prefix+i);
   RealmVision.Card c=cards.get(0);
   expect(!rv.selected(c),"missing highlight");
   put("SELECT_REALM_ON_1");
   rv.bind(frame,ocr);
   expect(rv.selected(c),"matching selection "+prefix+i);
   rv.bind(frame,(m,x,y,w,h)->x==328?"其他昵称":amount);
   expect(!rv.selected(c),"changed friend");
   rv.bind(frame,(m,x,y,w,h)->x==328?"测试昵称":amount+"/h");
   expect(!rv.selected(c),"hourly rate cannot rank a foster offer");
   rv.bind(frame,(m,x,y,w,h)->x==328?"测试昵称":"体力+15+35");
   expect(!rv.selected(c),"ambiguous amount");
   put("U_BIG_"+(i==6?4:6));
   rv.bind(frame,ocr);
   expect(!rv.selected(c),"changed stars");
  }
 }
 private static void box(int x,int y,int w,int h,Scalar fill){
  Mat crop=frame.submat(new Rect(x,y,w,h));
  try{crop.setTo(fill);}finally{crop.release();}
 }
 private static void face(int x,int y,boolean other){
  box(x+13,y+31,78,91,new Scalar(43,89,129));
  box(x+(other?52:13),y+31,39,91,new Scalar(196,150,125));
 }
 private static void draw(int x,int y,boolean pink,int stars){
  face(x,y,false);
  box(x+10,y+165,stars*15,9,pink?new Scalar(235,101,153):new Scalar(105,158,186));
  box(x+1,y+141,3,8,new Scalar(28,197,134));
 }
 private static void roster(RealmVision rv,RealmVision.Text ocr){
  rv.bind(frame,(m,x,y,w,h)->x>=1048&&x<=1051?"0/69":ocr.read(m,x,y,w,h));
 }
 private static void filters(RealmVision rv)throws Exception {
  String[] keys={"RS_N","RS_R","RS_SR","RS_SSR","RS_SP","RS_UR","RS_MATERIAL"};
  for(int i=0;i<keys.length;i++){
   String key=keys[i];
   reset(rv);
   expect(rv.filterKey(i).equals(key),"menu key "+key);
   Point icon=put(key+"_SELECTED");
   expect(icon.equals(rv.filter()),"filter target "+key);
   for(int j=0;j<keys.length;j++)expect(rv.category(j)==(i==j),"selected "+key+" vs "+j);
   put(key);
   roster(rv,(m,x,y,w,h)->null);
   expect(rv.filter()==null&&!rv.category(i),"open menu "+key);
   reset(rv);put(key+"_SELECTED");put("U_ADD_1");
   int x=160+i*135,y=i%2==0?489:500;
   draw(x,y,i%2!=0,3);
   RealmVision.Text level=(m,a,b,w,h)->a==479?"乙的结界":"24";
   roster(rv,level);
   Point p=new Point(x+53,y+86);
   expect(p.equals(rv.candidate(i,0))&&p.equals(rv.candidate(i,i+1)),"auto and fixed "+key);
   expect(rv.candidateId(p)!=null&&rv.candidateId(new Point(x,y))==null,"candidate evidence "+key);
   expect(rv.candidate(i,(i+1)%7+1)==null&&rv.candidate((i+1)%7,0)==null,"no fallback "+key);
   roster(rv,(m,a,b,w,h)->a==479?"乙的结界":"25");
   expect(rv.candidateId(p)==null&&rv.candidate(i,0)==null,"max level 3 stars "+key);
   roster(rv,level);
   box(x+70,y+82,32,29,new Scalar(20,185,210));
   expect(rv.candidate(i,0)==null,"busy "+key);
  }
 }
 private static void lists(RealmVision rv){
  reset(rv);
  expect(rv.friendTab()==-1&&rv.friendTabTarget(true)==null&&rv.listId(false)==null,"unrecognized list");
  for(int tab=0;tab<2;tab++){
   reset(rv);
   put(tab==0?"UTILIZE_FRIEND_GROUP":"UTILIZE_ZONES_GROUP");
   expect(rv.friendTab()==tab&&rv.friendTabTarget(tab==1)==null,"tab "+tab);
   expect(new Point(tab==0?391:270,tab==0?125:127).equals(rv.friendTabTarget(tab==0)),"tab target "+tab);
   put(tab==0?"UTILIZE_ZONES_GROUP":"UTILIZE_FRIEND_GROUP");
   roster(rv,(m,x,y,w,h)->null);
   expect(rv.friendTab()==-1&&rv.friendTabTarget(tab==1)==null,"ambiguous tabs");
  }
  for(boolean friends:new boolean[]{false,true}){
   reset(rv);put(friends?"UTILIZE_FRIEND_GROUP":"A_CHECK_CARD");
   expect(rv.listId(friends)==null,"blank list unknown");
   box(300,161,228,462,Scalar.all(200));
   for(int y=200;y<530;y+=110)for(int i=0;i<6;i++)box(338+9*i,y,4,16,Scalar.all(42));
   String first=rv.listId(friends);
   expect(first!=null,"unsupported card list has label identity");
   box(215,192,82,105,Scalar.all(248));put("SELECT_REALM_ON_1");box(840,250,72,60,Scalar.all(254));
   expect(first.equals(rv.listId(friends)),"selection border, avatar and detail are ignored");
   box(407,310,4,16,Scalar.all(58));
   expect(!first.equals(rv.listId(friends)),"changed row text");
  }
 }
 private static void nursery(RealmVision rv)throws Exception{
  RealmVision.Text levels=(m,x,y,w,h)->y==28?"寄":y==53?"养":y==77?"记":y==99?"录":"11";
  reset(rv);put("RS_RECORDS_SHIKI");put("UI_BACK_BLUE");put("RS_N_SELECTED");
  int[] xs={58,271,485,699,912,1126};
  for(int i=0;i<6;i++)put("RS_EMPTY_"+(i+1));
  expect(rv.emptyMask()==-1&&rv.fullLevelMask()==-1,"no nursery plaque");
  roster(rv,levels);
  expect(rv.emptyMask()==63&&rv.fullLevelMask()==0,"six confirmed empty slots");
  for(int i=0;i<6;i++){
   int x=xs[i];
   box(x-24,213,162,228,Scalar.all(0));
   roster(rv,levels);
   expect(rv.emptyMask()==-1&&rv.maxTarget(i)==null,"unrecognized slot "+i);
   Point p=put("RS_LEVEL_MAX",x,244);
   roster(rv,levels);
   expect(rv.fullLevelMask()==1<<i&&p.equals(rv.maxTarget(i)),"max slot "+i);
   expect(rv.emptyMask()==(63&~((2<<i)-1))&&rv.maxTarget((i+1)%6)==null,"only remove max");
   box(x,244,30,22,Scalar.all(0));draw(x,242,false,2);
  }
  draw(160,489,false,2);
  roster(rv,levels);
  String id=rv.candidateId(rv.candidate(0,1));
  expect(id!=null&&rv.emptyMask()==0&&rv.fullLevelMask()==0,"all six occupied");
  for(int i=0;i<6;i++)expect(rv.placed(i,0,id),"new occupant "+i);
  face(xs[3],242,true);
  expect(!rv.placed(3,0,id)&&!rv.placed(2,1,id),"wrong occupant or class");
  put("RS_EMPTY_2");put("RS_LEVEL_MAX",xs[1],244);
  roster(rv,levels);
  expect(rv.fullLevelMask()==-1&&rv.maxTarget(1)==null,"empty and max conflict");
  put("U_ADD_1");
  roster(rv,levels);
  expect(rv.emptyMask()==-1&&rv.maxTarget(2)==null,"guest realm cannot be edited");
 }
 private static void placedLevelOne(RealmVision rv)throws Exception{
  reset(rv);put("RS_RECORDS_SHIKI");put("UI_BACK_BLUE");put("RS_N_SELECTED");
  for(int slot=2;slot<=6;slot++)put("RS_EMPTY_"+slot);
  draw(58,242,false,2);draw(160,489,false,2);
  String[] reads={null,null,null,"1","1",null};
  RealmVision.Text ocr=(m,x,y,w,h)->{
   if(x==617)return y==28?"寄":y==53?"养":y==77?"记":y==99?"录":null;
   if(x==58&&y==244&&w==24&&h==20)return reads[0];
   if(x==58&&y==243&&w==23&&h==19)return reads[1];
   if(x==61&&y==245&&w==18&&h==18)return reads[2];
   if(x==60&&y==243&&w==20&&h==20)return reads[3];
   if(x==62&&y==244&&w==16&&h==20)return reads[4];
   if(x==58&&y==246&&w==24&&h==16)return reads[5];
   return null;
  };
  String[] ids=new String[2];
  for(int i=0;i<2;i++){
   String level=Integer.toString(i+1);
   roster(rv,(m,x,y,w,h)->x==160?level:ocr.read(m,x,y,w,h));
   ids[i]=rv.candidateId(rv.candidate(0,0));
   expect(ids[i]!=null,"regular lower roster evidence for level "+level);
  }
  roster(rv,ocr);
  expect(rv.emptyMask()==62&&rv.placed(0,0,ids[0]),"two narrow reads verify level 1 in the first occupied slot");
  for(int i=3;i<=4;i++)for(String other:new String[]{null,"2"}){
   reads[i]=other;roster(rv,ocr);
   expect(!rv.placed(0,0,ids[0]),"both narrow reads must identify 1");
   reads[i]="1";
  }
  reads[3]=reads[4]="2";roster(rv,ocr);
  expect(!rv.placed(0,0,ids[1]),"matching narrow reads cannot establish another digit");
  reads[3]=reads[4]="1";
  reads[5]="11";roster(rv,ocr);
  expect(!rv.placed(0,0,ids[0]),"a wide reading of 11 vetoes two narrow readings of 1");
  reads[5]=null;
  for(int i=0;i<3;i++){
   reads[i]="2";roster(rv,ocr);
   expect(!rv.placed(0,0,ids[0]),"a conflicting normal crop blocks the narrow fallback "+i);
   reads[i]=null;
  }
  face(58,242,true);roster(rv,ocr);
  expect(!rv.placed(0,0,ids[0]),"matching level 1 reads cannot replace portrait evidence");
  roster(rv,(m,x,y,w,h)->(x==162&&y==490&&w==20&&h==20||x==164&&y==491&&w==16&&h==20)
     ?"1":ocr.read(m,x,y,w,h));
  expect(rv.rosterId(0)!=null&&rv.candidate(0,0)==null&&rv.candidate(0,1)==null,
     "placement-only level fallback cannot authorize automatic or fixed lower roster selection");
 }
 private static void weakMaxBadge(RealmVision rv)throws Exception{
  reset(rv);put("RS_RECORDS_SHIKI");put("UI_BACK_BLUE");put("RS_N_SELECTED");
  for(int slot:new int[]{2,4,5,6})put("RS_EMPTY_"+slot);
  Point strong=put("RS_LEVEL_MAX",58,244);
  int x=485;
  draw(x,242,false,2);
  Point weak=put("RS_LEVEL_MAX",x,244);
  // A narrow occlusion on the pinned badge scores about .836 on the third slot.
  box(x+3,249,3,13,Scalar.all(0));
  String[] readings={"满","满"};
  RealmVision.Text ocr=(m,a,b,w,h)->{
   if(a==617)return b==28?"寄":b==53?"养":b==77?"记":b==99?"录":null;
   if(a==weak.x-10&&b==weak.y-10&&w==20&&h==20)return readings[0];
   if(a==weak.x-13&&b==weak.y-13&&w==26&&h==26)return readings[1];
   return null;
  };
  rv.bind(frame,ocr);
  expect(rv.fullLevelMask()==5&&rv.emptyMask()==58&&strong.equals(rv.maxTarget(0))&&weak.equals(rv.maxTarget(2)),
    "two centered reads and two hooks support a warm, partly obscured max badge");
  for(int i=0;i<2;i++)for(String other:new String[]{null,"20","满级"}){
   readings[i]=other;rv.bind(frame,ocr);
   expect(rv.fullLevelMask()==-1&&rv.emptyMask()==-1&&rv.maxTarget(0)==null&&rv.maxTarget(2)==null,
     "one missing or conflicting max reading invalidates the entire row "+i+" "+other);
   readings[i]="满";
  }
  box(x+25,407,15,9,Scalar.all(0));rv.bind(frame,ocr);
  expect(rv.fullLevelMask()==-1&&rv.maxTarget(2)==null,"weak max requires at least two hooks at that slot");
  draw(x,242,false,2);
  Mat badge=frame.submat(new Rect(x,244,23,21));
  try{Core.add(badge,new Scalar(0,0,72),badge);}finally{badge.release();}
  rv.bind(frame,ocr);
  expect(rv.fullLevelMask()==-1&&rv.maxTarget(2)==null,"cold badge cannot be authorized by two OCR reads");
  put("RS_LEVEL_MAX",x,244);
  box(x,244,11,10,Scalar.all(0)); // Still a template hit, but only about .810.
  rv.bind(frame,ocr);
  expect(rv.fullLevelMask()==-1&&rv.maxTarget(2)==null,"a low score cannot be rescued by matching text");
 }
 private static void shiftedCandidate(RealmVision rv)throws Exception{
  RealmVision.Text ocr=(m,x,y,w,h)->y==28?"寄":y==53?"养":y==77?"记":y==99?"录":"11";
  String[] ids=new String[2];
  for(int i=0;i<2;i++){
   reset(rv);put("RS_RECORDS_SHIKI");put("UI_BACK_BLUE");put("RS_N_SELECTED");
   int y=i==0?489:500;
   draw(160,y,false,2);
   // Y700 moves the roster down 11 px after removal. Vary one channel
   // in five of the 13 x 11 tiles by a single quantisation step.
   if(i==1)for(int col=0;col<5;col++){
    Mat tile=frame.submat(new Rect(173+13*col,y+37,13,11));
    try{Core.add(tile,new Scalar(col%2==0?8:-8,0,0),tile);}finally{tile.release();}
   }
   roster(rv,ocr);
   Point p=rv.candidate(0,0);
   ids[i]=rv.candidateId(p);
   expect(new Point(213,y+86).equals(p)&&ids[i]!=null&&ids[i].length()==93&&ids[i].startsWith("0L2"),
      "level 11 two-hook N candidate at "+y);
  }
  String before=ids[0],after=ids[1];
  int changed=0;
  for(int i=3;i<before.length();i++)if(before.charAt(i)!=after.charAt(i))changed++;
  expect(changed==5&&RealmVision.sameCandidate(0,before,after),"five rounded channels after the roster shifts");
  expect(!RealmVision.sameCandidate(1,before,after),"different category requested");
  for(String prefix:new String[]{"1L2","0M2","0L3"})
   expect(!RealmVision.sameCandidate(0,before,prefix+after.substring(3)),"different candidate details "+prefix);
  face(160,500,true);roster(rv,ocr);
  String other=rv.candidateId(rv.candidate(0,0));
  expect(other!=null&&!RealmVision.sameCandidate(0,before,other),"another portrait with the same level and hooks");
  for(String invalid:new String[]{null,after.substring(0,92),after+"A"})
   expect(!RealmVision.sameCandidate(0,before,invalid)&&!RealmVision.sameCandidate(0,invalid,before),
      "incomplete or oversized candidate evidence");
  char[] noisy=before.toCharArray();
  noisy[92]+=2;
  expect(!RealmVision.sameCandidate(0,before,new String(noisy)),"one channel changed by two steps");
  noisy=before.toCharArray();
  for(int i=3;i<18;i++)noisy[i]++;
  expect(RealmVision.sameCandidate(0,before,new String(noisy)),"at most fifteen rounded channels");
  noisy[18]++;
  expect(!RealmVision.sameCandidate(0,before,new String(noisy)),"sixteen rounded channels exceed the limit");
 }
 private static void occupancy(RealmVision rv)throws Exception{
  reset(rv);put("RS_MATERIAL_SELECTED");put("U_ADD_2");
  for(int i=0;i<7;i++)draw(160+i*135,489,false,2);
  roster(rv,(m,x,y,w,h)->x==479?"乙的结界":x==161?"补":x==371?"寄":"1");
  expect(rv.candidate(6,1)==null&&rv.candidate(6,2)==null,"reserve and foster badges");
  expect(new Point(483,575).equals(rv.candidate(6,0)),"first free material");
  box(440,654,30,9,new Scalar(209,90,36));
  expect(new Point(483,575).equals(rv.candidate(6,3)),"orange hooks");
  box(431,630,3,8,new Scalar(6,34,40));
  expect(rv.candidate(6,3)==null,"darkened foster card");
  for(int i=2;i<=6;i++){
   reset(rv);put("RS_R_SELECTED");put("U_ADD_2");draw(160,489,true,i);
   int cap=10+5*i;
   roster(rv,(m,x,y,w,h)->x==479?"乙的结界":String.valueOf(cap));
   expect(rv.candidate(1,1)==null,"at cap "+i);
   roster(rv,(m,x,y,w,h)->x==479?"乙的结界":String.valueOf(cap-1));
   expect(rv.candidate(1,1)!=null,"below cap "+i);
  }
 }
 private static void fosterPriority(RealmVision rv)throws Exception{
  int[] levels={18,18,18,1,1,2,3};
  RealmVision.Text ocr=(m,x,y,w,h)->{
   if(x==479)return "乙的结界";
   if(y==28)return "寄";
   if(y==53)return "养";
   if(y==77)return "记";
   if(y==99)return "录";
   if((y==491||y==490)&&x>=160&&x<=970&&(x-160)%135==0)
    return Integer.toString(levels[(x-160)/135]);
   return null;
  };
  reset(rv);put("RS_N_SELECTED");put("U_ADD_1");
  for(int i=0;i<levels.length;i++)draw(160+i*135,489,false,2);
  roster(rv,ocr);
  Point first=new Point(213,575),fourth=new Point(618,575),fifth=new Point(753,575);
  expect(fourth.equals(rv.candidate(0,0)),"auto foster prefers the first level 1 over level 18");
  String id=rv.candidateId(fourth);
  expect(id!=null&&id.equals(rv.candidateId(rv.candidate(0,4))),"winning level and portrait for confirmation");
  expect(first.equals(rv.candidate(0,1)),"explicit column overrides level preference");
  levels[3]=11;
  roster(rv,ocr);
  expect(fifth.equals(rv.candidate(0,0)),"level 1 moves to fifth column");
  levels[4]=7;
  roster(rv,ocr);
  expect(new Point(888,575).equals(rv.candidate(0,0)),"lowest eligible level even without a level 1");
  levels[3]=1;levels[4]=2;
  box(635,571,32,29,new Scalar(20,185,210));
  roster(rv,ocr);
  expect(fifth.equals(rv.candidate(0,0))&&rv.candidate(0,4)==null,"busy low level excluded and ties stay leftmost");
  reset(rv);put("RS_RECORDS_SHIKI");put("UI_BACK_BLUE");put("RS_N_SELECTED");
  for(int i=0;i<levels.length;i++)draw(160+i*135,489,false,2);
  roster(rv,ocr);
  expect(first.equals(rv.candidate(0,0)),"home training keeps first eligible even with lower levels");
 }
 private static void badgeText(RealmVision rv)throws Exception{
  // Only check explicit text returned by the existing badge crops. No icon is simulated.
  reset(rv);put("RS_N_SELECTED");put("U_ADD_2");
  for(int i=0;i<3;i++)draw(160+i*135,489,false,2);
  roster(rv,(m,x,y,w,h)->x==479?"乙的结界":x==236?"锁":x==296?"锁定":"1");
  expect(rv.candidate(0,1)==null&&rv.candidate(0,2)==null,"explicit lock text vetoes fixed columns");
  expect(new Point(483,575).equals(rv.candidate(0,0)),"auto skips both lock labels");
 }
 private static void narrowRosterCounter(RealmVision rv)throws Exception{
  reset(rv);put("RS_N_SELECTED");put("U_ADD_1");
  for(int i=0;i<4;i++)draw(160+135*i,489,false,2);
  String[] counts={"0/62",null,null,"0/62"};
  int[] narrowReads={0};
  RealmVision.Text ocr=(m,x,y,w,h)->{
   if(x==479)return "乙的结界";
   if(x==617){
    if(y==28)return "寄";
    if(y==53)return "养";
    if(y==77)return "记";
    if(y==99)return "录";
   }
   if(x==1051)return counts[0];
   if(x==1050)return counts[1];
   if(x==1048)return counts[2];
   if(x==1056&&y==677&&w==82&&h==29){narrowReads[0]++;return counts[3];}
   return x<565?"17":"1";
  };
  rv.bind(frame,ocr);
  expect(new Point(618,575).equals(rv.candidate(0,0)),"narrow counter independently confirms 0/62");
  counts[3]="1/62";rv.bind(frame,ocr);
  expect(rv.candidate(0,0)==null,"conflicting narrow read must block a tap");
  counts[3]="0/62";counts[1]="1/62";rv.bind(frame,ocr);
  expect(rv.candidate(0,0)==null,"do not override a conflicting secondary read");
  counts[1]=counts[3]=null;rv.bind(frame,ocr);
  expect(rv.candidate(0,0)==null,"one read cannot authorize a tap");
  counts[3]="0/62";
  reset(rv);put("RS_N_SELECTED");put("U_ADD_2");draw(160,489,false,2);
  rv.bind(frame,ocr);
  expect(new Point(213,575).equals(rv.candidate(0,0)),"narrow counter works for either guest slot");
  reset(rv);put("RS_RECORDS_SHIKI");put("UI_BACK_BLUE");put("RS_N_SELECTED");draw(160,489,false,2);
  counts[0]=counts[3]="0/56";narrowReads[0]=0;
  rv.bind(frame,ocr);
  expect(rv.ownNursery()&&new Point(213,575).equals(rv.candidate(0,0))&&
    "0/0/56/160,489".equals(rv.rosterId(0))&&narrowReads[0]==1,"verified home roster with short 0/56 counter");
  for(String other:new String[]{null,"0/62","1/56"}){
   counts[3]=other;rv.bind(frame,ocr);
   expect(rv.candidate(0,0)==null&&rv.rosterId(0)==null,"home narrow read missing or inconsistent "+other);
  }
  counts[3]="0/56";narrowReads[0]=0;
  for(int i=1;i<=2;i++){
   counts[i]="0/62";rv.bind(frame,ocr);
   expect(rv.candidate(0,0)==null&&rv.rosterId(0)==null&&narrowReads[0]==0,
     "never override a conflicting home count from crop "+i);
   counts[i]=null;
  }
  counts[0]="0/5?";rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,0)==null&&narrowReads[0]==0,"invalid first count forbids narrow fallback");
  counts[0]="0/56";
  reset(rv);put("RS_N_SELECTED");draw(160,489,false,2);rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,0)==null&&narrowReads[0]==0,
    "no narrow fallback outside a verified home or guest roster");
 }
 private static void scroll(RealmVision rv)throws Exception{
  reset(rv);put("RS_N_SELECTED");put("U_ADD_1");
  draw(160,489,false,2);draw(379,489,false,2);draw(514,489,false,2);
  String[] page={"5/69","5/69"};
  RealmVision.Text ocr=(m,x,y,w,h)->x==479?"乙的结界":x==1051?page[0]:x==1050||x==1048?page[1]:"17";
  rv.bind(frame,ocr);
  String id=rv.rosterId(0);
  expect(id!=null&&rv.rosterId(1)==null,"roster bound to active category");
  expect(rv.candidate(0,1)==null&&rv.candidate(0,2)==null,"never reinterpret fixed columns after scrolling");
  expect(new Point(432,575).equals(rv.candidate(0,0)),"first whole visible card after swipe");
  rv.bind(frame,ocr);
  expect(id.equals(rv.rosterId(0)),"stable page fingerprint");
  page[0]=page[1]="0/69";rv.bind(frame,ocr);
  expect(!id.equals(rv.rosterId(0))&&rv.candidate(0,1)==null,"counter at zero but columns displaced");
  page[0]="1/69";rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,0)==null,"counter crops disagree");
  page[0]=page[1]="70/69";rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,0)==null,"counter exceeds total");
  page[0]=page[1]=null;rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,0)==null,"misaligned without counter");
  reset(rv);put("RS_N_SELECTED");put("U_ADD_1");
  draw(970,489,false,2);
  rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,7)==null&&rv.candidate(0,0)!=null,"no counter allows only aligned automatic selection");
  page[0]="0/69";rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,0)==null,"one missing counter is ambiguous");
  page[0]=page[1]="10/xx";rv.bind(frame,ocr);
  expect(rv.rosterId(0)==null&&rv.candidate(0,0)==null,"invalid counter cannot authorize visible selection");
  page[0]=page[1]="69/69";rv.bind(frame,ocr);
  expect(rv.candidate(0,7)==null&&new Point(1023,575).equals(rv.candidate(0,0)),"last aligned card only in auto mode");
  put("RS_LEVEL_MAX",970,490);rv.bind(frame,ocr);
  expect(rv.rosterId(0)!=null&&rv.candidate(0,0)==null,"all-max final page still identifiable");
 }
 private static void levels(RealmVision rv) throws Exception {
  reset(rv);put("RS_N_SELECTED");put("U_ADD_1");put("CHECK_FRIEND_REALM_2");
  RealmVision.Text level=(m,x,y,w,h)->x==479?"测试昵称的结界":(x==160||x==158)?"19":null;
  roster(rv,level);
  expect(rv.nCandidate()==null,"grey card");
  box(170,650,28,12,new Scalar(105,158,186));
  box(161,628,34,13,new Scalar(28,197,134));
  roster(rv,(m,x,y,w,h)->x==479?"测试昵称的结界":null);
  expect(rv.nCandidate()==null,"unknown level");
  roster(rv,(m,x,y,w,h)->x==479?"测试昵称的结界":"20");
  expect(rv.nCandidate()==null,"max level");
  roster(rv,(m,x,y,w,h)->x==479?"测试昵称":"1");
  expect(rv.nCandidate()==null,"missing friend title suffix");
  roster(rv,level);
  expect(rv.friendName().equals("测试昵称"),"read friend title");
  expect(rv.nCandidate()==null,"missing artwork");
  face(160,489,false);
  expect(new Point(213,575).equals(rv.nCandidate()),"eligible N");
  roster(rv,(m,x,y,w,h)->x==479?"测试昵称的结界":w==24?"19":"1");
  expect(rv.nCandidate()==null,"level crops disagree");
  box(230,578,33,32,new Scalar(27,192,195));
  roster(rv,level);
  expect(rv.nCandidate()==null,"in use");
  box(230,578,33,32,Scalar.all(0));
  put("RS_LEVEL_MAX",175,498);
  roster(rv,level);
  expect(rv.nCandidate()==null,"gold max badge");
  reset(rv);
  roster(rv,(m,x,y,w,h)->x==21?"全部":null);
  expect(new Point(62,650).equals(rv.filter()),"all filter");
  put("RS_N");
  roster(rv,(m,x,y,w,h)->"全部");
  expect(rv.filter()==null,"open filter");
 }
 private static void prompts(RealmVision rv) throws Exception {
  reset(rv);
  Point ok=put("UI_CONFIRM",673,428);
  int line=ok.y-128;
  RealmVision.Text consent=(m,x,y,w,h)->y==line?"是否寄养该式神？":null;
  rv.bind(frame,consent);
  expect(rv.confirm(true,0,67)==null,"missing cancel");
  put("UI_CANCEL",430,430);
  rv.bind(frame,consent);
  expect(rv.confirm(true,0,67)==null&&rv.confirm(false,0,8)==null,"generic foster dialog");
  rv.bind(frame,(m,x,y,w,h)->y==line?"确认激活此结界卡？":null);
  expect(ok.equals(rv.confirm(false,0,8))&&rv.confirm(true,0,67)==null,"only activation prompt");
  for(String s:new String[]{"","购买后激活此结界卡？","勾玉+1","是否替换该式神？","是否取消寄养该式神？","是否锁定该式神？"}){
   rv.bind(frame,(m,x,y,w,h)->y==line?s:null);
   expect(rv.confirm(false,0,8)==null&&rv.confirm(true,0,67)==null,"unrelated dialog "+s);
  }
  rv.bind(frame,(m,x,y,w,h)->y==line?"确认激活该结界卡？":"消耗勾玉");
  expect(rv.confirm(false,0,8)==null,"extra line");

  reset(rv);
  Point privateOk=put("UI_CONFIRM",665,407);
  put("UI_CANCEL",438,409);
  RealmVision.Text slots=(m,x,y,w,h)->x==432&&y==287?"是否将寄养位置":
    x==637&&y==287?"一设为私有，寄养":x==535&&y==316?"位置二设为私有？":null;
  rv.bind(frame,slots);
  expect(rv.confirm(false,0,8)==null,"slot prompt outside card page");
  put("A_CHECK_CARD");rv.bind(frame,slots);
  expect(privateOk.equals(rv.confirm(false,0,8)),"both default slots private");
  expect(rv.confirm(true,0,67)==null,"slot prompt cannot send a foster");
  rv.bind(frame,(m,x,y,w,h)->x==494&&y==312?"位置二设为私有？":slots.read(m,x,y,w,h));
  expect(privateOk.equals(rv.confirm(false,0,8)),"wide crop also sees the second private slot");
  rv.bind(frame,(m,x,y,w,h)->x==494&&y==312?"位置二设为公开？":slots.read(m,x,y,w,h));
  expect(rv.confirm(false,0,8)==null,"conflicting slot readings");
  for(int changed:new int[]{432,637,535}){
   rv.bind(frame,(m,x,y,w,h)->x==changed?null:slots.read(m,x,y,w,h));
   expect(rv.confirm(false,0,8)==null,"incomplete slot prompt "+changed);
  }
  for(int changed:new int[]{637,535}){
   rv.bind(frame,(m,x,y,w,h)->{
    String text=slots.read(m,x,y,w,h);
    return text!=null&&x==changed?text.replace("私有","公开"):text;
   });
   expect(rv.confirm(false,0,8)==null,"public slot "+changed);
  }
  rv.bind(frame,(m,x,y,w,h)->y==348?"额外消耗":slots.read(m,x,y,w,h));
  expect(rv.confirm(false,0,8)==null,"slot prompt with warning");
 }
 private static void foster(RealmVision rv) throws Exception {
  reset(rv);
  put("RS_RECORDS_SHIKI");put("UI_BACK_BLUE");
  expect(!rv.ownNursery(),"unknown nursery");
  rv.bind(frame,(m,x,y,w,h)->y==28?"寄":y==53?"养":y==77?"记":y==99?"录":null);
  expect(rv.ownNursery(),"own nursery plaque");
  put("U_ENTER_REALM");
  rv.bind(frame,(m,x,y,w,h)->y==28?"寄":y==53?"养":y==77?"记":y==99?"录":null);
  expect(!rv.ownNursery(),"plaque behind list");
  reset(rv);
  put("RS_N_SELECTED");put("U_ADD_2");
  draw(160,489,false,2);
  roster(rv,(m,x,y,w,h)->x==479?"乙的结界":"19");
  String id=rv.candidateId(rv.candidate(0,1));
  expect(id!=null,"candidate for confirmation");
  reset(rv);
  Point ok=put("U_CONFIRM_SMALL");
  put("RS_N_SELECTED");face(585,213,false);
  box(596,374,25,12,new Scalar(105,158,186));
  Map<Integer,String> text=new HashMap<>();
  text.put(505,"确认寄养所选式神？");text.put(566,"6小时收益");text.put(497,"取消");
  text.put(585,"19");text.put(583,"19");text.put(685,"勾玉+67");
  RealmVision.Text labels=(m,x,y,w,h)->text.get(x);
  rv.bind(frame,labels);
  expect(rv.confirm(true,0,67)==null,"missing candidate");
  expect(ok.equals(rv.confirm(true,0,67,0,id)),"foster offer");
  expect(rv.confirm(true,0,67,1,id)==null,"wrong category");
  face(585,213,true);
  rv.bind(frame,labels);
  expect(rv.confirm(true,0,67,0,id)==null,"different artwork, same level");
  face(585,213,false);
  text.put(585,"18");text.put(583,"18");
  rv.bind(frame,labels);
  expect(rv.confirm(true,0,67,0,id)==null,"different level, same portrait");
  text.put(585,"19");text.put(583,"19");
  rv.bind(frame,labels);
  expect(rv.confirm(true,1,67,0,id)==null,"wrong offer kind");
  expect(rv.confirm(true,0,68,0,id)==null,"wrong offer yield");
  expect(rv.confirm(false,0,67)==null,"offer cannot activate stock");
  text.put(685,"每小时勾玉+67");
  rv.bind(frame,labels);
  expect(rv.confirm(true,0,67,0,id)==null,"reject hourly amount in six-hour offer");
  // Y700 can miss the last digit in the narrow six-hour stamina crop.
  text.remove(685);text.put(681,"体力+151");text.put(684,"体力+151");
  rv.bind(frame,labels);
  expect(ok.equals(rv.confirm(true,1,151,0,id)),"two wider reads confirm three-digit stamina");
  expect(rv.confirm(true,1,150,0,id)==null&&rv.confirm(true,0,151,0,id)==null,
    "wider offer must agree with the selected friend and resource");
  for(int x:new int[]{681,684}){
   for(String bad:new String[]{"","体力+15","体力+152","每小时体力+151","勾玉+151"}){
    text.put(x,bad);rv.bind(frame,labels);
    expect(rv.confirm(true,1,151,0,id)==null,"reject missing or conflicting wider offer "+x);
   }
   text.put(x,"体力+151");
  }
  for(String bad:new String[]{"体力+15","151?","每小时体力+151"}){
   text.put(685,bad);rv.bind(frame,labels);
   expect(rv.confirm(true,1,151,0,id)==null,"never override nonempty six-hour read");
  }
  text.remove(685);text.put(681,"体力+99");text.put(684,"体力+99");rv.bind(frame,labels);
  expect(rv.confirm(true,1,99,0,id)==null,"wider crops are for three-digit stamina only");
  text.remove(681);text.remove(684);
  text.put(685,"体力+100");
  rv.bind(frame,labels);
  expect(ok.equals(rv.confirm(true,1,100,0,id)),"stamina offer");
  text.put(505,"是否取消寄养该式神？");
  rv.bind(frame,labels);
  expect(rv.confirm(true,1,100,0,id)==null,"wrong offer title");
  text.put(505,"确认寄养所选式神？");
  text.put(583,"20");text.put(585,"20");
  rv.bind(frame,labels);
  expect(rv.confirm(true,1,100,0,id)==null,"max level in offer");
  text.put(583,"19");text.put(585,"19");
  box(596,374,25,12,Scalar.all(125));
  rv.bind(frame,labels);
  expect(rv.confirm(true,1,100,0,id)==null,"missing N stars in offer");
 }
 private static void clocks(RealmVision rv) throws Exception {
  reset(rv);
  int[] calls={0};
  RealmVision.Text first=(m,x,y,w,h)->{calls[0]++;return x==1136?"05：59：59":"12:01:02";};
  rv.bind(frame,first);
  expect(rv.timer(true)==21599&&rv.timer(true)==21599&&calls[0]==1,"reuse an OCR crop only within the current frame");
  rv.bind(frame,first);
  expect(rv.timer(true)==21599&&calls[0]==2,"new frame requires a fresh observation");
  expect(rv.timer(true)==21599&&rv.timer(false)==43262,"timer");
  expect(!rv.bothOccupied(),"one guest timer cannot prove a full realm");
  rv.bind(frame,(m,x,y,w,h)->x==1136?"05:59:59":x==966?"05:19:43":null);
  expect(rv.bothOccupied(),"two guest timers");
  put("U_ADD_1");rv.bind(frame,(m,x,y,w,h)->"00:04:00");
  expect(!rv.bothOccupied(),"positive slot marker excludes full state");
  for(String s:new String[]{"00:00:00","1:73:10","60:10:01","06:00:01","10","06:00:00停"}){
   rv.bind(frame,(m,x,y,w,h)->s);
   expect(rv.timer(true)==-1,"invalid time "+s);
  }
 }
 public static void main(String[] args) throws Exception {
  System.loadLibrary("opencv_java490");
  for(String row:Files.readAllLines(Paths.get(DIR+"templates.txt"))){
   String[] parts=row.split(" ");
   int[] p=Arrays.stream(parts[1].split(",")).mapToInt(Integer::parseInt).toArray();
   areas.put(parts[0],new Rect(p[0],p[1],p[2],p[3]));
  }
  frame=new Mat(720,1280,CvType.CV_8UC3);
  try(RealmVision rv=new RealmVision(name->new FileInputStream(DIR+name))){
   templates(rv);inventory(rv);roomRewards(rv);expiredRewards(rv);friends(rv);filters(rv);lists(rv);nursery(rv);occupancy(rv);scroll(rv);narrowRosterCounter(rv);
   fosterPriority(rv);badgeText(rv);weakMaxBadge(rv);shiftedCandidate(rv);placedLevelOne(rv);
   levels(rv);prompts(rv);foster(rv);clocks(rv);
  }finally{frame.release();}
  System.out.println("RealmVision: "+areas.size()+" pinned templates, "+checks+" checks (synthetic scenes and scripted OCR)");
 }
}
