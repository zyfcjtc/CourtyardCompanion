package dev.y700.duallab;

import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/** Local, instance-specific sample of one user-selected button on a 1280x720 GL frame. */
final class LearnedButton {
 public static final int W=128,H=42;
 private static final int WIDTH=1280,HEIGHT=720,DX=80,DY=42,STRIDE=W+2*DX;
 private static final int MAGIC=0x444c4201, LENGTH=12+W*H+4;
 public final int x,y;
 public final byte[] gray; // Display copy. Only the private template is used for matching.
 private final byte[] sample;
 private final int[] dark=new int[112],light=new int[112];
 private int edges;

 private LearnedButton(int x,int y,byte[] pixels){
  checkLocation(x,y);
  this.x=x;this.y=y;sample=pixels;
  // One high-contrast pair per 8x6 tile. Require 2-D texture around the label,
  // so a uniform area, a gradient or a panel edge cannot serve as a button.
  int horizontal=0,vertical=0;
  for(int row=0;row<H;row+=6)for(int col=0;col<W;col+=8){
   int lo=row*W+col,hi=lo;
   for(int j=row;j<row+6;j++)for(int i=col;i<col+8;i++){
    int k=j*W+i,g=sample[k]&255;
    if(g<(sample[lo]&255))lo=k;
    if(g>(sample[hi]&255))hi=k;
    if(i>=16&&i<112&&j>=6&&j<36){
     if(Math.abs(g-(sample[k-1]&255))>=22)horizontal++;
     if(Math.abs(g-(sample[k-W]&255))>=22)vertical++;
    }
   }
   if((sample[hi]&255)-(sample[lo]&255)>=42){
    dark[edges]=lo/W*STRIDE+lo%W;light[edges]=hi/W*STRIDE+hi%W;edges++;
   }
  }
  if(edges<16||horizontal<50||vertical<50)
   throw new IllegalArgumentException("按钮纹理不足，请点在清晰的「进入游戏」文字中心");
  gray=sample.clone();
 }
 private static void checkLocation(int x,int y){
  if(x<WIDTH/4+W/2||x>WIDTH*3/4-W/2||y<HEIGHT/2+H/2||y>HEIGHT-H/2)
   throw new IllegalArgumentException("请点在画面中下方的「进入游戏」按钮中心");
 }
 private static boolean valid(ByteBuffer frame){return frame!=null&&frame.limit()==WIDTH*HEIGHT*4;}
 private static byte[] crop(ByteBuffer frame,int left,int top,int w,int h){
  byte[] pixels=new byte[w*h];
  for(int j=0;j<h;j++){
   int src=((HEIGHT-1-top-j)*WIDTH+left)*4;
   for(int i=0;i<w;i++,src+=4){
    int r=frame.get(src)&255,g=frame.get(src+1)&255,b=frame.get(src+2)&255;
    pixels[j*w+i]=(byte)((77*r+150*g+29*b+128)>>8);
   }
  }
  return pixels;
 }
 static LearnedButton teach(ByteBuffer frame,int x,int y){
  if(!valid(frame))throw new IllegalArgumentException("无效的游戏画面");
  checkLocation(x,y);
  return new LearnedButton(x,y,crop(frame,x-W/2,y-H/2,W,H));
 }
 private boolean plausible(byte[] area,int offset){
  int misses=0;
  for(int i=0;i<edges;i++){
   if((area[offset+light[i]]&255)-(area[offset+dark[i]]&255)<20&&++misses>edges/5)return false;
  }
  return true;
 }
 // Measure both the full patch and four label segments. A different word inside
 // the same decorated frame should not pass merely because the border matches.
 private double confidence(byte[] area,int offset){
  int a=0,b=0,aa=0,bb=0,ab=0;
  int[] error=new int[4];
  for(int j=0;j<H;j++)for(int i=0;i<W;i++){
   int p=sample[j*W+i]&255,q=area[offset+j*STRIDE+i]&255;
   a+=p;b+=q;aa+=p*p;bb+=q*q;ab+=p*q;
   if(j>=6&&j<36&&i>=16&&i<112)error[(i-16)/24]+=Math.abs(p-q);
  }
  int n=W*H;
  for(int e:error)if(e>24*30*26)return 0;
  if(aa+bb-2*ab>n*28*28)return 0;
  double va=(double)n*aa-(double)a*a,vb=(double)n*bb-(double)b*b;
  if(va<=0||vb<=0)return 0;
  return ((double)n*ab-(double)a*b)/Math.sqrt(va*vb);
 }
 /** Call on a worker with a stable frame. Absolute reads never alter the caller's buffer. */
 int[] find(ByteBuffer frame){
  if(!valid(frame))return null;
  int top=Math.max(y-DY,HEIGHT/2+H/2),bottom=Math.min(y+DY,HEIGHT-H/2);
  byte[] area=crop(frame,x-DX-W/2,top-H/2,STRIDE,H+bottom-top);
  int bestX=0,bestY=0,checked=0;
  double best=0;
  for(int cy=top;cy<=bottom;cy++)for(int cx=Math.max(x-DX,WIDTH/4+W/2);cx<=Math.min(x+DX,WIDTH*3/4-W/2);cx++){
   int off=(cy-top)*STRIDE+cx-x+DX;
   if(!plausible(area,off))continue;
   if(++checked>64)return null; // Bound full comparisons on repetitive patterns.
   double match=confidence(area,off);
   if(match<.88)continue;
   if(best>0&&(Math.abs(cx-bestX)>3||Math.abs(cy-bestY)>3))return null;
   if(match>best){best=match;bestX=cx;bestY=cy;}
  }
  return best>=.94?new int[]{bestX,bestY}:null;
 }
 private static int checksum(byte[] data){
  CRC32 crc=new CRC32();crc.update(data,0,LENGTH-4);return (int)crc.getValue();
 }
 byte[] encode(){
  ByteBuffer out=ByteBuffer.allocate(LENGTH);
  out.putInt(MAGIC).putInt(x).putInt(y).put(sample);
  out.putInt(checksum(out.array()));return out.array();
 }
 static LearnedButton decode(byte[] bytes){
  if(bytes==null||bytes.length!=LENGTH)throw new IllegalArgumentException("按钮数据长度错误");
  ByteBuffer in=ByteBuffer.wrap(bytes);
  if(in.getInt()!=MAGIC||in.getInt(LENGTH-4)!=checksum(bytes))throw new IllegalArgumentException("按钮数据版本不符或已损坏");
  int x=in.getInt(),y=in.getInt();
  byte[] pixels=new byte[W*H];in.get(pixels);
  return new LearnedButton(x,y,pixels);
 }
}
