package dev.y700.duallab;

import java.io.IOException;
import java.util.function.Consumer;
import static dev.y700.duallab.UpdateRelease.*;

public final class UpdateReleaseTest {
 private static final String URL="https://github.com/zyfcjtc/CourtyardCompanion/releases/";
 private static final String API="https://api.github.com/repos/zyfcjtc/CourtyardCompanion/releases/";
 private static final String FILE="CourtyardCompanion-full.apk";
 private static final String HASH="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
 private static int count;
 private static void check(boolean ok){
  if(!ok)throw new AssertionError("release check "+count);
  count++;
 }
 private static Asset apk(){
  Asset a=new Asset();
  a.name=FILE;a.url=URL+"download/v0.10.1/"+FILE;a.api=API+"assets/123";
  a.digest="sha256:"+HASH;a.state="uploaded";a.size=27_900_000L;
  return a;
 }
 private static Metadata release(){
  Metadata m=new Metadata();
  m.tag="v0.10.1";m.draft=false;m.prerelease=false;
  m.api=API+"321";m.page=URL+"tag/"+m.tag;m.body="修复\r\n新功能";
  m.assets.add(apk());
  return m;
 }
 private static void bad(Consumer<Metadata> edit)throws Exception{
  Metadata m=release();edit.accept(m);
  try{select(m,"0.9.9");throw new AssertionError("accepted invalid release "+count);}
  catch(IOException expected){count++;}
 }
 private static void reject(Consumer<Asset> edit)throws Exception{
  bad(m->edit.accept(m.assets.get(0)));
 }
 public static void main(String[] args)throws Exception{
  check(newer("1.10.0","1.9.9")&&newer("1.0.0","0.100.100"));
  check(newer("1.2.10","1.2.9")&&!newer("1.2.3","1.2.3")&&!newer("1.2.3","2.0.0"));
  for(String s:new String[]{null,"","v1.2.3","1.2","1.2.3.4","11.2.3 ","1.02.03","-1.0.0",
      "1.2.3-rc2","1.2.3+stable","214748364800000.2.3","9/0/1","2.0.0\n","２.0.0"}){
   check(!newer(s,"0.0.0")&&!newer("99.0.0",s));
   bad(m->m.tag=s);
  }
  long now=1_800_000_000_000L;
  check(due(now,0)&&due(now,-1)&&due(now,now+1));
  check(!due(now,now)&&!due(now,now-86_399_999L)&&due(now,now-86_400_000L));
  check(!due(-1,0)&&!due(0,0));
  check(select(null,"0.9.9")==null);
  Metadata m=release();m.assets.clear();
  check(select(m,"1.0.0")==null&&select(m,"0.10.1")==null);
  m.draft=true;check(select(m,"0.9.9")==null);
  m.draft=false;m.prerelease=true;check(select(m,"0.9.9")==null);
  bad(r->r.draft=null);bad(r->r.prerelease=null);bad(r->r.tag="0.10.1");
  bad(r->r.page=URL+"tag/v0.10.2");bad(r->r.api=API.replace("zyfcjtc","other")+"123");
  bad(r->r.assets.clear());bad(r->r.assets.add(apk()));
  bad(r->{Asset a=apk();a.name="courtyardcompanion-full.apk";a.state="starter";r.assets.add(a);});
  reject(a->a.state="starter");reject(a->a.state=null);
  reject(a->a.name=null);reject(a->a.name="source.zip");
  reject(a->a.api=API+"assets/1/extra");reject(a->a.api=API+"123");
  for(long n:new long[]{0,-1,100,256L*1024*1024+1,Long.MAX_VALUE})reject(a->a.size=n);
  for(String s:new String[]{null,HASH,"sha1:"+HASH,"sha256:"+HASH+"0","sha256:"+HASH.substring(1),
     "sha256:"+HASH.replace('f','g')})reject(a->a.digest=s);
  String good=apk().url;
  for(String s:new String[]{null,"",good.replace("https:","http:"),good.replace("github.com","github.com@elsewhere"),
      good.replace("github.com","github.com.example"),good.replace("zyfcjtc","other"),good.replace("v0.10.1","v0.10.2"),
      good.replace(FILE,"other.apk"),good+"?x=1",good+"#file",good.replace(FILE,"../"+FILE)})reject(a->a.url=s);
  m=release();m.assets.add(0,new Asset());m.assets.get(1).digest="sha256:"+HASH.toUpperCase(java.util.Locale.ROOT);
  UpdateRelease result=select(m,"0.9.9");
  check(result.version.equals("0.10.1")&&result.notes.equals("修复\n新功能")&&result.url.equals(good));
  check(result.size==27_900_000L&&result.sha256.equals(HASH));
  m.body=null;check(select(m,"0.9.9").notes.isEmpty());
  m.body="a\u202eb\u0001c";check(select(m,"0.9.9").notes.equals("abc"));
  m.body=new String(new char[1198]).replace('\0','A')+"🐰尾部";
  String text=select(m,"0.9.9").notes;
  check(text.length()<=1200&&text.endsWith("…")&&!Character.isSurrogate(text.charAt(text.length()-2)));
  System.out.println("UpdateRelease: "+count+" checks passed");
 }
}
