package io.pooloverlay.physics;

/** Reads the drawn power slider only while its colored fill and white cue handle are both visible. */
public final class HudPower {
    private HudPower() {}
    public static double find(int[] p,int w,int h) {
        double primary=wideHandle(p,w,h);
        return Double.isFinite(primary)?primary:darkTailHandle(p,w,h);
    }
    private static double wideHandle(int[] p,int w,int h) {
        if(p==null||w<300||h<160||(long)w*h>p.length)return Double.NaN;
        int left=(int)(w*.035),right=(int)(w*.137),top=(int)(h*.255),bottom=(int)(h*.86);
        int[] cols=new int[w]; int max=0, center=0;
        for(int x=left;x<right;x++){
            for(int y=top;y<bottom;y++)if(warm(p[y*w+x]))cols[x]++;
            if(cols[x]>max){max=cols[x];center=x;}
        }
        if(max<h*.30)return Double.NaN;
        int l=center,r=center;
        while(l>left&&cols[l-1]>=max*.59)l--;
        while(r+1<right&&cols[r+1]>=max*.59)r++;
        if(r-l+1<w*.010||r-l+1>w*.023)return Double.NaN;
        int start=bottom,end=top;
        for(int y=top;y<bottom;y++){
            int n=0;
            for(int x=l;x<=r;x++)if(warm(p[y*w+x]))n++;
            if(n >= (r-l+1)*.52){start=Math.min(start,y);end=Math.max(end,y);}
        }
        if(end-start<h*.31||end-start>h*.59)return Double.NaN;
        int best=0,bestRow=0;
        for(int y=start+3;y<end-2;y++){
            int n=0;
            for(int x=l+1;x<r;x++){
                int k=p[y*w+x],a=k>>16&255,g=k>>8&255,b=k&255;
                if(Math.min(a,Math.min(g,b))>148&&Math.max(a,Math.max(g,b))-Math.min(a,Math.min(g,b))<47)n++;
            }
            if(n>best){best=n;bestRow=y;}
        }
        if(best<Math.max(3,(int)(w*.0028))||best>r-l-2||bestRow<start+(end-start)*.04)return Double.NaN;
        int matchingRows=0;
        for(int y=bestRow-3;y<=bestRow+3;y++){
            for(int x=l+1;x<r;x++){
                int k=p[y*w+x],a=k>>16&255,g=k>>8&255,b=k&255;
                if(Math.min(a,Math.min(g,b))>163&&Math.max(a,Math.max(g,b))-Math.min(a,Math.min(g,b))<40){matchingRows++;break;}
            }
        }
        if(matchingRows<2)return Double.NaN;
        return Math.max(.03,Math.min(.99,(bestRow-start)/(double)(end-start)));
    }
    /** A compressed mobile capture may leave only two light handle pixels.
     * Require its lower dark band and a long colored power bar independently. */
    private static double darkTailHandle(int[] p,int w,int h){
        if(p==null||w<300||h<160||(long)w*h>p.length)return Double.NaN;
        int left=(int)(w*.035),right=(int)(w*.137),top=(int)(h*.255),bottom=(int)(h*.86);
        int[] cols=new int[right-left];
        int max=0,center=0;
        for(int x=left;x<right;x++){
            for(int y=top;y<bottom;y++)if(warm(p[y*w+x]))cols[x-left]++;
            if(cols[x-left]>max){center=x;max=cols[x-left];}
        }
        if(max<h*.32)return Double.NaN;
        int span=Math.max(2,(int)(w*.010)), l=Math.max(left,center-span),r=Math.min(right,center+span+1);
        int start=bottom,end=top;
        for(int y=top;y<bottom;y++){
            int n=0;
            for(int x=l;x<r;x++)if(warm(p[y*w+x]))n++;
            if(n>=Math.max(3,span/2)){start=Math.min(start,y);end=Math.max(end,y);}
        }
        if(end-start<h*.32||end-start>h*.59)return Double.NaN;
        int best=0,bestRow=0;
        int t=Math.max(2,(int)Math.round(h*.008)), brightWidth=Math.max(1,(int)Math.round(w*.0018));
        for(int y=start+Math.max(3,(end-start)/12);y<end-t*3;y++){
            for(int x=l;x<r;x++){
                int glow=0,black=0;
                for(int yy=y-1;yy<=y+1;yy++)for(int xx=x-brightWidth;xx<=x+brightWidth;xx++){
                    int k=p[yy*w+xx],red=k>>16&255,g=k>>8&255,b=k&255;
                    if(Math.min(red,Math.min(g,b))>148&&Math.max(red,Math.max(g,b))-Math.min(red,Math.min(g,b))<47)glow++;
                }
                if(glow<5)continue;
                for(int yy=y+t;yy<=y+2*t;yy++)for(int xx=x-brightWidth;xx<=x+brightWidth;xx++){
                    int k=p[yy*w+xx],red=k>>16&255,g=k>>8&255,b=k&255;
                    if(Math.max(red,Math.max(g,b))<=95)black++;
                }
                if(black<4)continue;
                int score=glow*2+Math.min(black,12);
                if(score>best){best=score;bestRow=y;}
            }
        }
        return best<15?Double.NaN:Math.max(.03,Math.min(.99,(bestRow-start)/(double)(end-start)));
    }
    private static boolean warm(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        return r>=157&&r-b>=68&&r-g>=24;
    }
}
