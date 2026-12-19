package dev.y700.duallab;

final class BattleLimitTest {
 static int n;
 static void check(boolean ok){if(!ok)throw new AssertionError("BattleLimit check "+n);n++;}
 public static void main(String[] args){
  for(int bad:new int[]{-1,1000,Integer.MAX_VALUE}){
   try{new BattleLimit(bad);throw new AssertionError();}catch(IllegalArgumentException expected){}
  }
  for(int minutes:new int[]{0,1,2,30,999})for(long now:new long[]{0,1,0x7ffffff0L,0xfffffff0L,0x123456789abcdL}){
   BattleLimit b=new BattleLimit(minutes);
   check(b.mayStart(0,3,now)&&!b.expired(now+99_999_999L)&&b.elapsed(now)==0);
   b.beforeFirstTap(now);
   long until=minutes==0?Long.MAX_VALUE:now+minutes*60_000L;
   check(until==b.deadline()&&BattleLimit.absolute((int)(until>>>32),(int)until)==until);
   b.beforeFirstTap(now+1234);
   check(b.deadline()==until&&b.elapsed(now+2345)==2345);
   check(!b.mayStart(3,3,now)&&!b.mayRenew(2,3,now));
   check(b.mayStart(2,3,until-1)&&b.mayRenew(1,3,until-1));
   if(minutes==0)continue;
   check(!b.mayStart(2,3,until)&&!b.mayRenew(1,3,until));
   check(!b.mayStart(1,3,until+1)&&!BattleLimit.allows(until,until));
   check(b.expired(now-1));
  }
  BattleLimit w=new BattleLimit(1);
  check(!w.requestWrap(4000)&&!w.closed(4000));
  w.beforeFirstTap(5000);
  check(w.requestWrap(5001)&&!w.expired(5001)&&w.closed(5001)&&w.wrapRequested());
  check(!w.mayRenew(0,5,5002)&&!w.mayStart(1,5,5002)&&!w.requestWrap(5003));
  check(w.deadline()==65000&&w.elapsed(65001)==60001&&w.expired(65001));
  BattleLimit late=new BattleLimit(1);late.beforeFirstTap(0);
  check(!late.requestWrap(60000)&&!late.wrapRequested());
  System.out.println("BattleLimit: "+n+" checks passed");
 }
}
