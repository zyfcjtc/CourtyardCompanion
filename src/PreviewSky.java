package dev.y700.duallab;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Static artwork behind the launch controls. Only the terrain stretches with the card. */
final class PreviewSky extends View {
 private final boolean dusk;
 private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path line=new Path();
 private final Shader sky,glow;
 private static final int SHORE=0xff101a2b;

 PreviewSky(Context context,boolean clone){
  super(context);dusk=clone;
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  sky=new LinearGradient(0,0,0,180,
   dusk?new int[]{0xff111b2d,0xff374462,0xffb58555,0xff454559,0xff162439}
       :new int[]{0xff182137,0xff4a4863,0xffb7665d,0xff4c3c52,0xff1a253b},
   new float[]{0,.52f,.76f,.77f,1},Shader.TileMode.CLAMP);
  glow=new RadialGradient(0,0,65,dusk?0x52ffd68f:0x5bffaa95,0x00ffccae,Shader.TileMode.CLAMP);
 }

 private void shape(Canvas c,int color,float... xy){
  line.rewind();line.moveTo(xy[0],xy[1]);
  for(int i=2;i<xy.length;i+=2)line.lineTo(xy[i],xy[i+1]);
  line.close();ink.setColor(color);c.drawPath(line,ink);
 }
 // Use the same moon shapes in the idle illustration and the persistent account header.
 private static void phase(Canvas c,Paint ink,Path line,boolean crescent){
  if(!crescent){c.drawCircle(0,0,14,ink);return;}
  line.rewind();line.arcTo(-14,-14,14,14,20,230,true);
  line.cubicTo(-10,1,2,11,13.2f,4.8f);line.close();c.drawPath(line,ink);
 }
 static View emblem(Context context,boolean crescent,int color){
  return new View(context){
   private final Paint mark=new Paint(Paint.ANTI_ALIAS_FLAG);
   private final Path outline=new Path();
   @Override protected void onDraw(Canvas c){
    float z=Math.min(getWidth(),getHeight())/32f;
    c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(z,z);
    mark.setColor(color);phase(c,mark,outline,crescent);
    if(crescent)c.drawCircle(6,-6,2.4f,mark);
    c.restore();
   }
  };
 }
 private void moon(Canvas c){
  ink.setShader(glow);c.drawCircle(0,0,65,ink);ink.setShader(null);
  if(!dusk){
   ink.setColor(0x1fffdbca);c.drawCircle(0,0,27,ink);c.drawCircle(0,0,23,ink);
   c.scale(20f/14,20f/14);
  }
  ink.setColor(dusk?0xffffdda2:0xffffe3ce);phase(c,ink,line,dusk);
 }
 private void gate(Canvas c){
  shape(c,SHORE,-24,-2,-17,0,17,0,24,-2,20,3,-20,3);
  c.drawRect(-18,7,18,9,ink);c.drawRect(-1,3,1,7,ink);
  for(int side=-1;side<=1;side+=2){
   c.save();c.scale(side,1);
   shape(c,SHORE,10,3,13,3,15,31,11,31);
   shape(c,0xffdc775e,10,9,10.8f,9,11.8f,29,11,29);
   c.restore();
  }
  ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(.6f);ink.setColor(SHORE);
  line.rewind();line.moveTo(-11,10);line.quadTo(0,17,11,10);c.drawPath(line,ink);
  ink.setStyle(Paint.Style.FILL);
 }
 @Override protected void onDraw(Canvas c){
  float sx=getWidth()/320f,sy=getHeight()/180f,unit=Math.min(sx,sy);
  if(unit<=0)return;
  c.save();c.scale(sx,sy);
  ink.setShader(sky);c.drawRect(0,0,320,180,ink);ink.setShader(null);
  int x=dusk?61:253;
  ink.setColor(dusk?0xafffd9a1:0x9fffe9d1);
  for(int i=0;i<38;i++){
   int px=(i*97+13)%317,py=(i*i*7+27)%94;
   if(py<57||Math.abs(px-x)>30&&Math.abs(px-160)>70){
    float radius=(i%6==0?.75f:.38f)*unit;
    c.drawOval(px-radius/sx,py-radius/sy,px+radius/sx,py+radius/sy,ink);
   }
  }
  c.save();c.translate(x,dusk?74:86);c.scale(unit/sx,unit/sy);moon(c);c.restore();
  c.save();
  if(dusk){c.translate(320,0);c.scale(-1,1);}
  shape(c,dusk?0xff616580:0xff795568,0,91,29,106,48,99,101,123,138,118,168,125,211,102,229,110,252,108,281,94,320,105,320,138,0,138);
  shape(c,dusk?0xff30405a:0xff3b405d,0,101,34,114,65,111,97,125,152,133,205,118,237,124,271,110,282,113,320,91,320,138,0,138);
  c.restore();
  ink.setColor(dusk?0x9fffd491:0x8effc2a9);
  for(int i=0;i<15;i++){
   float left=x-15+(i*13%19),y=140+i*1.9f;
   c.drawRoundRect(left,y,left+6+i*7%16,y+.65f,1,1,ink);
  }
  if(dusk){
   shape(c,SHORE,0,133,31,139,45,149,0,151);
   shape(c,SHORE,320,102,293,121,275,124,248,146,209,151,180,163,320,165);
   ink.setColor(0xffefbb7a);
   for(int i=0;i<7;i++)c.drawCircle(224+i*11,149-i*4+i%2*2,.9f,ink);
  }else{
   shape(c,SHORE,0,116,37,130,61,131,105,144,0,145);
   shape(c,SHORE,320,131,295,144,269,143,257,140,232,143,223,149,195,156,320,159);
   c.save();c.translate(x,144);c.scale(unit/sx,unit/sy);c.translate(0,-30);gate(c);c.restore();
  }
  c.restore();
 }
}
