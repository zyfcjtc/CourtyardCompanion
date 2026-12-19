package dev.y700.duallab;

import android.app.Presentation;
import android.content.Context;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.Window;
import android.widget.TextView;

/** Render on the display itself, without launching another copy of the assistant. */
final class Pad extends Presentation {
 private int count;
 private final boolean probe;
 private final int slot;
 Pad(Context owner,Display display,int slot,boolean probe){
  super(owner,display);this.slot=slot;this.probe=probe;
 }
 // Distinct backgrounds encode the originating slot and the number of delivered taps.
 static int color(int slot,int count){
  return 0xff000000|((slot==0?46:183)<<16)|((55+(count%3)*65)<<8)|138;
 }
 @Override protected void onCreate(Bundle state){
  super.onCreate(state);
  requestWindowFeature(Window.FEATURE_NO_TITLE);
  int id=getDisplay().getDisplayId();
  TextView v=new TextView(getContext());
  v.setBackgroundColor(probe?color(slot,0):id%2==0?0xff194562:0xff175349);
  v.setGravity(Gravity.CENTER);v.setTextSize(32);v.setTextColor(0xffffffff);
  String prefix="触控测试 · 屏幕 "+id+"\n点击 ";
  v.setText(prefix+"0 次");
  v.setOnClickListener(view->{
   v.setText(prefix+(++count)+" 次");
   if(probe)v.setBackgroundColor(color(slot,count));
  });
  setContentView(v);
 }
}
