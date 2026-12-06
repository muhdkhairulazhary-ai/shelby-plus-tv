package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

/**
 * Live weather over the wallpaper: fine slanted rain when it rains (with a faint flash now and then in a storm),
 * slowly twinkling stars on a clear night, nothing otherwise. Frame by frame from the real clock; it only runs
 * while visible and started, so apps and the TV stay smooth.
 */
final class WeatherFx extends View {
    enum Mode { NONE, RAIN, STORM, STARS }
    /** From an Open-Meteo weather code and day/night. Pure, tested. */
    static Mode mode(int code,boolean day){
        String kind=WeatherInfo.icon(code);
        if(kind.equals("storm"))return Mode.STORM;
        if(kind.equals("rain"))return Mode.RAIN;
        if(!day&&(kind.equals("sun")||kind.equals("partly")))return Mode.STARS;
        return Mode.NONE;
    }

    private final float unit;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final Random random=new Random(7);
    private Mode mode=Mode.NONE;private boolean running;private long last,nextFlash;private float flash;
    private float[] x,y,len,speed,phase;private int count;

    WeatherFx(Context c,float unit){super(c);this.unit=unit;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setFocusable(false);setClickable(false);}

    void set(Mode next){if(next==null)next=Mode.NONE;if(next==mode)return;mode=next;count=0;flash=0;invalidate();if(running)loop();}
    Mode mode(){return mode;}
    void start(){if(running)return;running=true;last=SystemClock.uptimeMillis();loop();}
    void stop(){running=false;}
    private void loop(){if(running&&mode!=Mode.NONE)postOnAnimation(this::frame);}
    private void frame(){if(!running||mode==Mode.NONE||!isAttachedToWindow())return;invalidate();postOnAnimation(this::frame);}

    private void seed(int w,int h){
        count=mode==Mode.STARS?70:mode==Mode.STORM?190:140;
        x=new float[count];y=new float[count];len=new float[count];speed=new float[count];phase=new float[count];
        for(int i=0;i<count;i++){
            x[i]=random.nextFloat()*w*1.2f-w*.1f;
            if(mode==Mode.STARS){y[i]=random.nextFloat()*h*.45f;len[i]=(.8f+random.nextFloat()*1.4f)*unit;speed[i]=.6f+random.nextFloat()*1.6f;phase[i]=random.nextFloat()*6.28f;}
            else{y[i]=random.nextFloat()*h;len[i]=(14+random.nextFloat()*22)*unit;speed[i]=(520+random.nextFloat()*420)*unit*(mode==Mode.STORM?1.25f:1f);phase[i]=.25f+random.nextFloat()*.4f;}
        }
        nextFlash=SystemClock.uptimeMillis()+6000+random.nextInt(10000);
    }
    @Override protected void onDraw(Canvas canvas){
        if(mode==Mode.NONE)return;int w=getWidth(),h=getHeight();if(w==0||h==0)return;
        if(count==0)seed(w,h);
        long now=SystemClock.uptimeMillis();float dt=Math.min(.05f,Math.max(0,(now-last)/1000f));last=now;
        if(mode==Mode.STARS){
            paint.setStyle(Paint.Style.FILL);float t=now/1000f;
            for(int i=0;i<count;i++){float a=.35f+.65f*(.5f+.5f*(float)Math.sin(t*speed[i]+phase[i]));paint.setColor(0xFFFFFFFF);paint.setAlpha(Math.round(200*a));canvas.drawCircle(x[i],y[i],len[i],paint);}
            return;
        }
        // Rain: thin lines falling at a slant (wind from the left).
        float slant=.22f;paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(Math.max(1,1.3f*unit));
        for(int i=0;i<count;i++){
            y[i]+=speed[i]*dt;x[i]+=speed[i]*dt*slant;
            if(y[i]-len[i]>h){y[i]=-random.nextFloat()*h*.2f;x[i]=random.nextFloat()*w*1.2f-w*.25f;}
            paint.setColor(0xFFDCE8F2);paint.setAlpha(Math.round(255*phase[i]));
            canvas.drawLine(x[i],y[i],x[i]-len[i]*slant,y[i]-len[i],paint);
        }
        if(mode==Mode.STORM){
            if(now>=nextFlash){flash=.22f;nextFlash=now+7000+random.nextInt(14000);}
            if(flash>0){paint.setStyle(Paint.Style.FILL);paint.setColor(0xFFFFFFFF);paint.setAlpha(Math.round(255*flash));canvas.drawRect(0,0,w,h,paint);flash=Math.max(0,flash-dt*.9f);}
        }
    }
    @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();running=false;}
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);count=0;}
}
