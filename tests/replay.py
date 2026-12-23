# Compile production recognition on JVM with disk-backed I/O in lieu of Android bitmaps.
from pathlib import Path
import argparse
import subprocess as sp
import tempfile
parser=argparse.ArgumentParser()
parser.add_argument("--endurance-seconds",type=int,default=0)
parser.add_argument("--identity-cycles", type=int, default=0)
parser.add_argument("--scrolls", type=Path, metavar="FRAMES",
                    help="replay only raw 1280x720 spirit and kirin PNGs in FRAMES")
parser.add_argument("--data-pack",action="store_true",help="use the signed and decoded working-tree pack in Vision")
options=parser.parse_args()
duration=options.endurance_seconds
if options.scrolls and (not options.scrolls.is_dir() or duration or options.identity_cycles):
    parser.error("--scrolls requires a frame directory and runs separately from endurance and identity checks")
if not 0<=options.identity_cycles<=240 or (duration and options.identity_cycles):
    parser.error("select either identity cycles (1–240) or an endurance duration")
if not 0<=duration<=14400:
    parser.error("duration must be 0–14400 seconds")
s=Path("src/Vision.java").read_text()
s=s.replace("import android.graphics.*;", "import java.awt.Point; import org.opencv.imgcodecs.Imgcodecs;").replace("import org.opencv.android.Utils;","")
s=s.replace('loadLibrary("opencv_java4")','loadLibrary("opencv_java490")')
source_factory = 'name->new FileInputStream("assets/"+name)'
if options.data_pack:
    source_factory = "verifiedPack()"
    helper = """ private static AssetSource verifiedPack()throws IOException{
  try{return PackData.check(java.nio.file.Paths.get("")).source;}
  catch(Exception e){throw new IOException("Cannot load test pack",e);}
 }
"""
    s=s.replace(' Vision(AssetSource assets)', helper+' Vision(AssetSource assets)')
s=s.replace(' Vision(AssetSource assets)', ' Vision()throws IOException{this('+source_factory+');}\n Vision(AssetSource assets)')
s=s[:s.index('    try(InputStream stream')] + '''    try(InputStream stream=assets.open(f[0]+".png")){
     byte[] bytes=new byte[stream.available()];
     new DataInputStream(stream).readFully(bytes);
     org.opencv.core.MatOfByte image=new org.opencv.core.MatOfByte(bytes);
     try{
      Mat input=Imgcodecs.imdecode(image,Imgcodecs.IMREAD_COLOR);
      try{Imgproc.cvtColor(input,b.rgb,Imgproc.COLOR_BGR2RGB);}finally{input.release();}
     }finally{image.release();}
    }
''' + s[s.index("   }\n  }\n  try(DataInputStream"):]
s=s.replace('ref.getHeight()','ref.rows()').replace('ref.getWidth()','ref.cols()')
s=s[:s.index(" Bitmap snapshot")]+''' Mat snapshot(int x,int y,int w,int h){
  Mat area=frame.submat(y,y+h,x,x+w);
  try{return area.clone();}finally{area.release();}
 }
''' +s[s.index(" boolean same"):]
s=s.replace('Bitmap ref','Mat ref').replace('Bitmap remembered','Mat remembered').replace('List<Bitmap>','List<Mat>')
s=s.replace('Bitmap inviteCard(', 'Mat inviteCard(').replace('Bitmap incoming(', 'Mat incoming(')
s=s.replace('Utils.bitmapToMat(ref,raw);Imgproc.cvtColor(raw,rgb,Imgproc.COLOR_RGBA2RGB);','ref.copyTo(rgb);')
s=s.replace('Utils.bitmapToMat(ref,raw);','ref.copyTo(raw);').replace('Imgproc.COLOR_RGBA2GRAY','Imgproc.COLOR_RGB2GRAY')
import hashlib,os
ort=Path(os.environ.get("ORT_DESKTOP", "out/v098/onnxruntime-desktop.jar"))
if not ort.is_file() or hashlib.sha256(ort.read_bytes()).hexdigest()!="41bb3b51b6a2e489cd39f538d5a1c74e4333845ab1ccad63e752b6f19ebeee45":
    raise SystemExit("请指定 ORT_DESKTOP 指向已校验的 onnxruntime-1.22.0.jar")
cp="out/cv-test.jar:"+str(ort)
jdk="tools/amazon-corretto-17.jdk/Contents/Home/bin/"
def compile_replay(destination, extra):
    if options.data_pack:
        extra = [*extra, "src/AssetCheck.java","src/DataPack.java","scripts/PackData.java"]
    source=destination/"Vision.java"
    source.write_text(s, encoding="utf-8")
    sp.run([jdk+"javac","--release","8","-encoding","UTF-8","-cp",cp,"-d",destination,source,
            "src/AssetSource.java","src/DailyRules.java","src/Battle.java","src/ScrollFloor.java","src/Renewal.java","src/DailyFinish.java",
            "tests/DailyShop.java","tests/DailyShopReplay.java","src/NameReader.java","src/NameGlyph.java",
            "src/EntryAnchors.java","src/EntryPatch.java",
            "tests/NameReaderReplay.java","tests/NameGlyphReplay.java","tests/Replay.java",*extra],check=True)

if options.scrolls:
    # Isolate these classes from the ordinary replay and use its native library read-only.
    scratch=Path("out/v013/scrolltest")
    scratch.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=scratch) as folder:
        compile_replay(Path(folder),["tests/ScrollReplay.java"])
        sp.run([jdk+"java","-Djava.library.path=out/host","-cp",cp+":"+folder,
                "dev.y700.duallab.ScrollReplay",options.scrolls],check=True)
    raise SystemExit(0)

compile_replay(Path("out/host"),["tests/EnduranceReplay.java","tests/IdentityReplay.java"])
sp.run([jdk+"java","-Djava.library.path=out/host","-cp",cp+":out/host","dev.y700.duallab.Replay"],check=True)
if duration:
    sp.run([jdk+"java","-Xms24m","-Xmx96m","-XX:MaxDirectMemorySize=16m",
            "-Djava.library.path=out/host","-cp",cp+":out/host",
            "dev.y700.duallab.EnduranceReplay",str(duration)],check=True)
if options.identity_cycles:
    sp.run([jdk+"java","-Xms24m","-Xmx96m","-XX:MaxDirectMemorySize=16m",
            "-Djava.library.path=out/host","-cp",cp+":out/host",
            "dev.y700.duallab.IdentityReplay",str(options.identity_cycles)],check=True)
