package dev.y700.duallab;

import dev.y700.duallab.AssetSource.TapArea;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Check a complete, already authenticated pack before exposing it to recognition. */
final class AssetCheck {
    private AssetCheck(){}

    // Never mistake a transient read error in the APK for a damaged update.
    static final class Invalid extends IOException {
        Invalid(String label){super("识图资源无效 "+label);}
        Invalid(String label,Exception cause){this(label);initCause(cause);}
    }
    private static void require(boolean valid,String label)throws Invalid{
        if(!valid)throw new Invalid(label);
    }
    private static byte[] file(Map<String,byte[]> files,String name)throws IOException{
        byte[] data=files.get(name);
        require(data!=null&&data.length>0&&data.length<=1024*1024,name);
        return data;
    }
    private static boolean inside(int x,int y,int w,int h){
        return w>0&&h>0&&w<=1280&&h<=720&&x>=0&&y>=0&&x<=1280-w&&y<=720-h;
    }

    private static final class Template {
        final String key;
        final int x,y,w,h;
        final double score;
        Template(String line)throws Invalid{
            // The optional fourth column is provenance, never a path to open.
            require(line.length()<=512,"模板行长度");
            String[] f=line.split(" +");
            require(f.length==3||f.length==4,"模板列数");
            key=f[0];
            String[] box=f[1].split(",",-1);
            require(box.length==4,key);
            try{
                x=Integer.parseInt(box[0]);y=Integer.parseInt(box[1]);
                w=Integer.parseInt(box[2]);h=Integer.parseInt(box[3]);
                score=Double.parseDouble(f[2]);
            }catch(NumberFormatException e){throw new Invalid(key,e);}
            require(inside(x,y,w,h)&&score>=.6&&score<=1,key);
        }
        void compare(Template base)throws Invalid{
            // Compare doubled centers; a long, thin ROI can evade an area limit alone.
            int drift=TapArea.guarded(key)?TapArea.EXTRA:40;
            require(base!=null&&Math.abs(2*(x-base.x)+w-base.w)<=2*drift
                    &&Math.abs(2*(y-base.y)+h-base.h)<=2*drift&&w<=base.w+80&&h<=base.h+80
                    &&w*h<=2*base.w*base.h,key);
            boolean veto=key.equals("I_ACCEPT")||key.equals("AD_CLOSE_RED")||key.equals("UI_BACK_RED");
            require(score>=base.score&&score<=base.score+(veto?0:.03),key);
        }
    }

    // Compare the full set of possible centers, not just the ROI center.
    // radiusGrowth uses unclipped spans so an edge cannot hide a larger search.
    private static void guard(Map<String,TapArea> limits,String key,TapArea stock,TapArea candidate,
                              boolean radiusGrowth)throws Invalid{
        TapArea limit=stock.limit(key);
        require(limit.contains(candidate),key);
        if(key.equals("I_ACCEPT"))require(candidate.top==stock.top&&candidate.bottom==stock.bottom,key);
        if(TapArea.startsBattle(key))require(!radiusGrowth,key);
        require(limits.put(key,limit)==null,key);
    }

    static Map<String,TapArea> validate(Map<String,byte[]> files,AssetSource builtin)throws IOException{
        Map<String,TapArea> limits=new HashMap<>();
        Map<String,Template> stock=new HashMap<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(builtin.open("templates.txt"),StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;){
                Template base=new Template(line);
                require(stock.put(base.key,base)==null,base.key);
            }
        }
        require(!stock.isEmpty()&&files.size()==stock.size()+3,"文件数量");
        try{new EntryAnchors(new ByteArrayInputStream(file(files,"entry.dat")));}
        catch(IOException e){throw new Invalid("entry.dat",e);}
        try(DataInputStream expected=new DataInputStream(new BufferedInputStream(builtin.open("controls.dat")))){
            controls(file(files,"controls.dat"),expected,limits);
        }
        byte[] index=file(files,"templates.txt");
        require(index.length<=64*1024,"templates.txt");
        BufferedReader in=new BufferedReader(new InputStreamReader(new ByteArrayInputStream(index),StandardCharsets.US_ASCII));
        int pixels=0;
        byte[] header=new byte[24];
        ByteBuffer size=ByteBuffer.wrap(header);
        for(String line;(line=in.readLine())!=null;){
            Template value=new Template(line);
            Template base=stock.remove(value.key);
            value.compare(base);
            String name=value.key+".png";
            try(DataInputStream image=new DataInputStream(builtin.open(name))){image.readFully(header);}
            int bw=size.getInt(16),bh=size.getInt(20);
            byte[] image=file(files,name);
            pixels+=png(value,image,bw,bh);
            if(TapArea.guarded(value.key)){
                ByteBuffer info=ByteBuffer.wrap(image);
                int w=info.getInt(16),h=info.getInt(20);
                guard(limits,value.key,TapArea.centers(base.x,base.y,base.w,base.h,bw,bh),
                    TapArea.centers(value.x,value.y,value.w,value.h,w,h),
                    value.w-w>base.w-bw||value.h-h>base.h-bh);
            }
            require(pixels<=2*1024*1024,"模板总面积");
        }
        require(stock.isEmpty(),"缺少模板");
        return Collections.unmodifiableMap(limits);
    }

    // Several checks refer to fixed columns within a control crop.
    private static void controls(byte[] data,DataInputStream expected,Map<String,TapArea> limits)throws IOException{
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
        while(in.available()>0){
            expected.mark(1);
            require(expected.read()!=-1,"多余控件");
            expected.reset();
            String key=expected.readUTF();
            int cx=expected.readInt(),cy=expected.readInt(),cw=expected.readInt(),ch=expected.readInt();
            int rx=expected.readInt(),ry=expected.readInt();
            double min=expected.readDouble();
            try{require(key.equals(in.readUTF())&&in.available()>=32,key);}
            catch(EOFException|UTFDataFormatException bad){throw new Invalid(key,bad);}
            int x=in.readInt(),y=in.readInt(),w=in.readInt(),h=in.readInt(),dx=in.readInt(),dy=in.readInt();
            double score=in.readDouble();
            int drift=TapArea.guarded(key)?TapArea.EXTRA:40;
            require(inside(x,y,w,h)&&w==cw&&h==ch&&Math.abs(x-cx)<=drift&&Math.abs(y-cy)<=drift,key);
            require(dx>=0&&dx<=Math.min(1280,rx+32)&&dy>=0&&dy<=Math.min(720,ry+32),key);
            require(score>=Math.max(.75,min)&&score<=Math.min(1,min+.03),key);
            if(TapArea.guarded(key)){
                guard(limits,key,TapArea.centers(cx-rx,cy-ry,cw+2*rx,ch+2*ry,cw,ch),
                    TapArea.centers(x-dx,y-dy,w+2*dx,h+2*dy,w,h),dx>rx||dy>ry);
            }
            int n=w*h;
            if(expected.skipBytes(n)!=n)throw new EOFException(key);
            require(in.available()>=n,key);
            int offset=data.length-in.available();
            int i=1;
            while(i<n&&data[offset+i]==data[offset])i++;
            require(i<n&&in.skipBytes(n)==n,key);
        }
        require(expected.read()==-1,"缺少控件");
    }

    private static final long PNG=0x89504e470d0a1a0aL;
    private static String chunk(String key,ByteBuffer b,CRC32 crc)throws Invalid{
        int len=b.getInt(),pos=b.position();
        require(len>=0&&len<=b.remaining()-8,key);
        String kind=new String(b.array(),pos,4,StandardCharsets.US_ASCII);
        crc.reset();crc.update(b.array(),pos,len+4);
        b.position(pos+4+len);
        require(b.getInt()==(int)crc.getValue(),key);
        if(pos==12)require(kind.equals("IHDR")&&len==13,key);
        return kind;
    }

    // Publisher only. Strip color metadata before signing without re-encoding IDAT.
    // Validate the resulting files with the regular client check before use.
    static byte[] forDistribution(byte[] png)throws IOException{
        ByteBuffer b=ByteBuffer.wrap(png);
        require(png.length>=33&&b.getLong()==PNG,"PNG");
        CRC32 crc=new CRC32();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        int start=0;
        boolean image=false;
        while(b.remaining()>=12){
            int pos=b.position();
            switch(chunk("PNG",b,crc)){
                case "IDAT":image=true;break;
                case "iCCP":case "gAMA":case "cHRM":case "sBIT":
                    require(!image&&b.position()-pos<=4096+12,"PNG");
                    out.write(png,start,pos-start);
                    start=b.position();
                    break;
                case "IEND":
                    require(image&&!b.hasRemaining(),"PNG");
                    if(start==0)return png;
                    out.write(png,start,png.length-start);
                    return out.toByteArray();
            }
        }
        throw new Invalid("PNG 不完整");
    }

    private static boolean nearSize(int value,int base){
        return 4L*value>=3L*base&&4L*value<=5L*base;
    }

    // Only non-interlaced, 8-bit RGB/RGBA crops. Check dimensions before any
    // decompression, and limit the decoded pixel budget independently of ZIP size.
    private static int png(Template roi,byte[] data,int baseW,int baseH)throws IOException{
        String key=roi.key;
        ByteBuffer b=ByteBuffer.wrap(data);
        require(data.length>=33&&b.getLong()==PNG,key);
        int width=b.getInt(16),height=b.getInt(20),type=data[25];
        require(width>=2&&height>=2&&width<=roi.w&&height<=roi.h&&width*height<=128*1024,key);
        require(nearSize(width,baseW)&&nearSize(height,baseH),key);
        if(key.equals("DAILY_PACKET"))require(width==30&&height==32,key);
        if(key.equals("MAIL_PROMPT"))require(width==378&&height==68,key);
        if(key.equals("MAIN_GOTO_EXPLORATION_1"))require(width<=350&&height<=175,key);
        if(key.equals("MAIN_GOTO_MALL")||key.equals("MAIN_GOTO_FRIENDS"))require(width<=1090&&height<=145,key);
        require(data[24]==8&&(type==2||type==6)&&data[26]==0&&data[27]==0&&data[28]==0,key);

        CRC32 crc=new CRC32();
        ByteArrayOutputStream compressed=new ByteArrayOutputStream();
        while(b.remaining()>=12){
            int pos=b.position(),len=b.getInt(pos);
            String kind=chunk(key,b,crc);
            if(pos==8)continue;
            switch(kind){
                case "IDAT":compressed.write(data,pos+8,len);break;
                case "IEND":
                    require(len==0&&!b.hasRemaining()&&compressed.size()>0,key);
                    scan(key,compressed.toByteArray(),width,height,type==2?3:4);
                    return width*height;
                case "sRGB":require(compressed.size()==0&&len==1&&(data[pos+8]&255)<=3,key);break;
                case "pHYs":require(compressed.size()==0&&len==9&&(data[pos+16]&255)<=1,key);break;
                default:throw new Invalid("不支持的 PNG 数据 "+key);
            }
        }
        throw new Invalid("PNG 不完整 "+key);
    }

    private static void scan(String key,byte[] compressed,int w,int h,int channels)throws IOException{
        int stride=1+channels*w,limit=stride*h;
        byte[] raw=new byte[limit+1];
        Inflater z=new Inflater();
        try{
            z.setInput(compressed);
            int n=0;
            while(!z.finished()&&n<raw.length){
                int count=z.inflate(raw,n,raw.length-n);
                require(count>0||z.finished(),key);
                n+=count;
            }
            require(z.finished()&&z.getRemaining()==0&&n==limit,key);
        }catch(DataFormatException e){throw new Invalid("PNG 像素损坏 "+key,e);}
        finally{z.end();}
        // TM_CCOEFF_NORMED cannot discriminate a constant crop. A constant
        // channel has a known residual for each PNG filter, so we can reject
        // blank/transparent images without allocating a second decoded bitmap.
        // Require opaque alpha everywhere: Android premultiplies before RGB
        // extraction, which can otherwise erase all of the encoded contrast.
        boolean contrast=false;
        for(int row=0;row<limit;row+=stride){
            int filter=raw[row]&255;
            require(filter<=4,key);
            for(int i=1;i<stride;i++){
                int band=(i-1)%channels,value=raw[row+i]&255;
                if(band!=3&&contrast)continue;
                int color=band==3?255:raw[1+band]&255;
                boolean left=i>channels,above=row>0;
                int residual;
                switch(filter){
                    case 0:residual=color;break;
                    case 1:residual=left?0:color;break;
                    case 2:residual=above?0:color;break;
                    case 3:residual=color-((left?color:0)+(above?color:0))/2;break;
                    default:residual=left||above?0:color; // Paeth on a flat image
                }
                if(band==3)require(value==residual,key);
                else contrast|=value!=residual;
            }
        }
        require(contrast,key);
    }
}
