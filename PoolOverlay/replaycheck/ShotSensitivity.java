package io.pooloverlay.app;
import java.util.Arrays;
import java.util.List;
import io.pooloverlay.physics.ShotEngine;
public final class ShotSensitivity {
 static ShotEngine.Point p(double x,double y){return new ShotEngine.Point(x-193,y-99);}
 public static void main(String[] args) {
  double radius=8.88;
  int[] offsets={-2,0,2};
  for(int dx:offsets)for(int dy:offsets)for(int bottom:new int[]{382,385,388}){
   List<ShotEngine.Point> centers=Arrays.asList(p(629,331),p(643,349),p(663+dx,374+dy),p(614,282),p(668,348));
   ShotEngine.Table scenery=new ShotEngine.Table(573,bottom-99,radius,1.87*radius,573*.12,.94,.68);
   try {
    ShotEngine.Result r=ShotEngine.shoot(scenery,centers,1,Math.atan2(23.0,3.0),.704,-.598,.649);
    double heading=Double.NaN;
    boolean blue=false;
    for(ShotEngine.Event ev:r.events){
     if(ev.type!=ShotEngine.Contact.BALL)continue;
     if((ev.a==0&&ev.b==3)||(ev.a==3&&ev.b==0))blue=true;
     if((ev.a==1&&ev.b==0)||(ev.a==0&&ev.b==1)){
      ShotEngine.Point ball=ev.a==0?ev.centerA:ev.centerB, cue=ev.a==1?ev.centerA:ev.centerB;
      heading=Math.toDegrees(Math.atan2(ball.y-cue.y,ball.x-cue.x));
     }
    }
    System.out.printf(java.util.Locale.ROOT,"%d,%d,%d,%.2f,%s,%s%n",dx,dy,bottom,heading,blue,
      r.events.size()>0?r.events.get(0).type:"NONE");
   } catch(IllegalArgumentException e){System.out.printf("%d,%d,%d,invalid,%s,%s%n",dx,dy,bottom,false,"GEOMETRY");}
  }
 }
}
