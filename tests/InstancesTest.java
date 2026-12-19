package dev.y700.duallab;
import java.util.*;
class InstancesTest {
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 static String row(int id,String type,int parent){
  return "1: id="+id+", name=Example, type="+type+", flags=INITIALIZED|PROFILE (parentId="+parent+") (running) (visible)\n";
 }
 static void cloneToggle(){
  Instances all=new Instances("10,1,12,13,14,15,16");
  int[] prior=all.order(16);
  Instances single=all.withClones(false);
  // The system picker still needs the detected profiles while the UI uses only the owner.
  check(!single.useClones&&Arrays.equals(single.clones,new int[]{12,13,14,15,16}));
  check(Arrays.equals(single.order(16),new int[]{10,-1,-1,-1,-1}));
  check(single.taskMask(10,16)==1&&single.taskMask(11,16)==0);
  for(boolean test:new boolean[]{false,true}){
   check(single.canLaunch(single.order(16),1,test));
   for(int mask=2;mask<(1<<Instances.LIMIT);mask++)check(!single.canLaunch(prior,mask,test));
  }
  Instances restored=single.withClones(true);
  check(restored.useClones&&Arrays.equals(restored.order(16),prior));
  check(restored.taskMask(10,16)==3&&restored.canLaunch(prior,3,true)&&restored.canLaunch(prior,5,false));
  check(!single.useClones&&all.useClones);
  for(String raw:new String[]{"10,1","10,0,12"}){
   Instances unavailable=new Instances(raw).withClones(true);
   check(!unavailable.useClones&&unavailable.order(16)[1]==-1&&!unavailable.canLaunch(prior,3,false));
  }
 }
 static void boundaries(){
  for(String bad:new String[]{null,"","10","-1,1","0,2","0,1,","0,1,0","10,1,10","0,1,-1","0,1,900,900"}){
   try{new Instances(bad);throw new AssertionError("accepted bad inventory");}
   catch(IllegalArgumentException expected){}
  }
  Instances missing=new Instances("10,0,12");
  check(Arrays.equals(missing.order(12),new int[]{-1,-1,-1,-1,-1}));
  check(!missing.contains(10)&&!missing.contains(12)&&missing.clones.length==0);
  Instances owner=new Instances("10,1"),both=new Instances("10,1,12,13");
  int[] single=owner.order(12),pair=both.order(999);
  check(Arrays.equals(single,new int[]{10,-1,-1,-1,-1}));
  check(Arrays.equals(pair,new int[]{10,12,13,-1,-1}));
  check(owner.taskMask(10,12)==1&&owner.taskMask(10,-1)==1);
  check(missing.taskMask(10,12)==0&&both.taskMask(11,12)==0);
  check(both.taskMask(10,10)==1&&both.taskMask(10,999)==1&&both.taskMask(10,13)==3);
  for(boolean test:new boolean[]{true,false}){
   check(!missing.canLaunch(pair,1,test)&&!missing.canLaunch(pair,2,test));
   check(!owner.canLaunch(pair,3,test)&&owner.canLaunch(single,1,test)&&!owner.canLaunch(single,2,test));
   check(!both.canLaunch(single,3,test)&&both.canLaunch(pair,3,test));
   check(!both.canLaunch(new int[]{10,10,-1,-1,-1},3,test));
   check(!both.canLaunch(new int[]{0,12,-1,-1,-1},3,test));
   check(!both.canLaunch(pair,0,test)&&!both.canLaunch(pair,-1,test)&&!both.canLaunch(pair,32,test));
   check(both.canLaunch(pair,1,test)==!test&&both.canLaunch(pair,2,test)==!test);
   check(both.canLaunch(pair,5,test)==!test&&both.canLaunch(pair,7,test)==!test);
  }
  check(!both.canLaunch(new int[]{10,12,12,-1,-1},7,false));
  Object service=new Object(),replacement=new Object();
  Instances.Scan old=new Instances.Scan(3,service),fresh=new Instances.Scan(4,service);
  check(!old.current(4,service,true)&&fresh.current(4,service,true));
  check(!fresh.current(4,replacement,true)&&!fresh.current(4,null,true));
  check(!fresh.current(4,service,false)&&!fresh.current(5,service,true));
 }
 public static void main(String[] args){
  boundaries();cloneToggle();
  String sample="0: id=10, name=Owner, type=full.SYSTEM, flags=FULL|INITIALIZED (running)\n"+
   row(12,"profile.CLONE",10)+row(13,"android.os.usertype.profile.CLONE",10)+row(14,"profile.MANAGED",10)+
   row(15,"profile.PRIVATE",10)+row(16,"profile.CLONE",11)+row(17,"vendor.profile.DUAL_APP",10)+
   row(18,"profile.CLONE",10).replace("PROFILE (","PROFILE|QUIET_MODE (")+row(12,"profile.CLONE",10)+
   row(19,"profile.CLONE",10).replace("(parentId=10)","")+row(20,"full.SECONDARY",10);
  check(Arrays.equals(Instances.profiles(10,sample),new int[]{10,12,13,17}));
  check(Arrays.equals(Instances.profiles(10,"unsupported"),new int[]{10}));
  String valid=Instances.GAME+"/.Example";
  check(valid.equals(Instances.launcher("activity:\n"+valid+"\n")));
  check(null==Instances.launcher("x"+valid));
  check(null==Instances.launcher(valid+"  --user 2"));
  check(null==Instances.launcher(valid+"\n"+valid+"Second"));
  Instances a=new Instances("10,1,12,13,17");
  check(Arrays.equals(a.order(13),new int[]{10,13,12,17,-1}));
  check(Arrays.equals(a.order(10),new int[]{10,12,13,17,-1}));
  check(Arrays.equals(new Instances("10,0,12").order(-1),new int[]{-1,-1,-1,-1,-1}));
  check(Arrays.equals(new Instances("10,1").order(-1),new int[]{10,-1,-1,-1,-1}));
  check(Arrays.equals(new Instances("10,1,12,13,14,15,16").order(16),new int[]{10,16,12,13,14}));
  Instances tablet=new Instances("0,1,900");
  check(Arrays.equals(tablet.order(900),new int[]{0,900,-1,-1,-1}));
  check("本体".equals(Instances.previewLabel(0,null)));
  check("分身".equals(Instances.previewLabel(1,"")));
  check("分身".equals(Instances.previewLabel(1,"  ")));
  check("本体 · 春风".equals(Instances.previewLabel(0,"春风")));
  check("分身 · 月光".equals(Instances.previewLabel(1,"月光")));
  check("分身 2".equals(Instances.previewLabel(2,null)));
  Set<String> keys=new HashSet<>();
  for(int id:new int[]{10,12})for(int layer=10;layer<=13;layer++)for(String name:new String[]{"a","b"}){
   Battle solo=new Battle(0,Battle.SOLO,layer,"");
   String key=RunPlan.scope(id,-1,name,"",solo);
   check(!key.isEmpty()&&key.equals(RunPlan.scope(id,17,name,"other",solo)));
   keys.add(key);
   for(int captain=0;captain<2;captain++)keys.add(RunPlan.scope(id,17,name,"other",new Battle(captain,Battle.LOCAL,layer,"")));
  }
  check(keys.size()==48);
  System.out.println("Profile isolation, launcher validation, scan lifetime, clone toggle and 48 preset scopes passed");
 }
}
