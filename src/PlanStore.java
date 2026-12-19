package dev.y700.duallab;

import android.content.SharedPreferences;
import java.util.*;

/** A private, insertion-ordered list. Each line is an independently checked RunPlan. */
final class PlanStore {
 static final int LIMIT=30;
 private static final String KEY="ordered-v1";
 private static final Object LOCK=new Object();
 private final SharedPreferences db;
 PlanStore(Main a){db=a.getSharedPreferences("run_plans",0);}

 // An unknown or corrupt record may belong to another app version. Never write
 // a filtered list back over it, even when deleting a different, readable plan.
 private static final class Snapshot {
  final List<RunPlan> plans=new ArrayList<>();
  boolean damaged;
 }
 private Snapshot read(){
  Snapshot data=new Snapshot();
  String records;
  try{records=db.getString(KEY,"");}catch(ClassCastException corrupt){records=null;}
  if(records==null||records.length()>LIMIT*(RunPlan.MAX_RECORD+1)){data.damaged=true;return data;}
  if(records.isEmpty())return data;
  Set<String> ids=new HashSet<>(),names=new HashSet<>();
  String[] lines=records.split("\n",LIMIT+1);
  data.damaged=lines.length>LIMIT;
  for(int i=0;i<Math.min(lines.length,LIMIT);i++){
   try{
    RunPlan plan=RunPlan.decode(lines[i]);
    if(ids.contains(plan.id)||names.contains(plan.name)){data.damaged=true;continue;}
    data.plans.add(plan);ids.add(plan.id);names.add(plan.name);
   }catch(IllegalArgumentException corrupt){data.damaged=true;}
  }
  return data;
 }
 List<RunPlan> all(){synchronized(LOCK){return read().plans;}}
 boolean damaged(){synchronized(LOCK){return read().damaged;}}
 private boolean write(List<RunPlan> plans){
  StringBuilder data=new StringBuilder();
  for(RunPlan plan:plans){
   if(data.length()>0)data.append('\n');
   data.append(plan.encode());
  }
  return db.edit().putString(KEY,data.toString()).commit();
 }
 enum Save { OK, DUPLICATE, FULL, DAMAGED, FAILED }
 Save save(RunPlan plan){
  if(plan==null)return Save.FAILED;
  synchronized(LOCK){
   // Snapshot arrays again in case the editor has changed them after construction.
   try{
    plan=plan.withOptions(plan.rounds,plan.minutes,plan.login);
   }catch(IllegalArgumentException invalid){return Save.FAILED;}
   if(plan.requiresPosition())return Save.FAILED;
   Snapshot data=read();
   if(data.damaged)return Save.DAMAGED;
   List<RunPlan> plans=data.plans;
   int replace=-1;
   for(int i=0;i<plans.size();i++){
    RunPlan old=plans.get(i);
    if(old.id.equals(plan.id))replace=i;
    else if(old.name.equals(plan.name))return Save.DUPLICATE;
   }
   if(replace>=0)plans.set(replace,plan);
   else if(plans.size()<LIMIT)plans.add(plan);
   else return Save.FULL;
   return write(plans)?Save.OK:Save.FAILED;
  }
 }
 boolean remove(String id){
  synchronized(LOCK){
   Snapshot data=read();
   return !data.damaged&&data.plans.removeIf(p->p.id.equals(id))&&write(data.plans);
  }
 }
 void clear(){synchronized(LOCK){db.edit().remove(KEY).apply();}}
}
