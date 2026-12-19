package dev.y700.duallab;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Resolution-independent artwork for the dashboard. No game assets are used. */
final class HubArt extends View {
 static final int LANDSCAPE=9,SCREENS=4,ENTER=5;
 static final int BACK=10,PLAY=11,RATE=12,TOUCH=15,HIDE=16,END=17;
 final int symbol;
 int color;
 final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
 final Path line=new Path();
 HubArt(Context ctx,int id,int tint){super(ctx);symbol=id;color=tint;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
 void fill(int c){brush.setStyle(Paint.Style.FILL);brush.setColor(c);}
 void stroke(int c,float n){brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(n);brush.setColor(c);brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeJoin(Paint.Join.ROUND);}
 void path(Canvas c,boolean closed,float...xy){
  line.reset();line.moveTo(xy[0],xy[1]);
  for(int n=2;n<xy.length;n+=2)line.lineTo(xy[n],xy[n+1]);
  if(closed)line.close();c.drawPath(line,brush);
 }
 void gate(Canvas c,int ink,int shade){
  fill(ink);
  path(c,true,-39,-2,-31,0,31,0,39,-2,33,2,-33,2);
  path(c,true,-32,2,32,2,26,5,-26,5);
  c.drawRect(-30,11,30,14,brush);
  c.drawRect(-2,5,2,12,brush);
  for(int sign:new int[]{-1,1}){
   c.save();c.scale(sign,1);path(c,true,18,4,22,4,25,48,20,48);c.drawRect(19,44,26,48,brush);
   fill(shade);path(c,true,18,5,19,5,21,43,20,43);fill(ink);c.restore();
  }
  stroke(ink,.85f);line.reset();line.moveTo(-19,16);line.quadTo(0,26,19,16);c.drawPath(line,brush);
  for(int x=-12;x<13;x+=8)c.drawLine(x,21-x*x*.013f,x,24-x*x*.013f,brush);
 }
 void sky(Canvas c){
  float w=getWidth(),h=getHeight();
  float z=Math.min(h/162f,w/310f);
  c.translate(w-122*z,h*.50f);c.scale(z,z);
  brush.setShader(new RadialGradient(3,-12,118,0x62a4f8ef,0x0037cbb1,Shader.TileMode.CLAMP));
  brush.setStyle(Paint.Style.FILL);c.drawCircle(3,-12,118,brush);brush.setShader(null);
  fill(0x24e7fff4);c.drawCircle(3,-12,60,brush);
  fill(0x38d8fffa);c.drawCircle(3,-12,53,brush);
  fill(0xfff8e9ca);c.drawCircle(3,-12,47,brush);
  fill(0x5deca879);c.drawCircle(16,-27,5,brush);c.drawCircle(23,-36,2,brush);
  fill(0xb7437784);path(c,true,-166,60,-100,26,-76,31,-47,13,-34,18,-22,14,-4,26,35,6,43,9,80,-17,87,-9,140,-26,140,91,-166,91);
  fill(0xff306072);path(c,true,-240,75,-148,44,-121,48,-89,27,-49,41,-31,31,4,44,44,31,74,11,88,15,135,-4,135,90,-240,90);
  fill(0xff1b3a4c);path(c,true,-301,97,-201,64,-149,69,-81,52,-49,55,-19,48,20,48,61,59,85,53,101,33,152,8,152,110,-301,110);
  c.save();c.translate(2,-9);c.scale(1.24f,1.24f);gate(c,0xff193246,0xffc37662);c.restore();
  fill(0xff183545);path(c,true,-88,79,-39,51,38,51,88,80);
  stroke(0xff739599,1);for(int i=0;i<6;i++)c.drawLine(-17-i*2,53+i*4,21+i*2,53+i*4,brush);
  stroke(0xffbeddd9,1);for(int[] bird:new int[][]{{-75,-29},{-90,-22},{72,-41},{62,-47}}){
   int x=bird[0],y=bird[1];path(c,false,x-4,y-1,x,y+1,x+4,y-2);
  }
  fill(0xfff6c698);for(int i=0;i<32;i++){
   int x=(i*83%281)-162,y=(i*37%127)-63;
   if(x*x+y*y>3300)c.drawCircle(x,y,i%4==0?1.4f:.7f,brush);
  }
 }
 protected void onDraw(Canvas c){
  if(symbol==LANDSCAPE){sky(c);return;}
  c.scale(getWidth()/24f,getHeight()/24f);stroke(color,1.8f);
  switch(symbol){
   case 0:path(c,true,3,10,12,3,21,10,21,20,15,20,15,14,9,14,9,20,3,20);break;
   case 1:c.drawRoundRect(3,4,21,21,3,3,brush);path(c,false,6,10,8,12,11,8);c.drawLine(14,10,18,10,brush);c.drawLine(7,16,17,16,brush);break;
   case 2:c.drawRoundRect(4,3,20,21,3,3,brush);c.drawLine(8,8,16,8,brush);c.drawLine(8,12,16,12,brush);c.drawLine(8,16,12,16,brush);break;
   case 3:for(int i=0;i<3;i++){float cy=5+i*7,cx=i==1?15:9;c.drawLine(3,cy,cx-2.5f,cy,brush);c.drawLine(cx+2.5f,cy,21,cy,brush);c.drawCircle(cx,cy,2.5f,brush);}break;
   case SCREENS:c.drawRoundRect(2,4,22,18,3,3,brush);c.drawLine(12,4,12,18,brush);c.drawLine(8,21,16,21,brush);break;
   case ENTER:c.drawArc(3,3,21,21,-110,220,false,brush);c.drawLine(2,12,16,12,brush);path(c,false,11,7,16,12,11,17);break;
   case BACK:path(c,false,14.5f,5,7.5f,12,14.5f,19);break;
   case PLAY:fill(color);path(c,true,6,3,21,12,6,21);break;
   case RATE:c.drawArc(2,4,22,24,150,240,false,brush);c.drawLine(12,14,16,9,brush);fill(color);c.drawCircle(12,14,2,brush);break;
   case TOUCH:c.drawCircle(12,12,8,brush);fill(color);c.drawCircle(12,12,2.8f,brush);break;
   case HIDE:c.drawLine(12,3,12,15,brush);path(c,false,6,10,12,16,18,10);c.drawLine(4,21,20,21,brush);break;
   case END:c.drawCircle(12,12,9,brush);fill(color);c.drawRoundRect(8,8,16,16,1,1,brush);break;
  }
 }
}
