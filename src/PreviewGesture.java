package dev.y700.duallab;

/** A gesture belongs to one display and one set of local SurfaceView bounds. */
final class PreviewGesture {
 private int screen=-1,width,height;
 private java.util.function.BooleanSupplier session;
 int x,y,x1,y1;
 long down;
 static int fitWidth(int w,int h){return Math.min(w,h*16/9);}
 private static int map(float value,int size,int pixels){
  return Math.max(0,Math.min(pixels-1,(int)(value*pixels/size)));
 }
 void begin(int id,int w,int h,float px,float py,long time,java.util.function.BooleanSupplier current){
  cancel();
  if(id<=0||w<=0||h<=0)return;
  screen=id;width=w;height=h;down=time;session=current;
  x=map(px,w,1280);y=map(py,h,720);
 }
 void cancel(){screen=-1;session=null;}
 java.util.function.BooleanSupplier session(){return session;}
 boolean end(int id,int w,int h,float px,float py){
  boolean valid=screen>0&&screen==id&&width==w&&height==h&&session!=null&&session.getAsBoolean();
  cancel();
  if(!valid)return false;
  x1=map(px,w,1280);y1=map(py,h,720);
  return true;
 }
}
