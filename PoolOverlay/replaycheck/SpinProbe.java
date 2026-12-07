package io.pooloverlay.app;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import io.pooloverlay.physics.HudSpin;
import io.pooloverlay.physics.HudPower;
public class SpinProbe {
 public static void main(String[] args) throws Exception {
 for(String p:args){
  BufferedImage im=ImageIO.read(new File(p));int w=im.getWidth(),h=im.getHeight();
  HudSpin.Reading r=HudSpin.find(im.getRGB(0,0,w,h,null,0,w),w,h);
  System.out.println(p+" power "+HudPower.find(im.getRGB(0,0,w,h,null,0,w),w,h)+" "+(r==null?"unknown":String.format("side %.2f follow %.2f",r.side,r.follow)));
 }
 }
}
