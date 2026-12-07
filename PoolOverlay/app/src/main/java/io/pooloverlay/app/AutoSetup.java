package io.pooloverlay.app;

import java.util.ArrayList;

/** Frame-only calibration for the blue practice table. No coordinates are stored per phone. */
final class AutoSetup {
    static final class Result {
        final int left, top, right, bottom;
        final double x, y, radius, angle, tx, ty, contact, guideEnd, markerX, markerY;
        Result(int l,int t,int r,int b,double x,double y,double radius,double angle) {
            this(l,t,r,b,x,y,radius,angle,Double.NaN,Double.NaN,Double.NaN,0);
        }
        Result(int l,int t,int r,int b,double x,double y,double radius,double angle,double tx,double ty,double contact,double guideEnd) {
            this(l,t,r,b,x,y,radius,angle,tx,ty,contact,guideEnd,Double.NaN,Double.NaN);
        }
        Result(int l,int t,int r,int b,double x,double y,double radius,double angle,double tx,double ty,double contact,double guideEnd,double markerX,double markerY) {
            left=l;top=t;right=r;bottom=b;this.x=x;this.y=y;this.radius=radius;this.angle=angle;
            this.tx=tx;this.ty=ty;this.contact=contact;this.guideEnd=guideEnd;
            this.markerX=markerX;this.markerY=markerY;
        }
    }
    static final class Candidate {
        final int x,y; final double disk;
        Candidate(int x,int y,double disk){this.x=x;this.y=y;this.disk=disk;}
    }
    private static final double[] UX = new double[16], UY = new double[16];
    static { for(int i=0;i<16;i++){UX[i]=Math.cos(i*Math.PI/8);UY[i]=Math.sin(i*Math.PI/8);} }
    static double tableBallRadius(Result result){
        // withContact uses an enlarged fit radius for a legacy guide, not a changing actual ball.
        return (result.right-result.left)*.0145;
    }
    static Result find(int[] p,int w,int h) {return find(p,w,h,null);}
    static Result find(int[] p,int w,int h,Result prior) {
        if(w<240 || h<120 || p==null || (long)w*h>p.length)return null;
        int l=w,r=-1,t=-1,b=-1;
        for(int x=w/10;x<w*9/10;x++)if(column(p,w,h,x)) {
            l=Math.min(l,x);r=Math.max(r,x);
        }
        if(r-l < .43*w || r-l > .88*w)return null;
        for(int y=h*2/5;y<h*96/100;y++)if(row(p,w,l,r,y)>=10)b=y;
        if(b<0)return null;
        // A 2:1 playfield lets us recover the partly occluded upper edge of the editor.
        int pad=Math.max(2,(r-l)/67);
        l+=pad;r-=pad;b-=pad;
        int estimated=b-(r-l)/2;
        if(estimated<h/10||estimated>h*37/100)return null;
        for(int y=Math.max(h/10,estimated-pad);y<Math.min(b,estimated+pad*2);y++)
            if(row(p,w,l,r,y)>=9){t=y;break;}
        t=t<0?estimated:Math.max(estimated,t);
        double rad=(r-l)*.0145;
        int margin=(int)Math.ceil(rad*1.65)+1;
        ArrayList<Candidate> list=new ArrayList<>();
        for(int y=t+margin;y<b-margin;y+=2)for(int x=l+margin;x<r-margin;x+=2) {
            if(white(p[y*w+x])<=0&&white(p[(y-3)*w+x])<=0&&white(p[(y+3)*w+x])<=0)continue;
            double s=disk(p,w,x,y,rad);
            if(s<.51)continue;
            int duplicate=-1;
            for(int j=0;j<list.size();j++) {
                Candidate q=list.get(j);
                if(Math.hypot(x-q.x,y-q.y)<rad*1.65){duplicate=j;break;}
            }
            if(duplicate>=0){if(s>list.get(duplicate).disk)list.set(duplicate,new Candidate(x,y,s));continue;}
            if(list.size()<24)list.add(new Candidate(x,y,s));
        }
        Result best=null;
        double firstScore=0,secondScore=0;
        for(Candidate c:list) {
            int x=c.x,y=c.y;
            double hi=c.disk;
            for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++) {
                double d=disk(p,w,c.x+dx,c.y+dy,rad);
                if(d>hi){x=c.x+dx;y=c.y+dy;hi=d;}
            }
            LineFinder.Result q=null;
            int bestX=x,bestY=y;
            double score=0;
            for(int dy=-2;dy<=2;dy++)for(int dx=-1;dx<=1;dx++) {
                double d=disk(p,w,x+dx,y+dy,rad);
                if(d<.49)continue;
                LineFinder.Result attempt=LineFinder.find(p,w,h,x+dx,y+dy,rad,Double.NaN,l,t,r,b);
                if(attempt==null||attempt.score<.44)continue;
                double trial=.64*attempt.score+.36*d-.012*(Math.abs(dx)+Math.abs(dy));
                if(trial>score){score=trial;q=attempt;bestX=x+dx;bestY=y+dy;}
            }
            if(q==null) {
                for(int dy=-2;dy<=2;dy++) {
                    if(disk(p,w,x,y+dy,rad)<.47)continue;
                    LineFinder.Result attempt=distal(p,w,x,y+dy,rad,l,t,r,b);
                    if(attempt==null)continue;
                    double trial=.60*attempt.score+.39*hi-.015*Math.abs(dy);
                    if(trial>score){score=trial;q=attempt;bestX=x;bestY=y+dy;}
                }
            }
            if(q==null){
                LineFinder.Result near=shortGuide(p,w,h,x,y,rad,l,t,r,b);
                if(near!=null){
                    q=near;
                    score=.58*near.score+.42*hi;
                }
            }
            if(q==null)continue;
            if(!Double.isFinite(q.markerX)){
                LineFinder.Result near=shortGuide(p,w,h,bestX,bestY,rad,l,t,r,b);
                if(near!=null&&angleDistance(near.angle,q.angle)<Math.toRadians(13))q=near;
            }
            x=bestX;y=bestY;
            if(prior!=null&&Math.hypot(prior.x-x,prior.y-y)<rad)score+=.1;
            if(score>firstScore) {
                secondScore=firstScore;firstScore=score;
                best=Double.isFinite(q.markerX)?
                    new Result(l,t,r,b,x,y,rad,q.angle,Double.NaN,Double.NaN,Double.NaN,0,q.markerX,q.markerY):
                    new Result(l,t,r,b,x,y,rad,refine(p,w,x,y,rad,q.angle,l,t,r,b));
            } else if(score>secondScore)secondScore=score;
        }
        if(firstScore-secondScore<.027||best==null)return null;
        return Double.isFinite(best.markerX)?best:withContact(p,w,best);
    }
    private static boolean column(int[] p,int w,int h,int x) {
        int n=0;
        for(int i=0;i<15;i++)if(blue(p[(h*(44+2*i)/100)*w+x]))n++;
        return n>=10;
    }
    private static int row(int[] p,int w,int l,int r,int y) {
        int n=0;
        for(int i=0;i<15;i++)if(blue(p[y*w+l+(r-l)*(7+6*i)/100]))n++;
        return n;
    }
    private static boolean blue(int p) {
        int r=p>>16&255,g=p>>8&255,b=p&255;
        return b>=93&&g>=65&&b-r>=38&&g-r>=23&&b-g<=112;
    }
    private static double disk(int[] p,int w,int x,int y,double r) {
        int core=0,inner=0,outer=0,edge=0;
        for(int i=0;i<16;i++) {
            if(white(p[(int)Math.round(y+UY[i]*r*.32)*w+(int)Math.round(x+UX[i]*r*.32)])>0)core++;
            if(white(p[(int)Math.round(y+UY[i]*r*.68)*w+(int)Math.round(x+UX[i]*r*.68)])>0)inner++;
            if(white(p[(int)Math.round(y+UY[i]*r*.94)*w+(int)Math.round(x+UX[i]*r*.94)])>0)edge++;
            if(blue(p[(int)Math.round(y+UY[i]*r*1.49)*w+(int)Math.round(x+UX[i]*r*1.49)]))outer++;
        }
        if(core<3||inner<7||outer<6)return 0;
        return (inner+outer*.8+edge*.2)/32.0;
    }
    private static double white(int p) {
        int r=p>>16&255,g=p>>8&255,b=p&255;
        int min=Math.min(r,Math.min(g,b)),max=Math.max(r,Math.max(g,b));
        return min>=162 &&max-min<53?(min-151)/104.0:0;
    }
    /** Fit the first compact non-cloth disk that intersects the aligned guide. */
    private static Result withContact(int[] p,int w,Result a) {
        double ux=Math.cos(a.angle),uy=Math.sin(a.angle),rad=a.radius*1.10;
        double bestD=Double.POSITIVE_INFINITY,bestFit=0;
        int tx=0,ty=0;
        double guideEnd=guideEnd(p,w,a);
        int margin=(int)Math.ceil(rad*1.5)+1;
        for(int y=a.top+margin;y<a.bottom-margin;y++)for(int x=a.left+margin;x<a.right-margin;x++) {
            double vx=x-a.x,vy=y-a.y,along=vx*ux+vy*uy,off=vx*uy-vy*ux;
            if(along<rad*3.1||Math.abs(off)>=rad*1.97||along>bestD+rad*3.2)continue;
            int center=p[y*w+x];
            if(blue(center)||lum(center)<98)continue;
            int body=0, outer=0, vivid=0, rim=0;
            for(int j=0;j<16;j++){
                int k=p[(int)Math.round(y+UY[j]*rad*.70)*w+(int)Math.round(x+UX[j]*rad*.70)];
                if(!blue(k)&&lum(k)>103)body++;
                int max=Math.max(k>>16&255,Math.max(k>>8&255,k&255)),min=Math.min(k>>16&255,Math.min(k>>8&255,k&255));
                if(!blue(k)&&max-min>57&&lum(k)>98)vivid++;
                int edge=p[(int)Math.round(y+UY[j]*rad*.92)*w+(int)Math.round(x+UX[j]*rad*.92)];
                if(!blue(edge)&&lum(edge)>96)rim++;
                if(blue(p[(int)Math.round(y+UY[j]*rad*1.23)*w+(int)Math.round(x+UX[j]*rad*1.23)]))outer++;
            }
            if(body<10||outer<9||vivid<4||rim<6)continue;
            double d=along-Math.sqrt(4*rad*rad-off*off);
            double fit=body+.82*rim+.73*outer+.20*vivid;
            if(guideEnd>=25&&d<guideEnd-rad*3.1)continue;
            if(!isolated(p,w,a,x,y,rad))continue;
            if(!Double.isFinite(bestD)||d<bestD-rad*1.35 || (Math.abs(d-bestD)<=rad*1.35&&fit>bestFit)){
                bestD=d;bestFit=fit;tx=x;ty=y;
            }
        }
        if(!Double.isFinite(bestD))return new Result(a.left,a.top,a.right,a.bottom,a.x,a.y,a.radius,a.angle,Double.NaN,Double.NaN,Double.NaN,guideEnd);
        return new Result(a.left,a.top,a.right,a.bottom,a.x,a.y,rad,a.angle,tx,ty,bestD,guideEnd);
    }
    private static boolean isolated(int[] p,int w,Result a,int x,int y,double rad) {
        int fabric=0,n=0;
        for(int dy=(int)(-rad*3);dy<=rad*3;dy+=3)for(int dx=(int)(-rad*3);dx<=rad*3;dx+=3) {
            double d=dx*dx+dy*dy;
            if(d<rad*rad*1.6||d>rad*rad*9)continue;
            int xx=x+dx,yy=y+dy;
            if(xx<a.left||xx>=a.right||yy<a.top||yy>=a.bottom)continue;
            n++;
            if(blue(p[yy*w+xx]))fabric++;
        }
        return n>15&&fabric >= n*.68;
    }
    private static double guideEnd(int[] p,int w,Result a) {
        double ux=Math.cos(a.angle),uy=Math.sin(a.angle),end=0;
        int gaps=0;
        for(double d=a.radius+7;d<Math.hypot(a.right-a.left,a.bottom-a.top);d+=2){
            double x=a.x+ux*d,y=a.y+uy*d;
            if(x<a.left+7||x>=a.right-7||y<a.top+7||y>=a.bottom-7)break;
            double v=0;
            for(int j=-2;j<=2;j++)v=Math.max(v,guide(p,w,x-uy*j,y+ux*j,ux,uy));
            if(v>.18){end=d;gaps=0;}else if(++gaps>8)break;
        }
        return end;
    }
    /** Near a rail the first leg can be too short for the long-line finder.
     * Accept it only with a real bright spoke and a thin, empty contact ring.
     */
    private static LineFinder.Result shortGuide(int[] p,int w,int h,int x,int y,double rad,int l,int t,int r,int b) {
        if(Math.min(Math.min(x-l,r-x),Math.min(y-t,b-y))>rad*5)return null;
        final int margin=(int)Math.ceil(rad+3);
        double best=0,bearing=0,second=0,bestX=0,bestY=0;
        for(int yy=Math.max(margin,y-(int)(rad*4));yy<=Math.min(h-margin-1,y+(int)(rad*4));yy++){
            for(int xx=Math.max(margin,x-(int)(rad*4));xx<=Math.min(w-margin-1,x+(int)(rad*4));xx++){
                double dx=xx-x,dy=yy-y,d=Math.hypot(dx,dy);
                if(d<rad*1.93||d>rad*4||xx<l-2||xx>r+2||yy<t-2||yy>b+2)continue;
                int rim=0,core=0;
                for(int k=0;k<16;k++){
                    if(white(p[(int)Math.round(yy+UY[k]*rad*.52)*w+(int)Math.round(xx+UX[k]*rad*.52)])>0)core++;
                }
                if(core>5)continue;
                for(int trial=0;trial<3;trial++){
                    double ringRad=rad*(.98+trial*.06);
                    int nRim=0,sector=0,all=0;
                    for(int k=0;k<16;k++){
                        if(white(p[(int)Math.round(yy+UY[k]*ringRad)*w+(int)Math.round(xx+UX[k]*ringRad)])>0){nRim++;sector++;}
                        if(k%4==3){if(sector>=2)all++;sector=0;}
                    }
                    if(all==4)rim=Math.max(rim,nRim);
                }
                if(rim<12)continue;
                double ux=dx/d,uy=dy/d;
                int supported=0,n=0;
                for(double j=rad+2;j<=d+1;j+=2){
                    n++;
                    if(guide(p,w,x+j*ux,y+j*uy,ux,uy)>.18)supported++;
                }
                if(n<5||supported<n*.78)continue;
                double score=rim+.3*supported-.45*core;
                double angle=Math.atan2(dy,dx);
                if(score>best){
                    if(best>0&&angleDistance(angle,bearing)>.20)second=Math.max(second,best);
                    best=score;bearing=angle;bestX=xx;bestY=yy;
                }else if(angleDistance(angle,bearing)>.20)second=Math.max(second,score);
            }
        }
        // The small score distinguishes the ring solution from a long-line
        // solution, so it will not be refit to the deflected outgoing branches.
        return best>=13&&best-second>=1.8?new LineFinder.Result(bearing,.43,bestX,bestY):null;
    }
    private static double angleDistance(double a,double b){return Math.abs(Math.atan2(Math.sin(a-b),Math.cos(a-b)));}
    private static double lum(int pixel){return ((pixel>>16&255)*.25+(pixel>>8&255)*.55+(pixel&255)*.20);}
    private static double guide(int[] p,int w,double x,double y,double dx,double dy){
        double best=0;
        for(int j=-1;j<=1;j++){
            double xx=x-dy*j,yy=y+dx*j;
            int k=p[(int)Math.round(yy)*w+(int)Math.round(xx)];
            double center=lum(k), white=white(k);
            int side1=p[(int)Math.round(yy+dx*2)*w+(int)Math.round(xx-dy*2)];
            int side2=p[(int)Math.round(yy-dx*2)*w+(int)Math.round(xx+dy*2)];
            double a=lum(side1),b=lum(side2);
            double rim=(center-Math.max(a,b))/142;
            // Accept a bright cyan center only when the game's dark outline is present
            // on both sides. A cyan line drawn on plain cloth is not a valid guide.
            double outlined=(a<115&&b<115&&center>143)?Math.max(0,rim):0;
            best=Math.max(best,(white*.8+outlined*.63)*(j==0?1:.76));
        }
        return best;
    }
    private static double rayScore(int[] p,int w,int cx,int cy,double rad,double a,int l,int t,int r,int b){
        double dx=Math.cos(a),dy=Math.sin(a),s=0,n=0;
        int near=0,support=0, gap=0;
        for(double d=rad+5;d<246;d+=2){
            double x=cx+dx*d,y=cy+dy*d;
            if(x<l+6||x>=r-6||y<t+6||y>=b-6)break;
            double v=guide(p,w,x,y,dx,dy);
            if(v>.18){support++;gap=0;if(d<rad+27)near++;s+=v*(1+d/210);}
            else if(++gap>8&&support>=12)break;
            if(d>rad+27&&near<3)break;
            n++;
        }
        if(near<3||support<11||n<12)return 0;
        return s/Math.max(24,n)+Math.min(.27,support*.0025);
    }
    private static LineFinder.Result distal(int[] p,int w,int cx,int cy,double rad,int l,int t,int r,int b) {
        double[] scores=new double[180];int best=0;
        for(int i=0;i<180;i++){
            scores[i]=rayScore(p,w,cx,cy,rad,i*Math.PI/90,l,t,r,b);
            if(scores[i]>scores[best])best=i;
        }
        double second=0, angle=best*Math.PI/90,score=scores[best];
        for(int j=0;j<180;j++){int d=Math.abs(j-best);if(Math.min(d,180-d)>6)second=Math.max(second,scores[j]);}
        if(score<.24||score-second<.08)return null;
        double start=angle;
        for(int j=-8;j<=8;j++){
            double a=start+Math.toRadians(j*.25),s=rayScore(p,w,cx,cy,rad,a,l,t,r,b);
            if(s>score){score=s;angle=a;}
        }
        return new LineFinder.Result(angle,Math.min(1,score));
    }
    private static double refine(int[] p,int w,int cx,int cy,double rad,double initial,int l,int t,int r,int b) {
        double best=-1,answer=initial;
        for(int i=-20;i<=20;i++) {
            double a=initial+Math.toRadians(i*.25),s=rayScore(p,w,cx,cy,rad,a,l,t,r,b);
            if(s>best){best=s;answer=a;}
        }
        return best>0?answer:initial;
    }
}
