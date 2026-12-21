package dev.y700.duallab;

import java.util.ArrayList;
import java.util.List;
import static dev.y700.duallab.RunReport.Fact.*;

/** Project only the participants and receipts of this run. No live slot lookups. */
final class ResultRows {
 enum Tone { DONE, QUIET, WAIT, CHECK }
 static final class Cell {
  final String text;
  final Tone tone;
  Cell(String label,Tone state){text=label;tone=state;}
 }
 static final class Row {
  final String label;
  final Cell main,clone;
  Row(String name,Cell a,Cell b){label=name;main=a;clone=b;}
 }
 private final RunReport report;
 private final RunJournal run;
 private final Cell unknown;
 final List<Row> rows=new ArrayList<>();
 private static Cell done(String text){return new Cell(text,Tone.DONE);}
 private static Cell quiet(String text){return new Cell(text,Tone.QUIET);}
 private static final Cell OUT=quiet("未参与");
 ResultRows(RunReport r,boolean live){
  report=r;run=r.journal;
  unknown=live?new Cell("待确认",Tone.WAIT):new Cell("待核对",Tone.CHECK);
  if(!r.detailed())return;
  if(run.renewal()){realm(live);return;}
  if(r.login)add("自动登录",i->done("已进庭院"));
  if(any(NAMES))add("角色昵称",i->r.has(i,NAMES)?done("已核对"):unknown);
  if(run.mode!=2)add("庭院事务",i->r.has(i,YARD_REWARD)?done("已领奖"):r.has(i,YARD_EMPTY)?quiet("无待办"):unknown);
  if(run.mode!=2)realm(live);
  if(run.total>0){
   add("参战分工",i->!r.participates(i)?OUT:quiet(r.kind==Battle.BOTH?"各自单刷":r.kind==Battle.SOLO?"单刷":i==r.leader?"队长":"队员"));
   if(any(TEAM_SELECTED))add("队伍预设",i->!r.participates(i)?OUT:r.has(i,TEAM_SELECTED)?done("已选队"):quiet("未记录"));
   if(any(GEAR_CURRENT)||any(GEAR_CHANGED))add("换装结果",i->!r.participates(i)?OUT:r.has(i,GEAR_CURRENT)?
     done("已在使用"):r.has(i,GEAR_CHANGED)?done("换装成功"):quiet("未记录"));
   add("副本结算",this::battle);
   if(r.kind==Battle.BOTH&&run.armed>0)add("第 "+run.armed+" 轮",i->soloProgress(i,live));
  }
  if(run.needsBonus())add("御魂加成",i->!r.participates(i)?OUT:r.has(i,BONUS_OFF)?done("确认已关"):unknown);
  if(run.hanaRequested())add("花合战",i->!run.hanaConfirmed(i)?unknown:
    run.chestOpened(i)?done("100/100\n宝箱已开"):new Cell(run.hanaProgress(i)==100?"100/100\n宝箱待核对":run.hanaResult(i),Tone.CHECK));
  if(run.mode!=2)add("返回庭院",i->report.homeVerified()?done("已返回"):unknown);
  if(run.closeRequested())add("关闭游戏",i->r.closed(i)?done("已关闭"):run.status==RunJournal.Status.PARTIAL?quiet("已保留"):unknown);
 }
 private Cell receipt(String result,boolean changed){
  if(result==null)return run.renewal()?unknown:quiet("未记录");
  return changed?done(result):quiet(result);
 }
 private void foster(){
  add("式神寄养",i->receipt(report.fosterResult(i),report.has(i,FOSTER_SET)));
 }
 private void realm(boolean live){
  // Ordinary plans may have no realm rule for one side. Missing evidence is
  // not a skip, nor does it confirm a reminder was scheduled.
  if(run.checksCard()||any(CARD_ACTIVE)||any(CARD_SET)||any(CARD_SKIP))
   add("结界卡",i->receipt(report.cardResult(i),report.has(i,CARD_SET)));
  // Show reminders in execution order. Keep the existing order for daily reports.
  if(run.checksFoster())foster();
  if(run.checksGrowth()||any(GROW_FILLED)||any(GROW_REPLACED)||any(GROW_SKIP))
   add("结界育成",i->receipt(report.growthResult(i),report.has(i,GROW_FILLED)||report.has(i,GROW_REPLACED)));
  if(!run.renewal()&&(any(FOSTER_ACTIVE)||any(FOSTER_SET)||any(FOSTER_SKIP)))foster();
  if(report.realmIssue(0)!=null||report.realmIssue(1)!=null)
   add("结界处理",i->{
    String issue=report.realmIssue(i);
    return issue==null?quiet("未记录"):new Cell(issue+"\n"+report.realmOutcome(i,live),Tone.CHECK);
   });
  if(any(NOTIFY_FAILED))add("到期提醒",i->report.has(i,NOTIFY_FAILED)?new Cell("设置失败",Tone.CHECK):quiet("未记录"));
 }
 // A read-only preview for an empty or pre-upgrade history. No RunHistory or launch token.
 static RunReport example(){
  RunJournal j=RunJournal.start(1,0,11,3,true,true).advance(RunJournal.Event.YARD,0);
  for(int n=1;n<=3;n++)j=j.advance(RunJournal.Event.ARM,n).advance(RunJournal.Event.RETURNED,n);
  j=j.advance(RunJournal.Event.BONUS_OFF,0).recordHana(0,100,true,0)
     .recordHana(1,100,true,0).advance(RunJournal.Event.HOME,0);
  RunReport r=RunReport.start(j,new Battle(0,Battle.LOCAL,11,""),true);
  for(int i=0;i<2;i++)r=r.observe(i,NAMES).observe(i,TEAM_SELECTED).observe(i,BONUS_OFF);
  r=r.observe(0,YARD_REWARD).observe(1,YARD_EMPTY).observe(0,GEAR_CURRENT).observe(1,GEAR_CHANGED)
     .observe(0,HANA_REWARD).observe(1,HANA_EMPTY);
  return r.finish(j.finish(RunJournal.Status.CLOSED),3);
 }
 private boolean any(RunReport.Fact fact){return report.has(0,fact)||report.has(1,fact);}
 private interface Render {Cell at(int side);}
 private void add(String label,Render f){
  rows.add(new Row(label,report.includes(0)?f.at(0):OUT,report.includes(1)?f.at(1):OUT));
 }
 private Cell battle(int i){
  if(!report.participates(i))return OUT;
  int settled=report.settled(i);
  String count=settled+" / "+run.total+" 轮";
  if(report.kind!=Battle.BOTH&&run.armed>settled)return new Cell(count+"\n"+unknown.text,unknown.tone);
  return settled>0?done(count):quiet(count);
 }
 private Cell soloProgress(int i,boolean live){
  if(report.has(i,SOLO_RETURNED))return done("已返回副本");
  if(report.has(i,SOLO_WON))return new Cell(live?"等待返回":"返回待核对",unknown.tone);
  if(report.has(i,SOLO_STARTED))return new Cell(live?"已开战":"结算待核对",unknown.tone);
  return new Cell(live?"等待开战":"未确认开战",unknown.tone);
 }
}
