package dev.y700.duallab;

import java.util.BitSet;
import org.opencv.core.CvType;
import org.opencv.core.Mat;

/** A single run's nickname strokes. No frame reference, account string or saved pairing. */
final class NameGlyph {
 private enum Source { YARD, FRIEND, SELECTED, INVITER }
 private final int width,height,left,end;
 private final float[] ink;
 private final BitSet glints;
 private final int gold;
 private static final float BRIGHT=(200-62)/155f,VISIBLE=(110-62)/155f;

 // A gold ribbon is also bright and warm. Its color differs from the
 // pale lettering used on both light and dark courtyard nameplates.
 static boolean yardLetter(int r,int g,int b){
  return r-g>=2&&r-g<=14&&r-b>=10&&r-b<=30;
 }

 // The courtyard uses pale lettering outlined in brown. Invitations switch
 // to dark text on parchment; selection adds a blue tint to the friend card.
 private NameGlyph(Mat frame,int x,int y,int w,int h,Source source){
  width=w;height=h;ink=new float[w*h];
  byte[] row=new byte[w*3];
  byte[] background=source==Source.YARD?new byte[w*h]:null;
  int warm=0;
  int[] count=new int[w];
  for(int j=0;j<h;j++){
   frame.get(y+j,x,row);
   for(int i=0;i<w;i++){
    int r=row[3*i]&255,g=row[3*i+1]&255,b=row[3*i+2]&255;
    float v;
    switch(source){
     case YARD:
      // Discard colored particles and moving decorations around the name.
      v=yardLetter(r,g,b)?(r-62)/155f:0;
      if(r<128)background[j*w+i]=-1;
      else if(r>g&&g>b&&r-b>=40){background[j*w+i]=1;warm++;}
      break;
     case FRIEND:v=(215-r)/155f;break;
     case SELECTED:v=(153-r)/72f;break;
     default:v=(207-r)/153f;
    }
    ink[j*w+i]=Math.min(1f,Math.max(0f,v));
    if(v>.25f)count[i]++;
   }
  }
  int a=0,b=w;
  while(a<w&&count[a]<2)a++;
  while(b>a&&count[b-1]<2)b--;
  left=a;end=b;
  gold=warm;
  glints=background==null?null:new BitSet();
  // Preserve only a mask of pale highlights without dark text outlines.
  if(background!=null&&warm>=w)for(int j=1;j<h-1;j++)for(int i=1;i<w-1;i++){
   int k=j*w+i;
   if(ink[k]>=BRIGHT&&ink[k]<1f&&onGold(background,k,w))glints.set(k);
  }
 }

 private static boolean onGold(byte[] background,int k,int width){
  int warm=0;
  for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
   int color=background[k+dy*width+dx];
   if(color<0)return false;
   warm+=color;
  }
  return warm>=3;
 }

 private static boolean valid(Mat rgb){
  return rgb!=null&&rgb.type()==CvType.CV_8UC3&&rgb.cols()==1280&&rgb.rows()==720;
 }
 static NameGlyph yard(Mat rgb){
  if(!valid(rgb))return null;
  NameGlyph glyph=new NameGlyph(rgb,128,31,140,23,Source.YARD);
  if(glyph.left<1||glyph.left>10||glyph.end-glyph.left<11||glyph.end>=136)return null;
  int solid=0;
  for(float f:glyph.ink)if(f>.46f)solid++;
  return solid>=33?glyph:null;
 }
 boolean sameYard(NameGlyph other){
  return other!=null&&matches(other,1f,0,0,.965f,.87f);
 }
 // A dark ribbon can add faint flecks beyond both ends of a name. Keep
 // the original observation for sameYard. Only OCR-backed checks may use
 // this second reading, and never discard pixels near a stronger stroke.
 private NameGlyph(NameGlyph source,float[] pixels,int start,int stop){
  width=source.width;height=source.height;ink=pixels;left=start;end=stop;
  glints=source.glints;gold=source.gold;
 }
 private NameGlyph withoutFlecks(){
  if(glints==null||gold>=width)return null;
  float[] pixels=null;
  int start=width,stop=0,total=0,retained=0;
  for(int x=0;x<width;x++){
   int removed=0,count=0;
   for(int y=0;y<height;y++){
    int k=y*width+x;
    if(ink[k]<=.25f)continue;
    if(isolatedFleck(x,y)){
     if(++removed>3||++total>20)return null;
     if(pixels==null)pixels=ink.clone();
     pixels[k]=0;
    }else{
     count++;
     if(ink[k]>=VISIBLE)retained++;
    }
   }
   if(count>=2){start=Math.min(start,x);stop=x+1;}
  }
  if(pixels==null||total*8>retained||start==left&&stop==end)return null;
  if(start<1||start>10||stop-start<11||stop>=136)return null;
  return new NameGlyph(this,pixels,start,stop);
 }
 private boolean isolatedFleck(int x,int y){
  for(int j=Math.max(0,y-3);j<=Math.min(height-1,y+3);j++)
   for(int i=Math.max(0,x-3);i<=Math.min(width-1,x+3);i++)
    if(ink[j*width+i]>(155-62)/155f)return false;
  return true;
 }
 private boolean exactAfterFiltering(NameGlyph other){
  NameGlyph clean=withoutFlecks();
  if(clean==null||clean.left!=other.left||clean.end!=other.end)return false;
  int strong=0;
  for(int i=0;i<ink.length;i++){
   float a=clean.ink[i],b=other.ink[i];
   if((a>=VISIBLE||b>=VISIBLE)&&a!=b)return false;
   if(a>=BRIGHT)strong++;
  }
  return strong>=33;
 }
 // Only for two-frame OCR rechecks. Thin, dim lines can change with a skin.
 // A gold plate can also add pale highlights away from the actual strokes.
 boolean sameYardLettering(NameGlyph other){
  if(other==null)return false;
  if(sameYard(other))return true;
  int solid=0,shared=0,different=0,highlights=0;
  boolean identical=true,isolated=true;
  for(int x=0;x<width;x++){
   int changes=0;
   for(int y=0;y<height;y++){
    int k=y*width+x;
    float a=ink[k],b=other.ink[k];
    if(a>=VISIBLE&&b>=VISIBLE){
     if((a>=BRIGHT)!=(b>=BRIGHT))return false;
     if(a>=BRIGHT)solid++;
     if(a!=b)identical=false;
     shared++;
    }else if(a>=VISIBLE||b>=VISIBLE){
     if(++changes>2)return exactAfterFiltering(other)||other.exactAfterFiltering(this);
     if(++different>64)return false;
     NameGlyph decorated=a>=VISIBLE?this:other,plain=decorated==this?other:this;
     // With bright highlights, every difference must be on the gold plate
     // and separated from the shared lettering, including any dim change.
     if(decorated.gold-plain.gold<width||!plain.clearOfInk(x,y))isolated=false;
     if((a>=BRIGHT||b>=BRIGHT)&&(++highlights>16||!decorated.glints.get(k)))return false;
    }
   }
  }
  return solid>=33&&different*8<=shared&&(highlights==0||identical&&isolated&&highlights*16<=shared);
 }
 private boolean clearOfInk(int x,int y){
  for(int j=Math.max(0,y-2);j<=Math.min(height-1,y+2);j++)
   for(int i=Math.max(0,x-2);i<=Math.min(width-1,x+2);i++)
    if(ink[j*width+i]>=VISIBLE)return false;
  return true;
 }
 boolean matchesCard(Mat rgb,int slotX,int slotY,boolean selected){
  if(!valid(rgb)||slotX<0||slotX>1280-245||slotY<0||slotY>720-59)return false;
  byte[] strip=new byte[90];
  rgb.get(slotY+58,slotX+100,strip);
  int tint=0;
  for(int i=0;i<strip.length;i+=3)tint+=(strip[i]&255)-(strip[i+2]&255);
  if(selected?tint>-22*30:tint<55*30)return false;
  NameGlyph card=new NameGlyph(rgb,slotX+88,slotY+19,157,24,selected?Source.SELECTED:Source.FRIEND);
  return crossPage(card,10f/9f,-.5f,-2.5f);
 }
 boolean matchesCaptain(Mat rgb,int acceptX,int acceptY,boolean gear){
  if(!invitation(rgb,acceptX,acceptY))return false;
  // Stop before the animated tag at the far right of the banner.
  NameGlyph line=new NameGlyph(rgb,acceptX+83+(gear?90:0),acceptY-40,184,33,Source.INVITER);
  return crossPage(line,4f/3f,.55f,.5f);
 }
 private boolean crossPage(NameGlyph other,float scale,float dx,float dy){
  if(matches(other,scale,dx,dy,.91f,.79f))return true;
  NameGlyph clean=withoutFlecks();
  return clean!=null&&clean.matches(other,scale,dx,dy,.91f,.79f);
 }

 private float sample(float x,float y){
  if(x<0||x>=width-1||y<0||y>=height-1)return 0;
  int ix=(int)x,iy=(int)y,k=iy*width+ix;
  float fx=x-ix,fy=y-iy;
  return (ink[k]*(1-fx)+ink[k+1]*fx)*(1-fy)
       +(ink[k+width]*(1-fx)+ink[k+width+1]*fx)*fy;
 }
 private boolean matches(NameGlyph other,float scale,float dx,float dy,float overall,float local){
  // Keep the known font scale. Stretching both strings to the same width
  // can turn a clipped name into a match. Check both edges independently.
  if(Math.abs(left*scale+dx-other.left)>2.5f||Math.abs(end*scale+dx-other.end)>2.5f)return false;
  float dot=0,norm=0;
  // A changed suffix is easy to miss with a whole-name score. Require
  // overlapping ten-pixel windows to agree as well, including the last one.
  float[] products=new float[10],energies=new float[10];
  float patchDot=0,patchNorm=0;
  for(int x=0;x<width;x++){
   float d=0,n=0;
   for(int y=0;y<height;y++){
    float a=ink[y*width+x],b=other.sample(x*scale+dx,y*scale+dy);
    d+=2*a*b;n+=a*a+b*b;
   }
   int i=x%10;
   patchDot+=d-products[i];patchNorm+=n-energies[i];
   products[i]=d;energies[i]=n;
   if(x>=9&&patchNorm>3&&patchDot<local*patchNorm)return false;
   dot+=d;norm+=n;
  }
  return norm>30&&dot>=overall*norm;
 }

 private static boolean invitation(Mat frame,int x,int y){
  return valid(frame)&&x>=100&&x<=190&&y>=190&&y<=550;
 }
 // Independent of the inviter's name. Only the four red dungeon characters
 // are calibrated. A correct name must never compensate for a wrong floor.
 static boolean floor11(Mat rgb,int acceptX,int acceptY,boolean gear,Mat template){
  if(!invitation(rgb,acceptX,acceptY)||template==null||template.type()!=CvType.CV_8UC1
      ||template.cols()!=109||template.rows()!=29)return false;
  int x=acceptX+86+(gear?90:0),y=acceptY-5;
  byte[] raw=new byte[109*3],key=new byte[109];
  int[] red=new int[4];
  double[] aa=new double[4],bb=new double[4],ab=new double[4],a=new double[4],b=new double[4];
  for(int j=0;j<29;j++){
   rgb.get(y+j,x,raw);template.get(j,0,key);
   for(int i=0;i<109;i++){
    int k=Math.min(i/27,3),r=raw[i*3]&255,g=raw[i*3+1]&255,blue=raw[i*3+2]&255;
    if(r-g>42&&r-blue>45&&r>120&&r<236&&g<150)red[k]++;
    int u=(30*r+59*g+11*blue)/100,v=key[i]&255;
    a[k]+=u;b[k]+=v;aa[k]+=u*u;bb[k]+=v*v;ab[k]+=u*v;
   }
  }
  for(int i=0;i<4;i++){
   int n=(i==3?28:27)*29;
   double spread=(aa[i]-a[i]*a[i]/n)*(bb[i]-b[i]*b[i]/n);
   if(red[i]<50||a[i]<160*n||spread<=0||ab[i]-a[i]*b[i]/n<.91*Math.sqrt(spread))return false;
  }
  return true;
 }
}
