package io.pooloverlay.physics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 2D approximate practice-table model. Coordinates and speeds use table units, not game internals. */
public final class ShotEngine {
    private ShotEngine() {}
    public static final class Table {
        public final double width,height,radius,pocketRadius,friction,ballBounce,railBounce;
        public Table(double width,double height,double radius,double pocketRadius,double friction,double ballBounce,double railBounce){
            if(!positive(width)||!positive(height)||!positive(radius)||width<radius*8||height<radius*8
                    ||!Double.isFinite(pocketRadius)||pocketRadius<0||pocketRadius>radius*3||!positive(friction)
                    ||!unit(ballBounce)||!unit(railBounce)) throw new IllegalArgumentException("Invalid table");
            this.width=width;this.height=height;this.radius=radius;this.pocketRadius=pocketRadius;
            this.friction=friction;this.ballBounce=ballBounce;this.railBounce=railBounce;
        }
    }
    public static final class Point {
        public final double x,y,t;
        public Point(double x,double y){this(x,y,0);}
        Point(double x,double y,double t){this.x=x;this.y=y;this.t=t;}
    }
    public enum Contact { BALL, RAIL, POCKET }
    public static final class Event {
        public final Contact type;
        public final int a,b;
        public final double time;
        public final Point centerA,centerB;
        Event(Contact type,int a,int b,double time,State stateA,State stateB){
            this.type=type;this.a=a;this.b=b;this.time=time;
            this.centerA=new Point(stateA.x,stateA.y);
            this.centerB=stateB==null?null:new Point(stateB.x,stateB.y);
        }
    }
    public static final class Result {
        public final List<List<Point>> paths;
        public final List<Event> events;
        public final List<Boolean> pocketed;
        public final boolean stopped;
        Result(List<List<Point>> paths,List<Event> events,List<Boolean> pocketed,boolean stopped) {
            this.paths=Collections.unmodifiableList(paths);
            this.events=Collections.unmodifiableList(events);
            this.pocketed=Collections.unmodifiableList(pocketed);
            this.stopped=stopped;
        }
    }
    private static final class State {
        double x,y,vx,vy,side,draw,slideX,slideY,slideAge,clock;
        boolean out,touched;
        final List<Point> path=new ArrayList<>();
    }
    private static boolean positive(double v){return Double.isFinite(v)&&v>0;}
    private static boolean unit(double v){return Double.isFinite(v)&&v>=0&&v<=1;}
    private static double clip(double v,double max){return Math.max(-max,Math.min(max,v));}

    /** Forward/draw and side-spin inputs are normalized [-1,1], power [0,1]. */
    public static Result shoot(Table t,List<Point> balls,int cue,double angle,double power,double draw,double side) {
        if(t==null||balls==null||balls.isEmpty()||balls.size()>16||cue<0||cue>=balls.size()||!Double.isFinite(angle)
                ||!unit(power)||!Double.isFinite(draw)||Math.abs(draw)>1||!Double.isFinite(side)||Math.abs(side)>1)
            throw new IllegalArgumentException("Invalid shot");
        double r=t.radius, diameter=2*r;
        State[] s=new State[balls.size()];
        for(int i=0;i<s.length;i++){
            Point p=balls.get(i);
            if(p==null||!Double.isFinite(p.x)||!Double.isFinite(p.y)||p.x<r||p.y<r||p.x>t.width-r||p.y>t.height-r)
                throw new IllegalArgumentException("Ball outside playing area");
            for(int j=0;j<i;j++)if(Math.hypot(s[j].x-p.x,s[j].y-p.y)<diameter-1e-6)
                throw new IllegalArgumentException("Overlapping starting balls");
            State q=new State();q.x=p.x;q.y=p.y;s[i]=q;q.path.add(p);
        }
        State white=s[cue];
        double speed=t.width*(.42+.94*power)*power;
        white.vx=Math.cos(angle)*speed;white.vy=Math.sin(angle)*speed;
        white.draw=draw;white.side=side;
        List<Event> events=new ArrayList<>();
        double time=0,nextPoint=0;
        boolean stopped=false;
        for(int step=0;step<7000&&time<12&&events.size()<320;step++){
            double fastest=0;
            for(State q:s)if(!q.out)fastest=Math.max(fastest,Math.hypot(q.vx,q.vy));
            boolean sliding=false;
            for(State q:s)if(!q.out&&q.slideAge>0){sliding=true;break;}
            if(fastest<r*.015&&!sliding){stopped=true;break;}
            // Each ball traverses at most 1/12 of its radius before collision resolution.
            double dt=Math.min(.008, r/(Math.max(fastest,r)*12));
            time+=dt;
            for(int i=0;i<s.length;i++){
                State q=s[i]; if(q.out)continue;
                q.clock=time;
                q.x+=q.vx*dt;q.y+=q.vy*dt;
                if(pocket(t,q)){sink(q,events,i,time);continue;}
                rail(t,q,events,i,time);
            }
            for(int pass=0;pass<4;pass++) {
                for(int i=0;i<s.length;i++) if(!s[i].out)
                    for(int j=i+1;j<s.length;j++) if(!s[j].out)
                        collide(t,s[i],s[j],i,j,cue,time,events);
                for(int i=0;i<s.length;i++)if(!s[i].out){
                    if(pocket(t,s[i]))sink(s[i],events,i,time);
                    else rail(t,s[i],events,i,time);
                }
            }
            for(State q:s) if(!q.out) {
                double old=Math.hypot(q.vx,q.vy);
                double factor=old>0?Math.max(0,1-t.friction*dt/old):0;
                q.vx*=factor;q.vy*=factor;
                if(q.slideAge>0) {
                    // Relax toward a rolling state over a finite sliding interval.
                    // Ramp over the first part instead of imposing an instant post-contact kick.
                    double age=.28-q.slideAge;
                    double amount=Math.min(1,age/.09)*Math.min(dt,q.slideAge);
                    q.vx+=q.slideX*amount;q.vy+=q.slideY*amount;
                    q.slideAge=Math.max(0,q.slideAge-dt);
                }
                q.side*=Math.exp(-dt*1.1);q.draw*=Math.exp(-dt*1.5);
            }
            if(time>=nextPoint){
                for(State q:s)if(!q.out)mark(q);
                nextPoint=time+.035;
            }
        }
        List<List<Point>> paths=new ArrayList<>();List<Boolean> gone=new ArrayList<>();
        for(State q:s){mark(q);paths.add(Collections.unmodifiableList(q.path));gone.add(q.out);}
        return new Result(paths,events,gone,stopped);
    }
    private static void mark(State q){
        Point prev=q.path.get(q.path.size()-1);
        if(Math.hypot(prev.x-q.x,prev.y-q.y)>1e-8)q.path.add(new Point(q.x,q.y,q.clock));
    }
    private static boolean pocket(Table t,State q){
        if(t.pocketRadius<=0)return false;
        // Six modeled apertures on cushion centerlines; not a jaw or lip simulation.
        for(int i=0;i<3;i++)for(int j=0;j<2;j++){
            double x=i==0?t.radius:i==1?t.width*.5:t.width-t.radius;
            double y=j==0?t.radius:t.height-t.radius;
            if(Math.hypot(q.x-x,q.y-y)<t.pocketRadius)return true;
        }
        return false;
    }
    private static void sink(State q,List<Event> events,int idx,double time){
        q.out=true;q.vx=q.vy=0;mark(q);events.add(new Event(Contact.POCKET,idx,-1,time,q,null));
    }
    private static void rail(Table t,State q,List<Event> events,int idx,double time){
        double r=t.radius;boolean active=false;
        if(q.x<r||q.x>t.width-r){
            boolean left=q.x<r;
            q.x=left?r:t.width-r;
            if((left&&q.vx<0)||(!left&&q.vx>0)){
                double normal=q.vx;q.vx*=-t.railBounce;
                q.vy+=Math.abs(normal)*q.side*(left?-.20:.20);q.side*=.55;active=true;
            }
        }
        if(q.y<r||q.y>t.height-r){
            boolean top=q.y<r;
            q.y=top?r:t.height-r;
            if((top&&q.vy<0)||(!top&&q.vy>0)){
                double normal=q.vy;q.vy*=-t.railBounce;
                q.vx+=Math.abs(normal)*q.side*(top?.20:-.20);q.side*=.55;active=true;
            }
        }
        if(active){mark(q);events.add(new Event(Contact.RAIL,idx,-1,time,q,null));}
    }
    private static void collide(Table t,State a,State b,int ai,int bi,int cue,double time,List<Event> events){
        double dx=b.x-a.x,dy=b.y-a.y,dist=Math.hypot(dx,dy),diam=2*t.radius;
        if(dist>diam+1e-8||dist<1e-10)return;
        double nx=dx/dist,ny=dy/dist;
        double overlap=Math.max(0,diam-dist)*.5;
        a.x-=overlap*nx;a.y-=overlap*ny;b.x+=overlap*nx;b.y+=overlap*ny;
        double approaching=(a.vx-b.vx)*nx+(a.vy-b.vy)*ny;
        if(approaching<=1e-7)return;
        double impulse=(1+t.ballBounce)*.5*approaching;
        a.vx-=impulse*nx;a.vy-=impulse*ny;b.vx+=impulse*nx;b.vy+=impulse*ny;
        if(ai==cue&&!a.touched){roll(a,nx,ny,approaching);a.touched=true;}
        if(bi==cue&&!b.touched){roll(b,-nx,-ny,approaching);b.touched=true;}
        mark(a);mark(b);events.add(new Event(Contact.BALL,ai,bi,time,a,b));
    }
    private static void roll(State q,double nx,double ny,double closing){
        double residual=clip(q.draw*.25*closing,closing*.25);
        if(Math.abs(residual)>1e-8){
            q.slideX=residual*nx/.235;q.slideY=residual*ny/.235;q.slideAge=.28;
        }
        q.draw=0;
    }
}
