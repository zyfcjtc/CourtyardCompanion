package dev.y700.duallab;

/** Runs under the bridge's transaction lock. Display IDs bind a request to one session. */
final class DailyGameStop {
 interface Session {
  int current() throws Exception;
  int[] profiles(int owner);
  int targetScreen(int slot) throws Exception;
 }
 interface Runner { String run(String... args) throws Exception; }

 private static boolean allowed(Session s,int owner,int d0,int clone,int d1)throws Exception{
  if(s.current()!=owner)return false;
  boolean found=false;
  for(int user:s.profiles(owner))if(user==clone)found=true;
  return found&&s.targetScreen(0)==d0&&s.targetScreen(1)==d1;
 }

 private static boolean stopGame(Runner runner,int user)throws Exception{
  String result=runner.run("/system/bin/cmd","activity","force-stop","--user",String.valueOf(user),Instances.GAME);
  return result!=null&&result.trim().isEmpty();
 }

 // This request is explicit. Do not probe, release or stop a profile.
 static int stopOwner(Session session,int[] launched,int owner,int display,Runner runner){
  if(owner<0||display<=0||launched==null||launched.length==0||launched[0]!=owner)return 0;
  for(int i=1;i<launched.length;i++)if(launched[i]==owner)return 0;
  try{
   if(session.current()!=owner||session.targetScreen(0)!=display||!stopGame(runner,owner))return 0;
   launched[0]=-1;
   return 1;
  }catch(InterruptedException e){Thread.currentThread().interrupt();return 0;}
  catch(Exception unavailable){return 0;}
 }

 // Bit 0 = owner, bit 1 = task clone. A failure never authorizes another package or user.
 static int stop(Session session,int[] launched,int owner,int d0,int clone,int d1,Runner runner){
  if(owner<0||clone<=0||owner==clone||d0<=0||d1<=0||d0==d1||
     launched==null||launched.length<2||launched[0]!=owner||launched[1]!=clone)return 0;
  for(int i=2;i<launched.length;i++)if(launched[i]==owner||launched[i]==clone)return 0;
  int mask=0;
  for(int i=0;i<2;i++){
   // User or profile state can change while the first system command is in flight.
   try{
    if(!allowed(session,owner,d0,clone,d1))break;
   }catch(InterruptedException e){Thread.currentThread().interrupt();break;}
   catch(Exception unavailable){break;}
   try{
    if(stopGame(runner,i==0?owner:clone))mask|=1<<i;
   }catch(InterruptedException e){Thread.currentThread().interrupt();break;}
   catch(Exception failed){/* Report this side as unsuccessful in the mask. */}
  }
  for(int i=0;i<2;i++)if((mask&(1<<i))!=0)launched[i]=-1;
  return mask;
 }
}
