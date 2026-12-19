package dev.y700.duallab;

import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import static dev.y700.duallab.Hub.*;
import static dev.y700.duallab.RunSteps.Stage.*;

/** Read-only home card. Reuse the rows throughout a run and stop ticking while hidden. */
final class RunCard {
 final Main a;
 final Hub h;
 final LinearLayout body,rows;
 final TextView title,duration,info,wrap;
 private BattleLimit offered;
 private TextView[] tags,labels,points;
 private RunSteps cached;
 private int active=-1;
 private boolean showingLast,loginOnly;
 private String loginTime(){return "登录用时  "+RunSteps.time(a.auto.window.elapsed(SystemClock.elapsedRealtime()));}
 RunCard(Hub hub){
  h=hub;a=h.a;body=h.tile();rows=h.col();
  if(h.compact)h.pad(body,16,9);
  LinearLayout line=h.row();
  title=h.text("执行进度",16,MINT);title.setTypeface(Typeface.DEFAULT_BOLD);
  duration=h.text("",14,MUTED);
  line.addView(title,h.flex());line.addView(duration);body.addView(line);
  info=h.text("",14,WHITE);body.addView(info);body.addView(rows);
  wrap=h.button("本轮后收尾",EDGE,MINT,()->{
   Tasks task=a.bot;
   if(task!=null&&a.visible&&offered!=null&&task.canWrap(offered)){
    task.requestWrap(offered);
    offer(null);
   }
  });
  body.addView(wrap);offer(null);
  body.setVisibility(View.GONE);
  h.clickable(body,()->{if(a.auto.busy())h.show(Hub.LOG);else h.results();});
 }
 private void offer(BattleLimit value){
  offered=value;
  wrap.setVisibility(value==null?View.GONE:View.VISIBLE);
 }
 private void build(RunSteps path){
  cached=path;active=-1;showingLast=false;
  rows.removeAllViews();
  int size=path.stages.length;
  points=new TextView[size];labels=new TextView[size];tags=new TextView[size];
  for(int i=0;i<size;i++){
   LinearLayout line=h.row();line.setMinimumHeight(h.dp(34));
   points[i]=h.text("",12,MUTED);points[i].setGravity(Gravity.CENTER);
   line.addView(points[i],h.dp(25),h.dp(25));h.gap(line,12);
   labels[i]=h.text(path.stages[i].label,14,WHITE);line.addView(labels[i],h.flex());
   tags[i]=h.text("",13,MUTED);line.addView(tags[i]);rows.addView(line);
  }
 }
 private void showLast(){
  if(showingLast&&!RunHistory.writeFailed())return;
  showingLast=true;cached=null;active=-1;
  RunHistory.Snapshot state=RunHistory.read(a);
  if(state==null){body.setVisibility(View.GONE);return;}
  body.setVisibility(View.VISIBLE);
  rows.removeAllViews();tags=points=labels=null;
  set(title,h.compact?"上次任务":"最近一次日常或刷绘卷");set(duration,"查看结果  ›");
  RunJournal run=state.report.journal;
  if(h.compact&&!state.failed&&run.successful()){
   String summary=run.stamp()+"  ·  "+state.report.title()+"\n"+run.outcome(state.live);
   if(run.limited())summary+="  ·  达到时限";
   if(run.wrapped())summary+="  ·  手动收尾";
   if(run.total>0)summary+="  ·  "+state.report.progress();
   set(info,summary);
  }else set(info,state.summary());
  info.setVisibility(View.VISIBLE);
 }
 void update(){
  Tasks t=a.bot;
  RunSteps path=a.plans.waiting();
  boolean login=path!=null;
  if(!login&&t!=null&&t.running)path=t.steps;
  if(path==null){
   offer(null);
   if(a.auto.busy()){
    if(!loginOnly){loginOnly=true;showingLast=false;cached=null;rows.removeAllViews();tags=points=labels=null;}
    body.setVisibility(View.VISIBLE);
    set(title,"自动登录");set(duration,loginTime());
    set(info,"沿用当前区服，进入庭院后保留游戏会话");
    info.setVisibility(View.VISIBLE);return;
   }
   loginOnly=false;showLast();return;
  }
  loginOnly=false;
  if(path!=cached)build(path);
  offer(!login&&t.canWrap(t.timer)?t.timer:null);
  body.setVisibility(View.VISIBLE);
  int current=login?path.index(LOGIN):path.progress(Main.taskStage(t),t.round);
  if(current!=active&&current>=0&&current<path.stages.length){
   active=current;set(title,"执行进度   "+(current+1)+" / "+path.stages.length);
   for(int i=0;i<tags.length;i++){
    boolean pending=i<current&&path.stages[i]==HANA&&t.hanaPending();
    int color=pending?GOLD:i<current?MINT:i==current?GOLD:MUTED;
    points[i].setBackground(h.ui.shape(i<current?0xff1c4649:i==current?0xff483b30:EDGE,15));
    set(points[i],pending?"!":i<current?"✓":String.valueOf(i+1));points[i].setTextColor(color);
    labels[i].setTextColor(i==current?WHITE:color);
    set(tags[i],pending?"未完成":i<current?"已完成":i==current?"进行中":"待执行");tags[i].setTextColor(color);
   }
  }
  long now=SystemClock.elapsedRealtime();
  set(duration,login?loginTime():"任务用时  "+RunSteps.time(now-t.beganAt));
  String note=login?(path.hasBattle?"登录完成后继续，首轮挑战才开始计时":"自动登录完成后继续"):
   Main.waiting(t)?RunSteps.Notice.WAIT.home:"";
  if(path.hasBattle){
   String detail="已结算 "+(login?0:t.results)+" / "+path.rounds+" 轮";
   if(!login&&t.timer.started())detail+="   ·   挑战 "+RunSteps.time(t.timer.elapsed(now));
   if(path.minutes>0)detail+="   ·   限时 "+path.minutes+" 分钟";
   if(!login&&t.timer.wrapRequested())note="不再续战，按原设置收尾";
   else if(!login&&t.timer.expired(now)&&t.round<path.rounds)note="已到时，不再开新局";
   note=detail+(note.isEmpty()?"":"\n"+note);
  }
  set(info,note);info.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);
 }
}
