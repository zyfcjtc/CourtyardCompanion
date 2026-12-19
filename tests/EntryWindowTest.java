package dev.y700.duallab;

final class EntryWindowTest {
 private static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  long start=87_654, deadline=start+210_000;
  EntryWindow w=new EntryWindow(start);
  check(!w.open(start-1)&&w.open(start)&&w.open(deadline-1)&&!w.open(deadline));
  check(w.elapsed(start-1)==0&&w.elapsed(start)==0&&w.elapsed(deadline)==210_000);
  check(w.deadline()==deadline);
  for(long now=start;now<=deadline+90_000;now+=5_000){
   check(w.open(now)==(now<deadline));
   check(w.elapsed(now)==now-start&&w.deadline()==deadline);
  }
  System.out.println("Login window: one 210 s deadline across both displays");
 }
}
