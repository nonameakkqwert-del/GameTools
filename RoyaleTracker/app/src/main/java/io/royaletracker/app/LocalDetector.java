package io.royaletracker.app;
import ai.onnxruntime.*;
import android.content.Context;
import android.graphics.*;
import org.json.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Offline candidate detector. A detected unit is NOT proof of a card play or ownership. */
final class LocalDetector implements AutoCloseable {
 private final Context ctx; private OrtSession session; private String[] names; private int w,h; private String input;
 LocalDetector(Context c){ctx=c.getApplicationContext();}
 private static final int MODEL_LIMIT=100*1024*1024, LABEL_LIMIT=128*1024;
 private static android.util.AtomicFile file(Context c) {
  return new android.util.AtomicFile(new File(new File(c.getFilesDir(),"detector"),"detector.zip"));
 }
 static boolean installed(Context c){return file(c).getBaseFile().isFile();}
 private static final class Bundle {
  byte[] model, labels;
  String[] names;
 }
 private static Bundle readBundle(InputStream src) throws Exception {
  if(src==null)throw new IOException("Cannot open model ZIP");
  Bundle b=new Bundle();
  try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(src))){
   ZipEntry e;
   while((e=zip.getNextEntry())!=null){
    if("model.onnx".equals(e.getName())&&!e.isDirectory()&&b.model==null) b.model=limited(zip,MODEL_LIMIT);
    else if("labels.json".equals(e.getName())&&!e.isDirectory()&&b.labels==null) b.labels=limited(zip,LABEL_LIMIT);
    else throw new IOException("ZIP must contain only one model.onnx and one labels.json at its root");
    zip.closeEntry();
   }
  }
  if(b.model==null||b.model.length==0||b.labels==null)throw new IOException("ZIP: model.onnx + labels.json required");
  b.names=parse(b.labels);
  return b;
 }
 static synchronized void install(Context c,InputStream src) throws Exception {
  Bundle b=readBundle(src);
  // Inspect input/output and execute one frame before replacing the old model.
  try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
   options.setIntraOpNumThreads(2);
   try(OrtSession probe=OrtEnvironment.getEnvironment().createSession(b.model,options)){
    long[] shape=validate(probe,b.names.length);
    FloatBuffer blank=FloatBuffer.allocate((int)(3*shape[2]*shape[3]));
    try(OnnxTensor t=OnnxTensor.createTensor(OrtEnvironment.getEnvironment(),blank,shape);
        OrtSession.Result result=probe.run(Collections.singletonMap(probe.getInputNames().iterator().next(),t))){
     float[][][] raw=(float[][][])result.get(0).getValue();
     YoloDecoder.decode(raw[0],b.names.length,.60f);
    }
   }
  }
  android.util.AtomicFile target=file(c);
  FileOutputStream out=target.startWrite();
  try {
   // Keep the labels and model in one atomic file. finish/flush without closing the stream.
   try(ZipOutputStream zip=new ZipOutputStream(new FilterOutputStream(out){
    @Override public void close() throws IOException{flush();}
   })){
    zip.putNextEntry(new ZipEntry("model.onnx"));zip.write(b.model);zip.closeEntry();
    zip.putNextEntry(new ZipEntry("labels.json"));zip.write(b.labels);zip.closeEntry();
   }
   target.finishWrite(out);
  }catch(Exception e){target.failWrite(out);throw e;}
 }
 static byte[] limited(InputStream in,int max)throws IOException{
  ByteArrayOutputStream o=new ByteArrayOutputStream();
  byte[] b=new byte[8192];
  int n;
  while((n=in.read(b))!=-1){if(o.size()+n>max)throw new IOException("File too large");o.write(b,0,n);}
  return o.toByteArray();
 }
 static String[] parse(byte[] b)throws Exception{
  JSONArray a=new JSONArray(new String(b,StandardCharsets.UTF_8));
  if(a.length()<1||a.length()>1000)throw new IOException("Invalid labels");
  String[] s=new String[a.length()];
  Set<String> seen=new HashSet<>();
  for(int i=0;i<s.length;i++){
   if(!(a.get(i) instanceof String))throw new IOException("Labels must be strings");
   s[i]=a.getString(i).trim();
   if(s[i].isEmpty()||!seen.add(s[i]))throw new IOException("Empty or duplicate label");
  }
  return s;
 }
 static long[] validate(OrtSession s,int count)throws Exception{
  if(s.getInputInfo().size()!=1||s.getOutputInfo().size()!=1)throw new IOException("Expected one input and one output");
  Object input=s.getInputInfo().values().iterator().next().getInfo();
  if(!(input instanceof TensorInfo))throw new IOException("Expected tensor input");
  TensorInfo i=(TensorInfo)input;
  long[] a=i.getShape();
  if(i.type!=OnnxJavaType.FLOAT||a.length!=4||a[0]!=1||a[1]!=3||a[2]<32||a[3]<32||a[2]>960||a[3]>960)
   throw new IOException("Expected fixed float [1,3,H,W], max 960");
  Object output=s.getOutputInfo().values().iterator().next().getInfo();
  if(!(output instanceof TensorInfo))throw new IOException("Expected tensor output");
  TensorInfo o=(TensorInfo)output;
  long[] z=o.getShape();
  if(o.type!=OnnxJavaType.FLOAT||z.length!=3||z[0]!=1||(z[1]!=4+count&&z[2]!=4+count)
     ||z[1]<1||z[2]<1||z[1]*z[2]>8_000_000L)
   throw new IOException("Expected fixed raw YOLOv8/v11 output matching labels");
  return a;
 }
 synchronized boolean load() throws Exception{
  if(session!=null)return true;
  FileInputStream in;
  synchronized(LocalDetector.class){
   try{in=file(ctx).openRead();}catch(FileNotFoundException ex){return false;}
  }
  Bundle b=readBundle(in);
  OrtSession s=null;
  try(OrtSession.SessionOptions o=new OrtSession.SessionOptions()){
   o.setIntraOpNumThreads(2);
   s=OrtEnvironment.getEnvironment().createSession(b.model,o);
   long[] a=validate(s,b.names.length);
   h=(int)a[2];w=(int)a[3];input=s.getInputNames().iterator().next();
   names=b.names;session=s;return true;
  }catch(Exception ex){if(s!=null)s.close();throw ex;}
 }
 synchronized String detect(Bitmap src) throws Exception{if(!load())return new JSONArray().toString();float scale=Math.min((float)w/src.getWidth(),(float)h/src.getHeight());int rw=Math.max(1,Math.round(src.getWidth()*scale)),rh=Math.max(1,Math.round(src.getHeight()*scale));float px=(w-rw)/2f,py=(h-rh)/2f;Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(Color.rgb(114,114,114));c.drawBitmap(src,null,new RectF(px,py,px+rw,py+rh),new Paint(Paint.FILTER_BITMAP_FLAG));int[] p=new int[w*h];b.getPixels(p,0,w,0,0,w,h);b.recycle();float[] f=new float[p.length*3];for(int j=0;j<p.length;j++){f[j]=Color.red(p[j])/255f;f[j+p.length]=Color.green(p[j])/255f;f[j+2*p.length]=Color.blue(p[j])/255f;}
  JSONArray arr=new JSONArray();try(OnnxTensor t=OnnxTensor.createTensor(OrtEnvironment.getEnvironment(),FloatBuffer.wrap(f),new long[]{1,3,h,w});OrtSession.Result r=session.run(Collections.singletonMap(input,t))){float[][][] a=(float[][][])r.get(0).getValue();for(YoloDecoder.Hit hit:YoloDecoder.decode(a[0],names.length,.60f)){float x=(hit.x-px)/rw,y=(hit.y-py)/rh;if(x<0||x>1||y<0||y>1)continue;arr.put(new JSONObject().put("name",names[hit.id]).put("score",hit.score).put("x",x).put("y",y));}}return arr.toString();}
 @Override public synchronized void close(){if(session!=null){try{session.close();}catch(Exception ignored){}session=null;}}
}
