# Compile production recognition on JVM with disk-backed I/O in lieu of Android bitmaps.
from pathlib import Path
import subprocess as sp
s=Path("src/Vision.java").read_text()
s=s.replace("import android.content.res.AssetManager;", "import java.awt.Point;").replace("import android.graphics.*;", "import org.opencv.imgcodecs.Imgcodecs;").replace("import org.opencv.android.Utils;","")
s=s.replace('loadLibrary("opencv_java4")','loadLibrary("opencv_java490")').replace('Vision(AssetManager assets)','Vision()').replace('assets.open("templates.txt")','new FileInputStream("assets/templates.txt")').replace('assets.open("controls.dat")','new FileInputStream("assets/controls.dat")')
s=s[:s.index('    try(InputStream stream')] + '''    b.rgb=Imgcodecs.imread("assets/"+f[0]+".png");
    Imgproc.cvtColor(b.rgb,b.rgb,Imgproc.COLOR_BGR2RGB);
''' + s[s.index("    icons.put(f[0]"):]
s=s.replace('ref.getHeight()','ref.rows()').replace('ref.getWidth()','ref.cols()')
s=s[:s.index(" Bitmap snapshot")]+''' Mat snapshot(int x,int y,int w,int h){return frame.submat(y,y+h,x,x+w).clone();}
''' +s[s.index(" boolean same"):]
s=s.replace('Bitmap ref','Mat ref').replace('Bitmap remembered','Mat remembered').replace('List<Bitmap>','List<Mat>')
s=s.replace('Utils.bitmapToMat(ref,raw);Imgproc.cvtColor(raw,rgb,Imgproc.COLOR_RGBA2RGB);','ref.copyTo(rgb);')
s=s.replace('Utils.bitmapToMat(ref,raw);','ref.copyTo(raw);').replace('Imgproc.COLOR_RGBA2GRAY','Imgproc.COLOR_RGB2GRAY')
Path("out/host/Vision.java").write_text(s)
jdk="tools/amazon-corretto-17.jdk/Contents/Home/bin/"
sp.run([jdk+"javac","-cp","out/cv-test.jar","-d","out/host","out/host/Vision.java","tests/Replay.java"],check=True)
sp.run([jdk+"java","-Djava.library.path=out/host","-cp","out/cv-test.jar:out/host","dev.y700.duallab.Replay"],check=True)
