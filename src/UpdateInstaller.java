package dev.y700.duallab;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

/** The downloader checks the digest and calls verify on ready.apk before each installation. */
final class UpdateInstaller {
 private UpdateInstaller(){}
 private static final AtomicReference<Uri> verified=new AtomicReference<>();

 private static byte[][] signers(PackageInfo info){
  Signature[] active=info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
  if(active==null)return null;
  byte[][] certificates=new byte[active.length][];
  for(int i=0;i<active.length;i++)if(active[i]!=null)certificates[i]=active[i].toByteArray();
  return certificates;
 }

 @SuppressWarnings("deprecation") // The int flag overloads also support Android 12L.
 static void verify(Context context,File apk,String expectedVersion)throws IOException{
  verified.set(null);
  try{
   if(apk==null||!apk.isFile()||apk.length()==0)throw new IOException("未找到完整的更新包");
   Uri snapshot=UpdateProvider.snapshot(apk);
   PackageManager pm=context.getPackageManager();
   int flags=PackageManager.GET_SIGNING_CERTIFICATES;
   PackageInfo current=pm.getPackageInfo(context.getPackageName(),flags);
   PackageInfo next=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
   if(current==null||!context.getPackageName().equals(current.packageName))
    throw new IOException("无法确认当前应用信息");
   if(next==null||next.applicationInfo==null)throw new IOException("无法解析更新包，请重新下载");
   UpdateIdentity.verify(current.packageName,current.getLongVersionCode(),signers(current),
     next.packageName,next.getLongVersionCode(),signers(next),next.versionName,expectedVersion);
   if(next.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT)
    throw new IOException("更新包需要更高的 Android 版本");
   if((next.applicationInfo.flags&ApplicationInfo.FLAG_TEST_ONLY)!=0||
      next.splitNames!=null&&next.splitNames.length>0)
    throw new IOException("请使用可独立安装的正式版 APK");
   UpdateIdentity.checkAbi(apk,Build.SUPPORTED_ABIS);
   if(!snapshot.equals(UpdateProvider.snapshot(apk)))throw new IOException("更新包已变化，请重新下载");
   verified.set(snapshot);
  }catch(PackageManager.NameNotFoundException|RuntimeException error){
   throw new IOException("无法验证更新包，请重新下载",error);
  }
 }

 static boolean allowed(Context context){
  try{return context.getPackageManager().canRequestPackageInstalls();}
  catch(SecurityException denied){return false;}
 }

 static void settings(Activity activity){
  Intent intent=new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
     Uri.fromParts("package",activity.getPackageName(),null));
  try{activity.startActivity(intent);}
  catch(RuntimeException error){throw new IllegalStateException("无法打开安装权限设置，请在系统设置中允许此来源",error);}
 }

 @SuppressWarnings("deprecation")
 static void install(Activity activity,File apk){
  if(!allowed(activity))throw new IllegalStateException("请先在系统设置中允许此来源安装应用");
  try{
   if(apk==null||!UpdateProvider.ready(activity).equals(apk.getCanonicalFile()))
    throw new IOException("更新包路径无效");
   Uri snapshot=UpdateProvider.snapshot(apk);
   if(!snapshot.equals(verified.getAndSet(null)))throw new IOException("更新包已变化");
   Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(snapshot,UpdateProvider.MIME)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   // Do not grant our URI to a third-party APK viewer or a generic chooser.
   PackageManager pm=activity.getPackageManager();
   int flags=PackageManager.MATCH_SYSTEM_ONLY|PackageManager.MATCH_DEFAULT_ONLY;
   for(ResolveInfo match:pm.queryIntentActivities(intent,flags)){
    ActivityInfo handler=match.activityInfo;
    if(handler==null||!handler.exported||
       pm.checkPermission(Manifest.permission.INSTALL_PACKAGES,handler.packageName)!=PackageManager.PERMISSION_GRANTED)continue;
    activity.startActivity(intent.setClassName(handler.packageName,handler.name));
    return;
   }
  }catch(IOException error){throw new IllegalStateException("更新包已失效，请重新下载",error);}
  catch(RuntimeException error){throw new IllegalStateException("无法打开系统安装器，请检查安装权限",error);}
  throw new IllegalStateException("未找到可用的系统安装器");
 }
}
