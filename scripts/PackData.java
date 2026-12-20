package dev.y700.duallab;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.security.spec.ECGenParameterSpec;
import java.util.regex.*;

/** Offline publisher. The check command uses a throwaway key and writes no publishable files. */
public final class PackData {
 private static String hex(byte[] b){
  StringBuilder value=new StringBuilder();
  for(byte item:b)value.append(String.format(Locale.ROOT,"%02x",item&255));
  return value.toString();
 }
 static byte[] payload(Path root,byte[] rules)throws IOException{
  Map<String,byte[]> files=new TreeMap<>();
  Path folder=root.resolve("assets");
  for(String row:Files.readAllLines(root.resolve("scripts/assets.sha256"),StandardCharsets.US_ASCII)){
   String[] pair=row.split(" +");
   if(pair.length!=2)throw new IOException("素材清单格式错误");
   String file=pair[1];
   if(file.equals("NOTICE.txt")||file.equals("OAS-LICENSE.txt"))continue;
   if(!file.matches("[A-Z0-9_]+\\.png|templates\\.txt|controls\\.dat|entry\\.dat"))throw new IOException("未知素材");
   Path p=folder.resolve(file);
   if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>1024*1024)throw new IOException("无效素材 "+file);
   byte[] bytes=Files.readAllBytes(p);
   if(!hex(DataPack.digest(bytes)).equals(pair[0])||files.containsKey(file))throw new IOException("素材未通过校验 "+file);
   files.put(file,file.endsWith(".png")?AssetCheck.forDistribution(bytes):bytes);
  }
  DailyRules.parse(rules);
  AssetCheck.validate(files,name->Files.newInputStream(folder.resolve(name)));
  files.put("daily.rules",rules);
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  DataOutputStream out=new DataOutputStream(bytes);
  for(Map.Entry<String,byte[]> e:files.entrySet()){
   out.writeByte(e.getKey().length());out.writeBytes(e.getKey());
   out.writeInt(e.getValue().length);out.write(e.getValue());
  }
  if(bytes.size()>DataPack.MAX_BYTES)throw new IOException("资源包过大");
  return bytes.toByteArray();
 }
 static byte[] index(byte[] payload,KeyPair key,String channel,long revision,int min,int max)throws Exception{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  DataOutputStream out=new DataOutputStream(bytes);
  out.writeUTF(DataPack.DOMAIN);out.writeUTF(DataPack.APPLICATION);out.writeUTF(channel);
  out.write(DataPack.digest(key.getPublic().getEncoded()));
  out.writeLong(revision);out.writeInt(min);out.writeInt(max);
  out.writeInt(payload.length);out.write(DataPack.digest(payload));
  byte[] body=bytes.toByteArray();
  Signature signer=Signature.getInstance("SHA256withECDSA");
  signer.initSign(key.getPrivate());signer.update(body);
  bytes.reset();out.writeShort(body.length);out.write(body);out.write(signer.sign());
  return bytes.toByteArray();
 }
 static int build(Path root)throws IOException{
  String gradle=new String(Files.readAllBytes(root.resolve("build.gradle")),StandardCharsets.UTF_8);
  Matcher m=Pattern.compile("(?m)^\\s*versionCode\\s+([0-9]+)\\s*$").matcher(gradle);
  if(!m.find())throw new IOException("缺少 versionCode");
  int code=Integer.parseInt(m.group(1));
  if(code<=0||m.find())throw new IOException("构建号不明确");
  return code;
 }
 private static KeyPair credentials(InputStream stream,char[] password)throws Exception{
  try{
   KeyStore store=KeyStore.getInstance("PKCS12");
   store.load(stream,password);
   if(store.size()!=1)throw new IOException("请选择只含一个资源签名身份的密钥库");
   String alias=store.aliases().nextElement();
   if(!store.isKeyEntry(alias))throw new IOException("需要单独的资源签名密钥");
   PublicKey key=store.getCertificate(alias).getPublicKey();
   if(!"EC".equals(key.getAlgorithm()))throw new IOException("仅支持独立的 P-256 资源签名密钥");
   return new KeyPair(key,(PrivateKey)store.getKey(alias,password));
  }finally{Arrays.fill(password,'\0');}
 }
 private static KeyPair credentials()throws Exception{
  String path=System.getenv("CC_DATA_KEYSTORE");
  if(path==null||path.isEmpty())throw new IOException("请配置独立的 CC_DATA_KEYSTORE");
  try(InputStream stream=Files.newInputStream(Paths.get(path))){
   if(System.console()!=null)return credentials(stream,System.console().readPassword("资源签名口令 "));
   // Non-interactive signing accepts one line on stdin. Never use APK credentials.
   char[] input=new char[1024];
   try{
    Reader r=new InputStreamReader(System.in,StandardCharsets.UTF_8);
    int n=0,c;
    while((c=r.read())!=-1&&c!='\n'&&c!='\r'){
     if(n==input.length)throw new IOException("口令过长");
     input[n++]=(char)c;
    }
    if(n==0)throw new IOException("未提供资源签名口令");
    return credentials(stream,Arrays.copyOf(input,n));
   }finally{Arrays.fill(input,'\0');}
  }
 }
 static KeyPair ephemeral()throws GeneralSecurityException{
  KeyPairGenerator gen=KeyPairGenerator.getInstance("EC");
  gen.initialize(new ECGenParameterSpec("secp256r1"));
  return gen.generateKeyPair();
 }
 static String encode(PublicKey key){return Base64.getEncoder().encodeToString(key.getEncoded());}
 static byte[] payload(Path root)throws IOException{
  Path rules=root.resolve("assets/daily.rules");
  if(!Files.isRegularFile(rules,LinkOption.NOFOLLOW_LINKS)||Files.size(rules)>4096)throw new IOException("日常规则文件无效");
  return payload(root,Files.readAllBytes(rules));
 }
 // Used by the JVM replay so Vision reads from an authenticated in-memory pack.
 static DataPack check(Path root)throws Exception{
  KeyPair key=ephemeral();
  int code=build(root);
  byte[] bytes=payload(root);
  byte[] header=index(bytes,key,"test",DataPack.MIN_REVISION,code,code);
  DataPack.Trust trust=DataPack.Trust.parse("test",encode(key.getPublic()));
  DataPack pack=DataPack.decode(DataPack.verify(header,trust,code),bytes,name->Files.newInputStream(root.resolve("assets").resolve(name)));
  System.out.println("资源包校验通过 · build "+code+" · "+bytes.length+" bytes");
  return pack;
 }
 public static void main(String[] args)throws Exception{
  Path root=Paths.get("");
  if(args.length==1&&"--check".equals(args[0])){check(root);return;}
  if(args.length!=3||!("--sign".equals(args[0])||"--sign-test".equals(args[0])))throw new IllegalArgumentException("请通过 pack_data.sh 选择打包模式");
  publish(root,Paths.get(args[2]),args[0].equals("--sign"),Long.parseLong(args[1]),PackData::credentials);
 }
 interface Identity {KeyPair read()throws Exception;}
 static void publish(Path root,Path baseline,boolean stable,long revision,Identity identity)throws Exception{
  String channel=stable?"stable":"test";
  if(revision<DataPack.MIN_REVISION)throw new IOException("无效资源编号");
  // One tagged APK per output. Never treat changed working-tree templates as that APK's baseline.
  int code=build(baseline);
  Properties config=new Properties();
  try(InputStream in=Files.newInputStream(baseline.resolve("scripts/resource-keys.properties"))){config.load(in);}
  DataPack.Trust trust=DataPack.Trust.parse(channel,config.getProperty(channel,""));
  for(int branch=0;stable&&branch<2;branch++){
   Path prior=baseline.resolve("previous-"+branch+".cc");
   if(Files.exists(prior)&&(Files.size(prior)>DataPack.MAX_INDEX||
       DataPack.verify(Files.readAllBytes(prior),trust,code).revision>=revision))throw new IOException("资源编号必须递增");
  }
  byte[] bytes=payload(root);
  AssetSource stock=name->Files.newInputStream(baseline.resolve("assets").resolve(name));
  KeyPair key=identity.read();
  byte[] header=index(bytes,key,channel,revision,code,code);
  DataPack.decode(DataPack.verify(header,trust,code),bytes,stock);
  Path out=root.resolve("dist").resolve("data-"+channel+"-b"+code+"-"+revision);
  Files.createDirectories(out.getParent());Files.createDirectory(out);
  Path shard=Files.createDirectories(out.resolve(stable?"v1":"v1/test").resolve("b"+code));
  Files.copy(root.resolve("LICENSE"),out.resolve("LICENSE"));
  Files.copy(root.resolve("NOTICE"),out.resolve("NOTICE"));
  for(String name:new String[]{"NOTICE.txt","OAS-LICENSE.txt"})Files.copy(root.resolve("assets").resolve(name),shard.resolve(name));
  Files.write(shard.resolve(revision+".ccdata"),bytes,StandardOpenOption.CREATE_NEW);
  Files.write(shard.resolve("index.cc"),header,StandardOpenOption.CREATE_NEW);
  System.out.println("仅生成本地文件 "+out);
 }
}
