package dev.y700.duallab;

final class RealmDueTest {
 private static int checks;
 private static void check(boolean expected){
  if(!expected)throw new AssertionError("check "+(checks+1));
  checks++;
 }
 private static void reject(Runnable fn){
  try{fn.run();}catch(IllegalArgumentException expected){checks++;return;}
  throw new AssertionError("accepted invalid reminder after "+checks+" checks");
 }
 private static final long WALL=1750000000000L,ELAPSED=1300000L,HOUR=3600000L;
 private static final int BOOT=12;
 private static RunPlan plan(String id,String alias){
  RealmOptions.Rule rule=new RealmOptions.Rule(RealmOptions.TAIKO,4,true);
  return RunPlan.dailyOnly(id,"日常",3,RunPlan.dailyScope(0,900,alias,"",3))
   .withRealm(new RealmOptions(new RealmOptions.Side(null,rule,RealmOptions.PEER),
      new RealmOptions.Side(rule,null,RealmOptions.PEER),true));
 }
 private static void fixedColumns(){
  RealmOptions.Rule rule=new RealmOptions.Rule(RealmOptions.TAIKO,4,true);
  for(int kind:new int[]{RealmOptions.PEER,RealmOptions.FRIENDS}){
   RealmOptions.Side fixed=new RealmOptions.Side(rule,rule,kind,RealmOptions.N,4,false,false,0,false,false);
   RunPlan p=plan("fixed","").withRealm(new RealmOptions(fixed,fixed,true));
   String portrait="0B2"+new String(new char[90]).replace('\0','R');
   RealmDue pending=RealmDue.create(p,0,"甲","乙",true,HOUR,WALL,ELAPSED,BOOT);
   check(!pending.hasPortrait()&&!pending.matchesPortrait(portrait));
   RealmDue bound=pending.bindPortrait(portrait,null);
   check(bound.encode().startsWith("3|")&&!bound.encode().contains(portrait));
   RealmDue due=RealmDue.decode(bound.delivered().retry().encode());
   check(due!=null&&due.authorizes(p)&&due.matchesPortrait(portrait));
   check(due.matchesPortrait("0L2"+portrait.substring(3)));
   check(!due.matchesPortrait("0B3"+portrait.substring(3))&&!due.matchesPortrait("1B2"+portrait.substring(3)));
   check(!due.matchesPortrait(portrait.substring(0,92)+"S")&&!due.matchesPortrait(null));
   check(RealmDue.decode(bound.encode()+"|")==null&&RealmDue.decode(bound.encode().substring(0,bound.encode().length()-1))==null);
   check(RealmDue.create(p,0,"甲","乙",true,HOUR-1000,WALL,ELAPSED,BOOT)
       .bindPortrait(null,due).matchesPortrait(portrait));
   check(!RealmDue.create(p,0,"甲","乙",true,HOUR-60000,WALL,ELAPSED,BOOT).bindPortrait(null,due).hasPortrait());
   check(!RealmDue.create(p,0,"丁","乙",true,HOUR,WALL,ELAPSED,BOOT).bindPortrait(null,due).hasPortrait());
   check(!RealmDue.create(p,1,"甲","乙",true,HOUR,WALL,ELAPSED,BOOT).bindPortrait(null,due).hasPortrait());
   if(kind==RealmOptions.PEER)
    check(!RealmDue.create(p,0,"甲","丙",true,HOUR,WALL,ELAPSED,BOOT).bindPortrait(null,due).hasPortrait());
  }
 }
 public static void main(String[] args){
  fixedColumns();
  RunPlan p=plan("daily","one");
  String role="庭院号1";
  RunPlan owner=p.withRealm(p.realm.withReminder(1,false));
  reject(()->RealmDue.create(owner,1,role,false,HOUR,WALL,ELAPSED,BOOT));
  check(RealmDue.create(owner,0,role,"搭档",true,HOUR,WALL,ELAPSED,BOOT).matchesPlan(owner));
  for(String invalid:new String[]{null,"","  ",role})
   reject(()->RealmDue.create(p,0,role,invalid,true,HOUR,WALL,ELAPSED,BOOT));
  RealmDue d=RealmDue.create(p,0,role,"搭档",true,HOUR,WALL,ELAPSED,BOOT);
  RealmDue copy=RealmDue.decode(d.encode());
  check(copy!=null&&copy.key().equals(d.key())&&copy.encode().equals(d.encode()));
  check(copy.matchesPlan(p)&&copy.matchesRole(role));
  check(copy.matchesPeer("搭档")&&!copy.matchesPeer("其他")&&!copy.matchesPeer(null));
  check(!copy.encode().contains("搭档")&&copy.encode().startsWith("2|"));
  String encoded=d.delivered().encode();
  String legacy="1"+encoded.substring(1,encoded.lastIndexOf('|'));
  RealmDue unbound=RealmDue.decode(legacy);
  check(unbound!=null&&unbound.matchesPlan(p)&&!unbound.authorizes(p));
  check(RealmDue.decode(legacy+"|extra")==null&&RealmDue.decode(encoded.substring(0,encoded.length()-1))==null);
  check(RealmDue.decode("1"+encoded.substring(1))==null&&RealmDue.decode("2"+legacy.substring(1))==null);
  check(!copy.matchesPlan(plan("daily","changed"))&&!copy.matchesPlan(plan("other","one")));
  check(!copy.matchesPlan(p.withRealm(RealmOptions.OFF)));
  check(!copy.matchesPlan(null)&&!copy.matchesRole(null)&&!copy.matchesRole("庭院号2"));
  check(!d.encode().contains(role)&&!d.encode().contains(p.encode()));
  check(!d.key().equals(RealmDue.key(p.id,1,true)));
  check(!d.key().equals(RealmDue.key(p.id,0,false)));
  check(!d.key().equals(RealmDue.key("other",0,true)));
  // Use the observed countdown even after clock corrections. After a reboot,
  // a saved wall deadline lets the next manual app launch re-arm a reminder.
  check(d.remaining(WALL,ELAPSED,BOOT)==HOUR);
  check(d.remaining(WALL+2*HOUR,ELAPSED+500,BOOT)==HOUR-500);
  check(d.remaining(WALL+HOUR,50,BOOT+1)==0);
  check(d.remaining(WALL+HOUR-1,50,-1)==1);
  check(!d.ready(d.nonce,1)&&d.ready(d.nonce,0)&&d.ready(d.nonce,-1));
  check(!d.ready("wrong",0)&&!d.ready(null,0)&&!d.ready(d.nonce,-6*HOUR));
  check(!d.canRenew(d.nonce,0)); // Undelivered alarms cannot be turned into clicks.
  RealmDue sent=RealmDue.decode(d.delivered().encode());
  check(sent!=null&&!sent.ready(d.nonce,0)&&sent.canRenew(d.nonce,0));
  check(!sent.canRenew("wrong",0)&&!sent.canRenew(d.nonce,1)&&!sent.canRenew(d.nonce,-6*HOUR));
  RealmDue retry=RealmDue.decode(sent.retry().encode());
  check(retry.authorizes(p)&&retry.matchesPeer("搭档")&&retry.matchesRole(role)&&retry.key().equals(sent.key()));
  check(retry.canRenew(retry.nonce,0)&&!retry.canRenew(sent.nonce,0));
  check(retry.remaining(WALL,ELAPSED,BOOT)==HOUR&&retry.remaining(WALL+HOUR,12,BOOT+1)==0);
  check(!retry.canRenew(retry.nonce,-RealmDue.WINDOW));
  RealmDue next=RealmDue.create(p,0,role,"搭档",true,6*HOUR,WALL,ELAPSED,BOOT);
  check(next.key().equals(d.key())&&!next.nonce.equals(d.nonce));
  check(!next.ready(d.nonce,0)&&!next.delivered().canRenew(d.nonce,0));
  RealmDue card=RealmDue.create(p,1,role,false,24*HOUR,WALL,ELAPSED,BOOT);
  check(card.ready(card.nonce,0)&&!card.canRenew(card.nonce,0));
  check(card.encode().startsWith("1|")&&card.matchesPeer("新搭档")&&card.matchesPeer(null));
  RealmDue postedCard=RealmDue.decode(card.delivered().encode());
  check(postedCard!=null&&postedCard.canRenew(card.nonce,0)&&!postedCard.foster&&postedCard.side==1);
  check(postedCard.authorizes(p)&&!card.authorizes(p)&&!postedCard.authorizes(p.withRealm(RealmOptions.OFF)));
  check(!postedCard.authorizes(null)&&sent.authorizes(p));
  check(!postedCard.canRenew(d.nonce,0)&&!postedCard.canRenew(card.nonce,1)&&
     !postedCard.canRenew(card.nonce,-RealmDue.WINDOW));
  for(long duration:new long[]{0,-1,6*HOUR+1,Long.MAX_VALUE})
   reject(()->RealmDue.create(p,0,role,"搭档",true,duration,WALL,ELAPSED,BOOT));
  reject(()->RealmDue.create(p.withRealm(RealmOptions.OFF),0,role,true,HOUR,WALL,ELAPSED,BOOT));
  reject(()->RealmDue.create(p.withRealm(new RealmOptions(p.realm.side(0),p.realm.side(1),false)),
      0,role,true,HOUR,WALL,ELAPSED,BOOT));
  reject(()->RealmDue.create(p,1,role,true,HOUR,WALL,ELAPSED,BOOT));
  reject(()->RealmDue.create(p,0,role,false,HOUR,WALL,ELAPSED,BOOT));
  reject(()->RealmDue.create(p,0,"",true,HOUR,WALL,ELAPSED,BOOT));
  reject(()->RealmDue.create(p,2,role,true,HOUR,WALL,ELAPSED,BOOT));
  reject(()->RealmDue.create(p,0,role,"搭档",true,HOUR,Long.MAX_VALUE,ELAPSED,BOOT));
  for(String bad:new String[]{null,"",d.encode()+"|extra",d.encode().substring(1),
    d.encode().replace(d.nonce,"bad"),d.encode().replace("daily","bad/id")})
   check(RealmDue.decode(bad)==null);
  System.out.println("RealmDueTest "+checks+" checks passed");
 }
}
