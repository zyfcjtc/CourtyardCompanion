package dev.y700.duallab;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.util.*;

public class ResourceKeysTest {
 static String encode(KeyPair key){return Base64.getEncoder().encodeToString(key.getPublic().getEncoded());}
 static KeyPair key()throws Exception{
  KeyPairGenerator gen=KeyPairGenerator.getInstance("EC");gen.initialize(new ECGenParameterSpec("secp256r1"));return gen.generateKeyPair();
 }
 interface Operation {void run()throws Exception;}
 static void reject(Operation action)throws Exception{
  try{action.run();throw new AssertionError("bad trust input accepted");}catch(IOException expected){}
 }
 // Use the production parser for the actual public configuration too.
 static void configuredKeys()throws Exception{
  Properties keys=new Properties();
  try(InputStream in=Files.newInputStream(Paths.get("scripts/resource-keys.properties"))){keys.load(in);}
  Set<String> seen=new HashSet<>();
  for(String channel:new String[]{"stable","test"}){
   String encoded=keys.getProperty(channel);
   if(encoded==null)throw new AssertionError("missing public key field "+channel);
   if(encoded.isEmpty())continue;
   DataPack.Trust.parse(channel,encoded);
   for(String key:encoded.split(","))if(!seen.add(key))throw new AssertionError("reused public key");
  }
 }
 static void publisher()throws Exception{
  Path root=Paths.get(""),tag=Paths.get("baseline");
  if(PackData.build(root)!=108)throw new AssertionError("wrong test build");
  PackData.check(root);
  KeyPair stable=PackData.ephemeral(),test=PackData.ephemeral();
  String keys="stable="+encode(stable)+"\ntest="+encode(test)+"\n";
  for(Path dir:new Path[]{root,tag})
   Files.write(dir.resolve("scripts/resource-keys.properties"),keys.getBytes("US-ASCII"));
  PackData.publish(root,root,false,9,()->test);
  reject(()->PackData.publish(root,root,false,9,()->test));
  reject(()->PackData.publish(root,tag,true,10,()->test));
  PackData.publish(root,tag,true,10,()->stable);
  Files.copy(root.resolve("dist/data-stable-b108-10/v1/b108/index.cc"),tag.resolve("previous-0.cc"));
  reject(()->PackData.publish(root,tag,true,8,()->stable));
  Path templates=tag.resolve("assets/templates.txt");
  List<String> lines=Files.readAllLines(templates);
  // Local files validate against themselves. The APK tag differs by nine pixels.
  List<String> shifted=new ArrayList<>(lines);
  shifted.replaceAll(line->line.replace("UI_CONFIRM 643,345","UI_CONFIRM 652,345"));
  if(shifted.equals(lines))throw new AssertionError("missing confirmation baseline");
  Files.write(templates,shifted);
  reject(()->PackData.publish(root,tag,true,11,()->stable));
  Files.write(templates,lines.subList(1,lines.size()));
  reject(()->PackData.publish(root,tag,true,11,()->stable));
 }
 public static void main(String[] args)throws Exception{
  if(args.length==1&&args[0].equals("publisher")){publisher();return;}
  configuredKeys();
  KeyPair first=key(),second=key(),untrusted=key();
  String ring=encode(first)+","+encode(second);
  DataPack.Trust stable=DataPack.Trust.parse("stable",ring);
  byte[] bytes={1,2,3};
  for(KeyPair pair:new KeyPair[]{first,second}){
   byte[] header=PackData.index(bytes,pair,"stable",1,6,6);
   if(DataPack.verify(header,stable,6).revision!=1)throw new AssertionError();
   reject(()->DataPack.verify(header,DataPack.Trust.parse("test",ring),6));
   reject(()->DataPack.verify(header,DataPack.Trust.parse("stable",encode(untrusted)),6));
  }
  // The signed key ID must identify the actual signer, even within one trusted ring.
  reject(()->DataPack.verify(PackData.index(bytes,new KeyPair(first.getPublic(),second.getPrivate()),"stable",1,6,6),stable,6));
  reject(()->DataPack.Trust.parse("stable",""));
  reject(()->DataPack.Trust.parse("stable",ring+","+encode(untrusted)));
  reject(()->DataPack.Trust.parse("stable",encode(first)+","+encode(first)));
  reject(()->DataPack.Trust.parse("stable",encode(KeyPairGenerator.getInstance("RSA").generateKeyPair())));
  reject(()->DataPack.Trust.parse("preview",ring));
  // Exercise the filename gate directly, before schema or image checks can mask it.
  for(String names:new String[]{"../x.png","BAD/path.png","A.png A.png"}){
   ByteArrayOutputStream data=new ByteArrayOutputStream();
   DataOutputStream out=new DataOutputStream(data);
   for(String name:names.split(" ")){
    out.writeByte(name.length());out.writeBytes(name);out.writeInt(1);out.writeByte(1);
   }
   byte[] raw=data.toByteArray();
   DataPack.Index meta=DataPack.verify(PackData.index(raw,first,"stable",1,6,6),stable,6);
   try{DataPack.decode(meta,raw,n->{throw new AssertionError();});throw new AssertionError(names);}
   catch(DataPack.Invalid bad){if(!bad.getMessage().contains("文件名"))throw bad;}
  }
  ServerCases.run(first);
  System.out.println("Resource key rotation, channel and publisher identity passed");
 }
 private static class ServerCases {
  static void run(KeyPair key)throws Exception{
   byte[] payload={1,2,3};
   byte[] header=PackData.index(payload,key,"test",7,6,6);
   DataPack.Index index=DataPack.verify(header,DataPack.Trust.parse("test",encode(key)),6);
   for(UpdateDownloadTest.Reply r:new UpdateDownloadTest.Reply[]{
        new UpdateDownloadTest.Reply(404,""),new UpdateDownloadTest.Reply(200,"abc").header("Content-Length","2"),
        new UpdateDownloadTest.Reply(200,"ab"),new UpdateDownloadTest.Reply(200,"abcx")}){
    UpdateDownloadTest.Server server=new UpdateDownloadTest.Server(r);
    reject(()->new DataChannel(6,"test",server,System::nanoTime).payload(index));server.finished();
   }
  }
 }
}
