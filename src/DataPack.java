package dev.y700.duallab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;

/** A signed, build-bounded index and a flat uncompressed bundle. No executable payloads. */
final class DataPack {
 static final int MAX_BYTES=6*1024*1024,MAX_INDEX=2048;
 static final String DOMAIN="CourtyardCompanion/data/v1";
 static final String APPLICATION="dev.y700.duallab";
 // A future APK can retire obsolete revisions even on a fresh installation.
 static final long MIN_REVISION=1;
 static final class Invalid extends IOException {
  Invalid(String message){super(message);}
  Invalid(IOException cause){super(cause);}
 }
 static final class Incompatible extends IOException {}

 /** X.509 SubjectPublicKeyInfo entries compiled into each build. Never read keys from the network. */
 static final class Trust {
  final String channel;
  private final PublicKey[] keys;
  private Trust(String channel,PublicKey[] keys){this.channel=channel;this.keys=keys;}
  static Trust parse(String channel,String encoded)throws IOException{
   String[] list=encoded.split(",",-1);
   if(!("test".equals(channel)||"stable".equals(channel))||encoded.isEmpty()||list.length>2)
    throw new IOException("资源公钥配置无效");
   PublicKey[] keys=new PublicKey[list.length];
   try{
    KeyFactory factory=KeyFactory.getInstance("EC");
    AlgorithmParameters params=AlgorithmParameters.getInstance("EC");
    params.init(new ECGenParameterSpec("secp256r1"));
    ECParameterSpec p256=params.getParameterSpec(ECParameterSpec.class);
    for(int i=0;i<list.length;i++){
     ECPublicKey key=(ECPublicKey)factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(list[i])));
     ECParameterSpec curve=key.getParams();
     if(!p256.getCurve().equals(curve.getCurve())||!p256.getGenerator().equals(curve.getGenerator())
        ||!p256.getOrder().equals(curve.getOrder())||p256.getCofactor()!=curve.getCofactor()
        ||i>0&&keys[0].equals(key))throw new IOException("资源公钥必须是不同的 P-256 公钥");
     keys[i]=key;
    }
   }catch(GeneralSecurityException|IllegalArgumentException e){throw new IOException("无法读取资源公钥",e);}
   return new Trust(channel,keys);
  }
  private byte[] verify(byte[] body,byte[] sig)throws IOException{
   try{
    for(PublicKey key:keys){
     Signature verifier=Signature.getInstance("SHA256withECDSA");
     verifier.initVerify(key);verifier.update(body);
     if(verifier.verify(sig))return digest(key.getEncoded());
    }
   }catch(SignatureException malformed){throw new Invalid("资源签名无效");}
   catch(GeneralSecurityException unavailable){throw new IOException("无法验证资源签名",unavailable);}
   throw new Invalid("资源签名不匹配");
  }
 }
 static final class Index {
  final long revision;
  final int size;
  private final byte[] hash;
  private Index(long revision,int size,byte[] hash){this.revision=revision;this.size=size;this.hash=hash;}
 }
 final long revision;
 final AssetSource source;
 final DailyRules rules;

 DataPack(AssetSource builtin){revision=0;source=builtin;rules=DailyRules.DEFAULT;}
 private DataPack(long version,Map<String,byte[]> files,DailyRules rules,Map<String,AssetSource.TapArea> limits){
  revision=version;this.rules=rules;
  source=new AssetSource(){
   @Override public TapArea tapLimit(String key,TapArea local){return limits.get(key);}
   @Override public InputStream open(String name)throws IOException{
    byte[] bytes=files.get(name);
    if(bytes==null)throw new FileNotFoundException("资源包缺少识图文件");
    return new ByteArrayInputStream(bytes);
   }
  };
 }
 static Index verify(byte[] index,Trust trust,long build)throws IOException{
  if(index.length>MAX_INDEX||index.length<4)throw new Invalid("资源清单长度异常");
  DataInputStream in=new DataInputStream(new ByteArrayInputStream(index));
  byte[] body=take(in,in.readUnsignedShort(),256);
  byte[] signer=trust.verify(body,take(in,in.available(),128));
  try{
   in=new DataInputStream(new ByteArrayInputStream(body));
   if(!DOMAIN.equals(in.readUTF())||!APPLICATION.equals(in.readUTF())||!trust.channel.equals(in.readUTF())
       ||!MessageDigest.isEqual(signer,take(in,32,32)))throw new Invalid("资源签名身份不符");
   long revision=in.readLong();
   int min=in.readInt(),max=in.readInt(),size=in.readInt();
   byte[] hash=take(in,32,32);
   if(in.available()!=0||revision<1||size<=0||size>MAX_BYTES||min<1||max<min)
    throw new Invalid("资源清单无效");
   if(build<min||build>max||revision<MIN_REVISION)throw new Incompatible();
   return new Index(revision,size,hash);
  }catch(EOFException|UTFDataFormatException malformed){throw new Invalid(malformed);}
 }
 static DataPack decode(Index index,byte[] data,AssetSource builtin)throws IOException{
  if(data.length!=index.size||!MessageDigest.isEqual(index.hash,digest(data)))throw new Invalid("资源内容校验失败");
  Map<String,byte[]> files=new HashMap<>();
  DailyRules parsed;
  try{
   DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
   while(in.available()>0){
    String name=new String(take(in,in.readUnsignedByte(),96),StandardCharsets.US_ASCII);
    if(files.size()>=200||!name.matches("[A-Z0-9_]+[.]png|templates[.]txt|controls[.]dat|entry[.]dat|daily[.]rules")||files.containsKey(name))
     throw new Invalid("资源文件名或数量无效");
    files.put(name,take(in,in.readInt(),MAX_BYTES));
   }
   parsed=DailyRules.parse(files.remove("daily.rules"));
  }catch(Invalid malformed){throw malformed;}
  catch(IOException malformed){throw new Invalid(malformed);}
  // A read error in the APK baseline is transient and must not delete the local update.
  try{return new DataPack(index.revision,files,parsed,AssetCheck.validate(files,builtin));}
  catch(AssetCheck.Invalid malformed){throw new Invalid(malformed);}
 }
 static byte[] digest(byte[] bytes)throws IOException{
  try{return MessageDigest.getInstance("SHA-256").digest(bytes);}
  catch(NoSuchAlgorithmException e){throw new IOException(e);}
 }
 private static byte[] take(DataInputStream in,int length,int max)throws IOException{
  if(length<=0||length>max||length>in.available())throw new Invalid("资源长度无效");
  byte[] bytes=new byte[length];in.readFully(bytes);return bytes;
 }
}
