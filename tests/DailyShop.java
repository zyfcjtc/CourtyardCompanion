package dev.y700.duallab;

import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;

/** Read-only checks for the visible 1280x720 礼包屋 daily shelf. */
final class DailyShop {
 private static final int[] ROWS={314,560},COLUMNS={225,447,670,890};
 private static final Scalar LOW=new Scalar(80,0,165),HIGH=new Scalar(225,130,255);

 static boolean dailyTab(Vision v){
  if(!v.has("GIFT_RECOMMEND")||!v.has("ROOM_GIFT")||!v.has("UI_BACK_YELLOW")||
     v.has("UI_REWARD","UI_CONFIRM","I_ACCEPT","AD_CLOSE_RED","UI_BACK_RED"))return false;
  int x=v.find("GIFT_RECOMMEND").x,y=v.find("GIFT_RECOMMEND").y;
  Mat tab=v.gray().submat(y-31,y+31,x-26,x+26);
  try{return Core.mean(tab).val[0]>=160;}finally{tab.release();}
 }
 static boolean noFriendPoints(Vision v){
  return v.has("L_LOVE")&&v.has("CHECK_FRIENDS")&&v.has("FRIEND_TAB")&&v.has("UI_BACK_RED")
    &&!v.has("L_COLLECT","L_FRIENDS","UI_REWARD","I_ACCEPT","UI_CONFIRM","FRIENDSHIP_UP");
 }

 // This certifies only the displayed cards. It does not prove a previous sign-in.
 static boolean noFreeGift(Vision v){
  if(!dailyTab(v)||v.has("GIFT_SIGN"))return false;
  Mat all=v.frame.submat(79,108,962,1062);
  try{
   double[] rgb=Core.mean(all).val;
   if(rgb[0]<195||rgb[1]<150||rgb[1]-rgb[2]<45)return false;
  }finally{all.release();}
  // Each of the eight loaded cards must have its own purple currency mark.
  Mat mask=new Mat();
  try{
   for(int y:ROWS)for(int x:COLUMNS){
    Mat price=v.frame.submat(y-13,y+13,x-17,x+27);
    try{Core.inRange(price,LOW,HIGH,mask);}finally{price.release();}
    int count=Core.countNonZero(mask);
    if(count<140||count>320)return false;
   }
   return true;
  }finally{mask.release();}
 }
}
