package dev.y700.duallab;

/** One immutable set of participants per run. No UI or Android dependencies. */
final class Battle {
 static final int LOCAL=0, FRIEND=1, SOLO=2;
 static final String[] LEVEL={"魂十 · 10 层","魂土 · 11 层 · 悲鸣","神罚 · 12 层","虚无 · 13 层"};
 static final String[] SIDES={"本体","分身"};
 final int leader,kind,level,mask;
 final String friend;
 Battle(int lead,int mode,int layer,String name){
  if(lead<0||lead>1||mode<0||mode>2||layer<10||layer>13)throw new IllegalArgumentException("请选择副本和账号");
  leader=lead;kind=mode;level=layer;mask=kind==LOCAL?3:1<<leader;
  friend=kind==FRIEND?name.trim():"";
  if(kind==FRIEND&&friend.isEmpty())throw new IllegalArgumentException("请填好友游戏昵称，供邀请时核对");
 }
 boolean uses(int i){return i>=0&&i<2&&(mask&(1<<i))!=0;}
 boolean available(int open){return (open&mask)==mask;}
 String title(){
  String role=kind==SOLO?"单刷":"带"+(kind==LOCAL?SIDES[1-leader]:"好友「"+friend+"」");
  return LEVEL[level-10]+"  ·  "+SIDES[leader]+role;
 }
 static final class Gate {
  final Battle plan;
  private final long[] seen=new long[2];
  private int settled;
  private long enabled;
  Gate(Battle p){plan=p;}
  void reset(long now){enabled=now;seen[0]=seen[1]=0;settled=0;}
  void observe(int side,long t,boolean atStart,boolean won){
   if(!plan.uses(side)||t<enabled)return;
   seen[side]=atStart?t:0;
   if(won)settled|=1<<side;
  }
  boolean together(long now){
   for(int i=0;i<2;i++)if(plan.uses(i)&&(seen[i]<=0||seen[i]>now||now-seen[i]>1650))return false;
   return true;
  }
  boolean canStart(int side,long now,boolean enabledButton,boolean vacant,int detectedLevel){
   return side==plan.leader&&together(now)&&enabledButton&&!vacant
     &&(plan.kind!=SOLO||detectedLevel==plan.level);
  }
  boolean completed(long now){return settled==plan.mask&&together(now);}
 }
}
