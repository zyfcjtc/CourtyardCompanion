package dev.y700.duallab;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Immutable opt-ins. A missing rule authorizes no action for that slot. */
final class RealmOptions {
 static final int TAIKO=0,FISH=1,TAIKO_ONLY=2,FISH_ONLY=3;
 static final int PEER=0,PEER_FIRST=1,FRIENDS=2;
 static final int N=0,R=1,SR=2,SSR=3,SP=4,UR=5,MATERIAL=6;
 static final int MIN_STARS=4,MAX_STARS=6;
 static final String GROW_LABEL="自家育成（实验）";
 static final RealmOptions OFF=new RealmOptions(Side.OFF,Side.OFF,false);

 static final class Rule {
  // Native game units. Card income is hourly, foster income covers six hours.
  final int kind,stars,minJade,minStamina;
  final boolean byYield;
  Rule(int kind,int stars,boolean byYield){this(kind,stars,byYield,0,0);}
  Rule(int kind,int stars,boolean byYield,int minJade,int minStamina){
   if(kind<TAIKO||kind>FISH_ONLY||stars<MIN_STARS||stars>MAX_STARS)
    throw new IllegalArgumentException("请核对卡种和最低星级");
   if(minJade<0||minJade>999||minStamina<0||minStamina>999)
    throw new IllegalArgumentException("最低收益范围为 0–999");
   this.kind=kind;this.stars=stars;this.byYield=byYield;
   this.minJade=minJade;this.minStamina=minStamina;
  }
  int minimum(int type){
   if(type==TAIKO)return minJade;
   if(type==FISH)return minStamina;
   throw new IllegalArgumentException("卡种无效");
  }
  boolean extended(){return minJade!=0||minStamina!=0;}
 }
 static final class Side {
  static final Side OFF=new Side(null,null,PEER);
  final Rule card,foster;
  final int target,category,position,growCategory;
  final boolean cross,scanAll,fill,replaceMax;
  Side(Rule card,Rule foster,int target){
   this(card,foster,target,N,0,false,false,N,false,false);
  }
  Side(Rule card,Rule foster,int target,int category,int position,boolean cross,boolean scanAll,
       int growCategory,boolean fill,boolean replaceMax){
   if(target<PEER||target>FRIENDS)throw new IllegalArgumentException("寄养对象无效");
   if(category<N||category>MATERIAL||growCategory<N||growCategory>MATERIAL)
    throw new IllegalArgumentException("式神类别无效");
   if(position<0||position>7)throw new IllegalArgumentException("寄养位置无效");
   this.card=card;this.foster=foster;this.target=foster==null?PEER:target;
   this.category=foster==null?N:category;this.position=foster==null?0:position;
   this.cross=this.target!=PEER&&cross;this.scanAll=this.target!=PEER&&scanAll;
   this.fill=fill;this.replaceMax=replaceMax;this.growCategory=grow()?growCategory:N;
  }
  boolean grow(){return fill||replaceMax;}
  boolean timed(){return card!=null||foster!=null;}
  boolean enabled(){return timed()||grow();}
  // The same order is used by RealmEngine and the per-account result record.
  int jobMask(){return (card!=null?1:0)|(foster!=null?2:0)|(grow()?4:0);}
  String summary(){return describe(card!=null,foster!=null,grow());}
  boolean extended(){
   return grow()||category!=N||position!=0||cross||scanAll||
          card!=null&&card.extended()||foster!=null&&foster.extended();
  }
 }

 private final Side left,right;
 private final int reminderMask;
 final boolean remind;
 RealmOptions(Side left,Side right,boolean remind){
  this(left,right,remind?timedMask(left,right):0);
  if(remind&&!this.remind)throw new IllegalArgumentException("请先开启挂卡或寄养");
 }
 RealmOptions(Side left,Side right,int reminderMask){
  if((reminderMask&~timedMask(left,right))!=0)throw new IllegalArgumentException("请先开启该账号的挂卡或寄养");
  this.left=left;this.right=right;this.reminderMask=reminderMask;this.remind=reminderMask!=0;
 }
 private static int timedMask(Side left,Side right){
  if(left==null||right==null)throw new IllegalArgumentException("缺少结界设置");
  return (left.timed()?1:0)|(right.timed()?2:0);
 }
 Side side(int index){
  if(index==0)return left;
  if(index==1)return right;
  throw new IllegalArgumentException("账号无效");
 }
 boolean remind(int index){return side(index).timed()&&(reminderMask&(1<<index))!=0;}
 RealmOptions withReminder(int index,boolean on){
  side(index);
  int bit=1<<index;
  return new RealmOptions(left,right,on?reminderMask|bit:reminderMask&~bit);
 }
 boolean enabled(){return left.enabled()||right.enabled();}
 String summary(){return describe(left.card!=null||right.card!=null,left.foster!=null||right.foster!=null,left.grow()||right.grow());}
 private static String describe(boolean card,boolean foster,boolean grow){
  String timers=card?(foster?"挂卡 · 寄养":"挂卡"):(foster?"寄养":"");
  return grow?(timers.isEmpty()?GROW_LABEL:timers+" · "+GROW_LABEL):timers;
 }
 RealmOptions checked(int mask){
  if(enabled()){
   if(mask!=1&&mask!=3)throw new IllegalArgumentException("结界管理需要开启庭院一键完成");
   if(mask==1&&(right.enabled()||left.foster!=null&&left.target!=FRIENDS))
    throw new IllegalArgumentException("互寄需要本体和分身同时参与日常");
  }
  return this;
 }
 RealmOptions replace(int index,Side next){
  Side other=side(1-index);
  if(!next.enabled()&&!other.enabled())return OFF;
  int mask=next.timed()?reminderMask:reminderMask&~(1<<index);
  return index==0?new RealmOptions(next,other,mask):new RealmOptions(other,next,mask);
 }

 // Use the original RPL5 envelope whenever all choices fit it. This preserves
 // stored plan digests, including those attached to outstanding reminders.
 boolean extended(){
  return left.extended()||right.extended()||remind&&reminderMask!=timedMask(left,right);
 }
 void write(DataOutputStream out,boolean extended)throws IOException{
  if(extended)out.writeByte(reminderMask);else out.writeBoolean(remind);
  for(int i=0;i<2;i++){
   Side side=side(i);
   writeRule(out,side.card,extended);writeRule(out,side.foster,extended);
   if(side.foster!=null){
    out.writeByte(side.target);
    if(extended){
     out.writeByte(side.category);out.writeByte(side.position);
     out.writeBoolean(side.cross);out.writeBoolean(side.scanAll);
    }
   }
   if(extended){
    out.writeBoolean(side.fill);out.writeBoolean(side.replaceMax);
    if(side.grow())out.writeByte(side.growCategory);
   }
  }
 }
 private static void writeRule(DataOutputStream out,Rule rule,boolean extended)throws IOException{
  if(rule==null){out.writeByte(0);return;}
  out.writeByte(rule.kind+1);out.writeByte(rule.stars);out.writeBoolean(rule.byYield);
  if(extended){out.writeShort(rule.minJade);out.writeShort(rule.minStamina);}
 }
 static RealmOptions read(DataInputStream in,boolean extended)throws IOException{
  if(!extended){
   boolean remind=in.readBoolean();
   return new RealmOptions(readSide(in,false),readSide(in,false),remind);
  }
  int mask=in.readUnsignedByte();
  return new RealmOptions(readSide(in,true),readSide(in,true),mask);
 }
 private static Side readSide(DataInputStream in,boolean extended)throws IOException{
  Rule card=readRule(in,extended),foster=readRule(in,extended);
  int target=foster==null?PEER:in.readUnsignedByte();
  if(!extended)return new Side(card,foster,target);
  int category=foster==null?N:in.readUnsignedByte(),position=foster==null?0:in.readUnsignedByte();
  boolean cross=foster!=null&&in.readBoolean(),scanAll=foster!=null&&in.readBoolean();
  boolean fill=in.readBoolean(),replace=in.readBoolean();
  return new Side(card,foster,target,category,position,cross,scanAll,
                  fill||replace?in.readUnsignedByte():N,fill,replace);
 }
 private static Rule readRule(DataInputStream in,boolean extended)throws IOException{
  int kind=in.readUnsignedByte();
  return kind==0?null:new Rule(kind-1,in.readUnsignedByte(),in.readBoolean(),
                               extended?in.readUnsignedShort():0,extended?in.readUnsignedShort():0);
 }
}
