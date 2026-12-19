package dev.y700.duallab;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Runs entirely in a temporary directory, without a network or Android device. */
public final class UpdateDownloadTest {
 static final String URL_="https://github.com/zyfcjtc/CourtyardCompanion/releases/download/v1/assistant.apk";
 static final String CDN="https://release-assets.githubusercontent.com/assets/v1?token=opaque";
 static final String API=UpdateDownload.LATEST;
 static final byte[] APK=bytes("abcdefgh");
 static Path root,part,ready;
 static String hash;
 static int checks;
 static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
 static void check(boolean ok){
  if(!ok)throw new AssertionError("UpdateDownload check "+(checks+1));checks++;
 }
 static String digest(byte[] data)throws Exception{
  StringBuilder s=new StringBuilder();
  for(byte b:MessageDigest.getInstance("SHA-256").digest(data))s.append(String.format(Locale.ROOT,"%02x",b));
  return s.toString();
 }
 interface Attempt {void run()throws IOException;}
 static IOException fail(Attempt attempt){
  try{attempt.run();throw new AssertionError("unsafe success");}
  catch(IOException expected){checks++;return expected;}
 }
 static final class Reply extends HttpsURLConnection {
  final Map<String,String> headers=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
  InputStream body;
  final int code;
  boolean closed;
  Reply(int status,String text)throws IOException{
   super(new URL(URL_));code=status;body=new ByteArrayInputStream(bytes(text));
  }
  Reply header(String field,String value){headers.put(field,value);return this;}
  @Override public String getHeaderField(String key){return headers.get(key);}
  @Override public int getResponseCode(){
   check(!getInstanceFollowRedirects()&&!getUseCaches());
   check(getConnectTimeout()>0&&getReadTimeout()>0&&getConnectTimeout()<=15000&&getReadTimeout()<=20000);
   check("identity".equals(getRequestProperty("Accept-Encoding")));
   check(getRequestProperty("Authorization")==null&&getRequestProperty("User-Agent")!=null);
   return code;
  }
  @Override public InputStream getInputStream(){return body;}
  @Override public void connect(){}
  @Override public void disconnect(){closed=true;}
  @Override public boolean usingProxy(){return false;}
  @Override public String getCipherSuite(){return null;}
  @Override public Certificate[] getLocalCertificates(){return null;}
  @Override public Certificate[] getServerCertificates(){return null;}
 }
 static final class Server implements UpdateDownload.Connector {
  final Reply[] replies;
  final List<String> urls=new ArrayList<>();
  Server(Reply... responses){replies=responses;}
  @Override public HttpsURLConnection open(URL target){
   if(urls.size()==replies.length)throw new AssertionError("unexpected request");
   urls.add(target.toString());return replies[urls.size()-1];
  }
  void finished(){check(urls.size()==replies.length);for(Reply r:replies)check(r.closed);}
 }
 static File get(Server s,UpdateDownload.Progress p)throws IOException{
  return UpdateDownload.fetch(root.toFile(),URL_,APK.length,hash,p,s);
 }
 static String meta(Reply r)throws IOException{return UpdateDownload.metadata(API,new Server(r));}

 static void metadata()throws Exception{
  check(meta(new Reply(404,"ignored"))==null);
  check("中文".equals(meta(new Reply(200,"中文").header("Content-Length","6"))));
  fail(()->UpdateDownload.metadata(API+"?proxy",new Server()));
  fail(()->UpdateDownload.metadata(URL_,new Server()));
  fail(()->meta(new Reply(302,"").header("Location",API)));
  fail(()->meta(new Reply(403,"denied")));
  fail(()->meta(new Reply(200,"{}").header("Content-Length","5")));
  fail(()->meta(new Reply(200,"{}").header("Content-Length","524289")));
  fail(()->meta(new Reply(200,"{}").header("Content-Encoding","gzip")));
  Reply invalid=new Reply(200,"");invalid.body=new ByteArrayInputStream(new byte[]{-1});
  fail(()->meta(invalid));
  Reply limit=new Reply(200,"");limit.body=new ByteArrayInputStream(new byte[524288]);
  check(meta(limit).length()==524288&&limit.closed);
  Reply huge=new Reply(200,"");huge.body=new ByteArrayInputStream(new byte[524289]);
  fail(()->meta(huge));check(huge.closed);
 }
 static void addresses()throws Exception{
  Server offline=new Server();
  for(String bad:new String[]{"http://github.com/x","https://github.com.evil/x","https://evil@github.com/x",
      "https://github.com@evil/x","https://api.github.com/x","https://github.com:9443/x","file:///x",
      "https://github.com/x#host","https://github.com\\@evil/x","//example.com/x",null}){
   fail(()->UpdateDownload.fetch(root.toFile(),bad,8,hash,null,offline));
   if(bad!=null)fail(()->get(new Server(new Reply(302,"").header("Location",bad)),null));
  }
  for(long bad:new long[]{-1,0,UpdateDownload.MAX_BYTES+1,Long.MAX_VALUE})
   fail(()->UpdateDownload.fetch(root.toFile(),URL_,bad,hash,null,offline));
  for(String bad:new String[]{null,hash+"a",hash.substring(1),"../a","z"+hash.substring(1)})
   fail(()->UpdateDownload.fetch(root.toFile(),URL_,8,bad,null,offline));
  Reply loop=new Reply(307,"").header("Location","/other");
  fail(()->get(new Server(loop,loop,loop,loop,loop),null));
  fail(()->get(new Server(new Reply(302,"")),null));
  check(!Files.exists(part)&&!Files.exists(ready));
 }
 static void resume()throws Exception{
  Reply shortBody=new Reply(200,"abc").header("Content-Length","8");
  check(fail(()->get(new Server(shortBody),null)) instanceof EOFException);
  check(shortBody.closed&&Arrays.equals(bytes("abc"),Files.readAllBytes(part))&&!Files.exists(ready));
  Reply first=new Reply(302,"").header("Location",CDN);
  Reply second=new Reply(307,"").header("Location","https://objects.githubusercontent.com/a");
  Reply ok=new Reply(206,"defgh").header("Content-Length","5").header("Content-Range","bytes 3-7/8");
  Server s=new Server(first,second,ok);
  List<Long> progress=new ArrayList<>();
  check(get(s,(n,total)->{check(total==8);progress.add(n);return true;}).equals(ready.toFile()));
  s.finished();check(s.urls.equals(Arrays.asList(URL_,CDN,"https://objects.githubusercontent.com/a")));
  for(Reply r:s.replies)check("bytes=3-".equals(r.getRequestProperty("Range")));
  check(progress.get(0)==3&&progress.get(progress.size()-1)==8);
  check(!Files.exists(part)&&Arrays.equals(Files.readAllBytes(ready),APK));
  check(get(new Server(),null).equals(ready.toFile()));
  Files.write(ready,bytes("00000000"));
  Files.write(part,bytes("xxx"));
  Reply restart=new Reply(200,"abcdefgh").header("Content-Length","8");
  get(new Server(restart),null);
  check("bytes=3-".equals(restart.getRequestProperty("Range")));
  check(Arrays.equals(Files.readAllBytes(ready),APK)&&!Files.exists(part));
  Files.delete(ready);
 }
 static void errors()throws Exception{
  Files.write(part,bytes("abc"));
  for(String bad:new String[]{"bytes 0-7/8","bytes 3-7/9","bytes 3-4/8","bytes 3-8/8","bytes 3-7/*","x",null}){
   Reply r=new Reply(206,"defgh").header("Content-Range",bad);
   fail(()->get(new Server(r),null));
   check(r.closed&&Arrays.equals(Files.readAllBytes(part),bytes("abc"))&&!Files.exists(ready));
  }
  fail(()->get(new Server(new Reply(206,"defgh").header("Content-Range","bytes 3-7/8").header("Content-Length","4")),null));
  fail(()->get(new Server(new Reply(200,"abcdefgh").header("Content-Length","8x")),null));
  fail(()->get(new Server(new Reply(200,"abcdefgh").header("Content-Encoding","gzip")),null));
  fail(()->get(new Server(new Reply(200,"abcdefgh").header("Content-Range","bytes 0-7/8")),null));
  fail(()->get(new Server(new Reply(503,"error")),null));
  check(Arrays.equals(Files.readAllBytes(part),bytes("abc")));
  fail(()->get(new Server(new Reply(206,"defgx").header("Content-Range","bytes 3-7/8")),null));
  check(!Files.exists(part)&&!Files.exists(ready));
  fail(()->get(new Server(new Reply(200,"abcdefgh!")),null));
  check(!Files.exists(part)&&!Files.exists(ready));
  fail(()->get(new Server(new Reply(206,"abcdefgh").header("Content-Range","bytes 0-7/8")),null));
  Files.write(part,bytes("0123456789"));
  Reply clean=new Reply(200,"abcdefgh");
  get(new Server(clean),null);check(clean.getRequestProperty("Range")==null);
  byte[] old=Files.readAllBytes(ready);
  String other=digest(bytes("ijklmnop"));
  Path pending=root.resolve(other+".part");
  fail(()->UpdateDownload.fetch(root.toFile(),URL_,8,other,null,new Server(new Reply(200,"ijkl"))));
  check(Arrays.equals(old,Files.readAllBytes(ready))&&Files.size(pending)==4);
  check(get(new Server(),null).equals(ready.toFile()));
  Files.delete(pending);Files.delete(ready);
 }
 static void cancel()throws Exception{
  check(fail(()->get(new Server(),(n,t)->false)) instanceof InterruptedIOException);
  byte[] data=new byte[200000];Arrays.fill(data,(byte)5);String sha=digest(data);
  Path pending=root.resolve(sha+".part");
  Reply initial=new Reply(200,"");initial.body=new ByteArrayInputStream(data);
  check(fail(()->UpdateDownload.fetch(root.toFile(),URL_,data.length,sha,(n,t)->n==0,new Server(initial))) instanceof InterruptedIOException);
  int offset=(int)Files.size(pending);check(offset>0&&offset<data.length&&initial.closed&&!Files.exists(ready));
  Reply tail=new Reply(206,"").header("Content-Range","bytes "+offset+"-199999/200000");
  tail.body=new ByteArrayInputStream(Arrays.copyOfRange(data,offset,data.length));
  UpdateDownload.fetch(root.toFile(),URL_,data.length,sha.toUpperCase(Locale.ROOT),null,new Server(tail));
  check(Arrays.equals(data,Files.readAllBytes(ready))&&!Files.exists(pending));
  Files.delete(ready);
  fail(()->get(new Server(new Reply(200,"abcdefgh")),(n,t)->n<t));
  check(Files.size(part)==8&&!Files.exists(ready));
  check(get(new Server(),null).equals(ready.toFile())&&!Files.exists(part));
  Files.delete(ready);
  Files.createSymbolicLink(part,root.resolve("outside"));
  fail(()->get(new Server(),null));check(!Files.exists(root.resolve("outside")));
  Files.delete(part);
 }
 static void recheck()throws Exception{
  File dir=root.toFile();
  File missing=root.resolve("missing").toFile();
  fail(()->UpdateDownload.recheck(null,8,hash));
  fail(()->UpdateDownload.recheck(missing,8,hash));
  check(!missing.exists());
  Files.write(part,APK);
  fail(()->UpdateDownload.recheck(dir,8,hash));
  check(Files.exists(part)&&!Files.exists(ready));
  Files.createSymbolicLink(ready,part);
  fail(()->UpdateDownload.recheck(dir,8,hash));
  Files.delete(ready);
  Files.write(ready,bytes("abc"));
  fail(()->UpdateDownload.recheck(dir,8,hash));
  Files.write(ready,bytes("abcdefgh!"));
  fail(()->UpdateDownload.recheck(dir,8,hash));
  Files.write(ready,bytes("ABCDefgh"));
  fail(()->UpdateDownload.recheck(dir,8,hash));
  check(Arrays.equals(Files.readAllBytes(ready),bytes("ABCDefgh")));
  Files.write(ready,APK);
  for(String bad:new String[]{null,"",hash+"x","../x"})fail(()->UpdateDownload.recheck(dir,8,bad));
  for(long bad:new long[]{0,1,-1,UpdateDownload.MAX_BYTES+1})fail(()->UpdateDownload.recheck(dir,bad,hash));
  check(UpdateDownload.recheck(dir,8,hash.toUpperCase(Locale.ROOT)).equals(ready.toFile()));
  Path alias=root.resolve("alias");
  Files.createSymbolicLink(alias,root);
  fail(()->UpdateDownload.recheck(alias.toFile(),8,hash));
  Files.delete(alias);
  Files.delete(ready);
  fail(()->UpdateDownload.recheck(dir,8,hash));
  check(Arrays.equals(Files.readAllBytes(part),APK)&&!Files.exists(ready));
 }
 public static void main(String[] args)throws Exception{
  root=Files.createTempDirectory("update-test");hash=digest(APK);
  part=root.resolve(hash+".part");ready=root.resolve("ready.apk");
  try{
   metadata();addresses();resume();errors();cancel();recheck();
   System.out.println("UpdateDownload: "+checks+" checks passed");
  }finally{
   try(DirectoryStream<Path> files=Files.newDirectoryStream(root)){
    for(Path p:files)Files.delete(p);
   }
   Files.delete(root);
  }
 }
}
