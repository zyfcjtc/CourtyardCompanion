package dev.y700.duallab;

import ai.onnxruntime.*;
import java.nio.*;
import java.util.*;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/** Recognition only. All calls are serialized on the existing vision worker. */
final class NameReader implements AutoCloseable {
 private static final int HEIGHT=48, WIDTH=320, PLANE=HEIGHT*WIDTH;
 private final OrtEnvironment env;
 private final OrtSession session;
 private final String[] characters;
 private final String input;
 private final FloatBuffer data=ByteBuffer.allocateDirect(3*PLANE*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
 private final byte[] pixels=new byte[3*PLANE];
 private final Mat scaled=new Mat();
 // Rooms and invite rows stay static for many samples. Inference is deterministic, so an
 // exact byte match of the model input may reuse the earlier answer (including null).
 private static final int REMEMBERED=8;
 private final byte[][] seen=new byte[REMEMBERED][];
 private final String[] answers=new String[REMEMBERED];
 private int nextSeen;
 private final java.util.function.LongConsumer latency;
 int inferences;
 NameReader(byte[] model)throws OrtException{this(model,null);}
 NameReader(byte[] model,java.util.function.LongConsumer timing)throws OrtException{
  latency=timing;
  env=OrtEnvironment.getEnvironment();
  try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
   options.setIntraOpNumThreads(1);
   options.setInterOpNumThreads(1);
   options.addConfigEntry("session.intra_op.allow_spinning","0");
   session=env.createSession(model,options);
  }
  try{
   input=session.getInputNames().iterator().next();
   // The pinned model ends with its UTF-8 alphabet. The JNI metadata
   // conversion can corrupt a supplementary character, shifting the CTC
   // indices. Decode the original bytes, validated by scripts/prepare.py.
   String dict=new String(model,model.length-26249,26249,java.nio.charset.StandardCharsets.UTF_8);
   characters=dict.split("\n",-1);
   if(characters.length!=6623)throw new IllegalArgumentException("字典不匹配 "+characters.length+" / "+dict.length());
  }catch(RuntimeException bad){session.close();throw bad;}
 }
 @Override public void close()throws OrtException{
  java.util.Arrays.fill(seen,null);java.util.Arrays.fill(answers,null);
  scaled.release();session.close();
 }

 // Scan the warm, outlined text from its fixed left edge. The rest of the
 // ribbon can contain animated snowflakes and other letter-like decorations.
 int yardEnd(Mat rgb){
  Mat band=rgb.submat(33,52,126,305);
  try{band.get(0,0,pixels);}finally{band.release();}
  int last=-1;
  for(int x=0;x<179;x++){
   if(last>=0&&x-last>10)break;
   int ink=0;
   for(int row=0;row<19;row++){
    int j=3*(179*row+x);
    int r=pixels[j]&255,g=pixels[j+1]&255,b=pixels[j+2]&255;
    if(r>=110&&NameGlyph.yardLetter(r,g,b))ink++;
   }
   if(ink>=2){
    if(last<0&&x>15)return -1;
    last=x;
   }
  }
  return last>=12&&last<177?126+last:-1;
 }
 String yard(Mat rgb,boolean second)throws OrtException{
  int x=yardEnd(rgb);
  if(x<0)return null;
  return recognize(rgb,124,second?29:28,x+6-124,28);
 }
 // The scan icon and four white glyphs stay fixed while title artwork
 // and light effects change. A dimmed page can still be perfectly legible
 // to OCR, so verify the lit controls before reading either caption.
 boolean gameTitle(Mat rgb)throws OrtException{
  if(rgb.cols()!=1280||rgb.rows()!=720||rgb.channels()!=3)return false;
  Mat scan=rgb.submat(151,186,1208,1243);
  try{scan.get(0,0,pixels);}finally{scan.release();}
  // Look for the long scan line and the two shorter pairs of corner strokes
  // by local contrast against the background three rows above and below.
  final int offset=3*35*3; // three rows, 35 RGB pixels each
  for(int y=3;y<=31;y+=14){
   int strokes=0;
   for(int x=0;x<35;x++){
    int k=3*(35*y+x)+1,g=pixels[k]&255;
    int adjacent=((pixels[k-offset]&255)+(pixels[k+offset]&255))/2;
    if(g-adjacent>=36&&(y!=17||g>=140))strokes++;
   }
   if(y==17?strokes<29:(strokes<12||strokes>24))return false;
  }
  Mat button=rgb.submat(575,617,556,716);
  try{button.get(0,0,pixels);}finally{button.release();}
  for(int letter=0;letter<4;letter++){
   int white=0;
   for(int y=0;y<42;y++)for(int x=0;x<40;x++){
    int k=3*(160*y+40*letter+x);
    if((pixels[k]&255)>=240&&(pixels[k+1]&255)>=235&&(pixels[k+2]&255)>=225)white++;
   }
   if(white<140||white>800)return false;
  }
  return "进入游戏".equals(recognize(rgb,551,570,173,50))&&"扫码".equals(recognize(rgb,1202,184,48,25));
 }
 boolean rolePrompt(Mat rgb)throws OrtException{
  return rgb.cols()==1280&&rgb.rows()==720&&rgb.channels()==3&&
    "点击屏幕进入游戏".equals(recognize(rgb,526,601,228,42));
 }
 String friend(Mat rgb,int x,int y)throws OrtException{
  return recognize(rgb,x+88,y+19,157,26);
 }
 String captain(Mat rgb,int x,int y,boolean cog)throws OrtException{
  return recognize(rgb,x+(cog?173:83),y-40,205,33);
 }
 String inviteTitle(Mat rgb,int x,int y,boolean cog)throws OrtException{
  return recognize(rgb,x+(cog?173:83),y-7,205,33);
 }
 // A wrong seat can yield a convincing suffix. Read the fixed label on
 // its own so the whole title fits even when a floor number is present.
 String roomTitle(Mat rgb,boolean captain)throws OrtException{
  if(rgb.cols()!=1280||rgb.rows()!=720||rgb.channels()!=3)return null;
  int x=captain?911:966;
  if(!"目标".equals(recognize(rgb,x-60,639,59,36)))return null;
  return recognize(rgb,x,639,224,36);
 }
 String readBox(Mat rgb,int x,int y,int w,int h)throws OrtException{
  return recognize(rgb,x,y,w,h);
 }
 private String recognize(Mat rgb,int x,int y,int w,int h)throws OrtException{
  int width=(w*HEIGHT+h-1)/h;
  if(x<0||y<0||x+w>rgb.cols()||y+h>rgb.rows()||width>WIDTH||width<=0)return null;
  Mat roi=rgb.submat(y,y+h,x,x+w);
  try{Imgproc.resize(roi,scaled,new Size(width,HEIGHT),0,0,Imgproc.INTER_LINEAR);}
  finally{roi.release();}
  scaled.get(0,0,pixels);
  int used=3*HEIGHT*width;
  for(int k=0;k<REMEMBERED;k++)if(same(seen[k],used))return answers[k];
  long start=latency==null?0:System.nanoTime();
  String text=infer(width);
  if(latency!=null)latency.accept((System.nanoTime()-start)/1000);
  byte[] copy=seen[nextSeen];
  if(copy==null||copy.length!=used)copy=new byte[used];
  System.arraycopy(pixels,0,copy,0,used);
  seen[nextSeen]=copy;answers[nextSeen]=text;nextSeen=(nextSeen+1)%REMEMBERED;
  return text;
 }
 private boolean same(byte[] earlier,int used){
  if(earlier==null||earlier.length!=used)return false;
  for(int k=0;k<used;k++)if(earlier[k]!=pixels[k])return false;
  return true;
 }
 private String infer(int width)throws OrtException{
  inferences++;
  data.clear();
  for(int c=2;c>=0;c--){
   for(int j=0;j<HEIGHT;j++){
    int start=j*width*3+c;
    for(int k=0;k<width;k++)data.put((pixels[start+k*3]&255)/127.5f-1f);
    for(int k=width;k<WIDTH;k++)data.put(0f);
   }
  }
  data.flip();
  try(OnnxTensor tensor=OnnxTensor.createTensor(env,data,new long[]{1,3,HEIGHT,WIDTH});
      OrtSession.Result out=session.run(Collections.singletonMap(input,tensor))){
   OnnxTensor prediction=(OnnxTensor)out.get(0);
   long[] shape=prediction.getInfo().getShape();
   if(shape.length!=3||shape[0]!=1||shape[2]!=characters.length+2)return null;
   return decode(prediction.getFloatBuffer(),characters);
  }
 }
 static String decode(FloatBuffer scores,String[] dict){
  int prev=0,count=0,classes=dict.length+2;
  if(scores.remaining()%classes!=0)return null;
  double total=0;
  StringBuilder text=new StringBuilder();
  while(scores.hasRemaining()){
   int best=0;float value=scores.get();
   for(int i=1;i<classes;i++){
    float next=scores.get();
    if(next>value){best=i;value=next;}
   }
   if(best!=0&&prev!=best){
    if(best>dict.length||!(value>=.80f&&value<=1.001f)||++count>16)return null;
    String glyph=dict[best-1];
    if(glyph.isEmpty()||Character.isISOControl(glyph.charAt(0))||Character.isWhitespace(glyph.charAt(0)))return null;
    text.append(glyph);
    total+=value;
   }
   prev=best;
  }
  return count>0&&total/count>=.95?text.toString():null;
 }
}
