package dev.y700.duallab;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import static dev.y700.duallab.Replay.*;

/** Optional, bounded, real-time host replay. Uses only local captures. One worker, no device input. */
final class EnduranceReplay {
 private static final String[] scenes={"duo","room","ready","win","treasure","map"};
 private static boolean verify(int scene,int i){
  switch(scene){
   case 0:return v.picker()&&v.level()==11;
   case 1:return v.pairedRoom()&&v.privateRoom()&&v.has("ROOM11")&&v.fireEnabled()==(i==0);
   case 2:return v.has("READY")&&v.has("PREP_ICON")&&!v.has("FORMATION");
   case 3:return v.has("VICTORY")&&!v.has("FALSE");
   case 4:return v.has("TREASURE")&&!v.has("FALSE");
   default:return v.has("SOUL_MAP","EXPLORATION_GOTO_SOUL_ZONE")&&!v.has("FALSE","REWARD","WIN");
  }
 }
 private static void sample(Mat[] slides,int n){
  int pos=n%slides.length;
  upload(slides[pos],Imgproc.COLOR_RGB2RGBA);
  if(!verify(pos/2,pos%2))throw new AssertionError("scene="+pos+" sample="+n);
 }
 // A separate JVM per configuration. Fixed work, no sleeps, disk I/O or reloads
 // in the measured interval. Process CPU includes OpenCV's native worker threads.
 private static void benchmark(Mat[] slides,String threads,int cycles){
  int warmup=2*slides.length,frames=cycles*slides.length;
  long[] times=new long[frames];
  com.sun.management.OperatingSystemMXBean os=
    ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean.class);
  for(int i=0;i<warmup;i++)sample(slides,i);
  long cpu=os.getProcessCpuTime(),total=0;
  for(int i=0;i<frames;i++){
   long start=System.nanoTime();
   sample(slides,i);
   times[i]=System.nanoTime()-start;
   total+=times[i];
  }
  long end=os.getProcessCpuTime();
  if(cpu<0||end<cpu)throw new IllegalStateException("Process CPU time unavailable");
  Arrays.sort(times);
  String backend="unknown";
  for(String line:Core.getBuildInformation().split("\n"))if(line.trim().startsWith("Parallel framework:"))
   backend=line.substring(line.indexOf(':')+1).trim().replace(' ','_');
  System.out.println("PASS requested="+threads+" reported="+Core.getNumThreads()+" backend="+backend+
    " warmup="+warmup+" frames="+frames+" mean_us="+total/frames/1000+
    " p95_us="+times[(frames*95-1)/100]/1000+" cpu_us="+(end-cpu)/frames/1000);
 }
 public static void main(String[] args)throws Exception{
  boolean bench="--bench-threads".equals(args[0]);
  if(bench&&args.length!=3)throw new IllegalArgumentException("--bench-threads default|1|2 cycles");
  String threads=bench?args[1]:"1";
  int seconds=bench?0:Integer.parseInt(args[0]),cycles=bench?Integer.parseInt(args[2]):0;
  if(bench){
   if(!threads.matches("default|1|2")||cycles<1||cycles>100)throw new IllegalArgumentException("Invalid benchmark settings");
  }else if(seconds<1||seconds>14400)throw new IllegalArgumentException("1–14400 seconds");
  v=new Vision();
  if(!threads.equals("default"))Core.setNumThreads(Integer.parseInt(threads));
  wire=new Mat(720,1280,CvType.CV_8UC4,rgba);
  Mat[] slides=new Mat[scenes.length*2];
  long start=System.nanoTime(),next=start,limit=start+TimeUnit.SECONDS.toNanos(seconds),report=start;
  int n=0,cycle=0;long maxNs=0,totalNs=0;
  try{
   for(int i=0;i<slides.length;i++){load(scenes[i/2],i%2);slides[i]=v.frame.clone();}
   if(bench){benchmark(slides,threads,cycles);return;}
   System.out.println("pid="+ManagementFactory.getRuntimeMXBean().getName().split("@")[0]+" seconds="+seconds);
   while(System.nanoTime()<limit){
    long begin=System.nanoTime();
    sample(slides,n);
    n++;long delta=System.nanoTime()-begin;maxNs=Math.max(maxNs,delta);totalNs+=delta;
    if(n%1200==0){
     v.close();
     if(!v.frame.empty()||!v.gray.empty()||!v.scores.empty()||!v.icons.isEmpty())throw new AssertionError("release");
     v=new Vision();cycle++;
    }
    long now=System.nanoTime();
    if(now>=report){
     System.out.println("elapsed_s="+(now-start)/1000000000L+" frames="+n+" reloads="+cycle+
      " mean_us="+(totalNs/n/1000)+" max_ms="+maxNs/1000000+" heap_kb="+
      (Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1024);
     report=now+59900000000L;
    }
    next=Math.max(next+500000000L,now);
    TimeUnit.NANOSECONDS.sleep(Math.max(0,Math.min(next,limit)-System.nanoTime()));
   }
  }finally{v.close();wire.release();for(Mat m:slides)if(m!=null)m.release();}
  System.out.println("PASS elapsed_s="+(System.nanoTime()-start)/1000000000L+" frames="+n+" reloads="+cycle+" mean_us="+(totalNs/n/1000)+" max_ms="+maxNs/1000000);
 }
}
