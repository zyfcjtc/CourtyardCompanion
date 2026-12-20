package dev.y700.duallab;

import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.*;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Only fixed HTTPS paths. The same time budget covers the index and its payload. */
final class DataChannel implements DataStore.Channel {
 static final String BASE="https://raw.githubusercontent.com/zyfcjtc/CourtyardCompanion/updates/v1/";
 static final class NetworkFailure extends IOException {
  NetworkFailure(IOException cause){super("资源请求失败",cause);}
 }
 private final UpdateDownload.Connector network;
 private final String base;
 private final LongSupplier clock;
 private final long start;
 DataChannel(long build,String channel){
  this(build,channel,url->(HttpsURLConnection)url.openConnection(),System::nanoTime);
 }
 DataChannel(long build,String channel,UpdateDownload.Connector network,LongSupplier clock){
  if(build<1||!("stable".equals(channel)||"test".equals(channel)))throw new IllegalArgumentException();
  base=BASE+(channel.equals("test")?"test/":"")+"b"+build+"/";
  this.network=network;this.clock=clock;start=clock.getAsLong();
 }
 public byte[] index()throws IOException{return get("index.cc",DataPack.MAX_INDEX,true);}
 public byte[] payload(DataPack.Index index)throws IOException{return get(index.revision+".ccdata",index.size,false);}
 private int remaining(int ceiling)throws IOException{
  long ms=40000-TimeUnit.NANOSECONDS.toMillis(clock.getAsLong()-start);
  if(Thread.currentThread().isInterrupted()||ms<=0)throw new InterruptedIOException();
  return (int)Math.min(ceiling,ms);
 }
 private byte[] get(String file,int max,boolean index)throws IOException{
  HttpsURLConnection c=null;
  try{
   remaining(8000);
   c=network.open(new URL(base+file));
   c.setInstanceFollowRedirects(false);c.setUseCaches(false);
   c.setConnectTimeout(remaining(8000));c.setReadTimeout(remaining(12000));
   c.setRequestProperty("Accept-Encoding","identity");
   c.setRequestProperty("User-Agent","CourtyardCompanion-Android");
   int status=c.getResponseCode();
   remaining(12000);
   if(index&&status==404)return null;
   if(status!=200)throw new IOException("资源请求失败");
   long length=c.getContentLengthLong();
   if(length>max||length==0||!index&&length>=0&&length!=max)throw new IOException("资源长度异常");
   byte[] bytes=new byte[max];int offset=0;
   try(InputStream input=new BufferedInputStream(c.getInputStream())){
    while(offset<max){
     c.setReadTimeout(remaining(12000));
     int read=input.read(bytes,offset,max-offset);
     if(read<0)break;
     if(read==0)throw new IOException("资源下载中断");
     offset+=read;
    }
    c.setReadTimeout(remaining(12000));
    if(input.read()!=-1||offset==0||!index&&offset!=max||length>=0&&offset!=length)throw new IOException("资源大小不符");
    remaining(12000);
   }
   return offset==max?bytes:java.util.Arrays.copyOf(bytes,offset);
  }catch(IOException e){throw new NetworkFailure(e);}
  finally{if(c!=null)c.disconnect();}
 }
}
