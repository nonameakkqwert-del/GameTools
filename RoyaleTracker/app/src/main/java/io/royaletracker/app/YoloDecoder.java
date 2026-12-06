package io.royaletracker.app;
import java.util.*;
/** Standard raw YOLOv8/v11 detect output: xywh + class scores, no objectness. */
public final class YoloDecoder {
 public static final class Hit {public final int id; public final float score,x,y,w,h; Hit(int i,float s,float x,float y,float w,float h){id=i;score=s;this.x=x;this.y=y;this.w=w;this.h=h;}}
 public static List<Hit> decode(float[][] raw,int classes,float min){
  if(classes<1||raw==null||raw.length==0||raw[0]==null||!Float.isFinite(min)||min<0||min>1)
   throw new IllegalArgumentException("Invalid YOLO output or threshold");
  int d=4+classes; boolean channels=raw.length==d;
  int width=raw[0].length;
  if(width==0||(!channels&&width!=d)|| (channels&&width==d))
   throw new IllegalArgumentException("Unsupported or ambiguous YOLO output shape");
  for(float[] row:raw)if(row==null||row.length!=width)
   throw new IllegalArgumentException("Ragged YOLO output");
  int count=channels?width:raw.length; List<Hit> hits=new ArrayList<>();
  for(int j=0;j<count;j++){int id=-1;float best=min;for(int k=0;k<classes;k++){float v=at(raw,channels,4+k,j);if(v>=best && v<=1){best=v;id=k;}} if(id<0)continue;float x=at(raw,channels,0,j),y=at(raw,channels,1,j),w=at(raw,channels,2,j),h=at(raw,channels,3,j);if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(w)||!Float.isFinite(h)||w<=0||h<=0)continue;hits.add(new Hit(id,best,x,y,w,h));}
  hits.sort((a,b)->Float.compare(b.score,a.score)); List<Hit> out=new ArrayList<>();
  outer:for(Hit h:hits){for(Hit k:out)if(h.id==k.id&&iou(h,k)>.45f)continue outer;out.add(h);if(out.size()>=30)break;}return out;
 }
 private static float at(float[][] a,boolean c,int k,int j){return c?a[k][j]:a[j][k];}
 static float iou(Hit a,Hit b){float w=Math.max(0,Math.min(a.x+a.w/2,b.x+b.w/2)-Math.max(a.x-a.w/2,b.x-b.w/2));float h=Math.max(0,Math.min(a.y+a.h/2,b.y+b.h/2)-Math.max(a.y-a.h/2,b.y-b.h/2));float i=w*h;return i/(a.w*a.h+b.w*b.h-i);}
}
