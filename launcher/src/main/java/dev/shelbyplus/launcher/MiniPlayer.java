package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.PendingIntent;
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
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/**
 * Home's small "Sedang dimainkan" beside the dock: artwork, title, who is playing and a thin progress line.
 * Focus it (LEFT from the first dock icon) and ⏮ ⏯ ⏭ appear in place; hold OK on ⏯ to open the app.
 * Hidden when nothing plays.
 */
final class MiniPlayer extends LinearLayout {
    private final Activity activity;private final float unit;private final Handler main=new Handler(Looper.getMainLooper());
    private MediaController controller;
    private final Art art;private final TextView title,subtitle;private final LinearLayout controls;
    private final Btn prev,play,next;private float progress;private Runnable onShown;
    private final MediaController.Callback callback=new MediaController.Callback(){
        @Override public void onPlaybackStateChanged(PlaybackState s){main.post(MiniPlayer.this::bind);}
        @Override public void onMetadataChanged(MediaMetadata m){main.post(MiniPlayer.this::bind);}
        @Override public void onSessionDestroyed(){main.post(MiniPlayer.this::refresh);}
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions=list->main.post(this::refresh);
    private final Runnable tick=new Runnable(){@Override public void run(){if(!isAttachedToWindow())return;if(controller==null&&NowPlaying.demo!=null)refresh();bindProgress();main.postDelayed(this,1000);}};

    MiniPlayer(Activity activity,float unit){
        super(activity);this.activity=activity;this.unit=unit;art=new Art();setOrientation(VERTICAL);setWillNotDraw(false);setPadding(u(8),u(8),u(14),u(8));
        setClipChildren(false);setFocusable(true);setFocusableInTouchMode(true);
        LinearLayout head=new LinearLayout(activity);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(art,new LayoutParams(u(38),u(38)));
        LinearLayout col=new LinearLayout(activity);col.setOrientation(VERTICAL);info=col;this.head=head;
        title=text(12.5f,0xFFF2F4F3,true);subtitle=text(9.5f,0xFF9FB0BB,false);col.addView(title);LayoutParams sp=new LayoutParams(-1,-2);sp.topMargin=u(3);col.addView(subtitle,sp);
        LayoutParams cp=new LayoutParams(0,-2,1);cp.leftMargin=u(10);head.addView(col,cp);
        addView(head,new LayoutParams(-1,-2));
        controls=new LinearLayout(activity);controls.setGravity(Gravity.CENTER);controls.setVisibility(GONE);
        prev=new Btn(NowPlaying.PREV,"Sebelumnya");play=new Btn(NowPlaying.PLAY,"Main");next=new Btn(NowPlaying.NEXT,"Seterusnya");
        for(Btn b:new Btn[]{prev,play,next}){int s=b==play?u(34):u(30);LayoutParams lp=new LayoutParams(s,s);lp.leftMargin=b==prev?0:u(12);controls.addView(b,lp);}
        LayoutParams clp=new LayoutParams(-1,-2);clp.topMargin=u(8);addView(controls,clp);
        setVisibility(GONE);
    }
    private int u(float v){return Math.round(v*unit);}
    private LinearLayout info,head;private boolean wide;
    /**
     * Desktop "Sedang main" widget (Mockup Z5-3): one wide row, bigger art, a "SEDANG MAIN" eyebrow and the
     * ⏮ ⏯ ⏭ buttons always showing on the right. It still appears only while something plays.
     */
    void wide(float scale){
        wide=true;setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(u(10*scale),u(9*scale),u(12*scale),u(9*scale));
        art.setLayoutParams(new LayoutParams(u(46*scale),u(46*scale)));
        TextView eyebrow=text(8.5f*scale,0xFFB8C4CE,true);eyebrow.setLetterSpacing(.12f);eyebrow.setText("SEDANG MAIN");
        LayoutParams ep=new LayoutParams(-1,-2);ep.bottomMargin=u(4*scale);info.addView(eyebrow,0,ep);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(14*scale));subtitle.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(10*scale));
        removeView(controls);controls.setVisibility(VISIBLE);
        for(int i=0;i<controls.getChildCount();i++){View b=controls.getChildAt(i);int sz=b==play?u(30*scale):u(26*scale);LayoutParams lp=new LayoutParams(sz,sz);lp.leftMargin=i==0?0:u(8*scale);b.setLayoutParams(lp);}
        LayoutParams hp=new LayoutParams(0,-2,1);head.setLayoutParams(hp);
        LayoutParams cl=new LayoutParams(-2,-2);cl.leftMargin=u(8*scale);addView(controls,cl);
    }
    /** Runs whenever the player appears or goes away (so the dock can relink focus). */
    void onShown(Runnable r){onShown=r;}
    private Runnable toDock;
    /** RIGHT from ⏭ goes back to the dock. */
    void toDock(Runnable r){toDock=r;}
    View focusTarget(){return play;}

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        try{MediaSessionManager m=activity.getSystemService(MediaSessionManager.class);if(m!=null)m.addOnActiveSessionsChangedListener(sessions,new android.content.ComponentName(activity,MediaWatcher.class),main);}catch(RuntimeException ignored){}
        RadioService.listen(radio);refresh();main.post(tick);
    }
    private final RadioService.Listener radio=this::refresh; // our own radio shows without listener access
    @Override protected void onDetachedFromWindow(){
        super.onDetachedFromWindow();main.removeCallbacksAndMessages(null);RadioService.unlisten(radio);
        try{MediaSessionManager m=activity.getSystemService(MediaSessionManager.class);if(m!=null)m.removeOnActiveSessionsChangedListener(sessions);}catch(RuntimeException ignored){}
        if(controller!=null)try{controller.unregisterCallback(callback);}catch(RuntimeException ignored){}controller=null;
    }
    void refresh(){
        MediaController pick=NowPlaying.pick(activity);
        if(controller!=null&&(pick==null||!pick.getSessionToken().equals(controller.getSessionToken()))){try{controller.unregisterCallback(callback);}catch(RuntimeException ignored){}controller=null;}
        if(pick!=null&&controller==null){controller=pick;try{controller.registerCallback(callback,main);}catch(RuntimeException ignored){}}
        int want=controller!=null?VISIBLE:GONE;
        if(getVisibility()!=want){setVisibility(want);if(onShown!=null)onShown.run();}
        if(controller!=null)bind();
    }
    /** Collapsed, the player itself takes focus, opens the buttons and hands focus to ⏯. */
    @Override protected void onFocusChanged(boolean gain,int dir,android.graphics.Rect previous){
        super.onFocusChanged(gain,dir,previous);
        if(gain){expand(true);setFocusable(false);play.requestFocus();}
    }
    @Override public void clearChildFocus(View child){super.clearChildFocus(child);post(()->{if(!hasFocus()){expand(false);setFocusable(true);}});}
    private void expand(boolean on){if(wide)return;int v=on?VISIBLE:GONE;if(controls.getVisibility()!=v){controls.setVisibility(v);invalidate();}}

    private void bind(){
        MediaController c=controller;if(c==null)return;MediaMetadata m=c.getMetadata();PlaybackState s=c.getPlaybackState();
        String app=appName(c.getPackageName()),t=NowPlaying.titleOf(m);
        title.setText(t.isEmpty()?app:t);
        String artist="";if(m!=null){CharSequence a=m.getText(MediaMetadata.METADATA_KEY_ARTIST);if(a==null||a.length()==0)a=m.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);artist=a==null?"":a.toString();}
        subtitle.setText(artist.isEmpty()?app:artist+" · "+app);
        Bitmap b=null;if(m!=null){b=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);if(b==null)b=m.getBitmap(MediaMetadata.METADATA_KEY_ART);if(b==null)b=m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);}
        art.bitmap=b;art.letter=app;art.invalidate();
        boolean on=NowPlaying.playing(s);play.kind=on?NowPlaying.PAUSE:NowPlaying.PLAY;play.setContentDescription(on?"Jeda":"Main");play.invalidate();
        long actions=s==null?0:s.getActions();
        prev.setAlpha(actions==0||(actions&PlaybackState.ACTION_SKIP_TO_PREVIOUS)!=0?1f:.35f);next.setAlpha(actions==0||(actions&PlaybackState.ACTION_SKIP_TO_NEXT)!=0?1f:.35f);
        setContentDescription("Sedang dimainkan: "+(t.isEmpty()?app:t)+(artist.isEmpty()?"":", "+artist)+", "+app);
        bindProgress();
    }
    private void bindProgress(){
        MediaController c=controller;if(c==null)return;
        long d=c.getMetadata()==null?0:c.getMetadata().getLong(MediaMetadata.METADATA_KEY_DURATION),p=NowPlaying.position(c.getPlaybackState());
        float f=d>0&&p>=0?Math.min(1f,p/(float)d):0;if(f!=progress){progress=f;invalidate();}
    }
    private void act(int kind){
        if(controller==null)return;MediaController.TransportControls t=controller.getTransportControls();
        try{if(kind==NowPlaying.PREV)t.skipToPrevious();else if(kind==NowPlaying.NEXT)t.skipToNext();else if(NowPlaying.playing(controller.getPlaybackState()))t.pause();else t.play();}catch(RuntimeException ignored){}
        main.postDelayed(this::bind,250);
    }
    private void open(){
        if(controller==null)return;PendingIntent pi=controller.getSessionActivity();
        if(pi!=null)try{pi.send();return;}catch(PendingIntent.CanceledException ignored){}
        AppsCatalog.launch(activity,controller.getPackageName());
    }
    private String appName(String pkg){try{android.content.pm.PackageManager pm=activity.getPackageManager();return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();}catch(Exception e){return pkg;}}
    private TextView text(float px,int color,boolean bold){TextView t=new TextView(activity);t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTypeface(Fonts.of(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);t.setMaxLines(1);t.setEllipsize(TextUtils.TruncateAt.END);t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}

    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),r=u(17);RectF box=new RectF(0,0,w,h);
        Glass.paint(c,this,box,r,hasFocus()?0x59263038:0x47141A22,0,0);Glass.liquid(c,box,r,Math.max(1,u(1)),hasFocus());
        if(progress>0){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Accent.color);c.save();Path clip=new Path();clip.addRoundRect(box,r,r,Path.Direction.CW);c.clipPath(clip);c.drawRect(0,h-u(2.5f),w*progress,h,p);c.restore();}
    }
    private final class Art extends View {
        Bitmap bitmap;String letter="";final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Art(){super(activity);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=u(8);Path clip=new Path();clip.addRoundRect(new RectF(0,0,w,h),r,r,Path.Direction.CW);c.save();c.clipPath(clip);
            if(bitmap!=null){float s=Math.max(w/bitmap.getWidth(),h/bitmap.getHeight()),bw=bitmap.getWidth()*s,bh=bitmap.getHeight()*s;c.drawBitmap(bitmap,null,new RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2),p);}
            else{p.setColor(0xFF2C2C2E);c.drawRect(0,0,w,h,p);p.setColor(0xFFF2F4F3);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(h*.45f);String l=letter.isEmpty()?"♪":letter.substring(0,1).toUpperCase(Locale.ROOT);Paint.FontMetrics fm=p.getFontMetrics();c.drawText(l,w/2,h/2-(fm.ascent+fm.descent)/2,p);}
            c.restore();
        }
    }
    private final class Btn extends View {
        int kind;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Btn(int kind,String label){
            super(activity);this.kind=kind;setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setContentDescription(label);
            setOnClickListener(v->act(this.kind==NowPlaying.PAUSE?NowPlaying.PLAY:this.kind));
            if(kind==NowPlaying.PLAY)setOnLongClickListener(v->{open();return true;});
            setOnFocusChangeListener((v,f)->{invalidate();MiniPlayer.this.invalidate();});
            setOnKeyListener((v,k,e)->{
                if(e.getAction()!=android.view.KeyEvent.ACTION_DOWN)return false;
                if(k==android.view.KeyEvent.KEYCODE_DPAD_RIGHT&&this==next&&toDock!=null){toDock.run();return true;}
                if(k==android.view.KeyEvent.KEYCODE_DPAD_DOWN)return true;
                return false;
            });
        }
        @Override protected void onDraw(Canvas c){
            float s=Math.min(getWidth(),getHeight()),cx=getWidth()/2f,cy=getHeight()/2f;boolean f=isFocused();
            p.setStyle(Paint.Style.FILL);p.setColor(f?0xFFFFFFFF:0x1FFFFFFF);c.drawCircle(cx,cy,s/2,p);
            p.setColor(f?0xFF111416:0xFFF2F4F3);NowPlaying.glyph(c,p,kind,cx,cy,s);
        }
    }
}
