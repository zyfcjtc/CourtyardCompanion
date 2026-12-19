package dev.y700.duallab;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Downloads public GitHub releases into an app-private directory. No install privileges. */
final class UpdateDownload {
 static final String LATEST="https://api.github.com/repos/zyfcjtc/CourtyardCompanion/releases/latest";
 static final long MAX_BYTES=256L*1024*1024;
 private static final int MAX_JSON=512*1024,MAX_REDIRECTS=4;
 private static final String READY="ready.apk";
 private UpdateDownload(){}

 interface Progress { boolean update(long bytes,long total); }
 interface Connector { HttpsURLConnection open(URL url)throws IOException; }
 private static final Connector NETWORK=url->(HttpsURLConnection)url.openConnection();

 private static void active(long deadline)throws IOException{
  if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("更新已取消");
  if(System.nanoTime()-deadline>=0)throw new SocketTimeoutException("更新请求超时");
 }
 private static void report(Progress callback,long n,long total,long deadline)throws IOException{
  active(deadline);
  if(callback!=null&&!callback.update(n,total))throw new InterruptedIOException("下载已取消");
 }
 private static HttpsURLConnection open(Connector connector,URL url,boolean json,long offset)throws IOException{
  HttpsURLConnection c=connector.open(url);
  c.setInstanceFollowRedirects(false);
  c.setUseCaches(false);
  c.setConnectTimeout(10000);
  c.setReadTimeout(15000);
  c.setRequestProperty("User-Agent","CourtyardCompanion-Android");
  c.setRequestProperty("Accept",json?"application/vnd.github+json":"application/octet-stream");
  c.setRequestProperty("Accept-Encoding","identity");
  if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
  return c;
 }
 private static long length(HttpsURLConnection c)throws IOException{
  String encoding=c.getHeaderField("Content-Encoding");
  if(encoding!=null&&!"identity".equalsIgnoreCase(encoding.trim()))throw new IOException("响应编码异常");
  String raw=c.getHeaderField("Content-Length");
  if(raw==null)return -1;
  raw=raw.trim();
  if(!raw.matches("[0-9]{1,18}"))throw new IOException("响应长度无效");
  return Long.parseLong(raw);
 }

 static String metadata(String url)throws IOException{return metadata(url,NETWORK);}
 static String metadata(String url,Connector connector)throws IOException{
  if(!LATEST.equals(url))throw new IOException("版本查询地址无效");
  long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
  active(deadline);
  HttpsURLConnection c=open(connector,new URL(url),true,0);
  try{
   int status=c.getResponseCode();
   if(status==404)return null;
   if(status!=200)throw new IOException("版本查询失败 (HTTP "+status+")");
   long size=length(c);
   if(size>MAX_JSON)throw new IOException("版本信息过大");
   ByteArrayOutputStream data=new ByteArrayOutputStream();
   try(InputStream in=c.getInputStream()){
    byte[] buf=new byte[8192];
    for(;;){
     active(deadline);
     int n=in.read(buf,0,Math.min(buf.length,MAX_JSON-data.size()+1));
     if(n<0)break;
     if(n==0||data.size()+n>MAX_JSON)throw new IOException("版本信息长度异常");
     data.write(buf,0,n);
    }
   }
   active(deadline);
   if(data.size()==0||size>=0&&data.size()!=size)throw new EOFException("版本信息不完整");
   return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data.toByteArray())).toString();
  }finally{c.disconnect();}
 }

 private static URI destination(URI base,String value)throws IOException{
  if(value==null||value.isEmpty())throw new IOException("缺少下载地址");
  URI uri;
  try{
   URI next=new URI(value);
   uri=base==null?next:base.resolve(next);
  }catch(URISyntaxException e){throw new IOException("下载地址无效");}
  String host=uri.getHost();
  if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getRawFragment()!=null||
      !("github.com".equalsIgnoreCase(host)||"release-assets.githubusercontent.com".equalsIgnoreCase(host)||
        "objects.githubusercontent.com".equalsIgnoreCase(host))||
      !(host.equalsIgnoreCase(uri.getRawAuthority())||(host+":443").equalsIgnoreCase(uri.getRawAuthority())))
   throw new IOException("非受信任的下载地址");
  return uri;
 }

 static File fetch(File directory,String url,long size,String sha256,Progress progress)throws IOException{
  return fetch(directory,url,size,sha256,progress,NETWORK);
 }
 private static String verifiedKey(long size,String sha256)throws IOException{
  if(size<=0||size>MAX_BYTES||sha256==null||!sha256.matches("[a-fA-F0-9]{64}"))
   throw new IOException("安装包大小或校验值无效");
  return sha256.toLowerCase(Locale.ROOT);
 }

 // The installer must never restart a transfer, publish a partial or use a stale cache entry.
 static synchronized File recheck(File directory,long size,String sha256)throws IOException{
  String key=verifiedKey(size,sha256);
  try{
   if(directory==null||!Files.isDirectory(directory.toPath(),LinkOption.NOFOLLOW_LINKS))
    throw new IOException("下载目录不存在或无效");
   Path ready=local(directory.toPath(),READY);
   if(!matches(ready,size,key,System.nanoTime()+TimeUnit.MINUTES.toNanos(1)))
    throw new IOException("安装包缺失或已变化，请重新下载");
   return ready.toFile();
  }catch(SecurityException|UnsupportedOperationException e){
   throw new IOException("无法验证本地安装包",e);
  }
 }
 // Only one writer may append to a partial file or publish a new ready.apk.
 static synchronized File fetch(File directory,String url,long size,String sha256,Progress progress,Connector connector)throws IOException{
  URI uri=destination(null,url);
  String key=verifiedKey(size,sha256);
  long deadline=System.nanoTime()+TimeUnit.MINUTES.toNanos(20);
  active(deadline);
  Path root=Files.createDirectories(directory.toPath());
  if(!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))throw new IOException("下载目录无效");
  Path ready=local(root,READY),part=local(root,key+".part");
  if(matches(ready,size,key,deadline)){
   report(progress,size,size,deadline);
   return ready.toFile();
  }
  long offset=Files.exists(part)?Files.size(part):0;
  if(offset>=size&&!matches(part,size,key,deadline)){
   Files.delete(part);offset=0;
  }
  report(progress,offset,size,deadline);
  if(offset<size){
   transfer(uri,part,offset,size,progress,connector,deadline);
   if(!matches(part,size,key,deadline)){
    Files.deleteIfExists(part);
    throw new IOException("安装包校验失败，已丢弃");
   }
  }
  active(deadline);
  // The visible file is always a complete, verified package. Never copy over it.
  return Files.move(part,ready,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING).toFile();
 }

 private static Path local(Path parent,String name)throws IOException{
  Path p=parent.resolve(name);
  if(Files.exists(p,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
   throw new IOException("下载文件路径无效");
  return p;
 }
 private static boolean matches(Path path,long size,String key,long deadline)throws IOException{
  if(!Files.exists(path)||Files.size(path)!=size)return false;
  MessageDigest digest;
  try{digest=MessageDigest.getInstance("SHA-256");}
  catch(NoSuchAlgorithmException e){throw new IOException(e);}
  byte[] expected=new byte[32];
  for(int i=0;i<expected.length;i++)expected[i]=(byte)Integer.parseInt(key.substring(i*2,i*2+2),16);
  try(InputStream in=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)){
   byte[] buf=new byte[65536];
   for(int n;(n=in.read(buf))!=-1;){
    active(deadline);
    if(n<=0||n>size)return false;
    size-=n;digest.update(buf,0,n);
   }
  }
  active(deadline);
  return size==0&&MessageDigest.isEqual(expected,digest.digest());
 }

 private static void transfer(URI uri,Path part,long offset,long size,Progress callback,Connector connector,long deadline)throws IOException{
  for(int redirects=0;;redirects++){
   active(deadline);
   HttpsURLConnection c=open(connector,uri.toURL(),false,offset);
   try{
    int status=c.getResponseCode();
    if(status==301||status==302||status==303||status==307||status==308){
     if(redirects>=MAX_REDIRECTS)throw new IOException("下载重定向过多");
     uri=destination(uri,c.getHeaderField("Location"));continue;
    }
    String range=c.getHeaderField("Content-Range");
    if(status==206){
     String expected="bytes "+offset+"-"+(size-1)+"/"+size;
     if(offset==0||!expected.equalsIgnoreCase(range))throw new IOException("续传范围不符");
    }else if(status==200){
     if(range!=null)throw new IOException("下载范围异常");
     offset=0;
    }else throw new IOException("下载失败 (HTTP "+status+")");
    long declared=length(c);
    if(declared>=0&&declared!=size-offset)throw new IOException("安装包长度不符");
    report(callback,offset,size,deadline);
    try(InputStream in=c.getInputStream()){
     save(in,part,offset,size,callback,deadline);
    }
    return;
   }finally{c.disconnect();}
  }
 }

 private static void save(InputStream in,Path path,long offset,long total,Progress callback,long deadline)throws IOException{
  try(FileChannel channel=FileChannel.open(path,StandardOpenOption.CREATE,StandardOpenOption.WRITE,
      offset>0?StandardOpenOption.APPEND:StandardOpenOption.TRUNCATE_EXISTING,LinkOption.NOFOLLOW_LINKS)){
   if(channel.size()!=offset)throw new IOException("断点已变化");
   OutputStream out=Channels.newOutputStream(channel);
   byte[] buf=new byte[65536];
   long done=offset;
   for(;;){
    active(deadline);
    int n=in.read(buf,0,(int)Math.min(buf.length,total-done+1));
    if(n<0){
     if(done!=total)throw new EOFException("下载中断，可继续下载");
     channel.force(true);return;
    }
    if(n==0)throw new IOException("下载未收到数据");
    if(n>total-done)break;
    out.write(buf,0,n);done+=n;
    report(callback,done,total,deadline);
   }
  }
  Files.deleteIfExists(path);
  throw new IOException("安装包超出预期大小");
 }
}
