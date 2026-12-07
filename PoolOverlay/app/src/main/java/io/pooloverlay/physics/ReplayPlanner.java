package io.pooloverlay.physics;

import java.util.ArrayList;
import java.util.List;

/** Calibrated-image adapter. The force scenarios are estimates, not read from the game. */
public final class ReplayPlanner {
    public static final class Plans {
        public final ShotEngine.Result[] scenarios;
        public final int count;
        public final double[] visibleUntil;
        public final boolean limited;
        public final double bar;
        public final HudSpin.Reading spin;
        Plans(ShotEngine.Result[] scenarios,int count,double bar,HudSpin.Reading spin,double[] visibleUntil,boolean limited){
            this.scenarios=scenarios;this.count=count;this.bar=bar;this.spin=spin;
            this.visibleUntil=visibleUntil;this.limited=limited;
        }
    }
    private List<BallGrid.Ball> anchor;
    private int stable;
    private double anchorCueX,anchorCueY;
    public Plans update(int[] px,int w,int h,int left,int top,int right,int bottom,double radius,
                        double cueX,double cueY,double angle) {
        return update(px,w,h,left,top,right,bottom,radius,cueX,cueY,angle,Double.NaN,Double.NaN);
    }
    public Plans update(int[] px,int w,int h,int left,int top,int right,int bottom,double radius,
                        double cueX,double cueY,double angle,double markerX,double markerY) {
        // The middle of a stationary ball cannot lie inside the rail. The
        // small tolerance covers the calibration error without scanning the rail seam.
        int pad=(int)Math.ceil(radius*.91);
        List<BallGrid.Ball> balls=BallGrid.find(px,w,h,left+pad,top+pad,right-pad,bottom-pad,radius);
        if(balls.size()<2||balls.size()>16||!Double.isFinite(cueX)||!Double.isFinite(cueY)){
            reset();return null;
        }
        if(BallGrid.hasUnresolvedColor(px,w,h,left,top,right,bottom,radius,balls)){
            reset();return null;
        }
        int cue=-1;double best=radius*.8;
        for(int i=0;i<balls.size();i++){
            BallGrid.Ball q=balls.get(i);
            double distance=Math.hypot(q.x-cueX,q.y-cueY);
            if(distance<best){best=distance;cue=i;}
        }
        if(cue<0){reset();return null;}
        if(Double.isFinite(markerX)&&Double.isFinite(markerY)){
            BallGrid.Ball origin=balls.get(cue);
            if(Math.hypot(markerX-origin.x,markerY-origin.y)<radius*1.7){reset();return null;}
            angle=Math.atan2(markerY-origin.y,markerX-origin.x);
        }
        // Compare with the stationary anchor, not just the preceding frame:
        // a slow drift otherwise accumulates under the per-frame tolerance.
        double tolerance=Math.max(1.75,radius*.32);
        if(same(balls,anchor,tolerance)&&Math.hypot(cueX-anchorCueX,cueY-anchorCueY)<=radius*.60)
            stable=Math.min(stable+1,3);
        else {anchor=balls;anchorCueX=cueX;anchorCueY=cueY;stable=1;}
        if(stable<3)return null;
        List<ShotEngine.Point> positions=new ArrayList<>();
        double width=right-left,height=bottom-top;
        // Segmentation/center samples are rounded; allow a narrow tolerance for touching balls.
        double physicsRadius=radius*.94;
        int markerObject=-1;
        if(Double.isFinite(markerX)&&Double.isFinite(markerY)){
            double railClearance=Math.min(Math.min(markerX-left,right-markerX),Math.min(markerY-top,bottom-markerY));
            double candidateRadius=Double.POSITIVE_INFINITY,second=Double.POSITIVE_INFINITY;
            int nearest=-1;
            for(int i=0;i<balls.size();i++)if(i!=cue){
                BallGrid.Ball object=balls.get(i);
                double inferred=Math.hypot(object.x-markerX,object.y-markerY)*.5;
                if(inferred<radius*.88||inferred>radius*1.14)continue;
                if(inferred<candidateRadius){second=candidateRadius;candidateRadius=inferred;nearest=i;}else second=Math.min(second,inferred);
            }
            if(Double.isFinite(candidateRadius)&&second-candidateRadius>radius*.12&&railClearance>candidateRadius+1.5){
                physicsRadius=Math.max(physicsRadius,Math.min(radius*1.15,candidateRadius+.32));
                markerObject=nearest;
            }
        }
        for(int i=0;i<balls.size();i++)for(int j=0;j<i;j++){
            double sep=Math.hypot(balls.get(i).x-balls.get(j).x,balls.get(i).y-balls.get(j).y);
            if(sep<radius*1.65){reset();return null;}
            physicsRadius=Math.min(physicsRadius,sep*.496);
        }
        for(BallGrid.Ball q:balls){
            double x=q.x-left,y=q.y-top;
            if(x<physicsRadius||x>width-physicsRadius||y<physicsRadius||y>height-physicsRadius){
                reset();return null;
            }
            positions.add(new ShotEngine.Point(x,y));
        }
        ShotEngine.Table table=new ShotEngine.Table(width,height,physicsRadius,
                1.87*physicsRadius,width*.12,.94,.68);
        double bar=HudPower.find(px,w,h);
        HudSpin.Reading spin=HudSpin.find(px,w,h);
        // The visible slider is not a calibrated velocity. Keep weak/medium/strong
        // estimates while unset, otherwise bracket its currently visible position.
        double[] strength=Double.isFinite(bar)?new double[]{Math.max(.03,bar-.12),bar,Math.min(1,bar+.10)}
                :new double[]{.26,.55,.88};
        ShotEngine.Result[] paths=new ShotEngine.Result[strength.length];
        for(int i=0;i<strength.length;i++)
            paths[i]=ShotEngine.shoot(table,positions,cue,angle,strength[i],spin==null?0:spin.follow,spin==null?0:spin.side);
        double[] limits={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY};
        boolean limited=false;
        if(markerObject>=0){
            // A close marker can put ball/rail outcomes a pixel apart.
            // Compare two plausible nearby geometries at medium strength,
            // then stop each strength at its first unsupported contact.
            int common=paths[1].events.size();
            int alternatives=0;
            ShotEngine.Point fixed=positions.get(markerObject);
            double offX=-Math.sin(angle)*1.6,offY=Math.cos(angle)*1.6;
            for(int sign:new int[]{-1,1}){
                List<ShotEngine.Point> perturbed=new ArrayList<>(positions);
                perturbed.set(markerObject,new ShotEngine.Point(fixed.x+sign*offX,fixed.y+sign*offY));
                try {
                    ShotEngine.Table neighbor=new ShotEngine.Table(width,height,physicsRadius,
                        1.87*physicsRadius,width*.12,.94,.68+sign*.055);
                    ShotEngine.Result alternative=ShotEngine.shoot(neighbor,perturbed,cue,angle,strength[1],
                        spin==null?0:spin.follow,spin==null?0:spin.side);
                    common=Math.min(common,commonContacts(paths[1],alternative,physicsRadius));
                    alternatives++;
                } catch(IllegalArgumentException ignored){
                    // The hypothesized center lies in a cushion/ball. It is not a valid alternative.
                }
            }
            if(alternatives>0&&common<paths[1].events.size()){
                for(int i=0;i<paths.length;i++)
                    if(common<paths[i].events.size())limits[i]=paths[i].events.get(common).time;
                limited=true;
            }
        }
        return new Plans(paths,balls.size(),bar,spin,limits,limited);
    }
    private static int commonContacts(ShotEngine.Result a,ShotEngine.Result b,double radius){
        int count=Math.min(a.events.size(),b.events.size());
        for(int i=0;i<count;i++){
            ShotEngine.Event p=a.events.get(i),q=b.events.get(i);
            if(p.type!=q.type||p.a!=q.a||p.b!=q.b||
                Math.hypot(p.centerA.x-q.centerA.x,p.centerA.y-q.centerA.y)>radius*.72)return i;
        }
        return count;
    }
    private static boolean same(List<BallGrid.Ball> a,List<BallGrid.Ball> b,double tolerance) {
        if(b==null||a.size()!=b.size())return false;
        int used=0;
        for(BallGrid.Ball q:a){
            int best=-1; double lim=tolerance;
            for(int j=0;j<b.size();j++)if((used&(1<<j))==0){
                BallGrid.Ball p=b.get(j);double d=Math.hypot(q.x-p.x,q.y-p.y);
                if(d<lim){lim=d;best=j;}
            }
            if(best<0)return false;used|=1<<best;
        }
        return true;
    }
    public void reset(){anchor=null;stable=0;}
}
