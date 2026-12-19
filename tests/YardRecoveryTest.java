package dev.y700.duallab;

import dev.y700.duallab.YardRecovery.Route;
import dev.y700.duallab.YardRecovery.Route.Step;
import static dev.y700.duallab.YardRecovery.Route.Decision.*;

public final class YardRecoveryTest {
 static int count;
 static void check(boolean value){
  if(!value)throw new AssertionError("yard recovery "+count);
  count++;
 }
 static void freshYard(){
  YardRecovery r=new YardRecovery();
  check(!r.confirmed(1,true)&&r.confirmed(1651,true));
  check(!r.confirmed(3302,true));
  check(!r.confirmed(3303,false)&&!r.confirmed(3304,true));
  r.tapped(3400);
  check(!r.arrived(3500,true)&&!r.arrived(3500,true));
  check(!r.arrived(3600,true));
  r.clear();
  check(!r.arrived(3800,true)&&!r.arrived(5600,true));
  check(r.arrived(5750,true)&&!r.available());
 }
 static void navigation(){
  Route route=new Route(),other=new Route();
  check(route.next(Step.MAP,100,120,10)==SEND);
  route.sent(Step.MAP,100,120,10);
  check(route.next(Step.MAP,100,120,5009)==WAIT);
  check(route.next(Step.MAP,100,120,5010)==WAIT);
  route.interrupt();
  check(route.next(Step.MAP,100,120,5200)==WAIT);
  check(route.next(Step.MAP,105,120,5500)==WAIT);
  check(route.next(Step.MAP,100,120,5800)==WAIT);
  check(route.next(Step.MAP,100,120,5800)==WAIT);
  check(route.next(Step.MAP,100,120,6000)==WAIT);
  check(route.next(Step.MAP,100,120,7800)==WAIT);
  check(route.next(Step.MAP,102,120,8000)==RETRY);
  route.sent(Step.MAP,102,120,8000);
  check(route.next(Step.MAP,102,120,10999)==WAIT);
  check(route.next(Step.MAP,102,120,11000)==STUCK);
  check(other.next(Step.MAP,102,120,11000)==SEND);
  check(route.next(Step.BOSS,102,120,11000)==SEND);
  route.sent(Step.BOSS,102,120,11000);
  check(route.next(Step.MAP,102,120,12000)==STUCK);
  for(int i=0;i<4;i++)check(route.waitForFloor(0));
  check(!route.waitForFloor(0)&&!route.waitForFloor(11));
  check(!other.waitForFloor(12)&&other.waitForFloor(0));
  route.restart();
  check(route.waitForFloor(0));
  check(route.next(Step.MAP,102,120,13000)==SEND);
 }
 public static void main(String[] args){
  freshYard();
  navigation();
  YardRecovery r=new YardRecovery(),other=new YardRecovery();
  check(!r.observe(1,true));
  check(!r.observe(600,false));
  check(!r.observe(1100,true));
  check(!r.observe(2900,true));
  check(!r.observe(3200,true));
  check(r.observe(3900,true));
  r.tapped(3900);
  check(!r.available()&&r.waiting()&&other.available());
  check(!r.arrived(3900,true));
  check(!r.arrived(4800,true));
  check(!r.arrived(5100,false));
  check(!r.arrived(5600,true));
  check(r.arrived(6100,true));
  check(!r.waiting()&&!r.available()&&!r.expired(99999));
  for(int i=0;i<20;i++)check(!r.observe(6600+500*i,true));
  other.tapped(300);
  check(!other.expired(9299)&&other.expired(9300));
  check(!other.arrived(9400,true)&&!other.arrived(9600,true));
  System.out.println("YardRecovery passed "+count);
 }
}
