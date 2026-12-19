package dev.y700.duallab;

import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import static dev.y700.duallab.Preparation.*;

/** One paused preparation revision. UI callbacks may submit choices, never touch the game. */
final class PrepDialogs {
 private final Preparation p;
 private final Tasks t;
 private final Main a;
 private final Battle plan;
 private final int version;
 PrepDialogs(Preparation source,int version){
  p=source;t=p.t;a=p.a;plan=p.plan;this.version=version;
 }
 private boolean valid(){return t.liveDialog(p,version)&&!a.isFinishing();}
 private void submit(Runnable action){t.submitPrep(p,version,action);}
 private void run(int action,int slot){submit(()->p.run(action,slot));}
 void menu(){
  if(!valid())return;
  ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> acts=new ArrayList<>();
  names.add("打开副本并选层  ·  前往队伍预设");acts.add(()->run(NAV,plan.leader));
  for(int i=0;i<2;i++)if(plan.uses(i)){
   int j=i;
   names.add(a.dashboard.name(i)+(plan.kind==Battle.SOLO?"":i==plan.leader?"队长":"队员")+"  ·  选择阵容与御魂"+p.bound[i]+p.rows[i]);
   acts.add(()->run(READ,j));
  }
  if(!p.solo()){
   names.add("队长创建队伍");acts.add(()->run(BUILD,plan.leader));
   names.add("从游戏邀请列表选人  ·  "+(plan.kind==Battle.LOCAL?Battle.SIDES[1-plan.leader]:plan.friend));
   acts.add(()->run(FRIENDS,plan.leader));
  }
  names.add("已准备好，核对后开战  ·  "+t.total+" 轮");acts.add(this::review);
  names.add("结束任务");acts.add(()->t.cancel("已结束备战，未开始战斗"));
  new AlertDialog.Builder(a).setTitle(plan.title()).setItems(names.toArray(new String[0]),(d,i)->{if(valid())acts.get(i).run();})
    .setNegativeButton("回到游戏操作",null).show();
 }
 void review(){
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(36,14,36,14);
  ArrayList<CheckBox> checks=new ArrayList<>();
  for(int i=0;i<2;i++)if(plan.uses(i)){
   CheckBox c=new CheckBox(a);
   c.setText(a.dashboard.name(i)+p.bound[i]+p.rows[i]+(p.squads[i]==null?" · 已手动装好御魂和阵容":" · 确认装备，使用已选预设"));box.addView(c);checks.add(c);
  }
  CheckBox c=new CheckBox(a);c.setText(plan.kind==Battle.SOLO?"已选对副本层数，停在单人挑战页":"已核对副本、层数、队长和同房队友，同意续邀原队友");
  box.addView(c);checks.add(c);
  box.addView(a.txt("挑战 "+t.total+" 轮。"+(plan.kind==Battle.SOLO?"仅操作所选账号。":"请核对身份。选择预设后将解锁组队阵容并按预设出战。"),14,0xffffcc88));
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle(plan.title()).setView(box).setNegativeButton("返回",null)
   .setPositiveButton("确认开战",(d,i)->{submit(t::arm);}).create();
  dlg.show();Button ok=dlg.getButton(-1);ok.setEnabled(false);
  for(CheckBox check:checks)check.setOnCheckedChangeListener((b,on)->{for(CheckBox f:checks)if(!f.isChecked()){ok.setEnabled(false);return;}ok.setEnabled(true);});
 }
 void cards(int i,ArrayList<Bitmap> pics,ArrayList<Integer> positions,int group){
  if(!valid())return;
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(36,12,36,12);
  ScrollView sc=new ScrollView(a);sc.addView(box);
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle(a.dashboard.name(i)+"  ·  "+plan.title()).setView(sc)
   .setNegativeButton("返回游戏换分组或滚动",null).create();
  box.addView(a.txt("当前可见队伍 · 点击卡片核对。按编号自动选择请在「任务」页设置方案。",13,0xffb6d9f4));
  for(int k=0;k<pics.size();k++){
   int j=k;
   ImageView card=new ImageView(a);card.setImageBitmap(pics.get(k));card.setScaleType(ImageView.ScaleType.FIT_CENTER);
   card.setContentDescription("队伍卡片 "+(k+1));
   box.addView(card,new LinearLayout.LayoutParams(-1,a.getResources().getDisplayMetrics().heightPixels/6));
   card.setOnClickListener(x->{
    if(!valid())return;
    dlg.dismiss();choose(i,pics.get(j),positions.get(j),group,j+1);
   });
  }
  dlg.show();
 }
 void choose(int i,Bitmap pic,int y,int group,int number){
  LinearLayout body=new LinearLayout(a);body.setOrientation(1);body.setPadding(40,10,40,10);
  ImageView thumb=new ImageView(a);thumb.setImageBitmap(pic);thumb.setAdjustViewBounds(true);
  body.addView(thumb,new LinearLayout.LayoutParams(-1,a.getResources().getDisplayMetrics().heightPixels/6));
  body.addView(a.txt("请核对队伍。换装会确认游戏弹窗，可能转移御魂或契灵。",14,0xffffcd85));
  new AlertDialog.Builder(a).setTitle(a.dashboard.name(i)+" · 核对阵容").setView(body)
   .setPositiveButton("选队并换装",(q,n)->pick(i,pic,y,group,number,true))
   .setNeutralButton("只选队",(q,n)->pick(i,pic,y,group,number,false)).setNegativeButton("取消",null).show();
 }
 void pick(int i,Bitmap pic,int y,int group,int number,boolean swap){
  if(!valid())return;
  submit(()->p.select(i,pic,y,group,number,swap));
 }
 void friends(Bitmap list){
  if(!valid())return;
  ImageView image=new ImageView(a);image.setImageBitmap(list);image.setAdjustViewBounds(true);
  image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("点选好友昵称 · "+(plan.kind==Battle.LOCAL?Battle.SIDES[1-plan.leader]:plan.friend))
    .setView(image).setNegativeButton("返回游戏翻页",null).create();
  image.setOnTouchListener((view,e)->{
   if(e.getAction()!=MotionEvent.ACTION_UP||!valid())return true;
   Matrix inv=new Matrix();if(!image.getImageMatrix().invert(inv))return true;
   float[] pos={e.getX(),e.getY()};inv.mapPoints(pos);
   int x=(int)pos[0]+330,y=(int)pos[1]+160;
   // The 122x34 name crop starts 61 px left of the tap and must stay inside the
   // 623-px list snapshot (x 330-953), so the right column accepts x<893.
   if(y<186||y>515||!((x>=434&&x<620)||(x>=729&&x<893)))return true;
   int cx=x-61,cy=y-17;
   Bitmap crop=Bitmap.createBitmap(list,cx-330,cy-160,122,34);
   dlg.dismiss();submit(()->p.mark(crop,cx,cy));return true;
  });dlg.show();
 }
}
