package io.pooloverlay.app;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import io.pooloverlay.physics.*;
public class PlannerProbe {
 public static void main(String[] args) throws Exception {
  for(String name:args){
   BufferedImage image=ImageIO.read(new File(name));int w=image.getWidth(),h=image.getHeight();int[] rgb=image.getRGB(0,0,w,h,null,0,w);
   AutoSetup.Result a=AutoSetup.find(rgb,w,h);
   if(a==null){System.out.println(name+" no orientation; hidden");continue;}
   java.util.List<BallGrid.Ball> b=BallGrid.find(rgb,w,h,a.left+4,a.top+4,a.right-4,a.bottom-4,a.radius);
   System.out.print(name+" "+b.size()+" objects at");
   for(BallGrid.Ball q:b)System.out.print(" "+q.x+","+q.y);
   ReplayPlanner p=new ReplayPlanner();
   ReplayPlanner.Plans q=null;
   for(int i=0;i<3;i++)q=p.update(rgb,w,h,a.left,a.top,a.right,a.bottom,a.radius,a.x,a.y,a.angle);
   System.out.println(q==null?" hidden":" paths="+q.scenarios.length);
  }
 }
}
