package dev.y700.duallab;

import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.imgproc.Imgproc;

/** Reads the left-hand list only. The caller checks the dungeon, boss and overlays. */
final class ScrollFloor {
 private static final int TOP=100,BOTTOM=666;
 private ScrollFloor(){}

 // The selected row may have scrolled out of view. Do not infer it from the target.
 static int selected(Vision v,int code){
  if(!Battle.validLevel(code)||Battle.dungeon(code)==Battle.OROCHI)return 0;
  int y=highlight(v);
  if(y==0)return 0;
  boolean spirit=Battle.dungeon(code)==Battle.SPIRIT;
  int found=0;
  for(int n=1;n<=(spirit?3:10);n++){
   int center=match(v,n,y);
   if(center<0)continue;
   if(found!=0||!aligned(v,spirit,n,center))return 0;
   found=n;
  }
  return found;
 }

 static int row(Vision v,int code){
  if(!Battle.validLevel(code)||Battle.dungeon(code)==Battle.OROCHI)return -1;
  int n=Battle.floor(code),y=match(v,n,0);
  return y>0&&aligned(v,Battle.dungeon(code)==Battle.SPIRIT,n,y)?y:-1;
 }

 // The two lists share numeral artwork, but have different row spacing.
 // Require a consecutive numeral at the correct offset on each fully visible side.
 private static boolean aligned(Vision v,boolean spirit,int n,int y){
  int pitch=spirit?123:104;
  if(spirit&&Math.abs(y-(134+(n-1)*pitch))>5)return false;
  boolean prev=n>1&&y-pitch>=TOP+5,next=n<(spirit?3:10)&&y+pitch<=BOTTOM-5;
  return (prev||next)&&(!prev||match(v,n-1,y-pitch)>0)&&(!next||match(v,n+1,y+pitch)>0);
 }

 // Restrict the comparison to the numeral at x=132. The gate symbol and the
 // suffix are identical on every row and would inflate a wrong match.
 private static int match(Vision v,int n,int near){
  Vision.Icon icon=v.icons.get("SC_ROW"+n);
  if(icon==null||icon.rgb.channels()!=1||icon.rgb.cols()!=28||icon.rgb.rows()!=30)return -1;
  int top=near==0?TOP:Math.max(TOP,near-5),bottom=near==0?BOTTOM:Math.min(BOTTOM,near+5);
  if(top>bottom)return -1;
  Mat band=v.gray().submat(top-15,bottom+15,129,163);
  try{
   Imgproc.matchTemplate(band,icon.rgb,v.scores,Imgproc.TM_CCOEFF_NORMED);
   Core.MinMaxLocResult best=Core.minMaxLoc(v.scores);
   if(!(best.maxVal>=.83))return -1;
   int offset=(int)best.maxLoc.y;
   if(near==0){
    Mat peak=v.scores.rowRange(Math.max(0,offset-8),Math.min(v.scores.rows(),offset+9));
    try{peak.setTo(Scalar.all(-1));}finally{peak.release();}
    if(Core.minMaxLoc(v.scores).maxVal>=.76)return -1;
   }
   return top+offset;
  }finally{band.release();}
 }

 // A single red brush stroke just beyond the text, including under a dark preset.
 private static int highlight(Vision v){
  Mat strip=v.frame.submat(80,690,194,199);
  byte[] pixels=new byte[strip.rows()*15];
  try{strip.get(0,0,pixels);}finally{strip.release();}
  int first=-1,last=-1,count=0;
  for(int y=80,k=0;y<690;y++){
   int red=0;
   for(int x=0;x<5;x++){
    int r=pixels[k++]&255,g=pixels[k++]&255,b=pixels[k++]&255;
    if(r>38&&r>g*2.1&&r>b*2.7)red++;
   }
   if(red<4)continue;
   if(first<0)first=y;
   last=y;count++;
  }
  if(count<26||last-first>43||last-first+1-count>5)return 0;
  int y=(first+last)/2;
  // Confirm that the brush stroke spans the label, also to the left of its numeral.
  Mat left=v.frame.submat(y-8,y+8,125,132);
  try{
   double[] rgb=Core.mean(left).val;
   return rgb[0]>45&&rgb[0]>rgb[1]*2.1&&rgb[0]>rgb[2]*2.7?y:0;
  }finally{left.release();}
 }
}
