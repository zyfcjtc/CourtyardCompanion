package dev.y700.duallab;
import java.util.Arrays;
final class RenewalTest {
 static int count;
 static void check(boolean ok){if(!ok)throw new AssertionError("renewal check "+count);count++;}
 static void paint(byte[] d,int w,int l,int t,int r,int b,int red,int green,int blue){
  for(int y=t;y<b;y++)for(int x=l;x<r;x++){
   int n=(y*w+x)*3;d[n]=(byte)red;d[n+1]=(byte)green;d[n+2]=(byte)blue;
  }
 }
 public static void main(String[] args){
  for(int total:new int[]{1,2,3,30,999}){
   for(int i=0;i<total;i++){
    check(Renewal.mayStart(i,total));
    check(Renewal.mayRenew(i,total)==(i+1<total));
   }
   check(!Renewal.mayStart(total,total)&&!Renewal.mayStart(total+1,total));
   check(!Renewal.mayRenew(total,total)&&!Renewal.mayRenew(-1,total));
  }
  Renewal.Banner banner=new Renewal.Banner();
  check(banner.observe(0,true)&&!banner.matches(0,true,false));
  check(!banner.matches(450,false,false)&&!banner.matches(900,true,false));
  check(!banner.matches(1350,true,true)&&banner.matches(1800,true,true));
  check(banner.observe(2250,false)&&banner.observe(2700,true)&&!banner.matches(2700,true,true));
  check(!banner.matches(5000,true,true)&&!banner.matches(5000,true,true));
  check(banner.observe(14999,true)&&!banner.observe(15000,true)&&!banner.matches(15000,true,true));
  check(banner.observe(15010,false)&&banner.observe(15500,false)&&!banner.expired(15500));
  check(banner.observe(16000,true)&&!banner.matches(16000,true,false)&&banner.matches(16450,true,false));
  banner.clear();
  check(!banner.expired(31000)&&!banner.matches(31000,true,false));
  byte[] box=new byte[25*25*3],gear=new byte[60*66*3];
  Arrays.fill(box,(byte)190);check(Renewal.circle(box)==Renewal.UNKNOWN);
  paint(box,25,0,0,25,25,73,60,52);check(Renewal.circle(box)==Renewal.EMPTY);
  paint(box,25,3,3,22,22,41,95,213);check(Renewal.circle(box)==Renewal.CHECKED);
  paint(box,25,0,0,25,25,77,52,39);
  paint(box,25,3,11,12,17,244,211,147);check(Renewal.circle(box)==Renewal.UNKNOWN);
  paint(box,25,14,5,21,13,244,211,147);check(Renewal.circle(box)==Renewal.CHECKED);
  paint(box,25,0,0,25,25,240,212,155);check(Renewal.circle(box)==Renewal.UNKNOWN);
  check(!Renewal.acceptGear(gear));
  paint(gear,60,15,17,56,44,52,156,81);check(!Renewal.acceptGear(gear));
  Arrays.fill(gear,(byte)10);paint(gear,60,3,4,43,37,245,194,107);check(!Renewal.acceptGear(gear));
  paint(gear,60,26,46,49,58,65,176,77);check(Renewal.acceptGear(gear));
  System.out.println("Renewal: "+count+" checks passed");
 }
}
