package dev.y700.duallab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.zip.CRC32;

/** Saved configuration, with no credentials, image data or automatic launch authorization. */
final class RunPlan {
 static final int MAX_NAME=32,MAX_RECORD=4096,MAX_TAB=6,MAX_NUMBER=7;
 private static final int RPL1=0x52504c31,RPL2=0x52504c32,RPL3=0x52504c33,RPL4=0x52504c34,RPL5=0x52504c35,RPL6=0x52504c36;
 private static final String BAD_MINUTES="限时请留空或输入 0–999 的整数";
 private static final Base64.Encoder ENCODER=Base64.getUrlEncoder().withoutPadding();
 private static final Base64.Decoder DECODER=Base64.getUrlDecoder();
 final String id,name,scope;
 final Battle battle;
 final RealmOptions realm;
 private final int dailyMask;
 final int rounds;
 final int minutes; // Zero keeps the original rounds-only behavior and encoding.
 // Keep both legacy flags for byte-exact validation. Starting a plan always enters
 // the yard, and a daily run uses yard tasks even if the old checkbox was clear.
 final boolean daily,yard,login;
 // Used only to recognize old plans that must be edited before running.
 final String[] roster;
 final boolean[] swap;
 // One-based game positions. A zero pair leaves the current team untouched.
 final int[] tab,number;

 private static String planId(String id){
  if(id==null||id.isEmpty())return UUID.randomUUID().toString();
  if(!id.matches("[A-Za-z0-9_-]{1,64}"))throw new IllegalArgumentException("方案编号无效");
  return id;
 }
 private static String planName(String name){
  String value=name==null?"":name.trim();
  if(value.isEmpty()||!validText(value,MAX_NAME))throw new IllegalArgumentException("请输入 1–32 字的方案名称");
  return value;
 }
 static RunPlan dailyOnly(String id,String name,int mask,String scope){
  return new RunPlan(id,name,mask,scope,RealmOptions.OFF);
 }
 private RunPlan(String id,String name,int mask,String scope,RealmOptions realm){
  this.id=planId(id);this.name=planName(name);
  if(!validScope(scope,null,mask))throw new IllegalArgumentException("缺少参与账号或角色与方案不符");
  this.scope=scope;dailyMask=mask;this.realm=realm.checked(mask);
  battle=null;rounds=minutes=0;daily=yard=login=true;
  roster=new String[]{"",""};swap=new boolean[2];tab=new int[2];number=new int[2];
 }
 RunPlan(String id,String name,Battle battle,int rounds,boolean daily,boolean yard,boolean login,
         String[] roster,boolean[] swap,String scope){
  this(id,name,battle,rounds,daily,yard,login,roster,swap,scope,new int[2],new int[2]);
 }
 RunPlan(String id,String name,Battle battle,int rounds,boolean daily,boolean yard,boolean login,
         String[] roster,boolean[] swap,String scope,int[] tab,int[] number){
  this(id,name,battle,rounds,daily,yard,login,roster,swap,scope,tab,number,0);
 }
 RunPlan(String id,String name,Battle battle,int rounds,boolean daily,boolean yard,boolean login,
         String[] roster,boolean[] swap,String scope,int[] tab,int[] number,int minutes){
  this(id,name,battle,rounds,daily,yard,login,roster,swap,scope,tab,number,minutes,RealmOptions.OFF);
 }
 private RunPlan(String id,String name,Battle battle,int rounds,boolean daily,boolean yard,boolean login,
         String[] roster,boolean[] swap,String scope,int[] tab,int[] number,int minutes,RealmOptions realm){
  this.id=planId(id);this.name=planName(name);
  if(battle==null||!validText(battle.friend,64))throw new IllegalArgumentException("请核对副本与好友名称");
  if(rounds<1||rounds>999)throw new IllegalArgumentException("请输入 1–999 次");
  if(minutes<0||minutes>999)throw new IllegalArgumentException(BAD_MINUTES);
  this.minutes=minutes;
  if(yard&&!daily)throw new IllegalArgumentException("庭院事务需先启用日常");
  if(daily&&!battle.supportsDaily())throw new IllegalArgumentException("庭院一键完成适用于本体单刷或双号组队");
  if(!validScope(scope,battle,battle.mask))throw new IllegalArgumentException("缺少参与账号或角色与方案不符");
  dailyMask=daily?battle.mask:0;
  this.realm=realm.checked(dailyMask);
  if(roster==null||swap==null||roster.length!=2||swap.length!=2||
     tab==null||number==null||tab.length!=2||number.length!=2)
   throw new IllegalArgumentException("请核对两个账号的队伍设置");
  this.roster=roster.clone();this.swap=swap.clone();
  this.tab=tab.clone();this.number=number.clone();
  for(int i=0;i<2;i++){
   String label=this.roster[i];
   if(!validText(label,24)||!label.equals(label.trim()))throw new IllegalArgumentException("队伍名称无效");
   if(this.tab[i]!=0||this.number[i]!=0){
    requirePosition(this.tab[i],this.number[i]);
    if(!label.isEmpty())throw new IllegalArgumentException("按编号选队时不能同时绑定名称");
   }
   boolean selected=numbered(i)||!label.isEmpty();
   if(!battle.uses(i)&&selected)throw new IllegalArgumentException("未参与的账号不能指定队伍");
   if(this.swap[i]&&!selected)throw new IllegalArgumentException("换装前请先指定队伍");
  }
  if(requiresPosition()&&(realm.enabled()||minutes>0||numbered(0)||numbered(1)))throw new IllegalArgumentException("请重新填写所有旧队伍的编号");
  this.battle=battle;this.rounds=rounds;this.daily=daily;this.yard=yard;this.login=login;this.scope=scope;
 }

 boolean requiresPosition(){return !roster[0].isEmpty()||!roster[1].isEmpty();}
 boolean numbered(int side){return tab[side]>0;}
 RunPlan withRealm(RealmOptions options){
  if(options==null)throw new IllegalArgumentException("缺少结界设置");
  return copy(rounds,minutes,login,options);
 }
 RunPlan withOptions(int count,int limit,boolean enter){return copy(count,limit,enter,realm);}
 private RunPlan copy(int count,int limit,boolean enter,RealmOptions options){
  if(dailyOnly()){
   if(count!=0||limit!=0||!enter)throw new IllegalArgumentException("纯日常方案不支持副本设置");
   requireEmptyTeams();
   return new RunPlan(id,name,dailyMask,scope,options);
  }
  return new RunPlan(id,name,battle,count,daily,yard,enter,roster,swap,scope,tab,number,limit,options);
 }
 private void requireEmptyTeams(){
  for(int i=0;i<2;i++)if(!"".equals(roster[i])||swap[i]||tab[i]!=0||number[i]!=0)
   throw new IllegalArgumentException("纯日常方案不能指定队伍");
 }
 static String positionHint(){return "分组 1–"+MAX_TAB+"，队伍 1–"+MAX_NUMBER;}
 static int parseMinutes(String raw){
  if(raw==null)throw new IllegalArgumentException(BAD_MINUTES);
  int first=0,end=raw.length();
  while(first<end&&space(raw.charAt(first)))first++;
  while(first<end&&space(raw.charAt(end-1)))end--;
  if(first==end)return 0;
  String value=raw.substring(first,end);
  if(!value.matches("0|[1-9][0-9]{0,2}"))throw new IllegalArgumentException(BAD_MINUTES);
  return Integer.parseInt(value);
 }
 private static boolean space(char c){return Character.isWhitespace(c)||Character.isSpaceChar(c);}
 private static void requirePosition(int tab,int number){
  if(tab<1||tab>MAX_TAB||number<1||number>MAX_NUMBER)
   throw new IllegalArgumentException("编号超出范围，请输入"+positionHint());
 }
 // Parse only the dedicated editor field. Old aliases such as "11" or "1,1" stay literal.
 static int[] parsePosition(String raw){
  String[] fields=raw==null?new String[0]:raw.replace('，',',').replace('　',' ').split(",",-1);
  int[] position=new int[2];
  for(int i=0;i<2;i++){
   if(fields.length!=2||!fields[i].trim().matches("[1-9１-９][0-9０-９]?"))
    throw new IllegalArgumentException("请输入分组和队伍编号，例如 1，1");
   position[i]=Integer.parseInt(fields[i].trim());
  }
  requirePosition(position[0],position[1]);
  return position;
 }
 private static boolean validText(String text,int limit){
  return text!=null&&text.length()<=limit&&StandardCharsets.UTF_8.newEncoder().canEncode(text);
 }
 private static String component(String value){
  return ENCODER.encodeToString(value.getBytes(StandardCharsets.UTF_8));
 }
 /** Only included identities affect a scope. Empty means a required instance is unavailable. */
 static String scope(int left,int right,String leftAlias,String rightAlias,Battle battle){
  if(battle==null||!validText(battle.friend,64))return "";
  String key="s1/"+battle.kind+"/"+battle.leader+"/"+battle.level+"/"+component(battle.friend);
  return accountScope(key,left,right,leftAlias,rightAlias,battle.mask);
 }
 static String dailyScope(int left,int right,String leftAlias,String rightAlias,int mask){
  if(mask!=1&&mask!=3)return "";
  return accountScope("d1/"+mask,left,right,leftAlias,rightAlias,mask);
 }
 private static String accountScope(String key,int left,int right,String leftAlias,String rightAlias,int mask){
  if((mask&1)==0){left=-1;leftAlias="";}
  if((mask&2)==0){right=-1;rightAlias="";}
  if(((mask&1)!=0&&left<0)||((mask&2)!=0&&right<0)||left==right)return "";
  if(leftAlias==null)leftAlias="";
  if(rightAlias==null)rightAlias="";
  if(!validText(leftAlias,64)||!validText(rightAlias,64))return "";
  return key+"/"+left+"/"+component(leftAlias)+"/"+right+"/"+component(rightAlias);
 }
 private static boolean validScope(String value,Battle battle,int mask){
  if(value==null||value.isEmpty()||value.length()>1024)return false;
  String[] p=value.split("/",-1);
  int i=battle==null?2:5;
  if(p.length!=i+4)return false;
  try{
   int left=Integer.parseInt(p[i]),right=Integer.parseInt(p[i+2]);
   String l=new String(DECODER.decode(p[i+1]),StandardCharsets.UTF_8);
   String r=new String(DECODER.decode(p[i+3]),StandardCharsets.UTF_8);
   return value.equals(battle==null?dailyScope(left,right,l,r,mask):scope(left,right,l,r,battle));
  }catch(IllegalArgumentException invalid){return false;}
 }
 boolean dailyOnly(){return battle==null;}
 int dailyMask(){return dailyMask;}
 String encode(){
  ByteArrayOutputStream buffer=new ByteArrayOutputStream();
  try(DataOutputStream out=new DataOutputStream(buffer)){
   // RPL3 extends the numbered format. Two zero pairs keep both current teams.
   int format=dailyOnly()?RPL4:minutes>0?RPL3:numbered(0)||numbered(1)?RPL2:RPL1;
   if(realm.enabled()){
    boolean extended=realm.extended();
    out.writeInt(extended?RPL6:RPL5);realm.write(out,extended);
   }
   out.writeInt(format);out.writeUTF(id);out.writeUTF(name);out.writeUTF(scope);
   if(format==RPL4){
    // Daily-only records have no battle target, timer, flags or team data.
    requireEmptyTeams();
    out.writeByte(dailyMask);
   }else{
    out.writeByte(battle.leader);out.writeByte(battle.kind);out.writeByte(battle.level);out.writeUTF(battle.friend);
    out.writeShort(rounds);
    out.writeByte((daily?1:0)|(yard?2:0)|(login?4:0)|(swap[0]?8:0)|(swap[1]?16:0));
    if(format==RPL1){out.writeUTF(roster[0]);out.writeUTF(roster[1]);}
    else for(int i=0;i<2;i++){out.writeByte(tab[i]);out.writeByte(number[i]);}
    if(format==RPL3)out.writeShort(minutes);
   }
   CRC32 crc=new CRC32();crc.update(buffer.toByteArray());out.writeInt((int)crc.getValue());
   return ENCODER.encodeToString(buffer.toByteArray());
  }catch(IOException e){throw new IllegalArgumentException("方案编码失败",e);}
 }
 static RunPlan decode(String value){
  if(value==null||value.isEmpty()||value.length()>MAX_RECORD)throw new IllegalArgumentException("方案长度无效");
  try{
   byte[] bytes=DECODER.decode(value);
   if(bytes.length<8)throw new IOException("truncated");
   CRC32 crc=new CRC32();crc.update(bytes,0,bytes.length-4);
   DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));
   int format=in.readInt();
   RealmOptions realm=RealmOptions.OFF;
   if(format==RPL5||format==RPL6){realm=RealmOptions.read(in,format==RPL6);format=in.readInt();}
   if(format!=RPL1&&format!=RPL2&&format!=RPL3&&format!=RPL4)throw new IOException("unknown version");
   String id=in.readUTF(),name=in.readUTF(),scope=in.readUTF();
   RunPlan plan;
   if(format==RPL4)plan=new RunPlan(id,name,in.readUnsignedByte(),scope,realm);
   else{
    Battle battle=new Battle(in.readUnsignedByte(),in.readUnsignedByte(),in.readUnsignedByte(),in.readUTF());
    int rounds=in.readUnsignedShort(),flags=in.readUnsignedByte();
    String[] roster=format==RPL1?new String[]{in.readUTF(),in.readUTF()}:new String[]{"",""};
    int[] tab=new int[2],number=new int[2];
    if(format!=RPL1)for(int i=0;i<2;i++){tab[i]=in.readUnsignedByte();number[i]=in.readUnsignedByte();}
    int minutes=format==RPL3?in.readUnsignedShort():0;
    boolean[] swap={(flags&8)!=0,(flags&16)!=0};
    plan=new RunPlan(id,name,battle,rounds,(flags&1)!=0,(flags&2)!=0,(flags&4)!=0,roster,swap,scope,tab,number,minutes,realm);
   }
   if(in.readInt()!=(int)crc.getValue()||in.available()!=0)throw new IOException("checksum or trailing data");
   if(!plan.encode().equals(value))throw new IOException("noncanonical record");
   return plan;
  }catch(IOException|IllegalArgumentException damaged){throw new IllegalArgumentException("方案数据损坏或版本不兼容",damaged);}
 }
}
