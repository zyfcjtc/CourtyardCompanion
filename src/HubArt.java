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
 private void gate(Canvas c){
  int beam=0xffa73f38,ink=0xff281f31;
  for(int side=-1;side<=1;side+=2){
   c.save();c.scale(side,1);
   fill(beam);path(c,true,17,4,23,4,26,49,20,49);
   fill(0xffe7825d);path(c,true,17,4,18,4,21,48,20,48);
   fill(ink);c.drawRect(19,43,27,49,brush);
   c.restore();
  }
  fill(ink);
  line.rewind();line.moveTo(-44,-5);line.quadTo(0,1,44,-5);
  line.lineTo(38,1);line.quadTo(0,5,-38,1);line.close();c.drawPath(line,brush);
  fill(beam);path(c,true,-37,1,0,3,37,1,32,6,-32,6);
  c.drawRect(-31,13,31,17,brush);
  fill(ink);c.drawRect(-4,5,4,15,brush);
  fill(0xffecc987);c.drawRect(-1,7,1,12,brush);
  stroke(ink,1.1f);line.rewind();line.moveTo(-19,18);line.quadTo(0,28,19,18);c.drawPath(line,brush);
  stroke(0xfffae7be,1.6f);
  for(int x=-12;x<=12;x+=8){
   float y=23-x*x*.014f;
   path(c,false,x,y,x+1,y+2,x-1,y+3,x,y+5);
  }
 }
 private void blossom(Canvas c,float x,float y,float size){
  c.save();c.translate(x,y);c.scale(size,size);
  fill(0xffefa99d);
  for(int i=0;i<5;i++){
   c.drawOval(-1.45f,-4,1.45f,0,brush);c.rotate(72);
  }
  fill(0xffffe3a5);c.drawCircle(0,0,1.1f,brush);c.restore();
 }
 private void sky(Canvas c){
  // Anchor the illustration to the lower right, leaving room for the status on narrow windows.
  float w=getWidth(),h=getHeight(),z=Math.min(h/162f,w/465f);
  if(z<=0)return;
  c.save();c.translate(w-80*z,h-80*z);c.scale(z,z);
  fill(Color.WHITE);
  brush.setShader(new RadialGradient(-9,-19,90,0x80ffca8c,0x00ffca8c,Shader.TileMode.CLAMP));
  c.drawCircle(-9,-19,90,brush);brush.setShader(null);
  stroke(0x65f8d298,1);c.drawCircle(-9,-19,48,brush);
  fill(0xffffeac4);c.drawCircle(-9,-19,42,brush);
  fill(0x3fdb9068);c.drawCircle(-27,-36,6,brush);c.drawCircle(-35,-28,2.5f,brush);
  // Spread the foothills in wide windows, keeping the moon and gate proportional.
  float reach=Math.max(0,w*.4f/z-202);
  c.save();c.translate(-reach*.45f,0);
  stroke(0xffead6b1,1.5f);path(c,false,-85,-40,-80,-38,-75,-42);path(c,false,-73,-48,-69,-46,-66,-49);
  c.restore();
  fill(0x75fff3d8);c.drawRoundRect(-89-reach*.25f,-16,-28,-14,1,1,brush);c.drawRoundRect(-78-reach*.35f,-11,-57-reach*.25f,-9,1,1,brush);
  fill(0xff78809a);path(c,true,-120-reach,81,-91-reach*.67f,43,-76-reach*.54f,48,
    -66-reach*.35f,19,-57-reach*.33f,24,-43,10,-21,24,10,18,38,-5,56,7,85,-3,85,81);
  fill(0xff495975);path(c,true,-128-reach*.87f,83,-86-reach*.5f,35,-75-reach*.46f,39,
    -60-reach*.27f,27,-15,42,22,27,26,31,62,8,86,13,86,83);
  fill(0xff253650);path(c,true,-126-reach,83,-88-reach*.58f,53,-57-reach*.35f,57,
    -39,47,2,50,25,41,33,43,62,23,87,18,87,88);
  c.save();c.translate(-7,-7);c.scale(1.08f,1.08f);gate(c);c.restore();
  fill(0xff182338);path(c,true,-102,82,-44,46,30,46,65,37,82,29,82,82);
  stroke(0xffad916f,1.3f);
  for(int i=0;i<6;i++)c.drawLine(-23-i*3,48+i*6,9+i*3,48+i*6,brush);
  // A plum branch frames the moon without crossing the text.
  fill(0xff192338);path(c,true,86,-28,58,-51,44,-56,25,-53,14,-57,38,-61,48,-63,34,-73,53,-66,68,-56,86,-52);
  stroke(0xff192338,2);path(c,false,60,-49,53,-31,39,-27);path(c,false,41,-59,16,-69,1,-67);
  blossom(c,14,-68,.9f);blossom(c,24,-55,1.35f);blossom(c,33,-59,.85f);
  blossom(c,55,-43,1.6f);blossom(c,48,-30,1.25f);blossom(c,69,-54,1.2f);
  fill(0xfff4b2a4);path(c,true,31,-38,38,-37,34,-35);path(c,true,46,-12,51,-16,50,-13);
  c.restore();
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
