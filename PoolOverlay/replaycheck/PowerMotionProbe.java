package io.pooloverlay.app;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import io.pooloverlay.physics.HudPower;
public final class PowerMotionProbe {
 public static void main(String[] args) throws Exception {
  for(String f:args){
   BufferedImage im=ImageIO.read(new File(f));
   int w=im.getWidth(),h=im.getHeight();
   System.out.println(f+" "+HudPower.find(im.getRGB(0,0,w,h,null,0,w),w,h));
  }
 }
}
