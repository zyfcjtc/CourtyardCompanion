package dev.y700.duallab;

import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

public final class AssetCheckTest {
    private static final Path BASE=Paths.get("assets");
    private static final Map<String,byte[]> files=new HashMap<>();
    private static final AssetSource builtin=name->Files.newInputStream(BASE.resolve(name));
    private static int passed;
    private static final List<String> accepted=new ArrayList<>();

    private static void reject(String reason,String key,byte[] data)throws IOException{
        Map<String,byte[]> bad=new HashMap<>(files);
        if(data==null)bad.remove(key);else bad.put(key,data);
        reject(reason,bad,builtin);
    }
    private static void reject(String reason,Map<String,byte[]> bad,AssetSource baseline)throws IOException{
        try{AssetCheck.validate(bad,baseline);}
        catch(AssetCheck.Invalid expected){passed++;return;}
        accepted.add(reason);
    }
    private static byte[] replace(String before,String after){
        String text=new String(files.get("templates.txt"),StandardCharsets.US_ASCII);
        if(!text.contains(before))throw new AssertionError("fixture "+before);
        return text.replace(before,after).getBytes(StandardCharsets.US_ASCII);
    }
    private static byte[] corrupt(String name,int index){
        byte[] data=files.get(name).clone();
        data[index]^=1;return data;
    }
    private static void reviseCrc(byte[] png,int start){
        ByteBuffer buf=ByteBuffer.wrap(png);
        int length=buf.getInt(start);
        CRC32 crc=new CRC32();crc.update(png,start+4,length+4);
        buf.putInt(start+8+length,(int)crc.getValue());
    }
    private static int control(byte[] controls,String name)throws IOException{
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(controls));
        while(in.available()>0){
            if(in.readUTF().equals(name))return controls.length-in.available();
            in.skipBytes(8);
            int w=in.readInt(),h=in.readInt();
            in.skipBytes(16+w*h);
        }
        throw new AssertionError("control fixture "+name);
    }
    private static byte[] crop(int w,int h)throws IOException{
        BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,0xffffff);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        ImageIO.write(image,"png",bytes);
        return bytes.toByteArray();
    }
    private static byte[] withChunk(byte[] png,String type,byte[] body){
        ByteBuffer b=ByteBuffer.allocate(png.length+12+body.length);
        b.put(png,0,33).putInt(body.length).put(type.getBytes(StandardCharsets.US_ASCII)).put(body);
        reviseCrc(b.array(),33);
        b.position(33+12+body.length);b.put(png,33,png.length-33);
        return b.array();
    }
    private static byte[] moveControl(String name,int x,int y,int dx,int dy)throws IOException{
        byte[] data=files.get("controls.dat").clone();
        int pos=control(data,name);
        ByteBuffer b=ByteBuffer.wrap(data);
        for(int delta:new int[]{x,y,0,0,dx,dy}){
            b.putInt(pos,b.getInt(pos)+delta);
            pos+=4;
        }
        return data;
    }
    private static void guardedTargets()throws IOException{
        Map<String,byte[]> ok=new HashMap<>(files);
        ok.put("templates.txt",replace("643,345,231,320","651,337,231,320"));
        ok.put("controls.dat",moveControl("FIGHT_BTN",8,-8,0,0));
        AssetCheck.validate(ok,builtin);
        ok.put("templates.txt",replace("113,225,63,280","105,225,63,280"));
        ok.put("controls.dat",moveControl("HANA_CLAIM",-4,3,4,5));
        AssetCheck.validate(ok,builtin);
        reject("confirmation x+9","templates.txt",replace("643,345,231,320","652,345,231,320"));
        reject("drift hidden by narrower box","templates.txt",replace("643,345,231,320","661,345,213,320"));
        reject("drift hidden by narrower radius","controls.dat",moveControl("FIGHT_BTN",9,0,-1,0));
        reject("confirmation y-9","templates.txt",replace("643,345,231,320","643,336,231,320"));
        reject("widened around same center","templates.txt",replace("643,345,231,320","634,345,249,320"));
        reject("invite x-9","templates.txt",replace("113,225,63,280","104,225,63,280"));
        reject("invite vertical drift","templates.txt",replace("113,225,63,280","113,226,63,280"));
        reject("team fire x-9","templates.txt",replace("1179,602,81,74","1170,602,81,74"));
        reject("team fire search growth","FIRE.png",crop(79,74));
        reject("solo fire search growth","templates.txt",replace("1122,572,131,124","1122,572,133,124"));
        reject("daily expenses","templates.txt",replace("1116,588,93,98","1107,588,93,98"));
        reject("invite friend","templates.txt",replace("473,505,409,121","473,514,409,121"));
        // A smaller image also widens the range of possible match centers.
        ok=new HashMap<>(files);
        ok.put("UI_CONFIRM.png",crop(163,66));
        AssetCheck.validate(ok,builtin);
        ok.put("templates.txt",replace("643,345,231,320","644,345,231,320"));
        reject("shift plus smaller crop",ok,builtin);
        reject("odd crop boundary","UI_CONFIRM.png",crop(162,66));
        for(String key:new String[]{"FIGHT_BTN","SC_FIRE1","SC_FIRE2","READY"}){
            reject("fire radius x "+key,"controls.dat",moveControl(key,0,0,1,0));
            reject("fire radius y "+key,"controls.dat",moveControl(key,0,0,0,1));
        }
        for(String key:new String[]{"MAX_CONFIRM","YES_BUTTON","HANA_CLAIM","ROOM_CREATE",
                                    "SIX_RIGHT","SC_DEPLOY","FORMATION","AGAIN"}){
            reject("drift "+key,"controls.dat",moveControl(key,0,-9,0,0));
            reject("combined reach "+key,"controls.dat",moveControl(key,5,0,4,0));
        }
    }
    private static void budget()throws IOException{
        // The real corpus is far below the limit, even with every side enlarged by 25%.
        Map<String,byte[]> many=new HashMap<>();
        many.put("controls.dat",files.get("controls.dat"));
        many.put("entry.dat",files.get("entry.dat"));
        byte[] crop=crop(320,390);
        AssetSource baseline=name->new ByteArrayInputStream(many.get(name));
        StringBuilder index=new StringBuilder();
        for(int i=1;i<=17;i++){
            index.append("CROP_").append(i).append(" 0,0,320,390 0.8\n");
            many.put("CROP_"+i+".png",crop);
            if(i<16)continue;
            many.put("templates.txt",index.toString().getBytes(StandardCharsets.US_ASCII));
            if(i==16)AssetCheck.validate(many,baseline);
            else reject("total pixel budget",many,baseline);
        }
    }
    public static void main(String[] args)throws Exception{
        if(!Files.exists(BASE.resolve("templates.txt"))&&!Files.exists(Paths.get("scripts/assets.sha256"))){
            System.out.println("Hot assets: no bundled recognition pack, skipped");return;
        }
        for(String name:new String[]{"templates.txt","controls.dat","entry.dat"})
            files.put(name,Files.readAllBytes(BASE.resolve(name)));
        for(String line:Files.readAllLines(BASE.resolve("templates.txt"))){
            String name=line.split(" ")[0]+".png";
            files.put(name,AssetCheck.forDistribution(Files.readAllBytes(BASE.resolve(name))));
        }
        AssetCheck.validate(files,builtin);
        for(String chunk:new String[]{"iCCP","gAMA","cHRM","sBIT"}){
            byte[] source=files.get("FIRE.png");
            byte[] annotated=withChunk(source,chunk,new byte[]{1,2,3,4});
            reject("color metadata "+chunk,"FIRE.png",annotated);
            if(!Arrays.equals(AssetCheck.forDistribution(annotated),source))throw new AssertionError(chunk);
            annotated[41]^=1;
            try{AssetCheck.forDistribution(annotated);throw new AssertionError("ignored CRC of "+chunk);}
            catch(AssetCheck.Invalid expected){passed++;}
        }
        for(String missing:new String[]{"templates.txt","controls.dat","FIRE.png"}){
            IOException unavailable=new IOException("temporary APK read failure");
            try{
                AssetCheck.validate(files,name->{
                    if(name.equals(missing))throw unavailable;
                    return builtin.open(name);
                });
                throw new AssertionError("ignored APK read failure "+missing);
            }catch(IOException expected){if(expected!=unavailable)throw expected;}
        }
        Map<String,byte[]> changed=new HashMap<>(files);
        changed.put("templates.txt",replace("1162,595,77,112 0.8","1182,595,77,112 0.82"));
        byte[] controls=files.get("controls.dat");
        int pos=control(controls,"LANTERN");
        byte[] shifted=controls.clone();
        ByteBuffer.wrap(shifted).putInt(pos,675).putInt(pos+16,157).putDouble(pos+24,.81);
        changed.put("controls.dat",shifted);
        AssetCheck.validate(changed,builtin);

        guardedTargets();
        reject("UI_CONFIRM full screen","templates.txt",replace("643,345,231,320","0,0,1280,720"));
        reject("UI_CONFIRM weak","templates.txt",replace("231,320 0.81","231,320 0.6"));
        reject("YARD_CLOSE moved","templates.txt",replace("1110,12,164,146","0,0,164,146"));
        reject("center X drift","templates.txt",replace("643,345,231,320","684,345,231,320"));
        reject("center Y drift","templates.txt",replace("643,345,231,320","643,304,231,320"));
        reject("2x area","templates.txt",replace("1162,595,77,112","1141,550,119,160"));
        reject("slim full-width search","templates.txt",replace("643,345,231,320","258,472,1000,66"));
        reject("I_ACCEPT disabled","templates.txt",replace("63,280 0.85","63,280 1.0"));
        reject("AD_CLOSE_RED disabled","templates.txt",replace("215,121 0.8","215,121 1.0"));
        reject("UI_BACK_RED weakened","templates.txt",replace("383,254 0.8","383,254 0.81"));
        reject("higher threshold","templates.txt",replace("77,112 0.8","77,112 0.84"));
        for(String key:new String[]{"MAX_CONFIRM","MAX_PROMPT","SIX_RIGHT","HANA_CLAIM","YARD_TREE"}){
            int start=control(controls,key);
            reject("lower "+key,"controls.dat",ByteBuffer.wrap(controls.clone()).putDouble(start+24,.75).array());
            reject("full radius "+key,"controls.dat",ByteBuffer.wrap(controls.clone()).putInt(start+16,1280).putInt(start+20,720).array());
        }
        reject("control raised","controls.dat",ByteBuffer.wrap(controls.clone()).putDouble(pos+24,.84).array());
        for(int offset:new int[]{0,4,16,20}){
            int orig=ByteBuffer.wrap(controls).getInt(pos+offset);
            reject("control drift "+offset,"controls.dat",ByteBuffer.wrap(controls.clone()).putInt(pos+offset,orig+(offset<16?41:33)).array());
        }
        reject("crop too small","FIRE.png",crop(60,74));
        reject("crop too wide","YARD_NOTE.png",crop(34,31));
        reject("crop too high","YARD_NOTE.png",crop(27,39));
        Map<String,byte[]> packet=new HashMap<>(files);
        packet.put("templates.txt",replace("247,507,30,32","247,507,31,32"));
        packet.put("DAILY_PACKET.png",crop(31,32));
        reject("DAILY_PACKET locked size",packet,builtin);
        reject("MAIL_PROMPT locked size","MAIL_PROMPT.png",crop(378,67));
        reject("text chunk","FIRE.png",withChunk(files.get("FIRE.png"),"tEXt",new byte[]{65,0,66}));
        budget();
        reject("extra file","script.dex",new byte[]{1});
        reject("path","../FIRE.png",files.get("FIRE.png"));
        reject("missing png","FIRE.png",null);
        reject("missing entry","entry.dat",null);
        reject("invalid entry","entry.dat",corrupt("entry.dat",100));
        reject("renamed template","templates.txt",replace("YARD_NOTE ","FAKE_NOTE "));
        reject("duplicate template","templates.txt",replace("YARD_NOTE ","MAIN_SCROLL_CLOSE "));
        reject("bad template position","templates.txt",replace("1162,595","1204,595"));
        reject("integer overflow","templates.txt",replace("1162,595","2147483647,595"));
        reject("invalid ROI","templates.txt",replace("1162,595,77,112","1162,595,2,2"));
        for(String threshold:new String[]{"NaN","Infinity","1.1","0.01","-0.1","0.8garbage"})
            reject("template threshold "+threshold,"templates.txt",replace("77,112 0.8","77,112 "+threshold));
        reject("wrong control name","controls.dat",corrupt("controls.dat",2));
        reject("incomplete controls","controls.dat",Arrays.copyOf(controls,controls.length-1));
        reject("trailing control","controls.dat",Arrays.copyOf(controls,controls.length+1));
        for(int offset:new int[]{0,4,8,12,16,20})
            reject("control geometry "+offset,"controls.dat",ByteBuffer.wrap(controls.clone()).putInt(pos+offset,Integer.MAX_VALUE).array());
        for(double threshold:new double[]{Double.NaN,.749,1.01})
            reject("control score","controls.dat",ByteBuffer.wrap(controls.clone()).putDouble(pos+24,threshold).array());
        byte[] flat=controls.clone();
        Arrays.fill(flat,pos+32,pos+32+49*76,(byte)99);
        reject("blank control","controls.dat",flat);

        byte[] png=files.get("FIRE.png");
        reject("truncated png","FIRE.png",Arrays.copyOf(png,33));
        reject("png trailer","FIRE.png",Arrays.copyOf(png,png.length+1));
        reject("png checksum","FIRE.png",corrupt("FIRE.png",29));
        BufferedImage blank=new BufferedImage(81,74,BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream encoded=new ByteArrayOutputStream();
        ImageIO.write(blank,"png",encoded);
        reject("empty RGBA image","FIRE.png",encoded.toByteArray());
        for(int y=0;y<74;y++)for(int x=0;x<81;x++)blank.setRGB(x,y,0xff334455);
        encoded.reset();
        ImageIO.write(blank,"png",encoded);
        reject("flat color","FIRE.png",encoded.toByteArray());
        // Android's premultiplied decode turns transparent red and opaque
        // black into the same RGB value before matching.
        for(int y=0;y<74;y++)for(int x=0;x<81;x++)blank.setRGB(x,y,x<12?0x00ff0000:0xff000000);
        encoded.reset();
        ImageIO.write(blank,"png",encoded);
        reject("RGB collapses after premultiplication","FIRE.png",encoded.toByteArray());
        // Validation must inspect alpha after the first contrast was found.
        for(int y=0;y<74;y++)for(int x=0;x<12;x++)blank.setRGB(x,y,0xffff0000);
        blank.setRGB(80,73,0xfe000000);
        encoded.reset();
        ImageIO.write(blank,"png",encoded);
        reject("partial alpha on final pixel","FIRE.png",encoded.toByteArray());
        byte[] huge=png.clone();
        ByteBuffer.wrap(huge).putInt(16,Integer.MAX_VALUE);reviseCrc(huge,8);
        reject("oversized png","FIRE.png",huge);
        int idat=8;
        while(ByteBuffer.wrap(png).getInt(idat+4)!=0x49444154)idat+=12+ByteBuffer.wrap(png).getInt(idat);
        byte[] invalid=corrupt("FIRE.png",idat+8);reviseCrc(invalid,idat);
        reject("corrupt deflate stream with valid CRC","FIRE.png",invalid);
        if(!accepted.isEmpty())throw new AssertionError("Accepted "+accepted);
        System.out.println("Hot assets: current and recalibrated packs accepted, "+passed+" invalid packs rejected");
    }
}
