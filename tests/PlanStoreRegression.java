package dev.y700.duallab;

import android.content.SharedPreferences;
import java.util.*;
import static dev.y700.duallab.PlanStore.Save.*;

// Isolated host-side preferences for the production PlanStore.
final class Main implements SharedPreferences,SharedPreferences.Editor {
 String value="",pending;
 boolean badType,fail;
 int writes;
 SharedPreferences getSharedPreferences(String name,int mode){
  if(!"run_plans".equals(name)||mode!=0)throw new AssertionError();
  return this;
 }
 public String getString(String key,String fallback){
  if(!"ordered-v1".equals(key))throw new AssertionError();
  if(badType)throw new ClassCastException();
  return value;
 }
 public Editor edit(){return this;}
 public Editor putString(String key,String text){pending=text;return this;}
 public Editor remove(String key){pending="";return this;}
 public boolean commit(){
  writes++;
  if(fail)return false;
  value=pending;badType=false;return true;
 }
 public void apply(){commit();}
}

final class PlanStoreRegression {
 private static final String OLD="UlBMMQADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAxwABTHvvIwxAAIxMTAvyKc";
 private static void check(boolean ok){if(!ok)throw new AssertionError();}
 private static RunPlan plan(String id,String name,int minutes,boolean numbered){
  Battle b=new Battle(0,Battle.LOCAL,11,"");
  return new RunPlan(id,name,b,15,true,true,true,new String[]{"",""},new boolean[]{numbered,false},
    RunPlan.scope(0,1,"","",b),new int[]{numbered?2:0,0},new int[]{numbered?3:0,0},minutes);
 }
 private static RunPlan daily(String id,String name,int mask){
  return RunPlan.dailyOnly(id,name,mask,RunPlan.dailyScope(0,1,"本体","分身",mask));
 }
 private static void readOnly(Main prefs,PlanStore db,String raw,int readable){
  prefs.value=raw;
  int before=prefs.writes;
  check(db.damaged()&&db.all().size()==readable);
  check(db.save(plan("new","新增",90,false))==DAMAGED&&db.save(plan("old","修改",30,true))==DAMAGED);
  check(db.save(daily("daily","日常",3))==DAMAGED);
  check(!db.remove("old")&&prefs.writes==before&&Objects.equals(prefs.value,raw));
 }
 public static void main(String[] args){
  Main prefs=new Main();
  PlanStore db=new PlanStore(prefs);
  check(!db.damaged()&&db.all().isEmpty());
  prefs.value=OLD;
  check(!db.damaged()&&db.all().get(0).requiresPosition());
  check(db.save(db.all().get(0))==FAILED&&prefs.writes==0);
  RunPlan keep=plan("keep","沿用",999,false),pick=plan("pick","换装",20,true);
  check(db.save(keep)==OK&&db.save(pick)==OK);
  check(prefs.value.equals(OLD+"\n"+keep.encode()+"\n"+pick.encode()));
  List<RunPlan> plans=new PlanStore(prefs).all();
  check(plans.size()==3&&plans.get(1).minutes==999&&plans.get(2).minutes==20);
  check(plans.get(2).swap[0]&&plans.get(2).tab[0]==2&&plans.get(2).number[0]==3);
  check(db.save(plan("other","换装",0,false))==DUPLICATE);
  plans.get(2).tab[0]=99;
  check(db.save(plans.get(2))==FAILED&&db.all().get(2).tab[0]==2);
  // Editing a timed battle in place clears its timer, target and teams. Unrelated
  // records, including a legacy record with named teams, remain byte-identical.
  for(int mask:new int[]{3,1}){
   RunPlan daily=daily("pick","只做日常",mask);
   check(db.save(daily)==OK&&db.save(daily("other","只做日常",mask))==DUPLICATE);
   check(prefs.value.equals(OLD+"\n"+keep.encode()+"\n"+daily.encode()));
   RunPlan loaded=new PlanStore(prefs).all().get(2);
   check(loaded.dailyOnly()&&loaded.dailyMask()==mask&&loaded.minutes==0&&loaded.rounds==0);
   check(!loaded.numbered(0)&&!loaded.swap[0]&&!loaded.requiresPosition());
   int writes=prefs.writes;
   loaded.number[1]=3;
   check(db.save(loaded)==FAILED&&writes==prefs.writes);
  }
  check(db.save(pick)==OK&&prefs.value.equals(OLD+"\n"+keep.encode()+"\n"+pick.encode()));
  check(db.save(daily("copy","新的日常",1))==OK&&db.remove("copy"));
  check(db.save(plan("pick","换装",0,true))==OK&&db.all().get(2).minutes==0);
  check(db.remove("keep")&&!db.remove("missing")&&db.all().size()==2);
  prefs.fail=true;
  check(db.save(keep)==FAILED&&!db.remove("old"));
  prefs.fail=false;

  // Never overwrite unreadable lines, duplicate identities, or unsupported storage.
  readOnly(prefs,db,OLD+"\n"+daily("x","日常",3).encode()+"!",1);
  readOnly(prefs,db,OLD+"\ninvalid\n"+keep.encode(),2);
  readOnly(prefs,db,OLD+"\n"+plan("old","不同名字",1,false).encode(),1);
  readOnly(prefs,db,OLD+"\n"+plan("other","test",1,true).encode(),1);
  readOnly(prefs,db,OLD+"\n",1);
  readOnly(prefs,db,String.join("",Collections.nCopies(PlanStore.LIMIT*(RunPlan.MAX_RECORD+1)+1,"x")),0);
  readOnly(prefs,db,null,0);
  prefs.badType=true;
  readOnly(prefs,db,OLD,0);
  db.clear();
  check(!db.damaged()&&db.all().isEmpty());
  for(int i=0;i<PlanStore.LIMIT;i++)check(db.save(plan("p"+i,"方案"+i,i,true))==OK);
  check(!db.damaged()&&db.save(keep)==FULL&&db.all().size()==PlanStore.LIMIT);
  check(db.save(daily("full","日常",1))==FULL&&db.save(daily("p1","方案1",3))==OK);
  check(db.save(plan("other","方案1",30,true))==DUPLICATE);
  check(db.save(plan("p1","改名",100,false))==OK&&db.all().get(1).minutes==100);
  readOnly(prefs,db,OLD+"\n"+prefs.value,PlanStore.LIMIT);
  System.out.println("PlanStore verified legacy, daily-only, timed, corrupt and full lists");
 }
}
