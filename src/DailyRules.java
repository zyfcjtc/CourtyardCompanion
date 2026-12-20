package dev.y700.duallab;

import dev.y700.duallab.DailyFinish.Action;
import dev.y700.duallab.DailyFinish.View;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** A total, bounded table. The APK owns all state transitions, targets and authority. */
final class DailyRules {
 static final class Rule {
  final Action action;
  final int frames,retryMs;
  private Rule(Action action,int frames,int retryMs){
   this.action=action;this.frames=frames;this.retryMs=retryMs;
  }
 }
 // Each row fixes its event, permitted action and minimum evidence. An updated
 // table may delay or suppress retries, never introduce a new retry target.
 enum Event {
  MAP(View.MAP,Action.TREE,2,5000),
  SCROLL(View.SCROLL,Action.OPEN,2,5000),
  BONUS(View.BONUS,Action.SHOW_BONUS,2,0),
  GOLD(View.GOLD,Action.DISABLE_BONUS,2,0),
  RED(View.RED,Action.HIDE_BONUS,2,0),
  PACKET(View.PACKET,Action.OPEN_PACKET,2,0),
  MAIL_PROMPT(View.MAIL_PROMPT,Action.CONFIRM_MAIL,2,0),
  MAIL_REWARD(View.MAIL_REWARD,Action.DISMISS_MAIL,2,0),
  ENTRY(View.ENTRY,Action.ENTER,2,5000),
  REWARDS_TAB(View.REWARDS_TAB,Action.SELECT_TASK,2,5000),
  CLAIM(View.CLAIM,Action.CLAIM,2,0),
  REWARD(View.REWARD,Action.DISMISS,2,0),
  CHECK_TAB(null,Action.WAIT,2,0),
  CLEAR(View.CLEAR,Action.BACK,3,0),
  OPEN_AFTER_RECEIPT(null,Action.BACK,2,0),
  UNCONFIRMED(null,Action.BACK,6,0),
  YARD_NOTE(null,Action.OPEN_NOTE,2,5000),
  YARD_DAILY(null,Action.SELECT_DAILY,1,0),
  YARD_COMPLETE(null,Action.ONE_CLICK,1,0),
  SIX_PROMPT(null,Action.PICK_RIGHTMOST,1,0),
  MAX_PROMPT(null,Action.EXTRACT,1,0),
  FORTUNE(null,Action.CLOSE_FORTUNE,2,0),
  CARD_SKIP(null,Action.SKIP_CARD,1,0),
  CARD_RESULT(null,Action.CLOSE_CARD,1,0);

  final View view;
  final Rule stock;
  Event(View view,Action action,int frames,int retryMs){
   this.view=view;stock=new Rule(action,frames,retryMs);
  }
  Rule decode(String line)throws IOException{
   String[] f=line.split(" ",-1);
   if(f.length==4&&f[0].equals(name())&&f[2].matches("[1-9][0-9]?")&&f[3].matches("0|[1-9][0-9]{3,4}")){
    int frames=Integer.parseInt(f[2]),delay=Integer.parseInt(f[3]);
    Action action=this==CHECK_TAB&&f[1].equals("SELECT_TASK")?Action.SELECT_TASK:stock.action;
    if(f[1].equals(action.name())&&frames>=stock.frames&&frames<=(this==UNCONFIRMED?12:6)
        &&(delay==0||stock.retryMs>0&&delay>=stock.retryMs&&delay<=10000))
     return new Rule(action,frames,delay);
   }
   throw new IOException("日常规则无效："+name());
  }
 }

 static final DailyRules DEFAULT=new DailyRules(null);
 private final Rule[] views=new Rule[View.values().length];
 private final Rule[] rows;
 private DailyRules(Rule[] rows){
  views[View.UNKNOWN.ordinal()]=views[View.YARD.ordinal()]=new Rule(Action.WAIT,2,0);
  this.rows=rows;
  for(Event e:Event.values())if(e.view!=null)views[e.view.ordinal()]=row(e);
 }
 Rule row(Event e){return rows==null?e.stock:rows[e.ordinal()];}
 static DailyRules parse(byte[] raw)throws IOException{
  if(raw==null||raw.length>4096)throw new IOException("日常规则大小无效");
  String text=new String(raw,StandardCharsets.US_ASCII).replace("\r\n","\n");
  if(text.endsWith("\n"))text=text.substring(0,text.length()-1);
  String[] lines=text.split("\n",-1);
  Event[] events=Event.values();
  if(lines.length!=events.length+1||!lines[0].equals("daily-v1"))throw new IOException("日常规则版本或条数无效");
  Rule[] rows=new Rule[events.length];
  for(int i=0;i<rows.length;i++)rows[i]=events[i].decode(lines[i+1]);
  return new DailyRules(rows);
 }
 Rule match(View seen,boolean checking,int points,boolean opened){
  if(seen==View.CLEAR){
   if(!opened&&(points<0||points==100))return row(Event.UNCONFIRMED);
   if(checking&&opened)return row(Event.OPEN_AFTER_RECEIPT);
  }
  if(seen==View.REWARDS_TAB&&checking)return row(Event.CHECK_TAB);
  return views[seen.ordinal()];
 }
}
