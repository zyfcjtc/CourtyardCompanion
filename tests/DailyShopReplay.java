package dev.y700.duallab;

import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.imgproc.Imgproc;

final class DailyShopReplay {
 static void checks(){
  Vision v=Replay.v;
  Replay.load("../v093/run/r3end-1",1);
  Replay.check(v.privateRoom()&&v.exitPrivateRoom(true),"member before captain leaves");
  Replay.load("../v093/run/r3end-5",1);
  Replay.check(!v.privateRoom()&&!v.exitPrivateRoom(false)&&v.exitPrivateRoom(true),"transferred room for exit only");
  v.hits.put("I_ACCEPT",new java.awt.Point(145,261));
  Replay.check(!v.exitPrivateRoom(true),"transfer blocked by invitation");
  Replay.load("../v093/run/r3end-5",0);
  Replay.check(!v.exitPrivateRoom(true)&&v.courtyardTree()!=null,"captain already outside");
  for(int side=0;side<2;side++){
   Replay.load("../v093/run/14friend",side);
   Replay.check(!DailyShop.noFriendPoints(v),"friends menu is closed");
   Replay.load("../v093/run/15friendlist",side);
   Replay.check(DailyShop.noFriendPoints(v),"no visible points "+side);
   v.hits.put("L_COLLECT",new java.awt.Point(100,560));
   Replay.check(!DailyShop.noFriendPoints(v),"available points");
   Replay.load("../v093/run/yard-4",side);
   Replay.check(side==1?new java.awt.Point(1033,588).equals(v.rightmostSixStar()):v.rightmostSixStar()==null,"rightmost six star "+side);
   Replay.check(!v.yardCanClaim()&&!v.yardInactive(),"overlay blocks daily");
   Replay.check(!v.maxLevelExtraction(),"six-star choice is not extraction");
   Replay.load("../v093/run/r2yard-4",side);
   Replay.check(v.maxLevelExtraction()==(side==1),"max level extraction "+side);
   if(side==1)Replay.check(new java.awt.Point(741,423).equals(v.find("MAX_CONFIRM"))&&!v.dailyTabLit(),"confirm location");
   Replay.load("../v093/run/23check",side);
   Replay.check((v.cardPackSkip()!=null)==(side==1)&&v.cardPackClose()==null&&!v.maxLevelExtraction(),"card animation "+side);
   Replay.load("../v093/run/24card",side);
   Replay.check((v.cardPackClose()!=null)==(side==1)&&v.cardPackSkip()==null&&!v.maxLevelExtraction(),"card award "+side);
   if(side==1){
    Replay.check(v.blockedBy("UI_BACK_RED")&&v.cardPackClose()!=null,"card close also matches generic red X");
    v.hits.put("I_ACCEPT",new java.awt.Point(145,261));
    Replay.check(v.cardPackClose()==null,"invitation prevents card close");
   }
   Replay.load("../v093/run/25cardExit",side);
   Replay.check(v.cardPackClose()==null&&v.cardPackSkip()==null&&!v.maxLevelExtraction(),"daily result "+side);
   if(side==1)Replay.check(v.has("YARD_SUCCESS_CLAIMED"),"daily success after card");
   Replay.load("../v093/run/yard-5",side);
   Replay.check(v.yardInactive()==(side==0)&&!v.yardCanClaim(),"dimmed complete or choice");
   Replay.load("../soul30/stepDailyTabsLit",side);
   Replay.check(v.yardCanClaim()&&!v.yardInactive()&&v.rightmostSixStar()==null,"daily lit");
   Replay.load("../soul30/stepDailyTabsCheck",side);
   Replay.check(!v.dailyTabLit()&&!v.yardCanClaim()&&!v.yardInactive(),"special tab");
   Replay.load("../soul30/stepBonusSoulCheck",side);
   Replay.check(v.soulBonusEnable()!=null&&v.soulBonusToggle()==null,"only enable red");
   Replay.load("../soul30/stepBonusSoulTapped",side);
   Replay.check(v.soulBonusEnable()==null&&v.soulBonusToggle()!=null,"only disable gold");
   for(int shot:new int[]{3,7,8,9,10}){
    Replay.load("../v093/run/yard-"+shot,side);
    String label=" shop "+shot+"/"+side;
    Replay.check(DailyShop.dailyTab(v)==(shot>=8),"lit daily"+label);
    Replay.check(DailyShop.noFreeGift(v)==(shot>=9||shot==8&&side==0),"paid only"+label);
   }
  }
  Replay.load("../soul30/manualThreeR1Gear",1);
  Replay.check(!v.maxLevelExtraction(),"auto-ready is not extraction");
  Replay.check(v.has("AUTO_READY_PROMPT")&&v.has("AUTO_READY_SKIP")&&v.has("UI_CONFIRM")
    &&Renewal.circle(Replay.patch(588,367,25,25))==Renewal.EMPTY,"renewal scope");
  for(int x:new int[]{214,608,1001,723,947}){
   Replay.load("../v093/run/yard-4",1);
   int y=x==723?127:x==947?425:572;
   Imgproc.rectangle(v.frame,new org.opencv.core.Point(x,y),new org.opencv.core.Point(x+64,y+35),Scalar.all(150),-1);
   Replay.upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   Replay.check((v.rightmostSixStar()!=null)==(x==947),"only name may change "+x);
  }
  // Synthetic controls retain the same shop UI and change one cue at a time.
  for(int test=0;test<4;test++){
   Replay.load("../v093/run/yard-10",0);
   Mat sign=v.icons.get("GIFT_SIGN").rgb;
   Mat edit=test==0?v.frame.submat(300,328,202,256):
            test==1?v.frame.submat(79,108,962,1062):
            test==2?v.frame.submat(190,190+sign.rows(),186,186+sign.cols()):v.frame.submat(0,720,0,1280);
   try{
    if(test==2)sign.copyTo(edit);
    else if(test==3)edit.convertTo(edit,-1,.5);
    else edit.setTo(Scalar.all(80));
   }finally{edit.release();}
   Replay.upload(v.frame,Imgproc.COLOR_RGB2RGBA);
   if(test==2)Replay.check(v.has("GIFT_SIGN"),"synthetic sign matched");
   if(test==3)Replay.check(!DailyShop.dailyTab(v),"dimmed daily tab");
   Replay.check(!DailyShop.noFreeGift(v),"ambiguous or free shop "+test);
  }
 }
}
