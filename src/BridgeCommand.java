package dev.y700.duallab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.*;

/** The bridge serializes dispatch. Only reading and reaping run on the helper thread. */
final class BridgeCommand {
 static final String INPUT="/system/bin/input",CMD="/system/bin/cmd";
 private static final byte[] WRAPPER="#!/system/bin/sh\ncmd input \"$@\"\n".getBytes(StandardCharsets.US_ASCII);
 // One reserve reader covers a pipe inherited by a child of a timed-out command.
 // Reserve capacity *before* dispatch. A wedged pipe never queues another input.
 private static final Semaphore slots=new Semaphore(2);
 private static final ExecutorService readers=Executors.newCachedThreadPool(
   r->{Thread t=new Thread(r,"Bridge-output");t.setDaemon(true);return t;});
 // A customized launcher may do more than forward its arguments. Leave it alone.
 static boolean forwards(File input,File cmd){
  try{
   if(!cmd.canExecute()||!input.canExecute()||input.length()!=WRAPPER.length)return false;
   try(DataInputStream stream=new DataInputStream(new FileInputStream(input))){
    byte[] data=new byte[WRAPPER.length];
    stream.readFully(data);
    return stream.read()==-1&&Arrays.equals(data,WRAPPER);
   }
  }catch(IOException|SecurityException unknown){return false;}
 }
 static String[] route(boolean direct,String[] args){
  if(!direct||!INPUT.equals(args[0]))return args;
  String[] command=new String[args.length+1];
  command[0]=CMD;command[1]="input";
  System.arraycopy(args,1,command,2,args.length-1);
  return command;
 }
 private static String collect(Process process)throws Exception{
  StringBuilder output=new StringBuilder();
  try(Reader in=new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8)){
   char[] chunk=new char[1024];
   int n;
   while((n=in.read(chunk))!=-1){
    if(output.length()+n>262144)throw new IOException("系统命令输出过长");
    output.append(chunk,0,n);
   }
  }
  int code=process.waitFor();
  String result=output.toString();
  if(code!=0||result.contains("Error:")||result.contains("Exception"))
   throw new IOException("系统不支持该操作或权限不足");
  return result;
 }
 static String execute(String[] args,long timeoutMs)throws Exception{
  // Start synchronously, immediately after the caller's deadline/display checks.
  // Never enqueue an input or resend it after a timeout or an ambiguous failure.
  if(timeoutMs<=0||!slots.tryAcquire())throw new IOException("系统命令未就绪");
  Process started=null;
  Future<String> result=null;
  try{
   Process p=started=new ProcessBuilder(args).redirectErrorStream(true).start();
   p.getOutputStream().close();
   result=readers.submit(()->{
    try{return collect(p);}finally{slots.release();}
   });
   return result.get(timeoutMs,TimeUnit.MILLISECONDS);
  }catch(TimeoutException timeout){
   throw new IOException("执行超时",timeout);
  }catch(ExecutionException failed){
   throw new IOException("系统命令执行失败",failed.getCause());
  }finally{
   if(result==null)slots.release();
   if(started!=null&&(result==null||!result.isDone()||started.isAlive()))started.destroyForcibly();
  }
 }
}
