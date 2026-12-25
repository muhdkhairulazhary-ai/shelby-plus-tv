package dev.shelbyplus.launcher;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Full-screen azan, over any app: the words being called (Arabic, transliteration, meaning) as the
 * recording plays, then the doa after azan. Whatever was playing stays paused (audio focus) until
 * this screen closes, then resumes on its own.
 */
public final class AzanActivity extends Activity {
    static volatile boolean showing;
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF9AA5A7;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private float unit=1f;private boolean doa,countdown=true;private long doaUntil;private String label="";private boolean test,berbuka;
    private TextView eyebrow,arabic,latin,meaning,count,chip,hint;private Steps steps;private Bars bars;private View chipBox;
    private AudioFocusRequest hold;private int shown=-1;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);showing=true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        unit=Math.min(getResources().getDisplayMetrics().heightPixels/720f,getResources().getDisplayMetrics().widthPixels/1280f);
        AzanService.Playing p=AzanService.current();
        if(p==null){finish();return;}
        test="test".equals(p.key());label=test?"Azan":p.label();
        // Maghrib in Ramadan: the screen greets the breaking of the fast (Mockup U).
        berbuka=!test&&"maghrib".equals(p.key())&&Prayers.ramadan(this,System.currentTimeMillis()).active();
        build(p);
        // Keep the paused video paused through the doa; it resumes when this screen closes.
        if(AzanService.mediaWasPlaying()){
            AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
            hold=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()).setOnAudioFocusChangeListener(c->{},handler).build();
            if(audio==null||audio.requestAudioFocus(hold)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)hold=null;
        }
        handler.post(this::tick);
    }
    private int u(float v){return Math.round(v*unit);}
    private TextView text(String s,float px,int color,String family,int style){TextView t=new TextView(this);t.setText(s);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTextColor(color);t.setTypeface(Fonts.of(family,style));t.setGravity(Gravity.CENTER_HORIZONTAL);t.setIncludeFontPadding(false);return t;}

    private void build(AzanService.Playing p){
        FrameLayout root=new FrameLayout(this);root.setBackground(new Backdrop());
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);col.setGravity(Gravity.CENTER_HORIZONTAL);
        String when=Instant.ofEpochMilli(p.at()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH));
        eyebrow=text(test?"UJIAN AZAN":"MASUK WAKTU  ·  "+p.label().toUpperCase(new Locale("ms","MY"))+"  ·  "+when+(p.zone().isEmpty()?"":"  ·  "+p.zone()),13,MUTED,"sans-serif-medium",Typeface.NORMAL);eyebrow.setLetterSpacing(.22f);
        if(berbuka){eyebrow.setText("SELAMAT BERBUKA PUASA  ·  MAGHRIB  ·  "+when+(p.zone().isEmpty()?"":"  ·  "+p.zone()));eyebrow.setTextColor(MainActivity.GOLD);}
        col.addView(eyebrow,new LinearLayout.LayoutParams(-1,-2));
        ImageView moon=new ImageView(this);moon.setImageBitmap(moon());LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(u(54),u(54));mp.topMargin=u(30);col.addView(moon,mp);
        arabic=text("",76,WHITE,"sans-serif",Typeface.NORMAL);arabic.setTextDirection(View.TEXT_DIRECTION_RTL);arabic.setLineSpacing(u(8),1f);arabic.setMaxLines(3);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=u(26);ap.leftMargin=u(80);ap.rightMargin=u(80);col.addView(arabic,ap);
        latin=text("",28,0xFFE8ECEA,"sans-serif-light",Typeface.ITALIC);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=u(30);lp.leftMargin=u(120);lp.rightMargin=u(120);col.addView(latin,lp);
        meaning=text("",19,MUTED,"sans-serif",Typeface.NORMAL);meaning.setLineSpacing(u(6),1f);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=u(14);np.leftMargin=u(160);np.rightMargin=u(160);col.addView(meaning,np);
        steps=new Steps();LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(u(420),u(6));sp.topMargin=u(46);col.addView(steps,sp);
        count=text("",13,0xFF8F9A9C,"sans-serif",Typeface.NORMAL);count.setLetterSpacing(.12f);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=u(14);col.addView(count,cp);
        FrameLayout.LayoutParams colp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);colp.topMargin=u(44);root.addView(col,colp);
        // Bottom: paused-video chip, sound bars, hint.
        LinearLayout chipRow=new LinearLayout(this);chipRow.setGravity(Gravity.CENTER_VERTICAL);chipRow.setPadding(u(16),u(10),u(18),u(10));
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(u(20));bg.setColor(0x14FFFFFF);bg.setStroke(Math.max(1,u(1)),0x1FFFFFFF);chipRow.setBackground(bg);
        TextView pause=text("❚❚",11,Accent.color,"sans-serif-medium",Typeface.NORMAL);chipRow.addView(pause);
        chip=text("",14,0xFFD6DCDD,"sans-serif",Typeface.NORMAL);LinearLayout.LayoutParams chp=new LinearLayout.LayoutParams(-2,-2);chp.leftMargin=u(10);chipRow.addView(chip,chp);
        chipBox=chipRow;FrameLayout.LayoutParams crp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);crp.leftMargin=u(64);crp.bottomMargin=u(44);root.addView(chipRow,crp);
        bars=new Bars();FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(u(48),u(24),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);bp.bottomMargin=u(50);root.addView(bars,bp);
        hint=text("OK / BACK — hentikan azan",13,0xFF8F9A9C,"sans-serif",Typeface.NORMAL);FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);hp.rightMargin=u(64);hp.bottomMargin=u(52);root.addView(hint,hp);
        setChip(AzanService.mediaWasPlaying()?"Video dijeda  ·  sambung selepas azan":null);
        root.setFocusable(true);root.setFocusableInTouchMode(true);setContentView(root);root.requestFocus();
        root.setContentDescription((test?"Ujian azan":"Masuk waktu "+p.label())+". Tekan OK atau BACK untuk hentikan azan.");
    }
    private void setChip(String s){if(s==null){chipBox.setVisibility(View.GONE);return;}chipBox.setVisibility(View.VISIBLE);if(!TextUtils.equals(chip.getText(),s))chip.setText(s);}

    private void tick(){
        if(isFinishing())return;
        if(!doa){
            AzanService.Playing p=AzanService.current();
            if(p==null){
                if(AzanService.completed()&&!test){showDoa();}else{finish();return;}
            }else{
                boolean fajr=AzanService.fajr();int[] list=AzanTiming.phrases(fajr);
                int at=AzanTiming.phraseAt(AzanService.segments(),fajr,AzanService.position(),AzanService.duration());
                if(at!=shown){shown=at;String[] ph=AzanTiming.PHRASES[list[at]];
                    arabic.setText(ph[0]);latin.setText(ph[1]);meaning.setText(ph[2]);count.setText((at+1)+" / "+list.length);steps.set(list.length,at,false);
                    arabic.setAlpha(0f);arabic.animate().alpha(1f).setDuration(400).start();}
                bars.invalidate();
            }
        }else{
            long left=doaUntil-System.currentTimeMillis();
            if(countdown){if(left<=0){finish();return;}count.setText(AzanService.mediaWasPlaying()?"Video disambung dalam "+((left+999)/1000)+" saat":"Ditutup dalam "+((left+999)/1000)+" saat");}
        }
        handler.postDelayed(this::tick,250);
    }
    private void showDoa(){
        doa=true;doaUntil=System.currentTimeMillis()+(berbuka?25_000:12_000);
        if(berbuka){
            eyebrow.setText("SELAMAT BERBUKA PUASA  ·  DOA BERBUKA");eyebrow.setTextColor(MainActivity.GOLD);
            arabic.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(46));arabic.setText(MainActivity.DOA_BERBUKA);
            latin.setTypeface(Fonts.of("sans-serif-light",Typeface.NORMAL));latin.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(22));latin.setTextColor(0xFFF3E7C8);latin.setLineSpacing(u(6),1f);latin.setText(MainActivity.DOA_BERBUKA_MS);
            meaning.setText("Selamat berbuka puasa");steps.set(AzanTiming.phrases(AzanService.fajr()).length,0,true);bars.setVisibility(View.GONE);
            setChip("Tekan OK untuk "+(AzanService.mediaWasPlaying()?"sambung sekarang":"tutup"));hint.setText("BACK — kekal di sini");return;
        }
        eyebrow.setText("SELESAI AZAN  ·  "+label.toUpperCase(new Locale("ms","MY"))+"  ·  DOA SELEPAS AZAN");
        arabic.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(44));arabic.setText(AzanTiming.DOA_ARABIC);
        latin.setTypeface(Fonts.of("sans-serif-light",Typeface.NORMAL));latin.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(20));latin.setTextColor(0xFFC9D0D1);latin.setLineSpacing(u(6),1f);latin.setText(AzanTiming.DOA_MEANING);
        meaning.setText("");steps.set(AzanTiming.phrases(AzanService.fajr()).length,0,true);bars.setVisibility(View.GONE);
        setChip("Tekan OK untuk "+(AzanService.mediaWasPlaying()?"sambung sekarang":"tutup"));hint.setText("BACK — kekal di sini");
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(k==KeyEvent.KEYCODE_VOLUME_UP||k==KeyEvent.KEYCODE_VOLUME_DOWN||k==KeyEvent.KEYCODE_VOLUME_MUTE)return super.dispatchKeyEvent(e);
        if(e.getAction()!=KeyEvent.ACTION_UP)return true;
        boolean ok=k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER,back=k==KeyEvent.KEYCODE_BACK;
        if(!doa){if(ok||back){AzanService.stop(this);finish();}return true;}
        if(back&&countdown){countdown=false;count.setText("");hint.setText("OK / BACK — tutup");return true;}
        if(ok||back)finish();
        return true;
    }
    @Override protected void onDestroy(){
        showing=false;handler.removeCallbacksAndMessages(null);
        if(hold!=null){AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);if(audio!=null)audio.abandonAudioFocusRequest(hold);hold=null;}
        super.onDestroy();
    }

    private Bitmap moon(){
        int s=u(54);Bitmap b=Bitmap.createBitmap(Math.max(8,s),Math.max(8,s),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);float k=b.getWidth()/24f;c.scale(k,k);
        Icons.drawGlyph(c,"M15.5 4.2C11.4 2.6 6.8 4.6 5.2 8.7s.4 8.7 4.5 10.3c3.3 1.3 7 .2 9.1-2.4-3.6 1.1-7.4-.9-8.5-4.5-.9-3.1.4-6.3 3.1-7.9z|M18.5 6.5l.5 1.3 1.3.5-1.3.5-.5 1.3-.5-1.3-1.3-.5 1.3-.5z",Accent.color,1.1f);
        return b;
    }
    /** Dark backdrop: today's scene, heavily softened, under a vignette. */
    private final class Backdrop extends android.graphics.drawable.Drawable {
        private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);private Bitmap scene;
        Backdrop(){
            try{String key=HomeScene.forMode(new LauncherPreferences(AzanActivity.this).wallpaperMode(),Prayers.days(AzanActivity.this),System.currentTimeMillis());
                BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=32;
                try(java.io.InputStream in=getAssets().open(Wallpapers.asset(key))){scene=Moon.onto(BitmapFactory.decodeStream(in,null,o),key,Moon.today(AzanActivity.this));}}catch(Exception ignored){}
        }
        @Override public void draw(Canvas c){
            android.graphics.Rect r=getBounds();c.drawColor(0xFF070A0D);
            if(scene!=null){paint.setAlpha(255);c.drawBitmap(scene,null,r,paint);c.drawColor(0x8C070A0D);}
            paint.setShader(new RadialGradient(r.width()/2f,r.height()*.42f,r.width()*.7f,new int[]{0x26141C22,0xD9050809},null,Shader.TileMode.CLAMP));c.drawRect(r,paint);paint.setShader(null);
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(android.graphics.ColorFilter f){}
        @Override public int getOpacity(){return android.graphics.PixelFormat.OPAQUE;}
    }
    /** One short bar per phrase; the current one longer and brighter. */
    private final class Steps extends View {
        private int total=7,at=0;private boolean all;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Steps(){super(AzanActivity.this);}
        void set(int t,int a,boolean done){total=t;at=a;all=done;invalidate();}
        @Override protected void onDraw(Canvas c){
            float gap=u(8),w=getWidth(),h=getHeight(),unitW=(w-gap*(total-1)-u(24))/total,x=0;
            for(int i=0;i<total;i++){boolean cur=!all&&i==at;float bw=unitW+(cur?u(24):0);
                p.setColor(all||i<at?Accent.alpha(0x8C):cur?Accent.color:0x29FFFFFF);c.drawRoundRect(x,h/2-u(2),x+bw,h/2+u(2),u(2),u(2),p);x+=bw+gap;}
        }
    }
    /** A gentle level meter so the screen shows sound is playing. */
    private final class Bars extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Bars(){super(AzanActivity.this);p.setColor(Accent.color);}
        @Override protected void onDraw(Canvas c){
            long t=System.currentTimeMillis();float w=getWidth(),h=getHeight(),bw=w/13f;
            for(int i=0;i<7;i++){double v=.35+.65*Math.abs(Math.sin(t/260.0+i*1.3));float bh=(float)(h*v);c.drawRoundRect(i*bw*2,h-bh,i*bw*2+bw,h,bw/2,bw/2,p);}
        }
    }
}
