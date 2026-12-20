package dev.y700.duallab;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** The offline publisher signs real resources with an ephemeral key. Exercise the production HTTP reader and store. */
public final class DataStoreTest {
 private static final AssetSource assets=n->Files.newInputStream(Paths.get("assets",n));
 private static final DataPack builtin=new DataPack(assets);
 private static KeyPair signer;
 private static DataPack.Trust trust;
 private static byte[] payload;
 private static int checks;
 private interface Operation {void run()throws Exception;}
 private static void check(boolean b){if(!b)throw new AssertionError("resource test "+checks);checks++;}
 private static void fail(Operation op)throws Exception{
  try{op.run();throw new AssertionError("accepted bad update "+checks);}
  catch(IOException expected){checks++;}
 }
 private static DataStore fresh(Path dir){
  return new DataStore(dir,builtin,trust,6,x->{});
 }
 private static UpdateDownloadTest.Reply reply(int status,byte[] bytes)throws IOException{
  UpdateDownloadTest.Reply r=new UpdateDownloadTest.Reply(status,"");
  r.body=new ByteArrayInputStream(bytes);r.header("Content-Length",String.valueOf(bytes.length));return r;
 }
 private static byte[] index(long version,byte[] data)throws Exception{
  return PackData.index(data,signer,"test",version,6,7);
 }
 private static DataChannel channel(UpdateDownloadTest.Server server){
  return new DataChannel(6,"test",server,System::nanoTime);
 }
 private static DataChannel wire(byte[] header,byte[] data)throws Exception{
  return channel(new UpdateDownloadTest.Server(reply(200,header),reply(200,data)));
 }
 private static DataChannel next(long version)throws Exception{return wire(index(version,payload),payload);}
 // Change a signed header's domain without changing the key, build or payload.
 private static byte[] wrongDomain(byte[] valid)throws Exception{
  DataInputStream in=new DataInputStream(new ByteArrayInputStream(valid));
  byte[] body=new byte[in.readUnsignedShort()];in.readFully(body);
  int domain=new String(body,US_ASCII).indexOf(DataPack.DOMAIN);
  check(domain>=0);body[domain]^=1;
  Signature signing=Signature.getInstance("SHA256withECDSA");
  signing.initSign(signer.getPrivate());signing.update(body);
  ByteArrayOutputStream result=new ByteArrayOutputStream();
  DataOutputStream out=new DataOutputStream(result);
  out.writeShort(body.length);out.write(body);out.write(signing.sign());
  return result.toByteArray();
 }
 private static Map<String,String> snapshot(Path dir)throws IOException{
  Map<String,String> files=new TreeMap<>();
  try(DirectoryStream<Path> paths=Files.newDirectoryStream(dir)){
   for(Path p:paths)files.put(p.getFileName().toString(),Arrays.toString(DataPack.digest(Files.readAllBytes(p))));
  }
  return files;
 }
 private static void seed(Path dir)throws Exception{
  DataStore store=fresh(dir);store.restore();
  check(store.update(next(1))&&store.update(next(2)));
 }
 private static void transientRead(Path dir)throws Exception{
  seed(dir);
  Map<String,String> before=snapshot(dir);
  DataStore blocked=new DataStore(dir,builtin,trust,6,p->{
   if(p.revision==2)throw new IOException("temporary read failure");
  });
  check(blocked.restore().revision==1&&blocked.recovered);
  check(before.equals(snapshot(dir)));
  fail(()->blocked.update(next(3)));
  fail(blocked::rollback);
  check(before.equals(snapshot(dir))&&fresh(dir).restore().revision==2);
  DataStore allBlocked=new DataStore(dir,builtin,trust,6,p->{throw new IllegalStateException();});
  check(allBlocked.restore()==builtin&&before.equals(snapshot(dir)));
  DataStore blockedUndo=new DataStore(dir,builtin,trust,6,p->{
   if(p.revision==1)throw new IOException("temporary failure during undo");
  });
  check(blockedUndo.restore().revision==2);fail(blockedUndo::rollback);
  check(before.equals(snapshot(dir)));
 }
 private static void interrupted(Path dir)throws Exception{
  seed(dir);
  Files.write(dir.resolve("pending-1.tmp"),new byte[0]);
  Map<String,String> before=snapshot(dir);
  DataStore cancelled=fresh(dir);
  Thread.currentThread().interrupt();
  try{cancelled.restore();}catch(InterruptedIOException expected){}
  finally{check(Thread.interrupted());}
  check(before.equals(snapshot(dir)));
  DataStore writing=new DataStore(dir,builtin,trust,6,p->{
   if(p.revision==3)Thread.currentThread().interrupt();
  });
  writing.restore();before=snapshot(dir);
  try{fail(()->writing.update(next(3)));}finally{check(Thread.interrupted());}
  check(before.equals(snapshot(dir)));
  DataStore stopping=new DataStore(dir,builtin,trust,6,p->{
   if(p.revision==1)Thread.currentThread().interrupt();
  });
  stopping.restore();
  try{fail(stopping::rollback);}finally{check(Thread.interrupted());}
  check(before.equals(snapshot(dir)));
 }
 private static void missing(Path dir)throws Exception{
  seed(dir);
  Files.delete(dir.resolve("2.ccdata"));
  DataStore retry=fresh(dir);
  check(retry.restore().revision==1&&retry.recovered);
  check(!retry.update(next(1))&&retry.update(next(2)));
  check(fresh(dir).restore().revision==2);
  check(retry.rollback().revision==1);
  Files.delete(dir.resolve("1.ccdata"));
  DataStore afterUndo=fresh(dir);
  check(afterUndo.restore()==builtin&&!afterUndo.update(next(2)));
  check(afterUndo.update(next(3))&&afterUndo.previous()==0);
 }
 private static void orphan(Path dir)throws Exception{
  // The process stopped after writing the very first payload, before publishing its pointer.
  Files.write(dir.resolve("1.ccdata"),new byte[]{7});
  DataStore db=fresh(dir);
  check(db.restore()==builtin&&!db.recovered&&db.update(next(1)));
 }
 private static void staleMirror(Path dir)throws Exception{
  seed(dir);
  Path state=dir.resolve("state"),backup=dir.resolve("backup");
  byte[] old=Files.readAllBytes(state);
  DataStore db=fresh(dir);db.restore();db.rollback();
  Files.write(backup,old);Files.write(state,new byte[1]);
  DataStore retry=fresh(dir);
  check(retry.restore().revision==1&&!retry.update(next(2)));
  check(fresh(dir).restore().revision==1);
 }
 private static void abortedRetry(Path dir)throws Exception{
  seed(dir);
  Map<String,String> before=snapshot(dir);
  int[] loads={0};
  DataStore db=new DataStore(dir,builtin,trust,6,pack->{
   if(pack.revision==2){
    if(++loads[0]==1)throw new IOException("first probe failed");
    Thread.currentThread().interrupt();
   }
  });
  check(db.restore().revision==1&&db.temporary);
  try{fail(()->db.update(next(3)));}finally{check(Thread.interrupted());}
  fail(db::rollback);
  check(db.temporary&&db.current().revision==1&&before.equals(snapshot(dir)));
 }
 private static void repair(Path dir)throws Exception{
  seed(dir);
  Path state=dir.resolve("state"),backup=dir.resolve("backup");
  byte[] stale=Files.readAllBytes(state);
  DataStore db=fresh(dir);db.restore();db.rollback();
  byte[] desired=Files.readAllBytes(state);
  Files.write(backup,stale);
  check(fresh(dir).restore().revision==1&&Arrays.equals(desired,Files.readAllBytes(backup)));
  Files.write(state,new byte[1]);
  check(fresh(dir).restore().revision==1&&Arrays.equals(desired,Files.readAllBytes(state)));
  Files.write(state,new byte[1]);Files.write(backup,new byte[1]);
  DataStore lost=fresh(dir);
  check(lost.restore()==builtin&&lost.recovered&&!lost.update(next(2)));
  check(lost.update(next(3)));
 }
 private static void altered(Path dir)throws Exception{
  seed(dir);
  Files.copy(dir.resolve("1.ccdata"),dir.resolve("2.ccdata"),StandardCopyOption.REPLACE_EXISTING);
  DataStore renamed=fresh(dir);
  check(renamed.restore().revision==1&&renamed.recovered&&!Files.exists(dir.resolve("2.ccdata")));
  check(renamed.update(next(3)));
  Files.write(dir.resolve("3.ccdata"),new byte[1],StandardOpenOption.APPEND);
  DataStore extra=fresh(dir);
  check(extra.restore().revision==1&&extra.recovered&&!Files.exists(dir.resolve("3.ccdata")));
  check(extra.update(next(4)));
  byte[] bytes=Files.readAllBytes(dir.resolve("4.ccdata"));bytes[bytes.length-1]^=1;
  Files.write(dir.resolve("4.ccdata"),bytes);
  DataStore corrupt=fresh(dir);
  check(corrupt.restore().revision==1&&corrupt.recovered&&!Files.exists(dir.resolve("4.ccdata")));
  check(fresh(dir).restore().revision==1);
 }
 private static void incompatible(Path dir)throws Exception{
  seed(dir);
  DataStore upgraded=new DataStore(dir,builtin,trust,8,x->{});
  check(upgraded.restore()==builtin&&!upgraded.recovered);
  UpdateDownloadTest.Server server=new UpdateDownloadTest.Server(reply(200,index(3,payload)));
  check(!upgraded.update(channel(server)));server.finished();
  byte[] bad=index(3,payload);bad[bad.length-1]^=1;
  fail(()->upgraded.update(wire(bad,payload)));
 }
 private static void run(Path dir)throws Exception{
  DataStore store=fresh(dir);check(store.restore()==builtin);
  byte[] first=index(1,payload);
  fail(()->store.update(wire(wrongDomain(first),payload)));
  byte[] swapped=PackData.payload(Paths.get(""),Files.readAllBytes(Paths.get("assets/daily.rules")));
  check(swapped.length==payload.length&&!Arrays.equals(payload,swapped));
  check(DataPack.decode(DataPack.verify(index(1,swapped),trust,6),swapped,assets).revision==1);
  fail(()->store.update(wire(first,swapped)));
  for(int status:new int[]{301,302,403,429,500}){
   fail(()->store.update(channel(new UpdateDownloadTest.Server(reply(status,first)))));
  }
  check(!store.update(channel(new UpdateDownloadTest.Server(reply(404,new byte[0])))));
  fail(()->store.update(wire(new byte[DataPack.MAX_INDEX+1],payload)));
  for(int pos:new int[]{0,4,30,first.length-1}){
   byte[] bad=first.clone();bad[pos]^=1;
   fail(()->store.update(wire(bad,payload)));
  }
  DataPack.Trust other=DataPack.Trust.parse("test",PackData.encode(PackData.ephemeral().getPublic()));
  fail(()->DataPack.verify(first,other,6));
  for(int b:new int[]{5,8})fail(()->DataPack.verify(first,trust,b));
  fail(()->store.update(wire(first,Arrays.copyOf(payload,payload.length-1))));
  fail(()->store.update(wire(first,Arrays.copyOf(payload,payload.length+1))));
  byte[] damaged=payload.clone();damaged[1000]^=7;
  fail(()->store.update(wire(first,damaged)));
  check(store.current()==builtin&&!Files.exists(dir.resolve("state")));
  UpdateDownloadTest.Server server=new UpdateDownloadTest.Server(reply(200,first),reply(200,payload));
  check(store.update(channel(server)));server.finished();
  check(server.urls.equals(Arrays.asList(DataChannel.BASE+"test/b6/index.cc",DataChannel.BASE+"test/b6/1.ccdata")));
  DataPack v1=store.current();
  check(v1.revision==1&&store.previous()==0);
  try(InputStream in=v1.source.open("entry.dat")){new EntryAnchors(in);}
  fail(()->v1.source.open("daily.rules"));
  fail(()->v1.source.open("../other"));
  check(v1.rules.match(DailyFinish.View.MAP,false,-1,false).frames==4);
  check(builtin.rules.match(DailyFinish.View.MAP,false,-1,false).frames==2);
  // Re-sign an otherwise valid pack with a nine-pixel drift in the challenge button.
  byte[] moved=payload.clone();
  int fire=new String(moved,java.nio.charset.StandardCharsets.ISO_8859_1).indexOf("FIRE 1179,602,81,74");
  check(fire>=0);
  moved[fire+8]='0';
  // A legal update at the boundary cannot redefine the next update's origin.
  byte[] shifted=moved.clone();shifted[fire+8]='1';
  DataPack allowed=DataPack.decode(DataPack.verify(index(2,shifted),trust,6),shifted,assets);
  AssetSource.TapArea limits=allowed.source.tapLimit("FIRE",null);
  check(limits.contains(1199,639)&&!limits.contains(1198,639)&&limits.contains(1239,639));
  Map<String,String> saved=snapshot(dir);
  fail(()->store.update(wire(index(2,moved),moved)));
  check(store.current()==v1&&saved.equals(snapshot(dir)));
  // Even correctly signed invalid payloads must not change the last good state.
  for(byte[] data:new byte[][]{new byte[]{127},Arrays.copyOf(payload,50),damaged,
      Arrays.copyOf(payload,payload.length+1),new byte[]{3,'.','.','/',0,0,0,1,1}}){
   fail(()->store.update(wire(index(2,data),data)));
   check(store.current()==v1);
  }
  DataStore reject=new DataStore(dir,builtin,trust,6,pack->{
   if(pack.revision==2)throw new IOException("failed native image decode");
  });
  check(reject.restore().revision==1);
  fail(()->reject.update(next(2)));
  check(fresh(dir).restore().revision==1);
  check(store.update(next(2))&&store.previous()==1);
  DataStore restored=fresh(dir);
  check(restored.restore().revision==2&&restored.previous()==1&&!restored.recovered);
  check(restored.rollback().revision==1);
  DataStore restart=fresh(dir);
  check(restart.restore().revision==1);
  // A manual rollback must survive a restart and no older data should be downloaded.
  for(int old:new int[]{1,2}){
   server=new UpdateDownloadTest.Server(reply(200,index(old,payload)));
   check(!restart.update(channel(server)));server.finished();
  }
  check(restart.update(next(3)));
  Files.write(dir.resolve("3.ccdata"),new byte[]{1});
  DataStore corrupt=fresh(dir);
  check(corrupt.restore().revision==1&&corrupt.recovered);
  check(!corrupt.update(next(3)));
  check(corrupt.update(next(4)));
  Files.delete(dir.resolve("1.ccdata"));
  Files.write(dir.resolve("4.ccdata"),new byte[]{1});
  DataStore fallback=fresh(dir);
  check(fallback.restore()==builtin&&fallback.recovered&&!fallback.update(next(4)));
  check(fallback.update(next(5)));
  check(fallback.update(next(6)));
  Files.write(dir.resolve("state"),new byte[1]);
  DataStore repaired=fresh(dir);
  check(repaired.restore().revision==6&&!repaired.update(next(5)));
  Files.write(dir.resolve("state"),new byte[56]);Files.delete(dir.resolve("backup"));
  DataStore reset=fresh(dir);
  check(reset.restore()==builtin&&reset.recovered&&!reset.update(next(6)));
  check(reset.update(next(7)));
 }
 private interface Scenario {void run(Path dir)throws Exception;}
 private static void exercise(Scenario scenario)throws Exception{
  Path temp=Files.createTempDirectory("data-store");
  try{scenario.run(temp);}finally{
   try(DirectoryStream<Path> stream=Files.newDirectoryStream(temp)){for(Path p:stream)Files.delete(p);}
   Files.delete(temp);
  }
 }
 public static void main(String[] args)throws Exception{
  if(!Files.exists(Paths.get("scripts/assets.sha256"))){System.out.println("No bundled templates, skipping resource tests");return;}
  signer=PackData.ephemeral();trust=DataPack.Trust.parse("test",PackData.encode(signer.getPublic()));
  String text=new String(Files.readAllBytes(Paths.get("assets/daily.rules")),US_ASCII);
  payload=PackData.payload(Paths.get(""),text.replace("MAP TREE 2 5000","MAP TREE 4 6000").getBytes(US_ASCII));
  exercise(DataStoreTest::run);
  exercise(DataStoreTest::transientRead);
  exercise(DataStoreTest::interrupted);
  exercise(DataStoreTest::missing);
  exercise(DataStoreTest::orphan);
  exercise(DataStoreTest::staleMirror);
  exercise(DataStoreTest::abortedRetry);
  exercise(DataStoreTest::repair);
  exercise(DataStoreTest::altered);
  exercise(DataStoreTest::incompatible);
  System.out.println("Signed resource update, restore and rollback: "+checks+" checks passed");
 }
}
