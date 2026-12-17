package dev.y700.duallab;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
public class Pad extends Activity {
 int n;
 public void onCreate(Bundle b){
  super.onCreate(b);
  TextView v=new TextView(this);
  int id=getDisplay().getDisplayId();
  v.setBackgroundColor(id%2==0?0xff194562:0xff175349);
  v.setGravity(Gravity.CENTER);v.setTextSize(32);
  v.setOnClickListener(x->android.util.Log.i("DualPad","display="+id+" count="+(++n)));
  setContentView(v);
  v.post(new Runnable(){public void run(){
   if(isDestroyed())return;
   v.setText("屏幕 "+id+"    ·    点击 "+n+" 次\n"+(SystemClock.elapsedRealtime()/100)+"   触控测试");
   v.postDelayed(this,100);
  }});
 }
}
