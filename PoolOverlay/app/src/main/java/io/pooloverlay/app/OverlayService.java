package io.pooloverlay.app;
import android.app.*;import android.content.*;import android.content.res.Configuration;import android.graphics.*;import android.hardware.display.*;import android.media.*;import android.media.projection.*;import android.os.*;import android.util.DisplayMetrics;import android.view.*;import android.widget.*;
import java.util.ArrayList;
import android.content.pm.ServiceInfo;
import android.provider.Settings;
import static io.pooloverlay.app.Geometry.*;
import io.pooloverlay.physics.ReplayPlanner;
import io.pooloverlay.physics.ShotEngine;
public class OverlayService extends Service {
 WindowManager wm; WindowManager.LayoutParams full,bar; AimView aim; LinearLayout controls; TextView status; MediaProjection projection; MediaProjection.Callback projectionCallback; VirtualDisplay display; ImageReader reader; HandlerThread worker; Handler main=new Handler(Looper.getMainLooper());
 volatile P cue; P target,first,second; volatile double angle=Double.NaN,radius=13; volatile boolean auto=false; int stage=0,bounces=2; int screenW,screenH,w,h; long last; int[] rgb; int captureOrientation;
 volatile Scan scan; int generation;
 AutoSetup.Result previousAuto;
 int previousGeneration=-1;
 long lastSeenAuto;
 double guideLength;
 final ReplayPlanner planner=new ReplayPlanner();
 volatile boolean planMode;
 volatile int planEpoch;
 int workerPlanEpoch=-1;
 ReplayPlanner.Plans displayedPlans;
 static final long PLAN_MAX_AGE_MS=550;
 long observedAt;
 final Runnable hideExpiredPlan=()->{
  if(planMode&&displayedPlans!=null&&SystemClock.elapsedRealtime()-observedAt>=PLAN_MAX_AGE_MS){
   displayedPlans=null;
   message("Прогноз скрыт · нет свежего кадра");
   if(aim!=null)aim.invalidate();
  }
 };
 static final class Scan {
  final int x,y,generation;
  Scan(int x,int y,int generation){this.x=x;this.y=y;this.generation=generation;}
 }
 void refreshScan() {
  generation++;
  displayedPlans=null;
  main.removeCallbacks(hideExpiredPlan);
  if(aim!=null)aim.invalidate();
  if(!auto||aim==null){scan=null;return;}
  int[] xy=new int[2];aim.getLocationOnScreen(xy);
  scan=new Scan(xy[0],xy[1],generation);
 }
 void toggleAuto() {
  if(projection==null){message("Запустите режим с захватом для автонастройки");return;}
  if(stage!=0)finishCalibration();
  auto=!auto;planMode=false;planEpoch++;displayedPlans=null;
  if(auto){
   first=null;second=null;cue=null;target=null;angle=Double.NaN;
   bounces=0;
  }
  refreshScan();
  message(auto?"Авто: ищу сукно, биток и белую линию…":"Авто выключено · можно выставить угол вручную");
  aim.invalidate();
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent intent,int flags,int id) {
  if(intent==null){stopSelf();return START_NOT_STICKY;}
  if(controls!=null){launchStatus("Панель уже запущена. Чтобы сменить режим, сначала остановите её.");return START_NOT_STICKY;}
  if(!Settings.canDrawOverlays(this)){launchStatus("Android не разрешил показ поверх окон.");stopSelf();return START_NOT_STICKY;}
  Intent token=intent.getParcelableExtra("data");
  boolean capture=token!=null;
  String step="запуск сервиса";
  try {
   NotificationManager n=getSystemService(NotificationManager.class);
   n.createNotificationChannel(new NotificationChannel("pool","Pool Overlay",NotificationManager.IMPORTANCE_LOW));
   Notification notice=new Notification.Builder(this,"pool").setSmallIcon(android.R.drawable.ic_menu_compass)
      .setContentTitle(capture?"Pool Overlay · захват экрана":"Pool Overlay · ручной режим").setOngoing(true).build();
   if(Build.VERSION.SDK_INT>=34)startForeground(1,notice,capture?
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION:ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
   else if(Build.VERSION.SDK_INT>=29&&capture) startForeground(1,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
   else if(Build.VERSION.SDK_INT>=29) startForeground(1,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE);
   else startForeground(1,notice);
   captureOrientation=getResources().getConfiguration().orientation;
   wm=getSystemService(WindowManager.class);
   if(wm==null)throw new IllegalStateException("WindowManager");
   if(capture) {
    step="захват экрана";
    projection=getSystemService(MediaProjectionManager.class).getMediaProjection(intent.getIntExtra("code",Activity.RESULT_OK),token);
    if(projection==null)throw new IllegalStateException("MediaProjection");
    projectionCallback=new MediaProjection.Callback(){public void onStop(){
      launchStatus("Android остановил захват экрана.");stopSelf();
    }};
    projection.registerCallback(projectionCallback,main);
    DisplayMetrics dm=new DisplayMetrics();
    wm.getDefaultDisplay().getRealMetrics(dm);
    screenW=dm.widthPixels;screenH=dm.heightPixels;w=960;h=Math.round((float)screenH*w/screenW);
    worker=new HandlerThread("pool-frames");worker.start();
    reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
    reader.setOnImageAvailableListener(r->frame(r),new Handler(worker.getLooper()));
    display=projection.createVirtualDisplay("PoolOverlay",w,h,Math.max(1,Math.round((float)dm.densityDpi*w/screenW)),
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,null);
    if(display==null)throw new IllegalStateException("VirtualDisplay");
   }
   step="плавающее окно";
   show();
   launchStatus(capture?"Панель запущена, захват включён.":"Панель запущена без захвата. Ярлык панели должен быть над этим экраном.");
  } catch(RuntimeException e) {
   android.util.Log.e("PoolOverlay","start "+step,e);
   String problem="Не удалось открыть панель: "+step+" ("+e.getClass().getSimpleName()+").";
   launchStatus(problem);
   Toast.makeText(this,problem,Toast.LENGTH_LONG).show();
   stopSelf();
  }
  return START_NOT_STICKY;
 }
 void launchStatus(String message){getSharedPreferences("launch",MODE_PRIVATE).edit().putString("status",message).apply();}
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 @Override public void onConfigurationChanged(Configuration configuration) {
  super.onConfigurationChanged(configuration);
  if(captureOrientation!=0&&configuration.orientation!=captureOrientation){
   Toast.makeText(this,"Ориентация изменилась: запустите оверлей и разметьте стол заново",Toast.LENGTH_SHORT).show();
   stopSelf();
  }
 }
 void show(){aim=new AimView();full=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT);full.gravity=Gravity.TOP|Gravity.LEFT;full.alpha=.75f;if(Build.VERSION.SDK_INT>=28)full.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;wm.addView(aim,full);controls=new LinearLayout(this);controls.setOrientation(1);controls.setPadding(dp(4),dp(2),dp(4),dp(2));controls.setBackgroundColor(Color.argb(230,19,25,30));status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(12);controls.addView(status);LinearLayout row=new LinearLayout(this);controls.addView(row);button(row,"Стол",()->calibrate(1));button(row,"Биток",()->calibrate(3));button(row,"Угол",()->calibrate(4));button(row,"Цель",()->calibrate(5));button(row,"Автонастройка",this::toggleAuto);button(row,"−",()->{radius=Math.max(4,radius-1);refreshScan();aim.invalidate();});button(row,"+",()->{radius=Math.min(60,radius+1);refreshScan();aim.invalidate();});button(row,"×",()->{launchStatus("Панель остановлена.");stopSelf();});LinearLayout row2=new LinearLayout(this);controls.addView(row2);button(row2,"↶",()->rotate(-.01));button(row2,"↷",()->rotate(.01));button(row2,"Борта",()->{bounces=(bounces+1)%4;message("Отскоков: "+bounces);aim.invalidate();});button(row2,"Прогноз",()->{
   if(!auto){message("Сначала включите «Автонастройка»");return;}
   planMode=!planMode;planEpoch++;displayedPlans=null;
   message(planMode?"Проверяю расклад для расчёта":"Прогноз выключен");
   aim.invalidate();
  });button(row2,"Без цели",()->{target=null;aim.invalidate();});button(row2,"Отмена",()->finishCalibration());bar=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);bar.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;bar.y=dp(12);wm.addView(controls,bar);status.setOnTouchListener(new View.OnTouchListener(){float y;int sy;public boolean onTouch(View v,MotionEvent e){if(e.getAction()==0){y=e.getRawY();sy=bar.y;return true;}if(e.getAction()==2){bar.y=Math.max(0,sy+(int)(e.getRawY()-y));wm.updateViewLayout(controls,bar);return true;}return true;}});message(projection!=null?"В тренировке нажмите «Автонастройка»":"Ручной режим · начните со «Стол»");}
 void button(LinearLayout row,String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(11);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);row.addView(b,new LinearLayout.LayoutParams(-2,dp(34)));b.setOnClickListener(v->action.run());}
 void message(String s){if(status!=null)status.setText(s);}
 void rotate(double d){if(Double.isFinite(angle)){auto=false;refreshScan();angle+=d;aim.invalidate();}}
 P pendingCorner;
 void calibrate(int s){
  if(s==4&&cue==null){message("Сначала отметьте центр битка");return;}
  auto=false;planMode=false;planEpoch++;displayedPlans=null;refreshScan();pendingCorner=null;stage=s;full.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;wm.updateViewLayout(aim,full);message(s==1?"Коснитесь верхнего левого края сукна":s==3?"Коснитесь центра белого шара":s==4?"Коснитесь точки на короткой линии прицела":"Коснитесь центра целевого шара");aim.invalidate();}
 void finishCalibration(){stage=0;full.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;wm.updateViewLayout(aim,full);message(first==null?"Сначала отметьте стол":cue==null?"Отметьте центр битка":Double.isNaN(angle)?"Укажите направление или нажмите «Автонастройка»":"Ручной прицел: угол задан");aim.invalidate();}
 void frame(ImageReader r) {
  try(Image im=r.acquireLatestImage()){
   Scan current=scan;
   long now=SystemClock.elapsedRealtime();
   if(im==null||current==null||now-last<145)return;
   last=now;
   Image.Plane p=im.getPlanes()[0];
   int stride=p.getRowStride(),pixel=p.getPixelStride();
   java.nio.ByteBuffer buf=p.getBuffer();
   if(pixel<3||(long)(h-1)*stride+(long)(w-1)*pixel+2>=buf.limit())return;
   if(rgb==null||rgb.length!=w*h)rgb=new int[w*h];
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int q=y*stride+x*pixel;
    rgb[y*w+x]=((buf.get(q)&255)<<16)|((buf.get(q+1)&255)<<8)|(buf.get(q+2)&255);
   }
   double sx=(double)w/screenW,sy=(double)h/screenH;
   if(previousGeneration!=current.generation){previousAuto=null;lastSeenAuto=0;previousGeneration=current.generation;}
   AutoSetup.Result res=AutoSetup.find(rgb,w,h,previousAuto);
   if(res!=null){previousAuto=res;lastSeenAuto=now;}
   boolean shortGap=res==null&&previousAuto!=null&&now-lastSeenAuto<290;
   if(res==null&&!shortGap){previousAuto=null;}

   final boolean planning=planMode;
   final int epoch=planEpoch;
   if(workerPlanEpoch!=epoch){planner.reset();workerPlanEpoch=epoch;}
   final ReplayPlanner.Plans plans=planning&&res!=null?planner.update(rgb,w,h,res.left,res.top,res.right,res.bottom,AutoSetup.tableBallRadius(res),res.x,res.y,res.angle,res.markerX,res.markerY):null;
   if(res==null)planner.reset();
   main.post(()->{
    if(!auto||aim==null||scan==null||scan.generation!=current.generation)return;
    if(epoch==planEpoch){
     main.removeCallbacks(hideExpiredPlan);
     observedAt=now;
     long age=SystemClock.elapsedRealtime()-observedAt;
     displayedPlans=age<PLAN_MAX_AGE_MS?plans:null;
     if(displayedPlans!=null)main.postDelayed(hideExpiredPlan,PLAN_MAX_AGE_MS-age);
     if(planning){
      if(res!=null){
       first=new P(res.left/sx-current.x,res.top/sy-current.y);
       second=new P(res.right/sx-current.x,res.bottom/sy-current.y);
      }
      message(displayedPlans==null?"Прогноз скрыт · расклад не подтверждён":
          "Оценка · "+plans.count+" шаров · "+(Double.isFinite(plans.bar)?("шкала "+Math.round(plans.bar*100)+"%"):"3 силы")+" · "+(plans.spin==null?"винт не прочитан":"винт учтён")+
          (plans.limited?" · дальнейший путь неоднозначен":""));
      aim.invalidate();
      return;
     }
    }
    if(res!=null){
     first=new P(res.left/sx-current.x,res.top/sy-current.y);
     second=new P(res.right/sx-current.x,res.bottom/sy-current.y);
     cue=new P(res.x/sx-current.x,res.y/sy-current.y);
     radius=res.radius/sx;
     angle=Math.atan2(Math.sin(res.angle)/sy,Math.cos(res.angle)/sx);
     guideLength=res.guideEnd/sx;
     target=Double.isFinite(res.tx)?new P(res.tx/sx-current.x,res.ty/sy-current.y):null;
     if(target!=null){
      P d=new P(Math.cos(angle),Math.sin(angle));
      Hit contact=hit(cue,d,target,radius);
      if(contact==null){target=null;message("Авто · направление найдено");}
      else {double dot=Math.max(-1,Math.min(1,d.dot(contact.normal)));
       message("Авто · срез ≈ "+Math.round(Math.toDegrees(Math.acos(dot)))+"°");}
     }else message("Авто · направление найдено, цель не подтверждена");
    }else if(!shortGap){
     cue=null;target=null;angle=Double.NaN;guideLength=0;
     message("Авто: ищу белую линию на синем сукне");
    }
    aim.invalidate();
   });
  }catch(Exception e){
   planner.reset();
   android.util.Log.w("PoolOverlay","frame",e);
   Scan failed=scan;
   int epoch=planEpoch;
   main.post(()->{
    if(!planMode||planEpoch!=epoch||failed!=scan)return;
    main.removeCallbacks(hideExpiredPlan);
    displayedPlans=null;
    message("Прогноз скрыт · ошибка чтения кадра");
    if(aim!=null)aim.invalidate();
   });
  }
 }
 class AimView extends View {
  Paint pen=new Paint(3);
  final Path forecastPath=new Path();
  final PathEffect forecastDash=new DashPathEffect(new float[]{dp(7),dp(4)},0);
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
 @Override protected void onDraw(Canvas c){super.onDraw(c);
 if(planMode){
  if(displayedPlans==null||first==null)return;
  final int[] colors={0xA0FFFF55,0xCC49FF8C,0xA0EF74FE};
  double invX=(double)screenW/w,invY=(double)screenH/h;
  pen.setStyle(Paint.Style.STROKE);
  pen.setStrokeWidth(dp(1.7f));
  pen.setPathEffect(forecastDash);
  for(int j=0;j<displayedPlans.scenarios.length;j++){
    pen.setColor(colors[j]);
    for(java.util.List<ShotEngine.Point> path:displayedPlans.scenarios[j].paths){
      if(path.size()<2)continue;
      forecastPath.rewind();
      ShotEngine.Point u=path.get(0);
      forecastPath.moveTo((float)(first.x+u.x*invX),(float)(first.y+u.y*invY));
      for(int k=1;k<path.size();k++){
       ShotEngine.Point v=path.get(k);
       if(v.t>displayedPlans.visibleUntil[j])break;
       forecastPath.lineTo((float)(first.x+v.x*invX),(float)(first.y+v.y*invY));
      }
      c.drawPath(forecastPath,pen);
    }
  }
  pen.setPathEffect(null);
  return;
 }int cyan=0xff00e5ff,pink=0xffff73cf,green=0xff55ff88;if(pendingCorner!=null&&stage==2)ring(c,pendingCorner,6,cyan);if(first==null||second==null)return;double l=Math.min(first.x,second.x),r=Math.max(first.x,second.x),t=Math.min(first.y,second.y),b=Math.max(first.y,second.y);if(r-l<radius*2||b-t<radius*2)return;Geometry.R bounds=new Geometry.R(l+radius,t+radius,r-radius,b-radius);if(stage!=0){pen.setColor(cyan);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1);c.drawRect((float)l,(float)t,(float)r,(float)b,pen);}P a=cue;if(a==null)return;ring(c,a,radius,cyan);if(target!=null)ring(c,target,radius,pink);if(!Double.isFinite(angle))return;P d=new P(Math.cos(angle),Math.sin(angle));double max=Math.hypot(getWidth(),getHeight())*4;ArrayList<P> direct=path(a,d,bounds,bounces,max);PathHit event=target==null||!bounds.contains(target)?null:firstHit(direct,target,radius);
 if(event==null){
  if(auto&&direct.size()>1){
   P start=a.plus(d.times(Math.min(Math.max(0,guideLength),direct.get(1).minus(a).len())));
   line(c,start,direct.get(1),cyan);
   for(int i=2;i<direct.size();i++)line(c,direct.get(i-1),direct.get(i),cyan);
  }else drawPath(c,direct,cyan);
  return;
 }
 for(int i=1;i<event.segment;i++)line(c,direct.get(i-1),direct.get(i),cyan);
 Hit hit=event.hit;
 if(!auto||event.segment>1)line(c,direct.get(event.segment-1),hit.center,cyan);
 else {
  double toContact=hit.center.minus(a).len();
  P start=a.plus(d.times(Math.min(Math.max(0,guideLength),toContact)));
  line(c,start,hit.center,cyan);
 }
 ring(c,hit.center,radius,green);
 drawPath(c,path(target,hit.normal,bounds,bounces,max),pink);
 P incoming=event.incoming;
 P remaining=incoming.minus(hit.normal.times(incoming.dot(hit.normal)));
 if(remaining.len()>.03)drawPath(c,path(hit.center,remaining,bounds,bounces,max),green);
 }}

 @Override public void onDestroy(){main.removeCallbacks(hideExpiredPlan);auto=false;scan=null;if(wm!=null){if(aim!=null)try{wm.removeView(aim);}catch(Exception ignored){}if(controls!=null)try{wm.removeView(controls);}catch(Exception ignored){}}aim=null;if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null){if(projectionCallback!=null)projection.unregisterCallback(projectionCallback);projection.stop();}if(worker!=null)worker.quitSafely();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
