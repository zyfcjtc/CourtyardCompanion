package dev.y700.duallab;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStat;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/** The provider serves a single file. No part of an incoming URI becomes a path. */
public final class UpdateProvider extends ContentProvider {
 static final Uri ROOT=Uri.parse("content://dev.y700.duallab.updates");
 static final String MIME="application/vnd.android.package-archive";

 @Override public void attachInfo(Context context,ProviderInfo info){
  if(info.exported||!info.grantUriPermissions)throw new SecurityException("更新文件共享配置错误");
  super.attachInfo(context,info);
 }

 @Override public boolean onCreate(){return true;}

 static File ready(Context context)throws FileNotFoundException{
  try{
   File file=new File(context.getCacheDir().getCanonicalFile(),"updates/ready.apk");
   if(file.equals(file.getCanonicalFile())&&file.isFile()&&file.length()>0)return file;
  }catch(IOException ignored){}
  throw new FileNotFoundException("更新包不可用");
 }

 // Bind a temporary grant to this particular download. An atomic replacement of
 // ready.apk must not change what an already launched installer is allowed to read.
 private static Uri snapshot(StructStat stat){
  String id=stat.st_dev+"-"+stat.st_ino+"-"+stat.st_size+"-"+stat.st_mtime+"-"+stat.st_mtim.tv_nsec;
  return ROOT.buildUpon().appendPath(id).appendPath("ready.apk").build();
 }
 static Uri snapshot(File file)throws FileNotFoundException{
  try{return snapshot(Os.stat(file.getPath()));}
  catch(ErrnoException e){throw new FileNotFoundException("无法读取更新包");}
 }

 private File resolve(Uri uri)throws FileNotFoundException{
  File file=ready(getContext());
  if(!snapshot(file).equals(uri))throw new FileNotFoundException("更新包地址已失效");
  return file;
 }

 @Override public String getType(Uri uri){
  try{resolve(uri);return MIME;}catch(FileNotFoundException missing){return null;}
 }

 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException("只允许读取更新包");
  ParcelFileDescriptor fd=ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
  try{
   if(snapshot(Os.fstat(fd.getFileDescriptor())).equals(uri))return fd;
  }catch(ErrnoException ignored){}
  try{fd.close();}catch(IOException ignored){}
  throw new FileNotFoundException("更新包已变化");
 }

 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
  String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
  MatrixCursor cursor=new MatrixCursor(columns,1);
  File file;
  try{file=resolve(uri);}catch(FileNotFoundException missing){return cursor;}
  Object[] values=new Object[columns.length];
  for(int i=0;i<columns.length;i++){
   if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))values[i]=file.getName();
   else if(OpenableColumns.SIZE.equals(columns[i]))values[i]=file.length();
  }
  cursor.addRow(values);
  return cursor;
 }

 @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
 @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
 @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
}
