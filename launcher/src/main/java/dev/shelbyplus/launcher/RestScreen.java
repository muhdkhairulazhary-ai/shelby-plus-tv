package dev.shelbyplus.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Random;

/**
 * Shelby+'s rest screen (used by the screensaver and its preview): a big clock, the next prayer,
 * today's prayer times, weather, and the favourite team's match when it is about to start or on.
 * The scene drifts slowly and the text shifts a little every few minutes, so nothing burns in.
 */
final class RestScreen extends FrameLayout {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF9AA5A7;
    private final float unit;private final LauncherPreferences preferences;private final Handler handler=new Handler(Looper.getMainLooper());
    private final ImageView scene;private final FrameLayout content;private final WeatherFx fx;
    private final TextView clock,date,hijri,nextName,nextTime,nextLeft,temp,cond,matchTitle,matchSub,brand;
    private final LinearLayout chips,match;private final View dot;private final Crest home,away;
    private ValueAnimator pan;private String sceneKey="";private long lastData,lastDrift;private final Random random=new Random();private boolean running;

    RestScreen(Context c){
        super(c);
        unit=Math.min(c.getResources().getDisplayMetrics().heightPixels/720f,c.getResources().getDisplayMetrics().widthPixels/1280f);
        preferences=new LauncherPreferences(c);setBackgroundColor(0xFF05080A);setContentDescription("Skrin rehat Shelby+");
        scene=new ImageView(c);scene.setScaleType(ImageView.ScaleType.CENTER_CROP);scene.setAlpha(.82f);addView(scene,new LayoutParams(-1,-1));
        fx=new WeatherFx(c,unit);addView(fx,new LayoutParams(-1,-1));
        View veil=new View(c);veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0x99000000,0x26000000,0x40000000}));addView(veil,new LayoutParams(-1,-1));
        content=new FrameLayout(c);addView(content,new LayoutParams(-1,-1));
        // Clock, date, next prayer (left).
        LinearLayout left=new LinearLayout(c);left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout clockRow=new LinearLayout(c);clockRow.setGravity(Gravity.BOTTOM);
        clock=text(176,WHITE,"sans-serif-thin");clock.setLetterSpacing(-.03f);clock.setFontFeatureSettings("tnum");clock.setSingleLine(true);clock.setEllipsize(null);
        clockRow.addView(clock);
        // Explicit wrap_content: a vertical LinearLayout defaults to match_parent, which squeezed the clock
        // to the date row's width and clipped "PM" to "PI" on the TV.
        left.addView(clockRow,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout dateRow=new LinearLayout(c);date=text(24,0xFFDFE5E6,"sans-serif-light");hijri=text(24,MUTED,"sans-serif-light");
        dateRow.addView(date);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,-2);hp.leftMargin=u(14);dateRow.addView(hijri,hp);
        LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(-2,-2);dp.topMargin=u(18);dp.leftMargin=u(8);left.addView(dateRow,dp);
        LinearLayout next=new LinearLayout(c);next.setGravity(Gravity.CENTER_VERTICAL);
        dot=new View(c);GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(Accent.color);dot.setBackground(d);next.addView(dot,new LinearLayout.LayoutParams(u(8),u(8)));
        nextName=text(20,WHITE,"sans-serif-medium");nextTime=text(20,WHITE,"sans-serif-light");nextLeft=text(20,Accent.color,"sans-serif-light");
        for(TextView t:new TextView[]{nextName,nextTime,nextLeft}){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.leftMargin=u(14);next.addView(t,p);}
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-2,-2);np.topMargin=u(22);np.leftMargin=u(8);left.addView(next,np);
        LayoutParams lp=new LayoutParams(-2,-2,Gravity.TOP|Gravity.START);lp.leftMargin=u(96);lp.topMargin=u(140);content.addView(left,lp);
        // Weather (top right).
        LinearLayout weather=new LinearLayout(c);weather.setOrientation(LinearLayout.VERTICAL);weather.setGravity(Gravity.END);
        temp=text(56,WHITE,"sans-serif-thin");cond=text(16,0xFFC9D0D1,"sans-serif");weather.addView(temp);weather.addView(cond);
        LayoutParams wp=new LayoutParams(-2,-2,Gravity.TOP|Gravity.END);wp.rightMargin=u(96);wp.topMargin=u(76);content.addView(weather,wp);
        // Prayer times (bottom left), brand (bottom right).
        chips=new LinearLayout(c);LayoutParams cp=new LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);cp.leftMargin=u(104);cp.bottomMargin=u(72);content.addView(chips,cp);
        brand=text(14,0xFF8F9A9C,"sans-serif");brand.setText(android.text.Html.fromHtml("shelby<font color='"+Accent.hex()+"'>+</font>",android.text.Html.FROM_HTML_MODE_LEGACY));
        LayoutParams bp=new LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);bp.rightMargin=u(96);bp.bottomMargin=u(78);content.addView(brand,bp);
        // Favourite team's match (bottom right, only around kickoff).
        match=new LinearLayout(c);match.setGravity(Gravity.CENTER_VERTICAL);match.setPadding(u(20),u(14),u(20),u(14));
        GradientDrawable mb=new GradientDrawable();mb.setCornerRadius(u(22));mb.setColor(0x990A0E12);mb.setStroke(Math.max(1,u(1)),0x24FFFFFF);match.setBackground(mb);
        home=new Crest(c);match.addView(home,new LinearLayout.LayoutParams(u(40),u(40)));
        LinearLayout mt=new LinearLayout(c);mt.setOrientation(LinearLayout.VERTICAL);matchTitle=text(18,WHITE,"sans-serif-medium");matchSub=text(13,Accent.color,"sans-serif");
        mt.addView(matchTitle);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=u(3);mt.addView(matchSub,sp);
        LinearLayout.LayoutParams mtp=new LinearLayout.LayoutParams(-2,-2);mtp.leftMargin=u(14);mtp.rightMargin=u(14);match.addView(mt,mtp);
        away=new Crest(c);match.addView(away,new LinearLayout.LayoutParams(u(40),u(40)));
        LayoutParams mp=new LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);mp.rightMargin=u(96);mp.bottomMargin=u(130);content.addView(match,mp);match.setVisibility(GONE);
    }
    private int u(float v){return Math.round(v*unit);}
    private TextView text(float px,int color,String family){TextView t=new TextView(getContext());t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTextColor(color);t.setTypeface(Fonts.of(family,Typeface.NORMAL));t.setIncludeFontPadding(false);t.setMaxLines(1);return t;}
    /** Malay time-of-day word shown beside a 12-hour clock: "10:28 malam" reads better than a clipped "PM". */
    static String period(int hour){if(hour<12)return "pagi";if(hour<14)return "tengah hari";if(hour<19)return "petang";return "malam";}
    private static void set(TextView t,CharSequence s){if(!TextUtils.equals(t.getText(),s))t.setText(s);}

    void start(){
        if(running)return;running=true;lastData=0;handler.post(this::tick);fx.start();
        if(!preferences.reducedMotion()){pan=ValueAnimator.ofFloat(0,1);pan.setDuration(90_000);pan.setRepeatMode(ValueAnimator.REVERSE);pan.setRepeatCount(ValueAnimator.INFINITE);pan.setInterpolator(new LinearInterpolator());
            pan.addUpdateListener(a->{float f=(float)a.getAnimatedValue();scene.setScaleX(1.06f+.05f*f);scene.setScaleY(1.06f+.05f*f);scene.setTranslationX(u(-30+60*f));});pan.start();}
        else{scene.setScaleX(1.06f);scene.setScaleY(1.06f);}
    }
    void stop(){fx.stop();running=false;handler.removeCallbacksAndMessages(null);if(pan!=null)pan.cancel();}

    private void tick(){
        if(!running)return;long now=System.currentTimeMillis();
        boolean h24=preferences.clock24();Instant at=Instant.ofEpochMilli(now);
        String time=at.atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(h24?"H:mm":"h:mm",Locale.ENGLISH));
        if(h24)set(clock,time);
        else{ // One TextView for time + "malam" so the suffix is measured with the clock and never clipped.
            String word=period(at.atZone(PrayerTimes.ZONE).getHour());SpannableString t=new SpannableString(time+"  "+word);int from=time.length();
            t.setSpan(new AbsoluteSizeSpan(u(40)),from,t.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setSpan(new ForegroundColorSpan(0xFFC9D0D1),from,t.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setSpan(new TypefaceSpan("sans-serif-light"),from,t.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            set(clock,t);}
        if(now-lastData>30_000){lastData=now;data(now);}
        else updateCountdown(now);
        if(now-lastDrift>180_000){lastDrift=now; // Small, slow shifts against burn-in.
            content.animate().translationX(u(random.nextInt(29)-14)).translationY(u(random.nextInt(21)-10)).setDuration(preferences.reducedMotion()?0:4000).start();}
        handler.postDelayed(this::tick,1000-(now%1000)+5);
    }
    private long nextAt;
    private void updateCountdown(long now){
        if(nextAt<=0){set(nextLeft,"");return;}
        long m=Math.max(0,(nextAt-now+59_999)/60_000),h=m/60;
        set(nextLeft,h>0?"dalam "+h+" jam "+(m%60)+" minit":"dalam "+m+" minit");
    }
    private void data(long now){
        Context c=getContext();
        // Scene by time of day (or the owner's fixed choice), loaded small: it is blurred by the veil anyway.
        String mode=preferences.wallpaperMode();String key=mode.equals(Wallpapers.AUTO)||mode.equals(Wallpapers.CUSTOM)||mode.equals(Wallpapers.NONE)?HomeScene.at(Prayers.days(c),now):mode;
        if(!key.equals(sceneKey)){sceneKey=key;try(java.io.InputStream in=c.getAssets().open(Wallpapers.asset(key))){BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;Bitmap b=BitmapFactory.decodeStream(in,null,o);scene.setImageBitmap(b);}catch(Exception ignored){}}
        Prayers.Snapshot p=Prayers.snapshot(c);
        String shortDate=p.dateLabel().replaceAll(" [0-9]{4}$","");
        set(date,shortDate);set(hijri,p.hijriLabel());
        nextAt=p.nextEpochMillis();
        if(nextAt>0){set(nextName,p.nextLabel());set(nextTime,Instant.ofEpochMilli(nextAt).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(preferences.clock24()?"H:mm":"h:mm a",Locale.ENGLISH)));dot.setVisibility(VISIBLE);}
        else{set(nextName,p.zone().isEmpty()?"Pilih zon waktu solat di Shelby+":"");set(nextTime,"");dot.setVisibility(p.zone().isEmpty()?VISIBLE:GONE);}
        updateCountdown(now);
        chips.removeAllViews();
        for(Prayers.Time t:p.times()){TextView chip=text(14,0xFFAAB4B6,"sans-serif");chip.setText(t.label()+" "+t.display());chip.setPadding(u(14),u(8),u(14),u(8));
            boolean on=nextAt>0&&t.label().equals(p.nextLabel());/* by name: tomorrow's Subuh */GradientDrawable g=new GradientDrawable();g.setCornerRadius(u(16));g.setColor(0x47000000);g.setStroke(Math.max(1,u(1)),on?Accent.color:0x1AFFFFFF);chip.setBackground(g);if(on)chip.setTextColor(WHITE);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);if(chips.getChildCount()>0)cp.leftMargin=u(10);chips.addView(chip,cp);}
        Weather.Now w=p.zone().isEmpty()?null:Weather.cached(c,p.zone());
        fx.set(w!=null&&preferences.weatherFx()&&!preferences.reducedMotion()?WeatherFx.mode(w.code(),w.day()):WeatherFx.Mode.NONE);
        if(w!=null){set(temp,w.temp()+"°");set(cond,WeatherInfo.describe(w.code())+"  ·  "+w.place());}else{set(temp,"");set(cond,"");}
        matchCard(c,now);
    }
    private void matchCard(Context c,long now){
        TeamData.Fixture f=TeamRepository.cachedNext(c);
        if(f==null||!f.timeConfirmed()){match.setVisibility(GONE);return;}
        long k=f.kickoff();
        if(now<k-30*60_000L||now>k+150*60_000L){match.setVisibility(GONE);return;}
        home.set(f.home());away.set(f.away());set(matchTitle,TeamData.shortName(f.home())+" vs "+TeamData.shortName(f.away()));
        String when=Instant.ofEpochMilli(k).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("HH:mm",Locale.ENGLISH));
        if(now<k){long m=Math.max(1,(k-now+59_999)/60_000);set(matchSub,"Bermula dalam "+m+" minit  ·  "+when+"  ·  "+f.competition());}
        else{SharedPreferences seen=c.getSharedPreferences("match-alerts",Context.MODE_PRIVATE);int h=seen.getInt(f.id()+".h",-1),a=seen.getInt(f.id()+".a",-1);
            set(matchSub,(h>=0&&a>=0?TeamData.shortName(f.home())+" "+h+" – "+a+" "+TeamData.shortName(f.away())+"  ·  ":"")+(seen.getBoolean(f.id()+".ft",false)?"Tamat":"Sedang berlangsung"));}
        match.setVisibility(VISIBLE);
    }
    /** Team monogram in a coloured disc (no network needed in a screensaver). */
    private final class Crest extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private String name="";
        Crest(Context c){super(c);}
        void set(String n){if(n.equals(name))return;name=n;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            float s=getWidth();int hue=Math.abs(name.hashCode())%360;paint.setColor(android.graphics.Color.HSVToColor(new float[]{hue,.65f,.62f}));canvas.drawCircle(s/2,s/2,s/2,paint);
            paint.setColor(WHITE);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(s*.3f);paint.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));
            String m=TeamData.shortName(name);m=m.length()<=3?m:FootballData.monogram(name);Paint.FontMetrics fm=paint.getFontMetrics();canvas.drawText(m,s/2,s/2-(fm.ascent+fm.descent)/2,paint);
        }
    }
}
