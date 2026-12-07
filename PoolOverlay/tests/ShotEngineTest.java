package io.pooloverlay.physics;
import java.util.*;
import static io.pooloverlay.physics.ShotEngine.*;
public class ShotEngineTest {
    private static final Table T=new Table(200,100,2,0,20,.96,.78);
    static Point p(double x,double y){return new Point(x,y);}
    static void yes(boolean value,String label){if(!value)throw new AssertionError(label);}
    static Point end(Result q,int i){List<Point> p=q.paths.get(i);return p.get(p.size()-1);}
    static long count(Result q,Contact type){return q.events.stream().filter(e->e.type==type).count();}
    public static void main(String[] args) {
        Result chain=shoot(T,Arrays.asList(p(20,50),p(45,50),p(65,50),p(80,50)),0,0,.85,0,0);
        yes(count(chain,Contact.BALL)>=3&&end(chain,3).x>85,"four-ball contact chain");
        yes(chain.events.get(0).a==0&&chain.events.get(0).b==1,"first contact");
        Result bank=shoot(T,Arrays.asList(p(20,45),p(120,19)),0,Math.atan2(-.65,1),.85,0,0);
        yes(bank.events.get(0).type==Contact.RAIL&&count(bank,Contact.BALL)>0,"bank before contact");
        Result weak=shoot(T,Arrays.asList(p(20,50),p(100,50)),0,0,.08,0,0);
        Result strong=shoot(T,Arrays.asList(p(20,50),p(100,50)),0,0,.8,0,0);
        yes(count(weak,Contact.BALL)==0&&count(strong,Contact.BALL)>0,"power changes reach");
        Result draw=shoot(T,Arrays.asList(p(30,50),p(50,50)),0,0,.45,-1,0);
        Result follow=shoot(T,Arrays.asList(p(30,50),p(50,50)),0,0,.45,1,0);
        yes(end(draw,0).x<44&&end(follow,0).x>48,"draw versus follow");
        Result left=shoot(T,Collections.singletonList(p(75,16)),0,-Math.PI/2,.32,0,-1);
        Result right=shoot(T,Collections.singletonList(p(75,16)),0,-Math.PI/2,.32,0,1);
        yes(end(left,0).x<74&&end(right,0).x>76,"rail side spin");
        Table pockets=new Table(200,100,2,3.8,20,.96,.78);
        Result pot=shoot(pockets,Arrays.asList(p(100,40),p(100,18)),0,-Math.PI/2,.55,0,0);
        yes(pot.pocketed.get(1),"object ball enters middle pocket");
        Result no=shoot(T,Arrays.asList(p(20,50),p(100,50)),0,0,0,0,0);
        yes(no.stopped&&no.events.isEmpty()&&end(no,0).x==20,"zero strength");
        for(Result x:Arrays.asList(chain,bank,weak,strong,draw,follow,left,right,pot,no))
            for(List<Point> path:x.paths)for(Point pt:path)
                yes(Double.isFinite(pt.x)&&Double.isFinite(pt.y)&&pt.x>0&&pt.x<200&&pt.y>0&&pt.y<100,"finite path");
        System.out.println("9 scenarios verified: chain, contact order, bank, power, draw/follow, side spin, pocket, zero power, path bounds.");
    }
}
