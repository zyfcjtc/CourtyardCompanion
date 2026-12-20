package dev.y700.duallab;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Compile beside the real Frames.java. Advance the capture and worker queues explicitly. */
public final class FramesRegression {
    static int passed, failed;
    static void check(boolean yes,String label) {
        if (yes) {passed++;return;}
        failed++;
        System.out.println("FAIL "+label);
    }
    static boolean zero(ByteBuffer b) {
        ByteBuffer all=b.duplicate();
        all.clear();
        while (all.hasRemaining()) if (all.getLong()!=0) return false;
        return true;
    }
    static void serial() {
        Main a=new Main();
        Preview l=a.slots[0].preview,r=a.slots[1].preview;
        a.take(l,1000,false);
        check(l.reads==0 && a.work.isEmpty(),"idle skips GPU readback");
        a.bot.running=true;a.active=false;a.take(l,1000,false);
        check(l.reads==0,"disabled host");
        a.active=true;a.take(new Preview(0),1000,false);
        check(a.work.isEmpty(),"detached preview");
        a.take(l,1000,false);
        check(l.reads==1 && l.check==1450 && a.work.size()==1,"task capture and 450 ms cutoff");
        a.take(r,1010,false);
        check(r.reads==0 && r.check==0 && a.work.size()==1,"busy worker drops input without charging cooldown");
        a.bot.during=()->a.take(r,1020,false);
        a.work.next();a.bot.during=null;
        check(r.reads==0 && a.work.isEmpty(),"no reentrant capture from worker");
        check(a.bot.ok==1 && a.bot.lastSide==0 && a.bot.lastBuffer==l.last,"left reads direct buffer without copy");
        a.take(r,1030,false);a.work.next();
        check(a.bot.ok==2 && a.bot.lastSide==1 && r.last==l.last,"right reuses released left buffer");
        a.take(l,1449,false);check(a.work.isEmpty(),"cooldown before boundary");
        a.take(l,1450,false);a.work.next();check(a.bot.ok==3,"cooldown equality");
        a.bot.after=3000;a.take(l,2500,false);
        check(a.work.isEmpty(),"consumer-specific cooldown respected");
    }
    static void namesOnly() {
        Main a=new Main();
        Preview p=a.slots[0].preview;
        a.names.enabled=true;
        a.take(p,1000,true);
        check(p.reads==0,"static picker never used for manual names");
        a.take(p,1000,false);a.work.next();
        check(a.names.scans==1&&zero(p.last)&&p.check==2200,"infrequent cleared manual name sample");
        a.take(p,2199,false);check(a.work.isEmpty(),"manual scan rate limit");
        a.bot.running=true;a.take(p,2200,false);a.work.next();
        check(a.names.scans==1&&a.bot.ok==1,"active task takes precedence");
        a.bot.running=false;a.auto.mask=1;a.take(p,2800,false);a.work.next();
        check(a.names.scans==1&&a.auto.ok==1,"login takes precedence");
    }
    static void blockedWorker()throws Exception {
        Main a=new Main();
        Preview l=a.slots[0].preview,r=a.slots[1].preview;
        CountDownLatch entered=new CountDownLatch(1),unlock=new CountDownLatch(1);
        AtomicReference<Throwable> fault=new AtomicReference<>();
        a.auto.mask=3;
        a.auto.during=()->{
            entered.countDown();
            try{if(!unlock.await(3,TimeUnit.SECONDS))throw new AssertionError("stalled worker");}
            catch(InterruptedException e){throw new AssertionError(e);}
        };
        l.during=()->a.take(r,1000,false);
        a.take(l,1000,false);
        check(r.reads==0 && a.work.size()==1,"readSample cannot recursively lease the buffer");
        Thread worker=new Thread(()->{try{a.work.next();}catch(Throwable t){fault.set(t);}});
        worker.start();
        try{
            if(!entered.await(3,TimeUnit.SECONDS))throw new AssertionError("worker never started");
            for(int n=1;n<=100;n++)a.take(r,1000+n,false);
            check(r.reads==0 && a.work.isEmpty(),"concurrent worker drops a burst of 100 frames");
        }finally{unlock.countDown();worker.join(4000);}
        check(!worker.isAlive() && fault.get()==null && zero(l.last),"worker release and clear visible on capture thread");
        a.auto.during=null;a.take(r,1200,false);a.work.next();
        check(a.auto.ok==2 && r.last==l.last && zero(r.last),"other display can immediately take the same buffer");
    }
    static void routing(){
        Main a=new Main();
        Preview p=a.slots[0].preview;
        a.bot.running=true;
        a.take(p,1000,true);check(p.reads==0,"entryOnly excludes tasks");
        a.login.mask=1;
        a.take(p,1000,true);check(p.reads==0,"entryOnly excludes learned button");
        a.auto.mask=1;a.take(p,1000,true);
        check(p.check==1240,"entry 240 ms cutoff");
        a.work.next();
        check(a.auto.ok==1 && a.login.ok==0 && a.bot.ok==0,"auto entry wins");
        check(a.auto.pickerOnly,"only allow static picker recognition on a repeated frame");
        check(zero(p.last),"auto entry zeroes complete frame");
        a.take(p,1239,false);check(a.work.isEmpty(),"entry cutoff - 1");
        a.take(p,1240,false);a.work.next();
        check(a.auto.ok==2 && !a.auto.pickerOnly,"entry is also first on ordinary capture");
        a.auto.mask=0;
        a.take(p,1480,false);a.work.next();
        check(a.login.ok==1 && a.bot.ok==0 && p.check==1930,"button beats task, 450 ms");
        check(zero(p.last),"button zeroes complete frame");
        a.login.mask=0;a.take(p,1930,false);a.work.next();
        check(a.bot.ok==1,"fallback to task");
    }
    static void freshness(){
        Main a=new Main();
        Preview p=a.slots[0].preview;
        a.auto.mask=1;
        a.take(p,1000,false);a.time+=1199;a.work.next();
        check(a.auto.ok==1,"auto just fresh");
        a.take(p,3000,false);a.time+=1200;a.work.next();
        check(a.auto.ok==1 && zero(p.last),"auto stale limit and zero");
        p.during=()->a.auto.epoch++;
        a.take(p,5000,false);p.during=null;a.work.next();
        check(a.auto.ok==1 && zero(p.last),"restart during GPU read: original epoch forwarded");
        a.take(p,6000,false);a.auto.mask=0;a.auto.epoch++;a.login.mask=1;a.work.next();
        check(a.auto.ok==1 && a.login.ok==0 && zero(p.last),"cancelled auto not transferred to new login");
        a.take(p,7000,false);a.time+=1200;a.work.next();
        check(a.login.ok==0 && zero(p.last),"button stale limit and zero");
        a.take(p,9000,false);a.login.epoch++;a.work.next();
        check(a.login.ok==0 && zero(p.last),"button epoch restart");
        a.take(p,10000,false);a.active=false;a.work.next();
        check(a.login.ok==0 && zero(p.last),"host stopped while queued");
        a.active=true;a.take(p,11000,false);a.slots[0].preview=new Preview(0);a.work.next();
        check(a.login.ok==0 && zero(p.last),"preview replaced while queued");
        a.slots[0].preview=p;a.login.mask=0;a.bot.running=true;
        a.take(p,12000,false);a.time+=1299;a.work.next();check(a.bot.ok==1,"task just fresh");
        a.take(p,14000,false);a.time+=1300;a.work.next();check(a.bot.ok==1,"task expiry boundary");
        a.take(p,16000,false);a.bot.generation++;a.work.next();check(a.bot.ok==1,"task restart");
        a.take(p,17000,false);a.bot.generationFrame++;a.work.next();check(a.bot.ok==1,"task step changed");
        a.take(p,18000,false);a.bot.manual=true;a.work.next();check(a.bot.ok==1,"task paused");
        a.bot.manual=false;a.take(p,19000,false);a.work.next();check(a.bot.ok==2,"next frame after stale drops");
    }
    static void lifetime()throws Exception {
        Main a=new Main();Preview p=a.slots[0].preview;
        Vision first=a.bot.v=a.frames.vision();
        check(a.frames.vision()==first,"vision lazy singleton");
        a.auto.mask=1;a.take(p,1000,false);a.work.next();ByteBuffer previous=p.last;
        a.frames.releaseIfIdle();a.work.next();check(first.closeCount==0,"busy automatic entry retained");
        a.auto.mask=0;a.login.mask=1;
        a.frames.releaseIfIdle();a.work.next();check(first.closeCount==0,"busy learned button retained");
        a.login.mask=0;
        a.frames.releaseIfIdle();a.bot.running=true;a.work.next();
        check(first.closeCount==0 && a.bot.v==first,"handoff to task before release runs");
        a.take(p,2000,false);a.work.next();check(p.last==previous,"no buffer churn on handoff");
        a.bot.running=false;a.frames.releaseIfIdle();a.frames.releaseIfIdle();
        check(first.closeCount==0,"release runs on worker");
        a.work.next();a.work.next();
        check(first.closeCount==1 && a.bot.v==null,"idle close once and clear task reference");
        check(a.frames.vision()!=first,"fresh vision after release");
        a.bot=null;a.auto.mask=1;a.take(p,3000,false);a.work.next();
        check(previous!=p.last,"new buffer allocated only after idle release");
        a.auto.mask=0;a.frames.releaseIfIdle();a.work.next();
        check(a.work.isEmpty(),"idle release also works without bot");
    }
    static void update()throws Exception {
        Main a=new Main();
        Vision original=a.frames.vision();
        check(original.assets==a.hot.source(),"initial source");
        a.hot.assets=name->null;
        Vision changed=a.frames.vision();
        check(original.closeCount==1&&changed!=original&&changed.assets==a.hot.source(),"same worker adopts new pack");
        check(changed==a.frames.vision()&&changed.closeCount==0,"stable source keeps current vision");
    }
    static void failures() {
        Main a=new Main();Preview p=a.slots[0].preview;
        a.auto.mask=1;
        a.auto.during=()->{throw new IllegalStateException("consumer");};
        a.take(p,1000,false);
        try{a.work.next();}catch(IllegalStateException expected){}
        check(zero(p.last),"consumer exception wipes login pixels");
        a.auto.during=null;a.take(p,2000,false);a.work.next();
        check(a.auto.ok==2,"consumer exception releases lease");
        p.during=()->{throw new IllegalStateException("readSample");};
        try{a.take(p,3000,false);}catch(IllegalStateException expected){}
        p.during=null;
        check(zero(p.last),"readSample partial-write exception wipes login pixels");
        a.take(p,4000,false);a.work.next();check(a.auto.ok==3,"capture recovers after readSample exception");
        a.work.reject=true;
        try{a.take(p,5000,false);}catch(RejectedExecutionException expected){}
        check(zero(p.last),"rejected scheduling wipes login pixels");
        a.work.reject=false;a.take(p,6000,false);
        check(a.work.size()==1,"rejected scheduling releases inUse");
        if(!a.work.isEmpty())a.work.next();
    }
    public static void main(String[] args)throws Exception {
        serial();namesOnly();blockedWorker();routing();freshness();lifetime();update();failures();
        System.out.println("Frames: "+passed+" checks passed, "+failed+" failed");
        if(failed!=0)throw new AssertionError(failed+" regression(s)");
    }
}

final class Queue extends ArrayDeque<Runnable> implements Executor {
    boolean reject;
    public void execute(Runnable r){if(reject)throw new RejectedExecutionException("shutdown");addLast(r);}
    void next(){removeFirst().run();}
}
final class Main {
    static final class Slot {Preview preview;Slot(int i){preview=new Preview(i);}}
    Slot[] slots={new Slot(0),new Slot(1)};
    AutoEntry auto=new AutoEntry(this);EntryLogin login=new EntryLogin(this);Tasks bot=new Tasks(this);
    Queue work=new Queue();boolean active=true;long time;
    TestNames names=new TestNames();
    Frames frames=new Frames(this);
    Hot hot=new Hot();
    static class Hot {
        AssetSource assets=name->null;
        AssetSource source(){return assets;}
    }
    void take(Preview p,long now,boolean only){time=now;frames.sample(p,now,only);}
}
final class Preview {
    int slot,reads;long check;ByteBuffer last;Runnable during;
    Preview(int slot){this.slot=slot;}
    void readSample(ByteBuffer b){
        if(!b.isDirect()||b.position()!=0||b.remaining()!=1280*720*4)throw new AssertionError("bad capture buffer");
        last=b;reads++;
        for(int j=0;j<b.capacity();j+=8)b.putLong(j,0x1122334455667788L+slot);
        if(during!=null)during.run();
    }
}
class Receiver {
    Main a;int ok,lastSide;ByteBuffer lastBuffer;Runnable during;
    Receiver(Main owner){a=owner;}
    void use(int i,ByteBuffer frame){
        long value=0x1122334455667788L+i;
        if(frame.getLong(0)!=value||frame.getLong(frame.capacity()-8)!=value)throw new AssertionError("wrong screen");
        ok++;lastSide=i;lastBuffer=frame;
        frame.position(8);frame.limit(9); // producer and scrubber must restore the full range
        if(during!=null)during.run();
    }
}
// The real consumers enforce expiry. Model their checks, so the test detects
// whether Frames passed the original samples' timestamps and generation values.
final class AutoEntry extends Receiver {
    int mask,epoch=11;
    AutoEntry(Main a){super(a);}
    boolean needs(int i,long now){return (mask&(1<<i))!=0;}
    boolean busy(){return mask!=0;}
    boolean pickerOnly;
    void frame(int i,ByteBuffer b,long now,int token,boolean repeated){pickerOnly=repeated;if(needs(i,now)&&epoch==token&&a.time-now<1200)use(i,b);}
}
final class EntryLogin extends Receiver {
    int mask,epoch=22;
    EntryLogin(Main a){super(a);}
    boolean needs(int i){return (mask&(1<<i))!=0;}
    boolean busy(){return mask!=0;}
    void frame(int i,ByteBuffer b,long now,int token){if(needs(i)&&epoch==token&&a.time-now<1200)use(i,b);}
}
final class Tasks extends Receiver {
    boolean running,manual;int generation=33,generationFrame=44;Vision v;long after;
    Tasks(Main a){super(a);}
    boolean needs(int i,long now){return running&&!manual&&now>=after;}
    void accept(int i,ByteBuffer b,long now,int token,int step){
        if(needs(i,now)&&generation==token&&generationFrame==step&&a.time-now<1300)use(i,b);
    }
}
final class Vision {
    int closeCount;
    final AssetSource assets;
    Vision(AssetSource assets){this.assets=assets;}
    void close(){closeCount++;}
}

final class TestNames {
    boolean enabled;int scans;
    boolean needs(int i,long now){return enabled;}
    void manual(int i,ByteBuffer b,long now){if(!enabled)throw new AssertionError("unexpected name scan");scans++;}
    void release(){}
}
