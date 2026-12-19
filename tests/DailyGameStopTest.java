package dev.y700.duallab;

import java.io.IOException;
import java.util.Arrays;

final class DailyGameStopTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}

 static final class Fake implements DailyGameStop.Session,DailyGameStop.Runner {
  int owner=0,clone=900,display0=105,display1=106;
  int[] launched={0,900,901,-1,-1},profiles={0,900,901};
  int calls,failures;
  boolean switched,invalidDisplay,unexpectedOutput,ownerOnly;
  public int current(){return switched&&calls>0?10:owner;}
  public int[] profiles(int user){check(!ownerOnly&&user==owner);return profiles;}
  public int targetScreen(int slot)throws IOException{
   check(slot==0||!ownerOnly&&slot==1);
   if(invalidDisplay&&(ownerOnly||slot==1))throw new IOException("missing display");
   return slot==0?display0:display1;
  }
  public String run(String... args)throws IOException{
   check(calls<(ownerOnly?1:2));
   check(Arrays.equals(args,new String[]{"/system/bin/cmd","activity","force-stop","--user",
      String.valueOf(calls==0?owner:clone),"com.netease.onmyoji"}));
   if((failures&(1<<calls++))!=0)throw new IOException("command failed");
   return unexpectedOutput?"permission denied":"";
  }
  int stop(){return DailyGameStop.stop(this,launched,owner,display0,clone,display1,this);}
  int stopOwner(int user,int screen){
   ownerOnly=true;
   return DailyGameStop.stopOwner(this,launched,user,screen,this);
  }
  void reject(int u0,int d0,int u1,int d1){
   int[] before=launched.clone();
   check(DailyGameStop.stop(this,launched,u0,d0,u1,d1,this)==0);
   check(calls==0&&Arrays.equals(before,launched));
  }
 }

 static void ownerOnly(){
  Fake f=new Fake();
  f.reject(0,105,-1,-1); // Missing pair arguments cannot authorize even the owner.
  check(f.stopOwner(900,106)==0&&f.stopOwner(0,106)==0&&f.stopOwner(-1,105)==0);
  check(f.stopOwner(0,0)==0&&f.stopOwner(0,-1)==0&&f.calls==0);
  check(f.stopOwner(0,105)==1&&f.calls==1);
  check(Arrays.equals(f.launched,new int[]{-1,900,901,-1,-1}));
  check(f.stopOwner(0,105)==0&&f.calls==1);
  f=new Fake();f.owner=10;
  check(f.stopOwner(0,105)==0&&f.calls==0);
  f.launched=new int[]{10};
  check(f.stopOwner(10,105)==1&&f.calls==1&&f.launched[0]==-1);
  f=new Fake();f.launched[2]=0;
  check(f.stopOwner(0,105)==0&&f.calls==0);
  f=new Fake();f.invalidDisplay=true;
  check(f.stopOwner(0,105)==0&&f.calls==0&&f.launched[0]==0);
  f=new Fake();f.launched=new int[]{0,-1,-1,-1,-1};
  check(f.stopOwner(0,105)==1&&f.calls==1&&f.launched[0]==-1);
  for(boolean reportError:new boolean[]{true,false}){
   f=new Fake();int[] original=f.launched.clone();
   f.unexpectedOutput=reportError;f.failures=reportError?0:1;
   check(f.stopOwner(0,105)==0&&f.calls==1&&Arrays.equals(f.launched,original));
  }
 }

 public static void main(String[] args){
  ownerOnly();
  for(int failures=0;failures<=3;failures++){
   Fake f=new Fake();f.failures=failures;
   int mask=f.stop();
   check(mask==(3^failures)&&f.calls==2);
   check(Arrays.equals(f.launched,new int[]{(mask&1)!=0?-1:0,(mask&2)!=0?-1:900,901,-1,-1}));
   if(mask!=0)check(f.stop()==0&&f.calls==2); // A duplicate cannot kill a later game.
  }
  Fake f=new Fake();
  f.reject(0,105,900,107);
  f.reject(0,106,900,105);
  f.reject(0,105,901,106);
  f.reject(900,106,0,105);
  f.owner=10;f.reject(0,105,900,106);
  f.launched[0]=10;f.profiles=new int[]{10,900};
  check(f.stop()==3);
  f=new Fake();f.profiles=new int[]{0,901};f.reject(0,105,900,106);
  f=new Fake();f.launched[0]=-1;f.reject(0,105,900,106);
  f=new Fake();f.launched[1]=-1;f.reject(0,105,900,106);
  f=new Fake();f.launched[2]=900;f.reject(0,105,900,106);
  f=new Fake();f.launched[1]=0;f.reject(0,105,0,106);
  f=new Fake();f.launched[1]=f.launched[0]=10;f.reject(10,105,10,106);
  f=new Fake();f.invalidDisplay=true;f.reject(0,105,900,106);
  f=new Fake();f.display0=0;f.reject(0,0,900,106);
  f=new Fake();f.display1=-1;f.reject(0,105,900,-1);
  f=new Fake();f.display1=105;f.reject(0,105,900,105);
  f=new Fake();f.switched=true;check(f.stop()==1&&f.calls==1&&f.launched[1]==900);
  f=new Fake();f.unexpectedOutput=true;check(f.stop()==0&&f.calls==2);
  System.out.println("Daily game stop owner/pair validation, partial failures and session isolation passed");
 }
}
