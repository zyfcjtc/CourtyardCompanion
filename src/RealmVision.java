package dev.y700.duallab;

import android.content.res.AssetManager;
import android.graphics.Point;
import ai.onnxruntime.OrtException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.opencv.core.*;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

/** Single-frame realm observations. No gestures, dynamic templates, or access to the update store. */
final class RealmVision implements AutoCloseable {
 interface Source { InputStream open(String file) throws IOException; }
 interface Text { String read(Mat frame,int x,int y,int width,int height) throws OrtException; }

 static final class Card {
  final int kind,stars,x,y,amount;
  final String name;
  final boolean friend;
  Card(int kind,int stars,int x,int y,int amount,String name,boolean friend){
   this.kind=kind;this.stars=stars;this.x=x;this.y=y;
   this.amount=amount;this.name=name;this.friend=friend;
  }
  boolean same(Card c){
   return friend==c.friend&&kind==c.kind&&stars==c.stars&&amount==c.amount&&
      Math.abs(x-c.x)<=4&&Math.abs(y-c.y)<=4&&name.equals(c.name);
  }
 }

 private static final class Template {
  final Mat rgb;
  final Rect area;
  final double min;
  Template(Mat rgb,Rect area,double min){this.rgb=rgb;this.area=area;this.min=min;}
 }
 private static final class Hit {
  final String key;
  final int x,y,bottom;
  final double score;
  Hit(String key,Rect r,double score){
   this.key=key;this.x=r.x+r.width/2;this.y=r.y+r.height/2;
   this.bottom=r.y+r.height;this.score=score;
  }
  int stars(){return key.charAt(key.length()-1)-'0';}
  int kind(){return key.contains("FISH")?1:0;}
 }
 private final Map<String,Template> templates=new HashMap<>();
 private final Map<String,Point> found=new HashMap<>();
 // Shared checks (owner, roster and slot state) often ask for the same crop.
 // Never reuse a response across frames, even if the caller reuses the Mat.
 private final Map<Rect,String> readings=new HashMap<>();
 private final Mat scores=new Mat();
 private Mat frame; // borrowed from Vision
 private Text text;
 private List<Card> stock,guests;

 RealmVision(AssetManager assets) throws IOException {this(file->assets.open("realm/"+file));}
 RealmVision(Source source) throws IOException {
  try(BufferedReader in=new BufferedReader(new InputStreamReader(source.open("templates.txt"),StandardCharsets.US_ASCII))){
   String line;
   while((line=in.readLine())!=null){
    String[] p=line.split(" "),a=p[1].split(",");
    Rect area=new Rect(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3]));
    double minimum=Double.parseDouble(p[2]);
    if(templates.containsKey(p[0]))throw new IOException("重复的结界模板");
    try(InputStream png=source.open(p[0]+".png");ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
     byte[] buf=new byte[8192];
     for(int n;(n=png.read(buf))!=-1;)bytes.write(buf,0,n);
     MatOfByte data=new MatOfByte(bytes.toByteArray());
     try{
      Mat rgb=Imgcodecs.imdecode(data,Imgcodecs.IMREAD_COLOR);
      templates.put(p[0],new Template(rgb,area,minimum));
      if(rgb.empty()||rgb.cols()>area.width||rgb.rows()>area.height)throw new IOException("无法读取结界模板 "+p[0]);
      Imgproc.cvtColor(rgb,rgb,Imgproc.COLOR_BGR2RGB);
     }finally{data.release();}
    }
   }
  }catch(IOException|RuntimeException problem){close();throw problem;}
 }
 @Override public void close(){
  for(Template t:templates.values())t.rgb.release();
  templates.clear();found.clear();readings.clear();scores.release();frame=null;text=null;stock=guests=null;
 }
 void load(Mat rgb,NameReader reader){bind(rgb,reader::readBox);}
 void bind(Mat rgb,Text reader){
  if(rgb.cols()!=1280||rgb.rows()!=720||rgb.type()!=CvType.CV_8UC3)
   throw new IllegalArgumentException("结界识别需要 1280×720 RGB");
  found.clear();readings.clear();stock=guests=null;frame=rgb;text=reader;candidatePoint=null;candidateProof=null;checkedSlots=false;
  columns.clear();page=null;checkedPage=false;
 }
 boolean has(String key){return find(key)!=null;}
 Point find(String key){
  if(!found.containsKey(key)){
   Hit hit=one(key,null);
   Point p=hit==null?null:new Point(hit.x,hit.y);
   if(p==null&&(key.equals("SHI_CARD")||key.equals("SHI_GROWN")))
    for(int i=1;i<=3&&p==null;i++)p=find(key+"_"+i);
   found.put(key,p);
  }
  return found.get(key);
 }
 Point harvest(){
  for(String key:HARVEST){Point p=find(key);if(p!=null)return p;}
  return null;
 }
 private static final String[] HARVEST={
  "A_HARVEST_EXP","A_HARVEST_FISH4","A_HARVEST_FISH_3","A_HARVEST_FISH_6",
  "A_HARVEST_KAIKO_3","A_HARVEST_KAIKO_4","A_HARVEST_KAIKO_6","A_HARVEST_MOON_3","CARD_EXP"
 };
 // The right banner opens the card page. Only its separate floating icon
 // can collect earnings. A gold box can remain visible after collection.
 String roomReward(){
  Point flag=find("SHI_CARD");
  if(flag==null)return null;
  List<Hit> hits=new ArrayList<>(2);
  for(String key:HARVEST){
   Template t=templates.get(key);
   scan(key,t.area,hits,t,false);
   if(hits.size()>2)return null;
  }
  if(hits.isEmpty())return null;
  Hit first=hits.get(0);
  for(Hit hit:hits){
   // Y700: the box is about 10 px right and 150 px above the banner
   // lettering. Skins crop the lettering at slightly different heights.
   if(Math.abs(hit.x-flag.x-10)>24||Math.abs(hit.y-flag.y+150)>28)return null;
   // The two pinned crops of the same box differ by (1,3) in center.
   if(hit!=first&&(!first.key.equals("A_HARVEST_EXP")||!hit.key.equals("CARD_EXP")||
       Math.abs(hit.x-first.x)>4||Math.abs(hit.y-first.y)>4))return null;
  }
  found.put(first.key,new Point(first.x,first.y));
  return first.key;
 }
 private Hit one(String key,Rect area){return scan(key,area,null);}
 private Hit scan(String key,Rect area,List<Hit> rows){
  Template t=templates.get(key);
  if(t==null)throw new IllegalArgumentException("未知结界模板 "+key);
  return scan(key,area==null?t.area:area,rows,t,true);
 }
 private Hit scan(String key,Rect area,List<Hit> rows,Template t,boolean byRow){
  Mat window=frame.submat(area);
  try{Imgproc.matchTemplate(window,t.rgb,scores,Imgproc.TM_CCOEFF_NORMED);}
  finally{window.release();}
  for(int i=0;i<6;i++){
   Core.MinMaxLocResult r=Core.minMaxLoc(scores);
   if(!(r.maxVal>=t.min))break;
   int left=(int)r.maxLoc.x,top=(int)r.maxLoc.y;
   Rect box=new Rect(area.x+left,area.y+top,t.rgb.cols(),t.rgb.rows());
   if(!buttonColor(key,box))break;
   Hit hit=new Hit(key,box,r.maxVal);
   if(rows==null)return hit;
   rows.add(hit);
   // Card lists have one entry per row. For hall rewards preserve any
   // competing match, including a second copy at the same height.
   Mat band=byRow?scores.rowRange(Math.max(0,top-40),Math.min(scores.rows(),top+41)):
     scores.submat(Math.max(0,top-4),Math.min(scores.rows(),top+5),
       Math.max(0,left-4),Math.min(scores.cols(),left+5));
   try{band.setTo(Scalar.all(-1));}finally{band.release();}
  }
  return null;
 }
 // The disabled and enabled versions have almost identical edges.
 private boolean buttonColor(String key,Rect box){
  boolean grey=key.equals("A_ACTIVATE_GRAY");
  if(!grey&&!key.equals("A_ACTIVATE_YELLOW")&&!key.equals("A_INVITE")&&!key.equals("UI_CONFIRM")&&
     !key.equals("UI_CONFIRM_SAMLL")&&!key.equals("U_ENTER_REALM")&&!key.equals("U_CONFIRM_SMALL"))return true;
  Mat cut=frame.submat(box);
  try{
   double[] rgb=Core.mean(cut).val;
   return grey?Math.abs(rgb[0]-rgb[2])<10:rgb[0]-rgb[2]>28&&rgb[0]>95;
  }finally{cut.release();}
 }

 private String read(int x,int y,int w,int h) throws OrtException {
  Rect rect=new Rect(x,y,w,h);
  String value=readings.get(rect);
  if(value==null){
   String raw=text.read(frame,x,y,w,h);
   value=raw==null?"":raw.trim();
   readings.put(rect,value);
  }
  return value;
 }
 private static final Pattern TIME=Pattern.compile("([0-9]{1,2})[:：]([0-5][0-9])[:：]([0-5][0-9])");
 int timer(boolean fostering) throws OrtException {
  return seconds(fostering?read(1136,120,102,31):read(926,262,95,31),fostering);
 }
 private boolean guestSlotOpen(){return has("U_ADD_1")||has("U_ADD_2");}
 boolean bothOccupied()throws OrtException{
  return !guestSlotOpen()&&timer(true)>0&&seconds(read(966,120,102,31),true)>0;
 }
 private static int seconds(String clock,boolean fostering){
  Matcher m=TIME.matcher(clock);
  if(!m.matches())return -1;
  int seconds=Integer.parseInt(m.group(1))*3600+Integer.parseInt(m.group(2))*60+Integer.parseInt(m.group(3));
  return seconds>0&&seconds<=(fostering?6:48)*3600?seconds:-1;
 }
 private static final Pattern YIELD=Pattern.compile("(?:每小时)?(?:(勾玉|体力)[+＋]?([1-9][0-9]{0,2})|[+＋]?([1-9][0-9]{0,2})(勾玉|体力))(?:/(?:小时|[hH]))?");
 private static final class Yield {
  final int kind,value;
  Yield(String label,String number){kind=label.equals("勾玉")?0:1;value=Integer.parseInt(number);}
 }
 private Yield yieldAt(int x,int y,int w,int h) throws OrtException {
  return yieldAt(x,y,w,h,true);
 }
 private Yield yieldAt(int x,int y,int w,int h,boolean stock)throws OrtException{
  String raw=read(x,y,w,h).replace(" ","");
  if(!stock&&(raw.contains("小时")||raw.contains("/")))return null;
  Matcher m=YIELD.matcher(raw);
  if(!m.matches())return null;
  return m.group(1)!=null?new Yield(m.group(1),m.group(2)):new Yield(m.group(4),m.group(3));
 }
 int friendAmount(int kind) throws OrtException {
  Yield result=yieldAt(824,418,114,32,false);
  return result!=null&&result.kind==kind?result.value:-1;
 }
 private static final String[] FRIEND_CARDS={"U_TAIKO_","U_FISH_"};
 private static final String[] STOCK_CARDS={"CARDS_KAIKO_","CARDS_FISH_"};
 private static final int UNKNOWN=-1;
 private static int anchor(Hit h,boolean friends){
  if(friends)return h.bottom-(h.key.equals("U_FISH_3")?29:33);
  return h.bottom-(h.key.equals("CARDS_KAIKO_5")?33:44);
 }
 // Both 4-star stock crops show only the star strip. They cannot identify a card type.
 private static int kind(Hit h,boolean friends){return !friends&&h.stars()==4?UNKNOWN:h.kind();}
 // Small 4- and 5-star friend icons share most of the same illustration.
 // Only break this particular tie on a strong 5-star match with five
 // orange hooks followed by one grey hook. The large detail is checked
 // independently by selected() before entering a friend's realm.
 private boolean fiveStarFriend(Hit best,Hit other){
  if(best.stars()!=5||other.stars()!=4||best.kind()!=other.kind()||best.score<.94||
     Math.abs(best.x-other.x)>4||Math.abs(best.bottom-other.bottom)>4)return false;
  for(int i=0;i<6;i++){
   double[] rgb=mean(best.x-22+8*i,best.bottom-13,5,5);
   if(i<5){
    if(rgb[0]<175||rgb[0]-rgb[2]<100||rgb[1]-rgb[2]<30)return false;
   }else if(rgb[0]<80||rgb[0]>180||Math.abs(rgb[0]-rgb[2])>30||Math.abs(rgb[1]-rgb[2])>24)return false;
  }
  return true;
 }
 private boolean ambiguous(Hit best,List<Hit> hits,boolean friends){
  for(Hit other:hits){
   if(Math.abs(anchor(best,friends)-anchor(other,friends))>44)continue;
   if(other.stars()==best.stars()&&kind(other,friends)==kind(best,friends))continue;
   if(other.score>=best.score-.035&&!(friends&&fiveStarFriend(best,other)))return true;
  }
  return false;
 }
 List<Card> cards(boolean friends) throws OrtException {
  List<Card> cache=friends?guests:stock;
  if(cache!=null)return cache;
  List<Hit> hits=new ArrayList<>();
  for(String prefix:friends?FRIEND_CARDS:STOCK_CARDS)
   for(int s=3;s<=6;s++)scan(prefix+s,null,hits);
  hits.sort((a,b)->Double.compare(b.score,a.score));
  List<Card> result=new ArrayList<>();
  List<Integer> seen=new ArrayList<>();
  rows: for(Hit hit:hits){
   int y=anchor(hit,friends);
   for(int previous:seen)if(Math.abs(previous-y)<=44)continue rows;
   seen.add(y);
   if(ambiguous(hit,hits,friends))continue;
   int kind=kind(hit,friends),amount=UNKNOWN;
   String name="";
   if(friends){
    if(y<197||y>574)continue;
    name=read(328,y-15,201,31);
   }else{
    if(y<191||y>604)continue;
    // Yield line lies in the fixed x range beside the card. Never borrow from an adjacent row.
    Yield value=yieldAt(301,y+15,145,30);
    if(value!=null){
     if(kind!=UNKNOWN&&value.kind!=kind)continue;
     kind=value.kind;amount=value.value;
    }
    if(kind==UNKNOWN)continue;
   }
   result.add(new Card(kind,hit.stars(),hit.x,y,amount,name,friends));
  }
  if(!friends)fiveStarDrums(result,seen);
  result.sort(Comparator.comparingInt(c->c.y));
  cache=Collections.unmodifiableList(result);
  if(friends)guests=cache;else stock=cache;
  return cache;
 }

 // A second five-star skin shares the drum artwork but not the bottom of
 // the pinned crop. An art match alone is never proof of its type or tier.
 private void fiveStarDrums(List<Card> result,List<Integer> seen)throws OrtException{
  String key="CARDS_KAIKO_5";
  Template base=templates.get(key);
  Mat art=base.rgb.submat(new Rect(8,0,76,44));
  List<Hit> hits=new ArrayList<>();
  try{scan(key,base.area,hits,new Template(art,base.area,.91),true);}finally{art.release();}
  rows:for(Hit h:hits){
   int y=h.y+3;
   if(y<191||y>604||Math.abs(h.x-236)>4)continue;
   for(int known:seen)if(Math.abs(known-y)<=44)continue rows;
   if(countStars(196,y+30)!=5||!"太鼓".equals(read(301,y-38,110,34)))continue;
   Yield value=yieldAt(301,y+15,145,30);
   if(value!=null&&value.kind==0)result.add(new Card(0,5,h.x,y,value.value,"",false));
  }
 }
 String stockFilter()throws OrtException{
  String label=read(364,105,122,38);
  switch(label){
   case "全部":case "太鼓":case "斗鱼":case "伞室内":case "太阴符咒":case "特殊变异":
    return label;
   default:return "";
  }
 }
 boolean descendingStock()throws OrtException{return "星级降序".equals(read(218,104,115,40));}
 boolean zeroStock()throws OrtException{return "0/10000".equals(read(359,639,133,33));}

 private boolean highlighted(Card c){
  // Row y can shift after a swipe. The violet selection edge must actually cross this row.
  Rect stripe=new Rect(598,c.y-48,39,96);
  for(int i=1;i<=4;i++)if(one("SELECT_REALM_ON_"+i,stripe)!=null)return true;
  return false;
 }
 // The stock panel uses slightly resized art. Cross-check all six stars,
 // the full card title, and its resource label and yield in the details.
 private boolean stockDetail(Card c) throws OrtException {
  if(countStars(694,353)!=c.stars||!(c.kind==0?"太鼓":"斗鱼").equals(read(807,258,110,34)))return false;
  Yield value=yieldAt(804,323,137,31);
  return value!=null&&value.kind==c.kind&&value.value==c.amount;
 }
 // A spent card still shows Invite and Demount until its earnings are collected.
 // timer() also returns -1 for unreadable text, so require an explicit zero here.
 Card expiredCard()throws OrtException{
  if(!has("A_CHECK_CARD")||!has("A_INVITE")||!has("A_DEMOUNT")||has("A_EMPTY")||
     has("A_ACTIVATE_GRAY")||has("A_ACTIVATE_YELLOW"))return null;
  String clock=read(926,262,95,31).replace('：',':');
  if(!"00:00:00".equals(clock)&&!"0:00:00".equals(clock))return null;
  String title=read(807,258,110,34);
  int kind="太鼓".equals(title)?0:"斗鱼".equals(title)?1:UNKNOWN;
  int stars=countStars(694,353);
  if(kind==UNKNOWN||stars<3)return null;
  Yield value=yieldAt(804,323,137,31);
  if(value==null||value.kind!=kind)return null;
  return new Card(kind,stars,738,317,value.value,title,false);
 }
 private double[] mean(int x,int y,int w,int h){
  Mat box=frame.submat(new Rect(x,y,w,h));
  try{return Core.mean(box).val;}finally{box.release();}
 }
 // Read the six filled (orange) / empty (grey) hooks in order. The surrounding
 // illustration differs between card kinds, so whole-strip scores alone are ambiguous.
 private int countStars(int x,int y){
  int stars=0;
  for(int i=0;i<6;i++){
   double[] rgb=mean(x+15*i,y,6,6);
   if(rgb[0]>145&&rgb[0]-rgb[2]>75&&rgb[1]-rgb[2]>24){
    if(i!=stars)return UNKNOWN;
    stars++;
   }else if(rgb[0]<52||Math.abs(rgb[0]-rgb[2])>38||Math.abs(rgb[1]-rgb[2])>32)return UNKNOWN;
  }
  return stars;
 }
 boolean selected(Card c) throws OrtException {
  if(c==null)return false;
  // The selected copy leaves stock. Verify the socket against the original
  // candidate, even when the next card has moved into its old row.
  if(!c.friend)return c.amount>0&&has("A_CHECK_CARD")&&has("A_ACTIVATE_YELLOW")&&!has("A_ACTIVATE_GRAY")&&
    !has("A_EMPTY")&&!has("A_INVITE")&&stockDetail(c);
  if(c.name.isEmpty())return false;
  boolean present=false;
  for(Card now:cards(true)){
   if(c.same(now))present=true;
   else if(highlighted(now))return false;
  }
  return present&&has("U_ENTER_REALM")&&highlighted(c)&&countStars(842,333)==c.stars&&friendAmount(c.kind)>0;
 }

 int friendTab(){
  boolean same=has("UTILIZE_FRIEND_GROUP"),cross=has("UTILIZE_ZONES_GROUP");
  return same==cross?UNKNOWN:cross?1:0;
 }
 Point friendTabTarget(boolean cross){
  if(friendTab()!=(cross?0:1))return null;
  Rect area=templates.get(cross?"UTILIZE_ZONES_GROUP":"UTILIZE_FRIEND_GROUP").area;
  return new Point(area.x+area.width/2,area.y+area.height/2);
 }

 // The stationary text column survives selection, avatar animation and changes
 // to the detail panel. Include row offsets, even for unsupported card types.
 // No identifiable label is not proof that a swipe reached the bottom.
 String listId(boolean friends){
  int tab=friends?friendTab():2;
  if(tab<0||!friends&&!has("A_CHECK_CARD"))return null;
  Rect bounds=friends?new Rect(328,172,190,419):new Rect(301,164,144,457);
  Mat area=frame.submat(bounds),gray=new Mat();
  try{
   Imgproc.cvtColor(area,gray,Imgproc.COLOR_RGB2GRAY);
   Imgproc.adaptiveThreshold(gray,gray,255,Imgproc.ADAPTIVE_THRESH_MEAN_C,Imgproc.THRESH_BINARY_INV,17,42);
   byte[] row=new byte[bounds.width];
   StringBuilder id=new StringBuilder().append(tab);
   int start=0,ink=0,hash=1;
   for(int y=0;y<=bounds.height;y++){
    int n=0,bits=0;
    if(y<bounds.height){
     gray.get(y,0,row);
     for(int x=0;x<row.length;x++)if(row[x]!=0){n++;bits|=1<<(x/8);}
    }
    if(n>=2&&n<row.length*3/4){
     if(ink==0)start=y;
     ink+=n;hash=31*hash+bits;
    }else if(ink>0){
     if(ink>=35&&y-start>=8&&y-start<=35)id.append('/').append(start).append('.').append(hash);
     ink=0;hash=1;
    }
   }
   return id.length()==1?null:id.toString();
  }finally{gray.release();area.release();}
 }

 private static final String[] FILTERS={"RS_N","RS_R","RS_SR","RS_SSR","RS_SP","RS_UR","RS_MATERIAL"};
 String filterKey(int category){
  if(category<0||category>=FILTERS.length)throw new IllegalArgumentException("未知式神类别");
  return FILTERS[category];
 }
 private int selectedCategory(){
  int selected=UNKNOWN;
  for(int i=0;i<FILTERS.length;i++)if(has(FILTERS[i]+"_SELECTED")){
   if(selected!=UNKNOWN)return UNKNOWN;
   selected=i;
  }
  return selected;
 }
 boolean menu(){
  for(String key:FILTERS)if(has(key))return true;
  return false;
 }
 boolean category(int cat){
  return cat>=0&&cat<FILTERS.length&&!menu()&&!has("U_ENTER_REALM")&&selectedCategory()==cat;
 }
 Point filter() throws OrtException {
  if(menu()||has("U_ENTER_REALM"))return null;
  int selected=selectedCategory();
  if(selected!=UNKNOWN)return find(filterKey(selected)+"_SELECTED");
  return read(21,628,88,49).equals("全部")?new Point(62,650):null;
 }
 String friendName() throws OrtException {
  String title=read(479,11,315,49);
  return title.endsWith("的结界")?title.substring(0,title.length()-3):"";
 }

 // Only our nursery has a 寄养记录 plaque here. A guest's rightmost
 // occupied slot can look exactly like our own timer in another realm.
 boolean ownNursery() throws OrtException {
  return has("RS_RECORDS_SHIKI")&&has("UI_BACK_BLUE")&&!has("U_ENTER_REALM")&&
    read(617,28,36,29).equals("寄")&&read(617,53,36,29).equals("养")&&
    read(617,77,36,29).equals("记")&&read(617,99,36,29).equals("录");
 }

 private static final Pattern PAGE=Pattern.compile("(0|[1-9][0-9]{0,4})/([1-9][0-9]{0,4})");
 private final List<Point> columns=new ArrayList<>(7);
 private String page;
 private boolean checkedPage;
 private boolean initial,aligned,noCounter;

 // A list can return to 0/69 and still be displaced by part of a column.
 // Locate the actual XP bars and filled hooks. Exclude the two overlapping
 // edges while scrolled, and never reinterpret a fixed choice on another page.
 private void roster()throws OrtException{
  if(checkedPage)return;
  checkedPage=true;noCounter=false;
  String count=read(1051,675,89,32),other=read(1050,679,92,26);
  if(other.isEmpty())other=read(1048,676,98,32);
  // Both home and guest rosters can lose a short second reading (0/56).
  // A conflicting count is never replaced by a third crop.
  if(other.isEmpty()&&PAGE.matcher(count).matches()&&(guestSlotOpen()||ownNursery()))
   other=read(1056,677,82,29);
  noCounter=count.isEmpty()&&other.isEmpty();
  if(noCounter){
   // Some rosters have no counter. An aligned visible card can still be
   // considered in automatic mode, but there is no evidence for a swipe.
   initial=false;aligned=true;
  }else{
   Matcher m=PAGE.matcher(count);
   if(!count.equals(other)||!m.matches()||Integer.parseInt(m.group(1))>Integer.parseInt(m.group(2)))return;
   initial=m.group(1).equals("0");
   aligned=initial||m.group(1).equals(m.group(2));
  }
  byte[] row=new byte[1280*3];
  for(int y:new int[]{489,500}){
   frame.get(y+144,0,row);
   for(int x=155;x<=974;x++){
    int k=3*(x+1);
    int g=row[k+1]&255;
    if(g<120||g-(row[k]&255)<75)continue;
    double[] bar=mean(x+1,y+141,3,8);
    if(bar[1]<120||bar[1]-bar[0]<75||hooks(x+15,y+169)<2)continue;
    int nearest=160+Math.round((x-160)/135f)*135;
    if(Math.abs(nearest-x)>4)aligned=false;
    columns.add(new Point(x,y));
    x+=104;
   }
   if(!columns.isEmpty())break;
  }
  if(columns.isEmpty()||noCounter)return;
  StringBuilder result=new StringBuilder(count);
  for(Point p:columns)result.append('/').append(p.x).append(',').append(p.y);
  page=result.toString();
 }
 String rosterId(int cat)throws OrtException{
  if(!category(cat))return null;
  roster();
  return page==null?null:cat+"/"+page;
 }
 private static final Pattern LEVEL=Pattern.compile("[1-9]|[1-3][0-9]");
 // Cards start at one of two heights. Never substitute another position when
 // the user explicitly selected a column.
 Point candidate(int cat,int position) throws OrtException {
  candidatePoint=null;candidateProof=null;
  if(!category(cat)||position<0||position>7||has("U_CONFIRM_SMALL")||
    has("U_CIRCLE_ALTERNATE")||has("U_CONFIRM_ALTERNATE"))return null;
  boolean visiting=guestSlotOpen();
  if(visiting?friendName().isEmpty():!ownNursery())return null;
  roster();
  if(page==null&&(!noCounter||!aligned)||position!=0&&(!initial||!aligned))return null;
  // Only automatic fostering ranks this page. Keep the first eligible
  // card for training and the exact column for a manual selection.
  boolean rank=visiting&&position==0;
  int bestLevel=Integer.MAX_VALUE;
  for(Point p:columns){
   int col=Math.round((p.x-160)/135f);
   if(position!=0&&position!=col+1)continue;
   if(!aligned&&(p.x<200||p.x>952))continue;
   int x=aligned?160+135*col:p.x,y=p.y;
   double[] bar=mean(x+1,y+141,3,8);
   if(bar[1]<120||bar[1]-bar[0]<75||one("RS_LEVEL_MAX",new Rect(x-4,482,115,201))!=null)continue;
   int level=levelAt(x,y);
   if(level<1||level>=bestLevel||busy(x,y))continue;
   String id=identity(cat,x,y,y+169,level);
   if(id==null)continue;
   candidatePoint=new Point(x+53,y+86);candidateProof=id;
   if(!rank||level==1)break;
   bestLevel=level;
  }
  return candidatePoint;
 }
 Point nCandidate() throws OrtException {return candidate(0,0);}
 private Point candidatePoint;
 private String candidateProof;
 String candidateId(Point p){
  return p!=null&&p.equals(candidatePoint)?candidateProof:null;
 }
 // Removing a max-level occupant can shift the roster vertically by 11 px.
 // At the same scale only tolerate sparse rounding at quantisation boundaries.
 static boolean sameCandidate(int cat,String before,String after){
  if(!sameCard(cat,before,after))return false;
  int changed=0;
  for(int i=3;i<before.length();i++){
   int d=Math.abs(before.charAt(i)-after.charAt(i));
   if(d>1||d!=0&&++changed>TILE_BYTES/6)return false;
  }
  return true;
 }

 // The cyan 育 badge has a bright centre. The blue daruma's artwork can
 // also contain cyan pixels. The 寄 and 补 badges have separate positions.
 private boolean busy(int x,int y)throws OrtException{
  Mat area=frame.submat(y+78,y+129,x+64,x+110),mask=new Mat();
  try{
   Core.inRange(area,new Scalar(0,158,178),new Scalar(135,255,255),mask);
   int cyan=Core.countNonZero(mask);
   double[] c=mean(x+78,y+102,17,12);
   return cyan>440||cyan>220&&c[1]-c[0]>38&&c[2]-c[0]>50||
     unavailable(read(x+76,y+105,31,36),"寄")||unavailable(read(x+1,y+56,30,28),"补");
  }finally{mask.release();area.release();}
 }
 // Veto explicit text in the status badges. A graphical padlock needs its own calibration.
 private static boolean unavailable(String text,String badge){
  return badge.equals(text)||"锁".equals(text)||"锁定".equals(text)||"已锁定".equals(text);
 }
 // The filled hooks appear in blue, orange or pink. Only count a contiguous run.
 private int hooks(int x,int y){
  int n=0;
  for(int i=0;i<6;i++){
   double[] c=mean(x+15*i-2,y-2,5,5);
   if(c[2]>110&&c[2]-c[0]>43&&c[1]-c[0]>25||
      c[0]>145&&c[0]-c[1]>60&&(c[2]-c[1]>18||c[1]-c[2]>28))n++;
   else break;
  }
  return n;
 }
 private static final int TILE_BYTES=6*5*3;
 private int levelAt(int x,int y)throws OrtException{
  String raw=read(x,y+2,24,20),second=read(x,y+1,23,19);
  // Thin digits can disappear into the gold diamond. Retry empty crops
  // only. Two conflicting readings are always a veto.
  if(raw.isEmpty())raw=read(x+3,y+3,18,18);
  // In an occupied upper slot the thin "1" can disappear in the usual
  // crops. Only retry that digit for placement verification, never selection.
  if(y==242&&raw.isEmpty()&&second.isEmpty()){
   String wide=read(x,y+4,24,16);
   if(!wide.isEmpty()&&!"1".equals(wide))return UNKNOWN;
   return "1".equals(read(x+2,y+1,20,20))&&"1".equals(read(x+4,y+2,16,20))?1:UNKNOWN;
  }
  if(second.isEmpty())second=raw.length()==1?read(x+4,y+2,16,20):read(x,y+4,24,16);
  return LEVEL.matcher(raw).matches()&&raw.equals(second)?Integer.parseInt(raw):UNKNOWN;
 }
 private String identity(int cat,int x,int y,int starY)throws OrtException{
  return identity(cat,x,y,starY,levelAt(x,y));
 }
 private String identity(int cat,int x,int y,int starY,int level){
  int stars=hooks(x+15,starY);
  if(stars<2||level<1||level>=10+5*stars)return null;
  // Retain only an in-memory colour signature of the interior artwork, away
  // from the moving frame, overlays, level diamond and progress bar.
  Mat cut=frame.submat(new Rect(x+13,y+26,78,55)),tile=new Mat();
  try{
   Imgproc.resize(cut,tile,new Size(6,5),0,0,Imgproc.INTER_AREA);
   byte[] channels=new byte[TILE_BYTES];tile.get(0,0,channels);
   StringBuilder id=new StringBuilder(TILE_BYTES+3);
   id.append((char)('0'+cat)).append((char)('A'+level)).append((char)('0'+stars));
   int min=765,max=0;
   for(int i=0;i<TILE_BYTES;i+=3){
    int value=0;
    for(int k=i;k<i+3;k++){
     int channel=channels[k]&255;
     value+=channel;
     id.append((char)('A'+((channel+4)/8)));
    }
    min=Math.min(value,min);max=Math.max(value,max);
   }
   return max-min<100?null:id.toString();
  }finally{tile.release();cut.release();}
 }
 private static boolean sameCard(int cat,String before,String after){
  if(before==null||after==null||before.length()!=TILE_BYTES+3||after.length()!=before.length()||
    before.charAt(0)!='0'+cat||!before.regionMatches(0,after,0,3))return false;
  int delta=0,large=0;
  for(int i=3;i<after.length();i++){
   int d=Math.abs(before.charAt(i)-after.charAt(i));
   delta+=d;
   if(d>4)large++;
  }
  return delta<=TILE_BYTES*2&&large<=TILE_BYTES/10;
 }

 // A common badge template is searched independently in the six level
 // diamonds. The whole upper row is read before exposing any slot target.
 private final Point[] maxPoints=new Point[6];
 private int empty,full;
 private boolean checkedSlots;
 private static final int[] UPPER_X={58,271,485,699,912,1126};
 private void slots() throws OrtException {
  if(checkedSlots)return;
  checkedSlots=true;empty=full=UNKNOWN;Arrays.fill(maxPoints,null);
  if(!ownNursery()||menu()||guestSlotOpen()||has("U_CONFIRM_SMALL")||
     has("UI_CONFIRM")||has("UI_CONFIRM_SAMLL")||has("U_CIRCLE_ALTERNATE")||has("U_CONFIRM_ALTERNATE"))return;
  int emptyBits=0,fullBits=0;
  for(int i=0;i<6;i++){
   int x=UPPER_X[i];
   boolean vacant=has("RS_EMPTY_"+(i+1));
   Hit badge=one("RS_LEVEL_MAX",new Rect(x-9,238,48,39));
   if(badge!=null){
    double[] rgb=mean(badge.x-9,badge.y-9,18,18);
    if(vacant||rgb[0]<86||rgb[0]-rgb[2]<55)return;
    // Subpixel shifts of the gold diamond vary by slot. A weaker match
    // needs a real occupied card and two full-level readings before removal.
    if(badge.score<.86&&(badge.score<.82||hooks(x+15,409)<2||
        !"满".equals(read(badge.x-10,badge.y-10,20,20))||
        !"满".equals(read(badge.x-13,badge.y-13,26,26))))return;
    maxPoints[i]=new Point(badge.x,badge.y);
    fullBits|=1<<i;
   }else if(vacant)emptyBits|=1<<i;
   else if(hooks(x+15,409)<2)return;
  }
  empty=emptyBits;full=fullBits;
 }
 int emptyMask() throws OrtException {slots();return empty;}
 int fullLevelMask() throws OrtException {slots();return full;}
 Point maxTarget(int index) throws OrtException {
  return index>=0&&index<6&&fullLevelMask()>0?maxPoints[index]:null;
 }
 boolean placed(int slot,int cat,String id) throws OrtException {
  if(slot<0||slot>=6||id==null||!category(cat)||emptyMask()<0||
     ((empty|full)&(1<<slot))!=0)return false;
  return sameCard(cat,id,identity(cat,UPPER_X[slot],242,409));
 }

 // Confirmation has a dedicated card panel. Verify the original category,
 // level, portrait and six-hour yield again before exposing its button.
 private Point fosterOffer(int kind,int amount,int cat,String candidateId) throws OrtException {
  Point ok=find("U_CONFIRM_SMALL");
  if(ok==null||Math.abs(ok.x-737)>4||Math.abs(ok.y-543)>4||!category(cat)||
    candidateId==null||one("RS_LEVEL_MAX",new Rect(580,204,48,48))!=null)return null;
  if(!read(505,139,268,44).matches("确认寄养所选式神[？?]")||
    !read(566,394,144,35).equals("6小时收益")||!read(497,521,90,44).equals("取消"))return null;
  if(!sameCard(cat,candidateId,identity(cat,585,213,379)))return null;
  Yield value=yieldAt(685,430,117,36,false);
  // Three-digit stamina offers can extend past the normal crop on Y700.
  // Only replace an empty read. Both wider crops must agree with the visit.
  if(value==null&&kind==1&&amount>=100&&read(685,430,117,36).isEmpty()){
   Yield wider=yieldAt(681,430,128,36,false);
   if(wider==null||wider.kind!=kind||wider.value!=amount)return null;
   value=yieldAt(684,428,129,40,false);
  }
  return value!=null&&value.kind==kind&&value.value==amount?ok:null;
 }
 // A card activation must be a single unambiguous question. Do not accept a
 // generic confirmation, an extra warning, or an uncalibrated layout.
 private static final Pattern ACTIVATE_PROMPT=Pattern.compile("(?:是否|确认|确定)激活(?:该|此)结界卡[？?]");
 Point confirm(boolean foster,int kind,int amount) throws OrtException {
  return confirm(foster,kind,amount,UNKNOWN,null);
 }
 Point confirm(boolean foster,int kind,int amount,int cat,String candidateId) throws OrtException {
  if(has("U_CIRCLE_ALTERNATE")||has("U_CONFIRM_ALTERNATE"))return null;
  if(foster)return fosterOffer(kind,amount,cat,candidateId);
  Point ok=find("UI_CONFIRM");
  String cancel="UI_CANCEL";
  if(ok==null){
   ok=find("UI_CONFIRM_SAMLL");
   cancel="UI_CANCEL_SAMLL";
  }
  if(ok==null||ok.x<690||ok.x>795||ok.y<400||ok.y>555)return null;
  Hit no=one(cancel,new Rect(385,ok.y-42,236,84));
  if(no==null||Math.abs(ok.y-no.y)>4||Math.abs(1280-ok.x-no.x)>12)return null;
  int y=ok.y-128;
  String prompt=read(494,y,292,45);
  if((prompt.isEmpty()||PRIVATE_SECOND.equals(prompt))&&"UI_CANCEL".equals(cancel)&&privateSlots(ok))return ok;
  if(!ACTIVATE_PROMPT.matcher(prompt).matches())return null;
  if(!read(494,y-45,292,45).isEmpty()||!read(494,y+45,292,45).isEmpty())return null;
  return ok;
 }
 // After activating, the game can ask to keep both slots private. Only
 // accept this exact two-line layout, without touching either slot toggle.
 private static final String PRIVATE_SECOND="位置二设为私有？";
 private boolean privateSlots(Point ok)throws OrtException{
  if(Math.abs(ok.x-754)>4||Math.abs(ok.y-440)>4||!has("A_CHECK_CARD")||has("A_INVITE"))return false;
  // Split the first line to stay inside the OCR model's maximum input width.
  if(!"是否将寄养位置".equals(read(432,287,203,32))||
     !"一设为私有，寄养".equals(read(637,287,211,32))||
     !PRIVATE_SECOND.equals(read(535,316,210,32)))return false;
  for(int x=432;x<=640;x+=208)
   if(!read(x,248,208,37).isEmpty()||!read(x,348,208,36).isEmpty())return false;
  return read(432,317,94,30).isEmpty()&&read(753,317,94,30).isEmpty();
 }
}
