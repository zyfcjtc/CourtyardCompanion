package dev.y700.duallab;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Compare the active signers as an unordered set. A historical signer is insufficient. */
final class UpdateIdentity {
 private UpdateIdentity(){}

 static void verify(String installed,long currentCode,byte[][] currentSigners,
                    String candidate,long code,byte[][] signers,String name,String expected)throws IOException{
  if(installed==null||installed.isEmpty()||!installed.equals(candidate))
   throw new IOException("更新包的应用包名不匹配");
  if(expected==null||expected.trim().isEmpty()||!expected.equals(name))
   throw new IOException("更新包的版本名称与发布版本不符");
  if(code<=currentCode)throw new IOException("更新包的版本号没有高于当前版本");
  if(!certificates(currentSigners).equals(certificates(signers)))
   throw new IOException("更新包与当前应用签名不同，无法覆盖安装");
 }

 private static Set<ByteBuffer> certificates(byte[][] signatures)throws IOException{
  if(signatures==null||signatures.length==0)throw new IOException("无法读取应用签名");
  Set<ByteBuffer> result=new HashSet<>();
  for(byte[] certificate:signatures){
   if(certificate==null||certificate.length==0||!result.add(ByteBuffer.wrap(certificate)))
    throw new IOException("应用签名信息无效");
  }
  return result;
 }

 // APKs without native libraries do not impose an ABI requirement.
 static void checkAbi(File apk,String[] supported)throws IOException{
  boolean nativeCode=false;
  try(ZipFile archive=new ZipFile(apk)){
   Enumeration<? extends ZipEntry> entries=archive.entries();
   while(entries.hasMoreElements()){
    String path=entries.nextElement().getName();
    if(!path.startsWith("lib/")||!path.endsWith(".so"))continue;
    int end=path.indexOf('/',4);
    if(end<=4||end!=path.lastIndexOf('/'))continue;
    nativeCode=true;
    if(supported!=null&&Arrays.asList(supported).contains(path.substring(4,end)))return;
   }
  }catch(IOException error){throw new IOException("无法读取更新包内容",error);}
  if(nativeCode)throw new IOException("更新包不支持本机处理器架构");
 }
}
