package dev.y700.duallab;

final class PlanDraftTest {
 private static int checks;
 static void check(boolean valid,String label){
  if(!valid)throw new AssertionError(label);
  checks++;
 }
 static void reject(Runnable action,String label){
  try{action.run();throw new AssertionError(label);}catch(IllegalArgumentException expected){checks++;}
 }
 static String scope(Battle b){return RunPlan.scope(0,900,"a","b",b);}
 static PlanDraft.Team team(PlanDraft d,int side){
  Battle b=d.selection(true);return d.team(b,side,scope(b));
 }
 static RunPlan make(PlanDraft d){
  return d.build(d.fight?scope(d.selection(false)):RunPlan.dailyScope(0,900,"a","b",d.dailyMask));
 }
 static boolean empty(PlanDraft.Team t){return !t.numbered&&!t.swap&&t.position.isEmpty();}
 static void scopeIsolation(RunPlan saved){ // T5
  Battle b=saved.battle;
  for(String changed:new String[]{RunPlan.scope(0,901,"a","b",b),RunPlan.scope(0,900,"a","c",b)}){
   check(empty(PlanDraft.defaults(saved,b,0,changed,null)),"changed account or alias resets team");
   PlanDraft d=new PlanDraft(saved,false,false,true);
   check(team(d,0).swap&&empty(d.team(b,0,changed)),"draft stays with its accounts");
  }
 }
 static void legacyRoster(RunPlan saved){ // T6
  RunPlan old=new RunPlan("","旧方案",saved.battle,1,false,false,true,new String[]{"旧队伍",""},new boolean[]{true,false},saved.scope);
  PlanDraft d=new PlanDraft(old,false,false,true);
  PlanDraft.Team t=team(d,0);
  check(t.legacy&&t.numbered&&t.position.isEmpty(),"legacy team requires position");
  try{make(d);throw new AssertionError("legacy team saved without position");}
  catch(IllegalArgumentException e){check(e.getMessage().startsWith("本体 · "),"legacy error identifies account");}
  t.numbered=false;
  RunPlan next=make(d);
  check(!next.requiresPosition()&&!next.numbered(0)&&!next.swap[0],"legacy team cleared");
 }
 static void friendEditing(){ // T7
  PlanDraft d=new PlanDraft(null,false,false,true);
  PlanDraft.Team local=team(d,0);
  local.numbered=true;local.position="2,2";local.swap=true;
  d.target().mode=Battle.FRIEND;
  PlanDraft.Team pending=team(d,0);
  check(empty(pending),"friend mode independent from local");
  pending.numbered=true;pending.position="1,1";pending.swap=true;
  reject(()->make(d),"pending friend cannot be saved");
  d.target().friend="甲";
  RunPlan saved=make(d);
  check(saved.swap[0]&&saved.number[0]==1,"pending friend keeps team on first input");
  d.target().friend="";
  check(team(d,0)==pending,"clearing nickname keeps draft");
  d.target().friend="乙";
  check(team(d,0)==pending,"retyping nickname keeps draft");
  d.target().mode=Battle.LOCAL;
  check(team(d,0)==local&&make(d).number[0]==2&&local.swap,"local round trip");
  PlanDraft edit=new PlanDraft(saved,false,false,true);
  edit.target().friend="丙";
  RunPlan updated=make(edit);
  check(updated.swap[0]&&updated.tab[0]==1&&updated.number[0]==1,"saved team survives nickname edit");
  check(updated.battle.friend.equals("丙")&&!saved.scope.equals(updated.scope),"saved scope includes new friend");
  reject(()->edit.build(saved.scope),"old nickname scope rejected");
  Battle b=updated.battle;
  check(empty(edit.team(b,0,RunPlan.scope(1,900,"a","b",b))),"friend account isolation");
  check(empty(edit.team(b,0,RunPlan.scope(0,900,"c","b",b))),"friend alias isolation");
  edit.target().leader=1;check(empty(team(edit,1)),"friend leader isolation");
  edit.target().leader=0;edit.target().target=2;check(empty(team(edit,0)),"friend level isolation");
 }
 static void soloAccounts(){ // T8
  PlanDraft d=new PlanDraft(null,false,false,true);
  d.target().mode=Battle.SOLO;
  PlanDraft.Team owner=team(d,0);
  owner.numbered=true;owner.position="3,6";owner.swap=true;
  d.target().solo=1;
  check(empty(team(d,1)),"solo clone independent");
  d.target().solo=2;
  PlanDraft.Team a=team(d,0),b=team(d,1);
  check(empty(a)&&empty(b),"two solo accounts isolated from solo mode");
  a.numbered=true;a.position="1,2";a.swap=true;
  b.numbered=true;b.position="3,4";
  RunPlan both=make(d);
  check(both.number[0]==2&&both.number[1]==4&&both.swap[0]&&!both.swap[1],"two independent solo teams");
  d.target().solo=0;
  check(team(d,0)==owner&&make(d).number[0]==6,"solo round trip");
 }
 static void dailySelection(RunPlan saved){
  for(boolean paired:new boolean[]{true,false}){
   PlanDraft choice=new PlanDraft(null,false,false,paired);
   choice.setDaily(true);
   for(int section:new int[]{Battle.EVO,Battle.SPIRIT,Battle.OROCHI}){
    choice.section=section;
    int expected=paired&&section!=Battle.SPIRIT?3:1;
    check(make(choice).dailyMask()==expected,"daily lost switching dungeon "+section+" paired="+paired);
   }
  }
  PlanDraft d=new PlanDraft(saved,false,false,true);
  d.target().mode=Battle.FRIEND;d.target().friend="甲";
  check(!make(d).daily,"friend mode suspends daily");
  d.target().mode=Battle.SOLO;
  RunPlan owner=make(d);
  check(owner.dailyMask()==1,"solo keeps owner daily");
  d.target().solo=1;check(!make(d).daily,"clone solo suspends daily");
  d.target().solo=0;check(make(d).dailyMask()==1,"owner daily restored");
  d.target().mode=Battle.LOCAL;check(make(d).dailyMask()==3,"return to approved pair");
  PlanDraft edit=new PlanDraft(owner,false,false,true);
  edit.target().mode=Battle.LOCAL;
  check(!make(edit).daily,"owner-only daily cannot silently include clone");
  edit.setDaily(true);check(make(edit).dailyMask()==3,"explicit opt-in for both accounts");
  edit.setDaily(false);edit.target().mode=Battle.SOLO;
  check(!make(edit).daily,"explicit off remains off");
 }
 static void realmDefaults(){
  for(boolean paired:new boolean[]{false,true}){
   PlanDraft daily=new PlanDraft(null,false,false,paired);
   for(boolean fight:new boolean[]{true,false,true}){
    daily.fight(fight);
    daily.setDaily(true);
    RunPlan saved=make(daily);
    check(saved.daily&&saved.realm==RealmOptions.OFF,"daily never opts in to realm");
    for(boolean duplicate:new boolean[]{false,true}){
     PlanDraft edit=new PlanDraft(RunPlan.decode(saved.encode()),duplicate,false,paired);
     String key=RunPlan.dailyScope(0,900,"a","b",edit.participants());
     RealmOptions viewed=edit.realm(key);
     check(viewed==RealmOptions.OFF&&!viewed.enabled()&&!viewed.remind,"opening settings keeps realm disabled");
     for(int side=0;side<2;side++){
      RealmOptions.Side account=viewed.side(side);
      check(!account.timed()&&!account.grow()&&!account.fill&&!account.replaceMax&&!viewed.remind(side),
            "all account actions disabled");
     }
     edit.setRealm(key,viewed.replace(0,RealmOptions.Side.OFF));
     check(make(edit).realm==RealmOptions.OFF,"closing with no changes adds no realm settings");
    }
   }
  }
 }
 public static void main(String[] args){
  PlanDraft d=new PlanDraft(null,false,false,true);
  check(d.selection(true).kind==Battle.LOCAL&&d.selection(true).level==11&&d.name.equals("新建方案"),"paired defaults");
  check(!team(d,0).swap&&!team(d,1).swap,"swap is opt-in");
  d.setDaily(true);d.rounds="3";d.minutes="25";
  for(int side=0;side<2;side++){
   PlanDraft.Team t=team(d,side);
   t.numbered=true;t.position=side==0?"2，2":"2,3";t.swap=side==0;
  }
  RunPlan saved=make(d);
  check(saved.daily&&saved.rounds==3&&saved.minutes==25&&saved.number[1]==3,"saved limits and positions");
  check(saved.swap[0]&&!saved.swap[1],"per-account swap");
  d.target().leader=1;
  check(!team(d,0).numbered,"leader isolation");
  d.target().leader=0;d.target().target=2;
  check(!team(d,0).swap,"target isolation");
  d.section=Battle.SPIRIT;
  check(d.selection(true).kind==Battle.SOLO,"spirit solo");
  d.target().solo=2;
  check(d.selection(true).kind==Battle.BOTH&&!d.panel()&&!d.daily(),"two solo");
  d.section=Battle.EVO;
  check(d.selection(true).kind==Battle.LOCAL&&Battle.floor(d.selection(true).level)==10,"evo defaults");
  d.section=Battle.OROCHI;d.target().target=1;
  check(team(d,0).swap&&team(d,1).position.equals("2,3"),"draft restoration");
  d.fight(false);d.rounds="0";d.minutes="9999";
  RunPlan daily=make(d);
  check(daily.dailyOnly()&&daily.dailyMask()==3&&daily.minutes==0&&!daily.swap[0],"ignore hidden fields");
  d.fight(true);reject(()->make(d),"reject zero runs");d.rounds="3";
  reject(()->make(d),"reject long limit");d.minutes="";
  team(d,0).position="7,8";reject(()->make(d),"invalid team");
  team(d,0).numbered=false;check(!make(d).swap[0],"hidden swap never retained");
  PlanDraft copy=new PlanDraft(saved,true,false,true);
  RunPlan duplicate=make(copy);
  check(!saved.id.equals(duplicate.id)&&duplicate.swap[0]&&duplicate.number[1]==3,"copy keeps settings");
  check(make(new PlanDraft(saved,false,false,true)).encode().equals(saved.encode()),"exact edit roundtrip");
  PlanDraft quick=new PlanDraft(null,false,true,true);
  quick.fight(false);quick.setDaily(true);
  check(quick.fight&&!make(quick).daily&&quick.participants()==0,"quick cannot add daily");
  quick.target().mode=Battle.FRIEND;
  reject(()->make(quick),"missing friend");
  scopeIsolation(saved);
  legacyRoster(saved);
  soloAccounts();
  friendEditing();
  dailySelection(saved);
  realmDefaults();
  PlanDraft single=new PlanDraft(null,false,false,false);
  check(make(single).battle.ownerSolo(),"single device uses owner only");
  single.fight(false);check(make(single).dailyMask()==1&&!single.panel(),"owner daily");
  single.name="123456789012345678901234567😀甲乙丙";
  RunPlan longName=make(single);
  RunPlan shortCopy=make(new PlanDraft(longName,true,false,true));
  check(shortCopy.name.endsWith("（复制）")&&shortCopy.name.length()<=RunPlan.MAX_NAME,"copy keeps valid Unicode");
  PlanDraft restored=new PlanDraft(make(single),false,false,true);
  restored.fight(true);
  check(restored.daily()&&restored.selection(true).ownerSolo(),"single daily to battle");
  System.out.println("Plan draft checks passed: "+checks);
 }
}
