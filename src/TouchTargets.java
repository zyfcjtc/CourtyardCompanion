package dev.y700.duallab;
import java.util.*;

/** Compute a target only for the matched control, keeping a margin from neighboring buttons. */
final class TouchTargets {
 private static final Set<String> NAV=new HashSet<>(Arrays.asList(
   "MAIN_SCROLL_CLOSE","LANTERN","SOUL_MAP","OROCHI","BATTLE_LIST",
   "TEN","ELEVEN","TWELVE","THIRTEEN","PREP_ICON","UI_BACK_YELLOW","UI_BACK_RED"));
 // Each owner keeps its own evidence. A different dialog, selected row or
 // location cannot inherit the previous frame's authorization.
 static final class Confirmation {
  private long seen=-1;
  private int kind,row,x,y;
  void reset(){seen=-1;}
  boolean ready(long now,int kind,int row,int x,int y){
   boolean matched=seen>=0&&now>seen&&now-seen<=1650&&kind==this.kind&&row==this.row
     &&Math.abs(x-this.x)<=4&&Math.abs(y-this.y)<=4;
   seen=now;this.kind=kind;this.row=row;this.x=x;this.y=y;
   return matched;
  }
 }
 static int[] inside(String key,int x,int y,int width,int height){
  if(x<0||y<0||x>=1280||y>=720||width<1||height<1)throw new IllegalArgumentException("无效的识图位置");
  if(!NAV.contains(key)||width<24||height<20)return new int[]{x,y};
  int dx=Math.min(Math.min(x,1279-x),Math.min(6,width/10));
  int dy=Math.min(Math.min(y,719-y),Math.min(4,height/10));
  Random rng=java.util.concurrent.ThreadLocalRandom.current();
  return new int[]{x+rng.nextInt(2*dx+1)-dx,y+rng.nextInt(2*dy+1)-dy};
 }
}
