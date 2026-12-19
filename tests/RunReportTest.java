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
  for(int score:new int[]{-1,0,1,55,99,100}){
   RunJournal h=j.recordHana(0,100,true,100).recordHana(1,score,false,200).advance(HOME,0);
   reject(()->h.finish(CLOSED));
   reject(()->h.finish(COMPLETE));
   RunReport r=RunReport.start(h,null,true).observe(1,HANA_REWARD).observe(0,HANA_EMPTY);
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
 public static void main(String[] args){
  for(int first=0;first<2;first++){interruptedYard(first);paired(first);}
  repeatedEvidence();cloneOnly();ownerDaily();compatibility();example();otherDungeons();hanaProof();
  for(int first=0;first<2;first++)for(int level:new int[]{11,20,69,70,74,77})dualSolo(first,level);
  invalidDualSolo();
  System.out.println("RunReport: "+checks+" checks passed");
 }
}
