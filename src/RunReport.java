package dev.y700.duallab;

/** Read-only evidence attached to a journal, never a source of execution permissions.
 *  No character names, screenshots, friend names, device IDs or credentials. */
final class RunReport {
 enum Fact {
  YARD_REWARD(1),YARD_EMPTY(2),BONUS_OFF(4),HANA_REWARD(8),HANA_EMPTY(16),
  GEAR_CURRENT(32),GEAR_CHANGED(64),TEAM_SELECTED(128),NAMES(256),
  SOLO_STARTED(512),SOLO_WON(1024),SOLO_RETURNED(2048);
  final int bit;
  Fact(int bit){this.bit=bit;}
 }
 private static final int LEGACY=-2,DAILY=-1;
 private static final int SOLO_ROUND=Fact.SOLO_STARTED.bit|Fact.SOLO_WON.bit|Fact.SOLO_RETURNED.bit;
 final RunJournal journal;
 final int leader,kind;
 final boolean login;
 private final int left,right,closed;
 private RunReport(RunJournal j,int kind,int leader,boolean login,int left,int right,int closed){
  journal=j;this.kind=kind;this.leader=leader;this.login=login;
  this.left=left;this.right=right;this.closed=closed;
  if(j==null||closed<0||closed>3)throw new IllegalArgumentException();
  if(kind==LEGACY)return;
  if(kind<DAILY||kind>Battle.BOTH||(kind==DAILY)!=(j.mode==1)||
     leader<0||leader>1||kind==DAILY&&leader!=0||!valid(0,left)||!valid(1,right))
   throw new IllegalArgumentException();
  if(kind==Battle.BOTH&&(j.mode!=2||leader!=0))throw new IllegalArgumentException();
  if(j.mode!=1&&!Battle.spec(Battle.dungeon(j.level)).supportsTeam&&kind!=Battle.SOLO&&kind!=Battle.BOTH)throw new IllegalArgumentException();
  if(j.dailyMask()==1&&j.mode==0&&(kind!=Battle.SOLO||leader!=0))throw new IllegalArgumentException();
  // Previous manual runs could combine a double daily with only one snake participant.
  if(j.mode==0&&j.dailyMask()==3&&Battle.dungeon(j.level)!=Battle.OROCHI&&kind!=Battle.LOCAL)throw new IllegalArgumentException();
  validateClose(j,closed);
 }
 private static void validateClose(RunJournal j,int mask){
  int expected=j.dailyMask();
  boolean all=mask!=0&&mask==expected;
  if((mask&~expected)!=0||mask!=0&&!j.closeRequested()||all!=(j.status==RunJournal.Status.CLOSED)||
     mask!=0&&!all&&j.status!=RunJournal.Status.CLOSE_UNCLEAR)throw new IllegalArgumentException();
 }
 private boolean valid(int i,int bits){
  if(!includes(i)&&bits!=0)return false;
  if((bits&~(511|SOLO_ROUND))!=0||(bits&3)==3||(bits&24)==24||(bits&96)==96)return false;
  if(kind!=Battle.BOTH||journal.armed==0){
   if((bits&SOLO_ROUND)!=0)return false;
  }else{
   boolean started=has(i,Fact.SOLO_STARTED),won=has(i,Fact.SOLO_WON),back=has(i,Fact.SOLO_RETURNED);
   if(won&&!started||back&&!won)return false;
   if(journal.settled==journal.armed&&!won||journal.returned==journal.armed&&!back)return false;
  }
  if((bits&3)!=0&&journal.mode==2)return false;
  if((bits&24)!=0&&!journal.hanaRequested())return false;
  if(has(i,Fact.BONUS_OFF)&&!journal.needsBonus())return false;
  if(has(i,Fact.NAMES)&&kind!=Battle.LOCAL)return false;
  return participates(i)||(bits&(4|32|64|128|256))==0;
 }
 static RunReport legacy(RunJournal j){return new RunReport(j,LEGACY,0,false,0,0,0);}
 static RunReport start(RunJournal j,Battle battle,boolean login){
  if(battle!=null&&j.level!=battle.level)throw new IllegalArgumentException("副本与任务记录不符");
  return new RunReport(j,battle==null?DAILY:battle.kind,battle==null?0:battle.leader,login,0,0,0);
 }
 boolean detailed(){return kind!=LEGACY;}
 boolean participates(int side){return side>=0&&side<2&&kind>=0&&(kind==Battle.LOCAL||kind==Battle.BOTH||side==leader);}
 boolean includes(int side){return side>=0&&side<2&&((journal.dailyMask()&(1<<side))!=0||participates(side));}
 boolean has(int side,Fact fact){return ((side==0?left:side==1?right:0)&fact.bit)!=0;}
 boolean closed(int side){return side>=0&&side<2&&(closed&(1<<side))!=0;}
 // The journal counts shared checkpoints. Either independent lane may be one ahead.
 int settled(int side){
  if(!participates(side))return 0;
  return has(side,Fact.SOLO_WON)?journal.armed:journal.settled;
 }
 int returned(int side){
  if(!participates(side))return 0;
  return has(side,Fact.SOLO_RETURNED)?journal.armed:journal.returned;
 }
 String title(){return journal.title()+(kind==Battle.BOTH?" · 双号各自单刷":"");}
 String progress(){
  if(kind!=Battle.BOTH)return journal.progress();
  return "本体已结算 "+settled(0)+" / "+journal.total+" 轮  ·  分身已结算 "+settled(1)+" / "+journal.total+" 轮";
 }
 String summary(boolean live,long elapsed){
  if(kind!=Battle.BOTH)return journal.summary(live,elapsed);
  String text=progress();
  if(!live&&journal.armed>journal.returned)text+="\n第 "+journal.armed+" 轮进度请分账号核对";
  return journal.summary(live,elapsed,title(),text);
 }
 RunReport observe(int side,Fact fact){
  if(!detailed()||journal.status!=RunJournal.Status.ACTIVE||side<0||side>1)return this;
  int bits=side==0?left:right;
  // A newly selected team must earn its own gear confirmation.
  if(fact==Fact.TEAM_SELECTED)bits&=~(Fact.GEAR_CHANGED.bit|Fact.GEAR_CURRENT.bit);
  if(bits==(side==0?left:right)&&has(side,fact))return this;
  // A success receipt is stronger evidence than subsequently seeing an empty list.
  if(fact==Fact.YARD_EMPTY&&has(side,Fact.YARD_REWARD))return this;
  if(fact==Fact.YARD_REWARD)bits&=~Fact.YARD_EMPTY.bit;
  if(fact==Fact.GEAR_CHANGED||fact==Fact.GEAR_CURRENT)bits&=~(Fact.GEAR_CHANGED.bit|Fact.GEAR_CURRENT.bit);
  bits|=fact.bit;
  return new RunReport(journal,kind,leader,login,side==0?bits:left,side==1?bits:right,closed);
 }
 RunReport with(RunJournal j){return finish(j,closed);}
 RunReport finish(RunJournal j,int mask){
  if(j.started!=journal.started||j.mode!=journal.mode||j.level!=journal.level||j.total!=journal.total||
     j.dailyMask()!=journal.dailyMask()||j.hanaRequested()!=journal.hanaRequested()||j.closeRequested()!=journal.closeRequested())
   throw new IllegalArgumentException();
  if(kind==LEGACY&&j.dailyMask()==1)validateClose(j,mask);
  if(kind==Battle.BOTH){
   if(j.armed>journal.armed){
    // A new ARM retires both sets of receipts atomically. Keep the gear evidence.
    if(j.armed!=journal.armed+1||journal.armed!=journal.returned||j.settled!=journal.settled)
     throw new IllegalArgumentException();
    return new RunReport(j,kind,leader,login,left&~SOLO_ROUND,right&~SOLO_ROUND,mask);
   }
   if(j.armed<journal.armed){
    // A pre-dispatch timeout may retract an entirely unused reservation only.
    if(((left|right)&SOLO_ROUND)!=0||j.armed!=journal.returned||!(j.limited()||j.wrapped()))
     throw new IllegalArgumentException();
    return new RunReport(j,kind,leader,login,left|SOLO_ROUND,right|SOLO_ROUND,mask);
   }
   if(j.returned>journal.settled)throw new IllegalArgumentException();
  }
  return new RunReport(j,kind,leader,login,left,right,mask);
 }
 // One atomic SharedPreferences value. Preserve legacy bytes if no facts were recorded.
 String encode(){
  if(!detailed())return journal.encode();
  return "3|"+journal.encode()+"|"+kind+"|"+leader+"|"+(login?1:0)+"|"+left+"|"+right+"|"+closed;
 }
 static RunReport decode(String value){
  if(value==null||value.length()>152)return null;
  if(!value.startsWith("3|")){
   RunJournal j=RunJournal.decode(value);return j==null?null:legacy(j);
  }
  String[] p=value.split("[|]",-1);
  if(p.length!=8)return null;
  try{
   RunJournal j=RunJournal.decode(p[1]);
   if(j==null||j.elapsedMs<0||Integer.parseInt(p[2])==LEGACY)return null;
   RunReport r=new RunReport(j,Integer.parseInt(p[2]),Integer.parseInt(p[3]),"1".equals(p[4]),
    Integer.parseInt(p[5]),Integer.parseInt(p[6]),Integer.parseInt(p[7]));
   return r.encode().equals(value)?r:null;
  }catch(IllegalArgumentException invalid){return null;}
 }
}
