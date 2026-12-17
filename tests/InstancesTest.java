package dev.y700.duallab;
import java.util.*;
class InstancesTest {
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 static String row(int id,String type,int parent){
  return "1: id="+id+", name=Example, type="+type+", flags=INITIALIZED|PROFILE (parentId="+parent+") (running) (visible)\n";
 }
 public static void main(String[] args){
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
  check(Arrays.equals(new Instances("10,0,12").order(-1),new int[]{-1,12,-1,-1,-1}));
  check(Arrays.equals(new Instances("10,1").order(-1),new int[]{10,-1,-1,-1,-1}));
  check(Arrays.equals(new Instances("10,1,12,13,14,15,16").order(16),new int[]{10,16,12,13,14}));
  Set<String> keys=new HashSet<>();
  for(int id:new int[]{10,12})for(int layer=10;layer<=13;layer++)for(int role=0;role<3;role++)
   for(String name:new String[]{"a","b"})keys.add(Instances.presetKey(id,layer,role,name));
  check(keys.size()==48);
  System.out.println("Profile isolation, launcher validation, instance selection and 48 preset scopes passed");
 }
}
