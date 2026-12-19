package dev.y700.duallab;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The only release data allowed to reach the update prompt and downloader. */
final class UpdateRelease {
 private static final String REPO="zyfcjtc/CourtyardCompanion";
 private static final String RELEASES="https://github.com/"+REPO+"/releases/";
 private static final String API="https://api.github.com/repos/"+REPO+"/releases/";
 private static final String FILE="CourtyardCompanion-full.apk";
 private static final String NUMBER="(?:0|[1-9][0-9]{0,9})";
 private static final Pattern VERSION=Pattern.compile(NUMBER+"\\."+NUMBER+"\\."+NUMBER);
 private static final int MAX_NOTES=1200;
 final String version,notes,url,sha256;
 final long size;

 private UpdateRelease(String version,String body,Asset apk){
  this.version=version;
  notes=plain(body);
  url=apk.url;
  sha256=apk.digest.substring(7).toLowerCase(Locale.ROOT);
  size=apk.size;
 }

 static boolean due(long now,long previous){
  // A backwards clock correction must not silence checks until the old date.
  return now>0&&(previous<=0||now<previous||now-previous>=86_400_000L);
 }
 private static boolean valid(String v){return v!=null&&VERSION.matcher(v).matches();}
 static boolean newer(String version,String current){
  if(!valid(version)||!valid(current))return false;
  String[] a=version.split("\\."),b=current.split("\\.");
  for(int i=0;i<3;i++){
   int delta=Long.compare(Long.parseLong(a[i]),Long.parseLong(b[i]));
   if(delta!=0)return delta>0;
  }
  return false;
 }

 // Values are untrusted until select() validates the entire release.
 static final class Metadata {
  String tag,body,page,api;
  Boolean draft,prerelease;
  final List<Asset> assets=new ArrayList<>();
 }
 static final class Asset {
  String name,state,url,api,digest;
  long size;
 }
 private static boolean fromApi(String source,String prefix){
  return source==null||source.startsWith(prefix)&&source.substring(prefix.length()).matches("[1-9][0-9]{0,19}");
 }
 static UpdateRelease select(Metadata info,String current)throws IOException{
  if(info==null||Boolean.TRUE.equals(info.draft)||Boolean.TRUE.equals(info.prerelease))return null;
  String tag=info.tag;
  if(tag==null||!tag.startsWith("v")||!valid(tag.substring(1))||!valid(current))
   throw new IOException("版本号格式无效");
  String version=tag.substring(1);
  if(!newer(version,current))return null;
  if(info.draft==null||info.prerelease==null||!fromApi(info.api,API)||
     info.page!=null&&!info.page.equals(RELEASES+"tag/"+tag))
   throw new IOException("无法确认正式版本的来源");
  String expected=RELEASES+"download/"+tag+"/"+FILE;
  Asset apk=null;
  for(Asset a:info.assets){
   if(!FILE.equalsIgnoreCase(a.name)&&!expected.equals(a.url))continue;
   if(apk!=null||!FILE.equals(a.name)||!expected.equals(a.url)||!fromApi(a.api,API+"assets/"))
    throw new IOException("安装包来源不符或存在多个候选");
   apk=a;
  }
  if(apk==null||!"uploaded".equals(apk.state))
   throw new IOException("新版本尚未提供完整安装包");
  if(apk.size<1_048_576L||apk.size>256L*1024*1024)
   throw new IOException("安装包大小异常");
  if(apk.digest==null||!apk.digest.matches("sha256:[a-fA-F0-9]{64}"))
   throw new IOException("缺少有效的安装包 SHA-256 校验值");
  return new UpdateRelease(version,info.body,apk);
 }

 // Plain text only. Exclude invisible direction changes and malformed surrogates.
 private static String plain(String body){
  if(body==null)return "";
  StringBuilder out=new StringBuilder();
  for(int i=0;i<body.length();){
   int c=body.codePointAt(i);
   i+=Character.charCount(c);
   if(c=='\r'){
    if(i<body.length()&&body.charAt(i)=='\n')i++;
    c='\n';
   }
   if(c!='\n'&&c!='\t'&&Character.isISOControl(c)||Character.getType(c)==Character.FORMAT||
      Character.getType(c)==Character.SURROGATE)continue;
   if(out.length()+Character.charCount(c)>MAX_NOTES-1){out.append('…');break;}
   out.appendCodePoint(c);
  }
  return out.toString().trim();
 }
}
