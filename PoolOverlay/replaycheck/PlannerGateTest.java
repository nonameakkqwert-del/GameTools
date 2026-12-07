package io.pooloverlay.app;
import io.pooloverlay.physics.ReplayPlanner;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
public class PlannerGateTest {
 private static int[] frame(int shift, boolean missing) {
  BufferedImage f=new BufferedImage(800,370,BufferedImage.TYPE_INT_RGB);
  Graphics2D g=f.createGraphics();
  g.setColor(new Color(49,143,194));g.fillRect(0,0,800,370);
  if(!missing) {
   g.setColor(Color.WHITE);g.fillOval(260+shift,165,14,14);
   g.setColor(Color.ORANGE);g.fillOval(316,165,14,14);
   g.setColor(Color.RED);g.fillOval(350,165,14,14);
  }
  g.dispose();return f.getRGB(0,0,800,370,null,0,800);
 }
 private static ReplayPlanner.Plans next(ReplayPlanner p,int shift,boolean missing){return p.update(frame(shift,missing),800,370,154,80,648,321,7.1,267+shift,172,0);}
 private static void yes(boolean v,String s){if(!v)throw new AssertionError(s);}
 public static void main(String[] args) {
  ReplayPlanner p=new ReplayPlanner();
  yes(next(p,0,false)==null&&next(p,0,false)==null,"never draws after only one or two observations");
  ReplayPlanner.Plans a=next(p,0,false);
  yes(a!=null&&a.count==3&&a.scenarios.length==3,"three strengths with stable picture");
  yes(a.scenarios[2].events.size()>=2,"strong estimate reaches chain");
  yes(next(p,8,false)==null&&next(p,15,false)==null,"moving ball suppresses preview");
  yes(next(p,0,true)==null,"empty frame suppresses stale preview");
  yes(next(p,0,false)==null&&next(p,0,false)==null&&next(p,0,false)!=null,"lock recovered");
  p.reset();
  yes(next(p,0,false)==null&&next(p,2,false)==null&&next(p,4,false)==null&&next(p,6,false)==null,
      "accumulated slow motion does not pass the stationary anchor");
  p.reset();
  yes(next(p,0,false)==null&&next(p,0,false)==null&&next(p,0,false)!=null,"establish cue");
  yes(p.update(frame(0,false),800,370,154,80,648,321,7.1,323,172,0)==null,
      "new cue candidate cannot inherit a stationary lock");
  System.out.println("Eight planner checks: stable-gate, alternatives, chain, movement, blank frame, reacquisition, slow drift, cue identity.");
 }
}
