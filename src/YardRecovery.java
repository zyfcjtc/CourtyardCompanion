package dev.y700.duallab;

/** One recovery per side and navigation phase, on consecutive fresh frames only. */
final class YardRecovery {
 private static final long FRESH_MS=1650;
 private long first=-1,last=-1,lastYard=-1;
 private volatile long sent=-1;
 private volatile boolean done;
 boolean available(){return sent<0;}
 boolean waiting(){return !available()&&!done;}
 boolean expired(long now){return waiting()&&now-sent>=9000;}
 // A transition discards evidence but never grants another tree tap.
 void clear(){first=last=lastYard=-1;}
 boolean observe(long now,boolean both){
  if(!available()||!both){clear();return false;}
  if(last<0||now<=last||now-last>1600)first=now;
  last=now;
  return now-first>=1000;
 }
 void tapped(long now){
  if(available()){clear();sent=now;}
 }
 boolean confirmed(long now,boolean yard){
  if(!yard||now<=lastYard){lastYard=-1;return false;}
  first=last=-1;
  boolean recent=lastYard>=0&&now-lastYard<=FRESH_MS;
  lastYard=now;
  return recent;
 }
 boolean arrived(long now,boolean yard){
  if(!waiting()||expired(now))return false;
  if(now<=sent){lastYard=-1;return false;}
  if(!confirmed(now,yard))return false;
  done=true;return true;
 }

 // A single participant's route. Only pure navigation controls are eligible.
 // Compare the matched center, not the offset used to send the actual tap.
 static final class Route {
  enum Step { EXPLORE, MAP, BOSS, FLOOR, PRESET, CLOSE }
  enum Decision { SEND, WAIT, RETRY, STUCK }
  private Step last;
  private int visited,x,y,unreadableFloor;
  private long sent,proof=-1;
  private boolean retried;
  void interrupt(){proof=-1;}
  void restart(){last=null;visited=unreadableFloor=0;interrupt();}
  // Walking the map must not consume the picker's own recognition budget.
  boolean waitForFloor(int level){return level==0&&++unreadableFloor<5;}
  Decision next(Step step,int x,int y,long now){
   if(last!=step){
    interrupt();
    return (visited&(1<<step.ordinal()))==0?Decision.SEND:Decision.STUCK;
   }
   if(retried)return now-sent>=3000?Decision.STUCK:Decision.WAIT;
   if(now-sent<5000||Math.abs(this.x-x)>4||Math.abs(this.y-y)>4){
    interrupt();return Decision.WAIT;
   }
   if(now<=proof){interrupt();return Decision.WAIT;}
   boolean stable=proof>=0&&now-proof<=FRESH_MS;
   proof=stable?-1:now;
   return stable?Decision.RETRY:Decision.WAIT;
  }
  void sent(Step step,int x,int y,long now){
   retried=last==step;visited|=1<<step.ordinal();last=step;
   this.x=x;this.y=y;sent=now;interrupt();
  }
 }
}
