package dev.y700.duallab;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;

/** Host JVM only. No Android input binary, game, display, or shell is invoked. */
public final class BridgeCommandTest {
 private static final String WRAPPER="#!/system/bin/sh\ncmd input \"$@\"\n";
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}

 private static void routing(Path dir)throws Exception{
  File input=dir.resolve("input").toFile(),cmd=dir.resolve("cmd").toFile();
  Files.write(input.toPath(),WRAPPER.getBytes(StandardCharsets.US_ASCII));
  Files.createFile(cmd.toPath());
  check(input.setExecutable(true)&&cmd.setExecutable(true),"executable fixtures");
  check(BridgeCommand.forwards(input,cmd),"stock Android launcher");
  for(String changed:new String[]{WRAPPER.replace("input","other"),WRAPPER+" ",WRAPPER.trim(),WRAPPER.replace("\n","\r\n")}){
   Files.write(input.toPath(),changed.getBytes(StandardCharsets.US_ASCII));
   check(!BridgeCommand.forwards(input,cmd),"do not bypass a customized launcher");
  }
  Files.write(input.toPath(),WRAPPER.getBytes(StandardCharsets.US_ASCII));
  check(cmd.setExecutable(false,false)&&!BridgeCommand.forwards(input,cmd),"cmd unavailable");
  check(cmd.setExecutable(true)&&input.setExecutable(false,false)&&!BridgeCommand.forwards(input,cmd),"input disabled");
  Files.delete(input.toPath());
  check(!BridgeCommand.forwards(input,cmd),"input missing");
  String[] tap={BridgeCommand.INPUT,"-d","52","tap","332","456"};
  check(Arrays.equals(BridgeCommand.route(true,tap),
    new String[]{BridgeCommand.CMD,"input","-d","52","tap","332","456"}),"exact display and target");
  check(BridgeCommand.route(false,tap)==tap&&tap[0].equals(BridgeCommand.INPUT),"preserve original command");
  String[] other={BridgeCommand.CMD,"activity","get-current-user"};
  check(BridgeCommand.route(true,other)==other,"leave other commands alone");
 }

 private static String[] command(Path dir,String mode){
  return new String[]{System.getProperty("java.home")+"/bin/java","-Xmx24m","-cp",
    System.getProperty("java.class.path"),BridgeCommandTest.class.getName(),dir.toString(),mode};
 }

 // Each invocation appends one byte. The lock also verifies that a timed-out
 // child has actually exited, without requiring Java 9 ProcessHandle.
 private static void child(Path dir,String mode)throws Exception{
  try(FileChannel log=FileChannel.open(dir.resolve(mode),StandardOpenOption.CREATE,
        StandardOpenOption.WRITE,StandardOpenOption.APPEND);FileLock lock=log.lock()){
   log.write(ByteBuffer.wrap(new byte[]{1}));
   switch(mode){
    case "large":case "overflow":
     byte[] block=new byte[8192];Arrays.fill(block,(byte)'x');
     for(int i=0;i<32;i++)(i<16?System.out:System.err).write(block);
     if(mode.equals("large"))return;
     System.err.print("x");System.err.flush();
     Thread.sleep(15000);return;
    case "error":System.err.println("Error: rejected");return;
    case "exception":System.out.println("java.lang.IllegalStateException");return;
    case "exit":System.exit(4);return;
    case "sleep":Thread.sleep(15000);return;
    case "forward":
     // Parent exits, grandchild keeps both output pipes open.
     new ProcessBuilder(command(dir,"linger")).inheritIO().start();return;
    case "linger":case "busy1":case "busy2":
     Path stop=dir.resolve(mode.equals("linger")?"stop":"release");
     for(int i=0;i<500&&!Files.exists(stop);i++)Thread.sleep(20);
     return;
    default:
     if(System.in.read()!=-1)throw new IOException("stdin must be closed");
     System.out.write("庭院\n".getBytes(StandardCharsets.UTF_8));System.out.flush();
     System.err.print("ok");System.err.flush();
   }
  }
 }
 private static void once(Path dir,String mode)throws Exception{
  Path stamp=dir.resolve(mode);
  check(Files.size(stamp)==1,"command sent more than once: "+mode);
  try(FileChannel pipe=FileChannel.open(stamp,StandardOpenOption.WRITE)){
   for(int i=0;i<200;i++){
    try(FileLock lock=pipe.tryLock()){if(lock!=null)return;}
    Thread.sleep(10);
   }
  }
  throw new AssertionError("child still running: "+mode);
 }
 private static void ready(Path dir,String mode)throws Exception{
  Path file=dir.resolve(mode);
  for(int i=0;i<300;i++){
   if(Files.exists(file)&&Files.size(file)>0)return;
   Thread.sleep(10);
  }
  throw new AssertionError("child did not start: "+mode);
 }
 private static void fails(Path dir,String mode,long ms,boolean timeout)throws Exception{
  try{
   BridgeCommand.execute(command(dir,mode),ms);
   throw new AssertionError("expected rejection: "+mode);
  }catch(IOException failure){
   check((failure.getCause() instanceof TimeoutException)==timeout,"wrong failure: "+mode+" "+failure);
  }
 }
 private static void ok(Path dir,String mode)throws Exception{
  check("庭院\nok".equals(BridgeCommand.execute(command(dir,mode),2000)),"UTF-8, merged stderr, EOF");
  once(dir,mode);
 }
 private static void saturation(Path dir)throws Exception{
  ExecutorService callers=Executors.newFixedThreadPool(2);
  try{
   Future<String> first=callers.submit(()->BridgeCommand.execute(command(dir,"busy1"),8000));
   Future<String> second=callers.submit(()->BridgeCommand.execute(command(dir,"busy2"),8000));
   try{
    ready(dir,"busy1");ready(dir,"busy2");
    fails(dir,"unwanted",1000,false);
    check(!Files.exists(dir.resolve("unwanted")),"full reader pool must reject before dispatch");
   }finally{Files.createFile(dir.resolve("release"));}
   first.get(4,TimeUnit.SECONDS);second.get(4,TimeUnit.SECONDS);
   once(dir,"busy1");once(dir,"busy2");
  }finally{callers.shutdownNow();}
 }
 private static void run(Path dir)throws Exception{
  routing(dir);
  fails(dir,"expired",0,false);
  check(!Files.exists(dir.resolve("expired")),"zero budget must reject before dispatch");
  for(int i=0;i<3;i++){
   try{BridgeCommand.execute(new String[]{dir.resolve("missing").toString()},1000);throw new AssertionError();}
   catch(IOException expected){}
  }
  saturation(dir); // No leaked slots after launch failure.
  ok(dir,"read");
  check(BridgeCommand.execute(command(dir,"large"),5000).length()==262144,"drain before wait");
  once(dir,"large");
  for(String mode:new String[]{"overflow","exit","error","exception"}){
   fails(dir,mode,5000,false);once(dir,mode);
  }
  fails(dir,"sleep",1200,true);
  ok(dir,"afterTimeout");once(dir,"sleep");
  try{
   fails(dir,"forward",1200,true);ready(dir,"linger");
   ok(dir,"afterForward");ok(dir,"again");
   once(dir,"forward");
  }finally{Files.createFile(dir.resolve("stop"));}
  once(dir,"linger");
 }
 public static void main(String[] args)throws Exception{
  if(args.length>0){child(Paths.get(args[0]),args[1]);return;}
  Path dir=Files.createTempDirectory("bridge-test-");
  try{run(dir);}
  finally{
   try(DirectoryStream<Path> files=Files.newDirectoryStream(dir)){
    for(Path f:files)Files.delete(f);
   }
   Files.delete(dir);
  }
  System.out.println("BridgeCommand: routing, one-shot dispatch, pipe limits, timeouts and recovery passed");
 }
}
