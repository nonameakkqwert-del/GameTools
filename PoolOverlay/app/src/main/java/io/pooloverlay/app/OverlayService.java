package io.pooloverlay.app;
import android.app.*;import android.content.*;import android.content.res.Configuration;import android.graphics.*;import android.hardware.display.*;import android.media.*;import android.media.projection.*;import android.os.*;import android.util.DisplayMetrics;import android.view.*;import android.widget.*;
import java.util.ArrayList;
import static io.pooloverlay.app.Geometry.*;
public class OverlayService extends Service {
 WindowManager wm; WindowManager.LayoutParams full,bar; AimView aim; LinearLayout controls; TextView status; MediaProjection projection; VirtualDisplay display; ImageReader reader; HandlerThread worker; Handler main=new Handler(Looper.getMainLooper());
 volatile P cue; P target,first,second; volatile double angle=Double.NaN,radius=13; volatile boolean auto=false; int stage=0,bounces=2; int screenW,screenH,w,h; long last; int[] rgb; int captureOrientation;
 volatile Scan scan; int generation;
 static final class Scan {
  final P cue, first, second;
  final int x,y, generation;
  final double radius, previous;
  Scan(P cue,P first,P second,int x,int y,int generation,double radius,double previous){
   this.cue=cue;this.first=first;this.second=second;this.x=x;this.y=y;this.generation=generation;
   this.radius=radius;this.previous=previous;
  }
 }
 void refreshScan() {
  generation++;
  if(!auto||cue==null||first==null||second==null||aim==null){scan=null;return;}
  int[] xy=new int[2];aim.getLocationOnScreen(xy);
  scan=new Scan(cue,first,second,xy[0],xy[1],generation,radius,angle);
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){if(i==null){stopSelf();return START_NOT_STICKY;}if(projection!=null)return START_NOT_STICKY;try{NotificationManager n=getSystemService(NotificationManager.class);n.createNotificationChannel(new NotificationChannel("pool","Pool Overlay",NotificationManager.IMPORTANCE_LOW));startForeground(1,new Notification.Builder(this,"pool").setSmallIcon(android.R.drawable.ic_menu_compass).setContentTitle("Pool Overlay · захват экрана").setOngoing(true).build());projection=getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("code",Activity.RESULT_OK),i.getParcelableExtra("data"));if(projection==null){stopSelf();return START_NOT_STICKY;}captureOrientation=getResources().getConfiguration().orientation;projection.registerCallback(new MediaProjection.Callback(){public void onStop(){stopSelf();}},main);wm=getSystemService(WindowManager.class);DisplayMetrics dm=new DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(dm);screenW=dm.widthPixels;screenH=dm.heightPixels;w=Math.min(screenW,960);h=Math.round((float)screenH*w/screenW);worker=new HandlerThread("pool-frames");worker.start();reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);reader.setOnImageAvailableListener(r->frame(r),new Handler(worker.getLooper()));display=projection.createVirtualDisplay("PoolOverlay",w,h,Math.max(1,Math.round((float)dm.densityDpi*w/screenW)),DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,null);show();}catch(Exception e){android.util.Log.e("PoolOverlay","start",e);stopSelf();}return START_NOT_STICKY;}
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onConfigurationChanged(Configuration configuration) {
  super.onConfigurationChanged(configuration);
  if(captureOrientation!=0&&configuration.orientation!=captureOrientation){
   Toast.makeText(this,"Ориентация изменилась: запустите оверлей и разметьте стол заново",Toast.LENGTH_SHORT).show();
   stopSelf();
  }
 }
 void show(){aim=new AimView();full=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT);full.gravity=Gravity.TOP|Gravity.LEFT;full.alpha=.75f;if(Build.VERSION.SDK_INT>=28)full.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;wm.addView(aim,full);controls=new LinearLayout(this);controls.setOrientation(1);controls.setPadding(dp(4),dp(2),dp(4),dp(2));controls.setBackgroundColor(Color.argb(230,19,25,30));status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(12);controls.addView(status);LinearLayout row=new LinearLayout(this);controls.addView(row);button(row,"Стол",()->calibrate(1));button(row,"Биток",()->calibrate(3));button(row,"Угол",()->calibrate(4));button(row,"Цель",()->calibrate(5));button(row,"Авто",()->{if(!auto&&(cue==null||first==null||second==null)){message("Сначала отметьте стол и биток");return;}auto=!auto;refreshScan();message(auto?"Авто: поиск светлой линии":"Ручной режим");});button(row,"−",()->{radius=Math.max(4,radius-1);refreshScan();aim.invalidate();});button(row,"+",()->{radius=Math.min(60,radius+1);refreshScan();aim.invalidate();});button(row,"×",()->stopSelf());LinearLayout row2=new LinearLayout(this);controls.addView(row2);button(row2,"↶",()->rotate(-.01));button(row2,"↷",()->rotate(.01));button(row2,"Борта",()->{bounces=(bounces+1)%4;message("Отскоков: "+bounces);aim.invalidate();});button(row2,"Без цели",()->{target=null;aim.invalidate();});button(row2,"Отмена",()->finishCalibration());bar=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);bar.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;bar.y=dp(12);wm.addView(controls,bar);status.setOnTouchListener(new View.OnTouchListener(){float y;int sy;public boolean onTouch(View v,MotionEvent e){if(e.getAction()==0){y=e.getRawY();sy=bar.y;return true;}if(e.getAction()==2){bar.y=Math.max(0,sy+(int)(e.getRawY()-y));wm.updateViewLayout(controls,bar);return true;}return true;}});message("Перетащите заголовок; начните со «Стол»");}
 void button(LinearLayout row,String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(11);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);row.addView(b,new LinearLayout.LayoutParams(-2,dp(34)));b.setOnClickListener(v->action.run());}
 void message(String s){if(status!=null)status.setText(s);}
 void rotate(double d){if(Double.isFinite(angle)){auto=false;refreshScan();angle+=d;aim.invalidate();}}
 P pendingCorner;
 void calibrate(int s){
  if(s==4&&cue==null){message("Сначала отметьте центр битка");return;}
  auto=false;refreshScan();pendingCorner=null;stage=s;full.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;wm.updateViewLayout(aim,full);message(s==1?"Коснитесь верхнего левого края сукна":s==3?"Коснитесь центра белого шара":s==4?"Коснитесь точки на короткой линии прицела":"Коснитесь центра целевого шара");aim.invalidate();}
 void finishCalibration(){stage=0;full.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;wm.updateViewLayout(aim,full);message("Прицел активен · Авто или ручной угол");aim.invalidate();}
 void frame(ImageReader r) {
  try(Image im=r.acquireLatestImage()){
   Scan current=scan;
   if(im==null||current==null||SystemClock.elapsedRealtime()-last<180)return;
   last=SystemClock.elapsedRealtime();
   Image.Plane p=im.getPlanes()[0];
   int stride=p.getRowStride(),pixel=p.getPixelStride();
   java.nio.ByteBuffer buf=p.getBuffer();
   if(pixel<3||(long)(h-1)*stride+(long)(w-1)*pixel+2>=buf.limit())return;
   if(rgb==null||rgb.length!=w*h)rgb=new int[w*h];
   int sx0=Math.max(0,(int)Math.floor((Math.min(current.first.x,current.second.x)+current.x)*w/screenW));
   int sy0=Math.max(0,(int)Math.floor((Math.min(current.first.y,current.second.y)+current.y)*h/screenH));
   int sx1=Math.min(w,(int)Math.ceil((Math.max(current.first.x,current.second.x)+current.x)*w/screenW));
   int sy1=Math.min(h,(int)Math.ceil((Math.max(current.first.y,current.second.y)+current.y)*h/screenH));
   double sx=(double)w/screenW,sy=(double)h/screenH;
   double cx=(current.cue.x+current.x)*sx,cy=(current.cue.y+current.y)*sy;
   double scaledRadius=current.radius*sx;
   // Only copy pixels the detector can sample, not the entire captured frame.
   int reach=(int)Math.ceil(scaledRadius+Math.max(3,scaledRadius*.3)+
                    Math.max(35,Math.min(100,scaledRadius*6+30))+10);
   sx0=Math.max(sx0,(int)Math.floor(cx)-reach); sy0=Math.max(sy0,(int)Math.floor(cy)-reach);
   sx1=Math.min(sx1,(int)Math.ceil(cx)+reach); sy1=Math.min(sy1,(int)Math.ceil(cy)+reach);
   if(sx0>=sx1||sy0>=sy1)return;
   for(int y=sy0;y<sy1;y++)for(int x=sx0;x<sx1;x++){
    int q=y*stride+x*pixel;
    rgb[y*w+x]=((buf.get(q)&255)<<16)|((buf.get(q+1)&255)<<8)|(buf.get(q+2)&255);
   }
   double previous=Double.isFinite(current.previous)
       ?Math.atan2(Math.sin(current.previous)*sy,Math.cos(current.previous)*sx):Double.NaN;
   LineFinder.Result res=LineFinder.find(rgb,w,h,cx,cy,scaledRadius,previous,sx0,sy0,sx1,sy1);
   main.post(()->{
    if(!auto||aim==null||scan==null||scan.generation!=current.generation)return;
    if(res!=null){
     angle=Math.atan2(Math.sin(res.angle)/sy,Math.cos(res.angle)/sx);
     scan=new Scan(current.cue,current.first,current.second,current.x,current.y,
                   current.generation,current.radius,angle);
     message("Авто · линия найдена");
    }else{
     angle=Double.NaN;
     message("Авто: линия не найдена; отметьте биток / угол");
    }
    aim.invalidate();
   });
  }catch(Exception e){android.util.Log.w("PoolOverlay","frame",e);}
 }
 class AimView extends View {
  Paint pen=new Paint(3);
  AimView(){super(OverlayService.this);}
  protected void onSizeChanged(int x,int y,int ox,int oy){post(()->refreshScan());}
  public boolean onTouchEvent(MotionEvent e){
   if(stage==0)return false;
   if(e.getAction()!=MotionEvent.ACTION_UP)return true;
   P p=new P(e.getX(),e.getY());
   switch(stage){
    case 1:
     pendingCorner=p;stage=2;message("Коснитесь нижнего правого края сукна");invalidate();return true;
    case 2:
     if(pendingCorner==null||p.x-pendingCorner.x<=radius*2||p.y-pendingCorner.y<=radius*2){
      message("Выберите нижний правый край дальше от верхнего левого");return true;
     }
     first=pendingCorner;second=p;pendingCorner=null;cue=null;target=null;angle=Double.NaN;break;
    case 3:cue=p;target=null;angle=Double.NaN;break;
    case 4:
     if(cue!=null&&p.minus(cue).len()<2){message("Коснитесь точки дальше от центра битка");return true;}
     if(cue!=null)angle=Math.atan2(p.y-cue.y,p.x-cue.x);break;
    case 5:target=p;break;
   }
   finishCalibration();
   return true;
  }
 void line(Canvas c,P a,P b,int color){pen.setColor(color);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(1.7f));c.drawLine((float)a.x,(float)a.y,(float)b.x,(float)b.y,pen);}void ring(Canvas c,P p,double r,int color){pen.setColor(color);pen.setStrokeWidth(dp(1.5f));pen.setStyle(Paint.Style.STROKE);c.drawCircle((float)p.x,(float)p.y,(float)r,pen);}void drawPath(Canvas c,ArrayList<P> p,int color){for(int i=1;i<p.size();i++)line(c,p.get(i-1),p.get(i),color);}
 @Override protected void onDraw(Canvas c){super.onDraw(c);int cyan=0xff00e5ff,pink=0xffff73cf,green=0xff55ff88;if(pendingCorner!=null&&stage==2)ring(c,pendingCorner,6,cyan);if(first==null||second==null)return;double l=Math.min(first.x,second.x),r=Math.max(first.x,second.x),t=Math.min(first.y,second.y),b=Math.max(first.y,second.y);if(r-l<radius*2||b-t<radius*2)return;Geometry.R bounds=new Geometry.R(l+radius,t+radius,r-radius,b-radius);if(stage!=0){pen.setColor(cyan);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1);c.drawRect((float)l,(float)t,(float)r,(float)b,pen);}P a=cue;if(a==null)return;ring(c,a,radius,cyan);if(target!=null)ring(c,target,radius,pink);if(!Double.isFinite(angle))return;P d=new P(Math.cos(angle),Math.sin(angle));double max=Math.hypot(getWidth(),getHeight())*4;ArrayList<P> direct=path(a,d,bounds,bounces,max);PathHit event=target==null||!bounds.contains(target)?null:firstHit(direct,target,radius);
 if(event==null){drawPath(c,direct,cyan);return;}
 for(int i=1;i<event.segment;i++)line(c,direct.get(i-1),direct.get(i),cyan);
 Hit hit=event.hit;
 line(c,direct.get(event.segment-1),hit.center,cyan);
 ring(c,hit.center,radius,green);
 drawPath(c,path(target,hit.normal,bounds,bounces,max),pink);
 P incoming=event.incoming;
 P remaining=incoming.minus(hit.normal.times(incoming.dot(hit.normal)));
 if(remaining.len()>.03)drawPath(c,path(hit.center,remaining,bounds,bounces,max),green);
 }}

 @Override public void onDestroy(){auto=false;scan=null;if(wm!=null){if(aim!=null)try{wm.removeView(aim);}catch(Exception ignored){}if(controls!=null)try{wm.removeView(controls);}catch(Exception ignored){}}aim=null;if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(worker!=null)worker.quitSafely();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
