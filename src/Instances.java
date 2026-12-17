package dev.y700.duallab;

import java.util.*;
import java.util.regex.*;

/** Parse only profile identity and type. Never pass Android profile names to UI or logs. */
final class Instances {
 static final int LIMIT=5;
 static final String GAME="com.netease.onmyoji";
 private static final Pattern USER=Pattern.compile("^\\s*\\d+:\\s*id=(\\d{1,8}),.*?,\\s*type=([^, ]+),\\s*flags=[^()]*(?:\\(parentId=(\\d{1,8})\\))?\\s*((?:\\([^()]*\\)\\s*)*)$");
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
 final int[] clones;
 Instances(String inventory){
  String[] ids=inventory.trim().split(",");
  owner=Integer.parseInt(ids[0]);installed="1".equals(ids[1]);
  clones=new int[ids.length-2];
  for(int i=0;i<clones.length;i++)clones[i]=Integer.parseInt(ids[i+2]);
 }
 boolean contains(int id){
  if(id==owner)return installed;
  for(int u:clones)if(u==id)return true;
  return false;
 }
 int[] order(int preferred){
  int[] order=new int[LIMIT];Arrays.fill(order,-1);
  order[0]=installed?owner:-1;
  int next=1;
  if(preferred!=owner&&contains(preferred))order[next++]=preferred;
  for(int u:clones)if(u!=preferred&&next<LIMIT)order[next++]=u;
  return order;
 }
 static String presetKey(int profile,int level,int role,String character){
  if(profile<0||role<0||role>2||level<10||level>13)throw new IllegalArgumentException();
  return profile+"/"+level+"/"+role+"/"+character.trim();
 }
}
