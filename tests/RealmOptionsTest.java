package dev.y700.duallab;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.zip.CRC32;
import static dev.y700.duallab.RealmOptions.*;

final class RealmOptionsTest {
 private static int checks;
 private static void check(boolean ok,String label){
  if(!ok)throw new AssertionError(label);
  checks++;
 }
 private static void reject(Runnable action,String label){
  try{action.run();throw new AssertionError(label);}
  catch(IllegalArgumentException expected){checks++;}
 }
 private static final Rule card=new Rule(TAIKO_ONLY,5,true),foster=new Rule(FISH,4,false);
 private static final RealmOptions pair=new RealmOptions(new Side(card,foster,PEER),
      new Side(null,new Rule(FISH_ONLY,6,true),PEER_FIRST),true);
 private static final RealmOptions solo=new RealmOptions(new Side(card,foster,FRIENDS),Side.OFF,false);
 private static String scope(PlanDraft draft){
  return draft.fight?RunPlan.scope(0,900,"甲","乙",draft.selection(false)):
     RunPlan.dailyScope(0,900,"甲","乙",draft.dailyMask);
 }
 private static RunPlan plan(PlanDraft draft){return draft.build(scope(draft));}
 private static void editor(){
  PlanDraft d=new PlanDraft(null,false,false,true);
  check(!plan(d).realm.enabled(),"disabled by default");
  reject(()->d.setRealm(scope(d),pair),"battle only");
  d.setDaily(true);d.target().leader=1;d.minutes="4";
  d.setRealm(scope(d),pair);
  RunPlan saved=plan(d);
  check(saved.realm.enabled()&&saved.realm.remind,"daily plus dungeon");
  check(saved.withOptions(8,15,true).realm.side(0).card.kind==TAIKO_ONLY,"limits retain options");
  PlanDraft edit=new PlanDraft(RunPlan.decode(saved.encode()),false,false,true);
  check(saved.encode().equals(plan(edit).encode()),"edit preserves every field");
  PlanDraft copy=new PlanDraft(saved,true,false,true);
  check(!saved.id.equals(plan(copy).id)&&plan(copy).realm.enabled(),"copy retains options");
  copy.name="副本";
  check(plan(copy).realm.enabled(),"rename retains options");
  String changed=RunPlan.scope(0,901,"甲","乙",edit.selection(false));
  check(!edit.build(changed).realm.enabled(),"new clone cannot inherit activation");
  check(!edit.build(RunPlan.scope(0,900,"丙","乙",edit.selection(false))).realm.enabled(),"new alias");
  edit.setDaily(false);
  check(!plan(edit).realm.enabled(),"suspend without daily");
  edit.setDaily(true);edit.fight(false);
  check(plan(edit).realm.enabled(),"daily-only keeps matching participants");
  edit.dailyMask=1;
  check(!plan(edit).realm.enabled(),"pair to solo never changes target to friends");
  reject(()->edit.setRealm(scope(edit),pair),"no peer on solo");
  edit.setRealm(scope(edit),solo);
  check(plan(edit).realm.side(0).target==FRIENDS,"explicit friends");
  edit.dailyMask=3;
  check(plan(edit).realm.side(0).target==PEER,"pair draft remains isolated");
  edit.setRealm(scope(edit),OFF);
  check(!plan(edit).realm.enabled(),"explicit disable overrides saved settings");
  PlanDraft noClone=new PlanDraft(saved,false,false,false);
  check(!plan(noClone).realm.enabled(),"no clone cannot inherit pair");
  PlanDraft quick=new PlanDraft(null,false,true,true);
  reject(()->quick.setRealm(scope(quick),pair),"quick");
 }
 private static String recheck(byte[] data){
  CRC32 crc=new CRC32();crc.update(data,0,data.length-4);
  ByteBuffer.wrap(data).putInt(data.length-4,(int)crc.getValue());
  return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
 }
 private static void codec(){
  for(String encoded:new String[]{"UlBMMQADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwAAAAAAHve5og",
     "UlBMMgADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwABAwYCJGItRw",
     "UlBMMwADb2xkAAR0ZXN0ABBzMS8wLzAvMTEvLzAvLzEvAAALAAAAAwABAwYCAAHmEbve",
     "UlBMNAADbmV3AAR0ZXN0AAtkMS8xLzAvLy0xLwHk_ZmL"}){
   RunPlan old=RunPlan.decode(encoded);
   check(!old.realm.enabled()&&old.encode().equals(encoded),"unchanged legacy encoding");
   if(!old.daily)reject(()->old.withRealm(pair),"not a daily");
  }
  RunPlan p=RunPlan.dailyOnly("one","日常",1,RunPlan.dailyScope(0,900,"甲","乙",1));
  RunPlan q=RunPlan.dailyOnly("two","双号",3,RunPlan.dailyScope(0,900,"甲","乙",3));
  reject(()->p.withRealm(pair),"clone settings in single");
  reject(()->p.withRealm(new RealmOptions(new Side(null,foster,PEER_FIRST),Side.OFF,false)),"no peer fallback in single");
  reject(()->new RealmOptions(Side.OFF,Side.OFF,true),"reminder without actions");
  reject(()->new Rule(4,5,false),"bad kind");
  reject(()->new Rule(-1,4,true),"negative kind");
  reject(()->new Rule(0,3,true),"low stars");
  reject(()->new Rule(0,7,true),"high stars");
  reject(()->new Side(card,foster,3),"bad target");
  for(int target:new int[]{PEER,PEER_FIRST,FRIENDS})for(int kind=0;kind<4;kind++)
   for(int stars=4;stars<=6;stars++)for(boolean byYield:new boolean[]{false,true}){
    Rule rule=new Rule(kind,stars,byYield);
    RealmOptions options=new RealmOptions(new Side(rule,null,PEER),new Side(null,rule,target),byYield);
    String encoded=q.withRealm(options).encode();
    RunPlan actual=RunPlan.decode(encoded);
    Rule result=actual.realm.side(1).foster;
    check(result.byYield==byYield&&result.kind==kind&&result.stars==stars&&actual.realm.side(1).target==target,"rule roundtrip");
    check(actual.withOptions(0,0,true).encode().equals(encoded),"daily-only save retains options");
    check(actual.withRealm(OFF).encode().equals(q.encode()),"turn off restores RPL4");
   }
  String enabled=p.withRealm(solo).encode();
  byte[] raw=Base64.getUrlDecoder().decode(enabled);
  check(ByteBuffer.wrap(raw).getInt()==0x52504c35,"RPL5");
  for(int i=0;i<raw.length;i++){
   byte[] broken=raw.clone();broken[i]^=1;
   reject(()->RunPlan.decode(Base64.getUrlEncoder().withoutPadding().encodeToString(broken)),"tamper");
  }
  // RPL5 header, reminder, owner card, owner foster, target, clone card, clone foster, base record.
  for(int[] change:new int[][]{{4,2},{5,5},{6,3},{6,7},{7,2},{11,PEER},{11,PEER_FIRST},{11,5},{17,53}}){
   byte[] broken=raw.clone();broken[change[0]]=(byte)change[1];
   reject(()->RunPlan.decode(recheck(broken)),"invalid field with valid checksum at "+change[0]);
  }
  byte[] legacy=Base64.getUrlDecoder().decode(p.encode());
  byte[] empty=new byte[legacy.length+9];
  ByteBuffer.wrap(empty).putInt(0x52504c35);System.arraycopy(legacy,0,empty,9,legacy.length);
  reject(()->RunPlan.decode(recheck(empty)),"RPL5 requires active options");
 }
 private static void advanced(){
  String v5="UlBMNQEDBQECBAAAAAQGAQFSUEw0AAN0d28ABuWPjOWPtwAUZDEvMy8wLzU1U3kvOTAwLzVMbVoDJ5oEbw";
  RunPlan old=RunPlan.decode(v5);
  check(old.encode().equals(v5)&&old.realm.remind(0)&&old.realm.remind(1),"old global reminder expands");
  Side before=old.realm.side(1);
  check(before.category==N&&!before.scanAll&&!before.cross&&!before.grow()&&before.position==0,"old defaults");
  RealmOptions oneTimer=new RealmOptions(Side.OFF,before,true);
  String legacy=old.withRealm(oneTimer).encode();
  RealmOptions restored=RunPlan.decode(legacy).realm;
  check(ByteBuffer.wrap(Base64.getUrlDecoder().decode(legacy)).getInt()==0x52504c35&&
        !restored.remind(0)&&restored.remind(1),"old global reminder skips inactive side");
  check(!restored.replace(0,before).remind(0),"new action needs its own reminder opt-in");
  check(old.withRealm(old.realm.withReminder(1,false).withReminder(1,true)).encode().equals(v5),"return to old encoding");
  Rule home=new Rule(TAIKO,6,true,7,19),away=new Rule(FISH,5,false,64,112);
  check(home.minimum(TAIKO)==7&&home.minimum(FISH)==19,"per type threshold");
  Side first=new Side(home,away,PEER_FIRST,MATERIAL,7,true,true,SP,true,false);
  Side second=new Side(null,card,PEER,UR,0,true,true,R,false,true);
  RealmOptions both=new RealmOptions(first,second,1);
  String encoded=old.withRealm(both).encode();
  byte[] bytes=Base64.getUrlDecoder().decode(encoded);
  check(ByteBuffer.wrap(bytes).getInt()==0x52504c36,"RPL6");
  RunPlan decoded=RunPlan.decode(encoded);
  Side left=decoded.realm.side(0),right=decoded.realm.side(1);
  check(decoded.encode().equals(encoded)&&decoded.realm.remind(0)&&!decoded.realm.remind(1),"independent reminders");
  check(left.card.minJade==7&&left.card.minStamina==19&&left.foster.minJade==64&&left.foster.minStamina==112,"units distinct");
  check(left.target==PEER_FIRST&&left.cross&&left.scanAll&&left.category==MATERIAL&&left.position==7,"owner preferences");
  check(!right.cross&&!right.scanAll&&right.category==UR&&right.position==0,"peer only clears hidden friend options");
  check(left.fill&&!left.replaceMax&&left.growCategory==SP&&right.replaceMax&&!right.fill&&right.growCategory==R,"grow independently");
  check(left.summary().contains("自家育成（实验）")&&both.summary().contains("自家育成（实验）"),"experimental growth label in account and plan");
  check(!pair.summary().contains("实验")&&!OFF.summary().contains("实验"),"do not relabel automated card or foster checks");
  PlanDraft edit=new PlanDraft(decoded,false,false,true),copy=new PlanDraft(decoded,true,false,true);
  check(plan(edit).encode().equals(encoded)&&plan(copy).realm.side(0).position==7,"edit and copy RPL6");
  edit.dailyMask=1;
  check(!plan(edit).realm.enabled(),"paired settings not reused on solo");
  Side grow=new Side(null,null,PEER,N,0,false,false,SSR,true,true);
  RealmOptions onlyGrow=new RealmOptions(grow,Side.OFF,false);
  edit.setRealm(scope(edit),onlyGrow);
  check(RunPlan.decode(plan(edit).encode()).realm.side(0).grow()&&!grow.timed(),"solo grow only");
  edit.dailyMask=3;
  check(plan(edit).encode().equals(encoded),"restore both accounts");
  check(!both.replace(0,grow).remind,"removing timed actions clears own reminder");
  check(both.replace(1,Side.OFF).remind(0),"preserve other reminder");
  RealmOptions toggled=both.replace(0,Side.OFF).replace(0,first);
  check(!toggled.remind(0)&&!toggled.remind(1),"a newly enabled action cannot reactivate reminders");
  Side off=new Side(null,null,PEER_FIRST,UR,7,true,true,SP,false,false);
  check(!off.enabled()&&off.category==N&&off.growCategory==N&&off.position==0&&!off.cross&&!off.scanAll,
     "hidden fields cleared");
  check(both.replace(0,off).replace(1,off)==OFF,"all toggles off restores original format");
  for(int category=N;category<=MATERIAL;category++)for(int position=0;position<=7;position++){
   Side custom=new Side(null,away,FRIENDS,category,position,true,false,category,true,false);
   RealmOptions opt=solo.replace(0,custom);
   Side result=RunPlan.decode(old.withRealm(opt).encode()).realm.side(0);
   check(result.category==category&&result.growCategory==category&&result.position==position,"category and slot");
  }
  reject(()->onlyGrow.withReminder(0,true),"no reminder for grow");
  reject(()->new RealmOptions(grow,Side.OFF,true),"legacy reminder without timer");
  reject(()->new RealmOptions(first,second,4),"bad reminder mask");
  reject(()->new Rule(0,4,false,-1,0),"negative jade");
  reject(()->new Rule(0,4,false,0,1000),"stamina overflow");
  reject(()->new Side(null,away,PEER,7,0,false,false,N,false,false),"invalid category");
  reject(()->new Side(null,away,PEER,N,8,false,false,N,false,false),"invalid slot");
  reject(()->new Side(null,null,PEER,N,0,false,false,-1,false,true),"invalid grow category");
  // RPL6 header, reminder mask, two extended rules, target/category/position and flags.
  for(int[] change:new int[][]{{4,4},{8,4},{19,4},{20,7},{21,8},{22,2},{23,2},{24,2},{26,7}}){
   byte[] bad=bytes.clone();bad[change[0]]=(byte)change[1];
   reject(()->RunPlan.decode(recheck(bad)),"invalid extended field "+change[0]);
  }
 }
 public static void main(String[] args){
  editor();codec();advanced();
  for(int mask=0;mask<8;mask++){
   Side choices=new Side((mask&1)!=0?card:null,(mask&2)!=0?foster:null,FRIENDS,N,0,false,false,N,(mask&4)!=0,false);
   check(choices.jobMask()==mask,"only enabled jobs are checked");
  }
  check(new Side(null,null,PEER,N,0,false,false,N,false,true).jobMask()==4,"replace only is a training job");
  System.out.println("Realm options checks passed: "+checks);
 }
}
