package io.pooloverlay.app;

/** Experimental detector for a thin, light, neutral guide ray from a manually marked cue ball. */
final class LineFinder {
    static final class Result {
        final double angle,score,markerX,markerY;
        Result(double angle,double score){this(angle,score,Double.NaN,Double.NaN);}
        Result(double angle,double score,double markerX,double markerY){
            this.angle=angle;this.score=score;this.markerX=markerX;this.markerY=markerY;
        }
    }
    private static final int ANGLES=180;
    private static final double[] DX=new double[ANGLES],DY=new double[ANGLES];
    static {
        for(int i=0;i<ANGLES;i++) {
            DX[i]=Math.cos(i*Math.PI/90);
            DY[i]=Math.sin(i*Math.PI/90);
        }
    }

    static Result find(int[] pixels,int w,int h,double x,double y,double radius,double previous){
        return find(pixels,w,h,x,y,radius,previous,0,0,w,h);
    }

    static Result find(int[] pixels,int w,int h,double x,double y,double radius,double previous,
                       int left,int top,int right,int bottom){
        if(pixels==null || w<=0 || h<=0 || (long)w*h>pixels.length || !Double.isFinite(x)
                || !Double.isFinite(y) || !Double.isFinite(radius) || radius<=0) return null;
        left=Math.max(0,left); top=Math.max(0,top);
        right=Math.min(w,right); bottom=Math.min(h,bottom);
        if(x<left || x>=right || y<top || y>=bottom) return null;
        final double edge=Math.max(3,Math.min(6,radius*.45));
        final double start=radius+Math.max(3,radius*.3), length=Math.max(35,Math.min(100,radius*6+30));
        int bestIndex=0;
        double best=0;
        double[] scores=new double[ANGLES];
        for(int i=0;i<ANGLES;i++){
            double dx=DX[i],dy=DY[i], sum=0;
            int samples=0, supported=0;
            for(double t=start;t<start+length;t+=2) {
                double xx=x+dx*t, yy=y+dy*t;
                if(xx<left+edge || xx>=right-edge || yy<top+edge || yy>=bottom-edge) break;
                double center=0;
                for(int j=-1;j<=1;j++) center=Math.max(center,white(pixels,w,xx-dy*j,yy+dx*j));
                double flank=Math.max(white(pixels,w,xx-dy*edge,yy+dx*edge),
                                      white(pixels,w,xx+dy*edge,yy-dx*edge));
                double contrast=Math.max(0,center-flank);
                sum+=contrast;
                if(contrast>=.24) supported++;
                samples++;
            }
            if(samples<9 || supported<8) continue;
            // Do not mistake a short isolated bright feature for a long ray.
            double score=sum/Math.max(14,samples);
            if(Double.isFinite(previous) && distance(i*Math.PI/90,previous)<Math.PI/8) score+=.025;
            scores[i]=score;
            if(score>best) { best=score; bestIndex=i; }
        }
        double angle=bestIndex*Math.PI/90, second=0;
        for(int i=0;i<ANGLES;i++) if(distance(i*Math.PI/90,angle)>Math.toRadians(12))
            second=Math.max(second,scores[i]);
        return best>=.35 && best-second>=.065 ? new Result(angle,Math.min(1,best)) : null;
    }

    private static double distance(double a,double b) {
        return Math.abs(Math.atan2(Math.sin(a-b),Math.cos(a-b)));
    }

    private static double white(int[] pixels,int w,double x,double y){
        int rgb=pixels[(int)Math.round(y)*w+(int)Math.round(x)];
        int r=(rgb>>>16)&255,g=(rgb>>>8)&255,b=rgb&255;
        int min=Math.min(r,Math.min(g,b)),max=Math.max(r,Math.max(g,b));
        return min>175 && max-min<48 ? (min-150)/105.0 : 0;
    }
}
