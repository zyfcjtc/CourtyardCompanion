package dev.y700.duallab;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import static dev.y700.duallab.DailyFinish.Action.*;
import static dev.y700.duallab.DailyFinish.View.*;

/** Exercise the installed parser together with the real close-and-reward gates. */
final class DailyRulesTest {
 private static int checks;
 private static String stock;
 private static void check(boolean ok,String label){
  if(!ok)throw new AssertionError(label);
  checks++;
 }
 private static DailyRules parse(String source)throws IOException{
  return DailyRules.parse(source.getBytes(StandardCharsets.UTF_8));
 }
 private static void reject(String source){
  try{parse(source);throw new AssertionError("accepted invalid rules");}
  catch(IOException expected){checks++;}
 }
 private static DailyFinish run(DailyRules rules,boolean hana,int bonus){
  return new DailyFinish(hana,true,bonus,1,1,new Object(),0,101,-1,-1,1,rules);
 }
 private static long now;
 private static void see(DailyFinish d,DailyFinish.View view,int frames,DailyFinish.Action action){
  for(int i=1;i<=frames;i++){
   DailyFinish.Action got=d.observe(0,view,now+=350,view==CLEAR?100:-1,view==CLEAR,42,90);
   check(got==(i==frames?action:WAIT),view+" frame "+i+" "+got);
  }
  if(action!=WAIT&&action!=COMPLETE)d.sent(0,action,now);
 }
 private static void receiver(DailyRules rules,boolean recheck){
  DailyFinish d=run(rules,true,0);
  see(d,ENTRY,2,ENTER);
  see(d,DailyFinish.View.CLAIM,2,DailyFinish.Action.CLAIM);
  see(d,REWARDS_TAB,3,WAIT); // No tab selection until a real receipt.
  see(d,REWARD,2,DISMISS);
  see(d,REWARDS_TAB,3,recheck?SELECT_TASK:WAIT);
  see(d,REWARDS_TAB,24,WAIT); // No second selection, even after 5 s.
  see(d,DailyFinish.View.CLAIM,4,WAIT);
  check(!d.hanaComplete()&&!d.authorize(now,true),"navigation cannot authorize shutdown");
  see(d,CLEAR,2,BACK);
  see(d,YARD,2,COMPLETE);
  check(d.authorize(now,true),"verified home and lid");
 }
 public static void main(String[] args)throws Exception{
  stock=new String(Files.readAllBytes(Paths.get("assets/daily.rules")),StandardCharsets.US_ASCII);
  DailyRules defaults=parse(stock);
  for(DailyRules.Event event:DailyRules.Event.values()){
   DailyRules.Rule row=defaults.row(event);
   check(row.action==event.stock.action&&row.frames==event.stock.frames&&row.retryMs==event.stock.retryMs,
       "default table changed: "+event);
  }
  receiver(DailyRules.DEFAULT,false);
  receiver(defaults,false);
  receiver(parse(stock.replace("CHECK_TAB WAIT 2","CHECK_TAB SELECT_TASK 3")),true);
  DailyRules slow=parse(stock.replace("MAP TREE 2 5000","MAP TREE 3 7000")
      .replace("ENTRY ENTER 2 5000","ENTRY ENTER 2 0").replace("PACKET OPEN_PACKET 2","PACKET OPEN_PACKET 4")
      .replace("UNCONFIRMED BACK 6","UNCONFIRMED BACK 8"));
  DailyFinish d=run(slow,true,1);
  see(d,MAP,3,TREE);
  now+=5000;
  see(d,MAP,5,WAIT);see(d,MAP,3,TREE);
  see(d,MAP,28,WAIT);
  see(d,PACKET,5,WAIT);
  see(d,BONUS,2,SHOW_BONUS);
  see(d,GOLD,2,DISABLE_BONUS);see(d,GOLD,22,WAIT);
  see(d,ENTRY,5,WAIT);
  see(d,RED,2,HIDE_BONUS);
  see(d,PACKET,4,OPEN_PACKET);
  see(d,ENTRY,4,WAIT);
  see(d,MAIL_PROMPT,2,CONFIRM_MAIL);see(d,MAIL_PROMPT,20,WAIT);
  see(d,MAIL_REWARD,2,DISMISS_MAIL);
  see(d,ENTRY,2,ENTER);see(d,ENTRY,21,WAIT);
  for(int i=1;i<=8;i++)check(d.observe(0,CLEAR,now+=350,100,false)==(i==8?BACK:WAIT),"lid pending");
  see(d,YARD,2,COMPLETE);
  check(!d.authorize(now,true),"100 without proof keeps game");
  d=run(slow,false,0);
  see(d,PACKET,4,WAIT);see(d,ENTRY,2,COMPLETE);
  check(!d.rewardSeen(0),"disabled Hana");
  for(String[] invalid:new String[][]{
    {"daily-v1","daily-v2"},{"SCROLL OPEN","SCROLL CLAIM"},{"MAP TREE","MAP COMPLETE"},
    {"GOLD DISABLE_BONUS","GOLD HIDE_BONUS"},{"REWARD DISMISS","REWARD CONFIRM_MAIL"},
    {"CHECK_TAB WAIT","CHECK_TAB CLAIM"},{"CHECK_TAB WAIT 2 0","CHECK_TAB SELECT_TASK 3 5000"},
    {"CLAIM CLAIM 2 0","CLAIM CLAIM 2 5000"},{"5000","4999"},{"5000","10001"},
    {"YARD_NOTE OPEN_NOTE","YARD_NOTE ONE_CLICK"},{"YARD_NOTE OPEN_NOTE 2","YARD_NOTE OPEN_NOTE 1"},
    {"YARD_DAILY SELECT_DAILY","YARD_DAILY ONE_CLICK"},{"ONE_CLICK 1 0","ONE_CLICK 1 5000"},
    {"PICK_RIGHTMOST 1","PICK_LEFTMOST 1"},{"EXTRACT 1 0","EXTRACT 1 6000"},
    {"CLOSE_FORTUNE 2","CLOSE_FORTUNE 1"},{"SKIP_CARD 1","SKIP_CARD 0"},
    {"CLOSE_CARD 1","CLOSE_CARD 7"},{"MAP TREE 2","MAP TREE 1"},{"UNCONFIRMED BACK 6","UNCONFIRMED BACK 5"},
    {"CLEAR BACK 3","CLEAR BACK 2"},{"PACKET OPEN_PACKET 2","PACKET OPEN_PACKET 200"},
    {"5000","9999999999999999"},{"MAP TREE 2 5000\n",""},{"MAP TREE","MAP\tTREE"},
    {"CLAIM CLAIM","CLAIM 命令"},{"ENTRY ENTER","ENTRY 240 350"},{"MAP TREE 2","MAP TREE 02"}
  })reject(stock.replace(invalid[0],invalid[1]));
  reject(stock+"CLAIM CLAIM 2 0\n");reject(stock+"EXEC arbitrary\n");
  reject("");reject(stock+"\n");reject(new String(new char[4097]));
  System.out.println("Daily rule checks passed: "+checks);
 }
}
