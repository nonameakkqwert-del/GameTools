package io.pooloverlay.app;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import io.pooloverlay.physics.HudPower;
import io.pooloverlay.physics.HudSpin;
public class HudTest {
    static HudSpin.Reading spin(String path) throws Exception {
        BufferedImage im=ImageIO.read(new File(path+".png"));int w=im.getWidth(),h=im.getHeight();
        return HudSpin.find(im.getRGB(0,0,w,h,null,0,w),w,h);
    }
    static double power(String path) throws Exception {
        BufferedImage im=ImageIO.read(new File(path+".png"));int w=im.getWidth(),h=im.getHeight();
        return HudPower.find(im.getRGB(0,0,w,h,null,0,w),w,h);
    }
    static void yes(boolean v,String s){if(!v)throw new AssertionError(s);}
    public static void main(String[] args) throws Exception {
        String d=args[0];
        yes(spin(d+"48625-144").follow<-.25,"backspin cue indicator");
        yes(spin(d+"46321-65").follow>.5,"topspin cue indicator");
        HudSpin.Reading s=spin(d+"80817-164");
        yes(s.follow<-.4&&s.side>.4,"combined spin indicator");
        yes(Math.abs(power(d+"48625-144")-.78)<.07,"moderately pulled bar");
        yes(Math.abs(power(d+"46321-65")-.92)<.05,"nearly fully pulled bar");
        yes(Double.isNaN(power(d+"46321-0"))&&Double.isNaN(power(d+"46321-70")),"unset and missing bars stay unknown");
        System.out.println("Six HUD cases verified on official frames.");
    }
}
