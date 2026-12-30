package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;

/**
 * Desktop-style Home (Mockup Z1): widgets on the wallpaper, like a Mac desktop. On the left a calendar (with the
 * Hijri date), an analog clock, the prayer widget (it takes the prayer chips, so the remote works as on the
 * Apple TV-style Home) and a photo from the gallery; on the right the football and weather cards.
 */
final class DesktopPanel extends LinearLayout {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xB3E6EBEE;
    private final float unit;private final Calendar calendar;private final Clock clock;private final Photo photo;
    private final TextView eyebrow,title,time,left;private String hijri="";
    private final Handler main=new Handler(Looper.getMainLooper());

    DesktopPanel(Context c,float unit,View chips,View team,View today){
        super(c);this.unit=unit;setOrientation(HORIZONTAL);setClipChildren(false);setClipToPadding(false);
        LinearLayout col=new LinearLayout(c);col.setOrientation(VERTICAL);col.setClipChildren(false);
        LinearLayout top=new LinearLayout(c);top.setClipChildren(false);
        calendar=new Calendar(c);top.addView(calendar,new LayoutParams(k(330),k(250)));
        clock=new Clock(c);LayoutParams cl=new LayoutParams(k(250),k(250));cl.leftMargin=k(20);top.addView(clock,cl);
        col.addView(top,new LayoutParams(-2,-2));
        LinearLayout prayer=new LinearLayout(c);prayer.setOrientation(VERTICAL);prayer.setClipChildren(false);prayer.setPadding(k(26),k(18),k(26),k(16));
        prayer.setBackground(new Glass(prayer,k(26),Math.max(1,k(1))));
        eyebrow=text(18,0xD9E6EBEE,"sans-serif-medium");eyebrow.setLetterSpacing(.14f);prayer.addView(eyebrow);
        title=text(68,WHITE,"sans-serif-light");title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);LayoutParams tp=new LayoutParams(-1,-2);tp.topMargin=k(2);prayer.addView(title,tp);
        LinearLayout meta=new LinearLayout(c);time=text(30,0xFFE8ECEE,"sans-serif-light");meta.addView(time);left=text(30,Accent.color,"sans-serif");LayoutParams ll=new LayoutParams(-2,-2);ll.leftMargin=k(12);meta.addView(left,ll);prayer.addView(meta);
        if(chips.getParent() instanceof android.view.ViewGroup g)g.removeView(chips);
        LayoutParams chp=new LayoutParams(-2,u(40));chp.topMargin=k(14);prayer.addView(chips,chp);
        LayoutParams pp=new LayoutParams(k(600),-2);pp.topMargin=k(18);col.addView(prayer,pp);
        photo=new Photo(c);LayoutParams php=new LayoutParams(k(600),k(190));php.topMargin=k(18);col.addView(photo,php);
        addView(col,new LayoutParams(-2,-2));
        addView(new View(c),new LayoutParams(0,1,1));
        LinearLayout right=new LinearLayout(c);right.setOrientation(VERTICAL);right.setClipChildren(false);
        if(team.getParent() instanceof android.view.ViewGroup g)g.removeView(team);
        if(today.getParent() instanceof android.view.ViewGroup g)g.removeView(today);
        right.addView(team,new LayoutParams(u(270),u(222)));
        LayoutParams wp=new LayoutParams(u(270),u(222));wp.topMargin=u(12);right.addView(today,wp);
        addView(right,new LayoutParams(-2,-2));
    }
    /** Widget geometry: two-thirds of the Home units, so six widgets fit on a 16:9 screen. */
    private int k(float v){return Math.round(v*unit*.667f);}
    private int u(float v){return Math.round(v*unit);}
    private TextView text(float size,int color,String face){TextView t=new TextView(getContext());t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,k(size));t.setTypeface(Fonts.of(face,Typeface.NORMAL));t.setIncludeFontPadding(false);t.setShadowLayer(k(4),0,k(1),0x59000000);return t;}

    /** Mirrors the prayer card of the Apple TV-style Home (next prayer, or Berbuka in Ramadan). */
    void update(CharSequence eyebrow,CharSequence title,CharSequence time,CharSequence left,int leftColor,String hijri){
        set(this.eyebrow,eyebrow);set(this.title,title);set(this.time,time);set(this.left,left);this.left.setTextColor(leftColor);
        if(hijri!=null&&!hijri.equals(this.hijri)){this.hijri=hijri;calendar.invalidate();}
    }
    private static void set(TextView t,CharSequence s){CharSequence v=s==null?"":s;if(!TextUtils.equals(t.getText(),v))t.setText(v);}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();main.post(tick);}
    @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();main.removeCallbacksAndMessages(null);}
    private final Runnable tick=new Runnable(){@Override public void run(){clock.invalidate();int d=LocalDate.now(PrayerTimes.ZONE).getDayOfMonth();if(d!=calendar.day)calendar.invalidate();photo.maybeNext();main.postDelayed(this,1000);}};

    /** This month, Monday first, today in red; the Hijri date under the month. */
    private final class Calendar extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);int day;
        Calendar(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=k(26);p.setColor(0xF5FAFAFC);c.drawRoundRect(0,0,w,h,r,r,p);
            LocalDate today=LocalDate.now(PrayerTimes.ZONE);day=today.getDayOfMonth();
            String[] months={"JANUARI","FEBRUARI","MAC","APRIL","MEI","JUN","JULAI","OGOS","SEPTEMBER","OKTOBER","NOVEMBER","DISEMBER"};
            float x0=k(30),y=k(50);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));p.setTextSize(k(24));p.setColor(0xFFE5484D);p.setTextAlign(Paint.Align.LEFT);c.drawText(months[today.getMonthValue()-1]+" "+today.getYear(),x0,y,p);
            p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));p.setTextSize(k(18));p.setColor(0xFF6B7280);c.drawText(hijri==null?"":hijri,x0,y+k(28),p);
            String[] wd={"I","S","R","K","J","S","A"};float cw=(w-x0*2)/7,gy=y+k(62);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(k(16));p.setColor(0xFF9CA3AF);
            for(int i=0;i<7;i++)c.drawText(wd[i],x0+cw*i+cw/2,gy,p);
            LocalDate first=today.withDayOfMonth(1);int lead=first.getDayOfWeek().getValue()-1,len=today.lengthOfMonth();float rh=(h-gy-k(14))/6;
            p.setTextSize(k(20));
            for(int d=1;d<=len;d++){int cell=lead+d-1;float cx=x0+cw*(cell%7)+cw/2,cy=gy+rh*(cell/7)+rh*.78f;
                if(d==day){p.setColor(0xFFE5484D);c.drawCircle(cx,cy-k(5),Math.min(cw,rh)*.46f,p);p.setColor(0xFFFFFFFF);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));}
                else{p.setColor(0xFF1F2937);p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));}
                c.drawText(String.valueOf(d),cx,cy,p);}
        }
    }
    /** Analog clock with a seconds hand (redrawn every second). */
    private final class Clock extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Clock(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=k(26);p.setStyle(Paint.Style.FILL);p.setColor(0xEBE8EAEF);c.drawRoundRect(0,0,w,h,r,r,p);
            float cx=w/2,cy=h/2,R=Math.min(w,h)*.42f;p.setColor(0xFFFFFFFF);c.drawCircle(cx,cy,R,p);
            p.setColor(0xFF111418);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(k(25));p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));
            for(int i=1;i<=12;i++){double a=Math.toRadians(i*30);c.drawText(String.valueOf(i),cx+(float)Math.sin(a)*R*.80f,cy-(float)Math.cos(a)*R*.80f+k(9),p);}
            LocalTime t=ZonedDateTime.now(PrayerTimes.ZONE).toLocalTime();
            float hour=(t.getHour()%12+t.getMinute()/60f)*30,min=(t.getMinute()+t.getSecond()/60f)*6,sec=t.getSecond()*6;
            p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
            hand(c,cx,cy,hour,R*.48f,k(6),0xFF111418);hand(c,cx,cy,min,R*.70f,k(4),0xFF111418);hand(c,cx,cy,sec,R*.78f,k(1.6f),0xFFF59E0B);
            p.setStyle(Paint.Style.FILL);p.setColor(0xFFF59E0B);c.drawCircle(cx,cy,k(5),p);
        }
        private void hand(Canvas c,float cx,float cy,float deg,float len,float width,int color){double a=Math.toRadians(deg);p.setStrokeWidth(width);p.setColor(color);c.drawLine(cx,cy,cx+(float)Math.sin(a)*len,cy-(float)Math.cos(a)*len,p);}
    }
    /** "Galeri": Shelby+'s own pictures, a new one every few minutes. */
    private final class Photo extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);private Bitmap bitmap;private int at=-1;private long since;
        private final String[] names={"Bukit","Gurun","Gunung & tasik","Hutan hujan","Sawah senja","Masjid senja","Pantai malam","Bandar malam"};
        Photo(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);next();}
        void maybeNext(){if(System.currentTimeMillis()-since>5*60_000L){next();invalidate();}}
        private void next(){
            since=System.currentTimeMillis();int n=HomeScene.ALL.length;at=at<0?(int)((since/60000)%n):(at+1)%n;
            if(HomeScene.ALL[at].equals(new LauncherPreferences(getContext()).wallpaperMode()))at=(at+1)%n; // not the wallpaper itself
            try(InputStream in=getContext().getAssets().open(Wallpapers.asset(HomeScene.ALL[at]))){BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=4;bitmap=BitmapFactory.decodeStream(in,null,o);}catch(Exception e){bitmap=null;}
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=k(26);Path clip=new Path();clip.addRoundRect(new RectF(0,0,w,h),r,r,Path.Direction.CW);c.save();c.clipPath(clip);
            if(bitmap!=null){float s=Math.max(w/bitmap.getWidth(),h/bitmap.getHeight());float dw=bitmap.getWidth()*s,dh=bitmap.getHeight()*s;c.drawBitmap(bitmap,null,new RectF((w-dw)/2,(h-dh)/2,(w+dw)/2,(h+dh)/2),p);}
            else{p.setColor(0xFF1F2937);c.drawRect(0,0,w,h,p);}
            p.setShader(new LinearGradient(0,h*.55f,0,h,0x00000000,0x99000000,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);c.restore();
            p.setColor(WHITE);p.setTextSize(k(22));p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextAlign(Paint.Align.LEFT);c.drawText("Galeri  ·  "+(at>=0?names[at]:""),k(28),h-k(24),p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,k(1)));p.setColor(0x33FFFFFF);c.drawRoundRect(.5f,.5f,w-.5f,h-.5f,r,r,p);p.setStyle(Paint.Style.FILL);
        }
    }
}
