package dev.y700.duallab;

import static dev.y700.duallab.RunJournal.Event.*;
import static dev.y700.duallab.RunJournal.Status.*;

final class RunJournalTest {
 static int checks;
 static void check(boolean ok){if(!ok)throw new AssertionError("Journal test "+checks);checks++;}
 static void reject(Runnable op){
  try{op.run();throw new AssertionError("Invalid state accepted");}
  catch(IllegalArgumentException|IllegalStateException expected){checks++;}
 }
 static RunJournal restore(RunJournal j){
  String value=j.encode();
  RunJournal copy=RunJournal.decode(value);
  check(copy!=null&&value.equals(copy.encode()));
  return copy;
 }
 static RunJournal opened(RunJournal j,int side){
  return j.recordHana(side,100,true,j.elapsedMs);
 }
 static void manualWrap(long now){
  for(String old:new String[]{"1,1,2,11,3,0,1,1,1,ACTIVE","2,1,2,11,3,0,1,1,1,ACTIVE,100,1",
                              "2,1,2,11,3,0,1,1,1,COMPLETE,100,129"}){
   RunJournal r=RunJournal.decode(old);
   check(r!=null&&old.equals(r.encode())&&!r.wrapped()&&!r.summary(false).contains("手动收尾"));
   check(r.limited()==old.endsWith(",129"));
  }
  RunJournal daily=RunJournal.start(now,0,11,3,true,true).advance(YARD,0);
  check(daily.advance(WRAP_UP,0)==null&&daily.advance(WRAP_UP,1)==null);
  RunJournal arm=daily.advance(ARM,1);
  check(arm.advance(WRAP_UP,1)==null&&arm.advance(SETTLED,1).advance(WRAP_UP,1)==null);
  RunJournal first=arm.advance(SETTLED,1).advance(RETURNED,1,100);
  check(first.advance(WRAP_UP,1,99)==null&&first.finish(STOPPED).advance(WRAP_UP,1)==null);
  for(int wrong:new int[]{-1,0,2,3,4})check(first.advance(WRAP_UP,wrong)==null);
  RunJournal pending=first.advance(ARM,2);
  check(restore(pending).advance(WRAP_UP,1)==null&&pending.advance(WRAP_UP,2)==null);
  RunJournal settled=pending.advance(SETTLED,2);
  check(settled.advance(WRAP_UP,1)==null&&settled.advance(WRAP_UP,2)==null);
  RunJournal returned=settled.advance(RETURNED,2);
  check(returned.advance(ARM,3).advance(RETURNED,3).advance(WRAP_UP,3)==null);
  check(returned.advance(LIMIT,2).advance(WRAP_UP,2)==null);
  check(pending.advance(LIMIT_BEFORE_TAP,1).advance(WRAP_UP,1)==null);
  RunJournal wrapped=restore(returned.advance(WRAP_UP,2,201));
  check(wrapped.wrapped()&&!wrapped.limited()&&wrapped.total==3&&wrapped.returned==2);
  check(wrapped.advance(ARM,3)==null&&wrapped.advance(SETTLED,3)==null&&wrapped.advance(RETURNED,3)==null);
  check(wrapped.advance(WRAP_UP,2)==null&&wrapped.advance(LIMIT,2)==null&&wrapped.advance(LIMIT_BEFORE_TAP,2)==null);
  String text=wrapped.summary(false);
  check(text.contains("手动收尾")&&!text.contains("达到时限")&&text.contains("已结算 2 / 3 轮"));
  check(text.contains("上次运行中断")&&text.contains("御魂加成待核对")&&!text.contains("已完成"));
  check(wrapped.advance(HANA,0)==null&&wrapped.advance(HOME,0)==null);
  reject(()->wrapped.finish(CLOSED));
  RunJournal one=opened(wrapped.advance(BONUS_OFF,0),1);
  check(one.advance(HOME,0)==null&&one.finish(FAILED).summary(false).contains("花合战待核对"));
  RunJournal home=opened(one,0).advance(HOME,0);
  reject(()->home.finish(COMPLETE));
  check(home.finish(CLOSE_UNCLEAR).summary(false).contains("关闭结果待核对"));
  text=restore(home.finish(CLOSED,300)).summary(false);
  check(text.contains("手动收尾")&&text.contains("已结算 2 / 3 轮")&&text.contains("均已关闭")&&!text.contains("待核对"));
  RunJournal only=RunJournal.start(now,2,11,2,false,false).advance(ARM,1).advance(RETURNED,1).advance(WRAP_UP,1);
  check(only.advance(BONUS_OFF,0)==null&&only.advance(HOME,0)==null);
  check(restore(only.finish(COMPLETE)).summary(false).contains("手动收尾"));
  for(String bad:new String[]{"2,1,2,11,3,0,1,1,1,ACTIVE,10,385","2,1,2,11,3,0,1,1,1,ACTIVE,10,513",
      "2,1,2,11,3,0,0,0,0,ACTIVE,10,257","2,1,2,11,3,0,3,3,3,ACTIVE,10,257",
      "2,1,2,11,3,0,2,1,1,ACTIVE,10,257","2,1,2,11,3,0,2,2,1,ACTIVE,10,257",
      "2,1,0,11,3,1,2,2,2,CLOSED,10,263","2,1,0,11,3,1,2,2,2,COMPLETE,10,257"})
   check(RunJournal.decode(bad)==null);
 }
 static void beforeTap(long now,RunJournal.Event event){
  boolean manual=event==WRAP_BEFORE_TAP;
  RunJournal start=RunJournal.start(now,2,11,2,false,false);
  RunJournal first=start.advance(ARM,1);
  check(first.advance(event,0)==null);
  RunJournal returned=first.advance(SETTLED,1).advance(RETURNED,1);
  check(returned.advance(event,1)==null);
  RunJournal pending=returned.advance(ARM,2,15_000);
  check(pending.advance(LIMIT,1)==null&&pending.advance(WRAP_UP,1)==null);
  check(pending.advance(event,2)==null&&pending.advance(event,0)==null);
  check(pending.advance(event,1,14_999)==null);
  check(pending.finish(STOPPED).advance(event,1)==null);
  RunJournal settled=pending.advance(SETTLED,2);
  check(settled.advance(event,1)==null&&settled.advance(event,2)==null);
  check(settled.advance(RETURNED,2).advance(event,2)==null);
  String before=restore(pending).summary(false);
  check(before.contains("第 2 轮结果待核对")&&!before.contains("达到时限")&&!before.contains("手动收尾"));
  RunJournal end=restore(pending.advance(event,1,16_000));
  check(end.wrapped()==manual&&end.limited()!=manual);
  check(end.returned==1&&end.settled==1&&end.armed==1&&end.total==2);
  check(end.advance(ARM,2)==null&&end.advance(SETTLED,2)==null&&end.advance(RETURNED,2)==null);
  check(end.advance(LIMIT_BEFORE_TAP,1)==null&&end.advance(WRAP_BEFORE_TAP,1)==null);
  check(end.advance(LIMIT,1)==null&&end.advance(WRAP_UP,1)==null);
  String after=end.summary(false);
  check(after.contains("手动收尾")==manual&&after.contains("达到时限")!=manual);
  check(after.contains("已结算 1 / 2 轮")&&!after.contains("第 2 轮结果待核对"));
  check(after.contains("上次运行中断")&&!after.contains("已完成"));
  check(restore(end.finish(COMPLETE)).summary(false).contains("已完成"));
  RunJournal daily=RunJournal.start(now,0,11,4,false,false).advance(YARD,0).advance(ARM,1)
      .advance(RETURNED,1).advance(ARM,2).advance(event,1);
  reject(()->daily.finish(COMPLETE));
  RunJournal complete=restore(daily.advance(BONUS_OFF,0).advance(HOME,0).finish(COMPLETE));
  check(complete.wrapped()==manual&&complete.limited()!=manual);
 }
 static void cleanup(long now){
  String v1="1,1700000000123,0,11,3,1,2,1,1,ACTIVE";
  RunJournal previous=RunJournal.decode(v1);
  check(previous!=null&&v1.equals(previous.encode())&&previous.elapsedMs<0);
  String text=previous.summary(false);
  check(text.contains("上次运行中断")&&text.contains("第 2 轮结果待核对")&&!text.contains("用时")&&!text.contains("加成"));
  check(RunJournal.decode("1,1700000000123,1,0,0,1,0,0,0,CLOSED").summary(false).contains("均已关闭"));
  RunJournal daily=RunJournal.start(now,1,0,0,false,false).advance(YARD,0,100);
  check(daily.advance(HOME,0)==null&&daily.advance(HANA,0)==null&&daily.advance(BONUS_OFF,0)==null);
  String brief=restore(daily.finish(COMPLETE,1200)).summary(false);
  check(brief.contains("用时 1 秒")&&brief.contains("双号已回庭院")&&!brief.contains("花合战")&&!brief.contains("关闭游戏"));
  RunJournal close=RunJournal.start(now,1,0,0,false,true).advance(YARD,0,999);
  reject(()->close.finish(CLOSED));
  reject(()->close.finish(COMPLETE));
  check(close.advance(HOME,0,800)==null);
  RunJournal closed=close.advance(HOME,0,1300);
  reject(()->closed.finish(COMPLETE));
  check(closed.finish(CLOSE_UNCLEAR).summary(false).contains("关闭结果待核对"));
  check(closed.finish(CLOSED).summary(false).contains("均已关闭"));
  check(!closed.finish(STOPPED).summary(false).contains("均已关闭"));
  RunJournal hana=RunJournal.start(now,1,0,0,true,false).advance(YARD,0);
  check(hana.advance(HOME,0)==null&&hana.advance(HANA,2)==null);
  RunJournal one=opened(hana,1);
  check(one.advance(HANA,1)==null&&one.advance(HOME,0)==null);
  check(one.summary(false).contains("花合战待核对"));
  RunJournal verified=opened(one,0);
  check(verified.summary(false).contains("花合战 100 点宝箱均已开启")&&verified.summary(false).contains("返回庭院待核对"));
  reject(()->verified.finish(COMPLETE));
  RunJournal home=verified.advance(HOME,0);
  check(home.advance(HOME,0)==home);
  reject(()->home.finish(CLOSED));
  check(home.finish(COMPLETE).summary(false).contains("双号已回庭院"));
  RunJournal both=RunJournal.start(now,0,11,10,true,true);
  check(both.advance(HANA,0)==null&&both.advance(BONUS_OFF,0)==null&&both.advance(LIMIT,0)==null);
  RunJournal pending=both.advance(YARD,0).advance(ARM,1);
  check(pending.advance(LIMIT,1)==null&&pending.advance(SETTLED,1).advance(LIMIT,1)==null);
  RunJournal first=pending.advance(RETURNED,1);
  check(first.advance(LIMIT,0)==null&&first.advance(LIMIT,2)==null&&first.advance(BONUS_OFF,0)==null);
  RunJournal next=first.advance(ARM,2);
  check(next.advance(LIMIT,1)==null&&next.advance(SETTLED,2).advance(LIMIT,1)==null);
  RunJournal returned=next.advance(RETURNED,2,63_500);
  reject(()->returned.finish(COMPLETE));
  check(!returned.summary(false,6_000_000).contains("达到时限"));
  RunJournal limited=restore(returned.advance(LIMIT,2,64_500));
  check(limited.limited()&&limited.total==10&&limited.settled==2&&limited.returned==2);
  check(limited.advance(ARM,3)==null&&limited.advance(LIMIT,2)==null);
  check(limited.advance(HOME,0)==null&&limited.advance(HANA,0)==null);
  reject(()->limited.finish(CLOSED));
  check(limited.summary(true,3_723_000).contains("用时 1 小时 2 分 3 秒"));
  text=limited.summary(false,3_723_000);
  check(text.contains("已记录 1 分 4 秒")&&text.contains("达到时限")&&text.contains("已结算 2 / 10 轮"));
  check(text.contains("御魂加成待核对")&&text.contains("返回庭院待核对")&&text.contains("关闭游戏待核对"));
  check(text.contains("上次运行中断")&&!text.contains("已完成"));
  RunJournal bonus=limited.advance(BONUS_OFF,0);
  check(bonus.advance(HOME,0)==null&&bonus.advance(BONUS_OFF,0)==null&&bonus.summary(false).contains("御魂加成已关闭"));
  RunJournal all=opened(opened(bonus,0),1).advance(HOME,0);
  text=restore(all).summary(false);
  check(text.contains("双号已回庭院")&&text.contains("关闭游戏待核对")&&!text.contains("已完成"));
  RunJournal shut=restore(all.finish(CLOSED,70_000));
  text=shut.summary(false);
  check(text.contains("均已关闭")&&text.contains("已结算 2 / 10 轮")&&text.contains("花合战 100 点宝箱均已开启")&&!text.contains("待核对"));
  check(shut.advance(ARM,3)==null&&shut.advance(LIMIT,2)==null);
  RunJournal only=RunJournal.start(now,2,12,10,false,false).advance(ARM,1).advance(RETURNED,1).advance(LIMIT,1);
  text=only.finish(COMPLETE).summary(false);
  check(text.contains("已结算 1 / 10 轮")&&!text.contains("庭院")&&!text.contains("关闭"));
  RunJournal finalRound=RunJournal.start(now,0,10,1,false,false).advance(YARD,0).advance(ARM,1).advance(RETURNED,1);
  check(finalRound.advance(LIMIT,1)==null&&finalRound.advance(HOME,0)==null);
  check(finalRound.advance(BONUS_OFF,0).advance(HOME,0).finish(COMPLETE).summary(false).contains("双号已回庭院"));
  for(String bad:new String[]{"2,1,0,11,10,1,1,0,0,ACTIVE,1000,129","2,1,0,11,10,1,0,0,0,ACTIVE,1,129",
       "2,1,1,0,0,1,0,0,0,ACTIVE,0,257","2,1,0,11,10,1,2,2,2,CLOSED,5000,129",
       "2,1,0,11,10,1,2,2,2,COMPLETE,3000,129","2,1,1,0,0,0,0,0,0,ACTIVE,-1,0",
       "2,1,0,11,10,1,2,2,2,ACTIVE,20,195","2,1,1,0,0,1,0,0,0,ACTIVE,0,9",
       "2,1,1,0,0,1,0,0,0,ACTIVE,0,13","2,1,1,0,0,1,0,0,0,COMPLETE,0,3"})
   check(RunJournal.decode(bad)==null);
 }
 static void otherDungeons(long now){
  for(int code=20;code<=77;code++){
   final int level=code;
   if(!Battle.validLevel(level))continue;
   RunJournal run=restore(RunJournal.start(now,2,level,1,false,false));
   check(!run.needsBonus()&&run.title().equals(Battle.shortTitle(level)));
   RunJournal done=run.advance(ARM,1).advance(RETURNED,1);
   check(done.advance(BONUS_OFF,0)==null&&done.advance(HOME,0)==null);
   check(!restore(done.finish(COMPLETE)).summary(false).contains("御魂加成"));
   if(Battle.dungeon(level)==Battle.SPIRIT){
    reject(()->RunJournal.start(now,0,level,1,false,false));
    continue;
   }
   RunJournal daily=RunJournal.start(now,0,level,2,true,true);
   check(daily.advance(ARM,1)==null&&!daily.needsBonus());
   RunJournal limited=restore(daily.advance(YARD,0).advance(ARM,1).advance(RETURNED,1).advance(LIMIT,1));
   check(limited.advance(BONUS_OFF,0)==null&&limited.advance(HOME,0)==null);
   RunJournal claimed=opened(opened(limited,1),0);
   reject(()->claimed.finish(CLOSED));
   String message=restore(claimed.advance(HOME,0).finish(CLOSED)).summary(false);
   check(message.contains("花合战 100 点宝箱均已开启")&&message.contains("达到时限")&&message.contains("均已关闭"));
   check(message.contains(Battle.shortTitle(level))&&!message.contains("御魂")&&!message.contains("待核对"));
   // With no cleanup options the participants must still leave the room and return.
   RunJournal simple=RunJournal.start(now,0,level,1,false,false).advance(YARD,0).advance(ARM,1).advance(RETURNED,1);
   reject(()->simple.finish(COMPLETE));
   check(restore(simple.advance(HOME,0).finish(COMPLETE)).homeConfirmed());
  }
  for(int bad:new int[]{-1,0,14,19,24,29,78,255})
   reject(()->RunJournal.start(now,2,bad,1,false,false));
  for(String bad:new String[]{"2,1,0,20,1,1,1,1,1,ACTIVE,0,1","2,1,0,69,1,1,1,1,1,ACTIVE,0,9",
                              "2,1,0,39,1,1,1,1,1,COMPLETE,0,73","2,1,2,78,1,0,1,1,1,COMPLETE,0,1"})
   check(RunJournal.decode(bad)==null);
 }
 static void ownerDaily(long now){
  for(int mask:new int[]{-1,0,2,4}){
   reject(()->RunJournal.start(now,1,0,0,true,true,mask));
   reject(()->RunJournal.start(now,0,11,1,false,false,mask));
  }
  for(int mask:new int[]{-1,1,2,3,4})reject(()->RunJournal.start(now,2,11,1,false,false,mask));
  RunJournal battle=RunJournal.start(now,2,11,1,false,false,0);
  check(battle.dailyMask()==0&&battle.encode().equals(RunJournal.start(now,2,11,1,false,false).encode()));
  RunJournal pair=RunJournal.start(now,1,0,0,true,true,3);
  check(pair.dailyMask()==3&&pair.encode().equals(RunJournal.start(now,1,0,0,true,true).encode()));
  check(opened(pair.advance(YARD,0),0).advance(HOME,0)==null);
  check(RunJournal.decode("1,1,1,0,0,1,0,0,0,COMPLETE").dailyMask()==3);
  RunJournal daily=restore(RunJournal.start(now,1,0,0,true,true,1));
  check(daily.dailyMask()==1&&daily.advance(YARD,1)==null&&opened(daily,0)==null);
  RunJournal yard=restore(daily.advance(YARD,0));
  check(yard.advance(HOME,0)==null&&yard.advance(HANA,1)==null&&opened(yard,1)==null);
  for(int points:new int[]{-1,0,60,100}){
   RunJournal seen=restore(yard.recordHana(0,points,false,10).advance(HOME,0));
   check(!seen.hanaComplete()&&seen.hanaProgress(0)==points&&seen.hanaProgress(1)==-1);
   reject(()->seen.finish(CLOSED));
   reject(()->seen.finish(CLOSE_UNCLEAR));
   if(points>=0&&points<100){
    RunJournal shut=restore(seen.finish(PARTIAL_CLOSED));
    check(!shut.successful()&&shut.summary(false).contains("游戏已关闭")&&shut.hanaProgress(0)==points);
    check(!restore(seen.finish(PARTIAL_CLOSE_UNCLEAR)).successful());
   }else reject(()->seen.finish(PARTIAL_CLOSED));
   RunJournal partial=restore(seen.finish(PARTIAL));
   check(!partial.successful()&&!partial.summary(false).contains("分身")&&partial.summary(false).contains("已保留游戏"));
   check(RunJournal.decode(partial.encode().replace("PARTIAL","CLOSED"))==null);
  }
  RunJournal kept=RunJournal.start(now,1,0,0,true,false,1).advance(YARD,0).recordHana(0,45,false,10).advance(HOME,0);
  reject(()->kept.finish(PARTIAL_CLOSED));reject(()->kept.finish(PARTIAL_CLOSE_UNCLEAR));
  RunJournal claimed=restore(opened(yard,0));
  reject(()->claimed.advance(HOME,0).finish(PARTIAL_CLOSED));
  check(claimed.hanaComplete()&&claimed.chestOpened(0)&&!claimed.hanaConfirmed(1)&&!claimed.chestOpened(1));
  check(opened(claimed,1)==null&&claimed.advance(HOME,1)==null);
  reject(()->claimed.finish(CLOSED));
  RunJournal done=restore(claimed.advance(HOME,0).finish(CLOSED));
  String summary=done.summary(false);
  check(done.successful()&&summary.contains("游戏已关闭")&&summary.contains("已回庭院"));
  for(String text:new String[]{"两个","双号","分身","均已","待核对"})check(!summary.contains(text));
  // A single-account checkpoint cannot contain the second receipt or a score for that side.
  String raw=yard.encode();int offset=raw.lastIndexOf(',')+1;
  int flags=Integer.parseInt(raw.substring(offset));
  for(int extra:new int[]{32,1<<16,1<<24})
   check(RunJournal.decode(raw.substring(0,offset)+(flags|extra))==null);
  for(boolean hana:new boolean[]{true,false})for(boolean close:new boolean[]{true,false}){
   RunJournal run=RunJournal.start(now,1,0,0,hana,close,1).advance(YARD,0);
   if(hana)run=opened(run,0);
   if(hana||close)run=run.advance(HOME,0);
   check(restore(run.finish(close?CLOSED:COMPLETE)).successful());
  }
 }
 static void renewal(long now){
  for(int bad:new int[]{-1,0,2,4})reject(()->RunJournal.renew(now,bad,0));
  for(int bad:new int[]{-1,2,32})reject(()->RunJournal.renew(now,3,bad));
  reject(()->RunJournal.renew(now,1,1));
  RunJournal daily=restore(RunJournal.start(now,1,0,0,false,true,3));
  check(!daily.renewal()&&!daily.cardRenewal()&&daily.renewalSide()==-1);
  reject(()->RunJournal.renew(now,1,1,false));
  for(int mask:new int[]{1,3})for(int i=0;i<(mask==3?2:1);i++)for(boolean foster:new boolean[]{true,false}){
   RunJournal j=restore(RunJournal.renew(now,mask,i,foster));
   check(j.cardRenewal()==!foster);
   check(RunJournal.renew(now,mask,i).encode().equals(j.encode())==foster);
   check(j.renewal()&&j.renewalSide()==i&&j.dailyMask()==mask);
   check(!j.hanaRequested()&&j.closeRequested()&&j.total==0&&!j.needsBonus());
   check(j.title().equals(Battle.SIDES[i]+(foster?"续寄养":"续挂结界卡")));
   check(j.advance(HOME,0)==null&&j.advance(ARM,1)==null);
   check(j.advance(HANA,i)==null&&j.advance(BONUS_OFF,0)==null);
   RunJournal yard=restore(j.advance(YARD,0));
   reject(()->yard.finish(CLOSED));
   RunJournal ready=restore(yard.advance(HOME,0));
   reject(()->ready.finish(COMPLETE));
   RunJournal closed=restore(ready.finish(CLOSED));
   check(closed.successful()&&closed.renewalSide()==i);
   for(RunJournal stage:new RunJournal[]{j,yard,ready,closed,ready.finish(CLOSE_UNCLEAR),j.finish(FAILED)}){
    check(stage.cardRenewal()==!foster&&stage.title().equals(j.title()));
    String text=stage.summary(false)+" "+stage.progress();
    for(String forbidden:new String[]{"日常","庭院事务","花合战","领奖","结算","轮","副本"})
     check(!text.contains(forbidden));
   }
  }
  int renew=1<<24,clone=1<<25,single=1<<23,card=1<<26;
  for(int bad:new int[]{5|clone,5|clone|single|renew,7|renew,1|renew,4|renew,5|card,5|clone|card,
                        5|clone|single|renew|card,7|renew|card,5|renew|(1<<27)})
   check(RunJournal.decode("2,1,1,0,0,0,0,0,0,ACTIVE,0,"+bad)==null);
  check(RunJournal.decode("2,1,0,11,1,0,0,0,0,ACTIVE,0,"+(5|renew))==null);
 }
 static void realmCheck(long now){
  for(boolean foster:new boolean[]{true,false}){
   int trigger=foster?2:1;
   for(int invalid:new int[]{-1,0,4,8|trigger,1<<20|trigger,7^trigger})
    reject(()->RunJournal.renew(now,3,0,foster,invalid));
   for(int mask:new int[]{1,3})for(int side=0;side<(mask==3?2:1);side++){
    RunJournal old=restore(RunJournal.renew(now,mask,side,foster));
    check(old.renewalMask()==trigger&&!old.realmCheck());
    for(int jobs:new int[]{trigger,3,trigger|4,7}){
     RunJournal j=restore(RunJournal.renew(now,mask,side,foster,jobs));
     check(j.renewal()&&j.realmCheck()&&j.dailyMask()==mask&&j.renewalSide()==side);
     check(j.renewalMask()==jobs&&j.cardRenewal()==!foster&&!old.encode().equals(j.encode()));
     check(j.title().equals(Battle.SIDES[side]+"结界检查"));
     check(j.advance(ARM,1)==null&&j.advance(HANA,0)==null&&j.advance(HOME,0)==null);
     RunJournal ready=j.advance(YARD,0).advance(HOME,0);
     for(RunJournal stage:new RunJournal[]{j.finish(FAILED),ready.finish(CLOSED),ready.finish(CLOSE_UNCLEAR)}){
      check(restore(stage).renewalMask()==jobs&&stage.title().equals(j.title()));
      String text=stage.summary(false);
      check(!text.contains("日常")&&!text.contains("花合战")&&!text.contains("结算")&&!text.contains("续挂")&&!text.contains("续寄养"));
     }
    }
   }
  }
  int renew=1<<24,card=1<<26;
  for(int flags:new int[]{5|(7<<27),5|renew|(4<<27),5|renew|card|(2<<27),5|renew|(1<<30)})
   check(RunJournal.decode("2,1,1,0,0,0,0,0,0,ACTIVE,0,"+flags)==null);
 }
 public static void main(String[] args){
  long now=1700000000123L;
  cleanup(now);manualWrap(now);otherDungeons(now);ownerDaily(now);renewal(now);realmCheck(now);
  beforeTap(now,LIMIT_BEFORE_TAP);beforeTap(now,WRAP_BEFORE_TAP);
  RunJournal only=RunJournal.start(now,1,0,0);
  check(only.advance(ARM,1)==null);
  reject(()->only.finish(COMPLETE));
  RunJournal yard=only.advance(YARD,0);
  check(yard.yard&&yard.advance(YARD,0)==null&&!yard.summary(true).contains("补打"));
  check(restore(yard.finish(COMPLETE)).summary(false).contains("已完成"));
  check(restore(yard.finish(CLOSED)).summary(false).contains("均已关闭"));
  check(restore(yard.finish(CLOSE_UNCLEAR)).summary(false).contains("关闭结果待核对"));
  RunJournal both=RunJournal.start(now,0,11,3);
  check(both.advance(ARM,1)==null);
  RunJournal ready=both.advance(YARD,0);
  check(ready.advance(SETTLED,1)==null&&ready.advance(RETURNED,1)==null&&ready.advance(ARM,2)==null);
  RunJournal pending=restore(ready.advance(ARM,1));
  check(pending.advance(ARM,1)==null&&pending.advance(ARM,2)==null);
  check(pending.summary(true).contains("运行中"));
  check(pending.summary(false).contains("中断")&&pending.summary(false).contains("第 1 轮结果待核对"));
  check(pending.summary(false).contains("已结算 0 / 3 轮"));
  reject(()->pending.finish(COMPLETE));
  RunJournal result=restore(pending.advance(SETTLED,1));
  check(result.summary(false).contains("已结算 1 / 3 轮")&&result.summary(false).contains("战后返回待核对"));
  check(result.advance(SETTLED,1)==null&&result.advance(ARM,2)==null);
  RunJournal room=restore(result.advance(RETURNED,1));
  check(room.advance(RETURNED,1)==null&&room.advance(ARM,3)==null);
  RunJournal stopped=restore(room.finish(STOPPED));
  check(stopped.summary(false).contains("已停止")&&stopped.advance(ARM,2)==null);
  check(restore(room.finish(FAILED)).summary(false).contains("未成功完成"));
  check(ready.advance(ARM,1).advance(RETURNED,1).encode().equals(room.encode()));
  for(int mode:new int[]{0,2})for(int level=10;level<=13;level++){
   RunJournal r=RunJournal.start(now,mode,level,999);
   if(mode==0)r=r.advance(YARD,0);else check(r.advance(YARD,0)==null);
   for(int n=1;n<=999;n++){
    r=restore(r.advance(ARM,n));r=restore(r.advance(SETTLED,n));r=restore(r.advance(RETURNED,n));
    check(r.armed==n&&r.settled==n&&r.returned==n);
   }
   check(r.advance(ARM,1000)==null&&restore(r.finish(COMPLETE)).status==COMPLETE);
  }
  for(String bad:new String[]{null,"","1,1,0,11,3,0,1,1,1,ACTIVE","1,1,0,11,3,1,1,0,1,ACTIVE",
    "1,1,0,11,3,1,2,0,0,ACTIVE","1,1,0,11,3,1,2,2,2,COMPLETE","1,1,2,11,3,0,3,3,3,CLOSED",
    "1,1,2,11,3,0,0,0,0,用户名称","1,1,2,10,3,0,0,0,0,ACTIVE,extra","1,1,1,0,0,2,0,0,0,ACTIVE"})
   check(RunJournal.decode(bad)==null);
  reject(()->RunJournal.start(now,3,0,0));reject(()->RunJournal.start(now,2,9,1));
  reject(()->RunJournal.start(now,1,0,1));reject(()->RunJournal.start(now,2,12,1000));
  System.out.println("RunJournal: "+checks+" checks passed");
 }
}
