package dev.y700.duallab;

/** Evidence for one character's daily list. Returning home alone proves nothing. */
final class YardDaily {
 enum Return { RECHECK, STOP, FINISHED }
 private boolean claimed,empty,reviewed,home;
 void reward(){claimed=true;}
 void noTasks(){empty=true;}
 boolean received(){return claimed;}
 boolean resolved(){return claimed||empty;}
 boolean verified(){return resolved()&&home;}
 Return atHome(){
  if(resolved()){home=true;return Return.FINISHED;}
  if(reviewed)return Return.STOP;
  reviewed=true;
  return Return.RECHECK;
 }
 String summary(){return claimed?"庭院事务已领奖":empty?"庭院事务无待办":"庭院事务待核对";}
}
