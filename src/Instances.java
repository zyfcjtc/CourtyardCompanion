package dev.y700.duallab;

import java.util.*;
import java.util.regex.*;

/** Parse only profile identity and type. Never pass Android profile names to UI or logs. */
final class Instances {
 static final int LIMIT=5;
 static final String GAME="com.netease.onmyoji";
 private static final Pattern USER=Pattern.compile("^\\s*\\d+:\\s*id=(\\d{1,8}),.*?,\\s*type=([^, ]+),\\s*flags=[^()]*(?:\\(parentId=(\\d{1,8})\\))?\\s*((?:\\([^()]*\\)\\s*)*)$");
 // The preview gets a slot ordinal and an optional verified in-session nickname only.
 static String previewLabel(int slot,String nickname){
  String role=slot==0?"本体":slot==1?"分身":"分身 "+slot;
  return nickname==null||nickname.trim().isEmpty()?role:role+" · "+nickname.trim();
 }
 static int[] profiles(int owner,String list){
  // Treat unknown types, separate full users, work and private profiles as out of scope.
  Set<Integer> allowed=new LinkedHashSet<>();allowed.add(owner);
  for(String line:list.split("\\r?\\n")){
   Matcher m=USER.matcher(line);if(!m.matches()||m.group(3)==null)continue;
   String type=m.group(2).toUpperCase(Locale.ROOT);
   if(type.startsWith("ANDROID.OS.USERTYPE."))type=type.substring("ANDROID.OS.USERTYPE.".length());
   if(!type.matches("(?:[A-Z0-9_]+\\.)*(?:CLONE|APP_CLONE|DUALAPP|DUAL_APP|MULTIAPP|MULTI_APP|XSPACE)"))continue;
   if(Integer.parseInt(m.group(3))!=owner||line.contains("DISABLED")||line.contains("QUIET_MODE")||line.contains("(partial)")||line.contains("(removing)"))continue;
   int id=Integer.parseInt(m.group(1));if(id!=owner&&id>0)allowed.add(id);
  }
  int[] ids=new int[allowed.size()];int j=0;for(int id:allowed)ids[j++]=id;
  return ids;
 }
 static String launcher(String result){
  String match=null;
  for(String line:result.split("\\r?\\n")){
   String component=line.trim();
   if(!component.startsWith(GAME+"/"))continue;
   String cls=component.substring(GAME.length()+1);
   if(!cls.matches("\\.?[a-zA-Z_$][a-zA-Z0-9_.$]*"))continue;
   if(match!=null&&!match.equals(component))return null;
   match=component;
  }
  return match;
 }
 final int owner;
 final boolean installed;
 // The system picker still lists the physical clones in single-player mode.
 final int[] clones;
 final boolean useClones;
 Instances(String inventory){
  if(inventory==null)throw new IllegalArgumentException("缺少实例信息");
  String[] ids=inventory.trim().split(",",-1);
  if(ids.length<2||!("1".equals(ids[1])||"0".equals(ids[1])))throw new IllegalArgumentException("实例信息无效");
  owner=Integer.parseInt(ids[0]);installed="1".equals(ids[1]);
  if(owner<0)throw new IllegalArgumentException("主用户无效");
  clones=new int[installed?ids.length-2:0];
  useClones=clones.length>0;
  Set<Integer> seen=new HashSet<>();
  for(int i=0;i<clones.length;i++){
   int id=Integer.parseInt(ids[i+2]);
   if(id<=0||id==owner||!seen.add(id))throw new IllegalArgumentException("分身用户无效");
   clones[i]=id;
  }
 }
 private Instances(Instances detected,boolean enabled){
  owner=detected.owner;installed=detected.installed;clones=detected.clones;
  useClones=enabled;
 }
 Instances withClones(boolean enabled){
  return enabled==useClones||clones.length==0?this:new Instances(this,enabled);
 }
 boolean contains(int id){
  if(id==owner)return installed;
  for(int u:clones)if(u==id)return true;
  return false;
 }
 // Never infer a clone from the slot index or a previously preferred user ID.
 int taskMask(int main,int clone){
  if(!installed||main!=owner)return 0;
  return useClones&&clone!=owner&&contains(clone)?3:1;
 }
 int[] order(int preferred){
  int[] order=new int[LIMIT];Arrays.fill(order,-1);
  if(!installed)return order;
  order[0]=owner;
  if(!useClones)return order;
  int next=1;
  if(preferred!=owner&&contains(preferred))order[next++]=preferred;
  for(int u:clones)if(u!=preferred&&next<LIMIT)order[next++]=u;
  return order;
 }
 // Manual selection can include extra profiles. A touch test uses the owner
 // and, only when present, the task clone.
 boolean canLaunch(int[] users,int mask,boolean test){
  if(!installed||users.length!=LIMIT||users[0]!=owner||mask<=0||mask>=(1<<LIMIT))return false;
  if(!useClones)return mask==1;
  if(test&&mask!=3)return false;
  for(int i=1;i<LIMIT;i++)if((mask&(1<<i))!=0){
   if(!contains(users[i]))return false;
   for(int j=0;j<i;j++)if(users[j]==users[i])return false;
  }
  return true;
 }
 // Reject both late successes and late failures, even if a new service
 // supplies the same inventory as the previous one.
 static final class Scan {
  final int revision;
  final Object service;
  Scan(int revision,Object service){this.revision=revision;this.service=service;}
  boolean current(int revision,Object service,boolean idle){
   return idle&&this.revision==revision&&service!=null&&this.service==service;
  }
 }
}
