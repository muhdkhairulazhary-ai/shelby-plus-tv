package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

/**
 * "Sedang dimainkan" for the Control Center: whatever an app is playing (Spotify, YouTube…) with its artwork,
 * progress and transport buttons. Reads the live media session through the notification listener the owner
 * already allowed; hidden when nothing is playing or access was not given.
 */
final class NowPlaying extends LinearLayout {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF9AA5A7;
    private final Activity activity;private final float unit;
    private final Handler main=new Handler(Looper.getMainLooper());
    private MediaController controller;private Runnable onVisibility;
    /** A preview session (emulator check / demo), shown when no real app is playing. */
    static volatile MediaController demo;
    private final Art art;private final TextView eyebrow,title,subtitle,elapsed,remaining;private final Bar bar;private final LinearLayout head;
    private final Button prev,back10,play,fwd10,next;
    private final MediaController.Callback callback=new MediaController.Callback(){
        @Override public void onPlaybackStateChanged(PlaybackState s){main.post(NowPlaying.this::bind);}
        @Override public void onMetadataChanged(MediaMetadata m){main.post(NowPlaying.this::bind);}
        @Override public void onSessionDestroyed(){main.post(NowPlaying.this::refresh);}
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions=list->main.post(this::refresh);
    private final Runnable tick=new Runnable(){@Override public void run(){if(!isAttachedToWindow())return;bindProgress();main.postDelayed(this,1000);}};

    NowPlaying(Activity activity,float unit){
        super(activity);this.activity=activity;this.unit=unit;setOrientation(VERTICAL);setPadding(u(12),u(12),u(12),u(10));setWillNotDraw(false);
        head=new LinearLayout(activity){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void dispatchDraw(Canvas c){if(isFocused()){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u(2.5f));p.setColor(0xFFFFFFFF);RectF r=new RectF(0,0,getWidth(),getHeight());r.inset(u(1.25f),u(1.25f));c.drawRoundRect(r,u(12),u(12),p);}super.dispatchDraw(c);}
        };
        head.setGravity(Gravity.CENTER_VERTICAL);head.setFocusable(true);head.setFocusableInTouchMode(true);head.setId(View.generateViewId());head.setPadding(u(4),u(4),u(8),u(4));
        head.setOnFocusChangeListener((v,f)->{v.invalidate();v.setBackgroundColor(f?0x22FFFFFF:0);});
        head.setOnClickListener(v->open());
        art=new Art();head.addView(art,new LayoutParams(u(64),u(64)));
        LinearLayout col=new LinearLayout(activity);col.setOrientation(VERTICAL);
        eyebrow=Accent.tint(text(10.5f,Accent.color,true));eyebrow.setLetterSpacing(.12f);col.addView(eyebrow);
        title=text(15,WHITE,true);LayoutParams tp=new LayoutParams(-1,-2);tp.topMargin=u(5);col.addView(title,tp);
        subtitle=text(12.5f,MUTED,false);LayoutParams sp=new LayoutParams(-1,-2);sp.topMargin=u(3);col.addView(subtitle,sp);
        LayoutParams cp=new LayoutParams(0,-2,1);cp.leftMargin=u(12);head.addView(col,cp);
        addView(head,new LayoutParams(-1,-2));

        bar=new Bar();LayoutParams bp=new LayoutParams(-1,u(5));bp.topMargin=u(12);bp.leftMargin=u(4);bp.rightMargin=u(4);addView(bar,bp);
        LinearLayout times=new LinearLayout(activity);elapsed=text(11,MUTED,false);remaining=text(11,MUTED,false);remaining.setGravity(Gravity.END);
        elapsed.setFontFeatureSettings("tnum");remaining.setFontFeatureSettings("tnum");
        times.addView(elapsed,new LayoutParams(0,-2,1));times.addView(remaining,new LayoutParams(0,-2,1));
        LayoutParams tmp=new LayoutParams(-1,-2);tmp.topMargin=u(5);tmp.leftMargin=u(4);tmp.rightMargin=u(4);addView(times,tmp);

        LinearLayout controls=new LinearLayout(activity);controls.setGravity(Gravity.CENTER);
        prev=new Button(Button.PREV,"Sebelumnya",()->t().skipToPrevious());
        back10=new Button(Button.BACK10,"Undur 10 saat",()->seek(-10_000));
        play=new Button(Button.PLAY,"Main",this::toggle);
        fwd10=new Button(Button.FWD10,"Maju 10 saat",()->seek(10_000));
        next=new Button(Button.NEXT,"Seterusnya",()->t().skipToNext());
        Button[] all={prev,back10,play,fwd10,next};
        for(Button b:all){int s=b==play?u(54):u(44);LayoutParams lp=new LayoutParams(s,s);lp.leftMargin=b==prev?0:u(14);controls.addView(b,lp);}
        LayoutParams clp=new LayoutParams(-1,-2);clp.topMargin=u(6);addView(controls,clp);
        setVisibility(GONE);
    }
    private int u(float v){return Math.round(v*unit);}
    /** First focus target while something is playing. */
    View playButton(){return play;}
    void onVisibilityChanged(Runnable r){onVisibility=r;}

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        try{MediaSessionManager m=activity.getSystemService(MediaSessionManager.class);if(m!=null)m.addOnActiveSessionsChangedListener(sessions,listener(),main);}catch(RuntimeException ignored){}
        refresh();main.post(tick);
    }
    @Override protected void onDetachedFromWindow(){
        super.onDetachedFromWindow();main.removeCallbacksAndMessages(null);
        try{MediaSessionManager m=activity.getSystemService(MediaSessionManager.class);if(m!=null)m.removeOnActiveSessionsChangedListener(sessions);}catch(RuntimeException ignored){}
        if(controller!=null)try{controller.unregisterCallback(callback);}catch(RuntimeException ignored){}
        controller=null;
    }
    private ComponentName listener(){return new ComponentName(activity,MediaWatcher.class);}

    /** The session to show: playing first, else a paused one with a title; null when none or no access. */
    static MediaController pick(Activity activity){
        MediaController radio=RadioService.controller(activity);if(radio!=null)return radio; // our own radio first
        MediaController pick=null;
        try{
            MediaSessionManager m=activity.getSystemService(MediaSessionManager.class);
            List<MediaController> list=m==null?null:m.getActiveSessions(new ComponentName(activity,MediaWatcher.class));
            if(list!=null){
                for(MediaController c:list)if(c!=null&&!activity.getPackageName().equals(c.getPackageName())&&playing(c.getPlaybackState())){pick=c;break;}
                if(pick==null)for(MediaController c:list)if(c!=null&&!activity.getPackageName().equals(c.getPackageName())&&!titleOf(c.getMetadata()).isEmpty()&&c.getPlaybackState()!=null&&c.getPlaybackState().getState()!=PlaybackState.STATE_STOPPED&&c.getPlaybackState().getState()!=PlaybackState.STATE_NONE){pick=c;break;}
            }
        }catch(SecurityException|IllegalStateException ignored){ /* access not allowed: stay hidden */ }
        if(pick==null&&demo!=null)pick=demo;
        return pick;
    }
    void refresh(){
        MediaController pick=pick(activity);
        if(controller!=null&&(pick==null||!pick.getSessionToken().equals(controller.getSessionToken()))){try{controller.unregisterCallback(callback);}catch(RuntimeException ignored){}controller=null;}
        if(pick!=null&&controller==null){controller=pick;try{controller.registerCallback(callback,main);}catch(RuntimeException ignored){}}
        boolean show=controller!=null;int want=show?VISIBLE:GONE;
        if(getVisibility()!=want){setVisibility(want);if(onVisibility!=null)onVisibility.run();}
        if(show)bind();
    }
    static boolean playing(PlaybackState s){return s!=null&&(s.getState()==PlaybackState.STATE_PLAYING||s.getState()==PlaybackState.STATE_BUFFERING);}
    static String titleOf(MediaMetadata m){
        if(m==null)return "";CharSequence t=m.getText(MediaMetadata.METADATA_KEY_TITLE);if(t==null||t.length()==0)t=m.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        return t==null?"":t.toString().trim();
    }
    private void bind(){
        MediaController c=controller;if(c==null)return;
        MediaMetadata m=c.getMetadata();PlaybackState s=c.getPlaybackState();
        String app=appName(c.getPackageName());
        eyebrow.setText(((playing(s)?"SEDANG DIMAINKAN":"DIJEDA")+" · "+app).toUpperCase(new Locale("ms","MY")));
        String t=titleOf(m);title.setText(t.isEmpty()?app:t);
        String sub="";if(m!=null){CharSequence a=m.getText(MediaMetadata.METADATA_KEY_ARTIST);if(a==null||a.length()==0)a=m.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);if(a==null||a.length()==0)a=m.getText(MediaMetadata.METADATA_KEY_ALBUM);sub=a==null?"":a.toString();}
        subtitle.setText(sub);subtitle.setVisibility(sub.isEmpty()?GONE:VISIBLE);
        Bitmap b=null;if(m!=null){b=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);if(b==null)b=m.getBitmap(MediaMetadata.METADATA_KEY_ART);if(b==null)b=m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);}
        art.set(b,app);
        long actions=s==null?0:s.getActions();
        play.kind=playing(s)?Button.PAUSE:Button.PLAY;play.setContentDescription(playing(s)?"Jeda":"Main");play.invalidate();
        prev.enabled(actions==0||(actions&PlaybackState.ACTION_SKIP_TO_PREVIOUS)!=0);
        next.enabled(actions==0||(actions&PlaybackState.ACTION_SKIP_TO_NEXT)!=0);
        boolean seek=(actions&(PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_FAST_FORWARD|PlaybackState.ACTION_REWIND))!=0;
        back10.enabled(seek);fwd10.enabled(seek);
        head.setContentDescription((playing(s)?"Sedang dimainkan: ":"Dijeda: ")+(t.isEmpty()?app:t)+(sub.isEmpty()?"":", "+sub)+". "+app+". Tekan OK untuk buka.");
        bindProgress();
    }
    private void bindProgress(){
        MediaController c=controller;if(c==null)return;
        long duration=c.getMetadata()==null?0:c.getMetadata().getLong(MediaMetadata.METADATA_KEY_DURATION),pos=position(c.getPlaybackState());
        boolean known=duration>0&&pos>=0;
        bar.fraction=known?Math.min(1f,pos/(float)duration):0;bar.setVisibility(known?VISIBLE:INVISIBLE);bar.invalidate();
        elapsed.setText(known?clock(pos):"");remaining.setText(known?"−"+clock(Math.max(0,duration-pos)):"");
    }
    static long position(PlaybackState s){
        if(s==null||s.getPosition()<0)return -1;long p=s.getPosition();
        if(s.getState()==PlaybackState.STATE_PLAYING&&s.getLastPositionUpdateTime()>0)p+=(long)((SystemClock.elapsedRealtime()-s.getLastPositionUpdateTime())*s.getPlaybackSpeed());
        return Math.max(0,p);
    }
    static String clock(long ms){long s=ms/1000,h=s/3600,m=(s%3600)/60,sec=s%60;return h>0?String.format(Locale.ROOT,"%d:%02d:%02d",h,m,sec):String.format(Locale.ROOT,"%d:%02d",m,sec);}
    private MediaController.TransportControls t(){return controller.getTransportControls();}
    private void toggle(){if(controller==null)return;if(playing(controller.getPlaybackState()))t().pause();else t().play();}
    private void seek(long delta){
        if(controller==null)return;PlaybackState s=controller.getPlaybackState();long actions=s==null?0:s.getActions();long pos=position(s);
        if((actions&PlaybackState.ACTION_SEEK_TO)!=0&&pos>=0){long dur=controller.getMetadata()==null?0:controller.getMetadata().getLong(MediaMetadata.METADATA_KEY_DURATION);long to=Math.max(0,pos+delta);if(dur>0)to=Math.min(dur,to);t().seekTo(to);}
        else if(delta>0)t().fastForward();else t().rewind();
    }
    private void open(){
        if(controller==null)return;
        PendingIntent pi=controller.getSessionActivity();
        if(pi!=null)try{pi.send();return;}catch(PendingIntent.CanceledException ignored){}
        AppsCatalog.launch(activity,controller.getPackageName());
    }
    private String appName(String pkg){try{android.content.pm.PackageManager pm=activity.getPackageManager();return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();}catch(Exception e){return pkg;}}
    private TextView text(float px,int color,boolean bold){TextView t=new TextView(activity);t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTypeface(Fonts.of(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);t.setMaxLines(1);t.setEllipsize(TextUtils.TruncateAt.END);t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}

    @Override protected void onDraw(Canvas c){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0x1AFFFFFF);RectF r=new RectF(0,0,getWidth(),getHeight());c.drawRoundRect(r,u(16),u(16),p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,u(1)));p.setColor(0x1AFFFFFF);r.inset(.5f,.5f);c.drawRoundRect(r,u(16),u(16),p);
    }
    /** Artwork, or the app's initial on a soft tile. */
    private final class Art extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);private Bitmap bitmap;private String letter="";
        Art(){super(activity);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void set(Bitmap b,String app){if(b==bitmap&&letter.equals(app))return;bitmap=b;letter=app;invalidate();}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=u(10);Path clip=new Path();clip.addRoundRect(new RectF(0,0,w,h),r,r,Path.Direction.CW);c.save();c.clipPath(clip);
            if(bitmap!=null){float s=Math.max(w/bitmap.getWidth(),h/bitmap.getHeight()),bw=bitmap.getWidth()*s,bh=bitmap.getHeight()*s;c.drawBitmap(bitmap,null,new RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2),p);}
            else{p.setColor(0xFF2C2C2E);c.drawRect(0,0,w,h,p);p.setColor(WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(h*.42f);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));
                String l=letter.isEmpty()?"♪":letter.substring(0,1).toUpperCase(Locale.ROOT);Paint.FontMetrics fm=p.getFontMetrics();c.drawText(l,w/2,h/2-(fm.ascent+fm.descent)/2,p);}
            c.restore();
        }
    }
    private final class Bar extends View {
        float fraction;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(){super(activity);}
        @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();p.setColor(0x33FFFFFF);c.drawRoundRect(0,0,w,h,h/2,h/2,p);p.setColor(WHITE);c.drawRoundRect(0,0,Math.max(h,w*fraction),h,h/2,h/2,p);}
    }
    /** Round transport button: white disc with a dark glyph when focused, like tvOS. */
    static final int PREV=0,BACK10=1,PLAY=2,PAUSE=3,FWD10=4,NEXT=5;
    private final class Button extends View {
        static final int PREV=NowPlaying.PREV,BACK10=NowPlaying.BACK10,PLAY=NowPlaying.PLAY,PAUSE=NowPlaying.PAUSE,FWD10=NowPlaying.FWD10,NEXT=NowPlaying.NEXT;
        int kind;private boolean on=true;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Button(int kind,String label,Runnable action){
            super(activity);this.kind=kind;setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setContentDescription(label);
            setOnClickListener(v->{if(on&&controller!=null){try{action.run();}catch(RuntimeException ignored){}main.postDelayed(NowPlaying.this::bind,250);}});
            setOnFocusChangeListener((v,f)->{invalidate();animate().scaleX(f?1.1f:1f).scaleY(f?1.1f:1f).setDuration(120).start();});
        }
        void enabled(boolean e){if(on!=e){on=e;setAlpha(e?1f:.35f);setFocusable(e);}}
        @Override protected void onDraw(Canvas c){
            float s=Math.min(getWidth(),getHeight()),cx=getWidth()/2f,cy=getHeight()/2f;boolean f=isFocused();
            p.setStyle(Paint.Style.FILL);p.setColor(f?0xFFFFFFFF:kind==PLAY||kind==PAUSE?0x33FFFFFF:0x14FFFFFF);c.drawCircle(cx,cy,s/2,p);
            int ink=f?0xFF111416:WHITE;p.setColor(ink);glyph(c,p,kind,cx,cy,s);
        }
    }
    /** Transport glyphs (shared with the Home mini player). Kinds: Button.PREV … Button.NEXT. */
    static void glyph(Canvas c,Paint p,int kind,float cx,float cy,float s){
            float g=s*.2f;Path path=new Path();p.setStyle(Paint.Style.FILL);
            switch(kind){
                case PLAY:path.moveTo(cx-g*.7f,cy-g);path.lineTo(cx+g,cy);path.lineTo(cx-g*.7f,cy+g);path.close();c.drawPath(path,p);break;
                case PAUSE:{float bw=g*.45f;c.drawRoundRect(cx-g*.85f,cy-g,cx-g*.85f+bw,cy+g,bw/3,bw/3,p);c.drawRoundRect(cx+g*.85f-bw,cy-g,cx+g*.85f,cy+g,bw/3,bw/3,p);break;}
                case PREV:case NEXT:{int d=kind==NEXT?1:-1;float k=g*.85f;path.moveTo(cx-d*k,cy-k);path.lineTo(cx+d*k*.6f,cy);path.lineTo(cx-d*k,cy+k);path.close();c.drawPath(path,p);
                    float bx=cx+d*k*.6f;c.drawRect(Math.min(bx,bx+d*k*.35f),cy-k,Math.max(bx,bx+d*k*.35f),cy+k,p);break;}
                default:{ // ±10: an open arc with an arrowhead and "10"
                    boolean fwd=kind==FWD10;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(s*.06f);p.setStrokeCap(Paint.Cap.ROUND);float r=s*.27f;
                    RectF o=new RectF(cx-r,cy-r,cx+r,cy+r);c.drawArc(o,fwd?-60:240,fwd?300:-300,false,p);
                    p.setStyle(Paint.Style.FILL);float ax=cx+(float)Math.cos(Math.toRadians(fwd?-60:240))*r,ay=cy+(float)Math.sin(Math.toRadians(fwd?-60:240))*r;
                    path.moveTo(ax,ay-s*.09f);path.lineTo(ax+(fwd?1:-1)*s*.1f,ay+s*.02f);path.lineTo(ax-(fwd?1:-1)*s*.02f,ay+s*.08f);path.close();c.drawPath(path,p);
                    p.setTextAlign(Paint.Align.CENTER);p.setTextSize(s*.22f);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));Paint.FontMetrics fm=p.getFontMetrics();c.drawText("10",cx,cy-(fm.ascent+fm.descent)/2,p);
                }
            }
    }
}
