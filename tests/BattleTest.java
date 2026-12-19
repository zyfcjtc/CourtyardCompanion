package dev.y700.duallab;
class BattleTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static void reject(Runnable op){
  try{op.run();throw new AssertionError("invalid battle accepted");}
  catch(IllegalArgumentException expected){}
 }
 // Freeze the old editor defaults independently of the metadata being tested.
 static void specs(){
  String[][] choices={
   {"魂十 · 10 层","魂土 · 11 层 · 悲鸣","神罚 · 12 层","虚无 · 13 层"},
   {"暗神龙","暗白藏主","暗黑豹","暗孔雀"},{"火麒麟","风麒麟","水麒麟","雷麒麟"}
  };
  String[] labels={"层数","目标","麒麟"},names={"八岐大蛇","御灵","觉醒材料"};
  String[] keys={"TEN","ELEVEN","TWELVE","THIRTEEN"};
  int[] defaults={11,20,39},floors={0,3,10};
  check(java.util.Arrays.equals(Battle.DUNGEONS,names));
  for(int d=0;d<names.length;d++){
   Battle.DungeonSpec spec=Battle.spec(d);
   check(spec.id==d&&spec.name.equals(names[d])&&spec.targetLabel.equals(labels[d]));
   check(spec.supportsTeam==(d!=1)&&spec.targetCount()==4);
   check(Battle.code(d,spec.defaultTarget,spec.defaultFloor)==defaults[d]);
   check(java.util.Arrays.equals(spec.choices(),choices[d]));
   String[] compact=d==Battle.OROCHI?new String[]{"魂十 10层","魂土 11层","神罚 12层","虚无 13层"}:choices[d];
   check(java.util.Arrays.equals(spec.choices(false),compact));
   check(spec.floorCount==floors[d]&&spec.floors().length==floors[d]);
   for(int i=0;i<spec.floorCount;i++)check(spec.floors()[i].equals((i+1)+" 层"));
   check(spec.mapKey.equals(d==0?"SOUL_MAP":"SC_MAP"+d));
   check(spec.menuKey.equals(d==0?"OROCHI":"SC_MENU"+d));
   check(spec.fireKey.equals(d==0?"OROCHI_FIRE":"SC_FIRE"+d));
   check(spec.headerKey.equals(d==0?"BATTLE_LIST":"SC_HEADER"+d));
   reject(()->spec.entryKey(-1));reject(()->spec.entryKey(4));
   for(int i=0;i<spec.targetCount();i++){
    check(spec.entryKey(i).equals(d==0?keys[i]:"SC_BOSS"+d+i));
    for(int n=1;n<=Math.max(1,spec.floorCount);n++)
     check(Battle.entryKey(Battle.code(d,i,n)).equals(spec.entryKey(i)));
   }
  }
  for(int n:new int[]{Integer.MIN_VALUE,-1,0,1,10,Integer.MAX_VALUE})
   check(Battle.code(Battle.OROCHI,1,n)==11);
  reject(()->Battle.entryKey(24));reject(()->Battle.spec(-1));reject(()->Battle.spec(3));
  String[] materials={"业火轮","风转符","水灵鲤","天雷鼓"};
  for(int code=30;code<70;code++){
   String title="觉醒"+materials[(code-30)/10]+"壹贰叁肆伍陆柒捌玖拾".charAt(code%10)+"层";
   for(int candidate=0;candidate<256;candidate++)
    check(Battle.matchesTeamTitle(candidate,title)==(candidate==code));
  }
 }
 static void targets(){
  int valid=0;
  for(int n=0;n<256;n++){
   final int code=n;
   boolean known=n>=10&&n<=13||n>=20&&n<=23||n>=30&&n<=77;
   check(Battle.validLevel(code)==known);
   if(!known){
    reject(()->Battle.dungeon(code));
    reject(()->Battle.shortTitle(code));
    reject(()->new Battle(0,Battle.SOLO,code,""));
    continue;
   }
   int dungeon=Battle.dungeon(n),index=Battle.target(n),floor=Battle.floor(n);
   check(Battle.code(dungeon,index,floor)==n);
   check(index>=0&&index<4);
   Battle independent=new Battle(0,Battle.BOTH,code,"guest");
   check(independent.mask==3&&independent.uses(0)&&independent.uses(1)&&!independent.autoTeam());
   check(independent.available(3)&&!independent.available(1)&&!independent.available(2));
   check(independent.friend.isEmpty()&&independent.title().contains("双号各自单刷"));
   reject(()->new Battle(1,Battle.BOTH,code,""));
   reject(()->new Battle(0,4,code,""));
   if(n<=13){
    check(dungeon==Battle.OROCHI&&floor==n&&index==n-10);
    check(Battle.LEVEL[index].startsWith(Battle.shortTitle(n)));
   }else if(n<=23||n>=70){
    int expected=n<=23?1:n<=73?2:3;
    check(dungeon==Battle.SPIRIT&&floor==expected&&index==n-(expected==1?20:expected==2?70:74));
    check((Battle.SPIRITS[index]+" · "+expected+" 层").equals(Battle.shortTitle(n)));
    check(Battle.code(Battle.SPIRIT,index,0)==20+index);
    reject(()->new Battle(0,Battle.LOCAL,code,""));
    reject(()->new Battle(1,Battle.FRIEND,code,"guest"));
   }else{
    check(dungeon==Battle.EVO&&floor==n%10+1&&index==(n-30)/10);
    check(Battle.shortTitle(n).equals(Battle.KIRINS[index]+" · "+floor+" 层"));
   }
   valid++;
  }
  check(valid==56);
  check(Battle.shortTitle(39).equals("火麒麟 · 10 层")&&Battle.shortTitle(69).equals("雷麒麟 · 10 层"));
  check(Battle.shortTitle(21).equals("暗白藏主 · 1 层"));
  check(Battle.shortTitle(70).equals("暗神龙 · 2 层")&&Battle.shortTitle(77).equals("暗孔雀 · 3 层"));
  reject(()->Battle.floor(-1));reject(()->Battle.target(Integer.MAX_VALUE));
  reject(()->Battle.code(-1,0,1));reject(()->Battle.code(3,0,1));
  for(int d:new int[]{Battle.OROCHI,Battle.SPIRIT,Battle.EVO}){
   reject(()->Battle.code(d,-1,1));reject(()->Battle.code(d,4,1));
   reject(()->Battle.code(d,Integer.MAX_VALUE,1));
  }
  for(int layer:new int[]{Integer.MIN_VALUE,-1,0,11,Integer.MAX_VALUE})
   reject(()->Battle.code(Battle.EVO,0,layer));
  for(int layer:new int[]{Integer.MIN_VALUE,-1,4,10,Integer.MAX_VALUE})
   reject(()->Battle.code(Battle.SPIRIT,0,layer));
  reject(()->new Battle(0,Battle.FRIEND,39,null));
 }
 static void testEvidence(){
  Battle.RoundEvidence e=new Battle.RoundEvidence();
  check(!e.settled()&&!e.treasureOnly());
  e.treasure();e.treasure();
  check(!e.settled()&&e.treasureOnly());
  e.victory();e.treasure();
  check(e.settled()&&!e.treasureOnly());
  e.reset();check(!e.settled()&&!e.treasureOnly());
  e.reward();check(e.settled());
  e.treasure();check(e.settled()&&!e.treasureOnly());
  e.reset();check(!e.settled()&&!e.treasureOnly());
 }
 static void testRepeatedRounds(Battle p){
  Battle.Gate g=new Battle.Gate(p);
  Battle.RoundEvidence leader=new Battle.RoundEvidence(),member=new Battle.RoundEvidence();
  int a=p.leader,b=1-a;
  for(int round=1;round<=999;round++){
   long t=round*10000L;
   leader.reset();member.reset();g.reset(t);
   // Old results, a pet popup and both accounts already back cannot settle this fight.
   g.observe(a,t-1,true,true);g.observe(b,t-1,true,true);
   leader.treasure();member.treasure();
   g.observe(a,t,true,leader.settled());g.observe(b,t,true,member.settled());
   check(!g.takeCompleted(t));
   if(round%2==0)leader.victory();else leader.reward();
   g.observe(a,t+1,false,leader.settled());check(!g.takeCompleted(t+1));
   g.observe(a,t+2,true,leader.settled());
   if(p.kind==Battle.LOCAL){
    check(!g.takeCompleted(t+2)); // Only a treasure on the other account.
    member.reward();
    g.observe(b,t+3,false,member.settled());check(!g.takeCompleted(t+3));
    g.observe(b,t+2000,true,member.settled());check(!g.takeCompleted(t+2000)); // Stale leader.
    g.observe(a,t+2001,true,leader.settled());
    check(g.takeCompleted(t+2001));
   }else check(g.takeCompleted(t+2));
   g.observe(a,t+2100,true,true);g.observe(b,t+2101,true,true);
   check(g.completed(t+2101)&&!g.takeCompleted(t+2101));
  }
 }
 public static void main(String[] args){
  specs();targets();testEvidence();
  // Soul 11 uses its independent template. OCR must never authorize that
  // route, other difficulties, plain boss names, or a partial reading.
  String[] labels={"御魂拾层","御魂悲鸣","御魂神罚","御魂虚无"};
  for(int floor=10;floor<=13;floor++){
   for(int index=0;index<labels.length;index++)
    check(Battle.matchesTeamTitle(floor,labels[index])==(index==floor-10&&floor!=11));
   for(String other:new String[]{null,"","御魂","御魂十层","神罚","虚无","御魂神罚层","御魂虚无大蛇","觉醒天雷鼓拾层"})
    check(!Battle.matchesTeamTitle(floor,other));
  }
  check(Battle.matchesTeamTitle(69,"觉醒天雷鼓拾层")&&!Battle.matchesTeamTitle(69,"御魂拾层"));
  check(Battle.matchesKirin(69,"觉醒天雷鼓拾层")&&Battle.matchesKirin(30,"觉醒业火轮壹层"));
  for(int code=10;code<78;code++){
   check(Battle.matchesKirin(code,"觉醒天雷鼓拾层")==(code==69));
   check(!Battle.matchesKirin(code,null)&&!Battle.matchesKirin(code,"天雷鼓拾层")&&!Battle.matchesKirin(code,"觉醒天雷鼓"));
  }
  Battle.Gate recent=new Battle.Gate(new Battle(0,0,11,""));
  recent.reset(100);recent.observe(0,101,true,false);
  check(recent.validUntil()==0);
  recent.observe(1,104,true,false);
  check(recent.validUntil()==1752&&recent.together(1751)&&!recent.together(1752));
  recent.observe(0,105,false,false);check(recent.validUntil()==0);
  int cases=0;
  for(int lead=0;lead<2;lead++)for(int kind=0;kind<3;kind++)for(int lv=10;lv<=77;lv++){
   if(!Battle.validLevel(lv)||Battle.dungeon(lv)==Battle.SPIRIT&&kind!=Battle.SOLO)continue;
   Battle p=new Battle(lead,kind,lv,"guest");Battle.Gate g=new Battle.Gate(p);
   check(p.orochi()==(lv<=13)&&p.autoTeam()==(kind==Battle.LOCAL));
   check(p.title().contains(Battle.shortTitle(lv))&&p.title().contains(Battle.SIDES[lead]));
   int other=1-lead;
   check(p.uses(lead)&&p.uses(other)==(kind==0));
   check(p.available(1<<lead)==(kind!=0)&&p.available(3));
   g.reset(100);g.observe(lead,99,true,true);check(!g.together(100));
   g.observe(lead,101,true,false);
   check(g.canStart(lead,102,true,false,lv)==(kind!=0));
   g.observe(other,103,true,false);
   check(g.canStart(lead,104,true,false,lv));
   check(!g.canStart(other,104,true,false,lv));
   check(!g.canStart(lead,104,true,true,lv));
   check(!g.canStart(lead,104,false,false,lv));
   check(!g.canStart(lead,104,true,false,lv+1));
   boolean separateProof=p.orochi()&&(kind==Battle.FRIEND||kind==Battle.LOCAL&&lv==11);
   check(g.canStart(lead,104,true,false,0)==separateProof);
   if(p.orochi())for(int seen=10;seen<=13;seen++)check(g.canStart(lead,104,true,false,seen)==(seen==lv));
   if(!p.orochi())check(!g.canStart(lead,104,true,false,Battle.floor(lv)));
   check(!g.canStart(lead,2100,true,false,lv));
   g.reset(3000);g.observe(lead,3001,false,true);g.observe(other,3002,true,false);
   check(!g.completed(3003));g.observe(lead,3004,true,false);check(g.completed(3004)==(kind!=0));
   g.observe(other,3005,true,true);check(g.completed(3006));
   g.reset(3007);check(!g.completed(3007));testRepeatedRounds(p);cases++;
  }
  try{new Battle(0,1,11," ");throw new AssertionError();}catch(IllegalArgumentException ok){}
  check(cases==288);
  System.out.println(cases+" gated battle plans (999 rounds each) and 56 independent dual-solo targets passed");
 }
}
