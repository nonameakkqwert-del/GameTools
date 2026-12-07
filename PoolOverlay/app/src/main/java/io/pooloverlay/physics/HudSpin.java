package io.pooloverlay.physics;

/** Reads the small cue-ball indicator on recognized layouts. No result if a red mark or white disk is unclear. */
public final class HudSpin {
    private HudSpin() {}
    public static final class Reading {
        public final double follow,side;
        Reading(double follow,double side){this.follow=follow;this.side=side;}
    }
    private static double clip(double d){return Math.max(-1,Math.min(1,d));}
    public static Reading find(int[] p,int w,int h) {
        if(p==null||w<300||h<160||(long)w*h>p.length)return null;
        int left=(int)(w*.86), right=(int)(w*.99), top=0, bottom=(int)(h*.124);
        int[] cols=new int[w];
        int best=0, peak=0;
        for(int x=left;x<right;x++) for(int y=top;y<bottom;y++)
            if(neutral(p[y*w+x]))cols[x]++;
        for(int x=left;x<right;x++)if(cols[x]>peak){peak=cols[x];best=x;}
        if(peak < w*.022 || peak > w*.052)return null;
        int l=best,r=best;
        while(l>left&&cols[l-1]>=peak*.34)l--;
        while(r+1<right&&cols[r+1]>=peak*.34)r++;
        int t=bottom,b=0;
        for(int y=top;y<bottom;y++){
            int n=0;
            for(int x=l;x<=r;x++)if(neutral(p[y*w+x]))n++;
            if(n >= (r-l)*.31){t=Math.min(t,y);b=Math.max(b,y);}
        }
        double width=r-l+1,height=b-t+1;
        if(height< w*.025 || width< w*.026 || width>w*.052 || width/height<.79||width/height>1.24)return null;
        double cx=(l+r)*.5,cy=(t+b)*.5,rad=(width+height)*.267;
        double sx=0,sy=0,sw=0;int red=0;
        for(int y=Math.max(top,t-2);y<Math.min(bottom,b+3);y++)for(int x=l-2;x<=r+2;x++){
            if(x<0||x>=w||Math.hypot(x-cx,y-cy)>rad+1)continue;
            int k=p[y*w+x];int rr=k>>16&255,g=k>>8&255,bl=k&255;
            int c=rr-Math.max(g,bl);
            if(rr>=124&&c>=29){double mass=Math.min(110,c);red++;sx+=x*mass;sy+=y*mass;sw+=mass;}
        }
        if(red<3||red>rad*rad*.55)return null;
        double horizontal=(sx/sw-cx)/rad,vertical=(cy-sy/sw)/rad;
        if(Math.hypot(horizontal,vertical)>1.05)return null;
        return new Reading(clip(Math.abs(vertical)<.09?0:vertical),clip(Math.abs(horizontal)<.09?0:horizontal));
    }
    private static boolean neutral(int p) {
        int r=p>>16&255,g=p>>8&255,b=p&255;
        return r>=147&&g>=137&&b>=111&&Math.abs(r-g)<=34&&Math.abs(g-b)<=45;
    }
}
