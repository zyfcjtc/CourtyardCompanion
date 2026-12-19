package dev.y700.duallab;
class TouchTargetsTest{
 static void check(boolean p){if(!p)throw new AssertionError();}
 public static void main(String[] args){
  for(int x:new int[]{0,1279,321})for(int y:new int[]{0,719,123})for(int i=0;i<100;i++){
   int[] xy=TouchTargets.inside("LANTERN",x,y,42,68);
   check(Math.abs(x-xy[0])<=4&&Math.abs(y-xy[1])<=4&&xy[0]>=0&&xy[1]>=0&&xy[0]<1280&&xy[1]<720);
  }
  for(String key:new String[]{"UI_CONFIRM","YARD_COMPLETE_TASKS","UNKNOWN","YES_BUTTON","FIRE"}){
   int[] xy=TouchTargets.inside(key,430,231,200,90);
   check(xy[0]==430&&xy[1]==231);
  }
  try{TouchTargets.inside("LANTERN",-1,3,10,10);throw new AssertionError();}catch(IllegalArgumentException expected){}
  TouchTargets.Confirmation c=new TouchTargets.Confirmation();
  check(!c.ready(0,1,120,755,410)&&!c.ready(0,1,120,755,410));
  check(c.ready(450,1,120,756,411));
  c.reset();
  check(!c.ready(900,1,120,756,411)&&!c.ready(1350,2,120,756,411));
  check(!c.ready(1800,2,220,756,411)&&!c.ready(2250,2,220,780,410));
  check(!c.ready(4100,2,220,780,410)&&c.ready(4550,2,220,780,410));
  System.out.println("Navigation bounds and unchanged confirmations passed");
 }
}
