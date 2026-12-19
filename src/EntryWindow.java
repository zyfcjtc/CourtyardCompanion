package dev.y700.duallab;

/** One elapsed-time deadline for both displays, including time spent in the background. */
final class EntryWindow {
 static final long ACTIVE=210_000;
 final long start;
 EntryWindow(long start){this.start=start;}
 long elapsed(long now){return Math.max(0,now-start);}
 long deadline(){return start+ACTIVE;}
 boolean open(long now){return now>=start&&now<deadline();}
}
