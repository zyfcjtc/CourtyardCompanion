package dev.y700.duallab;
class BattleTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  int cases=0;
  for(int lead=0;lead<2;lead++)for(int kind=0;kind<3;kind++)for(int lv=10;lv<=13;lv++){
   Battle p=new Battle(lead,kind,lv,"guest");Battle.Gate g=new Battle.Gate(p);
   int other=1-lead;
   check(p.uses(lead)&&p.uses(other)==(kind==0));
   check(p.available(1<<lead)==(kind!=0)&&p.available(3));
   g.reset(100);g.observe(lead,99,true,true);check(!g.together(100));
   g.observe(lead,101,true,false);
   check(g.canStart(lead,102,true,false,lv)==(kind!=0));
   g.observe(other,103,true,false);
   check(g.canStart(lead,104,true,false,lv));
   check(!g.canStart(other,104,true,false,lv));
   check(!g.canStart(lead,104,true,true,lv));
   check(!g.canStart(lead,104,false,false,lv));
   if(kind==2)check(!g.canStart(lead,104,true,false,lv+1));
   check(!g.canStart(lead,2100,true,false,lv));
   g.reset(3000);g.observe(lead,3001,false,true);g.observe(other,3002,true,false);
   check(!g.completed(3003));g.observe(lead,3004,true,false);check(g.completed(3004)==(kind!=0));
   g.observe(other,3005,true,true);check(g.completed(3006));
   g.reset(3007);check(!g.completed(3007));cases++;
  }
  try{new Battle(0,1,11," ");throw new AssertionError();}catch(IllegalArgumentException ok){}
  System.out.println(cases+" battle plans passed");
 }
}
