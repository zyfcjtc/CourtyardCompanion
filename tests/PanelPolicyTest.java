package dev.y700.duallab;
import static dev.y700.duallab.PanelPolicy.Decision.*;

final class PanelPolicyTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 static PanelPolicy start(){
  PanelPolicy p=new PanelPolicy(0);
  check(p.evaluate(500,true,true,true,false)==WAIT);
  check(p.evaluate(1500,true,false,true,false)==WAIT);
  check(p.evaluate(2000,true,true,true,false)==BEGIN);
  return p;
 }
 public static void main(String[] args){
  // A disconnected bridge sets closing=true, but the user can still touch the panel.
  check(PanelPolicy.awaitingDisplay(true,false,true));
  check(!PanelPolicy.awaitingDisplay(true,true,true));
  check(!PanelPolicy.awaitingDisplay(true,false,false));
  check(!PanelPolicy.awaitingDisplay(false,false,true));
  check(PanelPolicy.fresh(Integer.MAX_VALUE-20,2147483658L));
  check(!PanelPolicy.fresh(5000,4999)&&!PanelPolicy.fresh(5000,5851));
  check(new PanelPolicy(0).evaluate(1500,true,true,false,true)==RESTORE);
  check(new PanelPolicy(0).evaluate(1500,false,true,true,false)==RESTORE);
  PanelPolicy p=start();
  check(p.evaluate(2800,true,true,true,false)==WAIT);
  check(p.evaluate(5600,true,true,true,false)==FAILED);
  check(p.evaluate(6200,true,true,false,true)==RESTORE);
  check(start().evaluate(2900,false,true,false,true)==RESTORE);
  check(start().evaluate(2900,true,false,false,true)==RESTORE);
  check(start().evaluate(5900,true,true,false,true)==RESTORE);
  p=start();check(p.evaluate(3000,true,true,false,true)==CONTINUE);
  check(p.evaluate(3900,true,true,true,false)==FAILED);
  p=start();
  for(int i=1000;i<PanelPolicy.LIMIT;i+=1000)check(p.evaluate(2000+i,true,true,false,true)==CONTINUE);
  check(p.evaluate(2000+PanelPolicy.LIMIT,true,true,false,true)==EXPIRED);
  check(p.evaluate(2001+PanelPolicy.LIMIT,true,true,false,true)==RESTORE);
  p=start();
  for(int i=1000;i<PanelPolicy.LIMIT;i+=1000)check(p.evaluate(2000+i,true,true,false,true)==CONTINUE);
  check(p.evaluate(2000+PanelPolicy.LIMIT,false,true,false,true)==RESTORE);
  System.out.println("Panel policy: readiness, owner, reset, display state, missed heartbeat and 30 min limit passed");
 }
}
