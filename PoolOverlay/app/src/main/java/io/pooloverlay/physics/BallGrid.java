package io.pooloverlay.physics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Local disk proposals for a leveled image of the blue practice table. */
public final class BallGrid {
    private BallGrid(){}
    public static final class Ball {
        public final int x,y;
        public final double score;
        Ball(int x,int y,double score){this.x=x;this.y=y;this.score=score;}
    }
    /** A vivid compact spot that has not been accounted for is a warning, not a new ball. */
    static boolean hasUnresolvedColor(int[] px,int w,int h,int left,int top,int right,int bottom,double radius,List<Ball> balls) {
        int pad=(int)Math.ceil(radius*1.12);
        int delta=Math.max(2,(int)Math.round(radius*.45));
        for(int y=Math.max(top+pad,pad);y<Math.min(bottom-pad,h-pad);y+=2){
            for(int x=Math.max(left+pad,pad);x<Math.min(right-pad,w-pad);x+=2){
                int kind=solidHue(px[y*w+x]);
                if(kind==0)continue;
                int matching=0;
                for(int k=0;k<8;k++){
                    int xx=x+(int)Math.round(RING_X[k*3]*delta),yy=y+(int)Math.round(RING_Y[k*3]*delta);
                    if(solidHue(px[yy*w+xx])==kind)matching++;
                }
                if(matching<6)continue;
                boolean explained=false;
                for(Ball b:balls)if(Math.hypot(b.x-x,b.y-y)<radius*1.27){explained=true;break;}
                if(!explained)return true;
            }
        }
        return false;
    }
    private static int solidHue(int rgb){
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        if(g>=87&&g-r>42&&g-b>42)return 1;
        if(r>=135&&r-g>47&&r-b>55)return 2;
        if(r>=145&&g>=103&&g-b>51&&r-b>67)return 3;
        if(b>=87&&b-g>43&&r-g>19)return 4;
        return 0;
    }
    private static double distance(int a,int b) {
        int dr=(a>>16&255)-(b>>16&255),dg=(a>>8&255)-(b>>8&255),db=(a&255)-(b&255);
        return Math.sqrt(.38*dr*dr+.46*dg*dg+.28*db*db);
    }
    private static boolean fabricHue(int rgb){
        int red=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        return g-red>=32&&b-red>=51&&b-g>=17&&b-g<=78;
    }
    private static boolean brightInk(int rgb){
        int red=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        int lo=Math.min(red,Math.min(g,b)),hi=Math.max(red,Math.max(g,b));
        return lo>=156&&hi-lo<57;
    }
    private static final double[] RING_X=new double[24], RING_Y=new double[24];
    static {
        for(int i=0;i<24;i++){RING_X[i]=Math.cos(i*Math.PI/12);RING_Y[i]=Math.sin(i*Math.PI/12);}
    }
    private static int outlinedMarker(int[] px,int w,int h,Ball candidate,double r){
        final double[] radii={.82,.90,.97,1.03,1.09};
        int span=Math.max(2,(int)Math.ceil(r*.36)), edge=span+(int)Math.ceil(r*1.1)+1;
        if(candidate.x<edge||candidate.y<edge||candidate.x>=w-edge||candidate.y>=h-edge)return -1;
        // A real stripe can be white in one or two sectors; the guide has a bright
        // narrow circumference in all four sectors with little white in the middle.
        for(int dy=-span;dy<=span;dy++)for(int dx=-span;dx<=span;dx++){
            int x=candidate.x+dx,y=candidate.y+dy,mid=0;
            for(int i=0;i<24;i++)if(brightInk(px[(y+(int)Math.round(RING_Y[i]*r*.53))*w+x+(int)Math.round(RING_X[i]*r*.53)]))mid++;
            if(mid>7)continue;
            for(double scale:radii){
                int whites=0,all=0,inSector=0;
                for(int i=0;i<24;i++){
                    if(brightInk(px[(y+(int)Math.round(RING_Y[i]*r*scale))*w+x+(int)Math.round(RING_X[i]*r*scale)])){
                        whites++;inSector++;
                    }
                    if(i%6==5){if(inSector>=2)all++;inSector=0;}
                }
                if(all==4&&whites>=17&&whites-mid>=13)return y*w+x;
            }
        }
        return -1;
    }
    private static int[] compensateDimCloth(int[] px,int w,int h,int left,int top,int right,int bottom){
        int[] hist=new int[256];int n=0,tested=0;
        int insetX=(right-left)/3,insetY=(bottom-top)/3;
        for(int y=top+insetY;y<bottom-insetY;y+=4)
            for(int x=left+insetX;x<right-insetX;x+=4){
                int rgb=px[y*w+x];tested++;
                if(fabricHue(rgb)){hist[rgb>>8&255]++;n++;}
            }
        if(n<15||n<tested*.54)return null;
        int halfway=0,green=0;
        for(;green<255;green++){halfway+=hist[green];if(halfway>=n/2)break;}
        if(green<132)return null;
        // Don't brighten the common palette; only compensate modestly dim footage.
        if(green>=166)return px;
        int[] adjusted=px.clone();
        int[] curve=new int[256];
        for(int k=0;k<256;k++)curve[k]=Math.min(255,(k*174+green/2)/green);
        int x0=Math.max(0,left-32),x1=Math.min(w,right+32);
        for(int y=Math.max(0,top-32);y<Math.min(h,bottom+32);y++){
            for(int x=x0;x<x1;x++){
                int k=px[y*w+x];
                adjusted[y*w+x]=curve[k>>16&255]<<16|curve[k>>8&255]<<8|curve[k&255];
            }
        }
        return adjusted;
    }
    public static List<Ball> find(int[] px,int w,int h,int left,int top,int right,int bottom,double r) {
        List<Ball> out=new ArrayList<>();
        if(px==null||w<1||h<1||(long)w*h>px.length||!Double.isFinite(r)||r<4||r>20)return out;
        int pad=(int)Math.ceil(r+3);
        left=Math.max(left,pad);top=Math.max(top,pad);right=Math.min(right,w-pad);bottom=Math.min(bottom,h-pad);
        if(right<=left||bottom<=top)return out;
        px=compensateDimCloth(px,w,h,left,top,right,bottom);
        if(px==null)return out;
        int[] in=new int[24], outer=new int[24], ix=new int[24],iy=new int[24],ox=new int[24],oy=new int[24];
        int[] midx=new int[24],midy=new int[24], farx=new int[24],fary=new int[24];
        for(int i=0;i<24;i++){
            double a=i*Math.PI/12,dx=Math.cos(a),dy=Math.sin(a);
            ix[i]=(int)Math.round(dx*(r-1.6));iy[i]=(int)Math.round(dy*(r-1.6));
            ox[i]=(int)Math.round(dx*(r+1.6));oy[i]=(int)Math.round(dy*(r+1.6));
            midx[i]=(int)Math.round(dx*r*.49);midy[i]=(int)Math.round(dy*r*.49);
            farx[i]=(int)Math.round(dx*r*2.7);fary[i]=(int)Math.round(dy*r*2.7);
        }
        List<Ball> candidates=new ArrayList<>();
        for(int y=top;y<bottom;y++)for(int x=left;x<right;x++) {
            int flat=y*w+x;
            double sum=0;int coverage=0, ringCount=0;
            for(int i=0;i<24;i++){
                in[i]=px[flat+iy[i]*w+ix[i]];
                outer[i]=px[flat+oy[i]*w+ox[i]];
                double d=distance(in[i],outer[i]);
                sum+=Math.min(96,d);
                if(d>27)coverage++;
                if(d>38)ringCount++;
            }
            if(coverage<13||sum<24*28||ringCount<8)continue;
            // Expected cloth is estimated from the quadrant opposed to each visible interior edge.
            int outside=0,best=0;
            for(int i=0;i<24;i++){
                int ct=0;
                for(int j=0;j<24;j++)if(distance(outer[i],outer[j])<26)ct++;
                if(ct>best){best=ct;outside=outer[i];}
            }
            int near=0,quad=0;
            for(int i=0;i<24;i++)if(distance(in[i],outside)>27)near++;
            for(int j=0;j<4;j++){
                int cnt=0;
                for(int k=0;k<6;k++)if(distance(in[j*6+k],outside)>27)cnt++;
                if(cnt>=3)quad++;
            }
            if(near<12||quad<3)continue;
            int core=0,fill=0;
            for(int i=0;i<24;i++)if(distance(px[flat+midy[i]*w+midx[i]],outside)>26)fill++;
            if(fill<17)continue;
            // The game's outlined aim marker and the cyan rail are not filled balls.
            int nearFabric=0,ink=0,swatches=0;
            for(int i=0;i<24;i++){
                int farX=x+farx[i],farY=y+fary[i];
                if(farX>=left&&farX<right&&farY>=top&&farY<bottom&&fabricHue(px[farY*w+farX]))swatches++;
            }
            if(swatches>=6){
                for(int i=0;i<24;i++){
                    int v=px[flat+midy[i]*w+midx[i]];
                    if(brightInk(v))ink++;
                    for(int j=0;j<24;j+=2){
                        int farX=x+farx[j],farY=y+fary[j];
                        if(farX>=left&&farX<right&&farY>=top&&farY<bottom){
                            int f=px[farY*w+farX];
                            if(fabricHue(f)&&distance(v,f)<19){nearFabric++;break;}
                        }
                    }
                }
                if(nearFabric>=11&&ink<=5)continue;
            }
            for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++){
                int v=px[flat+dy*w+dx];
                if(distance(v,outside)>26)core++;
            }
            if(core<17)continue;
            int centerIrregular=0;
            for(int i=0;i<24;i++)if(distance(px[flat],in[i])>58)centerIrregular++;
            if(centerIrregular>=18&&quad<4)continue;
            double score=sum/24+coverage*.93+quad*3+core*.52;
            if(score<91)continue;
            candidates.add(new Ball(x,y,score));
        }
        candidates.sort(Comparator.comparingDouble((Ball b)->b.score).reversed());
        double d2=(r*1.70)*(r*1.70);
        List<Ball> markers=new ArrayList<>(2);
        double markerRadius2=r*r*1.35;
        outer: for(Ball b:candidates){
            for(Ball c:out)if((b.x-c.x)*(b.x-c.x)+(b.y-c.y)*(b.y-c.y)<d2)continue outer;
            for(Ball c:markers)if((b.x-c.x)*(b.x-c.x)+(b.y-c.y)*(b.y-c.y)<markerRadius2)continue outer;
            int marker=outlinedMarker(px,w,h,b,r);
            if(marker>=0){markers.add(new Ball(marker%w,marker/w,0));continue;}
            out.add(b);
        }
        return out;
    }
}
