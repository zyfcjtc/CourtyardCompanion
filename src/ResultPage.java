package dev.y700.duallab;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import static dev.y700.duallab.Hub.*;

/** A local comparison, deliberately separated from the event log and launch controls. */
final class ResultPage {
 private final Hub h;
 private final LinearLayout body;
 private final boolean sample;
 private String rendered;
 private TextView stamp;
 private LinearLayout table,header;
 private final android.graphics.Rect bounds=new android.graphics.Rect();
 void scrollHeader(int y){
  if(header==null||table==null||table.getHeight()==0)return;
  table.getDrawingRect(bounds);
  h.content.offsetDescendantRectToMyCoords(table,bounds);
  int delta=y-bounds.top-header.getTop();
  int last=table.getHeight()-table.getPaddingBottom()-header.getBottom();
  header.setTranslationY(Math.max(0,Math.min(delta,last)));
 }
 ResultPage(Hub hub){
  h=hub;body=h.col();h.content.addView(body);sample=h.example;
  if(sample){
   h.actions.addView(h.button("返回真实记录",EDGE,MINT,h::backFromResults),h.flex());
   draw(ResultRows.example(),false,false);
  }
 }
 void update(){
  if(sample)return;
  RunHistory.Snapshot state=RunHistory.read(h.a);
  String key=state==null?"":state.report.encode()+state.live+state.failed;
  if(!key.equals(rendered)){
   rendered=key;
   if(state==null)draw(null,false,false);
   else draw(state.report,state.live,state.failed);
  }
  if(state!=null){
   RunJournal j=state.report.journal;
   String duration=j.elapsedMs<0?"":"  ·  "+(j.status==RunJournal.Status.ACTIVE&&!state.live?"已记录 ":"用时 ")+
     RunSteps.time(state.live?Math.max(state.elapsed,j.elapsedMs):j.elapsedMs);
   set(stamp,j.stamp()+" 开始"+duration);
  }
 }
 private void draw(RunReport report,boolean live,boolean failed){
  body.removeAllViews();stamp=null;table=header=null;
  if(report==null){
   unavailable("暂时没有任务结果","执行一次日常或刷绘卷后，这里会按账号显示结果。");return;
  }
  RunJournal j=report.journal;
  LinearLayout top=h.tile();body.addView(top);h.gap(body,14);
  if(sample)top.addView(h.text("模拟数据  ·  未执行游戏",15,GOLD));
  else{
   stamp=h.text("",14,MUTED);
   top.addView(stamp);
  }
  boolean success=j.successful();
  top.addView(h.text(report.title()+"  ·  "+j.outcome(live),21,success||live?MINT:GOLD));
  if(j.total>0){
   String scope=report.kind==Battle.LOCAL?"全队":"";
   String reason=j.wrapped()?"  ·  手动收尾":j.limited()?"  ·  达到时限":"";
   top.addView(h.text(scope+report.progress()+reason,16,WHITE));

  }
  if(failed)top.addView(h.text("进度写入失败，请核对游戏内结果。",14,ROSE));
  if(!report.detailed()){
   if(j.mode!=2)top.addView(h.text(j.yard?"庭院事务已核对":"庭院事务待核对",14,MUTED));
   unavailable("旧版记录","这次只保存了任务总计。下次执行日常或刷绘卷后，可按账号查看结果。");
   return;
  }
  table=h.tile();body.addView(table);
  if(h.compact)h.pad(table,10,10);
  line(report,sample?"模拟数据":"执行项目",new ResultRows.Cell("本体",ResultRows.Tone.DONE),
    new ResultRows.Cell("分身",ResultRows.Tone.DONE),true);
  for(ResultRows.Row row:new ResultRows(report,live).rows){
   View rule=new View(h.a);rule.setBackgroundColor(EDGE);table.addView(rule,-1,1);
   line(report,row.label,row.main,row.clone,false);
  }
  h.gap(body,10);
  if(j.mode!=2)body.addView(h.text("庭院事务只记录游戏显示的领取结果，无法逐项确认签到、友情等。",13,MUTED));
  if(j.status==RunJournal.Status.PARTIAL)body.addView(h.text(j.dailyMask()==1?"确认开启 100 点宝箱后，花合战才算完成。":"两个账号都确认开启 100 点宝箱后，花合战才算完成。",14,GOLD));
  else if(!live&&!success)body.addView(h.text("请核对未确认的项目。助手不会自动重试。",14,GOLD));
 }
 private void unavailable(String label,String message){
  LinearLayout hint=h.tile();hint.addView(h.text(label,17,WHITE));hint.addView(h.text(message,14,MUTED));
  if(h.ui.hasPair()){
   h.gap(hint,10);hint.addView(h.button("查看双号示例",EDGE,MINT,()->h.showExample(true)));
  }
  body.addView(hint);
 }
 private void line(RunReport report,String name,ResultRows.Cell owner,ResultRows.Cell clone,boolean heading){
  LinearLayout line=h.row();line.setBaselineAligned(false);line.setMinimumHeight(h.dp(h.compact?49:53));
  if(heading){
   header=line;header.setBackgroundColor(SURFACE);header.setTranslationZ(h.dp(1));
   header.setMinimumHeight(h.dp(45));
   header.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->scrollHeader(h.scroll.getScrollY()));
  }
  line.addView(h.text(name,heading?14:15,heading?(sample?GOLD:MUTED):WHITE),new LinearLayout.LayoutParams(0,-2,1.05f));
  String description=name;
  for(int side=0;side<2;side++){
   if(!report.includes(side))continue;
   ResultRows.Cell cell=side==0?owner:clone;
   if(!heading)description+="，"+Battle.SIDES[side]+cell.text;
   int color=cell.tone==ResultRows.Tone.CHECK?GOLD:cell.tone==ResultRows.Tone.DONE?MINT:MUTED;
   TextView v=h.text(cell.text,heading?17:15,color);
   v.setGravity(Gravity.CENTER);
   if(heading)v.setTypeface(Typeface.DEFAULT_BOLD);
   line.addView(v,new LinearLayout.LayoutParams(0,-2,1.25f));
  }
  if(!heading)line.setContentDescription(description);
  table.addView(line);
 }
}
