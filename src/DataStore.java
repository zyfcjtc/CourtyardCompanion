package dev.y700.duallab;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.nio.ByteBuffer;
import java.security.MessageDigest;

/** Only the resource worker writes here. A single atomic pointer publishes a validated generation. */
final class DataStore {
 interface Probe { void check(DataPack pack)throws IOException; }
 interface Channel { byte[] index()throws IOException; byte[] payload(DataPack.Index index)throws IOException; }
 private final Path dir;
 private final DataPack builtin;
 private final DataPack.Trust key;
 private final long build;
 private final Probe probe;
 private long active,previous,highest;
 private DataPack current;
 boolean recovered,temporary;
 private boolean missing;
 DataStore(Path root,DataPack builtin,DataPack.Trust key,long build,Probe probe){
  dir=root;this.builtin=builtin;this.key=key;this.build=build;this.probe=probe;
 }
 DataPack current(){return current;}
 long previous(){return previous;}
 private Path file(long rev){return dir.resolve(rev+".ccdata");}

 private static void checkInterrupt()throws InterruptedIOException{
  if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
 }
 private static final class Missing extends IOException {}
 DataPack restore()throws IOException{
  DataPack before=current;
  try{return readLocal();}
  catch(IOException|RuntimeException|Error failure){
   // A retry may fail while reading a pointer or finishing a repair. Never allow
   // the in-memory fallback to overwrite the durable selection on the next tap.
   current=before;temporary=true;previous=0;throw failure;
  }
 }
 private DataPack readLocal()throws IOException{
  checkInterrupt();
  Files.createDirectories(dir);
  recovered=temporary=missing=false;
  long[] state=pointer("state"),backup=pointer("backup"),floor=pointer("highest");
  long[] saved=state!=null?state:backup;
  highest=Math.max(highest,floor==null?0:floor[2]);
  if(saved==null){
   // Neither copy could be validated. Never reactivate a stale version by guessing.
   if(highest==0&&Files.notExists(dir.resolve("state"))&&Files.notExists(dir.resolve("backup"))
       &&Files.notExists(dir.resolve("highest"))){
    // A first download may have stopped before its first state commit.
    active=previous=0;cleanup();return current=builtin;
   }
   try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"*.ccdata")){
    for(Path p:files){
     String name=p.getFileName().toString();
     try{highest=Math.max(highest,Long.parseLong(name.substring(0,name.indexOf('.'))));}
     catch(NumberFormatException ignored){}
    }
   }
   recovered=true;commit(builtin,0,highest);return current;
  }
  active=saved[0];previous=saved[1];highest=Math.max(highest,saved[2]);
  try{
   current=load(active);
  }catch(DataPack.Incompatible upgrade){
   commit(builtin,0,highest);
   return current;
  }catch(DataPack.Invalid invalid){
   recovered=true;
   try{return rollback();}
   catch(IOException|RuntimeException failed){return transientFallback(0);}
  }catch(Missing gone){
   // Preserve the pointer until the exact missing active version can be fetched again.
   // A version intentionally rolled back by the user is never eligible for this.
   missing=state!=null;recovered=true;
   try{current=load(previous);}
   catch(DataPack.Invalid|DataPack.Incompatible|Missing invalid){current=builtin;}
   catch(IOException|RuntimeException failed){return transientFallback(0);}
   previous=0;
   if(!missing)commit(current,0,highest); // A backup alone cannot prove a genuine missing download.
   return current;
  }catch(IOException|RuntimeException failed){return transientFallback(previous);}
  checkInterrupt();
  if(state==null||!Arrays.equals(state,backup)||floor==null||floor[2]!=highest||saved[2]!=highest)
   commit(current,previous,highest);
  else cleanup();
  return current;
 }
 private DataPack transientFallback(long prior)throws IOException{
  checkInterrupt();
  temporary=recovered=true;previous=0;
  try{current=load(prior);}
  catch(IOException|RuntimeException unavailable){current=builtin;}
  checkInterrupt();
  return current;
 }
 // Missing or structurally invalid pointers can be repaired. A real read error propagates.
 private long[] pointer(String name)throws IOException{
  Path path=dir.resolve(name);
  try{
   BasicFileAttributes info=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
   if(!info.isRegularFile()||info.size()!=56)return null;
   try(DataInputStream in=new DataInputStream(Files.newInputStream(path))){
    byte[] data=new byte[24],hash=new byte[32];in.readFully(data);in.readFully(hash);
    if(!MessageDigest.isEqual(DataPack.digest(data),hash))return null;
    ByteBuffer b=ByteBuffer.wrap(data);
    long a=b.getLong(),p=b.getLong(),h=b.getLong();
    if(a<0||p<0||p>0&&p>=a||h<a)return null;
    return new long[]{a,p,h};
   }
  }catch(NoSuchFileException absent){return null;}
 }
 private DataPack load(long rev)throws IOException{
  if(rev==0)return builtin;
  Path local=file(rev);
  BasicFileAttributes info;
  try{info=Files.readAttributes(local,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);}
  catch(NoSuchFileException gone){throw new Missing();}
  if(!info.isRegularFile()||info.size()>DataPack.MAX_BYTES+DataPack.MAX_INDEX+4)
   throw new DataPack.Invalid("本机资源不完整");
  DataPack.Index meta;
  byte[] payload;
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(local)))){
   int n=in.readInt();
   if(n<1||n>DataPack.MAX_INDEX)throw new DataPack.Invalid("资源索引长度无效");
   byte[] header=new byte[n];in.readFully(header);
   meta=DataPack.verify(header,key,build);
   if(meta.revision!=rev)throw new DataPack.Invalid("资源版本不符");
   payload=new byte[meta.size];in.readFully(payload);
   if(in.read()!=-1)throw new DataPack.Invalid("本机资源存在额外数据");
  }catch(EOFException truncated){throw new DataPack.Invalid(truncated);}
  return checked(meta,payload);
 }
 private DataPack checked(DataPack.Index index,byte[] payload)throws IOException{
  DataPack pack=DataPack.decode(index,payload,builtin.source);
  probe.check(pack);
  return pack;
 }
 boolean update(Channel channel)throws IOException{
  if(temporary){
   restore();
   if(temporary)throw new IOException("本机资源暂时不可读");
  }
  if(current==null)throw new IOException("资源尚未就绪");
  byte[] header=channel.index();
  if(header==null)return false;
  DataPack.Index index;
  try{index=DataPack.verify(header,key,build);}
  catch(DataPack.Incompatible upgrade){return false;}
  if(index.revision<highest||index.revision==highest&&!(missing&&active==highest))return false;
  byte[] payload=channel.payload(index);
  DataPack pack=checked(index,payload);
  if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
  write(file(pack.revision),out->{out.writeInt(header.length);out.write(header);out.write(payload);});
  commit(pack,current.revision,pack.revision);
  return true;
 }
 DataPack rollback()throws IOException{
  if(temporary)throw new IOException("请重试读取本机资源");
  DataPack pack;
  try{pack=load(previous);}
  catch(DataPack.Invalid|DataPack.Incompatible|Missing invalid){pack=builtin;}
  commit(pack,0,highest);
  return pack;
 }
 private void commit(DataPack next,long prior,long high)throws IOException{
  checkInterrupt();
  Write save=pointer(next.revision,prior,high);
  write(dir.resolve("state"),save);
  try{write(dir.resolve("backup"),save);}catch(IOException ignored){/* State is already durable. */}
  try{write(dir.resolve("highest"),pointer(0,0,high));}catch(IOException ignored){/* Repaired on next restore. */}
  missing=temporary=false;
  active=next.revision;previous=prior;highest=high;current=next;
  cleanup();
 }
 private Write pointer(long active,long previous,long high){
  byte[] data=ByteBuffer.allocate(24).putLong(active).putLong(previous).putLong(high).array();
  return out->{out.write(data);out.write(DataPack.digest(data));};
 }
 private interface Write { void send(DataOutputStream out)throws IOException; }
 private void write(Path target,Write writer)throws IOException{
  checkInterrupt();
  Path temp=Files.createTempFile(dir,"pending-", ".tmp");
  try{
   try(FileOutputStream stream=new FileOutputStream(temp.toFile());
       DataOutputStream out=new DataOutputStream(stream)){
    writer.send(out);out.flush();stream.getFD().sync();
   }
   checkInterrupt();
   Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{Files.deleteIfExists(temp);}
 }
 private void cleanup(){
  try(DirectoryStream<Path> paths=Files.newDirectoryStream(dir)){
   for(Path p:paths){
    checkInterrupt();
    String name=p.getFileName().toString();
    if((name.matches("[0-9]+\\.ccdata")&&!p.equals(file(active))&&!p.equals(file(previous)))||
        name.matches("pending-\\d+\\.tmp"))Files.deleteIfExists(p);
   }
  }catch(IOException|DirectoryIteratorException ignored){/* Retry at next load. */}
 }
}
