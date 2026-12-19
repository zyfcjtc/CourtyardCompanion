package dev.y700.duallab;

final class PreviewGestureTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  PreviewGesture main=new PreviewGesture(),clone=new PreviewGesture();
  for(int[] area:new int[][]{{1776,1110},{1440,1100},{1080,450},{1904,880},{330,720},{345,153}}){
   int w=PreviewGesture.fitWidth(area[0],area[1]),h=w*9/16;
   check(w<=area[0]&&h<=area[1]&&(w==area[0]||area[1]-h<=1));
   main.begin(8,w,h,w*.5f,h*.5f,1,()->true);clone.begin(9,w,h,w*.25f,h*.75f,2,()->true);
   check(clone.end(9,w,h,w+1,-3)&&clone.x==320&&clone.y==540&&clone.x1==1279&&clone.y1==0);
   check(main.end(8,w,h,-2,h+10)&&main.x==640&&main.y==360&&main.x1==0&&main.y1==719);
   check(!main.end(8,w,h,1,2));
   main.begin(8,w,h,12,34,3,()->true);check(!main.end(8,w+1,h,12,34));
   main.begin(8,w,h,12,34,3,()->true);check(!main.end(9,w,h,12,34));
   main.begin(8,w,h,12,34,3,()->true);main.cancel();check(!main.end(8,w,h,12,34));
  }
  main.begin(8,0,0,1,2,3,()->true);check(!main.end(8,0,0,1,2));
  int[] version={1};
  main.begin(8,1280,720,640,360,4,()->version[0]==1);
  version[0]++;
  check(!main.end(8,1280,720,640,360)&&main.session()==null);
  main.begin(8,1280,720,640,360,5,()->version[0]==2);
  java.util.function.BooleanSupplier pending=main.session();
  check(main.end(8,1280,720,640,360)&&pending.getAsBoolean());
  version[0]++;
  check(!pending.getAsBoolean());
  System.out.println("Preview fit, independent input, bounds, rotation and stale gesture cancellation passed");
 }
}
