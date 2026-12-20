package dev.y700.duallab;

import java.io.*;
import java.util.concurrent.TimeUnit;
import static dev.y700.duallab.UpdateDownloadTest.*;

public class DataChannelTest {
 public static void main(String[] args)throws Exception{
  Server server=new Server(new Reply(200,"header"));
  new DataChannel(6,"test",server,System::nanoTime).index();
  check(server.urls.get(0).endsWith("/v1/test/b6/index.cc"));server.finished();
  Server prod=new Server(new Reply(404,""));
  check(new DataChannel(7,"stable",prod,System::nanoTime).index()==null);
  check(prod.urls.get(0).endsWith("/v1/b7/index.cc"));prod.finished();
  for(String length:new String[]{"4","7","0","3000"}){
   Server bad=new Server(new Reply(200,"header").header("Content-Length",length));
   fail(()->new DataChannel(6,"test",bad,System::nanoTime).index());bad.finished();
  }
  long[] now={0};
  Reply slow=new Reply(200,"header");
  slow.body=new ByteArrayInputStream(bytes("header")){
   @Override public synchronized int read(byte[] out,int off,int len){
    now[0]+=TimeUnit.SECONDS.toNanos(41);return super.read(out,off,len);
   }
  };
  Server timeout=new Server(slow);
  check(fail(()->new DataChannel(6,"test",timeout,()->now[0]).index()) instanceof DataChannel.NetworkFailure);
  timeout.finished();
  System.out.println("Resource channels, lengths and timeout passed");
 }
}
