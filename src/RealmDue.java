package dev.y700.duallab;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;

/** Each timer is independent. A check is confined to this plan snapshot and character. */
final class RealmDue {
 static final long WINDOW=6*3600000L;
 private static final long MAX_CARD=7*24*3600000L;
 final String planId,nonce;
 final int side;
 final boolean foster,posted;
 private final String planHash,roleHash,peerHash,portraitHash;
 private final long wallDue,elapsedDue;
 private final int boot;
 private RealmDue(String id,int side,boolean foster,String plan,String role,String peer,long wall,long elapsed,
                  int boot,String nonce,boolean posted,String portrait){
  if(!id.matches("[A-Za-z0-9_-]{1,64}")||side<0||side>1||wall<=0||elapsed<=0||boot< -1||
     !plan.matches("[A-Za-z0-9_-]{43}")||!role.matches("[A-Za-z0-9_-]{43}")||
     peer!=null&&(!peer.matches("[A-Za-z0-9_-]{43}")||peer.equals(role))||
     portrait!=null&&(!foster||!portrait.matches("[A-Za-z0-9_-]{43}"))||
     !UUID.fromString(nonce).toString().equals(nonce))throw new IllegalArgumentException();
  planId=id;this.side=side;this.foster=foster;planHash=plan;roleHash=role;peerHash=peer;portraitHash=portrait;
  wallDue=wall;elapsedDue=elapsed;this.boot=boot;this.nonce=nonce;this.posted=posted;
 }
 private static String digest(String s){
  try{
   byte[] bytes=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
   return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
 }
 // A card notification also starts fostering if the plan enables both.
 private static boolean needsPeer(RealmOptions.Side rule){
  return rule.foster!=null&&rule.target!=RealmOptions.FRIENDS;
 }
 static RealmDue create(RunPlan p,int side,String nickname,boolean foster,long ms,long wall,long elapsed,int boot){
  return create(p,side,nickname,null,foster,ms,wall,elapsed,boot);
 }
 static RealmDue create(RunPlan p,int side,String nickname,String peer,boolean foster,long ms,long wall,long elapsed,int boot){
  if(p==null||nickname==null||nickname.trim().isEmpty()||ms<=0||ms>(foster?WINDOW:MAX_CARD)||
     wall<=0||elapsed<0)throw new IllegalArgumentException();
  RealmOptions.Side rule=p.realm.side(side);
  if(!p.realm.remind(side)||(foster?rule.foster:rule.card)==null)throw new IllegalArgumentException();
  boolean paired=needsPeer(rule);
  if(paired&&(peer==null||peer.trim().isEmpty()))throw new IllegalArgumentException();
  return new RealmDue(p.id,side,foster,digest(p.encode()),digest(nickname),paired?digest(peer):null,
       wall+ms,elapsed+ms,boot,UUID.randomUUID().toString(),false,null);
 }
 boolean matchesPlan(RunPlan p){return p!=null&&planId.equals(p.id)&&planHash.equals(digest(p.encode()));}
 boolean authorizes(RunPlan p){
  if(!posted||!matchesPlan(p)||(p.dailyMask()&(1<<side))==0||!p.realm.remind(side))return false;
  RealmOptions.Side rules=p.realm.side(side);
  // A legacy timer lacking a partner must never authorize a paired visit.
  return (foster?rules.foster:rules.card)!=null&&needsPeer(rules)==(peerHash!=null);
 }
 String title(){return Battle.SIDES[side]+"结界检查";}
 boolean matchesRole(String nickname){return nickname!=null&&roleHash.equals(digest(nickname));}
 boolean matchesPeer(String nickname){return peerHash==null||nickname!=null&&peerHash.equals(digest(nickname));}
 static String key(String id,int side,boolean foster){return id+"."+side+"."+(foster?"f":"c");}
 String key(){return key(planId,side,foster);}
 // Elapsed time includes sleep, and is stable across changes to the wall clock.
 long remaining(long wall,long elapsed,int boot){
  return boot>=0&&boot==this.boot?elapsedDue-elapsed:wallDue-wall;
 }
 boolean expired(long left){return left<=-WINDOW||left>(foster?WINDOW:MAX_CARD);}
 private boolean due(String token,long left){return !expired(left)&&left<=0&&nonce.equals(token);}
 boolean ready(String token,long left){return !posted&&due(token,left);}
 boolean canRenew(String token,long left){return posted&&due(token,left);}
 // RealmVision.identity includes category, level, stars and a quantized portrait.
 // Level changes during a visit. Require exact agreement on all other channels.
 private static String portrait(String id){
  return id==null||id.length()!=3+6*5*3?null:digest(id.charAt(0)+id.substring(2));
 }
 boolean hasPortrait(){return portraitHash!=null;}
 boolean matchesPortrait(String id){return hasPortrait()&&portraitHash.equals(portrait(id));}
 boolean sameAccount(RealmDue other){
  return other!=null&&side==other.side&&planId.equals(other.planId)&&planHash.equals(other.planHash)&&
    roleHash.equals(other.roleHash)&&java.util.Objects.equals(peerHash,other.peerHash);
 }
 RealmDue bindPortrait(String id,RealmDue prior){
  // Keep prior evidence only when refreshing the same countdown (OCR rounds to seconds).
  String hash=portrait(id);
  if(id==null&&sameAccount(prior)&&Math.abs(prior.remaining(wallDue,elapsedDue,boot))<=3000)
   hash=prior.portraitHash;
  return hash==null?this:copy(nonce,posted,hash);
 }
 RealmDue delivered(){return copy(nonce,true,portraitHash);}
 RealmDue retry(){return copy(UUID.randomUUID().toString(),posted,portraitHash);}
 RealmDue rearm(){return copy(UUID.randomUUID().toString(),false,portraitHash);}
 private RealmDue copy(String token,boolean delivered,String portrait){
  return new RealmDue(planId,side,foster,planHash,roleHash,peerHash,wallDue,elapsedDue,boot,token,delivered,portrait);
 }

 String encode(){
  int version=hasPortrait()?3:peerHash==null?1:2;
  String record=version+"|"+planId+"|"+side+"|"+(foster?1:0)+"|"+planHash+"|"+roleHash+"|"+wallDue+
    "|"+elapsedDue+"|"+boot+"|"+nonce+"|"+(posted?1:0);
  if(version>=2)record+="|"+(peerHash==null?"":peerHash);
  return hasPortrait()?record+"|"+portraitHash:record;
 }
 static RealmDue decode(String encoded){
  if(encoded==null||encoded.length()>350)return null;
  String[] p=encoded.split("\\|",-1);
  if(p.length<11||p.length>13)return null;
  try{
   RealmDue value=new RealmDue(p[1],Integer.parseInt(p[2]),p[3].equals("1"),p[4],p[5],p.length>=12&&!p[11].isEmpty()?p[11]:null,
     Long.parseLong(p[6]),Long.parseLong(p[7]),Integer.parseInt(p[8]),p[9],p[10].equals("1"),p.length==13?p[12]:null);
   return encoded.equals(value.encode())?value:null;
  }catch(IllegalArgumentException corrupt){return null;}
 }
}
