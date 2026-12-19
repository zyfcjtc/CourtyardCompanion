package dev.y700.duallab;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Local plans. A foreground start action creates one login continuation. */
final class PlanManager {
 private static final String NEW_PLAN="新建方案";
 static final int BG=0xff0d1724,PANEL=0xff172638,SOFT=0xff22364b,WHITE=0xfff3f7fa,
  MUTED=0xffadc0d5,GREEN=0xff76e5cb,GOLD=0xffffcd89,RED=0xffffa7a4;
 final Main a;
 final PlanStore db;
 PlanManager(Main a){this.a=a;db=new PlanStore(a);}
 int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
 LinearLayout row(boolean vertical){
  LinearLayout l=new LinearLayout(a);l.setOrientation(vertical?1:0);
  if(!vertical)l.setGravity(Gravity.CENTER_VERTICAL);return l;
 }
 void space(LinearLayout l,int n){l.addView(new Space(a),dp(n),dp(n));}
 GradientDrawable shape(int color,int r){
  GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;
 }
 LinearLayout panel(){
  LinearLayout l=row(true);l.setBackground(shape(PANEL,15));int p=dp(14);l.setPadding(p,p,p,p);return l;
 }
 TextView tx(String s,int size,int color){
  TextView v=new TextView(a);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(3),0,dp(3));
  if(size>=17)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
 }
 LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,-2,1);}
 Button btn(String label,boolean primary,Runnable r){
  Button b=new Button(a);b.setText(label);b.setAllCaps(false);b.setTextSize(14);b.setMinHeight(0);b.setMinimumHeight(dp(48));
  b.setTextColor(primary?BG:WHITE);b.setBackground(shape(primary?GREEN:SOFT,10));
  b.setPadding(dp(15),dp(5),dp(15),dp(5));b.setOnClickListener(v->r.run());return b;
 }
 CheckBox check(String label,boolean initial){
  CheckBox b=new CheckBox(a);b.setText(label);b.setChecked(initial);b.setTextColor(WHITE);b.setTextSize(14);b.setMinHeight(dp(48));return b;
 }
 Switch toggle(String label){
  Switch toggle=new Switch(a);
  toggle.setText(label);
  toggle.setBackground(shape(PANEL,15));toggle.setPadding(dp(14),dp(4),dp(14),dp(4));
  toggle.setTextSize(16);toggle.setTypeface(Typeface.DEFAULT_BOLD);toggle.setTextColor(WHITE);
  toggle.setSingleLine(false);toggle.setSwitchPadding(dp(12));toggle.setMinHeight(dp(48));
  int[][] states={{android.R.attr.state_checked},{}};
  toggle.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{GREEN,MUTED}));
  toggle.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{0xff35796e,0xff41566c}));
  return toggle;
 }
 void toast(String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
 boolean blocked(){return a.disposed||a.closing||a.retiring||a.opening||a.auto.busy()||a.login.busy()||a.bot!=null&&a.bot.running||a.testing&&a.active;}
 String scope(Battle p){
  int l=a.slots[0].user,r=a.slots[1].user;
  return RunPlan.scope(l,r,a.dashboard.alias(l),a.dashboard.alias(r),p);
 }
 String dailyScope(int mask){
  int l=a.slots[0].user,r=a.slots[1].user;
  return RunPlan.dailyScope(l,r,a.dashboard.alias(l),a.dashboard.alias(r),mask);
 }
 String modeHint(Battle p){
  if(p.autoTeam())return Battle.SIDES[p.leader]+"按昵称邀请"+Battle.SIDES[1-p.leader]+"。";
  if(p.kind==Battle.BOTH)return "确认副本后各自开战，共用限时。两边都完成后才开始下一轮。";
  if(p.kind==Battle.SOLO)return "确认副本后自动开战，无法确认时停止。";
  return "手动邀请队友并确认开战。";
 }
 String role(Battle p,int side){
  if(p.kind==Battle.SOLO||p.kind==Battle.BOTH)return "单刷";
  return side==p.leader?"队长":"队员";
 }
 int roleColor(Battle p,int side){
  return p.kind!=Battle.BOTH&&side==p.leader?GOLD:GREEN;
 }
 int taskMask(){
  Instances list=a.dashboard.current;
  return a.bridge==null||list==null?0:list.taskMask(a.slots[0].user,a.slots[1].user);
 }
 boolean hasOwner(){return taskMask()!=0;}
 boolean hasPair(){return taskMask()==3;}
 boolean available(Battle b){return b.ownerSolo()?hasOwner():hasPair();}
 boolean available(RunPlan p){
  return p.dailyOnly()?(taskMask()&p.dailyMask())==p.dailyMask():available(p.battle);
 }
 String invalid(RunPlan p){
  if(!hasOwner())return "请先检测本体";
  if(!available(p))return a.dashboard.current.clones.length>0?"请在设置中开启「使用分身」":"需要可用的阴阳师分身";
  if(p.dailyOnly())return p.scope.equals(dailyScope(p.dailyMask()))?null:"实例或角色已变化，请重新编辑日常方案";
  if(!p.scope.equals(scope(p.battle)))return "实例或角色已变化，请编辑并重新选择队伍";
  if(p.requiresPosition())return "旧方案需重新设置队伍。请点「编辑」填写分组和队伍编号。";
  return null;
 }
 private Page visiblePage;
 void resize(){
  if(visiblePage!=null&&visiblePage.dialog.isShowing())visiblePage.resize();
 }
 final class Page {
  final Dialog dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
  final LinearLayout body=row(true),footer=row(false);
  final int width;
  int maxHeight;
  Page(String title,String hint,int width){
   this.width=width;
   LinearLayout base=new LinearLayout(a){
    @Override protected void onMeasure(int w,int h){
     int height=MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?maxHeight:Math.min(maxHeight,MeasureSpec.getSize(h));
     super.onMeasure(w,MeasureSpec.makeMeasureSpec(height,MeasureSpec.AT_MOST));
    }
   };
   base.setOrientation(LinearLayout.VERTICAL);
   int p=dp(14);base.setPadding(p,dp(10),p,dp(12));base.setBackground(shape(BG,20));
   TextView heading=tx(title,21,WHITE);heading.setAccessibilityHeading(true);base.addView(heading);
   if(!hint.isEmpty())base.addView(tx(hint,13,MUTED));
   space(base,6);ScrollView sc=new ScrollView(a);sc.addView(body);
   base.addView(sc,new LinearLayout.LayoutParams(-1,-2,1));space(base,10);base.addView(footer);
   dialog.setContentView(base);dialog.setCanceledOnTouchOutside(false);
   dialog.setOnDismissListener(d->{if(visiblePage==this&&!dialog.isShowing())visiblePage=null;});
   Window w=dialog.getWindow();w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
   w.setDimAmount(.65f);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
   w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  }
  void resize(){
   Rect bounds=a.getWindowManager().getCurrentWindowMetrics().getBounds();
   maxHeight=(int)(bounds.height()*.90);
   dialog.getWindow().setLayout(Math.min(dp(width),(int)(bounds.width()*.95)),ViewGroup.LayoutParams.WRAP_CONTENT);
   body.requestLayout();
  }
  void open(){visiblePage=this;resize();dialog.show();}
  void close(){dialog.dismiss();}
 }
 private RunPlan find(String id){
  for(RunPlan p:db.all())if(p.id.equals(id))return p;
  return null;
 }
 void manage(View anchor,String id){
  if(blocked()){toast("请先结束当前操作");return;}
  RunPlan plan=find(id);
  if(plan==null){toast("方案已变化，请重新选择");return;}
  PopupMenu menu=new PopupMenu(a,anchor,Gravity.END);
  boolean editable=available(plan);
  menu.getMenu().add(0,1,0,"编辑").setEnabled(editable);
  menu.getMenu().add(0,2,1,"复制").setEnabled(editable);
  menu.getMenu().add(0,3,2,"删除");
  menu.setOnMenuItemClickListener(item->{
   if(blocked()||!unchanged(plan)){toast("方案或任务状态已变化，请重新选择");return true;}
   if(item.getItemId()==3){
    new AlertDialog.Builder(a).setTitle("删除「"+plan.name+"」？")
      .setMessage("只删除这份方案，游戏内的队伍和御魂会保留。")
      .setNegativeButton("取消",null).setPositiveButton("删除",(d,n)->{
       if(blocked()||!unchanged(plan)||!db.remove(id)){toast("未能删除，请核对当前方案");return;}
       a.hub.planRemoved(id);
      }).show();
   }else if(!available(plan))toast("请先检测方案需要的游戏实例");
   else new Editor(plan,item.getItemId()==2);
   return true;
  });
  menu.show();
 }
 private boolean unchanged(RunPlan plan){
  RunPlan current=find(plan.id);
  return current!=null&&current.encode().equals(plan.encode());
 }
 EditText input(String value,int limit){
  EditText e=new EditText(a);e.setSingleLine();e.setTextSize(15);e.setTextColor(WHITE);
  e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
  e.setText(value);e.setSelectAllOnFocus(true);return e;
 }
 int count(EditText field){
  try{int n=Integer.parseInt(field.getText().toString());if(n>=1&&n<=999)return n;}catch(Exception ignored){}
  field.setError("请输入 1–999 轮");return 0;
 }
 EditText timeField(int value){
  EditText field=input(value==0?"":String.valueOf(value),10);
  field.setInputType(InputType.TYPE_CLASS_NUMBER);
  field.setContentDescription("限时（分钟）");field.setHint("不限");field.setHintTextColor(MUTED);return field;
 }
 int minutes(EditText field){
  try{return RunPlan.parseMinutes(field.getText().toString());}
  catch(IllegalArgumentException bad){field.requestFocus();field.setError(bad.getMessage());return -1;}
 }
 void fieldStyle(EditText v){
  GradientDrawable focus=shape(SOFT,10);focus.setStroke(dp(1),GREEN);
  StateListDrawable background=new StateListDrawable();
  background.addState(new int[]{android.R.attr.state_focused},focus);
  background.addState(new int[0],shape(SOFT,10));
  v.setBackground(background);v.setPadding(dp(12),dp(7),dp(12),dp(7));v.setMinimumHeight(dp(48));
 }
 LinearLayout field(TextView label,View v){
  LinearLayout group=row(true);group.addView(label,-2,-2);
  if(v.getId()==View.NO_ID)v.setId(View.generateViewId());
  label.setLabelFor(v.getId());
  if(v instanceof EditText)fieldStyle((EditText)v);
  group.addView(v,-1,-2);return group;
 }
 TextView fieldLabel(String text){
  TextView label=tx(text,13,MUTED);label.setPadding(0,dp(2),0,0);return label;
 }
 LinearLayout field(String label,View v){return field(fieldLabel(label),v);}
 // Optional settings are scoped to the visible selection, never written to a saved plan.
 final class Options {
  final LinearLayout root=panel(),body=row(true),screen=row(true);
  final CheckBox hana=check("领每日红包和花合战奖励，检查 100 点宝箱",false),close=check("",false);
  CheckBox dark;
  final TextView toggle=tx("",15,GREEN),summary=tx("",14,WHITE);
  final EditText runs,cap;
  final boolean each,editor;
  int mask=-1;
  Options(RunPlan saved,boolean editor){
   this.editor=editor;
   boolean battle=saved!=null&&!saved.dailyOnly();
   each=battle&&saved.battle.kind==Battle.BOTH;
   LinearLayout header=row(false);header.setMinimumHeight(dp(48));
   header.addView(toggle);space(header,12);summary.setGravity(Gravity.END);header.addView(summary,flex());
   header.setOnClickListener(v->expand(body.getVisibility()!=View.VISIBLE));
   root.addView(header);root.addView(body);body.setVisibility(View.GONE);
   root.setPadding(dp(15),dp(3),dp(15),dp(3));
   if(!battle){runs=cap=null;}
   else{
    Columns limits=new Columns(230);
    runs=input(String.valueOf(saved.rounds),10);runs.setInputType(InputType.TYPE_CLASS_NUMBER);
    cap=timeField(saved.minutes);
    limits.addView(field(each?"每号最多轮数":"最多轮数",runs));
    limits.addView(field("限时（分钟）",cap));body.addView(limits);
   }
   body.addView(hana);body.addView(close);body.addView(screen);
  }
  void expand(boolean show){
   body.setVisibility(show?View.VISIBLE:View.GONE);
   toggle.setText(show?"运行设置  －":"运行设置  ＋");
   if(show){summary.setText(editor?"这些选项不随方案保存":"");return;}
   StringJoiner parts=new StringJoiner(" · ");
   if(runs!=null){
    String n=runs.getText().toString(),m=cap.getText().toString();
    parts.add((each?"每号 ":"")+(n.isEmpty()?"未填轮数":n+" 轮"));
    parts.add(m.isEmpty()||m.equals("0")?"不限时":m+" 分钟");
   }
   if(hana.isChecked())parts.add("每日红包和花合战");
   if(close.isChecked())parts.add("关闭游戏");
   if(dark!=null&&dark.isChecked())parts.add("关屏");
   if(parts.length()==0)parts.add(mask==0?"关屏运行未开启":"跳过红包和花合战 · 保留游戏");
   summary.setText(parts.toString());
  }
  boolean launchFromHome(RunPlan saved){
   if(runs==null)return launch(saved,saved==null?1:0,0,false);
   int n=count(runs),limit=minutes(cap);
   if(n==0||limit<0){
    expand(true);
    EditText bad=n==0?runs:cap;
    bad.post(bad::requestFocus);return false;
   }
   return launch(saved,n,limit,false);
  }
  void configure(int daily,boolean panel,boolean claim){
   if(mask!=daily){
    mask=daily;close.setChecked(false);hana.setChecked(daily!=0&&claim);
    close.setText(daily==1?"日常完成后关闭本体":"日常完成后关闭本体和分身");
    hana.setVisibility(daily==0?View.GONE:View.VISIBLE);close.setVisibility(hana.getVisibility());
   }
   if(panel&&(dark==null||dark.isEnabled()!=a.panelRun.tested())){
    screen.removeAllViews();dark=a.panelRun.choice(screen);
   }else if(!panel&&dark!=null)dark.setChecked(false);
   screen.setVisibility(panel?View.VISIBLE:View.GONE);
   root.setVisibility(runs!=null||daily!=0||panel?View.VISIBLE:View.GONE);
   expand(body.getVisibility()==View.VISIBLE);
  }
  boolean launch(RunPlan p,int n,int limit,boolean quick){
   return start(p,n,limit,hana.isChecked(),close.isChecked(),dark!=null&&dark.isChecked(),quick,mask);
  }
 }
 void quickSoul(){
  if(blocked()||!hasOwner()){toast("请先连接服务并结束正在执行的操作");return;}
  new Editor(null,false,true);
 }
 int open(){return (a.slots[0].id>0?1:0)|(a.slots[1].id>0?2:0);}
 boolean start(RunPlan p,int rounds,int minutes,boolean hana,boolean closeGames,boolean dark,boolean quick,int dailyMask){
  if(!a.visible||a.isFinishing()||a.isDestroyed()||blocked()||!a.canAutomate()||
     !a.templates||!hasOwner()){
   a.note("请在前台连接服务并结束其他操作，任务未启动");return false;
  }
  boolean dailyOnly=p==null||p.dailyOnly();
  boolean validLimits=dailyOnly?rounds==(p==null?1:0)&&minutes==0:rounds>=1&&rounds<=999&&minutes>=0&&minutes<=999;
  if(!validLimits||dailyMask!=(p==null?taskMask():p.dailyMask())||quick&&(p==null||p.daily)||
     (hana||closeGames)&&p!=null&&!p.daily){
   a.note("运行设置不适用于当前任务");return false;
  }
  boolean panel=dailyOnly?dailyMask==3:p.battle.autoTeam();
  if(dark&&(!panel||!a.panelRun.tested()||!a.panelRun.fullScreen())){
   a.note("关屏运行需要通过自检并保持全屏");return false;
  }
  if(p!=null){
   String issue=invalid(p);
   if(issue!=null){a.note(issue);return false;}
   if(!quick&&!unchanged(p)){a.note("方案已变化，请重新选择");return false;}
   p=RunPlan.decode(p.encode());
  }
  // Worker callbacks from a stopped plan retain their own object and cannot
  // mutate the new plan, even if their generation numbers happen to match.
  Tasks task=new Tasks(a);
  a.bot=task;
  Approval approval=new Approval(p,rounds,task.generation,hana,closeGames,minutes,quick,dailyMask);
  PlannedStart continuation=new PlannedStart(task,approval,dark);
  a.auto.start(approval.participants(),continuation);
  return a.auto.busy()&&a.auto.then==continuation;
 }
 private final class PlannedStart implements Runnable {
  final Tasks task;final Approval approval;final boolean dark;
  PlannedStart(Tasks t,Approval approval,boolean dark){this.task=t;this.approval=approval;this.dark=dark;}
  public void run(){launch(task,approval,dark);}
 }
 boolean wantsPanel(){
  if(waiting()==null)return false;
  PlannedStart pending=(PlannedStart)a.auto.then;
  return pending.dark&&pending.approval.foreground==a.panelRun.foreground();
 }
 RunSteps waiting(){
  return a.auto.busy()&&a.auto.then instanceof PlannedStart?((PlannedStart)a.auto.then).approval.steps:null;
 }
 private void launch(Tasks t,Approval approval,boolean dark){
  int before=t.generation;
  t.launch(approval);
  if(dark&&t.running&&t.generation==before+1)a.panelRun.request(t,approval.foreground);
 }
 private boolean unchanged(RunPlan p,boolean once){
  if(invalid(p)!=null)return false;
  return once||unchanged(p);
 }
 // Created only by an explicit foreground start. Never persisted.
 // AutoEntry owns the sole continuation. Stopping a task invalidates its generation.
 final class Approval {
  final int foreground=a.panelRun.foreground();
  final RunPlan plan; // null selects the built-in daily shortcut
  private final int user0=a.slots[0].user,user1=a.slots[1].user;
  final int rounds,minutes,dailyMask;
  final boolean hana,closeGames,once;
  final RunSteps steps;
  private final int generation;
  private boolean used;
  private Approval(RunPlan plan,int rounds,int generation,boolean hana,boolean closeGames,int minutes,boolean once,int dailyMask){
   this.plan=plan;this.rounds=rounds;this.generation=generation;
   this.dailyMask=dailyMask;
   boolean daily=dailyMask!=0;
   this.hana=daily&&hana;this.closeGames=daily&&closeGames;this.minutes=minutes;this.once=once;
   steps=new RunSteps(plan==null?(dailyMask==1?"本体日常":"双号日常"):plan.name,plan==null?null:plan.battle,
      plan==null?0:rounds,minutes,true,daily,this.hana,this.closeGames,true);
  }
  int participants(){return plan==null||plan.dailyOnly()?dailyMask:plan.battle.mask;}
  synchronized boolean consume(Tasks t){
   if(used)return false;
   used=true;
   int required=participants();
   if(a.bot!=t||generation!=t.generation||a.isFinishing()||a.isDestroyed()||blocked()||!a.canAutomate()||
     !a.active||a.bridge==null||!a.templates||
     !hasOwner()||dailyMask==3&&!hasPair()||a.slots[0].user!=user0||a.slots[1].user!=user1||
     (open()&required)!=required||plan!=null&&!unchanged(plan,once)){
    a.note("运行条件已变化，未启动任务。请重新选择");return false;
   }
   return true;
  }
 }
 // Keep the full choices in the menu even when the selected value is shorter.
 Spinner spinner(String[] labels,int initial,String... selectedLabels){
  Spinner s=new Spinner(a);
  ArrayAdapter<String> values=new ArrayAdapter<String>(a,android.R.layout.simple_spinner_item,labels){
   @Override public View getView(int index,View recycled,ViewGroup parent){
    TextView label=(TextView)super.getView(index,recycled,parent);
    if(selectedLabels.length!=0){
     label.setText(selectedLabels[index]);label.setContentDescription(labels[index]);
    }
    label.setTextSize(15);label.setTextColor(WHITE);label.setSingleLine(false);label.setEllipsize(null);
    return label;
   }
  };
  s.setMinimumHeight(dp(48));
  values.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(values);s.setSelection(initial);return s;
 }
 void changed(Spinner s,Runnable r){
  s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   public void onNothingSelected(AdapterView<?> p){}
   public void onItemSelected(AdapterView<?> parent,View view,int index,long id){r.run();}
  });
 }
 // Reflow the existing controls when the window changes width. Rebuilding the
 // form would reset unsaved edits and account selections on rotation.
 private final class Columns extends LinearLayout {
  final int threshold;
  final float ratio;
  Columns(int width){this(width,1f);}
  Columns(int width,float firstWeight){
   super(PlanManager.this.a);threshold=dp(width);ratio=firstWeight;setBaselineAligned(false);
  }
  @Override protected void onMeasure(int widthSpec,int heightSpec){
   boolean stack=MeasureSpec.getSize(widthSpec)<threshold*Math.max(1f,getResources().getConfiguration().fontScale);
   setOrientation(stack?VERTICAL:HORIZONTAL);
   boolean first=true;
   for(int i=0;i<getChildCount();i++){
    if(getChildAt(i).getVisibility()==View.GONE)continue;
    LayoutParams p=(LayoutParams)getChildAt(i).getLayoutParams();
    p.width=stack?LayoutParams.MATCH_PARENT:0;p.height=LayoutParams.WRAP_CONTENT;p.weight=stack?0:first?ratio:1;
    p.leftMargin=!stack&&!first?dp(10):0;p.topMargin=stack&&!first?dp(8):0;
    first=false;
   }
   super.onMeasure(widthSpec,heightSpec);
  }
 }
 final class Editor {
  static final int POSITION=1;
  final RunPlan original;final boolean duplicate;
  final Page page;
  final boolean paired=hasPair();
  final int owner=a.slots[0].user,clone=a.slots[1].user;
  final Object service=a.bridge;
  final String ownerAlias=a.dashboard.alias(owner),cloneAlias=a.dashboard.alias(clone);
  final Options options=new Options(null,true);
  final EditText name,runs,cap;
  final Switch fight;
  final Spinner dailyAccounts;
  boolean dailyConfigured;
  final Spinner dungeon;
  final Spinner[] targets=new Spinner[Battle.DUNGEONS.length],floors=new Spinner[targets.length];
  final LinearLayout[] targetFields=new LinearLayout[targets.length];
  final Participants[] participants=new Participants[targets.length];
  final Columns teams=new Columns(570);
  final TextView runsLabel=fieldLabel(""),capLabel=fieldLabel(""),hint=tx("",13,MUTED);
  final LinearLayout[] floorFields=new LinearLayout[targets.length];
  final Spinner[] presets=new Spinner[2];final CheckBox[] wear=new CheckBox[2];
  final EditText[] positions=new EditText[2];
  // Unsaved choices belong to one editor, target and participant set.
  final class Draft {
   final int selection;
   final String position;
   final boolean swap;
   Draft(int i){
    selection=presets[i].getSelectedItemPosition();
    position=positions[i].getText().toString();
    swap=wear[i].isChecked();
   }
  }
  final Map<String,Draft> drafts=new HashMap<>();
  String profile="";
  // Separate selectors per dungeon keep the team captain and solo accounts independent.
  final class Participants {
   static final int BOTH_ACCOUNTS=2;
   final Columns controls=new Columns(248);
   final LinearLayout leaderField,soloField,friendField,dailyBox=row(true);
   final Spinner kind,leader,solo;
   final EditText friend;
   final Switch daily;
   int lastDailyMode=-1;
   Participants(int section,RunPlan saved,int defaultMode,boolean allowDaily){
    Battle b=saved==null?null:saved.battle;
    int mode=b==null?defaultMode:b.kind;
    kind=!paired||!Battle.spec(section).supportsTeam?null:
      spinner(new String[]{"组队 · 双号","组队 · 好友","单刷"},mode==Battle.BOTH?Battle.SOLO:mode);
    if(kind!=null)controls.addView(field("模式",kind));
    leader=spinner(Battle.SIDES,b!=null&&(mode==Battle.LOCAL||mode==Battle.FRIEND)?b.leader:0);
    int account=mode==Battle.BOTH?BOTH_ACCOUNTS:b!=null&&mode==Battle.SOLO?b.leader:0;
    solo=paired?spinner(new String[]{"本体","分身","两个号各自单刷"},account,"本体","分身","各自单刷")
      :spinner(new String[]{"本体"},account);
    leaderField=field("队长",leader);soloField=field("单刷账号",solo);
    controls.addView(leaderField);controls.addView(soloField);
    friend=input(b==null?"":b.friend,64);friend.setHint("仅供手动核对");friend.setHintTextColor(MUTED);
    friendField=field("好友昵称",friend);
    daily=allowDaily?toggle("庭院一键完成"):null;
    if(daily!=null){
     daily.setChecked(saved!=null&&saved.daily);
     dailyBox.addView(daily,-1,-2);space(dailyBox,8);
    }
   }
   void listen(){
    if(daily!=null)daily.setOnCheckedChangeListener((v,on)->refresh());
    if(kind!=null)changed(kind,Editor.this::refresh);
    changed(leader,Editor.this::refresh);changed(solo,Editor.this::refresh);
   }
   Battle selection(int code,boolean preview){
    int mode=kind==null?Battle.SOLO:kind.getSelectedItemPosition();
    if(mode==Battle.SOLO){
     int account=solo.getSelectedItemPosition();
     return account==BOTH_ACCOUNTS?new Battle(0,Battle.BOTH,code,""):new Battle(account,Battle.SOLO,code,"");
    }
    return new Battle(leader.getSelectedItemPosition(),mode,code,preview?"preview":friend.getText().toString());
   }
   void display(boolean active,Battle battle){
    int mode=battle.kind;
    if(active&&daily!=null){
     if(lastDailyMode!=-1&&lastDailyMode!=mode)daily.setChecked(false);
     lastDailyMode=mode;
    }
    boolean single=mode==Battle.SOLO||mode==Battle.BOTH;
    controls.setVisibility(active&&paired?View.VISIBLE:View.GONE);
    leaderField.setVisibility(single?View.GONE:View.VISIBLE);
    soloField.setVisibility(single?View.VISIBLE:View.GONE);
    friendField.setVisibility(active&&mode==Battle.FRIEND?View.VISIBLE:View.GONE);
    dailyBox.setVisibility(active&&battle.supportsDaily()?View.VISIBLE:View.GONE);
   }
  }
  void action(LinearLayout line,String label,boolean primary,Runnable click){
   if(line.getChildCount()>0)space(line,8);
   Button b=btn(label,primary,click);b.setMinWidth(0);b.setMinimumWidth(0);
   b.setMinHeight(dp(48));b.setPadding(dp(6),dp(6),dp(6),dp(6));
   line.addView(b,new LinearLayout.LayoutParams(0,-2,primary?1.5f:1f));
  }
  Editor(RunPlan p,boolean copy){this(p,copy,false);}
  Editor(RunPlan p,boolean copy,boolean quick){
   original=p;duplicate=copy;
   RunPlan setup=p!=null&&!p.dailyOnly()?p:null;
   int section=setup==null?Battle.OROCHI:Battle.dungeon(setup.battle.level);
   int defaultMode=paired?Battle.LOCAL:Battle.SOLO;
   page=new Page(quick?"刷绘卷":p==null?NEW_PLAN:copy?"复制方案":"编辑方案","",955);
   name=quick?null:input(p==null?NEW_PLAN:p.name+(copy?"（复制）":""),RunPlan.MAX_NAME);
   LinearLayout dailyToggles=row(true),battleCard=row(true),battleBody=row(true);
   battleCard.setBackground(shape(PANEL,15));
   int inset=dp(14);
   battleBody.setPadding(inset,quick?inset:0,inset,inset);
   fight=quick?null:toggle("刷副本");
   if(quick)dailyAccounts=null;
   else{
    TextView nameLabel=tx("方案名称",14,MUTED);
    nameLabel.setPadding(0,0,dp(12),0);
    LinearLayout nameField=field(nameLabel,name);
    nameField.setOrientation(LinearLayout.HORIZONTAL);nameField.setGravity(Gravity.CENTER_VERTICAL);
    page.body.addView(nameField);space(page.body,8);
    page.body.addView(dailyToggles);
    dailyConfigured=p!=null&&p.dailyOnly();
    fight.setChecked(!dailyConfigured);
    LinearLayout dailyBody=panel();
    dailyBody.addView(tx("庭院一键完成",16,WHITE));
    dailyAccounts=paired?spinner(new String[]{"本体","本体和分身"},p!=null&&p.dailyMask()==1?0:1):null;
    if(paired){
     dailyBody.addView(field("日常账号",dailyAccounts));
     changed(dailyAccounts,this::refresh);
    }else dailyBody.addView(tx("仅本体",14,MUTED));
    LinearLayout.LayoutParams dailyLayout=new LinearLayout.LayoutParams(-1,-2);
    dailyLayout.bottomMargin=dp(12);page.body.addView(dailyBody,dailyLayout);

    battleCard.addView(fight,-1,-2);
    View divider=new View(a);divider.setBackgroundColor(SOFT);
    battleBody.addView(divider,-1,dp(1));space(battleBody,6);
    Runnable showMode=()->{
     int withBattle=dailyOnly()?View.GONE:View.VISIBLE;
     dailyBody.setVisibility(dailyOnly()?View.VISIBLE:View.GONE);
     dailyToggles.setVisibility(withBattle);
     battleBody.setVisibility(withBattle);
    };
    showMode.run();
    fight.setOnCheckedChangeListener((v,on)->{
     seedAccounts(on);
     showMode.run();
     refresh();
    });
   }
   battleCard.addView(battleBody);page.body.addView(battleCard);
   Columns form=new Columns(860,1.22f);
   LinearLayout settings=row(true),accounts=row(true);
   Columns targetRow=new Columns(390,2f),targetPair=new Columns(248),limits=new Columns(220);
   dungeon=spinner(Battle.DUNGEONS,section);
   targetPair.addView(field("副本",dungeon));targetRow.addView(targetPair);
   // Each dungeon retains its last target while this dialog is open.
   for(int i=0;i<targets.length;i++){
    Battle.DungeonSpec spec=Battle.spec(i);
    boolean restore=setup!=null&&i==section;
    int selected=restore?Battle.target(setup.battle.level):spec.defaultTarget;
    String[] choices=spec.choices();
    targets[i]=i==Battle.OROCHI?spinner(choices,selected,spec.choices(false)):spinner(choices,selected);
    targetFields[i]=field(spec.targetLabel,targets[i]);targetPair.addView(targetFields[i]);
    if(spec.floorCount>0){
     int layer=restore?Battle.floor(setup.battle.level):spec.defaultFloor;
     floors[i]=spinner(spec.floors(),layer-1);
     floorFields[i]=field("层数",floors[i]);targetRow.addView(floorFields[i]);
    }
   }
   settings.addView(targetRow);
   for(int i=0;i<participants.length;i++){
    Participants choice=participants[i]=new Participants(i,i==section?setup:null,defaultMode,!quick);
    if(choice.daily!=null)dailyToggles.addView(choice.dailyBox);
    settings.addView(choice.controls);settings.addView(choice.friendField);
   }
   settings.addView(hint);

   runs=input(setup==null?"1":String.valueOf(setup.rounds),10);runs.setInputType(InputType.TYPE_CLASS_NUMBER);
   cap=timeField(setup==null?0:setup.minutes);
   limits.addView(field(runsLabel,runs));limits.addView(field(capLabel,cap));settings.addView(limits);
   settings.addView(tx("从首轮计时，达到任一上限后不再开新局。",13,MUTED));
   LinearLayout rosterTitle=row(false);
   TextView rosterLabel=tx("阵容与御魂",14,MUTED);rosterLabel.setAccessibilityHeading(true);
   rosterTitle.addView(rosterLabel);space(rosterTitle,10);
   View rule=new View(a);rule.setBackgroundColor(SOFT);
   rosterTitle.addView(rule,new LinearLayout.LayoutParams(0,dp(1),1));
   accounts.addView(rosterTitle);space(accounts,4);accounts.addView(teams);
   form.addView(settings);form.addView(accounts);battleBody.addView(form);

   for(Spinner target:targets)changed(target,this::refresh);
   for(Spinner floor:floors)if(floor!=null)changed(floor,this::refresh);
   changed(dungeon,this::refresh);
   for(Participants choice:participants)choice.listen();
   LinearLayout.LayoutParams spacing=new LinearLayout.LayoutParams(-1,-2);
   spacing.topMargin=dp(8);page.body.addView(options.root,spacing);
   action(page.footer,"取消",false,page::close);
   if(!quick)action(page.footer,"保存",false,()->save(false));
   action(page.footer,quick?"开始刷绘卷":"保存并开始",true,()->save(true));
   refresh();page.open();
  }
  // Carry over the accounts on the first switch. Later switches restore each draft.
  void seedAccounts(boolean battle){
   if(!battle&&!dailyConfigured){
    dailyConfigured=true;
    if(paired)dailyAccounts.setSelection(selection(true).mask==3?1:0);
   }else if(battle&&profile.isEmpty()){
    Participants first=participants[dungeon.getSelectedItemPosition()];
    if(first.kind!=null)first.kind.setSelection(dailyAccountsMask()==3?Battle.LOCAL:Battle.SOLO);
    first.daily.setChecked(true);
   }
  }
  boolean dailyOnly(){return fight!=null&&!fight.isChecked();}
  int dailyAccountsMask(){return dailyAccounts!=null&&dailyAccounts.getSelectedItemPosition()==1?3:1;}
  Battle selection(boolean preview){
   int section=dungeon.getSelectedItemPosition();
   int layer=floors[section]==null?0:floors[section].getSelectedItemPosition()+1;
   int code=Battle.code(section,targets[section].getSelectedItemPosition(),layer);
   return participants[section].selection(code,preview);
  }
  void refresh(){
   if(dailyOnly()){
    int mask=dailyAccountsMask();
    options.configure(mask,mask==3,true);
    return;
   }
   Battle b=selection(true);
   int section=Battle.dungeon(b.level),mode=b.kind,first=b.leader;
   String key=mode+"-"+first+"-"+b.level;
   if(key.equals(profile)){configureOptions(b);return;}
   for(int i=0;i<2;i++)if(presets[i]!=null)drafts.put(profile+"/"+i,new Draft(i));
   profile=key;
   for(int i=0;i<targetFields.length;i++){
    int visibility=section==i?View.VISIBLE:View.GONE;
    targetFields[i].setVisibility(visibility);
    if(floorFields[i]!=null)floorFields[i].setVisibility(visibility);
    participants[i].display(section==i,b);
   }
   runsLabel.setText(mode==Battle.BOTH?"每号最多轮数":"最多轮数");
   capLabel.setText(mode==Battle.BOTH?"共用限时（分钟）":"限时（分钟）");
   cap.setContentDescription(capLabel.getText());
   hint.setText(modeHint(b));
   configureOptions(b);
   boolean matchingLevel=original!=null&&!original.dailyOnly()&&original.battle.level==b.level;
   boolean same=matchingLevel&&original.battle.kind==mode&&
     original.battle.leader==first&&original.scope.equals(scope(original.battle));
   teams.removeAllViews();
   for(int i=0;i<2;i++){
    presets[i]=null;wear[i]=null;positions[i]=null;if(!b.uses(i))continue;
    LinearLayout team=row(true);
    GradientDrawable surface=shape(0xff101e2e,11);surface.setStroke(dp(1),SOFT);
    team.setBackground(surface);team.setPadding(dp(10),dp(2),dp(6),dp(2));
    teams.addView(team);
    Columns selection=new Columns(228,.9f);selection.setGravity(Gravity.CENTER_VERTICAL);
    team.addView(selection);
    LinearLayout heading=row(false);
    TextView account=tx(a.dashboard.name(i),16,WHITE);
    account.setSingleLine();account.setEllipsize(TextUtils.TruncateAt.END);
    account.setTooltipText(account.getText());
    heading.addView(account,flex());space(heading,8);
    TextView role=tx(role(b,i),13,roleColor(b,i));
    role.setBackground(shape(SOFT,8));role.setPadding(dp(9),dp(4),dp(9),dp(4));
    heading.addView(role);selection.addView(heading);
    if(a.slots[i].user<0){team.addView(tx("未检测到实例",14,RED));continue;}
    Draft draft=drafts.get(profile+"/"+i);
    boolean numbered=same&&original.numbered(i);
    boolean legacy=matchingLevel&&!original.roster[i].isEmpty();
    int initial=draft!=null?draft.selection:numbered||legacy?POSITION:0;
    String value=draft!=null?draft.position:numbered?original.tab[i]+"，"+original.number[i]:"";
    boolean swap=draft!=null?draft.swap:same&&original.swap[i];
    Spinner selector=presets[i]=spinner(new String[]{"沿用当前阵容和御魂","按编号选择阵容"},initial,"沿用当前","编号选队");
    selection.addView(selector);
    LinearLayout entry=row(true);
    EditText position=positions[i]=input(value,32);
    position.setHint("例 1，1");position.setHintTextColor(MUTED);
    position.setContentDescription(Battle.SIDES[i]+"分组和队伍编号");
    position.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    entry.addView(tx(RunPlan.positionHint()+"（按游戏内顺序）",13,MUTED));
    Columns gearRow=new Columns(242,.8f);
    fieldStyle(position);gearRow.addView(position);
    CheckBox gear=wear[i]=check("套用预设御魂",swap);gearRow.addView(gear);
    entry.addView(gearRow);
    if(legacy)entry.addView(tx("旧方案请重新填写编号",13,GOLD));
    TextView transfer=tx("换装可能转移其他式神的御魂或契灵",13,GOLD);
    transfer.setVisibility(gear.isChecked()?View.VISIBLE:View.GONE);
    gear.setOnCheckedChangeListener((v,on)->transfer.setVisibility(on?View.VISIBLE:View.GONE));
    entry.addView(transfer);entry.setPadding(0,0,dp(4),dp(8));team.addView(entry);
    Runnable update=()->{
     boolean use=selector.getSelectedItemPosition()==POSITION;
     entry.setVisibility(use?View.VISIBLE:View.GONE);
    };
    changed(selector,update);update.run();
   }
  }
  boolean dailyEnabled(Battle b){
   Switch toggle=participants[Battle.dungeon(b.level)].daily;
   return b.supportsDaily()&&toggle!=null&&toggle.isChecked();
  }
  void configureOptions(Battle b){
   options.configure(dailyEnabled(b)?b.mask:0,b.autoTeam(),true);
  }
  RunPlan build(String id,String title){
   if(dailyOnly()){
    int mask=dailyAccountsMask();
    return RunPlan.dailyOnly(id,title,mask,dailyScope(mask));
   }
   int n=count(runs);if(n==0)return null;
   int limit=minutes(cap);if(limit<0)return null;
   Battle p=selection(false);
   boolean[] swap=new boolean[2];int[] tab=new int[2],number=new int[2];
   for(int i=0;i<2;i++)if(p.uses(i)){
    if(presets[i]==null)throw new IllegalArgumentException("缺少所选实例");
    int pos=presets[i].getSelectedItemPosition();
    if(pos==POSITION){
     try{
      int[] value=RunPlan.parsePosition(positions[i].getText().toString());
      tab[i]=value[0];number[i]=value[1];
     }catch(IllegalArgumentException bad){
      positions[i].requestFocus();positions[i].setError(bad.getMessage());return null;
     }
     swap[i]=wear[i].isChecked();
    }
   }
   boolean yard=dailyEnabled(p);
   return new RunPlan(id,title,p,n,yard,yard,true,new String[]{"",""},swap,scope(p),tab,number,limit);
  }
  void save(boolean launch){
   if(!page.dialog.isShowing()||blocked()||!a.visible)return;
   if(!hasOwner()||a.bridge!=service||paired!=hasPair()||a.slots[0].user!=owner||a.slots[1].user!=clone||
      !ownerAlias.equals(a.dashboard.alias(owner))||!cloneAlias.equals(a.dashboard.alias(clone))){
    toast("游戏实例或备注已变化，请重新打开方案");return;
   }
   try{
    // Resolve deferred spinner callbacks before saving or starting.
    refresh();
    boolean quick=name==null;
    String id=original==null||duplicate?"":original.id,title=quick?"刷绘卷":name.getText().toString();
    RunPlan saved=build(id,title);
    if(saved==null)return;
    String issue=invalid(saved);
    if(issue!=null){toast(issue);return;}
    if(!quick){
     if(original!=null&&!unchanged(original)){toast("方案已变化，请重新编辑");return;}
     switch(db.save(saved)){
      case DUPLICATE:name.requestFocus();name.selectAll();name.setError("已有同名方案，请换个名称");return;
      case FULL:toast("最多可保存 "+PlanStore.LIMIT+" 个方案");return;
      case DAMAGED:toast("原方案存在损坏，已保留原记录");return;
      case OK:break;
      default:toast("未能保存方案，请重试");return;
     }
     a.hub.planSaved(saved.id);
    }
    page.close();
    if(!launch)toast("已保存「"+saved.name+"」");
    else if(options.launch(saved,saved.rounds,saved.minutes,quick)){a.hub.started();a.hub.show(Hub.HOME);}
    else toast("未启动，请在首页查看原因");
   }catch(IllegalArgumentException bad){toast(bad.getMessage());}
  }
 }
}
