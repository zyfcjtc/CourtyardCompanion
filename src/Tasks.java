package dev.y700.duallab;
import android.app.*;
import android.graphics.Point;
import android.os.*;
import android.widget.*;
import android.util.Log;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class Tasks {
 final Main a;
 final ExecutorService brain=Executors.newSingleThreadExecutor();
 final AtomicBoolean busy=new AtomicBoolean();
 final ByteBuffer copy=ByteBuffer.allocateDirect(1280*720*4);
 Vision v;
 volatile boolean running,manual;
 volatile int generation;
 int total,round,mode; boolean yard;
 volatile long deadline;
 volatile int generationFrame;
 volatile Battle plan;
 volatile Preparation prep;
 Battle.Gate gate;
 int frameToken,frameId;
 long sampled;
 static final int PREP=5;
 boolean fresh(){return frameToken==generation&&frameId==generationFrame&&running&&!manual&&a.active&&SystemClock.elapsedRealtime()-sampled<1300;}
 boolean controls(int i){return i>=0&&i<2&&(phase==DAILY||phase==SCAN||plan!=null&&plan.uses(i));}
 int open(){return (a.slots[0].id>=0?1:0)|(a.slots[1].id>=0?2:0);}
 String summary="";
 final Lane[] lanes={new Lane(0),new Lane(1)};
 static final int SHOP=0,GIFT=1,SIGN=2,RETURN=3,FRIEND=4,LOVE=5,COLLECT=6,EXIT=7,DONE=8,LIST=9,CLAIM=10,RESULT=11;
 static final String[] names={"进入商店","寻找礼包屋","礼包签到","返回庭院","打开好友","寻找友情点","收取友情","退出好友","日常结束","打开庭院事务","核对日常","等待领取结果"};
 static final int DAILY=1,ROOM=2,FIGHT=3,SCAN=4;
 volatile int phase;
 volatile boolean allowMember;
 boolean manualMember(int i){return running&&allowMember&&plan!=null&&i!=plan.leader&&plan.kind==Battle.LOCAL;}

 Tasks(Main main){a=main;}
 void menu(){
  EditText n=new EditText(a);n.setInputType(2);n.setText(""+a.getPreferences(0).getInt("runs",1));n.selectAll();
  RadioGroup choices=new RadioGroup(a);
  for(String s:new String[]{"双号日常 → 御魂备战","仅双号签到、收友情","仅御魂 · 选层与备战","只识别画面，不点击"}){
   RadioButton b=new RadioButton(a);b.setText(s);choices.addView(b);
  }
  ((RadioButton)choices.getChildAt(open()==3?0:2)).setChecked(true);
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(46,10,46,8);
  box.addView(choices);
  CheckBox extra=new CheckBox(a);extra.setText("同时执行庭院事务「一键完成」 · 可能花费勾玉和金币");
  box.addView(extra);extra.setEnabled(open()==3);
  choices.setOnCheckedChangeListener((group,id)->{
   boolean enabled=group.indexOfChild(group.findViewById(id))<2;
   if(!enabled)extra.setChecked(false);extra.setEnabled(enabled);
  });
  box.addView(a.txt("御魂次数（1–999） · 消耗游戏体力",14,-1));box.addView(n);
  box.addView(a.txt("御魂先选副本与账号，备战确认后才会挑战。日常从两侧庭院开始。",14,0xff9fcdc7));
  new AlertDialog.Builder(a).setTitle("手动任务").setView(box).setNegativeButton("取消",null).setPositiveButton("开始",(dlg,j)->{
   int runs=0;try{runs=Integer.parseInt(n.getText().toString());}catch(Exception ignored){}
   int selected=choices.indexOfChild(choices.findViewById(choices.getCheckedRadioButtonId()));
   if(selected==1||selected==3)runs=1;
   else if(runs<1||runs>999){a.note("请输入 1–999 次");return;}
   else a.getPreferences(0).edit().putInt("runs",runs).apply();
   yard=extra.isChecked()&&selected<2;
   if(selected<2&&open()!=3){a.note("双号日常需要两个账号，请先分别启动");return;}
   if(selected==0||selected==2){configure(selected,runs);return;}
   plan=null;
   launch(selected,runs);
  }).show();
 }
 Spinner spinner(String[] items,int index){
  Spinner sp=new Spinner(a);
  ArrayAdapter<String> list=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,items);
  list.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
  sp.setAdapter(list);sp.setSelection(index);return sp;
 }
 void configure(int selected,int runs){
  LinearLayout b=new LinearLayout(a);b.setOrientation(1);b.setPadding(48,10,48,12);
  Spinner layer=spinner(Battle.LEVEL,1);
  Spinner kind=spinner(new String[]{"本体与分身互邀","指定其他好友","单刷 · 不组队"},open()==3?0:2);
  Spinner who=spinner(new String[]{a.dashboard.name(0),a.dashboard.name(1)},open()==2?1:0);
  EditText friend=new EditText(a);friend.setHint("好友昵称 · 在游戏列表中核对选择");friend.setSingleLine();friend.setVisibility(8);
  b.addView(a.txt("八岐大蛇  ·  "+runs+" 次",14,0xff74ecd2));b.addView(layer);
  b.addView(a.txt("组队方式",14,0xff74ecd2));b.addView(kind);
  TextView role=a.txt("队长",14,0xff74ecd2);b.addView(role);b.addView(who);b.addView(friend);
  TextView hint=a.txt("",14,0xffcddae8);b.addView(hint);
  kind.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   public void onNothingSelected(AdapterView<?> x){}
   public void onItemSelected(AdapterView<?> x,android.view.View w,int index,long id){
    role.setText(index==2?"单刷账号":"队长");friend.setVisibility(index==1?0:8);
    hint.setText(index==0?"两个号分别选队、换装，只有队长发起挑战。":index==1?"仅操作队长。可创建私密房，点选名单中的好友，由你确认发送。":"只操作所选账号，另一侧不参与御魂。");
   }
  });
  ScrollView scroll=new ScrollView(a);scroll.addView(b);
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("御魂方案").setView(scroll).setNegativeButton("取消",null).setPositiveButton(selected==0?"先做日常":"进入备战",null).create();
  dlg.show();dlg.getButton(-1).setOnClickListener(x->{
   try{
    Battle p=new Battle(who.getSelectedItemPosition(),kind.getSelectedItemPosition(),10+layer.getSelectedItemPosition(),friend.getText().toString());
    if(!p.available(open()))throw new IllegalArgumentException("请先启动所选账号");
    plan=p;dlg.dismiss();launch(selected,runs);
   }catch(IllegalArgumentException err){Toast.makeText(a,err.getMessage(),Toast.LENGTH_SHORT).show();}
  });
 }
 void launch(int selected,int runs){
   if(!yard){begin(selected,runs);return;}
   final int count=runs;
   new AlertDialog.Builder(a).setTitle("执行两个账号的庭院事务？").setMessage("将分别点击游戏内的一键完成，按各自现有勾选消耗资源，可能包括勾玉。请先在游戏里核对。").setNegativeButton("取消",null).setPositiveButton("接受消耗并开始",(d,k)->begin(selected,count)).show();
 }
 void begin(int selected,int runs){
  int token=++generation;
  manual=true;running=true;phase=0;a.tasks.setText("停止任务");
  brain.execute(()->{
   try{
    if(v==null)v=new Vision(a.getAssets());
    if(token!=generation||!a.active)return;
    mode=selected;total=runs;round=0;summary="";
    for(Lane l:lanes)l.reset();
    if(selected==2){prepare();watchdog(token);return;}
    phase=selected==3?SCAN:DAILY;
    generationFrame++;manual=false;
    a.ui.post(()->a.tasks.setText("停止任务"));
    a.note(phase==SCAN?"正在识别…":phase==ROOM?"请确认两人同队，正在识别挑战按钮":"正在检查两侧庭院");
    watchdog(token);
   }catch(Throwable t){stop("识别库加载失败 "+t);Log.e("DualLab","init",t);}
  });
 }
 void watchdog(int token){
  deadline=SystemClock.elapsedRealtime()+ (phase==FIGHT?180000:phase==DAILY?100000:30000);
  a.ui.postDelayed(new Runnable(){public void run(){
   if(!running||generation!=token)return;
   if(phase==PREP&&!manual&&SystemClock.elapsedRealtime()>deadline){prep.hold("备战识别超时，请检查游戏画面",false);}
   if(!manual&&SystemClock.elapsedRealtime()>deadline){stop("超时，已停止 · "+progress());return;}
   a.ui.postDelayed(this,1000);
  }},1000);
 }
 String progress(){return phase==DAILY?names[lanes[0].state]+" / "+names[lanes[1].state]:"已确认 "+round+" / "+total+" 轮";}
 void stop(String msg){
  generation++;generationFrame++;running=false;allowMember=false;manual=false;a.ui.post(()->a.tasks.setText("任务中心"));a.note(msg);
 }
 void prepare(){
  manual=true;phase=PREP;generationFrame++;
  prep=new Preparation(this,plan);
  prep.hold(summary+"  "+plan.title()+" · 等待备战",true);
 }
 void arm(){
  gate=new Battle.Gate(plan);gate.reset(SystemClock.elapsedRealtime()+300);
  for(Lane l:lanes){l.after=0;l.stable=0;}
  phase=ROOM;generationFrame++;deadline=SystemClock.elapsedRealtime()+30000;
  manual=false;a.tasks.setText("停止任务");a.note(plan.title()+" · 核对开战条件");
 }
 void confirm(){if(phase==PREP&&prep!=null)prep.menu();else stop("已结束");}
 void interrupt(){
  if(phase==PREP&&prep!=null)prep.hold("备战已暂停，可手动调整",false);
  else stop("已停止任务");
 }
 boolean needs(int i){
  if(!running||manual||busy.get()||!controls(i)||a.slots[i].id<0)return false;
  return phase!=PREP||prep.accepts(i);
 }
 void accept(int side,ByteBuffer data,long now){
  if(!needs(side)||!busy.compareAndSet(false,true))return;
  int token=generation,version=generationFrame;
  copy.clear();copy.put(data);copy.rewind();
  brain.execute(()->{
   try{
    frameToken=token;frameId=version;sampled=now;
    if(!fresh()||!controls(side))return;
    v.load(copy);
    if(!fresh())return;
    if(phase==PREP)prep.handle(side,now);
    else lanes[side].step(now);
   }catch(Throwable e){Log.e("DualLab","task",e);stop("识别异常，已停止 "+e.getMessage());}
   finally{busy.set(false);}
  });
 }
 Point target(String key){
  Point p=v.find(key);if(p==null)return null;
  Vision.Icon icon=v.icons.get(key);
  int[] pos=TouchTargets.inside(key,p.x,p.y,icon.rgb.cols(),icon.rgb.rows());
  return new Point(pos[0],pos[1]);
 }
 class Lane{
  final int id;final String who;
  int stable,state,tries,formationTries,unlockTries;
  long after;
  boolean claimed,sign,love,won,reward,deployed,invited;
  int groupTried=-1;
  String report;
  Lane(int i){id=i;who=id==0?"本体":"分身";}
  void reset(){state=yard?LIST:SHOP;tries=0;after=0;claimed=sign=love=won=reward=deployed=invited=false;unlockTries=0;report=null;}
  void go(int s){state=s;tries=0;a.note("日常 · "+progress());}
  boolean click(String key)throws Exception{
   Point p=target(key);if(p==null)return false;
   return tap(key,p.x,p.y);
  }
  boolean tap(String key,int x,int y)throws Exception{
   if(!fresh()||!controls(id)||a.slots[id].id<0)return false;
   Log.i("DualLab",who+" "+key);
   a.call(3,id,null,x,y);after=SystemClock.elapsedRealtime()+1000;
   return true;
  }
  void step(long now)throws Exception{
   if(now<after)return;
   if(phase==SCAN){
    if(report!=null)return;
    StringBuilder b=new StringBuilder();
    for(String k:v.icons.keySet())if(v.has(k))b.append(k).append(" ");
    Log.i("DualLab",who+" match "+b);
    report=who+" "+(v.picker()?"队伍预设":v.dungeon()?"八岐大蛇 "+v.level():v.has("YARD_PAGE")?"庭院事务":v.has("MAIN_SCROLL_CLOSE","MAIN_GOTO_EXPLORATION_1","MAIN_GOTO_MALL")?"庭院":isRoom()?"组队房间":v.has("CHECK_FRIENDS","L_LOVE")?"好友":v.has("GIFT_RECOMMEND","ROOM_GIFT")?"商店":"未识别");
    if(open()!=3)stop(report);else if(lanes[1-id].report!=null)stop(lanes[0].report+"   /   "+lanes[1].report);
   }else if(phase==DAILY)daily();
   else battle(now);
  }
  void daily()throws Exception{
   if(state==DONE)return;
   if(++tries>24){stop(who+"未识别："+names[state]+"，请检查弹窗或皮肤");return;}
   switch(state){
    case LIST:
     if(v.has("YARD_PAGE"))go(CLAIM);
     else if(v.has("MAIN_SCROLL_CLOSE","MAIN_GOTO_MALL","MAIN_GOTO_FRIENDS")&&click("YARD_NOTE"))go(CLAIM);
     break;
    case CLAIM:
     if(!v.has("YARD_PAGE"))break;
     if(v.has("YARD_NO_TASKS")){go(RESULT);break;}
     if(!v.has("YARD_COMPLETE_TASKS")&&tries<=3&&click("YARD_DAILY"))break;
     if(v.has("YARD_DAILY")&&click("YARD_COMPLETE_TASKS")){go(RESULT);after+=1500;}
     break;
    case RESULT:
     if(v.has("MAIN_SCROLL_CLOSE","MAIN_GOTO_MALL","MAIN_GOTO_FRIENDS")){go(SHOP);break;}
     if(v.has("UI_REWARD")){tap("庭院领奖",640,640);break;}
     if(click("YARD_SUCCESS_CLAIMED")){claimed=true;break;}
     if(click("YARD_SKIP")||(claimed&&click("YARD_CLOSE")))break;
     if(v.has("YARD_PAGE")&&tries>=3)click("UI_BACK_YELLOW");
     break;
    case SHOP:case FRIEND:
     if(click(state==SHOP?"MAIN_GOTO_MALL":"MAIN_GOTO_FRIENDS"))go(state+1);
     else if(tries<=5)click("MAIN_SCROLL_CLOSE");
     break;
    case GIFT:
     if(v.has("GIFT_RECOMMEND"))go(SIGN);
     else if(click("AD_CLOSE_RED"))break;
     else if(click("ROOM_GIFT"))go(SIGN);
     else if(v.has("CHECK_MALL_RECOMMEND")&&tries<=5)click("UI_BACK_YELLOW");
     break;
    case SIGN:
     if(v.has("UI_REWARD")){sign=true;tap("领奖",640,640);go(RETURN);}
     else if(tries<9&&click("GIFT_SIGN")){after+=1400;}
     else if(tries<5)click("GIFT_RECOMMEND");
     else if(tries>=9&&v.has("GIFT_RECOMMEND"))go(RETURN);
     break;
    case RETURN:
     if(v.has("MAIN_SCROLL_CLOSE","MAIN_GOTO_FRIENDS","MAIN_GOTO_EXPLORATION_1"))go(FRIEND);
     else if(tries<=8)click("UI_BACK_YELLOW");
     break;
    case LOVE:
     if(v.has("L_LOVE","L_COLLECT"))go(COLLECT);
     else if(!click("FRIENDSHIP_UP")&&!click("L_FRIENDS"))click("FRIEND_TAB");
     break;
    case COLLECT:
     if(v.has("UI_REWARD")){love=true;tap("领奖",640,640);go(EXIT);}
     else if(tries<=3)click("L_COLLECT");
     else if(v.has("L_LOVE","CHECK_FRIENDS"))go(EXIT);
     break;
    case EXIT:
     if(v.has("MAIN_SCROLL_CLOSE","MAIN_GOTO_FRIENDS","MAIN_GOTO_EXPLORATION_1")){
      go(DONE);summary+=who+(yard?(claimed?" 庭院已领奖":" 庭院待核对"):"")+" 签到"+(sign?"✓":"待核对")+" 友情"+(love?"✓":"待核对")+"  ";
      if(lanes[1-id].state==DONE){
       if(mode==1){stop(summary);return;}
       prepare();
      }
     }else if(tries<=5)click("UI_BACK_RED");
     break;
   }
  }
  boolean isRoom(){return v.has("GI_EMOJI_1","GI_EMOJI_2","GI_SPEAK");}
  void battle(long now)throws Exception{
   if(!plan.uses(id)||!fresh())return;
   boolean solo=plan.kind==Battle.SOLO;
   if(v.has("DISABLE_7DAYS_DIFF_SOUL")){stop(who+" · 请检查御魂不一致提示");return;}
   if(phase==FIGHT&&v.has("AGAIN")&&v.has("YES_BUTTON")&&v.has("CANCEL_BUTTON")){
    if(id==plan.leader&&!solo&&(won||reward)&&!invited){
     boolean more=round+1<total;
     if(click(more?"YES_BUTTON":"CANCEL_BUTTON"))invited=true;
    }
    return;
   }
   boolean in=solo?v.dungeon()&&!v.picker()&&!v.has("GEAR_PROMPT","UI_CONFIRM"):
       v.has("COOP")&&isRoom()&&!v.has("INVITE_ENSURE","LOAD_FRIEND");
   int layer=solo&&in?v.level():0;
   if(solo&&in&&layer!=plan.level){stop(who+" · 层数不符或未识别，已停止");return;}
   if(!solo&&in&&id!=plan.leader)allowMember=false;
   if(!solo&&id!=plan.leader&&lanes[plan.leader].invited&&v.has("I_ACCEPT")&&!invited){
    allowMember=true;invited=true;a.note("请手动核对并接受续邀，双方回房后自动继续");
   }
   if(!solo&&in&&plan.level==11&&!v.has("ROOM11")){stable=0;gate.observe(id,now,false,false);return;}
   if(!solo&&in&&plan.level!=11&&v.has("ROOM11")){stop("房间是悲鸣，与方案不符");return;}
   if(phase==ROOM){
    if(!solo&&in&&prep.squads[id]!=null&&v.has("LOCKED")){
     gate.observe(id,now,false,false);stable=0;
     if(unlockTries++==0)click("LOCKED");
     else if(unlockTries>3)stop(who+" · 请手动解锁组队阵容");
     return;
    }
    boolean vacant=!solo&&in&&v.has("ADD_1")&&v.has("ADD_2");
    boolean role=solo||(id==plan.leader)==v.has("CAPTAIN");
    stable=in&&role&&!vacant?stable+1:0;
    gate.observe(id,now,stable>=2,false);
    String key=solo?(v.has("FIGHT_BTN")?"FIGHT_BTN":"OROCHI_FIRE"):"FIRE";
    boolean ok=in&&(solo?v.has(key):v.fireEnabled());
    if(gate.canStart(id,now,ok,vacant,layer)&&click(key)){
     allowMember=false;phase=FIGHT;deadline=now+240000;generationFrame++;gate.reset(now);
     for(Lane l:lanes){l.won=l.reward=l.invited=l.deployed=false;l.stable=l.formationTries=l.unlockTries=0;l.groupTried=-1;}
     a.note(plan.title()+" · 第 "+(round+1)+" / "+total+" 轮");
    }
    return;
   }
   if(v.has("FALSE")){stop(who+"疑似战败 · "+progress());return;}
   if(v.has("TREASURE")){
    reward=true;tap("关闭发现宝藏",1101,505);return;
   }
   if(v.has("VICTORY","WIN")){won=true;tap("胜利",1033,526);return;}
   if(v.has("REWARD","REWARD_STATISTICS")){reward=true;tap("结算",660,623);return;}
   boolean home=!solo&&v.has("SOUL_MAP","EXPLORATION_GOTO_SOUL_ZONE","MAIN_SCROLL_CLOSE","YARD_NOTE");
   gate.observe(id,now,in||home,won||reward);
   if(in||home){
    if(gate.completed(now)){
     if(++round>=total){stop("御魂已完成 "+round+" 轮");return;}
     phase=ROOM;deadline=now+60000;generationFrame++;gate.reset(now);
     a.note("已完成 "+round+" 轮 · 等待同队回房");
    }
    return;
   }
   if(!won&&!reward)lineup();
  }
  void lineup()throws Exception{
   boolean selected=prep.squads[id]!=null;
   if(v.has("FORMATION","PRESET_ENSURE")){
    if(!selected)return;
    if(++formationTries>12){stop(who+" · 阵容未匹配，请手动核对并出战");return;}
    int pos=v.formationRow(prep.squads[id]);
    if(pos<0){
     // The battle picker includes a default tab even when the dungeon picker did not.
     int guess=prep.groups[id]+1;
     if(guess>=0&&guess<7&&groupTried!=guess){
      groupTried=guess;tap("查找同名队伍",89,269+63*guess);
     }else if(formationTries>=4){
      stop(who+" · 未匹配预设名，请手动选择正确阵容");
     }
     return;
    }
    if(pos<245||pos>587){stop("阵容卡片不完整，请手动核对");return;}
    if(!v.battleSelected(pos)){tap("选择对应阵容",410,pos+35);return;}
    if(!deployed&&click(v.has("FORMATION")?"FORMATION":"PRESET_ENSURE"))deployed=true;
    return;
   }
   if(!v.has("READY","PREPARE_HIGHLIGHT"))return;
   if(selected&&!deployed){
    if(v.has("PREP_ICON","PRESET","PRESET_WIT_NUMBER")&&formationTries++<4)click(v.has("PREP_ICON")?"PREP_ICON":v.has("PRESET")?"PRESET":"PRESET_WIT_NUMBER");
    else if(++formationTries>6)stop(who+" · 未找到战斗预设入口，请手动确认");
    return;
   }
   click(v.has("READY")?"READY":"PREPARE_HIGHLIGHT");
  }
 }
}
