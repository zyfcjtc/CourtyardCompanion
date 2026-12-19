package dev.y700.duallab;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class UpdateIdentityTest {
 private static final String APP="dev.y700.duallab",VERSION="0.2.0";
 private static final byte[][] SINGLE={{1,2,3}},MULTI={{1,2,3},{4,5,6}};
 private static int count;
 private interface Test {void run()throws IOException;}
 private static void reject(Test test)throws IOException{
  try{test.run();throw new AssertionError("accepted invalid update "+count);}
  catch(IOException expected){
   if(expected.getMessage()==null||expected.getMessage().isEmpty())throw new AssertionError("missing message");
   count++;
  }
 }
 private static void verify(String pkg,long code,String name,String expected,byte[][] current,byte[][] next)throws IOException{
  UpdateIdentity.verify(APP,5L,current,pkg,code,next,name,expected);
 }
 private static void zip(Path apk,String... entries)throws IOException{
  try(ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(apk))){
   for(String path:entries){out.putNextEntry(new ZipEntry(path));out.closeEntry();}
  }
 }
 public static void main(String[] args)throws IOException{
  verify(APP,6,VERSION,VERSION,SINGLE,new byte[][]{{1,2,3}});
  verify(APP,1L<<32,VERSION,VERSION,MULTI,new byte[][]{{4,5,6},{1,2,3}});
  reject(()->verify("other.app",6,VERSION,VERSION,SINGLE,SINGLE));
  reject(()->verify(APP,5,VERSION,VERSION,SINGLE,SINGLE));
  reject(()->verify(APP,4,VERSION,VERSION,SINGLE,SINGLE));
  reject(()->verify(APP,6,"v"+VERSION,VERSION,SINGLE,SINGLE));
  reject(()->verify(APP,6,null,VERSION,SINGLE,SINGLE));
  reject(()->verify(APP,6,"","",SINGLE,SINGLE));
  reject(()->verify(APP,6,VERSION,null,SINGLE,SINGLE));
  for(byte[][] invalid:new byte[][][]{null,{}, {null}, {{}},{{1,2,3},{1,2,3}},{{1,2,4}},MULTI}){
   reject(()->verify(APP,6,VERSION,VERSION,SINGLE,invalid));
   reject(()->verify(APP,6,VERSION,VERSION,invalid,SINGLE));
  }
  reject(()->verify(APP,6,VERSION,VERSION,MULTI,new byte[][]{{1,2,3},{4,5,7}}));
  Path apk=Files.createTempFile("update-identity-", ".apk");
  String[] arm={"arm64-v8a","armeabi-v7a"};
  try{
   reject(()->UpdateIdentity.checkAbi(apk.toFile(),arm));
   zip(apk,"classes.dex","assets/misc.so");
   UpdateIdentity.checkAbi(apk.toFile(),arm);
   zip(apk,"classes.dex","lib/x86_64/libdemo.so");
   reject(()->UpdateIdentity.checkAbi(apk.toFile(),arm));
   zip(apk,"lib/x86_64/libdemo.so","lib/arm64-v8a/libdemo.so");
   UpdateIdentity.checkAbi(apk.toFile(),arm);
   reject(()->UpdateIdentity.checkAbi(apk.toFile(),new String[]{"x86"}));
  }finally{Files.deleteIfExists(apk);}
  System.out.println("UpdateIdentity passed 4 valid and "+count+" rejected cases");
 }
}
