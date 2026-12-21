package dev.y700.duallab;

import java.util.Arrays;
import static dev.y700.duallab.RunReport.Fact.*;
import static dev.y700.duallab.RunReport.Fact.BONUS_OFF;
import static dev.y700.duallab.RunJournal.Status.*;
import static dev.y700.duallab.RunJournal.Event.*;
import static dev.y700.duallab.ResultRows.Tone.*;

final class RunReportTest {
 static final long NOW=1700000000123L;
 static int checks;
 static void check(boolean ok,String message){
  if(!ok)throw new AssertionError(message);
  checks++;
 }
 static void reject(Runnable fn){
  try{fn.run();throw new AssertionError("unexpected report acceptance");}
  catch(IllegalArgumentException expected){checks++;}
 }
 static RunReport reload(RunReport report){
  String value=report.encode();
  RunReport copy=RunReport.decode(value);
  check(copy!=null&&copy.detailed(),"lost report");
  check(copy.journal.encode().equals(report.journal.encode()),"journal changed on read");
  check(copy.login==report.login&&copy.kind==report.kind&&copy.leader==report.leader,"changed run options");
  check(copy.encode().equals(value),"noncanonical report");
  return copy;
 }
 static RunReport advance(RunReport report,RunJournal.Event event,int n){
  RunJournal next=event==HANA?report.journal.recordHana(n,100,true,report.journal.elapsedMs+100):
   report.journal.advance(event,n,report.journal.elapsedMs+100);
  check(next!=null,"invalid fixture step "+event);
  RunReport copy=reload(report.with(next));
  check(next.encode().equals(copy.journal.encode()),"missing checkpoint "+event);
  return copy;
 }
 static RunReport end(RunReport report,RunJournal.Status status,int mask){
  RunJournal terminal=report.journal.finish(status,report.journal.elapsedMs+100);
  RunReport copy=reload(report.finish(terminal,mask));
  check(copy.journal.encode().equals(terminal.encode()),"lost terminal status "+status);
  for(int side=0;side<2;side++)
   check(copy.closed(side)==((mask&(1<<side))!=0),"close mask "+mask+" side "+side);
  return copy;
 }
 static void facts(RunReport report,int side,RunReport.Fact... expected){
  for(RunReport.Fact fact:RunReport.Fact.values())
   check(report.has(side,fact)==Arrays.asList(expected).contains(fact),"side "+side+" "+fact);
 }
 static void row(ResultRows table,int index,String label,String left,ResultRows.Tone lt,String right,ResultRows.Tone rt){
  ResultRows.Row row=table.rows.get(index);
  check(label.equals(row.label),"row "+index+" expected "+label+", got "+row.label);
  check(left.equals(row.main.text)&&row.main.tone==lt,label+" main "+row.main.text+" "+row.main.tone);
  check(right.equals(row.clone.text)&&row.clone.tone==rt,label+" clone "+row.clone.text+" "+row.clone.tone);
 }
 static void example(){
  RunReport sample=reload(ResultRows.example());
  check(sample.journal.status==CLOSED&&sample.journal.returned==3&&sample.journal.level==11,"example progress");
  ResultRows table=new ResultRows(sample,false);
  check(table.rows.size()==11,"example row count");
  row(table,0,"自动登录","已进庭院",DONE,"已进庭院",DONE);
  row(table,1,"角色昵称","已核对",DONE,"已核对",DONE);
  row(table,2,"庭院事务","已领奖",DONE,"无待办",QUIET);
  row(table,3,"参战分工","队长",QUIET,"队员",QUIET);
  row(table,4,"队伍预设","已选队",DONE,"已选队",DONE);
  row(table,5,"换装结果","已在使用",DONE,"换装成功",DONE);
  row(table,6,"副本结算","3 / 3 轮",DONE,"3 / 3 轮",DONE);
  row(table,7,"御魂加成","确认已关",DONE,"确认已关",DONE);
  row(table,8,"花合战","100/100\n宝箱已开",DONE,"100/100\n宝箱已开",DONE);
  row(table,9,"返回庭院","已返回",DONE,"已返回",DONE);
  row(table,10,"关闭游戏","已关闭",DONE,"已关闭",DONE);
  check(sample.encode().equals(ResultRows.example().encode()),"preview should be deterministic");
 }
 static RunReport oneRound(RunReport r){
  r=advance(r,ARM,1);
  r=advance(r,SETTLED,1);
  check(r.journal.settled==1&&r.journal.returned==0,"premature return");
  return advance(r,RETURNED,1);
 }
 static void interruptedYard(int first){
  RunJournal j=RunJournal.start(NOW,1,0,0,true,true);
  RunReport start=RunReport.start(j,null,true);
  check(!start.participates(0)&&!start.participates(1),"daily has no battle");
  RunReport one=reload(start.observe(first,YARD_REWARD));
  facts(start,first);
  check(one.journal.status==ACTIVE&&!one.journal.yard,"incomplete pair after restart");
  facts(one,first,YARD_REWARD);facts(one,1-first);
  RunReport stopped=end(one,STOPPED,0);
  check(!stopped.journal.yard,"interruption must not finish both yards");
  facts(stopped,first,YARD_REWARD);facts(stopped,1-first);
  ResultRows live=new ResultRows(one,true),prior=new ResultRows(stopped,false);
  check(live.rows.size()==5&&prior.rows.size()==5,"daily should omit battle rows");
  row(live,1,"庭院事务",first==0?"已领奖":"待确认",first==0?DONE:WAIT,first==1?"已领奖":"待确认",first==1?DONE:WAIT);
  row(prior,1,"庭院事务",first==0?"已领奖":"待核对",first==0?DONE:CHECK,first==1?"已领奖":"待核对",first==1?DONE:CHECK);
  row(prior,3,"返回庭院","待核对",CHECK,"待核对",CHECK);
 }
 static void paired(int first){
  int other=1-first;
  Battle battle=new Battle(0,Battle.LOCAL,11,"");
  RunReport r=RunReport.start(RunJournal.start(NOW,0,11,3,true,true),battle,true);
  check(r.participates(0)&&r.participates(1),"both sides fight");
  r=r.observe(first,YARD_REWARD).observe(other,YARD_EMPTY);
  r=advance(r,YARD,0);
  r=r.observe(other,GEAR_CURRENT).observe(first,GEAR_CHANGED);
  r=advance(oneRound(r),first==0?WRAP_UP:LIMIT,1);
  r=reload(r.observe(first,BONUS_OFF));
  facts(r,first,YARD_REWARD,GEAR_CHANGED,BONUS_OFF);
  facts(r,other,YARD_EMPTY,GEAR_CURRENT);
  r=advance(r.observe(other,BONUS_OFF),RunJournal.Event.BONUS_OFF,0);
  RunReport receipt=r.observe(other,HANA_REWARD);
  row(new ResultRows(receipt,false),6,"花合战","待核对",CHECK,"待核对",CHECK);
  r=advance(receipt,HANA,other);
  facts(r,first,YARD_REWARD,GEAR_CHANGED,BONUS_OFF);
  facts(r,other,YARD_EMPTY,GEAR_CURRENT,BONUS_OFF,HANA_REWARD);
  r=advance(r.observe(first,HANA_EMPTY),HANA,first);
  r=advance(r,HOME,0);
  for(int mask=0;mask<=3;mask++){
   RunReport finished=end(r,mask==3?CLOSED:CLOSE_UNCLEAR,mask);
   check(finished.journal.wrapped()==(first==0)&&finished.journal.limited()==(first==1),"finish reason");
   check(finished.journal.returned==1&&finished.journal.total==3,"actual and planned rounds");
   facts(finished,first,YARD_REWARD,GEAR_CHANGED,BONUS_OFF,HANA_EMPTY);
   facts(finished,other,YARD_EMPTY,GEAR_CURRENT,BONUS_OFF,HANA_REWARD);
   ResultRows table=new ResultRows(finished,false);
   row(table,4,"副本结算","1 / 3 轮",DONE,"1 / 3 轮",DONE);
   row(table,8,"关闭游戏",(mask&1)!=0?"已关闭":"待核对",(mask&1)!=0?DONE:CHECK,
       (mask&2)!=0?"已关闭":"待核对",(mask&2)!=0?DONE:CHECK);
   check(!r.closed(0)&&!r.closed(1),"terminal write mutated earlier snapshot");
  }
 }
 static void hanaProof(){
  RunReport old=RunReport.decode("3|2,1,1,0,0,1,0,0,0,CLOSED,10,119|-1|0|1|8|16|3");
  check(old!=null&&old.journal.status==CLOSED&&!old.journal.successful(),"legacy receipt is not a lid");
  check(!old.summary(false,10).contains("已完成"),"no retroactive success");
  row(new ResultRows(old,false),2,"花合战","宝箱待核对",CHECK,"宝箱待核对",CHECK);
  RunJournal j=RunJournal.start(NOW,1,0,0,true,true).advance(YARD,0);
  check(j.recordHana(0,99,true,100)==null&&j.recordHana(1,101,false,100)==null,"inconsistent reading");
  for(int score:new int[]{-1,0,1,45,55,99,100}){
   RunJournal h=j.recordHana(0,100,true,100).recordHana(1,score,false,200).advance(HOME,0);
   reject(()->h.finish(CLOSED));
   reject(()->h.finish(COMPLETE));
   RunReport r=RunReport.start(h,null,true).observe(1,HANA_REWARD).observe(0,HANA_EMPTY);
   RunReport beforeClose=r;
   if(score>=0&&score<100){
    for(int mask=0;mask<=3;mask++){
     RunReport result=end(r,mask==3?PARTIAL_CLOSED:PARTIAL_CLOSE_UNCLEAR,mask);
     String summary=result.summary(false,200);
     check(!result.journal.successful()&&summary.contains(score+"/100")&&!summary.contains("已完成")&&
       !summary.contains("已保留游戏")&&summary.contains(mask==3?"均已关闭":"关闭结果待核对"),"partial close summary");
     row(new ResultRows(result,false),4,"关闭游戏",(mask&1)!=0?"已关闭":"待核对",(mask&1)!=0?DONE:CHECK,
       (mask&2)!=0?"已关闭":"待核对",(mask&2)!=0?DONE:CHECK);
    }
    reject(()->end(beforeClose,PARTIAL_CLOSED,1));
    reject(()->end(beforeClose,PARTIAL_CLOSE_UNCLEAR,3));
   }else{
    reject(()->h.finish(PARTIAL_CLOSED));reject(()->h.finish(PARTIAL_CLOSE_UNCLEAR));
   }
   r=end(r,PARTIAL,0);
   check(!r.journal.successful()&&r.journal.hanaProgress(1)==score,"retained progress");
   check(!r.summary(false,200).contains("已完成"),"premature success");
   ResultRows table=new ResultRows(r,false);
   row(table,2,"花合战","100/100\n宝箱已开",DONE,score<0?"宝箱待核对":score==100?"100/100\n宝箱待核对":score+"/100",CHECK);
   row(table,4,"关闭游戏","已保留",QUIET,"已保留",QUIET);
  }
 }
 static void repeatedEvidence(){
  RunJournal j=RunJournal.start(NOW,0,11,1,false,false);
  RunReport r=RunReport.start(j,new Battle(1,Battle.LOCAL,11,""),true);
  check(r.login&&r.leader==1&&r.kind==Battle.LOCAL,"clone leading");
  r=r.observe(1,NAMES).observe(0,NAMES);
  r=r.observe(0,YARD_EMPTY).observe(0,YARD_REWARD);
  r=r.observe(1,YARD_REWARD).observe(1,YARD_EMPTY);
  r=advance(r,YARD,0);
  r=r.observe(1,TEAM_SELECTED).observe(1,TEAM_SELECTED);
  r=reload(r.observe(1,GEAR_CURRENT).observe(1,GEAR_CHANGED));
  facts(r,1,NAMES,YARD_REWARD,TEAM_SELECTED,GEAR_CHANGED);
  facts(reload(r.observe(1,TEAM_SELECTED)),1,NAMES,YARD_REWARD,TEAM_SELECTED);
  facts(r,0,NAMES,YARD_REWARD);
  RunReport failed=end(r,FAILED,0);
  check(!failed.observe(0,GEAR_CHANGED).has(0,GEAR_CHANGED),"post-run observation");
 }
 static void cloneOnly(){
  RunJournal j=RunJournal.start(NOW,2,12,1,false,false);
  RunReport r=RunReport.start(j,new Battle(1,Battle.SOLO,12,""),false);
  r=end(oneRound(r.observe(1,GEAR_CURRENT)),COMPLETE,0);
  check(!r.login&&!r.participates(0)&&r.participates(1),"clone alone");
  check(!r.includes(0)&&r.includes(1),"clone-only view must omit owner");
  facts(r,0);facts(r,1,GEAR_CURRENT);
  ResultRows table=new ResultRows(r,false);
  check(table.rows.size()==3,"solo should omit login and daily rows");
  row(table,0,"参战分工","未参与",QUIET,"单刷",QUIET);
  row(table,1,"换装结果","未参与",QUIET,"已在使用",DONE);
  row(table,2,"副本结算","未参与",QUIET,"1 / 1 轮",DONE);
  RunReport pending=advance(RunReport.start(j,new Battle(1,Battle.SOLO,12,""),true),ARM,1);
  row(new ResultRows(pending,true),0,"自动登录","未参与",QUIET,"已进庭院",DONE);
  row(new ResultRows(pending,true),2,"副本结算","未参与",QUIET,"0 / 1 轮\n待确认",WAIT);
  row(new ResultRows(pending,false),2,"副本结算","未参与",QUIET,"0 / 1 轮\n待核对",CHECK);
 }
 static void ownerDaily(){
  RunJournal j=RunJournal.start(NOW,1,0,0,true,true,1);
  RunReport start=reload(RunReport.start(j,null,true));
  check(start.includes(0)&&!start.includes(1)&&!start.participates(0),"owner daily participants");
  for(RunReport.Fact fact:RunReport.Fact.values())reject(()->start.observe(1,fact));
  reject(()->start.with(RunJournal.start(NOW,1,0,0,true,true,3)));
  RunReport yard=advance(start.observe(0,YARD_REWARD),YARD,0);
  RunReport ready=advance(advance(yard.observe(0,HANA_EMPTY),HANA,0),HOME,0);
  for(int mask:new int[]{0,2,3})reject(()->end(ready,CLOSED,mask));
  for(int mask:new int[]{1,2,3})reject(()->end(ready,CLOSE_UNCLEAR,mask));
  check(!end(ready,CLOSE_UNCLEAR,0).closed(0),"unconfirmed close is not proof");
  RunReport closed=end(ready,CLOSED,1);
  facts(closed,0,YARD_REWARD,HANA_EMPTY);facts(closed,1);
  ResultRows rows=new ResultRows(closed,false);
  check(rows.rows.size()==5,"daily rows");
  row(rows,0,"自动登录","已进庭院",DONE,"未参与",QUIET);
  row(rows,1,"庭院事务","已领奖",DONE,"未参与",QUIET);
  row(rows,2,"花合战","100/100\n宝箱已开",DONE,"未参与",QUIET);
  row(rows,3,"返回庭院","已返回",DONE,"未参与",QUIET);
  row(rows,4,"关闭游戏","已关闭",DONE,"未参与",QUIET);
  String prefix="3|"+closed.journal.encode()+"|-1|0|1|17|";
  for(String fields:new String[]{"0|0","0|2","0|3","1|1","8|1","16|1"})
   check(RunReport.decode(prefix+fields)==null,"wrong owner evidence "+fields);
  for(int code=10;code<=77;code++){
   final int level=code;
   if(!Battle.validLevel(level))continue;
   RunJournal solo=RunJournal.start(NOW,0,level,1,true,true,1);
   RunReport run=RunReport.start(solo,new Battle(0,Battle.SOLO,level,""),true);
   check(run.includes(0)&&!run.includes(1)&&run.participates(0),"owner solo");
   reject(()->RunReport.start(solo,new Battle(1,Battle.SOLO,level,""),true));
   for(int kind:new int[]{Battle.LOCAL,Battle.BOTH,Battle.FRIEND})
    check(RunReport.decode("3|"+solo.encode()+"|"+kind+"|0|1|0|0|0")==null,"team in owner daily");
   run=oneRound(advance(run.observe(0,YARD_EMPTY),YARD,0).observe(0,TEAM_SELECTED).observe(0,GEAR_CHANGED));
   if(Battle.dungeon(level)==Battle.OROCHI){
    check(run.journal.advance(HANA,0)==null,"owner bonus pending");
    run=advance(run.observe(0,BONUS_OFF),RunJournal.Event.BONUS_OFF,0);
   }else check(!run.journal.needsBonus(),"non-snake bonus");
   run=end(advance(advance(run.observe(0,HANA_REWARD),HANA,0),HOME,0),CLOSED,1);
   check(run.journal.successful()&&run.title().contains(Battle.shortTitle(level)),"owner dungeon title");
   check(!run.summary(false,0).contains("分身")&&!run.includes(1),"owner dungeon summary");
   for(ResultRows.Row row:new ResultRows(run,false).rows)
    check(row.clone.text.equals("未参与")&&row.clone.tone==QUIET,"inactive account "+row.label);
  }
  // A historical paired daily may include a battle played on the owner alone.
  RunReport previous=reload(RunReport.start(RunJournal.start(NOW,0,11,1,true,true),new Battle(0,Battle.SOLO,11,""),true));
  check(previous.includes(0)&&previous.includes(1)&&!previous.participates(1),"lost second daily participant");
 }
 static void otherDungeons(){
  Battle spirit=new Battle(1,Battle.SOLO,21,"");
  RunJournal single=RunJournal.start(NOW,2,21,1,false,false);
  RunReport r=RunReport.start(single,spirit,true);
  RunReport lone=end(oneRound(r.observe(1,TEAM_SELECTED).observe(1,GEAR_CHANGED)),COMPLETE,0);
  ResultRows spiritTable=new ResultRows(lone,false);
  check(spiritTable.rows.size()==5&&lone.journal.title().equals("暗白藏主 · 1 层"),"spirit rows and title");
  row(spiritTable,1,"参战分工","未参与",QUIET,"单刷",QUIET);
  row(spiritTable,4,"副本结算","未参与",QUIET,"1 / 1 轮",DONE);
  reject(()->RunReport.start(single,new Battle(0,Battle.SOLO,22,""),true));
  reject(()->RunReport.start(single,new Battle(1,Battle.SOLO,71,""),true));
  reject(()->RunReport.start(single,new Battle(1,Battle.SOLO,11,""),true));
  for(int kind:new int[]{Battle.LOCAL,Battle.FRIEND})
   check(RunReport.decode("3|"+single.encode()+"|"+kind+"|1|1|0|0|0")==null,"invalid spirit team");
  Battle evo=new Battle(1,Battle.LOCAL,39,"");
  RunJournal daily=RunJournal.start(NOW,0,39,1,true,false);
  reject(()->RunReport.start(daily,new Battle(0,Battle.SOLO,39,""),true));
  RunReport pair=RunReport.start(daily,evo,true).observe(0,YARD_EMPTY).observe(1,YARD_REWARD);
  RunReport returned=oneRound(advance(pair,YARD,0));
  reject(()->returned.observe(0,BONUS_OFF));
  check(RunReport.decode("3|"+returned.journal.encode()+"|0|1|1|4|0|0")==null,"wrong addon");
  RunReport first=advance(returned.observe(0,HANA_REWARD),HANA,0);
  RunReport both=advance(first.observe(1,HANA_EMPTY),HANA,1);
  RunReport closed=end(advance(both,HOME,0),COMPLETE,0);
  ResultRows evoTable=new ResultRows(closed,false);
  check(evoTable.rows.size()==6&&closed.journal.title().contains("火麒麟 · 10 层"),"evolution rows and title");
  row(evoTable,2,"参战分工","队员",QUIET,"队长",QUIET);
  row(evoTable,3,"副本结算","1 / 1 轮",DONE,"1 / 1 轮",DONE);
  row(evoTable,4,"花合战","100/100\n宝箱已开",DONE,"100/100\n宝箱已开",DONE);
  row(evoTable,5,"返回庭院","已返回",DONE,"已返回",DONE);
  for(ResultRows.Row row:evoTable.rows)check(!row.label.contains("御魂"),"misleading snake result");
 }
 static void dualSolo(int first,int level){
  int second=1-first;
  Battle b=new Battle(0,Battle.BOTH,level,"");
  RunReport start=reload(RunReport.start(RunJournal.start(NOW,2,level,3,false,false),b,true));
  check(start.participates(0)&&start.participates(1)&&start.title().contains("双号各自单刷"),"independent participants");
  reject(()->start.observe(first,SOLO_STARTED)); // no reservation yet
  RunReport reserved=advance(start.observe(first,TEAM_SELECTED).observe(first,GEAR_CURRENT),ARM,1);
  reject(()->reserved.observe(first,SOLO_WON));
  reject(()->reserved.observe(first,NAMES));
  RunReport fired=reload(reserved.observe(first,SOLO_STARTED));
  check(fired.observe(first,SOLO_STARTED)==fired,"duplicate tap receipt");
  reject(()->fired.observe(first,SOLO_RETURNED));
  RunReport won=reload(fired.observe(first,SOLO_WON));
  check(won.settled(first)==1&&won.returned(first)==0&&won.settled(second)==0,"first side waiting to return");
  reject(()->won.with(won.journal.advance(SETTLED,1)));
  RunReport back=reload(won.observe(first,SOLO_RETURNED));
  check(back.returned(first)==1&&back.returned(second)==0&&back.journal.returned==0,"one side returned");
  facts(back,first,TEAM_SELECTED,GEAR_CURRENT,SOLO_STARTED,SOLO_WON,SOLO_RETURNED);
  facts(back,second);
  ResultRows waiting=new ResultRows(back,true);
  row(waiting,1,"参战分工","各自单刷",QUIET,"各自单刷",QUIET);
  row(waiting,5,"第 1 轮",first==0?"已返回副本":"等待开战",first==0?DONE:WAIT,
      first==1?"已返回副本":"等待开战",first==1?DONE:WAIT);
  RunReport halted=end(back,STOPPED,0);
  ResultRows partial=new ResultRows(halted,false);
  row(partial,4,"副本结算",first==0?"1 / 3 轮":"0 / 3 轮",first==0?DONE:QUIET,
      first==1?"1 / 3 轮":"0 / 3 轮",first==1?DONE:QUIET);
  row(partial,5,"第 1 轮",first==0?"已返回副本":"未确认开战",first==0?DONE:CHECK,
      first==1?"已返回副本":"未确认开战",first==1?DONE:CHECK);
  String summary=halted.summary(false,0);
  check(summary.contains(Battle.SIDES[first]+"已结算 1 / 3 轮")&&summary.contains(Battle.SIDES[second]+"已结算 0 / 3 轮"),"interrupted summary");
  check(!summary.contains("已完成")&&summary.contains("分账号核对"),"partial round cannot finish");
  RunReport secondFired=reload(back.observe(second,SOLO_STARTED));
  RunReport bothWon=reload(secondFired.observe(second,SOLO_WON));
  check(bothWon.settled(0)==1&&bothWon.settled(1)==1&&bothWon.journal.settled==0,"two receipts before global checkpoint");
  RunReport settled=advance(bothWon,SETTLED,1);
  reject(()->settled.with(settled.journal.advance(RETURNED,1)));
  RunReport two=advance(settled.observe(second,SOLO_RETURNED),RETURNED,1);
  RunReport next=advance(two,ARM,2);
  facts(next,first,TEAM_SELECTED,GEAR_CURRENT);facts(next,second);
  check(next.returned(first)==1&&next.settled(second)==1,"new round keeps confirmed counts");
  RunReport retracted=advance(next,LIMIT_BEFORE_TAP,1);
  check(end(retracted,COMPLETE,0).returned(0)==1&&retracted.returned(1)==1,"unused reservation rolled back");
  RunReport otherStarts=reload(next.observe(second,SOLO_STARTED));
  reject(()->otherStarts.with(otherStarts.journal.advance(LIMIT_BEFORE_TAP,1)));
  RunReport split=reload(otherStarts.observe(first,SOLO_STARTED).observe(second,SOLO_WON));
  check(split.settled(first)==1&&split.settled(second)==2,"new round results cannot transfer");
  ResultRows beforeBack=new ResultRows(end(split,FAILED,0),false);
  row(beforeBack,5,"第 2 轮",first==0?"结算待核对":"返回待核对",CHECK,first==1?"结算待核对":"返回待核对",CHECK);
  RunReport pair=advance(split.observe(first,SOLO_WON),SETTLED,2);
  RunReport returned=advance(pair.observe(second,SOLO_RETURNED).observe(first,SOLO_RETURNED),RETURNED,2);
  RunReport finished=end(advance(returned,LIMIT,2),COMPLETE,0);
  check(finished.settled(0)==2&&finished.settled(1)==2&&finished.summary(false,0).contains("达到时限"),"shared limit");
 }
 static void invalidDualSolo(){
  RunJournal j=RunJournal.start(NOW,2,11,3,false,false).advance(ARM,1);
  String prefix="3|"+j.encode()+"|";
  for(String bad:new String[]{"3|1|1|0|0|0","3|0|1|1024|0|0","3|0|1|0|2048|0",
      "3|0|1|4096|0|0","3|0|1|2560|0|0","0|0|1|512|0|0","2|0|1|512|0|0"})
   check(RunReport.decode(prefix+bad)==null,"bad independent receipts "+bad);
  check(RunReport.decode("3|"+j.advance(SETTLED,1).encode()+"|3|0|1|1536|512|0")==null,"missing second win");
  check(RunReport.decode("3|"+j.advance(RETURNED,1).encode()+"|3|0|1|3584|1536|0")==null,"missing second return");
  reject(()->RunReport.start(RunJournal.start(NOW,0,11,3,false,false),new Battle(0,Battle.BOTH,11,""),true));
 }
 static void compatibility(){
  for(String old:new String[]{"1,1700000000123,0,11,3,1,2,1,1,ACTIVE",
                             "2,1700000000123,2,11,3,0,1,1,1,COMPLETE,100,129"}){
   RunReport legacy=RunReport.decode(old);
   check(legacy!=null&&!legacy.detailed(),"legacy must not acquire side facts");
   check(old.equals(legacy.journal.encode())&&old.equals(legacy.encode()),"legacy progress changed");
   facts(legacy,0);facts(legacy,1);
   check(new ResultRows(legacy,false).rows.isEmpty(),"legacy must not display simulated rows");
  }
  String name="PRIVATE_TEST_FRIEND";
  RunReport report=reload(RunReport.start(RunJournal.start(NOW,2,10,1,false,false),
      new Battle(0,Battle.FRIEND,10,name),false));
  check(report.participates(0)&&!report.participates(1),"friend is not a local participant");
  String good=report.encode();
  check(!good.contains(name),"stored a friend's name");
  for(String bad:new String[]{null,"","?","1,1,0,11,3,1,2,0,1,ACTIVE",
      "2,1,2,11,3,0,1,1,1,ACTIVE,10,385",good+"#","#"+good,good.substring(0,good.length()/2)})
   check(RunReport.decode(bad)==null,"accepted damaged record");
  // Canonical v3 fields: kind, leader, login, left, right, closed.
  String prefix="3|"+report.journal.encode()+"|";
  check(good.equals(prefix+"1|0|0|0|0|0"),"unexpected friend fixture");
  for(String fields:new String[]{"-2|0|0|0|0|0","-1|0|0|0|0|0","1|2|0|0|0|0","1|0|2|0|0|0",
      "1|0|0|00|0|0","1|0|0|512|0|0","1|0|0|96|0|0","1|0|0|0|64|0","1|0|0|1|0|0",
      "1|0|0|4|0|0","1|0|0|8|0|0","1|0|0|256|0|0","1|0|0|0|0|1","1|0|0|0|0|4"})
   check(RunReport.decode(prefix+fields)==null,"accepted damaged v3 fields "+fields);
 }
 static void realm(){
  RunReport start=RunReport.start(RunJournal.start(NOW,1,0,0,false,false),null,false);
  RunReport onlyBattle=RunReport.start(RunJournal.start(NOW,2,11,1,false,false),new Battle(0,Battle.SOLO,11,""),false);
  reject(()->start.observe(0,NOTIFY_FAILED));
  RunReport.Fact[] cards={CARD_ACTIVE,CARD_SET,CARD_SKIP},fosters={FOSTER_ACTIVE,FOSTER_SET,FOSTER_SKIP};
  for(RunReport.Fact[] group:new RunReport.Fact[][]{cards,fosters}){
   for(RunReport.Fact fact:group){
    reject(()->onlyBattle.observe(0,fact));
    RunReport received=reload(start.observe(0,fact));
    check(received.observe(0,fact)==received,"duplicate realm receipt");
    for(RunReport.Fact other:group)if(fact!=other){
     reject(()->received.observe(0,other));
     String encoded="3|"+start.journal.encode()+"|-1|0|0|"+(fact.bit|other.bit)+"|0|0";
     check(RunReport.decode(encoded)==null,"conflicting outcomes persisted");
    }
   }
  }
  RunReport r=reload(start.observe(0,CARD_ACTIVE).observe(1,CARD_SET).observe(0,FOSTER_SET)
     .observe(1,FOSTER_SKIP).observe(0,NOTIFY_FAILED));
  facts(r,0,CARD_ACTIVE,FOSTER_SET,NOTIFY_FAILED);facts(r,1,CARD_SET,FOSTER_SKIP);
  ResultRows rows=new ResultRows(r,false);
  row(rows,1,"结界卡","生效中",QUIET,"已挂卡",DONE);
  row(rows,2,"式神寄养","已寄养",DONE,"已跳过",QUIET);
  row(rows,3,"到期提醒","设置失败",CHECK,"未记录",QUIET);
  ResultRows one=new ResultRows(start.observe(1,CARD_SKIP).observe(0,FOSTER_ACTIVE),false);
  row(one,1,"结界卡","未记录",QUIET,"已跳过",QUIET);
  row(one,2,"式神寄养","寄养中",QUIET,"未记录",QUIET);
  RunReport pair=RunReport.start(RunJournal.start(NOW,0,11,1,false,true),new Battle(0,Battle.LOCAL,11,""),true);
  facts(reload(pair.observe(1,CARD_SET).observe(1,FOSTER_ACTIVE)),1,CARD_SET,FOSTER_ACTIVE);
 }
 static void growth(){
  RunReport daily=RunReport.start(RunJournal.start(NOW,1,0,0,false,false),null,false);
  RunReport single=RunReport.start(RunJournal.start(NOW,1,0,0,false,false,1),null,false);
  RunReport battle=RunReport.start(RunJournal.start(NOW,2,11,1,false,false),
     new Battle(0,Battle.LOCAL,11,""),false);
  RunReport.Fact[] growth={GROW_FILLED,GROW_REPLACED,GROW_SKIP};
  for(RunReport.Fact action:growth){
   reject(()->single.observe(1,action));
   for(int i=0;i<2;i++){
    int side=i;
    reject(()->battle.observe(side,action));
    RunReport received=reload(daily.observe(side,action));
    facts(received,side,action);facts(received,1-side);
    check(received.observe(side,action)==received,"duplicate nursery receipt");
    reject(()->received.observe(side,NOTIFY_FAILED));
   }
  }
  for(RunReport.Fact action:new RunReport.Fact[]{GROW_FILLED,GROW_REPLACED}){
   reject(()->daily.observe(0,action).observe(0,GROW_SKIP));
   reject(()->daily.observe(0,GROW_SKIP).observe(0,action));
   check(RunReport.decode("3|"+daily.journal.encode()+"|-1|0|0|0|"+(GROW_SKIP.bit|action.bit)+"|0")==null,
     "conflicting nursery records");
  }
  RunReport both=reload(daily.observe(1,GROW_SKIP).observe(0,GROW_REPLACED).observe(0,GROW_FILLED));
  facts(both,0,GROW_FILLED,GROW_REPLACED);facts(both,1,GROW_SKIP);
  row(new ResultRows(end(both,FAILED,0),false),1,"结界育成","已补空位\n已替换满级",DONE,"已跳过",QUIET);
  row(new ResultRows(single.observe(0,GROW_FILLED),false),1,"结界育成","已补空位",DONE,"未参与",QUIET);
  row(new ResultRows(daily.observe(1,GROW_REPLACED),true),1,"结界育成","未记录",QUIET,"已替换满级",DONE);
  RunReport pair=RunReport.start(RunJournal.start(NOW,0,11,1,false,true),new Battle(0,Battle.LOCAL,11,""),true);
  RunReport full=reload(pair.observe(0,GROW_FILLED).observe(1,GROW_REPLACED).observe(1,GROW_FILLED)
     .observe(1,CARD_SET).observe(0,FOSTER_ACTIVE).observe(0,NOTIFY_FAILED));
  facts(full,0,GROW_FILLED,FOSTER_ACTIVE,NOTIFY_FAILED);
  facts(full,1,GROW_REPLACED,GROW_FILLED,CARD_SET);
  row(new ResultRows(full,false),3,"结界育成","已补空位",DONE,"已补空位\n已替换满级",DONE);
 }
 static void realmIsolation(){
  RunReport daily=RunReport.start(RunJournal.start(NOW,1,0,0,false,false),null,false);
  RunReport solo=RunReport.start(RunJournal.start(NOW,1,0,0,false,false,1),null,false);
  RunReport battle=RunReport.start(RunJournal.start(NOW,2,11,1,false,false),
     new Battle(0,Battle.LOCAL,11,""),false);
  RunReport renewal=RunReport.start(RunJournal.renew(NOW,3,1),null,true);
  RunReport.Fact[] failures={CARD_FAILED,FOSTER_FAILED,GROW_FAILED,REALM_FAILED};
  String[] names={"挂卡异常","寄养异常","育成中断","结界检查异常"};
  check(daily.realmNotice(true)==null,"ordinary run has no warning");
  for(int i=0;i<failures.length;i++){
   RunReport.Fact reason=failures[i];
   reject(()->battle.observe(0,reason));
   reject(()->solo.observe(1,reason));
   reject(()->renewal.observe(0,reason));
   for(int side=0;side<2;side++){
    RunReport failed=reload(daily.observe(side,reason));
    facts(failed,side,reason);facts(failed,1-side);
    check(failed.realmNotice(true).contains(Battle.SIDES[side]+names[i]),"identify phase and actor");
    check(!failed.realmNotice(true).contains("已继续"),"no premature recovery");
    int actor=side;
    for(RunReport.Fact other:failures)if(other!=reason)reject(()->failed.observe(actor,other));
    RunReport stopped=end(failed,FAILED,0);
    check(stopped.summary(false,0).contains("未继续日常"),"hard stop status missing");
    RunReport resumed=reload(failed.observe(side,REALM_RESUMED));
    facts(resumed,side,reason,REALM_RESUMED);facts(resumed,1-side);
    check(!resumed.journal.yard&&!resumed.journal.homeConfirmed(),"a warning cannot advance the journal");
    RunReport completed=end(advance(resumed,YARD,0),COMPLETE,0);
    check(completed.journal.successful()&&completed.needsFullSummary(),"success still shows warnings on home");
    check(completed.summary(false,0).contains("已跳过剩余结界任务"),"summary must disclose skipped work");
    ResultRows rows=new ResultRows(completed,false);
    String warning=names[i]+"\n已继续日常";
    row(rows,1,"结界处理",side==0?warning:"未记录",side==0?CHECK:QUIET,side==1?warning:"未记录",side==1?CHECK:QUIET);
   }
  }
  RunReport unfinished=end(advance(daily,YARD,0).observe(0,CARD_FAILED),FAILED,0);
  check(unfinished.summary(false,0).contains("返回庭院待核对"),"yard receipt cannot prove home after a failed visit");
  row(new ResultRows(unfinished,false),2,"返回庭院","待核对",CHECK,"待核对",CHECK);
  reject(()->daily.observe(0,REALM_RESUMED));
  reject(()->daily.observe(0,CARD_FAILED).observe(1,REALM_RESUMED));
  String prefix="3|"+daily.journal.encode()+"|-1|0|0|";
  check(RunReport.decode(prefix+REALM_RESUMED.bit+"|0|0")==null,"resume with no cause");
  check(RunReport.decode(prefix+(CARD_FAILED.bit|GROW_FAILED.bit)+"|0|0")==null,"multiple failure causes");
  // Recovery after a verified action must not erase that receipt or imply a second action.
  RunReport pair=RunReport.start(RunJournal.start(NOW,0,11,1,true,true),
     new Battle(0,Battle.LOCAL,11,""),true).observe(0,YARD_REWARD).observe(1,YARD_EMPTY);
  pair=advance(pair,YARD,0).observe(0,CARD_ACTIVE).observe(1,CARD_SET).observe(1,CARD_FAILED).observe(1,REALM_RESUMED);
  pair=advance(oneRound(pair),RunJournal.Event.BONUS_OFF,0);
  pair=end(advance(advance(advance(pair,HANA,0),HANA,1),HOME,0),CLOSED,3);
  check(pair.journal.successful()&&pair.journal.returned==1&&pair.journal.hanaComplete(),"normal cleanup still works");
  row(new ResultRows(pair,false),2,"结界卡","生效中",QUIET,"已挂卡",DONE);
  row(new ResultRows(pair,false),3,"结界处理","未记录",QUIET,"挂卡后返回异常\n已继续日常",CHECK);
  RunReport afterSkip=reload(daily.observe(0,CARD_SKIP).observe(0,CARD_FAILED));
  RunReport afterActive=reload(daily.observe(1,FOSTER_ACTIVE).observe(1,FOSTER_FAILED));
  check(afterSkip.realmIssue(0).equals("卡页返回异常"),"skipped card is not an activation");
  check(afterActive.realmIssue(1).equals("寄养页返回异常"),"existing foster is not a new placement");
  RunReport foster=reload(solo.observe(0,FOSTER_SET).observe(0,FOSTER_FAILED));
  row(new ResultRows(foster,false),1,"式神寄养","已寄养",DONE,"未参与",QUIET);
  row(new ResultRows(foster,false),2,"结界处理","寄养后返回异常\n未继续日常",CHECK,"未参与",QUIET);
  RunReport grow=reload(daily.observe(0,GROW_FILLED).observe(0,GROW_FAILED).observe(0,REALM_RESUMED));
  row(new ResultRows(grow,false),1,"结界育成","已补空位",DONE,"未记录",QUIET);
  row(new ResultRows(grow,false),2,"结界处理","育成中断\n已继续日常",CHECK,"未记录",QUIET);
  reject(()->renewal.observe(1,CARD_FAILED));
  reject(()->renewal.observe(1,GROW_FAILED));
  for(RunReport.Fact failure:new RunReport.Fact[]{REALM_FAILED,FOSTER_FAILED}){
   RunReport halted=reload(renewal.observe(1,failure));
   reject(()->halted.observe(1,REALM_RESUMED));
   RunJournal closed=halted.journal.advance(YARD,0).advance(HOME,0).finish(CLOSED);
   reject(()->halted.finish(closed,3));
   check(!end(halted,FAILED,0).summary(false,0).contains("日常"),"renewal cannot switch to daily");
  }
  RunReport ok=end(advance(solo,YARD,0),COMPLETE,0);
  check(!ok.needsFullSummary()&&ok.realmNotice(false)==null,"ordinary success keeps compact summary");
  RunReport reminder=end(advance(solo.observe(0,CARD_ACTIVE).observe(0,NOTIFY_FAILED),YARD,0),COMPLETE,0);
  check(reminder.needsFullSummary()&&reminder.realmNotice(false)==null,"reminder failure is not a realm action error");
 }
 static void renewalCompatibility(){
  // A pre-card notification receipt from the clone. Neither the wire format nor its action may drift.
  String foster="3|2,1,1,0,0,1,0,0,0,CLOSED,123,50331717|-1|0|1|0|65536|3";
  String card="3|2,1,1,0,0,1,0,0,0,CLOSED,123,117440581|-1|0|1|0|8192|3";
  RunReport old=RunReport.decode(foster),next=RunReport.decode(card);
  check(old!=null&&old.encode().equals(foster)&&old.title().equals("分身续寄养"),"original foster receipt");
  check(next!=null&&next.encode().equals(card)&&next.title().equals("分身续挂结界卡"),"missing card renewal receipt");
  check(RunReport.decode(foster.replace("50331717","117440581"))==null,"foster receipt on card renewal");
  check(RunReport.decode(card.replace("117440581","50331717"))==null,"card receipt on foster renewal");
  // Same trigger, but all three configured tasks have receipts on the clone only.
  String all=card.replace("117440581",String.valueOf(117440581|(7<<27)))
     .replace("|8192|","|"+(CARD_SET.bit|FOSTER_ACTIVE.bit|GROW_SKIP.bit)+"|");
  RunReport combined=RunReport.decode(all);
  check(combined!=null&&combined.encode().equals(all)&&combined.title().equals("分身结界检查"),
     "combined realm receipts must persist alongside single-action records");
  check(RunReport.decode(card.replace("117440581",String.valueOf(117440581|(7<<27))))==null,
     "missing foster and growth receipts on a completed check");
 }
 static void renew(int side,int mask,boolean foster){
  RunJournal j=RunJournal.renew(NOW,mask,side,foster);
  RunReport r=reload(RunReport.start(j,null,true));
  check(r.includes(side)&&!r.includes(1-side),"only the renewal target has receipts");
  check(RunReport.decode(j.encode())==null,"renewal needs a detailed record");
  reject(()->r.with(RunJournal.start(NOW,1,0,0,false,true,mask)));
  reject(()->r.with(RunJournal.renew(NOW,mask,side,!foster)));
  if(mask==3)reject(()->r.with(RunJournal.renew(NOW,3,1-side,foster)));
  RunReport.Fact active=foster?FOSTER_ACTIVE:CARD_ACTIVE,set=foster?FOSTER_SET:CARD_SET,skip=foster?FOSTER_SKIP:CARD_SKIP;
  RunReport.Fact failure=foster?FOSTER_FAILED:CARD_FAILED;
  String label=foster?"式神寄养":"结界卡";
  for(RunReport.Fact fact:RunReport.Fact.values()){
   reject(()->r.observe(1-side,fact));
   if(fact!=active&&fact!=set&&fact!=skip&&fact!=failure&&fact!=REALM_FAILED)reject(()->r.observe(side,fact));
  }
  ResultRows pending=new ResultRows(r,true);
  check(pending.rows.size()==1,"renewal only shows its target action");
  row(pending,0,label,side==0?"待确认":"未参与",side==0?WAIT:QUIET,
     side==1?"待确认":"未参与",side==1?WAIT:QUIET);
  RunJournal ready=j.advance(YARD,0).advance(HOME,0);
  RunJournal closed=ready.finish(CLOSED),unclear=ready.finish(CLOSE_UNCLEAR);
  reject(()->r.finish(closed,mask));
  reject(()->r.finish(unclear,0));
  reject(()->r.observe(side,skip).observe(side,NOTIFY_FAILED));
  for(RunReport.Fact issue:new RunReport.Fact[]{failure,REALM_FAILED}){
   RunReport failed=reload(r.realmStopped(side,issue));
   reject(()->failed.observe(side,REALM_RESUMED));
   RunReport stopped=end(failed,FAILED,0);
   check(stopped.realmOutcome(side,false).equals(foster?"请核对寄养状态":"请核对结界卡状态"),"action-specific error");
   check(!stopped.summary(false,0).contains("日常"),"renewal cannot resume daily");
   row(new ResultRows(stopped,false),0,label,side==0?"待核对":"未参与",side==0?CHECK:QUIET,
       side==1?"待核对":"未参与",side==1?CHECK:QUIET);
  }
  for(RunReport.Fact fact:new RunReport.Fact[]{active,set,skip}){
   RunReport received=reload(r.observe(side,fact));
   if(fact!=skip)received=reload(received.observe(side,NOTIFY_FAILED));
   RunReport complete=reload(received.finish(closed,mask));
   check(complete.closed(0)&&complete.closed(1)==(mask==3),"retain actual shutdown mask");
   check(reload(received.finish(unclear,0)).has(side,fact),"receipt survives uncertain shutdown");
   check(end(received.realmStopped(side,failure),FAILED,0).has(side,fact),"receipt survives return failure");
   String text=complete.summary(false,0);
   String result=fact==skip?"已跳过":fact==set?(foster?"已寄养":"已挂卡"):(foster?"寄养中":"生效中");
   check(text.contains(Battle.SIDES[side])&&text.contains(result),"renewal receipt");
   check(!text.contains(foster?"结界卡":"寄养"),"unrelated action");
   check(!text.contains("已完成"),"a checked slot is not proof of a new placement");
   check(text.contains("提醒设置失败")==(fact!=skip),"notification failure");
   check(!text.contains("庭院事务")&&!text.contains("日常")&&!text.contains("副本"),"no daily results on renewal");
   ResultRows table=new ResultRows(complete,false);
   check(table.rows.size()==(fact==skip?1:2),"no unrelated rows");
   ResultRows.Tone tone=fact==set?DONE:QUIET;
   row(table,0,label,side==0?result:"未参与",side==0?tone:QUIET,side==1?result:"未参与",side==1?tone:QUIET);
   if(fact!=skip)check(table.rows.get(1).label.equals("到期提醒"),"reminder shown separately");
  }
 }
 static void realmCheck(int side,int mask,boolean foster,int jobs){
  RunJournal j=RunJournal.renew(NOW,mask,side,foster,jobs);
  RunReport r=reload(RunReport.start(j,null,true));
  check(r.includes(side)&&!r.includes(1-side)&&r.title().equals(Battle.SIDES[side]+"结界检查"),"one target");
  reject(()->r.with(RunJournal.renew(NOW,mask,side,foster)));
  reject(()->r.with(RunJournal.renew(NOW,mask,side,foster,jobs^4)));
  if((jobs&3)==3)reject(()->r.with(RunJournal.renew(NOW,mask,side,!foster,jobs)));
  for(RunReport.Fact fact:RunReport.Fact.values())reject(()->r.observe(1-side,fact));
  for(RunReport.Fact fact:new RunReport.Fact[]{YARD_REWARD,SOLO_STARTED,TEAM_SELECTED,HANA_REWARD,REALM_RESUMED,NOTIFY_FAILED})
   reject(()->r.observe(side,fact));
  RunReport.Fact[] facts={CARD_ACTIVE,FOSTER_SET,GROW_FILLED},issues={CARD_FAILED,FOSTER_FAILED,GROW_FAILED};
  String[] labels={"结界卡","式神寄养","结界育成"},status={"生效中","已寄养","已补空位"};
  String[] outcomes={"请核对结界卡状态","请核对寄养状态","请核对育成状态"};
  RunJournal home=j.advance(YARD,0).advance(HOME,0);
  RunJournal closed=home.finish(CLOSED),unclear=home.finish(CLOSE_UNCLEAR);
  ResultRows pending=new ResultRows(r,true);
  check(pending.rows.size()==Integer.bitCount(jobs),"show only the enabled tasks");
  RunReport received=r;
  int rowIndex=0;
  for(int n=0;n<3;n++){
   RunReport.Fact fact=facts[n],issue=issues[n];
   if((jobs&(1<<n))==0){
    reject(()->r.observe(side,fact));reject(()->r.observe(side,issue));
    continue;
   }
   row(pending,rowIndex++,labels[n],side==0?"待确认":"未参与",side==0?WAIT:QUIET,
       side==1?"待确认":"未参与",side==1?WAIT:QUIET);
   RunReport stopped=end(received.realmStopped(side,issue),FAILED,0);
   check(stopped.realmOutcome(side,false).equals(outcomes[n]),"the failed task may differ from the notification");
   check(!stopped.summary(false,0).contains("日常"),"no daily handoff");
   RunReport partial=r;
   for(int other=0;other<3;other++)if(n!=other&&(jobs&(1<<other))!=0)partial=partial.observe(side,facts[other]);
   RunReport missing=partial;
   check(!missing.renewalReady(),"cannot signal home before all receipts");
   reject(()->missing.with(j.advance(YARD,0)));
   reject(()->missing.finish(closed,mask));reject(()->missing.finish(unclear,0));
   received=reload(received.observe(side,fact));
  }
  check(received.renewalReady(),"complete receipt set before returning home");
  RunReport complete=end(advance(advance(received,YARD,0),HOME,0),CLOSED,mask);
  check(complete.closed(0)&&complete.closed(1)==(mask==3),"login and receipt scopes differ");
  check(reload(received.finish(unclear,0)).journal.status==CLOSE_UNCLEAR,"uncertain shutdown retains receipts");
  String text=complete.summary(false,0);
  ResultRows rows=new ResultRows(complete,false);
  check(rows.rows.size()==pending.rows.size(),"no unrelated results");
  rowIndex=0;
  for(int n=0;n<3;n++){
   check(text.contains(status[n])==((jobs&(1<<n))!=0),"summary includes only enabled results");
   if((jobs&(1<<n))==0)continue;
   ResultRows.Tone tone=n==0?QUIET:DONE;
   row(rows,rowIndex++,labels[n],side==0?status[n]:"未参与",side==0?tone:QUIET,
       side==1?status[n]:"未参与",side==1?tone:QUIET);
  }
  if(jobs==7){
   RunReport both=received.observe(side,GROW_REPLACED).observe(side,NOTIFY_FAILED);
   String summary=reload(both.finish(closed,mask)).summary(false,0);
   check(summary.contains("已补空位")&&summary.contains("已替换满级")&&summary.contains("提醒设置失败"),"combined receipts");
   // A frame can expire after YARD was saved, before Tasks hands over to the home verifier.
   RunReport late=advance(both,YARD,0).realmStopped(side,GROW_FAILED);
   check(!late.renewalReady()&&end(late,FAILED,0).has(side,GROW_FAILED),"preserve failure after the last receipt");
   RunReport stopped=both.realmStopped(side,GROW_FAILED);
   check(both.renewalReady()&&!stopped.renewalReady(),"notification refusal is separate from action failure");
   reject(()->stopped.finish(closed,mask));
   check(end(stopped,FAILED,0).has(side,GROW_REPLACED),"preserve verified changes after failure");
   RunReport skipped=r.observe(side,CARD_SKIP).observe(side,FOSTER_SKIP).observe(side,GROW_SKIP);
   check(reload(skipped.finish(closed,mask)).journal.successful(),"three confirmed skips finish the check");
   reject(()->skipped.observe(side,NOTIFY_FAILED));
  }
 }
 public static void main(String[] args){
  realm();growth();realmIsolation();renewalCompatibility();
  for(boolean foster:new boolean[]{true,false})for(int jobs:new int[]{foster?2:1,3,foster?6:5,7}){
   realmCheck(0,1,foster,jobs);realmCheck(0,3,foster,jobs);realmCheck(1,3,foster,jobs);
  }
  for(boolean foster:new boolean[]{true,false}){renew(0,1,foster);renew(0,3,foster);renew(1,3,foster);}
  for(int first=0;first<2;first++){interruptedYard(first);paired(first);}
  repeatedEvidence();cloneOnly();ownerDaily();compatibility();example();otherDungeons();hanaProof();
  for(int first=0;first<2;first++)for(int level:new int[]{11,20,69,70,74,77})dualSolo(first,level);
  invalidDualSolo();
  System.out.println("RunReport: "+checks+" checks passed");
 }
}
