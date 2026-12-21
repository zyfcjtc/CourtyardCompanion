package dev.y700.duallab;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.*;

/** Plan validation, storage and the one-use foreground login continuation. */
final class PlanManager {
 final Main a;
 final PlanStore db;
 PlanManager(Main a){this.a=a;db=new PlanStore(a);}
 int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
 LinearLayout row(boolean vertical){
  LinearLayout l=new LinearLayout(a);l.setOrientation(vertical?1:0);
  if(!vertical)l.setGravity(Gravity.CENTER_VERTICAL);return l;
 }
 void space(LinearLayout l,int n){l.addView(new Space(a),dp(n),dp(n));}
 GradientDrawable shape(int color,int r){
  GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;
 }
 TextView tx(String s,int size,int color){
  TextView v=new TextView(a);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(3),0,dp(3));
  if(size>=17)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
 }
 void toast(String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
 boolean blocked(){return a.disposed||a.closing||a.retiring||a.opening||a.auto.busy()||a.login.busy()||a.bot!=null&&a.bot.running||a.testing&&a.active;}
 String scope(Battle p){
  int l=a.slots[0].user,r=a.slots[1].user;
  return RunPlan.scope(l,r,a.dashboard.alias(l),a.dashboard.alias(r),p);
 }
 String dailyScope(int mask){
  int l=a.slots[0].user,r=a.slots[1].user;
  return RunPlan.dailyScope(l,r,a.dashboard.alias(l),a.dashboard.alias(r),mask);
 }
 String modeHint(Battle p){
  if(p.autoTeam())return "两个账号需互为游戏好友。"+Battle.SIDES[p.leader]+"按昵称邀请"+Battle.SIDES[1-p.leader]+"。";
  if(p.kind==Battle.BOTH)return "确认副本后各自开战，共用限时。两边都完成后才开始下一轮。";
  if(p.kind==Battle.SOLO)return "确认副本后自动开战，无法确认时停止。";
  return "手动邀请队友并确认开战。";
 }
 String role(Battle p,int side){
  if(p.kind==Battle.SOLO||p.kind==Battle.BOTH)return "单刷";
  return side==p.leader?"队长":"队员";
 }
 int taskMask(){
  Instances list=a.dashboard.current;
  return a.bridge==null||list==null?0:list.taskMask(a.slots[0].user,a.slots[1].user);
 }
 boolean hasOwner(){return taskMask()!=0;}
 boolean hasPair(){return taskMask()==3;}
 boolean available(Battle b){return b.ownerSolo()?hasOwner():hasPair();}
 boolean available(RunPlan p){
  return p.dailyOnly()?(taskMask()&p.dailyMask())==p.dailyMask():available(p.battle);
 }
 String invalid(RunPlan p){
  if(!hasOwner())return "请先检测本体";
  if(!available(p))return a.dashboard.current.clones.length>0?"请在设置中开启「使用分身」":"需要可用的阴阳师分身";
  if(p.dailyOnly())return p.scope.equals(dailyScope(p.dailyMask()))?null:"实例或角色已变化，请重新编辑日常方案";
  if(!p.scope.equals(scope(p.battle)))return "实例或角色已变化，请编辑并重新选择队伍";
  if(p.requiresPosition())return "旧方案需重新设置队伍。请点「编辑」填写分组和队伍编号。";
  return null;
 }
 private RunPlan find(String id){
  for(RunPlan p:db.all())if(p.id.equals(id))return p;
  return null;
 }
 private boolean unchanged(RunPlan plan){
  RunPlan current=find(plan.id);
  return current!=null&&current.encode().equals(plan.encode());
 }
 int open(){return (a.slots[0].id>0?1:0)|(a.slots[1].id>0?2:0);}
 boolean start(RunPlan p,int rounds,int minutes,boolean hana,boolean closeGames,boolean dark,boolean quick,int dailyMask){
  if(a.loadingResources){a.note("正在读取本机资源，请稍后重试");return false;}
  if(!a.visible||a.isFinishing()||a.isDestroyed()||blocked()||!a.canAutomate()||
     !a.templates||!hasOwner()){
   a.note("请在前台连接服务并结束其他操作，任务未启动");return false;
  }
  boolean dailyOnly=p==null||p.dailyOnly();
  boolean validLimits=dailyOnly?rounds==(p==null?1:0)&&minutes==0:rounds>=1&&rounds<=999&&minutes>=0&&minutes<=999;
  if(!validLimits||dailyMask!=(p==null?taskMask():p.dailyMask())||quick&&(p==null||p.daily)||
     (hana||closeGames)&&p!=null&&!p.daily){
   a.note("运行设置不适用于当前任务");return false;
  }
  boolean panel=dailyOnly?dailyMask==3:p.battle.autoTeam();
  if(dark&&(!panel||!a.panelRun.tested()||!a.panelRun.fullScreen())){
   a.note("关屏运行需要通过自检并保持全屏");return false;
  }
  if(p!=null){
   String issue=invalid(p);
   if(issue!=null){a.note(issue);return false;}
   if(!quick&&!unchanged(p)){a.note("方案已变化，请重新选择");return false;}
   p=RunPlan.decode(p.encode());
  }
  return begin(p,rounds,minutes,hana,closeGames,dark,quick,dailyMask,null);
 }
 // A consumed notification authorizes the enabled realm jobs on one account. Resolve its
 // snapshot before the process probe, then again immediately before login.
 RunPlan renewable(RealmDue request){
  if(request==null||!request.posted||!a.visible||!a.hasWindowFocus()||
     a.isFinishing()||a.isDestroyed()||blocked()||a.active||open()!=0||!a.canAutomate()||
     !a.templates||a.bridge==null||!a.bridge.isBinderAlive())return null;
  RunPlan p=find(request.planId);
  return request.authorizes(p)&&invalid(p)==null?p:null;
 }
 boolean renew(RealmDue request){
  RunPlan p=renewable(request);
  if(p==null){a.note("方案或运行条件已变化，未启动结界任务");return false;}
  return begin(p,0,0,false,true,false,false,p.dailyMask(),request);
 }
 private boolean begin(RunPlan p,int rounds,int minutes,boolean hana,boolean closeGames,boolean dark,
                       boolean quick,int dailyMask,RealmDue renewal){
  // Worker callbacks from a stopped plan retain their own object and cannot
  // mutate the new plan, even if their generation numbers happen to match.
  Tasks task=new Tasks(a);
  a.bot=task;
  Approval approval=new Approval(p,rounds,task.generation,hana,closeGames,minutes,quick,dailyMask,renewal);
  PlannedStart continuation=new PlannedStart(task,approval,dark);
  a.auto.start(approval.participants(),continuation,renewal!=null);
  return a.auto.busy()&&a.auto.then==continuation;
 }
 private final class PlannedStart implements Runnable {
  final Tasks task;final Approval approval;final boolean dark;
  PlannedStart(Tasks t,Approval approval,boolean dark){this.task=t;this.approval=approval;this.dark=dark;}
  public void run(){launch(task,approval,dark);}
 }
 boolean wantsPanel(){
  if(waiting()==null)return false;
  PlannedStart pending=(PlannedStart)a.auto.then;
  return pending.dark&&pending.approval.foreground==a.panelRun.foreground();
 }
 RunSteps waiting(){
  return a.auto.busy()&&a.auto.then instanceof PlannedStart?((PlannedStart)a.auto.then).approval.steps:null;
 }
 private void launch(Tasks t,Approval approval,boolean dark){
  int before=t.generation;
  t.launch(approval);
  if(dark&&t.running&&t.generation==before+1)a.panelRun.request(t,approval.foreground);
 }
 private boolean unchanged(RunPlan p,boolean once){
  if(invalid(p)!=null)return false;
  return once||unchanged(p);
 }
 // Created only by an explicit foreground start. Never persisted.
 // AutoEntry owns the sole continuation. Stopping a task invalidates its generation.
 final class Approval {
  final int foreground=a.panelRun.foreground();
  final RealmDue renewal;
  private final Object service=a.bridge;
  final RunPlan plan; // null selects the built-in daily shortcut
  private final int user0=a.slots[0].user,user1=a.slots[1].user;
  final int rounds,minutes,dailyMask;
  final boolean hana,closeGames,once;
  final RunSteps steps;
  private final int generation;
  private boolean used;
  private Approval(RunPlan plan,int rounds,int generation,boolean hana,boolean closeGames,int minutes,boolean once,int dailyMask,RealmDue renewal){
   this.renewal=renewal;this.plan=plan;this.rounds=rounds;this.generation=generation;
   this.dailyMask=dailyMask;
   boolean daily=dailyMask!=0;
   this.hana=daily&&hana;this.closeGames=daily&&closeGames;this.minutes=minutes;this.once=once;
   String title=renewal!=null?renewal.title():plan!=null?plan.name:dailyMask==1?"本体日常":"双号日常";
   steps=new RunSteps(title,plan==null||renewal!=null?null:plan.battle,
      plan==null?0:rounds,minutes,true,daily,this.hana,this.closeGames,true,plan!=null&&plan.realm.enabled(),renewal!=null);
  }
  int participants(){return renewal!=null||plan==null||plan.dailyOnly()?dailyMask:plan.battle.mask;}
  synchronized boolean consume(Tasks t){
   if(used)return false;
   used=true;
   int required=participants();
   if(a.bot!=t||generation!=t.generation||a.isFinishing()||a.isDestroyed()||blocked()||!a.canAutomate()||
     !a.active||a.bridge==null||!a.templates||
     renewal!=null&&(a.bridge!=service||!a.bridge.isBinderAlive()||!renewal.authorizes(plan))||
     !hasOwner()||dailyMask==3&&!hasPair()||a.slots[0].user!=user0||a.slots[1].user!=user1||
     (open()&required)!=required||plan!=null&&!unchanged(plan,once)){
    a.note("运行条件已变化，未启动任务。请重新选择");return false;
   }
   return true;
  }
 }

 boolean current(RunPlan plan){return plan==null||unchanged(plan);}

 // Capture identity when editing begins. Never silently rebind a draft to new users.
 final class EditorSession {
  final RunPlan original;
  private RunPlan expected;
  final boolean duplicate,quick,paired=hasPair();
  final int owner=a.slots[0].user,clone=a.slots[1].user;
  final Object service=a.bridge;
  final String ownerAlias=a.dashboard.alias(owner),cloneAlias=a.dashboard.alias(clone);
  EditorSession(RunPlan plan,boolean copy,boolean once){expected=original=plan;duplicate=copy;quick=once;}
  void check(){
   if(!a.visible||a.isFinishing()||!a.hasWindowFocus()||blocked())
    throw new IllegalArgumentException("请先结束当前操作");
   if(!hasOwner()||a.bridge!=service||!a.bridge.isBinderAlive()||paired!=hasPair()||
      a.slots[0].user!=owner||a.slots[1].user!=clone||
      !ownerAlias.equals(a.dashboard.alias(owner))||!cloneAlias.equals(a.dashboard.alias(clone)))
    throw new IllegalArgumentException("游戏实例或备注已变化，请重新打开方案");
   if(!current(expected))throw new IllegalArgumentException("方案已变化，请重新编辑");
  }
  void store(RunPlan saved){
   check();
   String issue=invalid(saved);
   if(issue!=null)throw new IllegalArgumentException(issue);
   if(quick)return;
   switch(db.save(saved)){
    case OK:
     if(expected!=null&&expected.id.equals(saved.id)&&!expected.encode().equals(saved.encode()))
      RealmReminders.cancel(a,saved.id);
     expected=saved;a.hub.planSaved(saved.id);return;
    case DUPLICATE:throw new IllegalArgumentException("已有同名方案，请换个名称");
    case FULL:throw new IllegalArgumentException("最多可保存 "+PlanStore.LIMIT+" 个方案");
    case DAMAGED:throw new IllegalArgumentException("原方案存在损坏，已保留原记录");
    default:throw new IllegalArgumentException("未能保存方案，请重试");
   }
  }
 }
}
