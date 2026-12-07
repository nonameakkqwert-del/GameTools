package io.pooloverlay.app;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import io.pooloverlay.physics.BallGrid;
public final class DrawLayoutProbe {
 public static void main(String[] args) throws Exception {
  for(String f:args) {
   File file=new File(f);
   BufferedImage im=ImageIO.read(file);int w=im.getWidth(),h=im.getHeight();
   var pixels=im.getRGB(0,0,w,h,null,0,w);
   var a=AutoSetup.find(pixels,w,h);
   System.out.print(file.getName());
   if(a!=null){
    double rad=AutoSetup.tableBallRadius(a);
    int pad=(int)(rad*.55);
    for(var q:BallGrid.find(pixels,w,h,a.left+pad,a.top+pad,a.right-pad,a.bottom-pad,rad))
     System.out.printf(" %d,%d",q.x,q.y);
   }
   System.out.println();
  }
 }
}
