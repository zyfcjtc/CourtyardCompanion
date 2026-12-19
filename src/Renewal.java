package dev.y700.duallab;

/** Pixel checks apply only inside the already recognized continuation controls. */
final class Renewal {
 static final int UNKNOWN=0,EMPTY=1,CHECKED=2;
 static int circle(byte[] rgb){
  int dark=0,blue=0,gold=0,down=0,up=0;
  if(rgb.length!=25*25*3)return UNKNOWN;
  for(int y=-12;y<=12;y++)for(int x=-12;x<=12;x++){
   if(x*x+y*y>144)continue;
   int i=((y+12)*25+x+12)*3;
   int r=rgb[i]&255,g=rgb[i+1]&255,b=rgb[i+2]&255;
   if(b>105&&b-r>45)blue++;
   // The repeat prompt uses a cream tick on a brown disk, unlike the lobby.
   if(r>=170&&g>=140&&r>=b+25){
    gold++;
    if(x<=-3&&y>=-3&&y<=6)down++;
    if(x>=3&&y<=0)up++;
   }
   if(Math.max(r,Math.max(g,b))<110&&Math.abs(r-b)<42)dark++;
  }
  if(blue>=95||dark>=120&&gold>=60&&down>=12&&up>=14)return CHECKED;
  return dark>=350&&blue<=6&&gold<=6?EMPTY:UNKNOWN;
 }
 // The ordinary green tick is separate. The default-accept control has
 // a golden cog in the top left and a smaller green tick in the lower right.
 static boolean acceptGear(byte[] rgb){
  if(rgb.length!=60*66*3)return false;
  int gold=0,green=0,other=0;
  for(int y=0;y<66;y++)for(int x=0;x<60;x++){
   int i=(y*60+x)*3,r=rgb[i]&255,g=rgb[i+1]&255,b=rgb[i+2]&255;
   if(x<45&&y<41&&r>167&&g>111&&r-b>59&&r>g&&g>b+22)gold++;
   if(g>104&&g>r+28&&g>b+26){
    if(x>16&&y>31)green++;else other++;
   }
  }
  return gold>=260&&green>=75&&other<65;
 }
 // Track obstruction separately from room/settlement proof. One missed frame
 // invalidates a match, but cannot restart the 15 s obstruction budget.
 static final class Banner {
  private volatile long until;
  private long previous=-1;
  private boolean gear;
  private int absent;
  void resetMatch(){previous=-1;}
  void clear(){until=0;absent=0;resetMatch();}
  long deadline(){return until;}
  boolean expired(long now){long end=until;return end!=0&&now>=end;}
  boolean observe(long now,boolean present){
   if(!present){
    resetMatch();
    if(until!=0&&++absent>=2)clear();
    return true;
   }
   absent=0;
   if(until==0)until=now+15000;
   return !expired(now);
  }
  boolean matches(long now,boolean verified,boolean useGear){
   if(!verified||until==0||expired(now)){resetMatch();return false;}
   boolean consecutive=previous>=0&&now>previous&&now-previous<=1650&&useGear==gear;
   previous=now;gear=useGear;
   return consecutive;
  }
 }
 static boolean mayRenew(int finished,int total){return finished>=0&&finished+1<total;}
 static boolean mayStart(int finished,int total){return finished>=0&&finished<total;}
}
