package dev.y700.duallab;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Single activity shell. Switching sections never restarts the running game displays. */
final class Hub implements SharedPreferences.OnSharedPreferenceChangeListener {
 static final int HOME=0,TASK=1,LOG=2,OPTIONS=3,PREVIEW=4,RESULTS=5;
 static final int BG=0xff0a131e,SURFACE=0xff152434,EDGE=0xff26394b,MINT=0xff78e5ca,
   WHITE=0xfff2f6fb,MUTED=0xffaac0d2,GOLD=0xffffd395,INK=0xff09282a,ROSE=0xffffb7aa;
 static final String ENTRY="entrance",DAILY="daily",KEY="v9-selection";
 final String[] titles={"首页","任务","日志","设置"};
 final Main a;
 final PlanManager ui;
 final FrameLayout base;
 final LinearLayout dual,shell,main,nav,actions,content;
 final ScrollView scroll;
 final SharedPreferences prefs,plans;
 final ArrayDeque<String[]> events=new ArrayDeque<>();
 final SimpleDateFormat clock=new SimpleDateFormat("HH:mm:ss",Locale.CHINA);
 final Runnable preferencesChanged=this::refresh;
 final Runnable progress=this::tick;
 boolean ticking(){
  return !a.disposed&&a.visible&&!a.panelRun.off()&&
   (a.bot!=null&&a.bot.running&&(tab==HOME||tab==LOG||tab==RESULTS)||tab==HOME&&a.auto.busy());
 }
 void tick(){
  if(!ticking())return;
  if(tab==HOME&&home!=null)home.progress.update();
  else if(tab==LOG&&history!=null)history.updateSummary();
  else if(tab==RESULTS&&resultPage!=null)resultPage.update();
  else return;
  base.postDelayed(progress,1000);
 }
 int tab=HOME,page=-1;
 String latest="正在连接 Shizuku",selected=ENTRY;
 List<Label> labels;
 Label current;
 Home home;
 // A foreground rescan or a rotation can temporarily rebuild the home page.
 // Reattach the draft only for the exact same stored plan and participants.
 private PlanManager.Options draft;
 // The manifest is the single source of the version shown in settings.
 String version(){
  try{return a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}
  catch(Exception missing){return "";}
 }
 private String draftKey;
 private long lastStart;
 void started(){
  lastStart=SystemClock.elapsedRealtime();draft=null;
  if(page==HOME)page=-1;
 }
 private boolean justStarted(){return lastStart!=0&&SystemClock.elapsedRealtime()-lastStart<650;}
 private PlanManager.Options settingsFor(RunPlan plan){
  String key=plan==null?DAILY:plan.encode();
  if(draft==null||!key.equals(draftKey)){
   draftKey=key;draft=ui.new Options(plan,false);
  }
  int mask=plan==null?ui.taskMask():plan.dailyMask();
  boolean panel=plan==null||plan.dailyOnly()?mask==3:plan.battle.autoTeam();
  draft.configure(mask,panel,plan!=null&&plan.yard);
  return draft;
 }
 History history;
 ResultPage resultPage;
 int returnTo=HOME;
 boolean example;
 boolean notifications,canSwitch;
 boolean compact;
 Hub(Main activity,LinearLayout preview){
  a=activity;dual=preview;ui=a.plans;prefs=a.getPreferences(0);
  plans=a.getSharedPreferences("run_plans",0);
  plans.registerOnSharedPreferenceChangeListener(this);
  a.dashboard.prefs.registerOnSharedPreferenceChangeListener(this);
  base=new FrameLayout(a);base.setBackgroundColor(BG);base.addView(dual,-1,-1);
  shell=col();shell.setGravity(Gravity.CENTER_HORIZONTAL);base.addView(shell,-1,-1);
  shell.setOnApplyWindowInsetsListener((v,w)->{
   Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   v.setPadding(i.left,i.top,i.right,i.bottom);return w;
  });
  main=col();shell.addView(main,-1,0);((LinearLayout.LayoutParams)main.getLayoutParams()).weight=1;
  scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);
  scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(resultPage!=null)resultPage.scrollHeader(y);});
  content=col();scroll.addView(content,-1,-2);main.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  actions=row();main.addView(actions,-1,-2);
  nav=row();nav.setBackgroundColor(0xff101e2d);shell.addView(nav,-1,dp(68));
  for(int i=0;i<titles.length;i++)nav.addView(new Tab(i),new LinearLayout.LayoutParams(0,-1,1));
  resize();
 }
 void dispose(){
  plans.unregisterOnSharedPreferenceChangeListener(this);
  a.dashboard.prefs.unregisterOnSharedPreferenceChangeListener(this);
  base.removeCallbacks(preferencesChanged);base.removeCallbacks(progress);forgetProfile();
 }
 public void onSharedPreferenceChanged(SharedPreferences source,String key){
  if(a.disposed)return;
  if(source==plans)invalidatePlans();
  else if(key==null||key.startsWith("role.")||key.equals("preferred"))forgetProfile();
  else return;
  // A single edit can touch several aliases. Rebind once after all keys are updated.
  if(a.visible&&tab!=PREVIEW){
   base.removeCallbacks(preferencesChanged);base.postOnAnimation(preferencesChanged);
  }
 }
 void invalidatePlans(){
  labels=null;current=null;
  if(page==TASK||page==HOME||page==RESULTS||page==OPTIONS)page=-1;
 }
 // Switching the interface invalidates a pending start, not the session log.
 void participantsChanged(boolean modeOnly){
  if(modeOnly)draft=null;else forgetProfile();
 }
 void forgetProfile(){
  events.clear();draft=null;latest="请核对当前实例和方案";labels=null;current=null;
  page=-1;home=null;history=null;resultPage=null;
  content.removeAllViews();actions.removeAllViews();
 }
 // Start only the configuration the user saw. PlanManager compares it with storage again.
 static final class Label {
  final String id,name,summary,detail,issue;
  final RunPlan plan;
  Label(RunPlan p,String issue){
   this.issue=issue;plan=p;
   id=p.id;name=p.name;
   if(p.dailyOnly()){
    summary=detail=(p.dailyMask()==1?"本体日常":"双号日常")+"  ·  庭院一键完成";
    return;
   }
   detail=p.battle.title()+(p.daily?" · 含日常":"");
   String limits=p.battle.title()+"  ·  "+(p.battle.kind==Battle.BOTH?"每号 ":"")+p.rounds+" 轮"+(p.minutes>0?"  ·  "+p.minutes+" 分钟":"");
   summary=limits+(p.daily?"  ·  含日常":"")+(p.swap[0]||p.swap[1]?"  ·  自动换装":"");
  }
 }
 void loadLabels(){
  if(labels!=null)return;
  labels=new ArrayList<>();
  for(RunPlan plan:ui.db.all())labels.add(new Label(plan,a.dashboard.current==null?null:ui.invalid(plan)));
  select(prefs.getString(KEY,labels.size()==1?labels.get(0).id:ENTRY));
 }
 void select(String id){
  current=null;
  for(Label label:labels)if(label.id.equals(id)){current=label;break;}
  selected=current!=null||DAILY.equals(id)?id:ENTRY;
 }
 int dp(int n){return ui.dp(n);}
 LinearLayout col(){return ui.row(true);}
 LinearLayout row(){return ui.row(false);}
 void gap(LinearLayout l,int n){ui.space(l,n);}
 void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
 LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,-2,1);}
 TextView text(String s,int size,int color){return ui.tx(s,size,color);}
 void shortLine(TextView t){t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);}
 void clickable(View v,Runnable action){v.setFocusable(true);v.setOnClickListener(b->action.run());}
 TextView button(String label,int bg,int color,Runnable action){
  TextView b=text(label,16,color);b.setTypeface(Typeface.DEFAULT_BOLD);
  b.setGravity(Gravity.CENTER);shortLine(b);b.setBackground(ui.shape(bg,16));pad(b,15,9);b.setMinHeight(dp(49));
  if(action!=null)clickable(b,action);return b;
 }
 LinearLayout tile(){
  LinearLayout l=col();GradientDrawable bg=ui.shape(SURFACE,17);bg.setStroke(dp(1),EDGE);
  l.setBackground(bg);pad(l,19,15);return l;
 }
 void resize(){
  int w=a.getResources().getConfiguration().screenWidthDp;
  if(compact!=(w<650))page=-1;
  compact=w<650;
  int column=w>=1020?dp(954):-1;
  if(main.getLayoutParams().width!=column){main.getLayoutParams().width=column;main.requestLayout();}
  pad(content,compact?16:25,6);pad(actions,compact?16:25,12);
  pad(nav,Math.max(6,(w-920)/2),0);
  if(tab!=PREVIEW)refresh();
 }
 void pick(String id){
  if(tab!=TASK||page!=TASK||labels==null)return;
  if(ui.blocked()){ui.toast("请先结束当前操作");return;}
  if(!id.equals(selected))draft=null;
  prefs.edit().putString(KEY,id).apply();
  select(id);show(HOME);
 }
 void planSaved(String id){
  draft=null;
  prefs.edit().putString(KEY,id).apply();
  invalidatePlans();refresh();
 }
 void planRemoved(String id){
  if(id.equals(selected)){draft=null;prefs.edit().putString(KEY,ENTRY).apply();}
  invalidatePlans();refresh();
 }
 void preview(){show(PREVIEW);}
 void results(){
  returnTo=tab==LOG?LOG:HOME;example=false;show(RESULTS);
 }
 void showExample(boolean sample){
  example=sample;page=-1;show(RESULTS);
 }
 void backFromResults(){
  if(example)showExample(false);else show(returnTo);
 }
 void show(int which){
  tab=which;
  dual.setVisibility(which==PREVIEW?View.VISIBLE:View.GONE);
  shell.setVisibility(which==PREVIEW?View.GONE:View.VISIBLE);
  a.updateMeter();
  if(which==PREVIEW)return;
  scroll.scrollTo(0,0);refresh();
  if((which==HOME||which==OPTIONS)&&a.updates!=null)a.updates.schedule();
 }
 void refresh(){
  if(a.disposed)return;
  if(tab==PREVIEW)return;
  if(tab==HOME||tab==TASK)loadLabels();
  if(tab==OPTIONS){
   boolean enabled=a.getSystemService(NotificationManager.class).areNotificationsEnabled();
   boolean switchable=a.dashboard.canSwitch(a.dashboard.current);
   if(enabled!=notifications||switchable!=canSwitch)page=-1;
   notifications=enabled;canSwitch=switchable;
  }
  if(page!=tab)render();
  if(tab==HOME)home.update();
  if(tab==LOG&&history!=null)history.updateSummary();
  if(tab==RESULTS&&resultPage!=null)resultPage.update();
  base.removeCallbacks(progress);
  if(ticking())base.postDelayed(progress,1000);
 }
 void record(String msg){
  if(a.disposed||msg==null||msg.isEmpty())return;
  if(msg.equals("已清除本地记录"))forgetProfile();
  if(!msg.equals(latest)||events.isEmpty()){
   String line=msg.replace('\n',' ');
   events.addFirst(new String[]{clock.format(new Date()),line.length()>210?line.substring(0,210):line});
   if(events.size()>120)events.removeLast();
   if(page==LOG){
    if(tab==LOG&&a.visible)history.add(events.getFirst());
    else page=-1;
   }
  }
  latest=msg;
  if(a.visible&&tab!=PREVIEW&&(tab==HOME||tab==RESULTS||page!=tab||
     tab==OPTIONS&&canSwitch!=a.dashboard.canSwitch(a.dashboard.current)))refresh();
 }
 String state(){
  if(a.active||a.closing||a.retiring||a.opening||a.auto.busy()||a.login.busy()||a.bot!=null&&a.bot.running)
   return a.sessionTitle(false);
  if(a.bridge==null)return "等待 Shizuku";
  if(a.dashboard.current==null)return a.dashboard.failed?"检测失败，请重试":"正在检测实例";
  return a.slots[0].user<0?"未检测到游戏":"准备就绪";
 }
 void render(){
  int y=scroll.getScrollY();
  page=tab;home=null;history=null;resultPage=null;
  content.removeAllViews();actions.removeAllViews();
  LinearLayout head=row();
  if(tab==HOME){
   ImageView brand=new ImageView(a);
   brand.setImageResource(a.getApplicationInfo().icon);
   brand.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   head.addView(brand,dp(38),dp(38));gap(head,11);
  }
  if(tab==RESULTS){
   TextView back=button("‹",EDGE,WHITE,this::backFromResults);back.setTextSize(25);back.setContentDescription("返回");
   head.addView(back,dp(48),dp(48));gap(head,12);
  }
  head.addView(text(tab==HOME?a.getTitle().toString():tab==RESULTS?(example?"任务结果示例":"任务结果"):titles[tab],23,WHITE),flex());
  if(tab==OPTIONS)head.addView(text("Courtyard Companion  ·  "+version(),14,MUTED));
  content.addView(head,-1,dp(66));gap(content,4);
  if(tab==HOME)home=new Home(head);
  if(tab==TASK)tasks();
  if(tab==LOG)history=new History(head);
  if(tab==OPTIONS)options();
  if(tab==RESULTS)resultPage=new ResultPage(this);
  for(int i=0;i<nav.getChildCount();i++)((Tab)nav.getChildAt(i)).highlight(i==(tab==RESULTS?LOG:tab));
  actions.setVisibility(actions.getChildCount()==0?View.GONE:View.VISIBLE);
  if(y>0)scroll.scrollTo(0,y);
 }
 final class Tab extends LinearLayout {
  final LinearLayout icon=row();
  final HubArt art;
  final TextView label;
  Tab(int id){
   super(Hub.this.a);setOrientation(VERTICAL);setGravity(Gravity.CENTER);icon.setGravity(Gravity.CENTER);
   art=new HubArt(a,id,MUTED);icon.addView(art,dp(21),dp(21));addView(icon,dp(64),dp(31));
   label=text(titles[id],12,MUTED);label.setGravity(Gravity.CENTER);addView(label);clickable(this,()->show(id));
  }
  void highlight(boolean on){
   if(isSelected()==on)return;
   setSelected(on);icon.setBackground(on?ui.shape(0xff1c4548,22):null);
   art.color=on?MINT:MUTED;art.invalidate();label.setTextColor(art.color);
  }
 }
 String dailyName(){return ui.hasPair()?"双号日常":"本体日常";}
 String taskName(){
  return current!=null?current.name:DAILY.equals(selected)?dailyName():"自动登录";
 }
 String detail(){
  Tasks bot=a.bot;
  if(bot!=null&&bot.running&&bot.plan!=null&&bot.total>0)return bot.plan.title()+"  ·  本次 "+bot.total+" 轮";
  if(current!=null)return current.issue==null?current.detail:current.issue;
  return DAILY.equals(selected)?"庭院事务一键完成  ·  不挑战副本":"仅进入庭院  ·  不执行日常或挑战";
 }
 String instanceLabel(){
  if(a.dashboard.current==null)return a.dashboard.failed?"检测失败，请重试":"等待检测";
  if(a.slots[0].user<0)return "未找到本体";
  return ui.hasPair()?"本体和分身":"仅本体";
 }
 LinearLayout heading(String title,int icon,int tint){
  LinearLayout bar=row();bar.addView(new HubArt(a,icon,tint),dp(20),dp(20));gap(bar,9);
  bar.addView(text(title,14,tint),flex());bar.addView(text("›",20,MUTED));return bar;
 }
 static void set(TextView view,String value){
  if(!TextUtils.equals(view.getText(),value))view.setText(value);
 }
 enum Controls {
  CLOSING("正在结束所有画面",MUTED),MANUAL("继续备战",MINT),RUNNING("停止任务",ROSE),
  OPENING("全部结束",ROSE),ACTIVE("全部结束",ROSE),IDLE("后台登录",MINT);
  final String label;
  final int tint;
  Controls(String label,int tint){this.label=label;this.tint=tint;}
  boolean canStart(){return this==IDLE||this==ACTIVE;}
 }
 Controls controls(){
  if(a.closing||a.retiring)return Controls.CLOSING;
  if(a.bot!=null&&a.bot.running&&a.bot.manual&&!a.bot.automaticPrep&&a.bot.phase!=0)return Controls.MANUAL;
  if(a.auto.busy()||a.login.busy()||a.bot!=null&&a.bot.running)return Controls.RUNNING;
  if(a.opening||a.active&&a.testing)return Controls.OPENING;
  return a.active?Controls.ACTIVE:Controls.IDLE;
 }
 final class Home {
  final RunCard progress=new RunCard(Hub.this);
  final TextView chip=text("",13,GOLD),badge=text("",13,MINT),headline=text("",compact?23:29,WHITE),
    hint=text("",14,0xffc0dce0),title=text("",20,WHITE),config=text("",14,MUTED),
    screensTitle=text("",20,WHITE),screensHint=text("",14,MUTED),rec=text("",14,WHITE);
  final TextView first=button("",EDGE,MINT,this::firstClick),second=button("",MINT,INK,this::secondClick);
  final Space separator=new Space(a);
  Controls mode;
  final Label shown=current;
  final boolean daily=DAILY.equals(selected);
  final PlanManager.Options options;
  Home(LinearLayout head){
   chip.setBackground(ui.shape(0xff173238,20));pad(chip,13,7);
   clickable(chip,()->{if(a.bridge==null)a.connect(true);else show(OPTIONS);});head.addView(chip);
   FrameLayout banner=new FrameLayout(a);
   GradientDrawable sky=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff143c47,0xff1d4453,0xff2b4868});
   sky.setCornerRadius(dp(23));banner.setBackground(sky);banner.setClipToOutline(true);
   HubArt scene=new HubArt(a,HubArt.LANDSCAPE,0);
   if(compact)scene.setAlpha(.38f);banner.addView(scene,-1,-1);
   LinearLayout info=col();info.setGravity(Gravity.CENTER_VERTICAL);
   pad(info,compact?17:26,compact?9:12);
   info.addView(badge);info.addView(headline);
   if(!compact)gap(info,4);
   info.addView(hint);
   FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL);
   ip.rightMargin=dp(compact?42:218);banner.addView(info,ip);
   banner.setMinimumHeight(dp(compact?94:161));
   content.addView(banner,-1,-2);gap(content,compact?10:14);
   LinearLayout cards=compact?col():row();
   LinearLayout task=tile(),screens=tile();
   task.addView(heading("当前任务",1,MINT));shortLine(title);task.addView(title);
   config.setMaxLines(2);config.setEllipsize(TextUtils.TruncateAt.END);task.addView(config);clickable(task,()->show(TASK));
   screens.addView(heading("游戏预览",HubArt.SCREENS,GOLD));
   shortLine(screensTitle);shortLine(screensHint);
   screens.addView(screensTitle);screens.addView(screensHint);
   clickable(screens,Hub.this::preview);
   if(compact){
    pad(task,16,9);pad(screens,16,9);screens.setMinimumHeight(dp(48));
    cards.addView(task,-1,-2);gap(cards,9);cards.addView(screens,-1,-2);
   }
   else{cards.addView(task,flex());gap(cards,14);cards.addView(screens,flex());}
   content.addView(cards);
   if(ui.hasOwner()&&(daily||shown!=null&&shown.issue==null)){
    options=settingsFor(shown==null?null:shown.plan);
    addCard(options.root);
   }else options=null;
   if(compact)addCard(progress.body);
   LinearLayout note=tile(),line=row();line.addView(new HubArt(a,2,MUTED),dp(19),dp(19));gap(line,10);
   if(compact){pad(note,16,9);note.setMinimumHeight(dp(48));}
   rec.setMaxLines(2);rec.setEllipsize(TextUtils.TruncateAt.END);
   line.addView(rec,flex());gap(line,10);line.addView(text("日志  ›",14,MINT));note.addView(line);
   clickable(note,()->show(LOG));addCard(note);
   if(!compact)addCard(progress.body);
   actions.addView(first,flex());actions.addView(separator,dp(16),dp(12));actions.addView(second,flex());
  }
  void addCard(View card){
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
   lp.topMargin=dp(compact?9:14);content.addView(card,lp);
  }
  void update(){
   boolean linked=a.bridge!=null;
   set(chip,linked?"●   Shizuku 已连接":"○   连接 Shizuku");
   if(chip.getCurrentTextColor()!=(linked?MINT:GOLD))chip.setTextColor(linked?MINT:GOLD);
   set(badge,a.active?"●  会话运行中":"●  "+instanceLabel());set(headline,state());
   set(hint,a.auto.busy()?(ui.wantsPanel()?"本次准备关屏运行，请保持助手全屏。":"沿用游戏当前区服和默认角色，可以切换应用。"):a.active?"打开「游戏预览」查看画面，或进入日志查看进度。":compact?"登录时可切换到其他应用":"虚拟屏独立运行，登录时可以切换到其他应用。");
   RunSteps route=ui.waiting();
   if(route==null&&a.bot!=null&&a.bot.running)route=a.bot.steps;
   set(title,route==null?taskName():route.name);
   set(config,route==null?detail():route.hasBattle?"本次最多 "+route.rounds+" 轮"+(route.minutes>0?" · 限时 "+route.minutes+" 分钟":""):"庭院事务一键完成");
   set(rec,latest);progress.update();
   boolean games=a.active&&!a.testing&&(a.slots[0].id>0||a.slots[1].id>0);
   screensTitle.setVisibility(compact&&!a.active?View.GONE:View.VISIBLE);
   screensHint.setVisibility(compact&&!a.active?View.GONE:View.VISIBLE);
   set(screensTitle,games?screenName(0):a.active?"查看游戏画面":instanceLabel());
   set(screensHint,games&&ui.hasPair()?screenName(1):a.active?"查看状态或独立触控":"手动启动、独立触控与帧率设置");
   Controls next=controls();
   if(options!=null)options.root.setVisibility(next.canStart()?View.VISIBLE:View.GONE);
   if(next==Controls.IDLE&&!ui.hasOwner()){
    mode=next;boolean scanning=linked&&a.dashboard.current==null&&!a.dashboard.failed;
    first.setVisibility(View.GONE);separator.setVisibility(View.GONE);
    second.setVisibility(View.VISIBLE);second.setEnabled(!scanning);second.setAlpha(scanning?.55f:1f);
    set(second,!linked?"连接 Shizuku":scanning?"正在检测游戏…":"重新检测游戏");return;
   }
   first.setVisibility(View.VISIBLE);second.setEnabled(true);second.setAlpha(1f);
   set(second,next.canStart()?(shown!=null&&shown.issue!=null?"选择其他任务":"开始  ·  "+taskName()):"转入后台");
   if(mode==next)return;
   mode=next;
   int visible=mode==Controls.CLOSING?View.GONE:View.VISIBLE;
   separator.setVisibility(visible);second.setVisibility(visible);
   String label=mode.label;
   if(next==Controls.IDLE&&ui.hasPair())label="双号后台登录";
   if(!ui.hasPair()&&(next==Controls.ACTIVE||next==Controls.OPENING))label="结束预览";
   set(first,label);first.setTextColor(mode.tint);
   int width=mode==Controls.IDLE?(compact?132:175):(compact?102:142);
   first.setLayoutParams(mode.canStart()?new LinearLayout.LayoutParams(dp(width),-2):flex());
  }
  String screenName(int i){
   String nick=a.slots[i].id>0?a.names.label(i):null;
   return Instances.previewLabel(i,nick)+(a.slots[i].id>0?"":" · 待机");
  }
  boolean focused(){return tab==HOME&&home==this&&page==HOME&&a.hasWindowFocus();}
  void firstClick(){
   if(!focused()||justStarted())return;
   if(mode!=controls()){update();return;}
   switch(mode){
    case MANUAL:preview();a.controlCurrent();break;
    case RUNNING:a.controlCurrent();break;
    case ACTIVE:case OPENING:a.requestEnd();break;
    case IDLE:login(true);break;
    case CLOSING:break;
   }
  }
  void secondClick(){
   if(!focused()||mode!=controls()||justStarted())return;
   if(mode==Controls.IDLE&&!ui.hasOwner()){lastStart=SystemClock.elapsedRealtime();a.dashboard.refresh(false);return;}
   if(!mode.canStart()){if(mode!=Controls.CLOSING)a.moveTaskToBack(true);return;}
   if(shown!=null&&shown.issue!=null){show(TASK);return;}
   if(labels==null||shown!=current||daily!=DAILY.equals(selected))return;
   if(shown==null&&!daily){login(false);return;}
   if(!ready())return;
   if(options==null){invalidatePlans();refresh();return;}
   if(options.launchFromHome(shown==null?null:shown.plan)){started();refresh();}
  }
 }
 boolean ready(){
  if(!a.visible||a.disposed||!a.canAutomate()||ui.blocked()){a.note("请先结束当前操作");return false;}
  if(a.bridge==null||a.dashboard.current==null){a.dashboard.refresh(false);return false;}
  if(!ui.hasOwner()){a.note("未找到可用的阴阳师本体");return false;}
  if(!a.templates){a.note("当前为基础版，请在游戏预览中手动启动");return false;}
  return true;
 }
 void login(boolean background){
  if(!ready())return;
  a.auto.start(ui.taskMask(),null);
  if(a.auto.busy()){lastStart=SystemClock.elapsedRealtime();if(background)a.moveTaskToBack(true);}
 }
 void item(String name,String hint,String id,Runnable action){
  item(name,hint,id,action,null);
 }
 void item(String name,String hint,String id,Runnable action,Label plan){
  LinearLayout box=tile();if(tab==TASK)pad(box,19,11);box.setOrientation(0);box.setGravity(Gravity.CENTER_VERTICAL);
  boolean on=id!=null&&id.equals(selected);
  if(id!=null){
   if(on){GradientDrawable bg=ui.shape(0xff16343d,17);bg.setStroke(dp(2),MINT);box.setBackground(bg);}
   TextView radio=text(on?"●":"○",21,on?MINT:MUTED);box.addView(radio,dp(32),-2);
   box.setSelected(on);
  }
  LinearLayout labels=col();labels.addView(text(name,17,WHITE));
  if(hint!=null&&!hint.isEmpty())labels.addView(text(hint,13,MUTED));
  if(plan!=null&&plan.issue!=null)labels.addView(text(plan.issue,13,GOLD));
  if(on)labels.addView(text("当前任务",13,MINT));
  box.addView(labels,flex());gap(box,10);
  if(plan!=null){
   TextView more=button("更多",EDGE,MINT,null);
   more.setContentDescription(name+"，更多操作");
   more.setOnClickListener(v->ui.manage(v,id));
   box.addView(more);
  }else if(id==null)box.addView(text("›",22,MUTED));
  clickable(box,action);content.addView(box);gap(content,10);
 }
 void tasks(){
  content.addView(text("选好任务或方案后，回首页开始。刷绘卷仅运行本次。",14,MUTED));gap(content,13);
  item("自动登录",ui.hasPair()?"本体与分身进入庭院后停止操作":"本体进入庭院后停止操作",ENTRY,()->pick(ENTRY));
  item(dailyName(),"自动登录后执行庭院事务「一键完成」。可选领取每日红包和花合战奖励、完成后关闭游戏",DAILY,()->pick(DAILY));
  item("刷绘卷","八岐大蛇  ·  御灵  ·  觉醒材料",null,ui::quickSoul);
  gap(content,6);LinearLayout section=row();
  TextView heading=text("我的方案  ·  "+labels.size(),17,WHITE);heading.setAccessibilityHeading(true);
  section.addView(heading,flex());
  section.addView(button("＋ 新建方案",EDGE,MINT,()->{
   if(ui.blocked()||!ui.hasOwner()){Toast.makeText(a,"请先连接并结束当前操作",Toast.LENGTH_SHORT).show();return;}
   ui.new Editor(null,false);
  }));
  content.addView(section);gap(content,10);
  if(ui.db.damaged())content.addView(text("部分方案无法读取，已暂停保存和删除。仍可使用「刷绘卷」。",14,GOLD));
  else if(labels.isEmpty())content.addView(text("可以只做庭院事务，也可以设置副本和阵容。",14,MUTED));
  for(Label p:labels)item(p.name,p.summary,p.id,()->{
   if(!ui.available(p.plan)){ui.toast(ui.invalid(p.plan));return;}
   pick(p.id);
  },p);
 }
 final class History {
  final LinearLayout list=tile();
  final TextView count=text("",13,MUTED);
  final LinearLayout last=tile();
  final TextView summary=text("",14,WHITE),clear=text("清除结果",14,MUTED);
  TextView newestTime,newestLine;
  void updateSummary(){
   String s=RunHistory.summary(a);
   clear.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);set(summary,s.isEmpty()?"暂无日常或刷绘卷记录":s);
  }
  History(LinearLayout head){
   head.addView(count);updateCount();
   LinearLayout bar=row();
   bar.addView(text("最近一次日常或刷绘卷",16,MINT),flex());
   pad(clear,10,10);
   clickable(clear,()->{
    if(ui.blocked()){ui.toast("请先结束当前操作");return;}
    RunHistory.Snapshot before=RunHistory.read(a);if(before==null)return;
    new AlertDialog.Builder(a).setTitle("清除最近一次任务结果？")
     .setMessage("将删除这次任务的摘要和账号明细，保留方案和登录设置。")
     .setNegativeButton("取消",null).setPositiveButton("清除",(dlg,id)->{
      RunHistory.Snapshot current=RunHistory.read(a);
      if(ui.blocked()||current==null||!before.report.encode().equals(current.report.encode())||!RunHistory.clear(a)){
       ui.toast("任务或记录已变化，未清除结果");return;
      }
      updateSummary();
     }).show();
   });
   bar.addView(clear);last.addView(bar);last.addView(summary);gap(last,8);
   last.addView(button("查看任务结果  ›",EDGE,MINT,Hub.this::results));
   content.addView(last);updateSummary();
   gap(content,10);content.addView(text("最近一次任务摘要保存在本机。下方只保留本次会话最近 120 条消息。",14,MUTED));gap(content,12);
   for(String[] event:events){
    if(newestTime!=null)divider(list.getChildCount());
    list.addView(line(event,newestTime==null));
   }
   if(events.isEmpty())list.addView(text("暂无运行记录",14,MUTED));
   content.addView(list);actions.addView(button("查看游戏画面",EDGE,MINT,Hub.this::preview),flex());
  }
  void updateCount(){set(count,"本次会话  ·  "+events.size()+" 条");}
  void divider(int index){
   View rule=new View(a);rule.setBackgroundColor(EDGE);list.addView(rule,index,new LinearLayout.LayoutParams(-1,dp(1)));
  }
  LinearLayout line(String[] event,boolean first){
   LinearLayout l=row();pad(l,0,8);
   TextView time=text(event[0],13,first?MINT:MUTED),msg=text(event[1],14,first?WHITE:MUTED);
   time.setTypeface(Typeface.MONOSPACE);l.addView(time,dp(92),-2);l.addView(msg,flex());
   if(first){newestTime=time;newestLine=msg;}
   return l;
  }
  void add(String[] event){
   if(newestTime==null)list.removeAllViews();
   else{
    newestTime.setTextColor(MUTED);newestLine.setTextColor(MUTED);
    divider(0);
   }
   list.addView(line(event,true),0);updateCount();updateSummary();
   int limit=events.size()*2-1;
   if(list.getChildCount()>limit)list.removeViews(limit,list.getChildCount()-limit);
  }
 }
 private void cloneOption(Instances shown){
  if(shown==null||shown.clones.length==0)return;
  LinearLayout box=tile();pad(box,19,8);
  Switch toggle=ui.toggle("使用分身");
  toggle.setBackground(null);toggle.setPadding(0,0,0,0);toggle.setTextSize(17);
  toggle.setChecked(shown.useClones);toggle.setEnabled(canSwitch);
  String detail=shown.useClones?"双号模式 · 本体和分身":"单人模式 · 仅使用本体";
  TextView hint=text(canSwitch?detail:detail+"，结束预览后可切换",13,MUTED);
  toggle.setOnCheckedChangeListener((v,enabled)->{
   if(tab!=OPTIONS||page!=OPTIONS||!a.dashboard.switchClones(shown,enabled)){
    v.setChecked(shown.useClones);ui.toast("请在预览和任务结束后切换");refresh();
   }
  });
  box.addView(toggle,-1,-2);box.addView(hint);
  if(canSwitch)box.setOnClickListener(v->toggle.performClick());
  content.addView(box);gap(content,10);
 }
 void options(){
  cloneOption(a.dashboard.current);
  item("实例与登录",instanceLabel()+(ui.hasPair()?"  ·  配置分身和角色备注":"  ·  重新检测和设置角色备注"),null,()->a.dashboard.refresh(true));
  item("游戏预览","切换预览帧率、手动触控或启动单个实例",null,this::preview);
  if(ui.hasPair())item("关屏运行 · 实验",a.panelRun.tested()?"本机自检通过  ·  双号日常和双号自动组队可在启动前按次选择":"仅关闭显示，平板仍解锁  ·  点此运行双画面自检",null,a.panelRun::explain);
  item("后台状态通知",notifications?"已开启  ·  可从通知返回助手或结束所有画面":"未开启  ·  点此允许接收运行状态，关闭通知仍可运行",null,()->{
   if(!notifications&&Build.VERSION.SDK_INT>=33&&!prefs.getBoolean("requested-notify",false)){
    prefs.edit().putBoolean("requested-notify",true).apply();
    a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},54);
   }else{
    try{a.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()));}
    catch(ActivityNotFoundException e){Toast.makeText(a,"请到系统设置管理通知",Toast.LENGTH_SHORT).show();}
   }
  });
  item("Shizuku",a.bridge!=null?"已连接  ·  点此重新检测游戏实例":"未连接  ·  点此连接服务",null,()->{
   if(a.active){Toast.makeText(a,"请先结束所有画面再检测",Toast.LENGTH_SHORT).show();return;}
   a.dashboard.refresh(false);
  });
  item("检查更新","每天自动检查一次  ·  从 GitHub 获取新版",null,a.updates::check);
  content.addView(text("后台登录沿用游戏当前区服和默认角色。按电源键锁屏、系统休眠或结束助手会中止自动操作。"+(ui.hasPair()?"关屏运行不会锁定设备。":""),14,MUTED));
 }
}
