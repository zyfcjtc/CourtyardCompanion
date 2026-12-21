package dev.y700.duallab;

/** One run only. Each participating lane must return to a fresh, unobstructed yard. */
final class DailyFinish {
 // A separate bridge operation. A short pair request must never imply owner-only consent.
 static final int STOP_OWNER=14;
 enum View { UNKNOWN, MAP, YARD, SCROLL, BONUS, GOLD, RED, PACKET, MAIL_PROMPT, MAIL_REWARD,
             ENTRY, REWARDS_TAB, CLAIM, REWARD, CLEAR }
 enum Action { WAIT, TREE, OPEN, SHOW_BONUS, DISABLE_BONUS, HIDE_BONUS, OPEN_PACKET, CONFIRM_MAIL,
               DISMISS_MAIL, ENTER, SELECT_TASK, CLAIM, DISMISS, BACK, COMPLETE,
               OPEN_NOTE, SELECT_DAILY, ONE_CLICK, PICK_RIGHTMOST, EXTRACT, CLOSE_FORTUNE, SKIP_CARD, CLOSE_CARD }
 private enum Step { ARRIVE, MENU, OPENED, PANEL, CHECK_RED, MAIL_PROMPT, MAIL_REWARD, LIST, TASKS, POPUP, CHECK, RECHECK, RETURN }
 private static final long FRESH_MS=1650;
 private final DailyRules rules;

 final boolean hana,closeGames;
 final int dailyMask,bonusMask;
 private volatile int pendingBonus;
 final int generation,serial,user0,display0,user1,display1;
 final Object service;
 private final Side[] sides={new Side(),new Side()};
 private boolean consumed;
 DailyFinish(boolean hana,boolean close,int bonusMask,int token,int queue,Object service,int u0,int d0,int u1,int d1){
  this(hana,close,bonusMask,token,queue,service,u0,d0,u1,d1,3);
 }
 DailyFinish(boolean hana,boolean close,int bonusMask,int token,int queue,Object service,int u0,int d0,int u1,int d1,int dailyMask){
  this(hana,close,bonusMask,token,queue,service,u0,d0,u1,d1,dailyMask,DailyRules.DEFAULT);
 }
 DailyFinish(boolean hana,boolean close,int bonusMask,int token,int queue,Object service,int u0,int d0,int u1,int d1,int dailyMask,DailyRules rules){
  this.rules=rules;
  if(dailyMask!=1&&dailyMask!=3)throw new IllegalArgumentException("无效的日常参与账号");
  if((bonusMask&~dailyMask)!=0)throw new IllegalArgumentException("无效的御魂参与账号");
  this.dailyMask=dailyMask;
  this.bonusMask=pendingBonus=bonusMask;
  this.hana=hana;closeGames=close;generation=token;serial=queue;this.service=service;
  user0=u0;display0=d0;user1=dailyMask==3?u1:-1;display1=dailyMask==3?d1:-1;
 }
 private boolean participates(int id){return id==0||id==1&&dailyMask==3;}
 boolean needsBonus(int id){return participates(id)&&(pendingBonus&(1<<id))!=0;}
 boolean bonusPending(){return pendingBonus!=0;}
 boolean readingBonus(int id){
  if(!participates(id))return false;
  Step stage=sides[id].step;
  return stage==Step.PANEL||stage==Step.CHECK_RED;
 }
 boolean canCheckPacket(int id){
  if(!hana||bonusPending()||!participates(id)||sides[id].packetTapped)return false;
  Step stage=sides[id].step;
  return stage==Step.ARRIVE||stage==Step.MENU||stage==Step.OPENED;
 }
 boolean awaitingMailPrompt(int id){return participates(id)&&sides[id].step==Step.MAIL_PROMPT;}
 boolean awaitingMailReward(int id){return participates(id)&&sides[id].step==Step.MAIL_REWARD;}
 boolean matches(int token,int queue,Object binder,int u0,int d0,int u1,int d1){
  return generation==token&&serial==queue&&service!=null&&service==binder
    &&u0>=0&&d0>0&&user0==u0&&display0==d0
    &&(dailyMask==1||u1>0&&u0!=u1&&d1>0&&d0!=d1&&user1==u1&&display1==d1);
 }
 private static final class Side {
  Step step=Step.ARRIVE,prior;
  View last=View.UNKNOWN;
  long seen,home;
  int count,x,y;
  Action retry;
  long retryAt;
  int sentX,sentY;
  boolean retrying;
  int progress=-1;
  boolean packetTapped,reward,opened;
  Action move(Step next,Action action){
   prior=step;step=next;count=0;return action;
  }
  boolean ready(long now){return home>0&&now>=home&&now-home<=FRESH_MS;}
 }
 // Call only after confirmed dispatch. Repeating a navigation tap neither
 // advances the step nor earns any more time from the stage watchdog.
 boolean sent(int id,Action action,long now){
  Side s=sides[id];
  s.prior=null;
  if(s.retrying){s.retrying=false;return true;}
  DailyRules.Rule rule=rules.match(s.last,s.step==Step.RECHECK,s.progress,s.opened);
  if(rule.retryMs>0&&rule.action==action&&s.x>0&&s.y>0){
   s.retry=action;s.retryAt=now+rule.retryMs;s.sentX=s.x;s.sentY=s.y;
  }
  return false;
 }
 boolean rewardSeen(int id){return sides[id].reward;}
 // Only a definite pre-dispatch refusal is reversible. Never retry an
 // ambiguous Binder result or roll back a durable Hana result.
 void refused(int id,Action action){
  Side s=sides[id];
  // A refused second dispatch cannot undo the first successful dispatch.
  if(s.retrying){s.retrying=false;return;}
  if(s.prior==null||action==Action.BACK||action==Action.WAIT||action==Action.COMPLETE)return;
  s.step=s.prior;s.prior=null;s.count=0;s.last=View.UNKNOWN;
  if(action==Action.OPEN_PACKET)s.packetTapped=false;
  if(action==Action.DISMISS)s.reward=false;
  if(action==Action.HIDE_BONUS)pendingBonus|=1<<id;
 }
 int progress(int id){return sides[id].progress;}
 boolean chestOpened(int id){return sides[id].opened;}
 boolean hanaComplete(){return !hana||sides[0].opened&&(dailyMask==1||sides[1].opened);}
 // A stable sub-100 score settles the read, not the achievement. At 100 we
 // still need the open lid; an unreadable or conflicting score cannot retire a game.
 private boolean hanaRead(int id){
  return chestOpened(id)||progress(id)>=0&&progress(id)<100;
 }
 boolean hanaRead(){return !hana||hanaRead(0)&&(dailyMask==1||hanaRead(1));}
 boolean ready(long now){return !bonusPending()&&sides[0].ready(now)&&(dailyMask==1||sides[1].ready(now));}
 boolean authorized(long now){return consumed&&ready(now);}
 boolean authorize(long now,boolean verified){
  if(consumed||!closeGames||!verified||!hanaRead()||!ready(now)
     ||!matches(generation,serial,service,user0,display0,user1,display1))return false;
  consumed=true;
  return true;
 }
 Action observe(int id,View view,long now){
  return observe(id,view,now,-1,false);
 }
 Action observe(int id,View view,long now,int points,boolean open){
  return observe(id,view,now,points,open,-1,-1);
 }
 Action observe(int id,View view,long now,int points,boolean open,int x,int y){
  if(!participates(id))return Action.WAIT;
  Side s=sides[id];
  if(consumed||now<=s.seen)return Action.WAIT;
  s.home=0;
  if(view==View.PACKET&&(!canCheckPacket(id)||x<=0||y<=0))view=View.UNKNOWN;
  // A different page, overlay, missing control or displaced target cancels
  // the old retry, even if the original view later reappears.
  if(s.retry!=null&&(view!=s.last||x<=0||y<=0||Math.abs(x-s.sentX)>4||Math.abs(y-s.sentY)>4))
   s.retry=null;
  if(view!=s.last||now-s.seen>FRESH_MS||Math.abs(x-s.x)>4||Math.abs(y-s.y)>4)s.count=0;
  s.x=x;s.y=y;
  // Only count a stable, unobstructed Today page. Ignore numbers under the
  // receipt or while the claim is animating. An open chest proves the cap.
  boolean checking=s.step==Step.CHECK||s.step==Step.RECHECK;
  if(view==View.CLEAR&&(s.step==Step.LIST||s.step==Step.TASKS||checking)){
   if(points<0||points>100)points=-1;
   if(open&&points>=0&&points<100){open=false;points=-1;}
   if(open)points=100;
   if(points!=s.progress||open!=s.opened)s.count=0;
   s.progress=points;s.opened=open;
  }
  s.last=view;s.seen=now;
  if(s.retry!=null&&now<s.retryAt)return Action.WAIT;
  DailyRules.Rule rule=rules.match(view,checking,s.progress,s.opened);
  if(view==View.UNKNOWN||++s.count<rule.frames)return Action.WAIT;
  if(s.retry!=null){
   Action action=s.retry;
   s.retry=null;s.retrying=true;s.count=0;
   return action;
  }
  if(view==View.PACKET){
   s.packetTapped=true;
   return s.move(Step.MAIL_PROMPT,rule.action);
  }
  boolean yard=view==View.YARD||view==View.SCROLL||view==View.ENTRY||view==View.BONUS;
  boolean menu=hana||needsBonus(id);
  switch(s.step){
   case ARRIVE:
    if(view==View.MAP)return s.move(menu?Step.MENU:Step.RETURN,rule.action);
    if(!yard)return Action.WAIT;
    if(!menu){s.step=Step.RETURN;break;}
    s.step=Step.MENU;
    // A completed daily without battle can already be in the expanded yard.
   case MENU:
    if(view==View.SCROLL)return s.move(Step.OPENED,rule.action);
   case OPENED:
    if(needsBonus(id)&&view==View.BONUS)return s.move(Step.PANEL,rule.action);
    if(hana&&!bonusPending()&&view==View.ENTRY)return s.move(Step.LIST,rule.action);
    return Action.WAIT;
   case PANEL:
    if(view==View.GOLD)return s.move(Step.CHECK_RED,rule.action);
    // Already red: do not toggle. After a tap never send a second one.
   case CHECK_RED:
    if(view!=View.RED)return Action.WAIT;
    pendingBonus&=~(1<<id);
    return s.move(hana?Step.MENU:Step.RETURN,rule.action);
   case MAIL_PROMPT:
    if(view==View.MAIL_PROMPT)return s.move(Step.MAIL_REWARD,rule.action);
    return Action.WAIT;
   case MAIL_REWARD:
    // The yard can flash briefly before the mail receipt. Recheck the scroll only after dismissal.
    if(view==View.MAIL_REWARD)return s.move(Step.MENU,rule.action);
    return Action.WAIT;
   case LIST:
    if(view==View.REWARDS_TAB)return s.move(Step.TASKS,rule.action);
    // The game can also open directly on the task list.
   case TASKS:
    if(view==View.CLAIM)return s.move(Step.POPUP,rule.action);
    if(view==View.CLEAR)return s.move(Step.RETURN,rule.action);
    return Action.WAIT;
   case POPUP:
    if(view==View.REWARD){s.reward=true;return s.move(Step.CHECK,rule.action);}
    return Action.WAIT;
   case CHECK:
    // Some versions return to the rewards tab after the receipt. An opt-in
    // navigation may select Today once, but can never reopen the claim step.
    if(view==View.REWARDS_TAB&&rule.action==Action.SELECT_TASK)return s.move(Step.RECHECK,rule.action);
   case RECHECK:
    if(view==View.CLEAR)return s.move(Step.RETURN,rule.action);
    return Action.WAIT;
   case RETURN:
    if(!yard)return Action.WAIT;
    break;
  }
  s.home=now;
  return ready(now)?Action.COMPLETE:Action.WAIT;
 }
}
