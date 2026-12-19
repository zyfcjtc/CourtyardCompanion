package dev.y700.duallab;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.HashSet;
import java.util.Set;

/** Decode only the fields needed from GitHub's latest release endpoint. */
final class UpdateJson {
 private UpdateJson(){}

 static UpdateRelease parse(String json,String currentVersion)throws IOException{
  if(json==null)return null;
  if(json.length()>512*1024)throw new IOException("版本信息过大");
  if(json.trim().equals("null"))return null;
  UpdateRelease.Metadata m=new UpdateRelease.Metadata();
  try(JsonReader in=new JsonReader(new StringReader(json))){
   in.setLenient(false);
   in.beginObject();
   Set<String> fields=new HashSet<>();
   while(in.hasNext()){
    switch(field(in,fields)){
     case "tag_name":m.tag=text(in);break;
     case "draft":m.draft=flag(in);break;
     case "prerelease":m.prerelease=flag(in);break;
     case "url":m.api=text(in);break;
     case "html_url":m.page=text(in);break;
     case "body":m.body=optional(in);break;
     case "assets":
      in.beginArray();
      while(in.hasNext())m.assets.add(asset(in));
      in.endArray();break;
     default:in.skipValue();
    }
   }
   in.endObject();
   if(in.peek()!=JsonToken.END_DOCUMENT)throw invalid();
  }catch(IllegalStateException|NumberFormatException e){throw invalid();}
  return UpdateRelease.select(m,currentVersion);
 }

 private static UpdateRelease.Asset asset(JsonReader in)throws IOException{
  UpdateRelease.Asset a=new UpdateRelease.Asset();
  in.beginObject();
  Set<String> fields=new HashSet<>();
  while(in.hasNext()){
   switch(field(in,fields)){
    case "name":a.name=text(in);break;
    case "state":a.state=text(in);break;
    case "url":a.api=text(in);break;
    case "browser_download_url":a.url=text(in);break;
    case "digest":a.digest=optional(in);break;
    case "size":
     if(in.peek()!=JsonToken.NUMBER)throw invalid();
     String n=in.nextString();
     if(n.matches("[0-9]{1,10}"))a.size=Long.parseLong(n);
     break;
    default:in.skipValue();
   }
  }
  in.endObject();
  return a;
 }
 private static String field(JsonReader in,Set<String> seen)throws IOException{
  String key=in.nextName();
  if(!seen.add(key))throw invalid();
  return key;
 }
 private static boolean flag(JsonReader in)throws IOException{
  if(in.peek()!=JsonToken.BOOLEAN)throw invalid();
  return in.nextBoolean();
 }
 private static String text(JsonReader in)throws IOException{
  if(in.peek()!=JsonToken.STRING)throw invalid();
  return in.nextString();
 }
 private static String optional(JsonReader in)throws IOException{
  if(in.peek()!=JsonToken.NULL)return text(in);
  in.nextNull();return null;
 }
 private static IOException invalid(){return new IOException("无法解析版本信息");}
}
