package dev.y700.duallab;
import android.graphics.Point;
import android.os.SystemClock;
import android.util.Log;

/** Courtyard state for exactly one participant. Cross-account handoff stays in Tasks. */
final class DailyLane {
 private static final int LIST=0,CLAIM=1,RESULT=2,DONE=3;
 private static final String[] names={"打开庭院事务","核对日常","等待领取结果","已回庭院"};
 private final Tasks task;
 private final Tasks.Lane lane;
 private final int id;
 private final String who;
 private volatile int state=LIST;
 private int tries,tabTaps;
 private boolean sixChosen,maxConfirmed,fortuneClosed;
 private long fortuneAt,entryRetryAt;
 private int entryX,entryY;
 private boolean entryRetried;
 private final YardDaily yard=new YardDaily();
 private final YardRecovery recovery=new YardRecovery();
 private final TouchTargets.Confirmation note=new TouchTargets.Confirmation();
 DailyLane(Tasks task,Tasks.Lane lane){
  this.task=task;this.lane=lane;id=lane.id;who=lane.who;
 }
 boolean done(){return state==DONE;}
 boolean verified(){return done()&&yard.verified();}
 String progress(){return names[state];}
 String summary(){return yard.summary();}
 void go(int s){
  if(s>state)task.advanced(SystemClock.elapsedRealtime());
  note.reset();entryRetryAt=0;recovery.clear();state=s;tries=0;task.a.note("日常 · "+task.progress());
 }
 void returnedHome(long now){
  if(!task.fresh())return;
  switch(yard.atHome()){
   case RECHECK:go(LIST);return;
   case STOP:task.stop(who+" · 未确认庭院事务结果，已停止");return;
   case FINISHED:
    go(DONE);
    Log.i("DualLab",who+" "+yard.summary()+" 已回庭院");
    task.yardFinished(now);
  }
 }
 // Only retry the courtyard note. Never infer that a missing receipt means
 // the daily action, claim or resource-consuming confirmation was not sent.
 private void checkEntry(long now,Vision v)throws Exception{
  if(entryRetryAt==0)return;
  Point same=v.dailyNote();
  if(same==null||Math.abs(same.x-entryX)>4||Math.abs(same.y-entryY)>4){
   entryRetryAt=0;note.reset();return;
  }
  if(now<entryRetryAt||!task.fresh()||now>=task.deadline)return;
  if(!note.ready(now,CLAIM,0,same.x,same.y))return;
  entryRetryAt=0;entryRetried=true;
  if(lane.tap("YARD_NOTE",same.x,same.y))
   task.a.note(who+" · 庭院事务入口未打开，重试 1/1");
 }
 void step(long now)throws Exception{
  Vision v=task.v;
  if(state==DONE||now>=task.deadline)return;
  if(recovery.expired(now)){task.stop(who+" · 未确认回到庭院，日常已停止");return;}
  // The card result's own close button also matches the generic red X.
  // Only the verified card title, corner and cross may bypass that veto.
  if(state==RESULT&&!recovery.waiting()){
   Point close=v.cardPackClose();
   if(close!=null){lane.tap("关闭万华牌展示",close.x,close.y);return;}
  }
  if(v.blockedBy("I_ACCEPT","AD_CLOSE_RED","UI_BACK_RED")){
   entryRetryAt=0;note.reset();recovery.clear();fortuneAt=0;
   return;
  }
  if(recovery.waiting()){
   if(!recovery.arrived(now,v.recoveryYard()))return;
   if(state==RESULT){returnedHome(now);return;}
   go(LIST);
  }
  if(++tries>24){task.stop(who+"未识别："+names[state]+"，请检查弹窗或皮肤");return;}
  if(state==CLAIM||state==RESULT){
   Point right=v.rightmostSixStar();
   if(right!=null){
    if(!sixChosen&&lane.tap("六星御魂选择最右项",right.x,right.y)){
     sixChosen=true;go(RESULT);lane.after+=550;
    }
    return;
   }
  }
  switch(state){
   case LIST:
    if(v.has("YARD_PAGE"))go(CLAIM);
    else{
     Point entry=v.dailyNote();
     if(entry==null||!task.fresh())note.reset();
     else if(note.ready(now,LIST,0,entry.x,entry.y)&&lane.tap("YARD_NOTE",entry.x,entry.y)){
      go(CLAIM);
      entryX=entry.x;entryY=entry.y;
      if(!entryRetried)entryRetryAt=SystemClock.elapsedRealtime()+5000;
     }
    }
    break;
   case CLAIM:
    if(!v.has("YARD_PAGE")){checkEntry(now,v);break;}
    entryRetryAt=0;
    if(!v.dailyTabLit()){
     Point tab=v.find("YARD_DAILY");
     if(tabTaps<3&&tab!=null&&tab.x<1175&&!v.has("SIX_PROMPT","UI_REWARD","UI_CONFIRM")
         &&lane.click("YARD_DAILY"))tabTaps++;
     break;
    }
    if(v.yardInactive()||v.has("YARD_NO_TASKS")){
     if(!task.observed(id,RunReport.Fact.YARD_EMPTY))return;
     yard.noTasks();go(RESULT);break;
    }
    if(v.yardCanClaim()&&lane.click("YARD_COMPLETE_TASKS")){go(RESULT);lane.after+=1500;}
    break;
   case RESULT:
    // The fortune card covers the receipt. Its own X is distinct from the help and reward buttons.
    Point fortune=v.dailyFortuneClose();
    if(fortune!=null){
     if(!fortuneClosed&&fortuneAt>0&&now>fortuneAt&&now-fortuneAt<=1500&&lane.tap("关闭每日一签",fortune.x,fortune.y)){
      fortuneClosed=true;tries=0;
     }
     fortuneAt=now;
     return;
    }
    fortuneAt=0;
    if(v.has("SIX_PROMPT"))break;
    if(v.maxLevelExtraction()){
     if(!maxConfirmed&&lane.click("MAX_CONFIRM")){maxConfirmed=true;tries=0;lane.after+=600;}
     return;
    }
    Point skip=v.cardPackSkip();
    if(skip!=null){lane.tap("跳过万华牌动画",skip.x,skip.y);return;}
    if(v.dailyYard()){returnedHome(now);return;}
    if(v.has("UI_REWARD")){lane.tap("庭院领奖",640,640);break;}
    if(v.has("YARD_SUCCESS_CLAIMED")&&lane.tap("庭院领取成功",640,687)){
     if(!task.observed(id,RunReport.Fact.YARD_REWARD))return;
     yard.reward();break;
    }
    if(yard.received()&&lane.click("YARD_CLOSE"))break;
    if(v.dailyTabLit()&&tries>=2){
     if(v.yardInactive()||v.has("YARD_NO_TASKS")){
      if(!yard.received()&&!task.observed(id,RunReport.Fact.YARD_EMPTY))return;
      yard.noTasks();
     }
     if(yard.resolved()){
      Point tree=v.courtyardTree();
      if(tree!=null)lane.tap("庭院事务点树返回",tree.x,tree.y);
      else if(tries>=4)lane.click("UI_BACK_YELLOW");
     }
    }
    break;
  }
  if(tries>=8&&task.running&&task.phase==Tasks.DAILY&&recovery.available()&&lane.after<=now){
   Point tree=v.recoveryTree();
   if(recovery.observe(now,tree!=null)&&lane.tap("点树回庭院",tree.x,tree.y)){
    entryRetryAt=0;recovery.tapped(SystemClock.elapsedRealtime());task.a.note(who+" · 正在点树回庭院，重新核对日常");
   }
  }
 }
}
