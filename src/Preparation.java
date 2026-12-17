package dev.y700.duallab;
import android.app.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.util.Log;
import java.util.*;

/** Battle preparation is detached from the combat loop. Only the last review can arm combat. */
final class Preparation {
 final Tasks t; final Main a; final Battle plan;
 final Bitmap[] squads=new Bitmap[2];
 final int[] groups={-1,-1};
 boolean gearConfirmed;
 int buildStep;

 final String[] rows={"",""};
 final String[] bound={"",""};
 String requestedName="";
 final int token;
 volatile int action,side;
 static final int NAV=1,READ=2,PICK=3,SWITCH=4,FRIENDS=5,MARK=6,GEAR=7,BUILD=8;
 final boolean[] ready=new boolean[2];
 final int[] tries=new int[2];
 final long[] waitUntil=new long[2];
 Bitmap reference;
 int cx,cy;
 boolean requestedSwap;
 long earliest;
 Preparation(Tasks tasks,Battle p){
  t=tasks;a=t.a;plan=p;token=t.generation;
 }
 boolean valid(){return t.generation==token&&t.running&&t.phase==Tasks.PREP&&a.active;}
 boolean accepts(int i){return valid()&&!t.manual&&plan.uses(i)&&(action==NAV?!ready[i]:side==i);}
 void hold(String msg,boolean dialog){
  if(!valid())return;
  t.manual=true;t.generationFrame++;
  a.note(msg);
  a.ui.post(()->{if(valid()&&t.manual){a.tasks.setText("御魂备战");if(dialog&&a.visible)menu();}});
 }
 void run(int task,int slot){
  if(!valid()||!t.manual)return;
  side=slot;action=task;Arrays.fill(tries,0);Arrays.fill(ready,false);
  earliest=SystemClock.elapsedRealtime()+250;
  t.deadline=earliest+(action==NAV?36000:action==BUILD?20000:10000);
  t.generationFrame++;t.manual=false;a.tasks.setText("暂停备战");
  a.note(task==NAV?"正在识别副本、选层并打开队伍预设":Battle.SIDES[slot]+" · 正在核对当前画面");
 }
 void menu(){
  if(!valid()||!t.manual||a.isFinishing())return;
  ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> acts=new ArrayList<>();
  names.add("打开副本并选层  ·  前往队伍预设");acts.add(()->run(NAV,plan.leader));
  for(int i=0;i<2;i++)if(plan.uses(i)){
   int j=i;
   names.add(a.dashboard.name(i)+(plan.kind==Battle.SOLO?"":i==plan.leader?"队长":"队员")+"  ·  选择阵容与御魂"+bound[i]+rows[i]);
   acts.add(()->run(READ,j));
  }
  if(plan.kind!=Battle.SOLO){
   names.add("队长创建私密房间  ·  仅邀请");acts.add(()->{buildStep=0;run(BUILD,plan.leader);});
   names.add("从游戏邀请列表选人  ·  "+(plan.kind==Battle.LOCAL?Battle.SIDES[1-plan.leader]:plan.friend));
   acts.add(()->run(FRIENDS,plan.leader));
  }
  names.add("已准备好，核对后开战  ·  "+t.total+" 次");acts.add(this::review);
  names.add("结束任务");acts.add(()->t.stop("已结束备战，未开始战斗"));
  new AlertDialog.Builder(a).setTitle(plan.title()).setItems(names.toArray(new String[0]),(d,i)->{if(valid())acts.get(i).run();})
    .setNegativeButton("回到游戏操作",null).show();
 }
 void review(){
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(36,14,36,14);
  ArrayList<CheckBox> checks=new ArrayList<>();
  for(int i=0;i<2;i++)if(plan.uses(i)){
   CheckBox c=new CheckBox(a);
   c.setText(a.dashboard.name(i)+bound[i]+rows[i]+(squads[i]==null?" · 已手动装好御魂和阵容":" · 确认装备，使用已选预设"));box.addView(c);checks.add(c);
  }
  CheckBox c=new CheckBox(a);c.setText(plan.kind==Battle.SOLO?"已选对副本层数，停在单人挑战页":"已核对副本、层数、队长和同房队友，同意续邀原队友");
  box.addView(c);checks.add(c);
  box.addView(a.txt("挑战 "+t.total+" 次，会消耗体力。"+(plan.kind==Battle.SOLO?"仅操作所选账号。":"请核对身份。选择预设后将解锁组队阵容并按预设出战。"),14,0xffffcc88));
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle(plan.title()).setView(box).setNegativeButton("返回",null)
   .setPositiveButton("确认开战",(d,i)->{if(valid()&&t.manual)t.arm();}).create();
  dlg.show();Button ok=dlg.getButton(-1);ok.setEnabled(false);
  for(CheckBox check:checks)check.setOnCheckedChangeListener((b,on)->{for(CheckBox f:checks)if(!f.isChecked()){ok.setEnabled(false);return;}ok.setEnabled(true);});
 }
 void handle(int i,long now)throws Exception{
  if(!accepts(i)||now<earliest||now<waitUntil[i])return;
  Vision v=t.v;String who=Battle.SIDES[i];
  if(action==BUILD){createRoom(i,now,v);return;}
  if(action==GEAR){
   if(v.has("GEAR_SUCCESS")){
    rows[i]="（换装成功）";hold(who+" · 换装成功，组队阵容将在准备阶段套用",true);return;
   }
   if(!gearConfirmed&&v.has("GEAR_PROMPT")&&v.has("UI_CONFIRM")&&v.has("CANCEL_BUTTON")){
    Point yes=v.find("UI_CONFIRM");gearConfirmed=press(i,yes.x,yes.y);waitUntil[i]=now+550;return;
   }
   if(++tries[i]>6)hold(who+" · 请手动核对换装弹窗与结果，未识别成功提示",false);
   return;
  }
  if(action==NAV){navigate(i,now,v);return;}
  if(action==READ){
   if(!v.picker()||v.level()!=plan.level||v.has("GEAR_PROMPT","UI_CONFIRM")){hold(who+" · 请先在目标层打开「队伍预设」，再选择阵容",false);return;}
   ArrayList<Bitmap> cards=new ArrayList<>();ArrayList<Integer> positions=new ArrayList<>();
   // Locate rows by their switch icons, including after scrolling the list.
   for(int y=165;y<=408;y+=12){
    Point p=v.rowButton(y);if(p==null||p.y<165||p.y>396)continue;
    cards.add(v.snapshot(552,p.y-11,240,74));positions.add(p.y);y=p.y+75;
   }
   if(cards.isEmpty()){hold("没有完整的预设行，请滚动到卡片完整显示后重试",false);return;}
   Rosters saved=new Rosters(a,plan,i);
   Map<String,Integer> matches=new LinkedHashMap<>();
   for(String key:saved.names()){
    Bitmap sample=saved.card(key);
    matches.put(key,sample==null?-1:v.presetIndex(sample,cards));
    if(sample!=null)sample.recycle();
   }
   hold(who+" · 请选择要使用的队伍",false);
   a.ui.post(()->{if(valid()&&t.manual&&a.visible)cards(i,cards,positions,saved,matches);});
   return;
  }
  if(action==FRIENDS){
   if(!v.has("INVITE_ENSURE","LOAD_FRIEND")){hold(who+" · 请先创建私密房间，点加号打开邀请列表，再选人",false);return;}
   Bitmap list=v.snapshot(330,160,623,375);
   hold("核对昵称后点选，邀请由你在游戏内发送",false);
   a.ui.post(()->{if(valid()&&t.manual&&a.visible)friends(list);});return;
  }
  if(action==MARK){
   if(!v.has("INVITE_ENSURE","LOAD_FRIEND")||!v.same(reference,cx,cy)){hold("好友列表已变化，请重新选人",false);return;}
   press(i,cx+61,cy+17);
   hold("请在游戏内核对勾选的好友，再点「邀请」。入队后回到御魂备战",false);return;
  }
  if(!v.picker()||v.level()!=plan.level||!v.same(reference,552,cy-11)||v.rowButton(cy)==null||v.has("GEAR_PROMPT","UI_CONFIRM")){
   hold(who+" · 页面或队伍已变化，未继续操作，请重新选队",false);return;
  }
  if(action==PICK){
   if(!press(i,707,cy+36))return;
   action=SWITCH;waitUntil[i]=now+800;return;
  }
  if(!v.picked(cy)){
   if(++tries[i]>=3)hold(who+" · 未确认紫色选中框，请手动核对队伍。未点击换装",false);
   return;
  }
  squads[i]=reference;groups[i]=v.group(false);bound[i]=requestedName.isEmpty()?"":" · "+requestedName;
  rows[i]="（已选卡片）";
  if(requestedSwap){
   Point btn=v.rowButton(cy);if(!press(i,btn.x,btn.y))return;
   action=GEAR;gearConfirmed=false;tries[i]=0;rows[i]="（已请求换装）";
   waitUntil[i]=now+430;return;
  }
  hold(who+" · 已记住队伍，组队时将在战斗准备页核对并出战",true);
 }
 boolean press(int i,int x,int y)throws Exception{
  if(!valid()||!accepts(i)||a.slots[i].id<0||!t.fresh())return false;
  a.call(3,i,null,x,y);return true;
 }
 void createRoom(int i,long now,Vision v)throws Exception{
  if(i!=plan.leader||plan.kind==Battle.SOLO)return;
  if(v.has("INVITE_ENSURE","LOAD_FRIEND")){hold("请点御魂备战 → 从游戏邀请列表选人",false);return;}
  if(buildStep==0){
   if(!v.dungeon()||v.level()!=plan.level||v.has("GEAR_PROMPT","UI_CONFIRM")){
    hold("请先核对队长副本、层数和换装弹窗",false);return;
   }
   Point team=v.find(v.has("TEAM_BTN")?"TEAM_BTN":"FORM_TEAM");
   if(team!=null&&press(i,team.x,team.y))buildStep++;
  }else if(buildStep==1){
   Point p=v.find("ROOM_DIALOG");if(p==null)return;
   if(press(i,p.x,p.y))buildStep++;
  }else if(buildStep==2){
   if(!v.has("CREATE_TITLE")||!v.has("ROOM_CREATE"))return;
   if(press(i,765,509))buildStep++;
  }else if(buildStep==3){
   if(!v.has("PRIVATE")||!v.has("CREATE_TITLE")||!v.has("ROOM_CREATE")||!v.blueChecked()){
    hold("无法确认房间为仅邀请，请手动检查并建房",false);return;
   }
   Point create=v.find("ROOM_CREATE");
   if(press(i,create.x,create.y))buildStep++;
  }else if(buildStep==4&&v.has("COOP")&&v.has("ADD_1")&&v.has("ADD_2")){
   if(press(i,644,251))buildStep++;
  }
  waitUntil[i]=now+1250;
 }
 void navigate(int i,long now,Vision v)throws Exception{
  if(++tries[i]>19){hold(Battle.SIDES[i]+" · 导航暂停。请手动进入目标副本的队伍预设",false);return;}
  if(v.has("GEAR_PROMPT","UI_CONFIRM")){hold("请先处理游戏内提示",false);return;}
  if(v.picker()){
   if(v.level()!=plan.level){hold("预设页层数不符，请关闭面板再重新选层",false);return;}
   ready[i]=true;
   for(int n=0;n<2;n++)if(plan.uses(n)&&!ready[n])return;
   hold("请逐号选择预设，或回到游戏手动调整分组",true);return;
  }
  Point p;
  if(v.dungeon()){
   if(v.level()==plan.level)p=t.target("BATTLE_LIST");
   else{
    String[] names={"TEN","ELEVEN","TWELVE","THIRTEEN"};
    p=t.target(names[plan.level-10]);
    if(p==null){
     if(t.fresh()&&accepts(i))a.call(5,i,null,164,621,164,108,350);
     waitUntil[i]=now+1300;return;
    }
   }
  }else if(v.has("OROCHI"))p=t.target("OROCHI");
  else if(v.has("EXPLORATION_GOTO_SOUL_ZONE","SOUL_MAP"))p=v.has("SOUL_MAP")?t.target("SOUL_MAP"):t.target("EXPLORATION_GOTO_SOUL_ZONE");
  else if(v.has("MAIN_SCROLL_CLOSE","MAIN_GOTO_MALL","YARD_NOTE")&&v.has("LANTERN"))p=t.target("LANTERN");
  else return;
  if(p!=null&&p.y>0&&press(i,p.x,p.y))waitUntil[i]=now+2050;
 }
 void cards(int i,ArrayList<Bitmap> pics,ArrayList<Integer> positions,Rosters saved,Map<String,Integer> matches){
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(36,12,36,12);
  ScrollView sc=new ScrollView(a);sc.addView(box);
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle(a.dashboard.name(i)+"  ·  "+plan.title()).setView(sc)
   .setNegativeButton("返回游戏换分组或滚动",null).create();
  if(!matches.isEmpty())box.addView(a.txt("我的预设  ·  长按可移除，仅匹配当前可见队伍",13,0xff7edde0));
  for(Map.Entry<String,Integer> entry:matches.entrySet()){
   int pos=entry.getValue();String title=entry.getKey();
   Button use=new Button(a);use.setText(title+(pos<0?"  ·  未唯一匹配，请检查分组或阵容":"  ·  已匹配，核对队伍"));
   if(pos>=0)use.setTextColor(0xff74ecd2);
   use.setOnClickListener(v->{
    if(pos<0){Toast.makeText(a,"请滚动列表或重新绑定，不会自动选行",Toast.LENGTH_SHORT).show();return;}
    if(valid()&&t.manual){dlg.dismiss();choose(i,pics.get(pos),positions.get(pos),saved,title);}
   });
   use.setOnLongClickListener(v->{
    new AlertDialog.Builder(a).setTitle("移除本地预设「"+title+"」？").setNegativeButton("取消",null)
     .setPositiveButton("移除",(d,n)->{saved.remove(title);box.removeView(use);}).show();return true;
   });box.addView(use);
  }
  box.addView(a.txt("当前队伍  ·  点卡片可另存自定义名称",13,0xffb6d9f4));
  for(int k=0;k<pics.size();k++){
   int j=k;
   ImageView card=new ImageView(a);card.setImageBitmap(pics.get(k));card.setScaleType(ImageView.ScaleType.FIT_CENTER);
   card.setContentDescription("队伍卡片 "+(k+1));
   box.addView(card,new LinearLayout.LayoutParams(-1,a.getResources().getDisplayMetrics().heightPixels/6));
   card.setOnClickListener(x->{
    if(!valid()||!t.manual)return;
    dlg.dismiss();choose(i,pics.get(j),positions.get(j),saved,"");
   });
  }
  dlg.show();
 }
 void choose(int i,Bitmap pic,int y,Rosters saved,String label){
  LinearLayout body=new LinearLayout(a);body.setOrientation(1);body.setPadding(40,10,40,10);
  ImageView thumb=new ImageView(a);thumb.setImageBitmap(pic);thumb.setAdjustViewBounds(true);
  body.addView(thumb,new LinearLayout.LayoutParams(-1,a.getResources().getDisplayMetrics().heightPixels/6));
  EditText title=new EditText(a);title.setSingleLine();title.setText(label);title.setHint("自定义队伍名（可选）");
  title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
  title.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);body.addView(title);
  Button bind=new Button(a);bind.setText("保存为本地预设 · 不点击游戏");body.addView(bind);
  body.addView(a.txt("保存会在本机记录队名和可见头像小图。请核对未显示的式神和装备。换装会确认游戏弹窗，可能转移御魂或契灵。",14,0xffffcd85));
  ScrollView sc=new ScrollView(a);sc.addView(body);
  AlertDialog d=new AlertDialog.Builder(a).setTitle(a.dashboard.name(i)+" · 核对阵容").setView(sc)
   .setPositiveButton("选队并换装",(q,n)->pick(i,pic,y,label,true))
   .setNeutralButton("只选队",(q,n)->pick(i,pic,y,label,false)).setNegativeButton("取消",null).create();
  bind.setOnClickListener(v->{
   if(!valid()||!t.manual)return;
   String key=title.getText().toString().trim();
   if(key.isEmpty()){title.setError("请输入预设名");return;}
   Runnable store=()->{
    if(!valid()||!t.manual)return;
    if(saved.save(key,pic)){d.dismiss();a.note("已在本机保存，未点击游戏");menu();}
    else title.setError("未能保存");
   };
   if(saved.names().contains(key))new AlertDialog.Builder(a).setTitle("替换同名本地预设？").setNegativeButton("取消",null)
    .setPositiveButton("替换",(q,n)->store.run()).show();
   else store.run();
  });
  d.show();
 }
 void pick(int i,Bitmap pic,int y,String label,boolean swap){
  if(!valid()||!t.manual)return;
  reference=pic;cy=y;requestedName=label;requestedSwap=swap;run(PICK,i);
 }
 void friends(Bitmap list){
  ImageView image=new ImageView(a);image.setImageBitmap(list);image.setAdjustViewBounds(true);
  image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("点选好友昵称 · "+(plan.kind==Battle.LOCAL?Battle.SIDES[1-plan.leader]:plan.friend))
    .setView(image).setNegativeButton("返回游戏翻页",null).create();
  image.setOnTouchListener((view,e)->{
   if(e.getAction()!=MotionEvent.ACTION_UP||!valid())return true;
   Matrix inv=new Matrix();if(!image.getImageMatrix().invert(inv))return true;
   float[] pos={e.getX(),e.getY()};inv.mapPoints(pos);
   int x=(int)pos[0]+330,y=(int)pos[1]+160;
   if(y<186||y>515||!((x>=434&&x<620)||(x>=729&&x<925)))return true;
   cx=x-61;cy=y-17;
   reference=Bitmap.createBitmap(list,cx-330,cy-160,122,34);
   dlg.dismiss();run(MARK,plan.leader);return true;
  });dlg.show();
 }
}
