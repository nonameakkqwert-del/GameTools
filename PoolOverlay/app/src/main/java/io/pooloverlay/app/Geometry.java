package io.pooloverlay.app;

import java.util.ArrayList;

/** Idealized 2-D billiards, using bounds for ball centers rather than cushions. */
final class Geometry {
    private static final double EPS = 1e-8;

    static final class P {
        final double x, y;
        P(double x, double y) { this.x = x; this.y = y; }
        P plus(P b) { return new P(x + b.x, y + b.y); }
        P minus(P b) { return new P(x - b.x, y - b.y); }
        P times(double t) { return new P(x*t, y*t); }
        double dot(P b) { return x*b.x + y*b.y; }
        double len() { return Math.hypot(x, y); }
        P unit() {
            double length = len();
            return !Double.isFinite(length) || length < EPS ? new P(0, 0) : times(1/length);
        }
    }

    static final class R {
        final double l, t, r, b;
        R(double l, double t, double r, double b) { this.l=l; this.t=t; this.r=r; this.b=b; }
        boolean contains(P p) {
            return r > l && b > t && p.x >= l-EPS && p.x <= r+EPS
                    && p.y >= t-EPS && p.y <= b+EPS;
        }
    }

    static final class Hit {
        final P center, normal;
        final double distance;
        Hit(P c, P n, double d) { center=c; normal=n; distance=d; }
    }

    static final class PathHit {
        final Hit hit;
        final P incoming;
        final int segment;
        PathHit(Hit hit, P incoming, int segment) {
            this.hit=hit; this.incoming=incoming; this.segment=segment;
        }
    }

    static Hit hit(P start, P direction, P ball, double radius) {
        P d=direction.unit(), delta=ball.minus(start);
        if (d.len()<.9 || !Double.isFinite(radius) || radius<=0) return null;
        double along=delta.dot(d), rr=4*radius*radius;
        double across=Math.abs(delta.x*d.y-delta.y*d.x);
        double discriminant=rr-across*across;
        // A grazing ray transfers no meaningful velocity.
        if (along<=EPS || !(discriminant>EPS)) return null;
        double distance=along-Math.sqrt(discriminant);
        if (distance < -EPS) return null;
        distance=Math.max(0,distance);
        P center=start.plus(d.times(distance));
        return new Hit(center,ball.minus(center).unit(),distance);
    }

    static PathHit firstHit(ArrayList<P> path, P ball, double radius) {
        for (int i=1;i<path.size();i++) {
            P start=path.get(i-1), travel=path.get(i).minus(start);
            double distance=travel.len();
            P incoming=travel.unit();
            Hit hit=hit(start,incoming,ball,radius);
            if (hit!=null && hit.distance<=distance+EPS) return new PathHit(hit,incoming,i);
        }
        return null;
    }

    static ArrayList<P> path(P start,P direction,R bounds,int reflections,double limit) {
        ArrayList<P> out=new ArrayList<>();
        out.add(start);
        P d=direction.unit(), p=start;
        if(!bounds.contains(start) || d.len()<.9 || !Double.isFinite(limit)) return out;
        for(int i=0;i<=reflections && limit>EPS;i++) {
            double tx=d.x>EPS?(bounds.r-p.x)/d.x:d.x<-EPS?(bounds.l-p.x)/d.x:Double.POSITIVE_INFINITY;
            double ty=d.y>EPS?(bounds.b-p.y)/d.y:d.y<-EPS?(bounds.t-p.y)/d.y:Double.POSITIVE_INFINITY;
            double t=Math.min(tx,ty);
            if(t < -EPS || !Double.isFinite(t)) break;
            t=Math.max(0,t);
            if (limit<t) {
                out.add(p.plus(d.times(limit)));
                break;
            }
            boolean flipX=Math.abs(t-tx)<1e-6, flipY=Math.abs(t-ty)<1e-6;
            p=new P(flipX?(d.x>0?bounds.r:bounds.l):p.x+d.x*t,
                    flipY?(d.y>0?bounds.b:bounds.t):p.y+d.y*t);
            if (t>EPS) out.add(p);
            limit-=t;
            d=new P(flipX?-d.x:d.x,flipY?-d.y:d.y);
        }
        return out;
    }
}
