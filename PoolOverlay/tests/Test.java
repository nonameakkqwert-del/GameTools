package io.pooloverlay.app;

import java.util.Arrays;
import static io.pooloverlay.app.Geometry.*;

public class Test {
    static final int W=240,H=200,GREEN=0x126b38,WHITE=0xffffff;
    static final P A=new P(10,50);
    static final R TABLE=new R(0,0,100,100);
    static int checks;
    static void check(boolean value,String label) {
        if(!value) throw new AssertionError(label);
        checks++;
    }
    static boolean near(double value,double expected) {return Math.abs(value-expected)<1e-7;}
    static int[] empty() {
        int[] rgb=new int[W*H];
        Arrays.fill(rgb,GREEN);
        return rgb;
    }
    static void ray(int[] rgb,int x,int y,int angle,int end,int color) {
        double a=Math.toRadians(angle);
        for(int i=10;i<end;i++) {
            int dx=(int)Math.round(x+i*Math.cos(a)),dy=(int)Math.round(y+i*Math.sin(a));
            if(dx>=0&&dx<W&&dy>=0&&dy<H) rgb[dy*W+dx]=color;
        }
    }
    static boolean angle(LineFinder.Result result,int degrees) {
        if(result==null) return false;
        double delta=result.angle-Math.toRadians(degrees);
        return Math.abs(Math.atan2(Math.sin(delta),Math.cos(delta)))<=Math.toRadians(4);
    }
    public static void main(String[] args) throws java.io.IOException {
        if(args.length>0){
            if(args.length!=8) throw new IllegalArgumentException("image x y radius left top right bottom");
            var image=javax.imageio.ImageIO.read(new java.io.File(args[0]));
            if(image==null) throw new IllegalArgumentException("unsupported image format");
            int width=image.getWidth(),height=image.getHeight();
            int[] rgb=image.getRGB(0,0,width,height,null,0,width);
            var result=LineFinder.find(rgb,width,height,Double.parseDouble(args[1]),
                    Double.parseDouble(args[2]),Double.parseDouble(args[3]),Double.NaN,
                    Integer.parseInt(args[4]),Integer.parseInt(args[5]),Integer.parseInt(args[6]),
                    Integer.parseInt(args[7]));
            if(result==null)System.out.println("No confident line");
            else System.out.printf(java.util.Locale.ROOT,"Line angle: %.1f degrees; heuristic score %.3f%n",
                    (Math.toDegrees(result.angle)+360)%360,result.score);
            return;
        }

        Hit h=hit(A,new P(2,0),new P(50,50),5);
        check(h!=null&&near(h.center.x,40)&&near(h.normal.x,1),"head-on collision and normalized direction");
        h=hit(A,new P(1,0),new P(50,56),5);
        check(h!=null&&near(h.center.x,42)&&near(h.normal.y,.6),"off-center collision normal");
        check(hit(A,new P(1,0),new P(50,80),5)==null,"miss");
        check(hit(A,new P(1,0),new P(50,60),5)==null,"grazing");
        check(hit(A,new P(1,0),new P(0,50),5)==null,"ball behind");
        check(hit(A,new P(0,0),new P(50,50),5)==null,"zero direction");
        check(hit(A,new P(1,0),new P(20,50),5).distance==0,"already touching");
        var p=path(A,new P(1,0),TABLE,1,300);
        check(p.size()==3&&near(p.get(1).x,100)&&near(p.get(2).x,0),"rail reflection");
        var corner=path(new P(50,50),new P(1,1),TABLE,1,300);
        check(corner.size()==3&&near(corner.get(1).x,100)&&near(corner.get(1).y,100)
                &&near(corner.get(2).x,0)&&near(corner.get(2).y,0),"reflect both axes in corner");
        var shortPath=path(A,new P(1,0),TABLE,3,15);
        check(shortPath.size()==2&&near(shortPath.get(1).x,25),"distance limit");
        check(path(new P(-10,50),new P(1,0),TABLE,3,500).size()==1,"outside table");
        var atRail=path(new P(100,50),new P(1,0),TABLE,1,40);
        check(atRail.size()==2&&near(atRail.get(1).x,60),"starts on rail without duplicate vertex");
        var bounced=path(A,new P(1,.2),TABLE,2,500);
        PathHit event=firstHit(bounced,new P(67,75),5);
        check(event!=null&&event.segment==2&&event.incoming.x<0,"collision after rail, not before");

        int[] rgb=empty(); ray(rgb,100,100,0,75,WHITE);
        check(angle(LineFinder.find(rgb,W,H,100,100,6,Double.NaN),0),"horizontal line");
        rgb=empty(); ray(rgb,120,110,315,75,WHITE);
        check(angle(LineFinder.find(rgb,W,H,120,110,6,Double.NaN),315),"diagonal line crossing angular seam");
        rgb=empty(); ray(rgb,120,55,90,75,WHITE);
        check(angle(LineFinder.find(rgb,W,H,120,55,7,0),90),"vertical line ignores irrelevant previous angle");
        check(LineFinder.find(rgb,W,H,120,55,7,0,30,30,200,58)==null,"detector does not sample outside table");
        rgb=empty(); ray(rgb,100,100,0,75,WHITE);ray(rgb,100,100,180,75,WHITE);
        check(LineFinder.find(rgb,W,H,100,100,6,Double.NaN)==null,"ambiguous opposite rays");
        rgb=empty();
        for(int y=85;y<116;y++) Arrays.fill(rgb,y*W+110,y*W+179,WHITE);
        check(LineFinder.find(rgb,W,H,100,100,6,Double.NaN,0,0,150,H)==null,"wide bright area");
        rgb=empty();ray(rgb,100,100,0,15,WHITE);
        check(LineFinder.find(rgb,W,H,100,100,6,0)==null,"short highlight");
        rgb=empty();ray(rgb,100,100,0,75,0xffff22);
        check(LineFinder.find(rgb,W,H,100,100,6,0)==null,"colored overlay");
        check(LineFinder.find(empty(),W,H,100,100,6,0)==null,"blank");
        check(LineFinder.find(new int[0],W,H,100,100,6,0)==null,"invalid buffer");
        System.out.println(checks+" Pool Overlay checks passed");
    }
}
