package dev.y700.duallab;
import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.*;
import android.view.Surface;
import java.nio.*;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;
import static android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES;

// All virtual displays run on the same capture looper. Only the source texture
// and destination window are per display. GL state and the readback surface are shared.
final class Preview {
 static final class Renderer {
  private EGLDisplay d;
  private EGLContext ctx;
  private EGLConfig cfg;
  private EGLSurface off,current;
  private int users,matrixLocation;
  private final float[] matrix=new float[16];
  private final FloatBuffer quad=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
  Renderer(){quad.put(new float[]{-1,-1,1,-1,-1,1,1,1}).rewind();}
  private void shader(int program,int type,String code){
   int x=glCreateShader(type);
   try{
    glShaderSource(x,code);glCompileShader(x);
    int[] ok=new int[1];glGetShaderiv(x,GL_COMPILE_STATUS,ok,0);
    if(ok[0]==0)throw new IllegalStateException(glGetShaderInfoLog(x));
    glAttachShader(program,x);
   }finally{glDeleteShader(x);}
  }
  private void bind(EGLSurface s){
   if(current==s)return;
   if(!eglMakeCurrent(d,s,s,ctx))throw new IllegalStateException("EGL "+eglGetError());
   current=s;
  }
  private void init(){
   d=eglGetDisplay(EGL_DEFAULT_DISPLAY);
   if(d==EGL_NO_DISPLAY||!eglInitialize(d,null,0,null,0))throw new IllegalStateException("EGL display");
   EGLConfig[] out=new EGLConfig[1];
   eglChooseConfig(d,new int[]{EGL_RENDERABLE_TYPE,4,EGL_SURFACE_TYPE,EGL_PBUFFER_BIT|EGL_WINDOW_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_NONE},0,out,0,1,new int[1],0);
   cfg=out[0];
   if(cfg==null)throw new IllegalStateException("EGL config");
   ctx=eglCreateContext(d,cfg,EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
   if(ctx==EGL_NO_CONTEXT)throw new IllegalStateException("EGL context");
   off=eglCreatePbufferSurface(d,cfg,new int[]{EGL_WIDTH,1280,EGL_HEIGHT,720,EGL_NONE},0);
   if(off==EGL_NO_SURFACE)throw new IllegalStateException("EGL pbuffer");
   bind(off);
   int program=glCreateProgram();
   shader(program,GL_VERTEX_SHADER,"attribute vec2 p;uniform mat4 m;varying vec2 uv;void main(){gl_Position=vec4(p,0.,1.);uv=(m*vec4((p.x+1.)*.5,(1.+p.y)*.5,0.,1.)).xy;}");
   shader(program,GL_FRAGMENT_SHADER,"#extension GL_OES_EGL_image_external : require\nprecision mediump float;uniform samplerExternalOES t;varying vec2 uv;void main(){gl_FragColor=texture2D(t,uv);}");
   glLinkProgram(program);
   int[] linked=new int[1];glGetProgramiv(program,GL_LINK_STATUS,linked,0);
   if(linked[0]==0)throw new IllegalStateException(glGetProgramInfoLog(program));
   glUseProgram(program);
   glViewport(0,0,1280,720);
   int p=glGetAttribLocation(program,"p");
   glEnableVertexAttribArray(p);glVertexAttribPointer(p,2,GL_FLOAT,false,0,quad);
   matrixLocation=glGetUniformLocation(program,"m");glDeleteProgram(program);
  }
  void acquire(int[] id){
   if(users==0){
    try{init();}catch(RuntimeException failure){destroy();throw failure;}
   }
   glGenTextures(1,id,0);glBindTexture(GL_TEXTURE_EXTERNAL_OES,id[0]);
   glTexParameteri(GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
   users++;
  }
  void draw(EGLSurface target,int id,SurfaceTexture t){
   bind(target);
   glBindTexture(GL_TEXTURE_EXTERNAL_OES,id);
   t.getTransformMatrix(matrix);
   glUniformMatrix4fv(matrixLocation,1,false,matrix,0);
   glDrawArrays(GL_TRIANGLE_STRIP,0,4);
  }
  void release(int[] id){
   glDeleteTextures(1,id,0);
   if(--users==0)destroy();
  }
  private void destroy(){
   eglMakeCurrent(d,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
   if(off!=null&&off!=EGL_NO_SURFACE)eglDestroySurface(d,off);
   if(ctx!=null&&ctx!=EGL_NO_CONTEXT)eglDestroyContext(d,ctx);
   eglTerminate(d);current=off=null;ctx=null;
  }
 }

 final Handler h;
 final Main owner;
 final int slot;
 volatile int received,shown;
 private final Renderer gl;
 private final int[] id=new int[1];
 private EGLSurface win;
 private SurfaceTexture texture;
 Surface source;
 private boolean pending,acquired;
 private long next,lastStamp;
 long check;
 private final Runnable pump=this::frame;
 Preview(Main a,int i,Handler handler){owner=a;slot=i;h=handler;gl=a.renderer;}
 void init(){
  gl.acquire(id);acquired=true;
  texture=new SurfaceTexture(id[0]);texture.setDefaultBufferSize(1280,720);
  source=new Surface(texture);texture.setOnFrameAvailableListener(this::available,h);
 }
 void window(Surface s){
  if(texture==null)return;
  if(win!=null){
   if(gl.current==win)gl.bind(gl.off);
   eglDestroySurface(gl.d,win);win=null;
  }
  next=0;
  if(s!=null&&s.isValid()){
   EGLSurface target=eglCreateWindowSurface(gl.d,gl.cfg,s,new int[]{EGL_NONE},0);
   if(target!=EGL_NO_SURFACE){
    win=target;
    if(pending){h.removeCallbacks(pump);frame();}
    else if(received>0)present();
   }
  }
 }
 private void present(){
  gl.draw(win,id[0],texture);
  if(eglSwapBuffers(gl.d,win))shown++;else window(null);
 }
 // A static system picker may stop producing frames. Recheck the current
 // texture without counting it as another frame or overtaking a pending update.
 void recheckEntry(){
  if(texture==null||received==0||pending)return;
  try{owner.frames.sample(this,SystemClock.elapsedRealtime(),true);}
  catch(RuntimeException problem){android.util.Log.e("DualLab","entry preview",problem);}
 }
 void readSample(ByteBuffer frame){
  gl.draw(gl.off,id[0],texture);
  glReadPixels(0,0,1280,720,GL_RGBA,GL_UNSIGNED_BYTE,frame);
  // Neither failed GL draws nor failed reads throw. Never dispatch stale pixels.
  int error=glGetError();
  if(error!=GL_NO_ERROR)throw new IllegalStateException("GL capture "+error);
 }
 // Coalesce notifications, but always consume the last one (including static screens).
 private void available(SurfaceTexture t){
  if(t!=texture||pending)return;
  long delay=next-SystemClock.elapsedRealtimeNanos();
  if(delay<=0){frame();return;}
  pending=true;h.postDelayed(pump,(delay+999999)/1000000);
 }
 private void frame(){
  pending=false;
  if(texture==null||owner.slots[slot].preview!=this)return;
  try{
   texture.updateTexImage();
   long stamp=texture.getTimestamp();
   if(stamp!=0&&stamp==lastStamp)return;
   lastStamp=stamp;received++;
   long now=SystemClock.elapsedRealtimeNanos();
   boolean show=owner.visible&&win!=null;
   Tasks bot=owner.bot;
   boolean scanning=owner.auto.busy()||owner.login.busy()||bot!=null&&bot.running&&!bot.manual;
   long interval=show?1000000000L/owner.limit:scanning?60000000L:200000000L;
   next=Math.max(next+interval,now+interval/2);
   if(show)present();
   if(scanning||owner.names.needs(slot,now/1000000))owner.frames.sample(this,now/1000000,false);
  }catch(RuntimeException e){android.util.Log.e("DualLab","render",e);window(null);}
 }
 void close(){
  h.removeCallbacks(pump);pending=false;
  if(texture!=null){
   try{window(null);}catch(RuntimeException stale){android.util.Log.w("DualLab","release window",stale);}
   texture.setOnFrameAvailableListener(null);
   if(source!=null)source.release();
   texture.release();texture=null;
  }
  if(acquired){gl.release(id);acquired=false;}
 }
}
