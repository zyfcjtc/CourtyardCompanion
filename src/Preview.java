package dev.y700.duallab;
import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.*;
import android.view.*;
import java.nio.*;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;
import static android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES;

// Each virtual display has its own GL context. Drain the external texture even without a window.
final class Preview {
 final Handler h;
 final Main owner;
 final int slot;
 volatile int received,shown;
 private EGLDisplay d;
 private EGLContext ctx;
 private EGLConfig cfg;
 private EGLSurface off,win;
 private SurfaceTexture texture;
 Surface source;
 private int program;
 private long next,check;
 private final float[] matrix=new float[16];
 private final FloatBuffer quad=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
 private ByteBuffer sample;
 Preview(Main a,int i,Handler handler){owner=a;slot=i;h=handler;quad.put(new float[]{-1,-1,1,-1,-1,1,1,1}).rewind();}
 int shader(int type,String code){
  int x=glCreateShader(type);glShaderSource(x,code);glCompileShader(x);
  int[] ok=new int[1];glGetShaderiv(x,GL_COMPILE_STATUS,ok,0);
  if(ok[0]==0)throw new IllegalStateException(glGetShaderInfoLog(x));
  return x;
 }
 void bind(EGLSurface s){
  if(!eglMakeCurrent(d,s,s,ctx))throw new IllegalStateException("EGL "+eglGetError());
 }
 void init(){
  d=eglGetDisplay(EGL_DEFAULT_DISPLAY);eglInitialize(d,null,0,null,0);
  EGLConfig[] out=new EGLConfig[1];
  eglChooseConfig(d,new int[]{EGL_RENDERABLE_TYPE,4,EGL_SURFACE_TYPE,EGL_PBUFFER_BIT|EGL_WINDOW_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_NONE},0,out,0,1,new int[1],0);
  cfg=out[0];ctx=eglCreateContext(d,cfg,EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
  off=eglCreatePbufferSurface(d,cfg,new int[]{EGL_WIDTH,1280,EGL_HEIGHT,720,EGL_NONE},0);bind(off);
  program=glCreateProgram();
  glAttachShader(program,shader(GL_VERTEX_SHADER,"attribute vec2 p;uniform mat4 m;varying vec2 uv;void main(){gl_Position=vec4(p,0.,1.);uv=(m*vec4((p.x+1.)*.5,(1.+p.y)*.5,0.,1.)).xy;}"));
  glAttachShader(program,shader(GL_FRAGMENT_SHADER,"#extension GL_OES_EGL_image_external : require\nprecision mediump float;uniform samplerExternalOES t;varying vec2 uv;void main(){gl_FragColor=texture2D(t,uv);}"));
  glLinkProgram(program);glUseProgram(program);
  int[] ids=new int[1];glGenTextures(1,ids,0);glBindTexture(GL_TEXTURE_EXTERNAL_OES,ids[0]);
  glTexParameteri(GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
  texture=new SurfaceTexture(ids[0]);texture.setDefaultBufferSize(1280,720);
  source=new Surface(texture);texture.setOnFrameAvailableListener(t->frame(t),h);
 }
 void window(Surface s){
  if(texture==null)return;
  bind(off);if(win!=null)eglDestroySurface(d,win);win=null;
  if(s!=null&&s.isValid()){
   EGLSurface target=eglCreateWindowSurface(d,cfg,s,new int[]{EGL_NONE},0);
   if(target!=EGL_NO_SURFACE){win=target;if(received>0){draw(win);eglSwapBuffers(d,win);}}
  }
 }
 void draw(EGLSurface surface){
  bind(surface);glViewport(0,0,1280,720);
  int p=glGetAttribLocation(program,"p");glEnableVertexAttribArray(p);glVertexAttribPointer(p,2,GL_FLOAT,false,0,quad);
  glUniformMatrix4fv(glGetUniformLocation(program,"m"),1,false,matrix,0);
  glDrawArrays(GL_TRIANGLE_STRIP,0,4);
 }
 void frame(SurfaceTexture t){
  if(t!=texture)return;
  try{
   bind(off);t.updateTexImage();t.getTransformMatrix(matrix);received++;
   long now=SystemClock.elapsedRealtimeNanos();
   if(owner.visible&&win!=null&&now>=next){
    long interval=1000000000L/owner.limit;
    next=Math.max(next+interval,now+interval/2);
    draw(win);if(eglSwapBuffers(d,win))shown++;else window(null);
   }
   boolean entry=owner.login.needs(slot);
   if((entry||owner.bot!=null&&owner.bot.needs(slot))&&now>=check){
    check=now+450000000L;
    if(sample==null)sample=ByteBuffer.allocateDirect(1280*720*4);
    draw(off);sample.rewind();glReadPixels(0,0,1280,720,GL_RGBA,GL_UNSIGNED_BYTE,sample);
    if(entry)owner.login.frame(slot,sample,now/1000000);else owner.bot.accept(slot,sample,now/1000000);
   }
  }catch(RuntimeException e){android.util.Log.e("DualLab","render",e);window(null);}
 }
 void close(){
  if(texture==null)return;
  window(null);texture.setOnFrameAvailableListener(null);source.release();texture.release();texture=null;
  eglMakeCurrent(d,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
  eglDestroySurface(d,off);eglDestroyContext(d,ctx);eglTerminate(d);sample=null;
 }
}
