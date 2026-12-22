package dev.y700.duallab;

import java.util.Arrays;

public final class RealmEngineTest {
 private static int count;
 static void check(boolean b){if(!b)throw new AssertionError("realm check "+(count+1));count++;}
 public static void main(String[] args){
  RealmOptions.Rule rank=new RealmOptions.Rule(0,4,false),yieldRule=new RealmOptions.Rule(0,4,true);
  RealmOptions.Side both=new RealmOptions.Side(rank,yieldRule,RealmOptions.PEER_FIRST);
  RealmOptions options=new RealmOptions(both,both,true);
  check(Arrays.equals(new RealmEngine(options,-1).jobs,new int[]{0,1,2,3}));
  check(Arrays.equals(new RealmEngine(options,1).jobs,new int[]{1,3}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(both,RealmOptions.Side.OFF,false),-1).jobs,new int[]{0,2}));
  check(new RealmEngine(RealmOptions.OFF,-1).jobs.length==0);
  try{new RealmEngine(RealmOptions.OFF,1);throw new AssertionError();}catch(IllegalArgumentException ok){count++;}
  check(RealmEngine.score(rank,0,6,5)>RealmEngine.score(rank,0,5,9));
  check(RealmEngine.score(yieldRule,0,5,9)>RealmEngine.score(yieldRule,0,6,5));
  check(RealmEngine.score(rank,0,4,3)>RealmEngine.score(rank,1,6,20));
  for(int k=0;k<=3;k++){
   RealmOptions.Rule r=new RealmOptions.Rule(k,5,true);
   check(RealmEngine.score(r,k%2,4,12)==-1);
   check(RealmEngine.score(r,k%2,5,-1)==-1);
   check(RealmEngine.score(r,k%2,5,15)>0);
   check((RealmEngine.score(r,1-k%2,5,15)<0)==(k>=2));
  }
  check(!RealmEngine.accepts(0,"甲","乙","丙",false));
  check(!RealmEngine.accepts(0,"甲","乙","丙",true));
  check(RealmEngine.accepts(0,"甲","乙","乙",false));
  check(!RealmEngine.accepts(1,"甲","乙","丙",false));
  check(RealmEngine.accepts(1,"甲","乙","丙",true));
  check(RealmEngine.accepts(2,"甲",null,"丙",false));
  check(!RealmEngine.accepts(2,"甲",null,"",false));
  check(!RealmEngine.accepts(2,"甲",null,"甲",false));
  RealmOptions.Rule limit=new RealmOptions.Rule(1,4,true,61,24);
  check(RealmEngine.score(limit,0,6,60)<0);
  check(RealmEngine.score(limit,1,6,23)<0);
  check(RealmEngine.score(limit,1,4,24)>RealmEngine.score(limit,0,6,999));
  check(RealmEngine.score(limit,0,4,61)>0);
  RealmOptions.Side grow=new RealmOptions.Side(rank,limit,RealmOptions.FRIENDS,0,0,true,true,1,true,true);
  RealmOptions.Side fill=new RealmOptions.Side(null,null,0,0,0,false,false,6,true,false);
  check(Arrays.equals(new RealmEngine(new RealmOptions(grow,grow,3),-1).jobs,new int[]{0,1,2,4,3,5}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(fill,grow,2),-1).jobs,new int[]{1,3,5,4}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(fill,both,2),-1).jobs,new int[]{1,3,4}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(grow,both,3),-1).jobs,new int[]{0,1,2,4,3}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(both,grow,3),-1).jobs,new int[]{0,1,2,3,5}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(fill,fill,0),-1).jobs,new int[]{4,5}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(grow,RealmOptions.Side.OFF,1),-1).jobs,new int[]{0,2,4}));
  check(Arrays.equals(new RealmEngine(new RealmOptions(grow,grow,1),0).jobs,new int[]{0,2,4}));
  for(int side=0;side<2;side++){
   RealmOptions all=new RealmOptions(grow,grow,3);
   for(boolean source:new boolean[]{true,false}){
    check(Arrays.equals(new RealmEngine(all,side,source).jobs,new int[]{side,side+2,side+4}));
    RealmOptions.Side subset=new RealmOptions.Side(source?null:rank,source?limit:null,
      RealmOptions.FRIENDS,0,0,false,false,1,false,true);
    RealmOptions paired=new RealmOptions(side==0?subset:grow,side==0?grow:subset,1<<side);
    check(Arrays.equals(new RealmEngine(paired,side,source).jobs,new int[]{source?side+2:side,side+4}));
    try{new RealmEngine(paired,side,!source);throw new AssertionError("inactive reminder source");}
    catch(IllegalArgumentException expected){count++;}
    try{new RealmEngine(paired,1-side,source);throw new AssertionError("other account has reminders disabled");}
    catch(IllegalArgumentException expected){count++;}
   }
  }
  RealmOptions.Side fosterOnly=new RealmOptions.Side(null,rank,RealmOptions.FRIENDS);
  try{new RealmEngine(new RealmOptions(fosterOnly,both,true),0,false);throw new AssertionError();}
  catch(IllegalArgumentException expected){count++;}
  RealmEngine.Proof p=new RealmEngine.Proof();
  check(!p.same("A",10,10,100));
  check(!p.same("A",10,10,100));
  check(!p.same("A",15,10,200));
  check(!p.same("B",15,10,300));
  check(!p.same("B",15,10,1951));
  check(p.same("B",19,6,3601));
  check(!p.same("A",10,10,4000));
  p.clear();check(!p.same("A",10,10,4100));
  check(!p.timer(true,21601,4600));
  check(!p.timer(true,21600,4800));
  check(!p.timer(true,21590,5300));
  check(p.timer(true,21589,5800));
  check(!p.timer(false,0,6000));
  check(!p.timer(false,32705,6150));
  check(!p.timer(false,32706,6200));
  check(p.timer(false,32705,7000));
  RealmEngine.Commit c=new RealmEngine.Commit();
  check(!c.mayConfirm()&&!c.mayReport(true));
  check(c.maySend());c.sent();
  check(!c.maySend()&&c.mayConfirm()&&!c.mayReport(false));
  c.confirmed();check(!c.mayConfirm()&&!c.maySend()&&c.mayReport(true));
  RunSteps normal=new RunSteps("日常",null,0,0,true,true,true,true,true,true,false);
  check(normal.index(RunSteps.Stage.REALM)==normal.index(RunSteps.Stage.DAILY)+1);
  RunSteps renew=new RunSteps("分身结界检查",null,0,0,true,true,false,true,true,true,true);
  check(Arrays.equals(renew.stages,new RunSteps.Stage[]{RunSteps.Stage.LOGIN,RunSteps.Stage.NAMES,RunSteps.Stage.REALM,RunSteps.Stage.HOME,RunSteps.Stage.CLOSE}));
  System.out.println("RealmEngineTest "+count+" checks passed");
 }
}
