package dev.y700.duallab;

final class YardDailyTest {
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 public static void main(String[] args){
  YardDaily left=new YardDaily(),right=new YardDaily();
  left.reward();
  check(!left.verified()&&!right.resolved());
  check(left.atHome()==YardDaily.Return.FINISHED&&left.verified());
  check(!right.verified()&&right.atHome()==YardDaily.Return.RECHECK);
  right.noTasks();
  check(!right.received()&&!right.verified());
  check(right.atHome()==YardDaily.Return.FINISHED&&right.verified());
  check(left.summary().contains("已领奖")&&right.summary().contains("无待办"));
  YardDaily missing=new YardDaily();
  check(missing.atHome()==YardDaily.Return.RECHECK);
  check(missing.atHome()==YardDaily.Return.STOP&&!missing.verified());
  System.out.println("Daily reward, empty list, independent returns and missing result passed");
 }
}
