package dev.y700.duallab;

import java.util.ArrayList;
import java.util.List;

/** A display-only outline, derived from an explicitly started task. Holds no authority to run it. */
final class RunSteps {
 // Titles are fixed, safe for the notification and independent of personal log details.
 enum Notice {
  IDLE("虚拟屏运行中","等待操作"),
  WAIT("等待手动确认","等待确认，请返回助手"),
  LOGGED_IN("已进入庭院","已进入庭院，等待操作"),
  LOGIN_TIMEOUT("登录超时","登录超时，请返回助手查看"),
  LOGIN_STOPPED("登录已停止","登录已停止，请返回助手查看"),
  COMPLETE("任务已完成","任务已完成"),
  STOPPED("任务已停止","任务已停止，请返回助手查看"),
  FAILED("任务未完成","任务未完成，请返回助手查看"),
  PARTIAL("任务部分完成","任务部分完成，请返回助手查看"),
  CHECK("结果待核对","请返回助手核对结果");
  final String home,notification;
  Notice(String home,String notification){this.home=home;this.notification=notification;}
  String title(boolean notify){return notify?notification:home;}
  // Only replace routine messages. Keep connection, action and failure details visible.
  static String idlePreview(Notice last,int mask,boolean writeFailed){
   if(writeFailed||last!=IDLE&&last!=LOGGED_IN&&last!=COMPLETE)return null;
   return mask==3?"本体、分身均待机":mask==1?"本体待机":null;
  }
 }
 enum Stage {
  LOGIN("进入庭院","正在自动登录"), NAMES("核对角色昵称","正在核对角色昵称"),
  DAILY("庭院事务","正在执行日常"), REALM("结界管理","正在检查结界"), PREP("副本备战","正在准备队伍"),
  ROOMS("组队","正在核对房间"), BATTLE("副本挑战","正在挑战副本"),
  LEAVE("退出队伍","正在结束组队"), BONUS("关闭御魂加成","正在关闭御魂加成"),
  HANA("花合战","正在核对花合战"), HOME("返回庭院","正在返回庭院"),
  CLOSE("关闭游戏","正在关闭游戏");
  final String label,active;
  Stage(String label,String active){this.label=label;this.active=active;}
  String title(Battle plan){
   return this==ROOMS&&plan!=null&&(plan.kind==Battle.SOLO||plan.kind==Battle.BOTH)?"正在核对副本":active;
  }
  String running(Battle plan,boolean notification,boolean expired,int done,int total){
   String action=title(plan);
   if(this!=ROOMS&&this!=BATTLE)return action;
   if(expired)return "达到时限，等待本局收尾";
   return notification&&total>0&&total<=999&&done>=0&&done<=total?
    action+" · 已完成 "+done+" / "+total+" 轮":action;
  }
 }
 final String name;
 final Stage[] stages;
 final int rounds,minutes;
 final boolean auto,login,hasBattle;
 RunSteps(String name,Battle battle,int rounds,int minutes,boolean login,boolean daily,boolean hana,boolean close,boolean automatic){
  this(name,battle,rounds,minutes,login,daily,hana,close,automatic,false,false);
 }
 RunSteps(String name,Battle battle,int rounds,int minutes,boolean login,boolean daily,boolean hana,boolean close,
          boolean automatic,boolean realm,boolean renewal){
  this.name=name;this.login=login;this.rounds=rounds;this.minutes=minutes;
  hasBattle=battle!=null;
  auto=hasBattle&&automatic&&battle.autoTeam();
  List<Stage> order=new ArrayList<>();
  if(login)order.add(Stage.LOGIN);
  if(auto||renewal)order.add(Stage.NAMES);
  if(daily&&!renewal)order.add(Stage.DAILY);
  if(daily&&realm)order.add(Stage.REALM);
  if(hasBattle){
   order.add(Stage.PREP);
   if(auto)order.add(Stage.ROOMS);
   order.add(Stage.BATTLE);
   if(auto||daily&&battle.kind==Battle.LOCAL)order.add(Stage.LEAVE);
   if(daily&&battle.orochi())order.add(Stage.BONUS);
  }
  if(daily){
   if(hana)order.add(Stage.HANA);
   order.add(Stage.HOME);
   if(close)order.add(Stage.CLOSE);
  }
  stages=order.toArray(new Stage[0]);
 }
 // Rejoining between rounds is part of battle, not the initial invitation.
 int progress(Stage stage,int round){
  if(stage==null)return login?1:0;
  if(stage==Stage.ROOMS&&(!auto||round>0))stage=Stage.BATTLE;
  return index(stage);
 }
 int index(Stage stage){
  for(int i=0;i<stages.length;i++)if(stages[i]==stage)return i;
  return -1;
 }
 static String time(long ms){
  long s=Math.max(0,ms/1000),m=s/60;
  return (m<10?"0":"")+m+":"+(s%60<10?"0":"")+s%60;
 }
}
