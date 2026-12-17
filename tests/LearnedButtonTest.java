package dev.y700.duallab;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;

public class LearnedButtonTest {
 static final int WIDTH=1280,HEIGHT=720,X=640,Y=596,W=LearnedButton.W,H=LearnedButton.H;
 static final ByteBuffer frame=ByteBuffer.allocateDirect(WIDTH*HEIGHT*4);
 static int checks;
 static void check(boolean ok,String message){
  if(!ok)throw new AssertionError(message);
  checks++;
 }
 static void rejects(Runnable test,String message){
  try{test.run();throw new AssertionError(message);}
  catch(IllegalArgumentException e){checks++;}
 }
 static void pixel(int x,int y,int r,int g,int b){
  int p=4*((HEIGHT-1-y)*WIDTH+x);
  frame.put(p,(byte)r).put(p+1,(byte)g).put(p+2,(byte)b).put(p+3,(byte)255);
 }
 static void background(int seed){
  Random rng=new Random(seed);
  for(int j=0;j<HEIGHT;j++)for(int i=0;i<WIDTH;i++){
   int v=rng.nextInt(160);pixel(i,j,v,v+35,v+17);
  }
 }
 // Four deterministic synthetic glyphs over a low contrast button background.
 static void button(int x,int y,int shift,boolean other){
  Random rng=new Random(9);
  for(int j=0;j<H;j++)for(int i=0;i<W;i++){
   int tile=(i-16)/24,u=(i-16)%24;
   boolean ink=i>=16&&i<112&&j>=8&&j<34&&u<=19&&
    (u%9<3||j%11<3||u==j-5-tile);
   if(other&&tile==3&&i<112&&j>=8&&j<34)ink=!ink;
   int v=(ink?205:66+j/2)+shift+rng.nextInt(7);
   pixel(x-W/2+i,y-H/2+j,v+14,v+4,v-16);
  }
 }
 static boolean at(LearnedButton b,int x,int y){
  return Arrays.equals(b.find(frame.asReadOnlyBuffer()),new int[]{x,y});
 }
 static byte[] checksum(byte[] file){
  CRC32 c=new CRC32();c.update(file,0,file.length-4);
  ByteBuffer.wrap(file).putInt(file.length-4,(int)c.getValue());return file;
 }
 public static void main(String[] args){
  rejects(()->LearnedButton.teach(frame,X,Y),"flat");
  rejects(()->LearnedButton.teach(null,X,Y),"null frame");
  rejects(()->LearnedButton.teach(ByteBuffer.allocate(100),X,Y),"truncated frame");
  for(int j=0;j<H;j++)for(int i=0;i<W;i++){
   int v=i+j;pixel(X-W/2+i,Y-H/2+j,v,v,v);
  }
  rejects(()->LearnedButton.teach(frame,X,Y),"plain gradient");
  for(int j=0;j<H;j++)for(int i=0;i<W;i++){
   int v=(i%4)*60;pixel(X-W/2+i,Y-H/2+j,v,v,v);
  }
  rejects(()->LearnedButton.teach(frame,X,Y),"vertical lines");
  background(1);button(X,Y,0,false);
  rejects(()->LearnedButton.teach(frame,X,244),"upper half");
  rejects(()->LearnedButton.teach(frame,280,Y),"left");
  rejects(()->LearnedButton.teach(frame,X,708),"bottom edge");
  rejects(()->LearnedButton.teach(frame,Integer.MAX_VALUE,Y),"coordinate overflow");
  frame.position(59);
  LearnedButton b=LearnedButton.teach(frame,X,Y);
  check(b.gray.length==W*H&&b.x==X&&b.y==Y,"preview");
  check(frame.position()==59,"absolute reads");
  check(at(b,X,Y),"original");
  check(b.find(null)==null&&b.find(ByteBuffer.allocate(16))==null,"short buffer");
  byte[] bytes=b.encode();
  LearnedButton loaded=LearnedButton.decode(bytes);
  check(Arrays.equals(b.gray,loaded.gray)&&loaded.x==X&&loaded.y==Y,"round trip");
  Arrays.fill(loaded.gray,(byte)0);
  check(Arrays.equals(loaded.encode(),bytes),"preview is independent");
  background(2);
  check(loaded.find(frame)==null,"unrelated frame");
  button(X-25,Y+16,10,false);
  check(at(loaded,X-25,Y+16),"changed background and location");
  background(3);button(X+80,Y-42,0,false);
  check(at(loaded,X+80,Y-42),"search boundary");
  background(4);button(X+97,Y,0,false);
  check(loaded.find(frame)==null,"outside search area");
  background(5);button(X,Y,0,true);
  check(loaded.find(frame)==null,"same panel different text");
  background(6);button(X-68,Y,0,false);button(X+68,Y,2,false);
  check(loaded.find(frame)==null,"ambiguous duplicate");
  background(7);button(X,Y,0,false);button(X,Y+42,0,false);
  check(loaded.find(frame)==null,"stacked duplicate");
  background(8);button(384,699,0,false);
  check(at(LearnedButton.teach(frame,384,699),384,699),"valid edge");
  rejects(()->LearnedButton.decode(null),"null file");
  rejects(()->LearnedButton.decode(Arrays.copyOf(bytes,100)),"short file");
  byte[] corrupt=bytes.clone();corrupt[59]^=1;
  rejects(()->LearnedButton.decode(corrupt),"bad checksum");
  byte[] wrongVersion=bytes.clone();wrongVersion[3]^=1;
  rejects(()->LearnedButton.decode(checksum(wrongVersion)),"bad version");
  byte[] forged=bytes.clone();ByteBuffer.wrap(forged).putInt(4,Integer.MIN_VALUE);
  rejects(()->LearnedButton.decode(checksum(forged)),"invalid location");
  byte[] blank=bytes.clone();Arrays.fill(blank,12,blank.length-4,(byte)0);
  rejects(()->LearnedButton.decode(checksum(blank)),"invalid sample");
  System.out.println(checks+" learned-button checks passed");
 }
}
