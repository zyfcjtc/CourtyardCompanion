package dev.y700.duallab;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.util.*;

/** Explicitly bound local aliases. The name never doubles as an instruction or a blind row index. */
final class Rosters {
 private final SharedPreferences db;
 private final String prefix;
 Rosters(Main a,Battle plan,int side){
  int profile=a.slots[side].user;
  int role=plan.kind==Battle.SOLO?2:side==plan.leader?0:1;
  db=a.getSharedPreferences("rosters",0);
  String nickname=a.dashboard.alias(profile);
  prefix=Instances.presetKey(profile,plan.level,role,nickname.length()+"-"+nickname)+"/";
 }
 List<String> names(){
  List<String> names=new ArrayList<>();
  for(String key:db.getAll().keySet())if(key.startsWith(prefix))names.add(key.substring(prefix.length()));
  Collections.sort(names);return names;
 }
 Bitmap card(String name){
  try{
   byte[] data=Base64.decode(db.getString(prefix+name,""),Base64.NO_WRAP);
   Bitmap result=BitmapFactory.decodeByteArray(data,0,data.length);
   if(result!=null&&result.getWidth()==240&&result.getHeight()==74)return result;
  }catch(IllegalArgumentException ignored){}
  return null;
 }
 void remove(String name){db.edit().remove(prefix+name).apply();}
 boolean save(String name,Bitmap bitmap){
  if(name.isEmpty()||name.length()>24||bitmap==null||bitmap.getWidth()!=240||bitmap.getHeight()!=74)return false;
  ByteArrayOutputStream stream=new ByteArrayOutputStream();
  if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,stream))return false;
  db.edit().putString(prefix+name,Base64.encodeToString(stream.toByteArray(),Base64.NO_WRAP)).apply();return true;
 }
}
