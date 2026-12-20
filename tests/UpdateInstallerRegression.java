package dev.y700.duallab;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** JVM Android boundaries only. Production code verifies the file and selects the handler. */
final class UpdateInstallerRegression {
 private static int count;
 private static void check(boolean ok,String label){
  if(!ok)throw new AssertionError(label);
  count++;
 }
 private static String reject(Activity a,File file,String label){
  int launches=a.launches;
  try{UpdateInstaller.install(a,file);throw new AssertionError("accepted "+label);}
  catch(IllegalStateException expected){
   check(a.launches==launches,label);
   return expected.getMessage();
  }
 }
 private static void verify(Activity a,File apk)throws IOException{
  UpdateInstaller.verify(a,apk,"0.3.2");
 }
 private static void invalid(Activity a,File apk,String label){
  try{verify(a,apk);throw new AssertionError("verified "+label);}
  catch(IOException expected){check(expected.getMessage()!=null,label);}
 }
 public static void main(String[] args)throws Exception{
  Activity a=new Activity(new File(args[0]));
  File apk=new File(a.getCacheDir(),"updates/ready.apk").getCanonicalFile();
  if(!apk.getParentFile().mkdir())throw new IOException("fixture directory unavailable");
  try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(apk))){
   zip.putNextEntry(new ZipEntry("lib/arm64-v8a/libdemo.so"));zip.closeEntry();
  }
  PackageManager pm=a.pm;
  pm.handlers.add(new ResolveInfo("installer",true));
  reject(a,apk,"no verification");
  pm.handlers.clear();
  pm.handlers.add(new ResolveInfo("viewer",true));
  pm.handlers.add(new ResolveInfo("installer",false));
  verify(a,apk);
  reject(a,apk,"no exported system installer");
  pm.handlers.add(new ResolveInfo("installer",true));
  reject(a,apk,"grant spent before handler failure");
  verify(a,apk);
  UpdateInstaller.install(a,apk);
  Intent launch=a.last;
  check(a.launches==1&&Intent.ACTION_VIEW.equals(launch.action),"normal ACTION_VIEW");
  check(launch.flags==Intent.FLAG_GRANT_READ_URI_PERMISSION,"temporary read access only");
  check("application/vnd.android.package-archive".equals(launch.type),"APK MIME");
  check(UpdateProvider.snapshot(apk).equals(launch.data)&&launch.data.value.startsWith("content://dev.y700.duallab.updates/"),"verified URI");
  check("installer".equals(launch.pkg)&&"Main".equals(launch.name),"explicit permitted installer");
  check(pm.queryFlags==(PackageManager.MATCH_SYSTEM_ONLY|PackageManager.MATCH_DEFAULT_ONLY),"system defaults only");
  reject(a,apk,"reused snapshot");
  verify(a,apk);
  Os.inode++;
  reject(a,apk,"replaced after verification");
  Os.inode--;
  reject(a,apk,"spent token after changed file");
  verify(a,apk);
  reject(a,new File(a.getCacheDir(),"other.apk"),"wrong path");
  pm.changeDuringParse=true;
  invalid(a,apk,"changed during parsing");
  pm.changeDuringParse=false;
  reject(a,apk,"failed recheck clears snapshot");
  pm.next.applicationInfo.flags=ApplicationInfo.FLAG_TEST_ONLY;
  invalid(a,apk,"test-only APK");
  pm.next.applicationInfo.flags=0;
  pm.next.splitNames=new String[]{"split"};
  invalid(a,apk,"split APK");
  pm.next.splitNames=null;
  pm.next.applicationInfo.minSdkVersion=Build.VERSION.SDK_INT+1;
  invalid(a,apk,"newer platform required");
  pm.next.applicationInfo.minSdkVersion=32;
  pm.next.signingInfo=new SigningInfo((byte)7);
  invalid(a,apk,"wrong signing identity");
  pm.next.signingInfo=pm.current.signingInfo;
  verify(a,apk);
  pm.allowed=false;
  String reason=reject(a,apk,"permission removed after verification");
  check(reason.contains("允许此来源"),"revoked permission misreported as a damaged APK: "+reason);
  pm.denied=true;
  check(!UpdateInstaller.allowed(a),"restricted permission query");
  UpdateInstaller.settings(a);
  check(a.launches==2&&Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES.equals(a.last.action)&&
    ("package:"+a.getPackageName()).equals(a.last.data.value),"only settings for current app");
  System.out.println("UpdateInstaller ACTION_VIEW: "+count+" checks passed");
 }
}

final class Activity extends Context {
 Intent last;
 int launches;
 Activity(File cache){super(cache);}
 void startActivity(Intent intent){last=intent;launches++;}
}
class Context {
 final PackageManager pm=new PackageManager();
 final File cache;
 Context(File root){cache=root;}
 PackageManager getPackageManager(){return pm;}
 File getCacheDir(){return cache;}
 String getPackageName(){return "dev.y700.duallab";}
}
final class Intent {
 static final String ACTION_VIEW="android.intent.action.VIEW";
 static final int FLAG_GRANT_READ_URI_PERMISSION=1;
 final String action;
 Uri data;
 String type,pkg,name;
 int flags;
 Intent(String action){this(action,null);}
 Intent(String action,Uri data){this.action=action;this.data=data;}
 Intent setDataAndType(Uri uri,String mime){data=uri;type=mime;return this;}
 Intent addFlags(int more){flags|=more;return this;}
 Intent setClassName(String p,String n){pkg=p;name=n;return this;}
}
final class Manifest {static final class permission {static final String INSTALL_PACKAGES="android.permission.INSTALL_PACKAGES";}}
final class Settings {static final String ACTION_MANAGE_UNKNOWN_APP_SOURCES="android.settings.MANAGE_UNKNOWN_APP_SOURCES";}
final class Build {
 static final class VERSION {static final int SDK_INT=35;}
 static final String[] SUPPORTED_ABIS={"arm64-v8a"};
}
final class PackageManager {
 static final int PERMISSION_GRANTED=0,MATCH_SYSTEM_ONLY=1,MATCH_DEFAULT_ONLY=2,GET_SIGNING_CERTIFICATES=4;
 static class NameNotFoundException extends Exception {}
 final PackageInfo current=new PackageInfo(3,"0.2.0"),next=new PackageInfo(6,"0.3.2");
 final List<ResolveInfo> handlers=new ArrayList<>();
 boolean allowed=true,denied,changeDuringParse;
 int queryFlags;
 PackageInfo getPackageInfo(String name,int flags)throws NameNotFoundException{return current;}
 PackageInfo getPackageArchiveInfo(String path,int flags){if(changeDuringParse)Os.inode++;return next;}
 boolean canRequestPackageInstalls(){if(denied)throw new SecurityException();return allowed;}
 List<ResolveInfo> queryIntentActivities(Intent intent,int flags){queryFlags=flags;return handlers;}
 int checkPermission(String permission,String name){
  return Manifest.permission.INSTALL_PACKAGES.equals(permission)&&"installer".equals(name)?PERMISSION_GRANTED:-1;
 }
}
final class ResolveInfo {
 final ActivityInfo activityInfo=new ActivityInfo();
 ResolveInfo(String pkg,boolean exported){activityInfo.packageName=pkg;activityInfo.exported=exported;}
}
final class ActivityInfo {String packageName,name="Main";boolean exported;}
final class ApplicationInfo {static final int FLAG_TEST_ONLY=256;int minSdkVersion=32,targetSdkVersion=35,flags;}
final class PackageInfo {
 final String packageName="dev.y700.duallab",versionName;
 final long code;
 String[] splitNames;
 SigningInfo signingInfo=new SigningInfo((byte)1);
 final ApplicationInfo applicationInfo=new ApplicationInfo();
 PackageInfo(long code,String version){this.code=code;versionName=version;}
 long getLongVersionCode(){return code;}
}
final class SigningInfo {
 final byte id;
 SigningInfo(byte id){this.id=id;}
 Signature[] getApkContentsSigners(){return new Signature[]{new Signature(id)};}
}
final class Signature {
 final byte id;
 Signature(byte id){this.id=id;}
 byte[] toByteArray(){return new byte[]{id};}
}
final class Uri {
 final String value;
 Uri(String text){value=text;}
 static Uri parse(String text){return new Uri(text);}
 static Uri fromParts(String scheme,String path,String fragment){return new Uri(scheme+":"+path);}
 Uri buildUpon(){return this;}
 Uri appendPath(String path){return new Uri(value+"/"+path);}
 Uri build(){return this;}
 public boolean equals(Object o){return o instanceof Uri&&value.equals(((Uri)o).value);}
 public int hashCode(){return value.hashCode();}
}
final class ErrnoException extends Exception {}
final class StructStat {
 long st_dev,st_ino,st_size,st_mtime,tv_nsec;
 final StructStat st_mtim=this;
}
final class Os {
 static long inode=1;
 static StructStat stat(String path)throws ErrnoException{
  StructStat stat=new StructStat();stat.st_ino=inode;stat.st_size=new File(path).length();return stat;
 }
}
