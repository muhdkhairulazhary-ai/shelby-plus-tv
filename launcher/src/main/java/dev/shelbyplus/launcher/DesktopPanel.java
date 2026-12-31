package dev.shelbyplus.launcher;

import android.content.Context;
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
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;

/**
 * Desktop-style Home (Mockup Z4): a single column of widgets on the left of the wallpaper, like a Mac desktop, with
 * the right side left free. Calendar and analog clock side by side, the weather widget, then the prayer widget (the
 * prayer chips sit invisibly over it, so the remote works as on the Apple TV-style Home) beside a compact football
 * widget. (The gallery widget was dropped in 0.35.2; the prayer widget took the weather's big spot.) Sizes are given in 1920x1080 pixels (see {@link #px}).
 */
final class DesktopPanel extends LinearLayout {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xB3E6EBEE;
    private MiniClock mini;private final float unit;private final Calendar calendar;private final Clock clock;private final WeatherCard weather;
    private final TextView eyebrow,title,time,left;private final Times times;private String hijri="";
    private final Handler main=new Handler(Looper.getMainLooper());

    DesktopPanel(Context c,float unit,View chips,View team){
        super(c);this.unit=unit;setOrientation(HORIZONTAL);setClipChildren(false);setClipToPadding(false);
        LinearLayout col=new LinearLayout(c);col.setOrientation(VERTICAL);col.setClipChildren(false);col.setMinimumHeight(px(806)); // keeps the dock at the bottom of the screen
        calendar=new Calendar(c);clock=new Clock(c);widgets.put("kalendar",calendar);widgets.put("jam",clock);
        android.widget.FrameLayout prayerBox=new android.widget.FrameLayout(c);prayerBox.setClipChildren(false);
        LinearLayout prayer=new LinearLayout(c);prayer.setOrientation(VERTICAL);prayer.setPadding(px(36),px(30),px(36),px(22));
        Glass bg=new Glass(prayer,px(34),Math.max(1,px(1)));prayer.setBackground(bg);
        eyebrow=text(20,0xD9E6EBEE,"sans-serif-medium");eyebrow.setLetterSpacing(.1f);eyebrow.setMaxLines(1);eyebrow.setEllipsize(TextUtils.TruncateAt.END);prayer.addView(eyebrow);
        title=text(96,WHITE,"sans-serif-light");title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);LayoutParams tp=new LayoutParams(-1,-2);tp.topMargin=px(14);tp.rightMargin=px(150);prayer.addView(title,tp);
        LinearLayout meta=new LinearLayout(c);time=text(30,0xFFE8ECEE,"sans-serif");time.setMaxLines(1);time.setEllipsize(TextUtils.TruncateAt.END);meta.addView(time);left=text(30,Accent.color,"sans-serif");left.setMaxLines(1);LayoutParams ll=new LayoutParams(-2,-2);ll.leftMargin=px(12);meta.addView(left,ll);
        LayoutParams mp=new LayoutParams(-1,-2);mp.topMargin=px(14);prayer.addView(meta,mp);
        prayer.addView(new View(c),new LayoutParams(1,0,1));times=new Times(c);prayer.addView(times,new LayoutParams(-1,px(66)));
        prayerBox.addView(prayer,new android.widget.FrameLayout.LayoutParams(-1,-1));
        // Z7: a small analog clock in the corner of the prayer widget (the big clock widget is optional now).
        mini=new MiniClock(c);mini.setOutlineProvider(null);mini.setElevation(px(40)); // above the glass, which lifts its host
        android.widget.FrameLayout.LayoutParams mcp=new android.widget.FrameLayout.LayoutParams(px(140),px(140),Gravity.TOP|Gravity.END);mcp.topMargin=px(30);mcp.rightMargin=px(30);prayerBox.addView(mini,mcp);
        // The chips keep their focus, keys and click (all prayer times); here they are invisible and the widget shows the focus.
        if(chips.getParent() instanceof android.view.ViewGroup g)g.removeView(chips);
        chips.setAlpha(0f);prayerBox.addView(chips,new android.widget.FrameLayout.LayoutParams(-1,-1));
        View.OnFocusChangeListener old=chips.getOnFocusChangeListener();
        chips.setOnFocusChangeListener((v,f)->{if(old!=null)old.onFocusChange(v,f);bg.focused(f);float to=f?1.03f:1f;prayerBox.animate().scaleX(to).scaleY(to).setDuration(150).start();});
        widgets.put("solat",prayerBox);
        weather=new WeatherCard(c);weather.setBackground(new Glass(weather,px(30),Math.max(1,px(1))));widgets.put("cuaca",weather);
        if(team.getParent() instanceof android.view.ViewGroup g)g.removeView(team);
        widgets.put("bola",team);
        this.col=col;arrange(order);
        addView(col,new LayoutParams(-2,-2));
        addView(new View(c),new LayoutParams(0,1,1));
    }
    private LinearLayout col;private final java.util.Map<String,View> widgets=new java.util.HashMap<>();
    private java.util.List<DesktopWidgets.Item> order=DesktopWidgets.parse(DesktopWidgets.DEFAULT);
    /** The "Sedang main" widget (it shows itself only while something plays). */
    void addPlayer(View player){widgets.put("main",player);arrange(order);}
    /** Lays the column out in the user's order (Mockup Z5-4): small widgets two to a row, wide ones alone. */
    void arrange(java.util.List<DesktopWidgets.Item> items){
        order=items;if(col==null)return;
        for(View v:widgets.values())if(v.getParent() instanceof android.view.ViewGroup g)g.removeView(v);
        col.removeAllViews();boolean first=true;
        for(java.util.List<String> keys:DesktopWidgets.rows(items)){
            java.util.List<View> views=new java.util.ArrayList<>();for(String k:keys){View v=widgets.get(k);if(v!=null)views.add(v);}
            if(views.isEmpty())continue;
            LayoutParams rl=new LayoutParams(-2,-2);if(!first)rl.topMargin=px(24);
            if(views.size()==1&&!DesktopWidgets.small(keys.get(0))){View v=views.get(0);LayoutParams lp=new LayoutParams(px(600),v instanceof android.widget.FrameLayout?px(340):-2);if(!first)lp.topMargin=px(24);col.addView(v,lp);}
            else{LinearLayout row=new LinearLayout(getContext());row.setClipChildren(false);
                for(int i=0;i<views.size();i++){View v=views.get(i);LayoutParams lp=new LayoutParams(px(288),height(v));if(i>0)lp.leftMargin=px(24);row.addView(v,lp);}
                col.addView(row,rl);}
            first=false;
        }
    }
    private int height(View v){return v==calendar||v==clock?px(288):px(210);}
    /** Mockup Z4 pixels (1920x1080) to screen pixels. */
    private int px(float v){return Math.round(v*unit/1.5f);}
    private int k(float v){return Math.round(v*unit*.52f);}
    private TextView text(float size,int color,String face){TextView t=new TextView(getContext());t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));t.setTypeface(Fonts.of(face,Typeface.NORMAL));t.setIncludeFontPadding(false);t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}

    /** Weather widget: place, temperature, condition, high/low and the coming days. */
    void weather(String place,Weather.Now now,java.util.List<int[]> days,long at){weather.set(place,now!=null&&now.fresh(at)?now:null,days);}

    /** Mirrors the prayer card of the Apple TV-style Home (next prayer, or Berbuka in Ramadan). */
    void update(CharSequence eyebrow,CharSequence title,CharSequence time,CharSequence left,int leftColor,String hijri,java.util.List<Prayers.Time> list,long next,boolean h24){
        times.set(list,next,h24);
        set(this.eyebrow,eyebrow);set(this.title,title);set(this.time,time);set(this.left,left);this.left.setTextColor(leftColor);
        if(hijri!=null&&!hijri.equals(this.hijri)){this.hijri=hijri;calendar.invalidate();}
    }
    private static void set(TextView t,CharSequence s){CharSequence v=s==null?"":s;if(!TextUtils.equals(t.getText(),v))t.setText(v);}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();main.post(tick);}
    @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();main.removeCallbacksAndMessages(null);}
    private final Runnable tick=new Runnable(){@Override public void run(){clock.invalidate();if(mini!=null)mini.invalidate();int d=LocalDate.now(PrayerTimes.ZONE).getDayOfMonth();if(d!=calendar.day)calendar.invalidate();main.postDelayed(this,1000);}};

    /** This month, Monday first, today in red; the Hijri date under the month. */
    private final class Calendar extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);int day;
        Calendar(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=k(26);p.setColor(0xF5FAFAFC);c.drawRoundRect(0,0,w,h,r,r,p);
            LocalDate today=LocalDate.now(PrayerTimes.ZONE);day=today.getDayOfMonth();
            String[] months={"JANUARI","FEBRUARI","MAC","APRIL","MEI","JUN","JULAI","OGOS","SEPTEMBER","OKTOBER","NOVEMBER","DISEMBER"};
            float x0=k(28),y=k(42);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));p.setTextSize(k(24));p.setColor(0xFFE5484D);p.setTextAlign(Paint.Align.LEFT);c.drawText(months[today.getMonthValue()-1]+" "+today.getYear(),x0,y,p);
            p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));p.setTextSize(k(18));p.setColor(0xFF6B7280);c.drawText(hijri==null?"":hijri,x0,y+k(24),p);
            String[] wd={"I","S","R","K","J","S","A"};float cw=(w-x0*2)/7,gy=y+k(56);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(k(16));p.setColor(0xFF9CA3AF);
            for(int i=0;i<7;i++)c.drawText(wd[i],x0+cw*i+cw/2,gy,p);
            LocalDate first=today.withDayOfMonth(1);int lead=first.getDayOfWeek().getValue()-1,len=today.lengthOfMonth();float rh=(h-gy-k(6))/6;
            p.setTextSize(k(19));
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
    /** macOS-style weather widget, drawn: blue sky gradient, place and temperature, then five coming days. */
    private final class WeatherCard extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private String place="";private Weather.Now now;private java.util.List<int[]> days=new java.util.ArrayList<>();
        WeatherCard(Context c){super(c);}
        void set(String place,Weather.Now now,java.util.List<int[]> days){
            String pl=place==null?"":place;boolean same=pl.equals(this.place)&&java.util.Objects.equals(now,this.now)&&days.size()==this.days.size();
            if(same)for(int i=0;i<days.size();i++)if(!java.util.Arrays.equals(days.get(i),this.days.get(i)))same=false;
            if(same)return;this.place=pl;this.now=now;this.days=days;
            setContentDescription(now==null?"Cuaca: menunggu data":"Cuaca "+pl+", "+now.temp()+" darjah, "+WeatherInfo.describe(now.code()));invalidate();}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=px(26);boolean day=now==null||now.day();
            if(w<px(400)){small(c,w,h);return;} // Z7: the half-width card on the dark glass background
            p.setShader(new LinearGradient(0,0,0,h,day?0xF2468BE0:0xF21E2A4A,day?0xF2245BB0:0xF20E1426,Shader.TileMode.CLAMP));c.drawRoundRect(0,0,w,h,r,r,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,px(1)));p.setColor(0x33FFFFFF);c.drawRoundRect(.5f,.5f,w-.5f,h-.5f,r,r,p);p.setStyle(Paint.Style.FILL);
            float x=px(26);p.setTextAlign(Paint.Align.LEFT);p.setColor(WHITE);
            p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));p.setTextSize(px(20));c.drawText((place.isEmpty()?"Cuaca":place)+"  ➤",x,px(40),p);
            p.setTypeface(Fonts.of("sans-serif-light",Typeface.NORMAL));p.setTextSize(px(58));c.drawText(now==null?"—":now.temp()+"°",x-px(2),px(100),p);
            p.setTextAlign(Paint.Align.RIGHT);
            if(now!=null)icon(c,WeatherInfo.icon(now.code()),now.day(),w-px(48),px(44),px(22));
            p.setColor(WHITE);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(px(16));
            c.drawText(now==null?"Menunggu data":WeatherInfo.describe(now.code()),w-px(26),px(84),p);
            p.setColor(0xD9FFFFFF);p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));
            c.drawText(now==null?"":"T:"+now.max()+"°"+(now.min()>-100?"  R:"+now.min()+"°":""),w-px(26),px(106),p);
            p.setColor(0x40FFFFFF);c.drawRect(x,px(124),w-x,px(124)+Math.max(1,px(1)),p);
            String[] names={"Isn","Sel","Rab","Kha","Jum","Sab","Ahd"};int dow=ZonedDateTime.now(PrayerTimes.ZONE).getDayOfWeek().getValue();
            int n=Math.min(5,days.size());float cw=(w-x*2)/5;p.setTextAlign(Paint.Align.CENTER);
            for(int i=0;i<n;i++){float cx=x+cw*i+cw/2;p.setColor(0xD9FFFFFF);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(px(14));c.drawText(names[(dow+i)%7],cx,px(152),p);
                icon(c,WeatherInfo.icon(days.get(i)[0]),true,cx,px(176),px(12));
                p.setColor(WHITE);p.setTextSize(px(16));c.drawText(days.get(i)[1]+"°",cx,px(212),p);}
            if(n==0){p.setColor(0xB3FFFFFF);p.setTextSize(px(14));c.drawText("Ramalan akan muncul selepas data cuaca dimuat",w/2,px(176),p);}
        }
        /** The small widget: place, temperature, icon, condition and high/low. */
        private void small(Canvas c,float w,float h){
            float x=px(28);p.setTextAlign(Paint.Align.LEFT);p.setColor(0xD9E6EBEE);
            p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(px(15));p.setLetterSpacing(.08f);
            String head="CUACA"+(place.isEmpty()?"":"  ·  "+place.toUpperCase(java.util.Locale.ROOT));
            c.drawText(TextUtils.ellipsize(head,new android.text.TextPaint(p),w-x*2,TextUtils.TruncateAt.END).toString(),x,px(40),p);p.setLetterSpacing(0);
            p.setColor(WHITE);p.setTypeface(Fonts.of("sans-serif-light",Typeface.NORMAL));p.setTextSize(px(76));c.drawText(now==null?"—":now.temp()+"°",x-px(4),px(132),p);
            if(now!=null)icon(c,WeatherInfo.icon(now.code()),now.day(),w-px(62),px(100),px(28));
            p.setTextAlign(Paint.Align.LEFT);p.setColor(WHITE);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(px(22));
            c.drawText(now==null?"Menunggu data":WeatherInfo.describe(now.code()),x,px(170),p);
            p.setColor(0xB3FFFFFF);p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));p.setTextSize(px(18));
            if(now!=null)c.drawText("Maks "+now.max()+"°"+(now.min()>-100?"  ·  Min "+now.min()+"°":""),x,px(196),p);
        }
        /** Small sun / cloud / rain glyphs. */
        private void icon(Canvas c,String kind,boolean day,float cx,float cy,float s){
            int old=p.getColor();Paint.Align al=p.getTextAlign();
            boolean sun=kind.equals("sun")||kind.equals("partly"),cloud=!kind.equals("sun");
            if(sun){float sx=cloud?cx-s*.35f:cx,sy=cloud?cy-s*.3f:cy;p.setColor(day?0xFFFFD45A:0xFFE8ECF5);c.drawCircle(sx,sy,s*.55f,p);
                if(day&&!cloud){p.setStrokeWidth(Math.max(1,s*.12f));p.setStrokeCap(Paint.Cap.ROUND);for(int i=0;i<8;i++){double a=i*Math.PI/4;c.drawLine(sx+(float)Math.cos(a)*s*.75f,sy+(float)Math.sin(a)*s*.75f,sx+(float)Math.cos(a)*s,sy+(float)Math.sin(a)*s,p);}}}
            if(cloud){p.setColor(kind.equals("storm")||kind.equals("rain")?0xFFD9DEE8:0xFFF4F6FA);float y=cy+s*.15f;
                c.drawCircle(cx-s*.35f,y,s*.38f,p);c.drawCircle(cx+s*.05f,y-s*.22f,s*.5f,p);c.drawCircle(cx+s*.45f,y,s*.36f,p);c.drawRect(cx-s*.35f,y,cx+s*.45f,y+s*.36f,p);
                if(kind.equals("rain")||kind.equals("storm")){p.setColor(0xFF9FD0FF);p.setStrokeWidth(Math.max(1,s*.12f));p.setStrokeCap(Paint.Cap.ROUND);for(int i=0;i<3;i++){float rx=cx-s*.3f+i*s*.35f;c.drawLine(rx,y+s*.55f,rx-s*.12f,y+s*.85f,p);}}
                if(kind.equals("storm")){p.setColor(0xFFFFD45A);Path b=new Path();b.moveTo(cx+s*.1f,y+s*.4f);b.lineTo(cx-s*.1f,y+s*.75f);b.lineTo(cx+s*.05f,y+s*.75f);b.lineTo(cx-s*.08f,y+s*1.05f);b.lineTo(cx+s*.25f,y+s*.6f);b.lineTo(cx+s*.08f,y+s*.6f);b.close();c.drawPath(b,p);}}
            p.setColor(old);p.setTextAlign(al);
        }
    }
    /** Mockup Z7: a small see-through analog clock for the corner of the prayer widget. */
    private final class MiniClock extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        MiniClock(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2,R=Math.min(w,h)/2-px(2);
            p.setStyle(Paint.Style.FILL);p.setColor(0x18FFFFFF);c.drawCircle(cx,cy,R,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,px(2)));p.setColor(0x40FFFFFF);c.drawCircle(cx,cy,R,p);
            p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<12;i++){double a=Math.toRadians(i*30);float r1=R-(i%3==0?px(16):px(10));p.setStrokeWidth(px(i%3==0?3:2));p.setColor(0xCCFFFFFF);
                c.drawLine(cx+(float)Math.sin(a)*r1,cy-(float)Math.cos(a)*r1,cx+(float)Math.sin(a)*(R-px(6)),cy-(float)Math.cos(a)*(R-px(6)),p);}
            LocalTime t=ZonedDateTime.now(PrayerTimes.ZONE).toLocalTime();
            float hour=(t.getHour()%12+t.getMinute()/60f)*30,min=(t.getMinute()+t.getSecond()/60f)*6,sec=t.getSecond()*6;
            line(c,cx,cy,hour,R*.5f,px(6),0xFFFFFFFF);line(c,cx,cy,min,R*.78f,px(4),0xFFFFFFFF);line(c,cx,cy,sec,R*.84f,px(2),0xFFFF9F0A);
            p.setStyle(Paint.Style.FILL);p.setColor(0xFFFF9F0A);c.drawCircle(cx,cy,px(5),p);
        }
        private void line(Canvas c,float cx,float cy,float deg,float len,float width,int color){double a=Math.toRadians(deg);p.setStrokeWidth(width);p.setColor(color);c.drawLine(cx,cy,cx+(float)Math.sin(a)*len,cy-(float)Math.cos(a)*len,p);}
    }
    /** Today's prayer times in one line; the next one in the accent colour. */
    private final class Times extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private java.util.List<Prayers.Time> list=java.util.Collections.emptyList();private long next;private boolean h24;
        Times(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void set(java.util.List<Prayers.Time> l,long n,boolean h){java.util.List<Prayers.Time> v=l==null?java.util.Collections.emptyList():l;if(v.equals(list)&&n==next&&h==h24)return;list=v;next=n;h24=h;invalidate();}
        @Override protected void onDraw(Canvas c){
            int n=list.size();if(n==0)return;float w=getWidth(),cw=w/n;p.setTextAlign(Paint.Align.LEFT);
            p.setColor(0x26FFFFFF);c.drawRect(0,0,w,Math.max(1,px(1)),p);
            for(int i=0;i<n;i++){Prayers.Time t=list.get(i);boolean on=t.epochMillis()==next;float x=cw*i;
                p.setColor(on?Accent.color:0xB3E6EBEE);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(px(15));c.drawText(t.label().toUpperCase(java.util.Locale.ROOT),x,px(30),p);
                String v=java.time.Instant.ofEpochMilli(t.epochMillis()).atZone(PrayerTimes.ZONE).format(java.time.format.DateTimeFormatter.ofPattern(h24?"HH:mm":"h:mm",java.util.Locale.ENGLISH));
                p.setColor(on?Accent.color:WHITE);p.setTypeface(Fonts.of(on?"sans-serif-medium":"sans-serif",Typeface.NORMAL));p.setTextSize(px(26));c.drawText(v,x,px(62),p);}
        }
    }
}
