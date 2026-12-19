package dev.y700.duallab;

import java.util.*;

/** Host JVM tests. No Android storage, saved accounts or actual roster images required. */
final class RunPlanTest {
 private static int checks;
 private static void check(boolean ok){
  checks++;
  if(!ok)throw new AssertionError("check "+checks);
 }
 private static void reject(Runnable fn){
  try{fn.run();}catch(IllegalArgumentException expected){checks++;return;}
  throw new AssertionError("unexpected acceptance after "+checks+" checks");
 }
 private static final String LEFT="阴阳师/1|🏮",RIGHT="分身:#2/🍁",FRIEND="挚友🦊/|#";
 private static String scope(Battle b){
  return RunPlan.scope(10,14,LEFT,RIGHT,b);
 }
 private static void roundTrip(Battle b){
  boolean both=b.kind==Battle.LOCAL;
  String[] names={b.uses(0)?"魂土／速刷,#1":"",b.uses(1)?"测试\n|/队🦊":""};
  boolean[] swaps={b.uses(0),b.uses(1)&&b.leader==1};
  RunPlan plan=new RunPlan("","  方案 •\n;|/:✨  ",b,999,both,both,true,names,swaps,scope(b));
  check(UUID.fromString(plan.id).toString().equals(plan.id));
  String data=plan.encode();
  check(!data.contains("\n")&&data.length()<=RunPlan.MAX_RECORD);
  names[0]="改名";swaps[0]=!swaps[0];
  check(plan.encode().equals(data));
  RunPlan loaded=RunPlan.decode(data);
  check(loaded.id.equals(plan.id)&&loaded.name.equals("方案 •\n;|/:✨"));
  check(loaded.scope.equals(plan.scope)&&loaded.battle.kind==b.kind&&loaded.battle.leader==b.leader);
  check(loaded.battle.level==b.level&&loaded.battle.friend.equals(b.friend));
  check(loaded.daily==both&&loaded.yard==both&&loaded.login&&loaded.rounds==999&&loaded.minutes==0);
  check(Arrays.equals(plan.roster,loaded.roster)&&Arrays.equals(plan.swap,loaded.swap));
  check(loaded.encode().equals(data));
  reject(()->RunPlan.decode(data+"="));
  reject(()->RunPlan.decode(data.substring(0,data.length()-1)));
  if(b.uses(0))check(!plan.scope.equals(RunPlan.scope(10,14,LEFT+"改",RIGHT,b)));
  else check(plan.scope.equals(RunPlan.scope(-1,14,null,RIGHT,b)));
  if(b.uses(1))check(!plan.scope.equals(RunPlan.scope(10,14,LEFT,RIGHT+"改",b)));
  else check(plan.scope.equals(RunPlan.scope(10,-1,LEFT,null,b)));
  check(RunPlan.scope(-1,-1,null,null,b).isEmpty());
 }
 private static void numberedRoundTrip(Battle b){
  int[] tabs={b.uses(0)?1:0,b.uses(1)?RunPlan.MAX_TAB:0};
  int[] teams={b.uses(0)?2:0,b.uses(1)?RunPlan.MAX_NUMBER:0};
  boolean[] swaps={b.leader==0,b.leader==1};
  RunPlan p=new RunPlan("pos","编号预设",b,5,false,false,true,new String[]{"",""},swaps,scope(b),tabs,teams);
  String encoded=p.encode();
  RunPlan q=RunPlan.decode(encoded);
  check(q.encode().equals(encoded)&&!q.requiresPosition()&&q.minutes==0);
  check(Arrays.equals(tabs,q.tab)&&Arrays.equals(teams,q.number)&&Arrays.equals(swaps,q.swap));
  check(q.numbered(0)==b.uses(0)&&q.numbered(1)==b.uses(1));
  tabs[0]=99;teams[1]=99;swaps[0]=!swaps[0];
  check(p.encode().equals(encoded));
  RunPlan copy=new RunPlan("","副本",q.battle,q.rounds,q.daily,q.yard,q.login,q.roster,q.swap,q.scope,q.tab,q.number);
  check(!copy.id.equals(q.id)&&Arrays.equals(copy.tab,q.tab)&&Arrays.equals(copy.number,q.number));
  q.number[b.leader]=1;
  check(!encoded.equals(q.encode())&&copy.number[b.leader]!=1);
 }
 private static void timed(Battle b){
  for(boolean numbered:new boolean[]{false,true}){
   int[] tabs=new int[2],teams=new int[2];boolean[] swaps=new boolean[2];
   if(numbered){tabs[b.leader]=2;teams[b.leader]=3;swaps[b.leader]=true;}
   boolean daily=b.kind==Battle.LOCAL;
   for(int minutes:new int[]{1,60,999}){
    RunPlan p=new RunPlan("limit","限时",b,88,daily,daily,true,new String[]{"",""},swaps,scope(b),tabs,teams,minutes);
    String encoded=p.encode();
    RunPlan q=RunPlan.decode(encoded);
    check(q.minutes==minutes&&q.rounds==88&&q.daily==daily&&q.yard==daily&&q.login);
    check(Arrays.equals(q.tab,tabs)&&Arrays.equals(q.number,teams)&&Arrays.equals(q.swap,swaps));
    check(q.encode().equals(encoded)&&q.scope.equals(scope(b))&&!q.requiresPosition());
    RunPlan copy=new RunPlan("","副本",q.battle,q.rounds,q.daily,q.yard,q.login,q.roster,q.swap,q.scope,q.tab,q.number,q.minutes);
    check(!copy.id.equals(q.id)&&RunPlan.decode(copy.encode()).minutes==minutes);
    RunPlan draft=q.withOptions(3,0,false);
    check(draft.id.equals(q.id)&&draft.rounds==3&&draft.minutes==0&&!draft.login);
    check(draft.withOptions(88,minutes,true).encode().equals(encoded)&&q.encode().equals(encoded));
    check(draft.tab!=q.tab&&draft.number!=q.number&&draft.swap!=q.swap&&draft.roster!=q.roster);
    reject(()->q.withOptions(0,1,true));reject(()->q.withOptions(1,1000,false));
   }
  }
 }
 private static void minutes(){
  for(String blank:new String[]{""," ","\t\n","　","\u00a0"," 0 "})check(RunPlan.parseMinutes(blank)==0);
  for(int n=0;n<=999;n++)check(RunPlan.parseMinutes("　"+n+"\t")==n);
  for(String bad:new String[]{null,"-1","-0","+1","00","01","1 0","10.0","1e2","0x10","30分","1000","4294967297","\0","9\0"})
   reject(()->RunPlan.parseMinutes(bad));
  Battle b=new Battle(0,Battle.LOCAL,11,"");
  for(int bad:new int[]{-1,1000,Integer.MIN_VALUE,Integer.MAX_VALUE})
   reject(()->new RunPlan("p","x",b,1,false,false,false,new String[]{"",""},new boolean[2],scope(b),new int[2],new int[2],bad));
  reject(()->new RunPlan("p","x",b,1,false,false,false,new String[]{"旧名",""},new boolean[2],scope(b),new int[2],new int[2],1));

  // Frozen RPL2 and independently checksummed RPL3 records with matching positions.
  String old="UlBMMgADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwQBAwYC0eKLhw";
  RunPlan previous=RunPlan.decode(old);
  check(previous.minutes==0&&previous.encode().equals(old)&&previous.number[0]==3&&previous.tab[1]==6);
  String prefix="UlBMMwADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwQ";
  check(RunPlan.decode(prefix+"BAwYCAAESXp_N").minutes==1);
  check(RunPlan.decode(prefix+"BAwYCA-dwGotD").minutes==999);
  RunPlan unchanged=RunPlan.decode(prefix+"AAAAAABmrISVc");
  check(unchanged.minutes==25&&!unchanged.numbered(0)&&!unchanged.numbered(1));
  // CRC is correct. Zero must still use an old format, and 1000/65535 are out of range.
  for(String tail:new String[]{"BAwYCAABlWa9b","BAwYCA-jgpZbS","BAwYC___bf72k"})
   reject(()->RunPlan.decode(prefix+tail));
  reject(()->RunPlan.decode(prefix+"BAwYCAAISXp_N")); // altered limit, stale checksum
 }
 private static void loginCompatibility(){
  // Frozen RPL1, RPL2 and RPL3 fixtures from before yard entry became automatic.
  for(String encoded:new String[]{"UlBMMQADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwAAAAAAHve5og",
       "UlBMMgADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwABAwYCJGItRw",
       "UlBMMwADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwABAwYCAAHmEbve"}){
   RunPlan old=RunPlan.decode(encoded);
   check(!old.login&&old.battle.level==11&&old.encode().equals(encoded));
   RunPlan current=old.withOptions(old.rounds,old.minutes,true);
   check(current.login&&current.scope.equals(old.scope)&&old.encode().equals(encoded));
   check(current.withOptions(old.rounds,old.minutes,false).encode().equals(encoded));
  }
 }
 private static void targetScopes(){
  Battle fire=new Battle(0,Battle.LOCAL,39,"");
  Battle wind=new Battle(0,Battle.LOCAL,49,"");
  Battle snake=new Battle(0,Battle.LOCAL,10,"");
  String[] none={"",""};boolean[] keep={false,false};
  // Same numeric floor must not reuse the other dungeon or element's bindings.
  for(Battle other:new Battle[]{snake,wind,new Battle(0,Battle.LOCAL,38,"")})
   reject(()->new RunPlan("x","火十",fire,1,true,true,true,none,keep,scope(other)));
  for(Battle other:new Battle[]{new Battle(1,Battle.SOLO,20,""),new Battle(1,Battle.SOLO,39,""),
                               new Battle(1,Battle.FRIEND,69,FRIEND),new Battle(0,Battle.BOTH,11,"")})
   reject(()->new RunPlan("x","双号",other,1,true,true,true,none,keep,scope(other)));
  Battle pair=new Battle(0,Battle.BOTH,39,"");
  RunPlan split=new RunPlan("split","双号各自单刷",pair,5,false,false,true,none,new boolean[]{true,false},
      scope(pair),new int[]{3,6},new int[]{7,6},12);
  RunPlan saved=RunPlan.decode(split.encode());
  check(saved.battle.kind==Battle.BOTH&&saved.battle.mask==3&&!saved.daily&&saved.minutes==12&&saved.rounds==5);
  check(saved.tab[0]==3&&saved.number[0]==7&&saved.swap[0]);
  check(saved.tab[1]==6&&saved.number[1]==6&&!saved.swap[1]);
  check(!scope(fire).equals(scope(pair))&&RunPlan.scope(10,-1,LEFT,null,pair).isEmpty());
  reject(()->new RunPlan("x","双号",pair,1,false,false,true,none,keep,scope(fire)));
 }
 private static void dailyOnly(){
  Battle battle=new Battle(0,Battle.LOCAL,11,"");
  for(int mask:new int[]{1,3}){
   String key=RunPlan.dailyScope(10,14,LEFT,RIGHT,mask);
   check(!key.isEmpty()&&!key.equals(scope(battle)));
   check(!key.equals(RunPlan.dailyScope(10,14,LEFT+"改",RIGHT,mask)));
   check(key.equals(RunPlan.dailyScope(10,-1,LEFT,null,mask))==(mask==1));
   check(key.equals(RunPlan.dailyScope(10,14,LEFT,RIGHT+"改",mask))==(mask==1));
   RunPlan p=RunPlan.dailyOnly(null,"  只做日常 🏮  ",mask,key);
   String encoded=p.encode();
   RunPlan q=RunPlan.decode(encoded);
   check(q.dailyOnly()&&q.battle==null&&q.daily&&q.yard&&q.login&&q.dailyMask()==mask);
   check(q.rounds==0&&q.minutes==0&&q.scope.equals(key)&&q.id.equals(p.id)&&q.name.equals("只做日常 🏮"));
   check(!q.requiresPosition()&&Arrays.equals(q.swap,new boolean[2]));
   check(Arrays.equals(q.tab,new int[2])&&Arrays.equals(q.number,new int[2]));
   check(q.encode().equals(encoded)&&q.withOptions(0,0,true).encode().equals(encoded));
   reject(()->q.withOptions(1,0,true));reject(()->q.withOptions(0,1,true));reject(()->q.withOptions(0,0,false));
   reject(()->RunPlan.dailyOnly("p","日常",4-mask,key));
   reject(()->RunPlan.dailyOnly("p"," ",mask,key));
   reject(()->RunPlan.dailyOnly("bad/id","日常",mask,key));
   reject(()->new RunPlan("p","日常",null,0,true,true,true,q.roster,q.swap,key));
   reject(()->new RunPlan("p","日常",battle,1,true,true,true,q.roster,q.swap,key));
   reject(()->RunPlan.decode(encoded+"="));
   reject(()->RunPlan.decode(encoded.substring(0,encoded.length()-3)));
   q.swap[1]=true;reject(q::encode);
  }
  String pair=RunPlan.dailyScope(10,14,LEFT,RIGHT,3);
  for(int bad:new int[]{-1,0,2,4,7,257}){
   check(RunPlan.dailyScope(10,14,LEFT,RIGHT,bad).isEmpty());
   reject(()->RunPlan.dailyOnly("p","日常",bad,pair));
  }
  check(RunPlan.dailyScope(10,10,LEFT,RIGHT,3).isEmpty());
  check(RunPlan.dailyScope(-1,14,LEFT,RIGHT,1).isEmpty());
  for(String bad:new String[]{null,"",pair+"/",pair.replace("/10/","/010/"),scope(battle)})
   reject(()->RunPlan.dailyOnly("p","日常",3,bad));
  // Independently checksummed RPL4 fixtures. The scope contains only the owner.
  String prefix="UlBMNAADbmV3AAR0ZXN0AAtkMS8xLzAvLy0xLw";
  check(RunPlan.decode(prefix+"Hk_ZmL").dailyMask()==1);
  // Invalid masks, missing second account, trailing bytes and a stale checksum.
  for(String tail:new String[]{"CT-qkd","J99Mgx","MK8_in","EAqIxIvA","Hk_ZmM"})
   reject(()->RunPlan.decode(prefix+tail));
 }
 private static void positions(){
  check(Arrays.equals(RunPlan.parsePosition("3，7"),new int[]{3,7}));
  check(Arrays.equals(RunPlan.parsePosition("６，７"),new int[]{6,7}));
  reject(()->RunPlan.parsePosition("3，10"));
  for(String text:new String[]{"1，1","1,1"," 1 , 1 ","１　，１"})
   check(Arrays.equals(RunPlan.parsePosition(text),new int[]{1,1}));
  for(int tab=1;tab<=RunPlan.MAX_TAB;tab++)for(int team=1;team<=RunPlan.MAX_NUMBER;team++)
   check(Arrays.equals(RunPlan.parsePosition(tab+","+team),new int[]{tab,team}));
  for(String bad:new String[]{null,"",",","1","11","1，","，1","0,0","-1,1","+1,1","1,1,","1，2,3","1,01",
       "1.1","1/1","魂土","1,队员","1,9999999999999999",(RunPlan.MAX_TAB+1)+",1","1,"+(RunPlan.MAX_NUMBER+1)})
   reject(()->RunPlan.parsePosition(bad));
  Battle b=new Battle(0,Battle.LOCAL,11,""),solo=new Battle(0,Battle.SOLO,11,"");
  String[] blank={"",""};boolean[] wear={true,false};
  int[] first={1,0},both={1,1},none={0,0};
  RunPlan mixed=new RunPlan("x","双号",b,1,false,false,false,blank,wear,scope(b),first,first);
  check(mixed.numbered(0)&&!mixed.numbered(1)&&!mixed.requiresPosition());
  reject(()->new RunPlan("x","x",b,1,false,false,false,blank,wear,scope(b),first,none));
  reject(()->new RunPlan("x","x",b,1,false,false,false,blank,wear,scope(b),none,first));
  reject(()->new RunPlan("x","x",b,1,false,false,false,blank,wear,scope(b),null,first));
  reject(()->new RunPlan("x","x",b,1,false,false,false,blank,wear,scope(b),first,new int[1]));
  reject(()->new RunPlan("x","x",b,1,false,false,false,blank,wear,scope(b),first,new int[]{RunPlan.MAX_NUMBER+1,0}));
  reject(()->new RunPlan("x","x",solo,1,false,false,false,blank,wear,scope(solo),both,both));
  reject(()->new RunPlan("x","x",b,1,false,false,false,new String[]{"1，1",""},wear,scope(b),first,first));
  reject(()->new RunPlan("x","x",b,1,false,false,false,new String[]{"","11"},wear,scope(b),first,first));
  // Frozen RPL1 examples. A legacy alias that resembles a number is never a selection.
  for(String encoded:new String[]{"UlBMMQADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAxwABTHvvIwxAAIxMTAvyKc",
                               "UlBMMQADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAxwAAzEsMQAG6a2C5ZyfTODLOQ"}){
   RunPlan old=RunPlan.decode(encoded);
   check(old.minutes==0&&old.requiresPosition()&&!old.numbered(0)&&!old.numbered(1)&&old.encode().equals(encoded));
  }
  RunPlan unchanged=RunPlan.decode("UlBMMQADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwQAAAAA63cfYg");
  check(!unchanged.requiresPosition()&&!unchanged.numbered(0)&&!unchanged.numbered(1));
 }
 public static void main(String[] args){
  positions();minutes();loginCompatibility();targetScopes();dailyOnly();
  Set<String> scopes=new HashSet<>();
  for(int mode=0;mode<=Battle.BOTH;mode++)for(int lead=0;lead<2;lead++)for(int level=10;level<=77;level++){
   if(!Battle.validLevel(level)||mode==Battle.BOTH&&lead!=0)continue;
   if(Battle.dungeon(level)==Battle.SPIRIT&&mode!=Battle.SOLO&&mode!=Battle.BOTH)continue;
   Battle b=new Battle(lead,mode,level,FRIEND);
   roundTrip(b);numberedRoundTrip(b);timed(b);check(scopes.add(scope(b)));
  }
  check(scopes.size()==344);
  Battle local=new Battle(0,Battle.LOCAL,11,""),solo=new Battle(0,Battle.SOLO,11,"");
  String scope=scope(local);
  String[] none={"",""};boolean[] no={false,false};
  check(RunPlan.scope(1,1,LEFT,RIGHT,local).isEmpty());
  check(!scope.equals(RunPlan.scope(10,15,LEFT,RIGHT,local)));
  check(!RunPlan.scope(10,14,"a/b","c",local).equals(RunPlan.scope(10,14,"a","b/c",local)));
  check(!scope(new Battle(0,Battle.FRIEND,11,"甲")).equals(scope(new Battle(0,Battle.FRIEND,11,"乙"))));
  check(!RunPlan.scope(0,1,"","",local).isEmpty());
  RunPlan legacy=new RunPlan("old-daily","旧日常",local,1,true,false,true,none,no,scope);
  RunPlan restored=RunPlan.decode(legacy.encode());
  check(restored.daily&&!restored.yard&&restored.encode().equals(legacy.encode()));
  RunPlan p=new RunPlan(null,"测试",local,1,false,false,false,none,no,scope);
  RunPlan copy=RunPlan.decode(p.encode());
  check(!copy.daily&&!copy.yard&&!copy.login&&copy.rounds==1);
  reject(()->new RunPlan(""," ",local,1,false,false,false,none,no,scope));
  reject(()->new RunPlan("","测试",local,0,false,false,false,none,no,scope));
  reject(()->new RunPlan("","测试",local,1000,false,false,false,none,no,scope));
  reject(()->new RunPlan("","测试",local,1,false,true,false,none,no,scope));
  check(legacy.dailyMask()==3&&p.dailyMask()==0);
  for(int level:new int[]{11,20,39}){
   Battle owner=new Battle(0,Battle.SOLO,level,"");
   RunPlan daily=new RunPlan("","本体",owner,1,true,true,true,none,no,scope(owner));
   check(RunPlan.decode(daily.encode()).dailyMask()==1);
   check(scope(owner).equals(RunPlan.scope(10,-1,LEFT,null,owner)));
  }
  reject(()->new RunPlan("","测试",solo,1,false,false,false,new String[]{"","无关"},no,scope(solo)));
  reject(()->new RunPlan("","测试",local,1,false,false,false,none,new boolean[]{true,false},scope));
  reject(()->new RunPlan("","测试",local,1,false,false,false,new String[]{"一"},no,scope));
  reject(()->new RunPlan("","测试",local,1,false,false,false,null,no,scope));
  reject(()->new RunPlan("","测试",local,1,false,false,false,none,null,scope));
  reject(()->new RunPlan("","测试",local,1,false,false,false,none,no,scope(solo)));
  reject(()->new RunPlan("","测试",local,1,false,false,false,none,no,scope+"/"));
  reject(()->new RunPlan("","测试",local,1,false,false,false,none,no,null));
  reject(()->new RunPlan("","测试",null,1,false,false,false,none,no,scope));
  reject(()->new RunPlan("bad/id","测试",local,1,false,false,false,none,no,scope));
  reject(()->RunPlan.decode(null));
  reject(()->RunPlan.decode("%%%"));
  reject(()->RunPlan.decode(String.join("",Collections.nCopies(RunPlan.MAX_RECORD+1,"x"))));
  String encoded=p.encode();
  for(int i=0;i<encoded.length();i++){
   String broken=encoded.substring(0,i)+(encoded.charAt(i)=='A'?"B":"A")+encoded.substring(i+1);
   reject(()->RunPlan.decode(broken));
  }
  System.out.println("RunPlan: "+checks+" checks passed across "+scopes.size()+" scopes");
 }
}
