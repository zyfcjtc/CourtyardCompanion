package dev.y700.duallab;

import static dev.y700.duallab.RunSteps.Stage.*;
import java.util.Arrays;

final class RunStepsTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static void otherDungeons(){
  for(int level=10;level<=77;level++){
   if(!Battle.validLevel(level))continue;
   Battle alone=new Battle(1,Battle.SOLO,level,"");
   RunSteps solo=new RunSteps("单刷",alone,7,4,true,false,false,false,true);
   check(!solo.auto&&Arrays.equals(solo.stages,new RunSteps.Stage[]{LOGIN,PREP,BATTLE}));
   RunSteps both=new RunSteps("双号各自单刷",new Battle(0,Battle.BOTH,level,""),7,4,true,false,false,false,true);
   check(!both.auto&&Arrays.equals(solo.stages,both.stages));
   RunSteps dailyOwner=new RunSteps("本体",new Battle(0,Battle.SOLO,level,""),3,0,true,true,true,true,true);
   check(!dailyOwner.auto&&dailyOwner.index(NAMES)<0&&dailyOwner.index(LEAVE)<0);
   check(dailyOwner.index(DAILY)<dailyOwner.index(PREP)&&dailyOwner.index(HANA)>dailyOwner.index(BATTLE));
   check((dailyOwner.index(BONUS)>=0)==alone.orochi()&&dailyOwner.index(CLOSE)>dailyOwner.index(HOME));
   if(Battle.dungeon(level)==Battle.SPIRIT)continue;
   Battle local=new Battle(1,Battle.LOCAL,level,"");
   RunSteps team=new RunSteps("组队",local,7,4,true,true,true,true,true);
   check(team.auto&&team.index(ROOMS)>=0&&team.index(NAMES)>=0);
   check(team.index(LOGIN)==0&&team.index(LEAVE)>team.index(BATTLE)&&team.index(HANA)>team.index(LEAVE));
   check((team.index(BONUS)>=0)==local.orochi());
   if(!local.orochi()){
    check(Arrays.equals(team.stages,new RunSteps.Stage[]{LOGIN,NAMES,DAILY,PREP,ROOMS,BATTLE,LEAVE,HANA,HOME,CLOSE}));
   }else{
    check(Arrays.equals(team.stages,new RunSteps.Stage[]{LOGIN,NAMES,DAILY,PREP,ROOMS,BATTLE,LEAVE,BONUS,HANA,HOME,CLOSE}));
   }
   RunSteps external=new RunSteps("",new Battle(0,Battle.FRIEND,level,"好友"),7,4,true,false,false,false,true);
   check(!external.auto&&Arrays.equals(external.stages,solo.stages));
  }
 }
 static void displayStatus(){
  Battle pair=new Battle(0,Battle.LOCAL,11,"");
  Battle friend=new Battle(0,Battle.FRIEND,11,"失败的好友");
  Battle solo=new Battle(0,Battle.SOLO,11,"");
  Battle both=new Battle(0,Battle.BOTH,11,"");
  RunSteps path=new RunSteps("已取消",pair,10,0,true,true,true,true,true);
  check(path.progress(null,0)==path.index(NAMES));
  check(path.progress(ROOMS,0)==path.index(ROOMS));
  check(path.progress(ROOMS,1)==path.index(BATTLE));
  for(Battle plan:new Battle[]{friend,solo,both}){
   RunSteps one=new RunSteps("已完成",plan,10,0,true,false,false,false,true);
   check(one.progress(ROOMS,0)==one.index(BATTLE));
  }
  check(ROOMS.title(pair).equals("正在核对房间")&&ROOMS.title(friend).equals(ROOMS.title(pair)));
  check(ROOMS.title(solo).equals("正在核对副本")&&ROOMS.title(both).equals(ROOMS.title(solo)));
  check(BATTLE.running(pair,true,false,2,3).contains("2 / 3"));
  check(BATTLE.running(pair,false,false,2,3).equals(BATTLE.active));
  check(BATTLE.running(pair,true,false,4,3).equals(BATTLE.active));
  check(BATTLE.running(pair,true,true,2,3).contains("达到时限"));
  check(HANA.running(pair,true,true,2,3).equals(HANA.active));
  for(RunSteps.Stage stage:RunSteps.Stage.values())for(boolean notify:new boolean[]{true,false}){
   String text=stage.running(friend,notify,false,2,3);
   check(!text.isEmpty()&&!text.contains(friend.friend)&&!text.contains(path.name));
  }
  for(RunSteps.Notice state:RunSteps.Notice.values()){
   check(!state.home.isEmpty()&&!state.notification.isEmpty());
   check(state.title(true).equals(state.notification)&&state.title(false).equals(state.home));
   if(state!=RunSteps.Notice.COMPLETE)check(!state.notification.equals(RunSteps.Notice.COMPLETE.notification));
   check(RunSteps.Notice.idlePreview(state,0,false)==null&&RunSteps.Notice.idlePreview(state,3,true)==null);
   if(state==RunSteps.Notice.IDLE||state==RunSteps.Notice.LOGGED_IN||state==RunSteps.Notice.COMPLETE){
    check("本体待机".equals(RunSteps.Notice.idlePreview(state,1,false)));
    check("本体、分身均待机".equals(RunSteps.Notice.idlePreview(state,3,false)));
   }else check(RunSteps.Notice.idlePreview(state,1,false)==null&&RunSteps.Notice.idlePreview(state,3,false)==null);
  }
  check(RunSteps.Notice.idlePreview(null,3,false)==null);
 }
 public static void main(String[] args){
  displayStatus();
  otherDungeons();
  Battle pair=new Battle(0,Battle.LOCAL,11,"");
  Battle solo=new Battle(0,Battle.SOLO,11,"");
  RunSteps all=new RunSteps("test",pair,10,2,true,true,true,true,true);
  check(Arrays.equals(all.stages,new RunSteps.Stage[]{LOGIN,NAMES,DAILY,PREP,ROOMS,BATTLE,LEAVE,BONUS,HANA,HOME,CLOSE}));
  RunSteps only=new RunSteps("test",pair,1,0,true,false,false,false,true);
  check(Arrays.equals(only.stages,new RunSteps.Stage[]{LOGIN,NAMES,PREP,ROOMS,BATTLE,LEAVE}));
  check(Arrays.equals(new RunSteps("",null,0,0,true,true,false,false,false).stages,new RunSteps.Stage[]{LOGIN,DAILY,HOME}));
  check(Arrays.equals(new RunSteps("",solo,2,0,false,false,true,true,true).stages,new RunSteps.Stage[]{PREP,BATTLE}));
  for(int i=0;i<32;i++){
   boolean login=(i&1)>0,daily=(i&2)>0,hana=(i&4)>0,close=(i&8)>0,battle=(i&16)>0;
   RunSteps r=new RunSteps("x",battle?pair:null,battle?10:0,0,login,daily,hana,close,true);
   check((r.index(LOGIN)>=0)==login);
   check((r.index(BONUS)>=0)==(daily&&battle));
   check((r.index(HANA)>=0)==(daily&&hana));
   check((r.index(CLOSE)>=0)==(daily&&close));
   check((r.index(HOME)>=0)==daily);
   if(daily&&close)check(r.index(CLOSE)==r.stages.length-1);
   if(daily&&battle&&hana)check(r.index(BONUS)<r.index(HANA));
  }
  check(RunSteps.time(59999).equals("00:59")&&RunSteps.time(3601000).equals("60:01"));
  System.out.println("Task outlines, progress, private notification labels and 32 combinations passed");
 }
}
