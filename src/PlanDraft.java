package dev.y700.duallab;

import java.util.HashMap;
import java.util.Map;

/** Unsaved editor data. Separate from the persisted plan and its one-use start authorization. */
final class PlanDraft {
 static final class Team {
  boolean numbered,swap,legacy;
  String position="";
 }
 // Only the in-memory equipment key ignores the editable friend nickname.
 private static String teamScope(Battle battle,String scope){
  if(scope.isEmpty())return "pending:"+battle.kind+":"+battle.leader+":"+battle.level;
  if(battle.kind!=Battle.FRIEND)return scope;
  String[] fields=scope.split("/",-1);
  if(fields.length!=9||!fields[0].equals("s1"))return scope;
  fields[4]=""; // RunPlan.scope: keep both account IDs and aliases.
  return String.join("/",fields);
 }
 static Team defaults(RunPlan original,Battle battle,int side,String scope,Team draft){
  if(draft!=null)return draft;
  Team team=new Team();
  if(original==null||original.dailyOnly()||original.battle.level!=battle.level)return team;
  team.legacy=!original.roster[side].isEmpty();
  boolean same=original.battle.kind==battle.kind&&original.battle.leader==battle.leader&&
      teamScope(original.battle,original.scope).equals(teamScope(battle,scope));
  boolean numbered=same&&original.numbered(side);
  team.numbered=numbered||team.legacy;
  if(numbered){
   team.position=original.tab[side]+"，"+original.number[side];
   team.swap=original.swap[side];
  }
  return team;
 }
 static final class Target {
  int target,floor,mode,leader,solo;
  String friend="";
  Target(Battle.DungeonSpec spec,boolean paired,RunPlan saved){
   target=spec.defaultTarget;floor=spec.defaultFloor;
   mode=paired&&spec.supportsTeam?Battle.LOCAL:Battle.SOLO;
   if(saved==null||saved.dailyOnly()||Battle.dungeon(saved.battle.level)!=spec.id)return;
   Battle b=saved.battle;
   target=Battle.target(b.level);
   if(spec.floorCount>0)floor=Battle.floor(b.level);
   mode=b.kind==Battle.BOTH?Battle.SOLO:b.kind;
   if(mode==Battle.SOLO)solo=b.kind==Battle.BOTH?2:b.leader;
   else leader=b.leader;
   friend=b.friend;
  }
 }
 final RunPlan original;
 final boolean quick,paired;
 private final String id;
 final Target[] targets=new Target[Battle.DUNGEONS.length];
 private final Map<String,Team> teams=new HashMap<>();
 private final Map<String,RealmOptions> realms=new HashMap<>();
 String name,rounds,minutes;
 boolean fight,visitedDaily,visitedBattle;
 int section,dailyMask,dailyAccounts;

 PlanDraft(RunPlan original,boolean copy,boolean quick,boolean paired){
  this.original=original;this.quick=quick;this.paired=paired;
  // Retrying after a rejected launch must update the same new or copied plan.
  id=original==null||copy?java.util.UUID.randomUUID().toString():original.id;
  fight=original==null||!original.dailyOnly();
  visitedDaily=!fight;visitedBattle=fight;
  dailyMask=original!=null&&original.dailyMask()==1||!paired?1:3;
  dailyAccounts=original==null?0:original.dailyMask();
  section=original==null||!fight?Battle.OROCHI:Battle.dungeon(original.battle.level);
  name=quick?"刷绘卷":original==null?"新建方案":copy?copyName(original.name):original.name;
  rounds=original==null||!fight?"1":String.valueOf(original.rounds);
  minutes=original==null||original.minutes==0?"":String.valueOf(original.minutes);
  for(int i=0;i<targets.length;i++)targets[i]=new Target(Battle.spec(i),paired,original);
 }
 private static String copyName(String name){
  String suffix="（复制）";
  int end=Math.min(name.length(),RunPlan.MAX_NAME-suffix.length());
  if(end>0&&Character.isHighSurrogate(name.charAt(end-1)))end--;
  return name.substring(0,end)+suffix;
 }
 Target target(){return targets[section];}
 void fight(boolean enabled){
  if(quick)return;
  if(!enabled&&!visitedDaily){visitedDaily=true;dailyMask=selection(true).mask==3?3:1;}
  if(enabled&&!visitedBattle){
   visitedBattle=true;target().mode=dailyMask==3?Battle.LOCAL:Battle.SOLO;dailyAccounts=dailyMask;
  }
  fight=enabled;
 }
 Battle selection(boolean preview){
  Target t=target();
  int code=Battle.code(section,t.target,t.floor);
  int mode=paired&&Battle.spec(section).supportsTeam?t.mode:Battle.SOLO;
  if(mode==Battle.SOLO){
   int account=paired?t.solo:0;
   return account==2?new Battle(0,Battle.BOTH,code,""):new Battle(account,Battle.SOLO,code,"");
  }
  return new Battle(t.leader,mode,code,preview&&t.friend.trim().isEmpty()?"未填写好友昵称":t.friend);
 }
 void setDaily(boolean enabled){
  Battle b=selection(true);
  if(!quick&&b.supportsDaily())dailyAccounts=enabled?b.mask:0;
 }
 boolean daily(){
  if(quick||!fight)return !quick;
  Battle b=selection(true);
  // A mode change may narrow the selection but cannot opt another account in.
  return b.supportsDaily()&&(dailyAccounts&b.mask)==b.mask;
 }
 int participants(){return !fight?dailyMask:daily()?selection(true).mask:0;}
 boolean panel(){return !fight?dailyMask==3:selection(true).autoTeam();}
 Team team(Battle battle,int side,String scope){
  String key=teamScope(battle,scope)+":"+side;
  Team team=defaults(original,battle,side,scope,teams.get(key));
  teams.putIfAbsent(key,team);
  return team;
 }
 // Daily and dungeon scopes both end with the same four account fields.
 // Carry settings across dungeon changes but never across a change in participants.
 private static String accountKey(String scope){
  String[] parts=scope.split("/",-1);
  if(parts.length!=6&&parts.length!=9)return "";
  int i=parts.length-4;
  return parts[i]+"/"+parts[i+1]+"/"+parts[i+2]+"/"+parts[i+3];
 }
 RealmOptions realm(String scope){
  int mask=participants();
  if(quick||mask==0||mask==3&&!paired)return RealmOptions.OFF;
  String key=accountKey(scope);
  if(key.isEmpty())return RealmOptions.OFF;
  RealmOptions draft=realms.get(key);
  if(draft!=null)return draft;
  return original!=null&&mask==original.dailyMask()&&key.equals(accountKey(original.scope))?
    original.realm:RealmOptions.OFF;
 }
 void setRealm(String scope,RealmOptions options){
  String key=accountKey(scope);
  int mask=participants();
  if(quick||mask==0||mask==3&&!paired||key.isEmpty())throw new IllegalArgumentException("请先核对日常账号");
  realms.put(key,options.checked(mask));
 }
 static int count(String text){
  if(text!=null&&text.matches("[0-9]{1,3}")&&Integer.parseInt(text)>0)return Integer.parseInt(text);
  throw new IllegalArgumentException("请输入 1–999 轮");
 }
 RunPlan build(String scope){
  RunPlan plan=buildBase(scope);
  RealmOptions options=realm(scope);
  return options.enabled()?plan.withRealm(options):plan;
 }
 private RunPlan buildBase(String scope){
  if(!fight)return RunPlan.dailyOnly(id,name,dailyMask,scope);
  Battle b=selection(false);
  boolean[] swap=new boolean[2];
  int[] tabs=new int[2],numbers=new int[2];
  for(int i=0;i<2;i++)if(b.uses(i)){
   Team choice=team(b,i,scope);
   if(choice.numbered){
    try{
     int[] value=RunPlan.parsePosition(choice.position);
     tabs[i]=value[0];numbers[i]=value[1];swap[i]=choice.swap;
    }catch(IllegalArgumentException bad){
     throw new IllegalArgumentException(Battle.SIDES[i]+" · "+bad.getMessage());
    }
   }
  }
  boolean yard=daily();
  return new RunPlan(id,name,b,count(rounds),yard,yard,true,new String[]{"",""},swap,scope,tabs,numbers,RunPlan.parseMinutes(minutes));
 }
}
