package io.pooloverlay.app;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import io.pooloverlay.physics.*;
public final class CombinedShotTest {
 static void require(boolean actual,String note){if(!actual)throw new AssertionError(note);}
 static double distance(ShotEngine.Result r,int i,AutoSetup.Result a,int x,int y){
  ShotEngine.Point p=r.paths.get(i).get(0);
  return Math.hypot(a.left+p.x-x,a.top+p.y-y);
 }
 static boolean involves(ShotEngine.Event e,ShotEngine.Result r,AutoSetup.Result a,int x,int y){
  return distance(r,e.a,a,x,y)<=7||(e.type==ShotEngine.Contact.BALL&&distance(r,e.b,a,x,y)<=7);
 }
 static int[] rgb(BufferedImage im){return im.getRGB(0,0,im.getWidth(),im.getHeight(),null,0,im.getWidth());}
 public static void main(String[] args) throws Exception {
  File dir=new File(args[0]);
  ReplayPlanner planner=new ReplayPlanner();
  AutoSetup.Result a=null;
  ReplayPlanner.Plans p=null;
  for(String f:new String[]{"00099_004980.jpg","00102_005130.jpg","00105_005280.jpg"}){
   BufferedImage im=ImageIO.read(new File(dir,f));int w=im.getWidth(),h=im.getHeight();int[] px=rgb(im);
   a=AutoSetup.find(px,w,h,a);
   require(a!=null,"short guide visible");
   p=planner.update(px,w,h,a.left,a.top,a.right,a.bottom,AutoSetup.tableBallRadius(a),a.x,a.y,a.angle,a.markerX,a.markerY);
  }
  require(p!=null&&p.count==5,"five stationary balls");
  require(p.bar>.66&&p.bar<.77&&p.spin!=null&&p.spin.follow<-.5&&p.spin.side>.5,"both spin and visible slider");
  require(p.limited&&Double.isFinite(p.visibleUntil[1]),"clipped preview if nearby geometry predicts another contact");
  double clipped=p.visibleUntil[1];
  ShotEngine.Result middle=p.scenarios[1];
  require(middle.events.stream().anyMatch(e->e.time>=clipped)&&middle.events.stream().anyMatch(e->e.time>clipped),
          "later model contacts excluded rather than drawn as fact");
  for(java.util.List<ShotEngine.Point> line:middle.paths){
   double last=-1;
   for(ShotEngine.Point q:line){require(q.t>=last,"monotonic preview sampling");last=q.t;}
  }
  for(ShotEngine.Result r:p.scenarios){
   require(r.events.size()>=4,"early portion contains multi-event motion");
   ShotEngine.Event first=r.events.get(0);
   require(first.type==ShotEngine.Contact.BALL&&involves(first,r,a,643,349)&&involves(first,r,a,663,374),
           "cue hits the dark object before the rail");
   boolean cueRail=false,red=false;
   for(ShotEngine.Event e:r.events){
    if(e.type==ShotEngine.Contact.RAIL&&involves(e,r,a,643,349))cueRail=true;
    if(e.type==ShotEngine.Contact.BALL&&involves(e,r,a,629,331)&&involves(e,r,a,643,349)){
     red=true;require(cueRail,"second observed cue contact is after rail");break;
    }
   }
   require(red,"cue then hits red ball");
  }
  BufferedImage after=ImageIO.read(new File(dir,"00108_005430.jpg"));
  int[] px=rgb(after);
  AutoSetup.Result changed=AutoSetup.find(px,after.getWidth(),after.getHeight(),a);
  require(changed==null||planner.update(px,after.getWidth(),after.getHeight(),changed.left,changed.top,changed.right,changed.bottom,
         AutoSetup.tableBallRadius(changed),changed.x,changed.y,changed.angle,changed.markerX,changed.markerY)==null,"hide while balls move");
  System.out.println("Combined spin example: first object, cue rail, then red ball in all three estimated strengths; hides on motion.");
 }
}
