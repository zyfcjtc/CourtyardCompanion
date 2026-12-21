package dev.y700.duallab;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One immutable checkpoint. No identity, free text, screenshots or replayable approvals. */
final class RunJournal {
 enum Event { YARD, ARM, SETTLED, RETURNED, LIMIT, LIMIT_BEFORE_TAP, WRAP_UP, WRAP_BEFORE_TAP, BONUS_OFF, HANA, HOME }
 enum Status {
  ACTIVE, COMPLETE, STOPPED, FAILED, CLOSED, CLOSE_UNCLEAR, PARTIAL, PARTIAL_CLOSED, PARTIAL_CLOSE_UNCLEAR;
  boolean closed(){return this==CLOSED||this==PARTIAL_CLOSED;}
  boolean closeUnclear(){return this==CLOSE_UNCLEAR||this==PARTIAL_CLOSE_UNCLEAR;}
  boolean partial(){return this==PARTIAL||this==PARTIAL_CLOSED||this==PARTIAL_CLOSE_UNCLEAR;}
 }
 // Only new runs with an explicit set of options can attest to the individual cleanup steps.
 private static final int TRACK=1,WANT_HANA=2,WANT_CLOSE=4,BONUS=8,HANA_FIRST=16,HANA_SECOND=32,AT_HOME=64;
 private static final int LIMITED=128,WRAPPED=256,EARLY_END=LIMITED|WRAPPED;
 private static final int HANA_BOTH=HANA_FIRST|HANA_SECOND;
 private static final int CLEANUP=BONUS|HANA_BOTH|AT_HOME;
 // Per side, 0 means unknown (including previous versions), 1..101 means
 // 0..100 points without chest proof, 102 means the open final chest was seen.
 private static final int SCORE_BITS=7,SCORE_MASK=127,SCORE_SHIFT=9,OPEN=102;
 private static final int SCORES=(SCORE_MASK<<SCORE_SHIFT)|(SCORE_MASK<<(SCORE_SHIFT+SCORE_BITS));
 // An unset bit keeps pre-single-account daily records byte-for-byte compatible.
 private static final int SINGLE=1<<(SCORE_SHIFT+2*SCORE_BITS);
 // Keep the login mask for shutdown. The reminder identifies one account and
 // trigger. Three extra bits describe the expected card, foster and growth receipts.
 private static final int RENEW=1<<24,RENEW_CLONE=1<<25,RENEW_CARD=1<<26;
 private static final int CHECK_SHIFT=27,CHECK_MASK=7<<CHECK_SHIFT;
 private static final int RENEWAL=RENEW|RENEW_CLONE|RENEW_CARD|CHECK_MASK;
 private static final int ALL=TRACK|WANT_HANA|WANT_CLOSE|CLEANUP|EARLY_END|SCORES|SINGLE|RENEWAL;
 final long started,elapsedMs;
 final int mode,level,total,armed,settled,returned;
 final boolean yard;
 final Status status;
 private final int flags;
 private boolean has(int bits){return (flags&bits)==bits;}
 int dailyMask(){return mode==2?0:has(SINGLE)?1:3;}
 boolean renewal(){return has(RENEW);}
 boolean cardRenewal(){return has(RENEW_CARD);}
 boolean realmCheck(){return (flags&CHECK_MASK)!=0;}
 boolean sameRenewal(RunJournal other){return ((flags^other.flags)&RENEWAL)==0;}
 // Old records have no explicit mask. Their trigger was the only authorized task.
 int renewalMask(){return realmCheck()?(flags&CHECK_MASK)>>>CHECK_SHIFT:!renewal()?0:cardRenewal()?1:2;}
 boolean checksCard(){return (renewalMask()&1)!=0;}
 boolean checksFoster(){return (renewalMask()&2)!=0;}
 boolean checksGrowth(){return (renewalMask()&4)!=0;}
 int renewalSide(){return !renewal()?-1:has(RENEW_CLONE)?1:0;}
 boolean limited(){return has(LIMITED);}
 boolean wrapped(){return has(WRAPPED);}
 boolean hanaRequested(){return has(WANT_HANA);}
 boolean closeRequested(){return has(WANT_CLOSE);}
 boolean homeConfirmed(){return needsHome()?has(AT_HOME):yard;}
 boolean hanaConfirmed(int side){return side==0?has(HANA_FIRST):side==1&&has(HANA_SECOND);}
 private int evidence(int side){return side<0||side>1?0:(flags>>>(SCORE_SHIFT+side*SCORE_BITS))&SCORE_MASK;}
 boolean chestOpened(int side){return evidence(side)==OPEN;}
 int hanaProgress(int side){return Math.min(100,evidence(side)-1);}
 boolean hanaComplete(){return !hanaRequested()||chestOpened(0)&&(has(SINGLE)||chestOpened(1));}
 boolean successful(){return (status==Status.COMPLETE||status==Status.CLOSED)&&hanaComplete();}
 String hanaResult(int side){
  if(chestOpened(side))return "100/100 · 已开箱";
  int n=hanaProgress(side);
  return n<0?"宝箱待核对":n==100?"100/100 · 宝箱待核对":n+"/100";
 }
 private boolean roundsDone(){return returned==total||limited()||wrapped();}
 boolean needsBonus(){return mode==0&&Battle.dungeon(level)==Battle.OROCHI;}
 private boolean bonusDone(){return !needsBonus()||has(BONUS);}
 private boolean hanaDone(){return !hanaRequested()||hanaConfirmed(0)&&(has(SINGLE)||hanaConfirmed(1));}
 private boolean needsHome(){return has(TRACK)&&(mode==0||has(WANT_HANA)||has(WANT_CLOSE));}
 private RunJournal(long time,int mode,int level,int total,boolean yard,int armed,int settled,int returned,Status state,
                    long elapsed,int flags){
  started=time;this.mode=mode;this.level=level;this.total=total;this.yard=yard;
  this.armed=armed;this.settled=settled;this.returned=returned;status=state;
  elapsedMs=elapsed;this.flags=flags;
  if(time<=0||mode<0||mode>2||state==null||elapsed< -1||elapsed<0&&flags!=0||
     !validCounts()||!validCleanup())throw new IllegalArgumentException("无效运行进度");
 }
 private boolean validCounts(){
  if(mode==1?level!=0||total!=0:!Battle.validLevel(level)||total<1||total>999)return false;
  if(mode==0&&!has(SINGLE)&&!Battle.spec(Battle.dungeon(level)).supportsTeam)return false;
  if(returned<0||returned>settled||settled>armed||armed>total||armed-returned>1)return false;
  if(mode==0&&armed>0&&!yard)return false;
  if(limited()&&wrapped())return false;
  return (flags&EARLY_END)==0||returned>0&&returned<total&&armed==returned;
 }
 private boolean hanaRead(int side){
  int score=evidence(side);
  return score==OPEN||score>=1&&score<=100; // stored 1..100 represents 0..99 points
 }
 private boolean validCleanup(){
  if((flags&~ALL)!=0||!has(TRACK)&&(flags&~EARLY_END)!=0)return false;
  if(mode==2&&(yard||(flags&~(TRACK|EARLY_END))!=0))return false;
  if(cardRenewal()&&!renewal())return false;
  if(realmCheck()&&(!renewal()||!(cardRenewal()?checksCard():checksFoster())))return false;
  if(has(RENEW_CLONE)&&(!renewal()||has(SINGLE)))return false;
  if(renewal()&&(mode!=1||hanaRequested()||!closeRequested()))return false;
  if(has(SINGLE)&&has(HANA_SECOND))return false;
  if((flags&CLEANUP)!=0&&(!yard||!roundsDone()))return false;
  if(has(BONUS)&&!needsBonus())return false;
  if((flags&HANA_BOTH)!=0&&(!has(WANT_HANA)||!bonusDone()))return false;
  for(int i=0;i<2;i++)if(evidence(i)>OPEN||evidence(i)!=0&&!hanaConfirmed(i))return false;
  if(has(AT_HOME)&&(!needsHome()||!bonusDone()||!hanaDone()))return false;
  if(status.partial()){
   if(!has(AT_HOME)||hanaComplete())return false;
   // Older PARTIAL records kept the games even if the option was enabled.
   return status==Status.PARTIAL||closeRequested()&&hanaRead(0)&&(has(SINGLE)||hanaRead(1));
  }
  boolean closeResult=status==Status.CLOSED||status==Status.CLOSE_UNCLEAR;
  if(status!=Status.COMPLETE&&!closeResult)return true;
  // Old paired receipts can predate chest proof. Single-account runs cannot.
  if((flags&(SCORES|SINGLE))!=0&&!hanaComplete())return false;
  if(!roundsDone()||mode!=2&&!yard||mode==2&&closeResult)return false;
  if(has(TRACK)&&closeResult!=has(WANT_CLOSE))return false;
  return !needsHome()||has(AT_HOME);
 }
 static RunJournal start(long time,int mode,int level,int total){
  return new RunJournal(time,mode,level,total,false,0,0,0,Status.ACTIVE,0,0);
 }
 static RunJournal start(long time,int mode,int level,int total,boolean hana,boolean close){
  return start(time,mode,level,total,hana,close,mode==2?0:3);
 }
 static RunJournal start(long time,int mode,int level,int total,boolean hana,boolean close,int dailyMask){
  if(mode==2?dailyMask!=0:dailyMask!=1&&dailyMask!=3)throw new IllegalArgumentException("日常账号无效");
  int options=TRACK|(hana?WANT_HANA:0)|(close?WANT_CLOSE:0)|(dailyMask==1?SINGLE:0);
  return new RunJournal(time,mode,level,total,false,0,0,0,Status.ACTIVE,0,options);
 }
 static RunJournal renew(long time,int dailyMask,int side){
  return renew(time,dailyMask,side,true);
 }
 static RunJournal renew(long time,int dailyMask,int side,boolean foster){
  return renewalRecord(time,dailyMask,side,foster,0);
 }
 static RunJournal renew(long time,int dailyMask,int side,boolean foster,int enabledMask){
  if(enabledMask<1||enabledMask>7)throw new IllegalArgumentException("结界检查选项无效");
  return renewalRecord(time,dailyMask,side,foster,enabledMask);
 }
 private static RunJournal renewalRecord(long time,int dailyMask,int side,boolean foster,int jobs){
  if((dailyMask!=1&&dailyMask!=3)||side<0||side>1||(dailyMask&(1<<side))==0)
   throw new IllegalArgumentException("结界提醒账号无效");
  int options=TRACK|WANT_CLOSE|RENEW|(side==1?RENEW_CLONE:0)|(dailyMask==1?SINGLE:0)|
     (foster?0:RENEW_CARD)|(jobs<<CHECK_SHIFT);
  return new RunJournal(time,1,0,0,false,0,0,0,Status.ACTIVE,0,options);
 }
 RunJournal advance(Event event,int n){return advance(event,n,elapsedMs);}
 RunJournal advance(Event event,int n,long elapsed){
  return advance(event,n,elapsed,0);
 }
 RunJournal recordHana(int side,int points,boolean opened,long elapsed){
  if(points< -1||points>100||opened&&points!=100)return null;
  return advance(Event.HANA,side,elapsed,opened?OPEN:points+1);
 }
 private RunJournal advance(Event event,int n,long elapsed,int score){
  if(status!=Status.ACTIVE||elapsed<elapsedMs)return null;
  boolean done=yard;int fired=armed,won=settled,back=returned,next=flags;
  switch(event){
   case YARD:
    if(mode==2||yard||n!=0)return null;
    done=true;break;
   case ARM:
    if(mode==0&&!yard||armed!=returned||n!=returned+1||roundsDone())return null;
    fired=n;break;
   case SETTLED:
    if(n!=armed||n!=settled+1)return null;
    won=n;break;
   case RETURNED:
    // The battle gate also requires settlement evidence from every participant.
    if(n!=armed||n!=returned+1)return null;
    won=back=n;break;
   case LIMIT:
   case WRAP_UP:
    // Ordinary finish requests cannot retract an already reserved challenge.
    if(n<=0||n!=returned||armed!=returned||roundsDone()||elapsed<0)return null;
    next|=event==Event.LIMIT?LIMITED:WRAPPED;break;
   case LIMIT_BEFORE_TAP:
   case WRAP_BEFORE_TAP:
    // Only when the caller knows input has not been dispatched. Never infer this
    // from a timeout, an uncertain tap or a persisted reservation on restart.
    if(n<=0||n!=returned||armed!=n+1||settled!=n||roundsDone()||elapsed<0)return null;
    fired=n;next|=event==Event.LIMIT_BEFORE_TAP?LIMITED:WRAPPED;break;
   case BONUS_OFF:
    if(!has(TRACK)||!needsBonus()||n!=0||!roundsDone()||has(BONUS))return null;
    next|=BONUS;break;
   case HANA:
    if(!hanaRequested()||!yard||!roundsDone()||!bonusDone()||n<0||n>1||(dailyMask()&(1<<n))==0)return null;
    int side=n==0?HANA_FIRST:HANA_SECOND;
    if(has(side))return null;
    next|=side|(score<<(SCORE_SHIFT+n*SCORE_BITS));break;
   case HOME:
    if(n!=0||!needsHome()||!yard||!roundsDone()||!bonusDone()||!hanaDone())return null;
    if(has(AT_HOME))return this; // a stale frame can require another yard confirmation
    next|=AT_HOME;break;
  }
  return new RunJournal(started,mode,level,total,done,fired,won,back,status,elapsed,next);
 }
 RunJournal finish(Status state){return finish(state,elapsedMs);}
 RunJournal finish(Status state,long elapsed){
  if(status!=Status.ACTIVE||state==Status.ACTIVE)throw new IllegalStateException("任务已结束");
  if(elapsed<elapsedMs)throw new IllegalArgumentException("运行时长无效");
  if((state==Status.COMPLETE||state==Status.CLOSED||state==Status.CLOSE_UNCLEAR)&&!hanaComplete())
   throw new IllegalArgumentException("100 点宝箱未确认");
  return new RunJournal(started,mode,level,total,yard,armed,settled,returned,state,elapsed,flags);
 }
 String encode(){
  String row=started+","+mode+","+level+","+total+","+(yard?1:0)+","+armed+","+settled+","+returned+","+status;
  return elapsedMs<0?"1,"+row:"2,"+row+","+elapsedMs+","+flags;
 }
 static RunJournal decode(String value){
  if(value==null||value.length()>112)return null;
  String[] p=value.split(",",-1);boolean legacy=p.length==10;
  if(!legacy&&p.length!=12)return null;
  try{
   RunJournal r=new RunJournal(Long.parseLong(p[1]),Integer.parseInt(p[2]),Integer.parseInt(p[3]),Integer.parseInt(p[4]),
     "1".equals(p[5]),Integer.parseInt(p[6]),Integer.parseInt(p[7]),Integer.parseInt(p[8]),Status.valueOf(p[9]),
     legacy?-1:Long.parseLong(p[10]),legacy?0:Integer.parseInt(p[11]));
   return r.encode().equals(value)?r:null;
  }catch(IllegalArgumentException invalid){return null;}
 }
 private static String duration(long ms){
  long s=ms/1000;
  return (s>=3600?s/3600+" 小时 ":"")+(s>=60?s/60%60+" 分 ":"")+s%60+" 秒";
 }
 String summary(boolean live){return summary(live,elapsedMs);}
 String title(){
  if(renewal())return Battle.SIDES[renewalSide()]+(realmCheck()?"结界检查":cardRenewal()?"续挂结界卡":"续寄养");
  if(mode==2)return Battle.shortTitle(level);
  String daily=has(SINGLE)?"本体日常":mode==1?"双号日常":"日常";
  return mode==1?daily:daily+" + "+Battle.shortTitle(level);
 }
 String outcome(boolean live){
  String outcome;
  if(!hanaComplete()&&(status==Status.COMPLETE||status==Status.CLOSED))
   return "花合战宝箱待核对"+(status==Status.CLOSED?"，两个游戏均已关闭":"");
  switch(status){
   case PARTIAL:outcome="花合战未完成";break;
   case PARTIAL_CLOSED:outcome="花合战未完成"+(has(SINGLE)?"，游戏已关闭":"，两个游戏均已关闭");break;
   case PARTIAL_CLOSE_UNCLEAR:outcome="花合战未完成，关闭结果待核对";break;
   case COMPLETE:outcome="已完成";break;
   case CLOSED:
    // The slot may still be occupied or skipped. Only RunReport has that receipt.
    outcome=(renewal()?"检查结束":"已完成")+(has(SINGLE)?"，游戏已关闭":"，两个游戏均已关闭");break;
   case CLOSE_UNCLEAR:outcome="关闭结果待核对";break;
   case STOPPED:outcome="已停止";break;
   case FAILED:outcome="未成功完成";break;
   default:outcome=live?"运行中":"上次运行中断";
  }
  return outcome;
 }
 String stamp(){
  return new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.CHINA).format(new Date(started));
 }
 String progress(){
  if(renewal())return homeConfirmed()?"已回庭院":"返回庭院待核对";
  String s="已结算 "+settled+" / "+total+" 轮";
  if(armed>settled)s+="  ·  第 "+armed+" 轮结果待核对";
  else if(settled>returned)s+="  ·  战后返回待核对";
  return s;
 }
 String summary(boolean live,long elapsed){return summary(live,elapsed,title(),progress());}
 String summary(boolean live,long elapsed,String title,String progress){
  return summary(live,elapsed,title,progress,homeConfirmed());
 }
 String summary(boolean live,long elapsed,String title,String progress,boolean homeVerified){
  String s=stamp()+" 开始  ·  "+title;
  // After process death only the duration at the last checkpoint is known.
  if(elapsedMs>=0)s+="  ·  "+(status==Status.ACTIVE&&!live?"已记录 ":"用时 ")+duration(live?Math.max(elapsed,elapsedMs):elapsedMs);
  s+="\n"+outcome(live);
  if(mode!=2&&!renewal())s+=yard?"  ·  庭院事务已核对":"  ·  庭院事务待核对";
  if(total>0)s+="\n"+(limited()?"达到时限  ·  ":wrapped()?"手动收尾  ·  ":"")+progress;
  if(has(TRACK)&&mode!=2){
   if(needsBonus())s+=has(BONUS)?"\n御魂加成已关闭":"\n御魂加成待核对";
   if(has(WANT_HANA)){
    if(hanaComplete())s+=(needsBonus()?"  ·  ":"\n")+"花合战 100 点宝箱"+(has(SINGLE)?"已开启":"均已开启");
    else if(!hanaDone())s+="\n花合战待核对";
    else s+="\n花合战  ·  本体 "+hanaResult(0)+(has(SINGLE)?"":"  ·  分身 "+hanaResult(1));
   }
   s+=(mode==0||has(WANT_HANA)?"\n":"  ·  ")+(homeVerified?(has(SINGLE)?"已回庭院":"双号已回庭院"):"返回庭院待核对");
   if(has(WANT_CLOSE)&&!status.closed()&&!status.closeUnclear())
    s+=status==Status.PARTIAL?"  ·  已保留游戏":"  ·  关闭游戏待核对";
  }
  if(!live&&(status==Status.ACTIVE||status==Status.STOPPED||status==Status.FAILED))
   s+=total>0?"\n请先检查游戏进度，不会自动补打。":"\n请先核对游戏内进度，不会自动重试。";
  return s;
 }
}
