package dev.y700.duallab;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import static dev.y700.duallab.Hub.*;

/** Keep each display attached to its own card, even when the window rotates. */
final class PreviewPanel extends LinearLayout {
 private final Main a;
 private final PlanManager ui;
 private final LinearLayout pair;
 final LinearLayout extras;
 private final Control rate,current,test,end;
 final TextView status;
 private RunSteps.Notice messageType=RunSteps.Notice.IDLE;
 private final LinearLayout actions;
 private int lastWidth=-1,lastHeight=-1;

 PreviewPanel(Main owner){
  super(owner);a=owner;ui=a.plans;
  setOrientation(VERTICAL);setBackgroundColor(BG);
  setOnApplyWindowInsetsListener((v,w)->{
   Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   v.setPadding(i.left,i.top,i.right,i.bottom);return w;
  });

  LinearLayout head=ui.row(false);addView(head,band(10,0));
  Control home=new Control("返回首页",HubArt.BACK,SURFACE,WHITE,()->a.hub.show(Hub.HOME));
  home.iconOnly(true);head.addView(home,dp(48),dp(48));
  head.addView(new Space(a),new LayoutParams(0,0,1));
  rate=new Control("上限 "+a.limit+" FPS",HubArt.RATE,SURFACE,GOLD,this::nextRate);
  head.addView(rate,-2,dp(48));

  status=ui.tx("等待 Shizuku…",14,MUTED);
  status.setMaxLines(2);status.setEllipsize(TextUtils.TruncateAt.END);
  addView(status,band(6,8));

  pair=ui.row(false);extras=ui.row(false);
  addView(pair,new LayoutParams(-1,0,1));addView(extras,new LayoutParams(-1,0,1));
  extras.setVisibility(GONE);
  for(Main.Slot s:a.slots){
   s.panel=new Card(s);
   if(s.i>0)s.panel.setVisibility(GONE);
   (s.i<2?pair:extras).addView(s.panel,cell(false));
  }
  actions=ui.row(false);addView(actions,band(10,12));
  current=new Control("停止任务",1,MINT,INK,a::controlCurrent);
  test=new Control("触控测试",HubArt.TOUCH,EDGE,WHITE,()->a.start(-1));
  end=new Control("全部结束",HubArt.END,0xff482931,ROSE,a::requestEnd);
  Control hide=new Control("转入后台",HubArt.HIDE,EDGE,WHITE,()->a.moveTaskToBack(true));
  for(Control c:new Control[]{current,test,hide,end}){
   LayoutParams lp=new LayoutParams(0,dp(52),1);
   if(c==current||c==test)lp.setMarginEnd(dp(8));
   if(c==end)lp.setMarginStart(dp(16));
   actions.addView(c,lp);
  }
  current.setVisibility(GONE);
 }
 private int dp(int n){return ui.dp(n);}
 private LayoutParams band(int top,int bottom){
  LayoutParams p=new LayoutParams(-1,-2);p.setMargins(dp(16),dp(top),dp(16),dp(bottom));return p;
 }
 private LayoutParams cell(boolean stacked){
  LayoutParams p=stacked?new LayoutParams(-1,0,1):new LayoutParams(0,-1,1);
  int g=dp(6);p.setMargins(g,g,g,g);return p;
 }
 private TextView line(String text,int size,int color){
  TextView t=ui.tx(text,size,color);
  t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);return t;
 }
 private void nextRate(){
  a.limit=a.limit==30?60:a.limit==60?15:30;
  rate.setText("上限 "+a.limit+" FPS");
 }
 @Override protected void onMeasure(int widthSpec,int heightSpec){
  int w=MeasureSpec.getSize(widthSpec),h=MeasureSpec.getSize(heightSpec);
  int available=w-getPaddingLeft()-getPaddingRight();
  if(available!=lastWidth||h!=lastHeight){
   lastWidth=available;lastHeight=h;
   // Use the whole window, not the space left over after the two toolbars.
   boolean stacked=h>w;
   if(stacked!=(pair.getOrientation()==VERTICAL)){
    pair.setOrientation(stacked?VERTICAL:HORIZONTAL);
    ((LayoutParams)pair.getLayoutParams()).weight=stacked?2:1;
    for(int i=0;i<2;i++){
     a.slots[i].gesture.cancel();
     a.slots[i].panel.setLayoutParams(cell(stacked));
    }
   }
   int inset=dp(10);pair.setPadding(inset,0,inset,0);extras.setPadding(inset,0,inset,0);
   rate.icon.setVisibility(available<dp(340)?GONE:VISIBLE);
   for(int i=0;i<actions.getChildCount();i++){
    Control c=(Control)actions.getChildAt(i);
    c.icon.setVisibility(available<dp(490)?GONE:VISIBLE);
    c.setPadding(dp(3),0,dp(3),0);
   }
  }
  super.onMeasure(widthSpec,heightSpec);
 }
 void message(String text,RunSteps.Notice type){
  // Untyped messages can be startup errors. Never inherit an earlier success.
  messageType=type;set(status,text);
 }
 void updateControls(){
  int mask=ui.taskMask();
  boolean paired=mask==3;
  a.slots[1].panel.setVisibility(paired?VISIBLE:GONE);
  String endLabel=paired?"全部结束":"结束预览";
  if(!endLabel.contentEquals(end.caption.getText()))end.setText(endLabel);
  Hub.Controls mode=a.hub.controls();
  if(mode==Hub.Controls.IDLE&&mask!=0&&!a.panelRun.running()){
   android.os.IBinder service=a.bridge;
   String hint=RunSteps.Notice.idlePreview(messageType,mask,RunHistory.writeFailed());
   if(hint!=null&&service!=null&&service.isBinderAlive())set(status,hint);
  }
  boolean running=mode==Hub.Controls.RUNNING||mode==Hub.Controls.MANUAL;
  current.setVisibility(running?VISIBLE:GONE);
  if(running){
   String label=a.auto.busy()?"停止登录":a.login.busy()?"取消入口操作":mode.label;
   if(!label.contentEquals(current.caption.getText()))current.setText(label);
  }
  test.setVisibility(mode==Hub.Controls.IDLE?VISIBLE:GONE);
  test.setEnabled(mask!=0&&!ui.blocked());
  end.setEnabled((a.active||a.opening)&&!a.closing&&!a.retiring);
 }

 final class Control extends LinearLayout {
  final HubArt icon;
  final TextView caption;
  Control(String label,int symbol,int bg,int color,Runnable click){
   super(PreviewPanel.this.a);
   setOrientation(HORIZONTAL);setGravity(Gravity.CENTER);setMinimumWidth(dp(48));
   setBackground(new RippleDrawable(ColorStateList.valueOf(0x35ffffff),ui.shape(bg,15),null));
   icon=new HubArt(a,symbol,color);addView(icon,dp(21),dp(21));
   caption=line("",15,color);caption.setTypeface(Typeface.DEFAULT_BOLD);
   caption.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,TypedValue.COMPLEX_UNIT_SP);
   caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
   addView(caption,-2,-2);setText(label);iconOnly(false);
   setFocusable(true);setOnClickListener(v->click.run());
  }
  void iconOnly(boolean only){
   caption.setVisibility(only?GONE:VISIBLE);
   int inset=dp(only?0:14);setPadding(inset,0,inset,0);
   setTooltipText(only?getContentDescription():null);
  }
  void setText(String text){caption.setText(text);setContentDescription(text);}
  @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
  @Override public void setEnabled(boolean enabled){
   super.setEnabled(enabled);setAlpha(enabled?1f:.55f);
  }
  @Override protected void onMeasure(int w,int h){
   caption.setPadding(icon.getVisibility()==VISIBLE?dp(7):0,0,0,0);
   super.onMeasure(w,h);
  }
 }

 final class Card extends LinearLayout {
  final Main.Slot slot;
  private final TextView name,stats;
  private final FrameLayout idle;
  private final Control launch;
  Card(Main.Slot s){
   super(PreviewPanel.this.a);slot=s;
   setOrientation(VERTICAL);
   int accent=s.i==0?MINT:GOLD;
   GradientDrawable bg=ui.shape(SURFACE,18);bg.setStroke(dp(1),EDGE);
   setBackground(bg);setClipToOutline(true);
   LinearLayout head=ui.row(false);head.setPadding(dp(16),0,dp(16),0);addView(head,-1,dp(44));
   boolean clone=s.i==1;
   head.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
     new int[]{clone?0xff3b3430:0xff442d38,SURFACE}));
   head.addView(PreviewSky.emblem(a,clone,accent),dp(18),dp(18));ui.space(head,9);
   name=line("",16,WHITE);name.setTypeface(Typeface.DEFAULT_BOLD);
   head.addView(name,new LayoutParams(0,-2,1));
   stats=line("",13,MUTED);head.addView(stats,-2,-2);
   FrameLayout box=new FrameLayout(a){
    @Override protected void onMeasure(int w,int h){
     // Use exact layout bounds for touch delivery. The buffer stays at 1280 x 720.
     int width=PreviewGesture.fitWidth(MeasureSpec.getSize(w),MeasureSpec.getSize(h));
     FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)s.view.getLayoutParams();
     p.width=width;p.height=width*9/16;
     super.onMeasure(w,h);
    }
   };
   box.setBackgroundColor(0xff0c1320);
   addView(box,new LayoutParams(-1,0,1));
   if(s.i<2){
    idle=new FrameLayout(a);box.addView(idle,-1,-1);
    idle.addView(new PreviewSky(a,s.i==1),-1,-1);
    launch=new Control(s.i==0?"启动本体":"启动分身",HubArt.PLAY,accent,INK,()->a.start(s.i));
    launch.setPadding(dp(23),0,dp(23),0);
    idle.addView(launch,new FrameLayout.LayoutParams(-2,dp(50),Gravity.CENTER));
   }else{idle=null;launch=null;}
   s.view=new SurfaceView(a);
   s.view.getHolder().setFixedSize(1280,720);s.view.getHolder().addCallback(s);
   s.view.setOnTouchListener((v,e)->s.touch(e));s.view.setVisibility(INVISIBLE);
   box.addView(s.view,new FrameLayout.LayoutParams(0,0,Gravity.CENTER));
  }
  void showScreen(boolean show){
   if(idle!=null)idle.setVisibility(show?GONE:VISIBLE);
   slot.view.setVisibility(show?VISIBLE:INVISIBLE);
  }
  void update(){
   if(launch!=null)launch.setEnabled(!ui.blocked()&&(slot.i==0?ui.hasOwner():ui.hasPair())&&slot.id<0);
   boolean testing=a.active&&a.testing;
   String nickname=a.active&&!testing&&slot.id>0&&slot.i<2?a.names.label(slot.i):null;
   String label=Instances.previewLabel(slot.i,nickname);
   String detail=slot.id<0?(slot.view.getVisibility()==VISIBLE?"启动中":"待机"):
      (testing?"触控测试":"屏幕 "+slot.id)+"   ·   "+slot.rate();
   if(!label.contentEquals(name.getText()))name.setText(label);
   if(!detail.contentEquals(stats.getText()))stats.setText(detail);
  }
 }
}
