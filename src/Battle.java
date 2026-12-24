package dev.y700.duallab;

/** One immutable set of participants per run. No UI or Android dependencies. */
final class Battle {
 static final int SOUL11=11;
 static final int LOCAL=0, FRIEND=1, SOLO=2, BOTH=3;
 static final int OROCHI=0, SPIRIT=1, EVO=2;
 static final String[] SIDES={"本体","分身"};

 // A row represents a selectable boss or a fixed Orochi difficulty. Codes
 // are stored bytes, not array offsets. Spirit floor 1 predates floors 2–3.
 private static final class Target {
  final String name,key,room;
  final int[] codes;
  Target(String name,String key,String room,int... codes){
   this.name=name;this.key=key;this.room=room;this.codes=codes;
  }
 }
 static final class DungeonSpec {
  final String name,targetLabel,mapKey,menuKey,headerKey,fireKey;
  final int id,defaultTarget,defaultFloor,floorCount;
  final boolean supportsTeam;
  private final Target[] targets;
  private final String[] entries;
  private DungeonSpec(int id,String name,String label,boolean team,int target,int floor,Target... targets){
   this.id=id;this.name=name;targetLabel=label;supportsTeam=team;defaultTarget=target;defaultFloor=floor;
   this.targets=targets;
   boolean snake=id==OROCHI;
   floorCount=snake?0:targets[0].codes.length;
   entries=new String[targets.length];
   for(int i=0;i<targets.length;i++)entries[i]=snake?targets[i].key:"SC_BOSS"+id+i;
   mapKey=snake?"SOUL_MAP":"SC_MAP"+id;
   menuKey=snake?"OROCHI":"SC_MENU"+id;
   headerKey=snake?"BATTLE_LIST":"SC_HEADER"+id;
   fireKey=snake?"OROCHI_FIRE":"SC_FIRE"+id;
  }
  int targetCount(){return targets.length;}
  String entryKey(int target){
   if(target<0||target>=targets.length)throw new IllegalArgumentException("副本目标无效");
   return entries[target];
  }
  String[] choices(){return choices(true);}
  String[] choices(boolean full){
   String[] labels=new String[targets.length];
   for(int i=0;i<targets.length;i++){
    labels[i]=targets[i].name;
    if(floorCount==0){
     int code=targets[i].codes[0];
     labels[i]+=full?" · "+code+" 层"+(code==SOUL11?" · 悲鸣":""):" "+code+"层";
    }
   }
   return labels;
  }
  String[] floors(){
   String[] labels=new String[floorCount];
   for(int i=0;i<floorCount;i++)labels[i]=(i+1)+" 层";
   return labels;
  }
 }
 private static Target spirit(String name,int first,int second,int third){
  return new Target(name,null,null,first,second,third);
 }
 private static Target kirin(String name,String material,int first){
  int[] codes=new int[NUMERALS.length()];
  for(int i=0;i<codes.length;i++)codes[i]=first+i;
  return new Target(name,null,"觉醒"+material,codes);
 }
 private static final String NUMERALS="壹贰叁肆伍陆柒捌玖拾";
 private static final DungeonSpec[] SPECS={
  new DungeonSpec(OROCHI,"八岐大蛇","层数",true,1,0,
   new Target("魂十","TEN","御魂拾层",10),
   new Target("魂土","ELEVEN",null,SOUL11), // Glyph only. Never authorize this room by OCR.
   new Target("神罚","TWELVE","御魂神罚",12),
   new Target("虚无","THIRTEEN","御魂虚无",13)),
  new DungeonSpec(SPIRIT,"御灵","目标",false,0,1,
   spirit("暗神龙",20,70,74),spirit("暗白藏主",21,71,75),
   spirit("暗黑豹",22,72,76),spirit("暗孔雀",23,73,77)),
  new DungeonSpec(EVO,"觉醒材料","麒麟",true,0,10,
   kirin("火麒麟","业火轮",30),kirin("风麒麟","风转符",40),
   kirin("水麒麟","水灵鲤",50),kirin("雷麒麟","天雷鼓",60))
 };
 // Build the inverse lookup once. Screen recognition never scans the table
 // or concatenates room titles. The label arrays remain UI-only snapshots.
 private static final class Level {
  final int dungeon,target,floor;
  final String title,room;
  Level(int dungeon,int target,int index,Target row){
   this.dungeon=dungeon;this.target=target;
   floor=dungeon==OROCHI?row.codes[index]:index+1;
   title=dungeon==OROCHI?row.name:row.name+" · "+floor+" 层";
   room=dungeon==EVO?row.room+NUMERALS.charAt(index)+"层":row.room;
  }
 }
 private static final Level[] LEVELS=new Level[256];
 static final String[] DUNGEONS=new String[SPECS.length];
 static final String[] LEVEL=SPECS[OROCHI].choices(),SPIRITS=SPECS[SPIRIT].choices(),KIRINS=SPECS[EVO].choices();
 static {
  for(int d=0;d<SPECS.length;d++){
   DungeonSpec spec=SPECS[d];
   if(spec.id!=d)throw new IllegalStateException("副本顺序与存档不符");
   DUNGEONS[d]=spec.name;
   for(int t=0;t<spec.targetCount();t++){
    Target row=spec.targets[t];
    if(row.codes.length!=Math.max(1,spec.floorCount))throw new IllegalStateException("副本层数配置不一致");
    for(int i=0;i<row.codes.length;i++){
     int code=row.codes[i];
     if(code<=0||code>=LEVELS.length||LEVELS[code]!=null)throw new IllegalStateException("副本编号无效或重复");
     LEVELS[code]=new Level(d,t,i,row);
    }
   }
  }
 }
 static DungeonSpec spec(int dungeon){
  if(dungeon<0||dungeon>=SPECS.length)throw new IllegalArgumentException("副本目标无效");
  return SPECS[dungeon];
 }
 static boolean validLevel(int code){return code>=0&&code<LEVELS.length&&LEVELS[code]!=null;}
 private static Level lookup(int code){
  if(!validLevel(code))throw new IllegalArgumentException("副本目标无效");
  return LEVELS[code];
 }
 static int dungeon(int code){return lookup(code).dungeon;}
 static int target(int code){return lookup(code).target;}
 static int floor(int code){return lookup(code).floor;}
 static String shortTitle(int code){return lookup(code).title;}
 static String entryKey(int code){
  Level level=lookup(code);
  return SPECS[level.dungeon].entryKey(level.target);
 }
 static int code(int dungeon,int target,int floor){
  if(dungeon>=0&&dungeon<SPECS.length&&target>=0&&target<SPECS[dungeon].targetCount()){
   DungeonSpec spec=SPECS[dungeon];
   // The old editor ignored the floor field for Orochi; spirit 0 meant floor 1.
   if(dungeon==OROCHI||dungeon==SPIRIT&&floor==0)return spec.targets[target].codes[0];
   if(floor>=1&&floor<=spec.floorCount)return spec.targets[target].codes[floor-1];
  }
  throw new IllegalArgumentException("请选择副本目标和有效层数");
 }
 final int leader,kind,level,mask;
 final String friend;
 Battle(int lead,int mode,int layer,String name){
  if(lead<0||lead>1||mode<LOCAL||mode>BOTH||mode==BOTH&&lead!=0)throw new IllegalArgumentException("请选择副本和账号");
  DungeonSpec spec=SPECS[dungeon(layer)];
  if(!spec.supportsTeam&&mode!=SOLO&&mode!=BOTH)throw new IllegalArgumentException(spec.name+"仅支持单刷");
  leader=lead;kind=mode;level=layer;mask=kind==LOCAL||kind==BOTH?3:1<<leader;
  friend=kind==FRIEND&&name!=null?name.trim():"";
  if(kind==FRIEND&&friend.isEmpty())throw new IllegalArgumentException("请填好友游戏昵称，供邀请时核对");
 }
 boolean ownerSolo(){return kind==SOLO&&leader==0;}
 boolean supportsDaily(){return kind==LOCAL||ownerSolo();}
 boolean orochi(){return dungeon(level)==OROCHI;}
 boolean autoTeam(){return kind==LOCAL;}
 // Soul 11 has a dedicated glyph check. Other automatic rooms need
 // the complete target text when establishing a team.
 boolean readsRoomTitle(){return !orochi()||autoTeam()&&level!=Battle.SOUL11;}
 static boolean matchesTeamTitle(int code,String title){
  return title!=null&&validLevel(code)&&title.equals(LEVELS[code].room);
 }
 static boolean matchesKirin(int code,String title){
  return matchesTeamTitle(code,title)&&LEVELS[code].dungeon==EVO;
 }
 boolean uses(int i){return i>=0&&i<2&&(mask&(1<<i))!=0;}
 boolean available(int open){return (open&mask)==mask;}
 String title(){
  String target=SPECS[dungeon(level)].name+" · "+shortTitle(level)+"  ·  ";
  if(kind==BOTH)return target+"双号各自单刷";
  String role=kind==SOLO?"单刷":"带"+(kind==LOCAL?SIDES[1-leader]:"好友「"+friend+"」");
  return target+SIDES[leader]+role;
 }
 /** One account, one fight. The pet bonus can appear without a battle result. */
 static final class RoundEvidence {
  private boolean won,rewardSeen,bonus;
  void reset(){won=rewardSeen=bonus=false;}
  void victory(){won=true;}
  void reward(){rewardSeen=true;}
  void treasure(){bonus=true;}
  boolean settled(){return won||rewardSeen;}
  boolean treasureOnly(){return bonus&&!settled();}
 }
 static final class Gate {
  final Battle plan;
  private final long[] seen=new long[2];
  private int settled;
  private long enabled;
  private boolean counted;
  Gate(Battle p){plan=p;}
  void reset(long now){enabled=now;seen[0]=seen[1]=0;settled=0;counted=false;}
  void observe(int side,long t,boolean atStart,boolean hasResult){
   if(!plan.uses(side)||t<enabled)return;
   seen[side]=atStart?t:0;
   if(hasResult)settled|=1<<side;
  }
  boolean together(long now){
   for(int i=0;i<2;i++)if(plan.uses(i)&&(seen[i]<=0||seen[i]>now||now-seen[i]>1650))return false;
   return true;
  }
  boolean canStart(int side,long now,boolean enabledButton,boolean vacant,int detectedLevel){
   // Only manually verified friend rooms or a separate Soul 11 room
   // check may omit the target code. Never accept zero for OCR rooms.
   return challengeReady(side,now,enabledButton,vacant)
     &&(detectedLevel==plan.level||detectedLevel==0&&!plan.readsRoomTitle()&&(plan.kind==LOCAL||plan.kind==FRIEND));
  }
  boolean challengeReady(int side,long now,boolean enabledButton,boolean vacant){
   return side==plan.leader&&together(now)&&enabledButton&&!vacant;
  }
  long validUntil(){
   long expires=Long.MAX_VALUE;
   for(int i=0;i<2;i++)if(plan.uses(i)){
    if(seen[i]<=0)return 0;
    expires=Math.min(expires,seen[i]+1651);
   }
   return expires;
  }
  boolean completed(long now){return settled==plan.mask&&together(now);}
  boolean takeCompleted(long now){
   if(counted||!completed(now))return false;
   counted=true;return true;
  }
 }
}
