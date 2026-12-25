package dev.shelbyplus.launcher;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import java.util.List;

/**
 * Apple TV-style "Now Playing" for the radio (Mockup M): the station's colour blurred behind, a big logo, name and
 * a LIVE capsule, nothing else. Any key shows the controls for four seconds; OK pauses or plays, ◀ ▶ change
 * station, ▼ shows the favourites, BACK returns Home while the radio keeps playing.
 */
final class RadioNowPlaying {
    private final Activity activity;private final float unit;private Dialog dialog;private Stage stage;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final RadioService.Listener listener=()->{if(stage!=null){stage.refresh();}};
    RadioNowPlaying(Activity activity,float unit){this.activity=activity;this.unit=unit;}
    private int u(float v){return Math.round(v*unit);}
    boolean showing(){return dialog!=null&&dialog.isShowing();}

    void open(){
        if(activity.isFinishing()||RadioService.current()==null)return;
        if(showing()){stage.reveal();return;}
        dialog=new Dialog(activity,android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        stage=new Stage();dialog.setContentView(stage);
        dialog.setOnKeyListener((d,key,e)->{UiSound.key(dialog.getWindow(),e);return stage.key(key,e);});
        dialog.setOnDismissListener(d->{RadioService.unlisten(listener);main.removeCallbacksAndMessages(null);});
        RadioService.listen(listener);dialog.show();stage.requestFocus();stage.reveal();
    }
    void dismiss(){if(dialog!=null)dialog.dismiss();dialog=null;}

    /** A rich colour per station name (used until a logo gives a better one). */
    static int colorFor(String name){
        int[] palette={0xFF0F766E,0xFF1D4ED8,0xFFB45309,0xFFBE123C,0xFF7C3AED,0xFF0891B2,0xFF15803D,0xFFB91C1C,0xFF334155,0xFFC2410C};
        return palette[Math.abs(name.toLowerCase(java.util.Locale.ROOT).hashCode())%palette.length];
    }

    private final class Stage extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private float controls=0,tray=0;private ValueAnimator ca,ta;private boolean trayOn;private int trayIndex;
        private final Runnable hide=()->animateControls(0);
        Stage(){super(activity);setFocusable(true);setFocusableInTouchMode(true);refresh();}
        void refresh(){RadioStations.Station s=RadioService.current();
            setContentDescription(s==null?"Radio":"Radio sedang dimainkan: "+s.name()+(RadioService.pausedForAzan()?", dijeda untuk azan":""));
            if(s==null&&dialog!=null){dismiss();return;}invalidate();}
        void reveal(){animateControls(1);main.removeCallbacks(hide);main.postDelayed(hide,4000);}
        private void animateControls(float to){if(ca!=null)ca.cancel();float from=controls;ca=ValueAnimator.ofFloat(from,to);ca.setDuration(220);ca.addUpdateListener(a->{controls=(float)a.getAnimatedValue();invalidate();});ca.start();}
        private void showTray(boolean on){trayOn=on;if(ta!=null)ta.cancel();float from=tray;ta=ValueAnimator.ofFloat(from,on?1:0);ta.setDuration(260);ta.addUpdateListener(a->{tray=(float)a.getAnimatedValue();invalidate();});ta.start();
            if(on){List<RadioStations.Station> f=RadioFavourites.load(activity);RadioStations.Station s=RadioService.current();trayIndex=0;for(int i=0;i<f.size();i++)if(s!=null&&f.get(i).id().equals(s.id()))trayIndex=i;}}
        boolean key(int key,KeyEvent e){
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return key!=KeyEvent.KEYCODE_BACK&&key!=KeyEvent.KEYCODE_HOME;
            List<RadioStations.Station> favs=RadioFavourites.load(activity);
            if(trayOn){
                switch(key){
                    case KeyEvent.KEYCODE_DPAD_LEFT:trayIndex=Math.max(0,trayIndex-1);invalidate();return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:trayIndex=Math.min(Math.max(0,favs.size()-1),trayIndex+1);invalidate();return true;
                    case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:if(trayIndex<favs.size())RadioService.play(activity,favs.get(trayIndex));showTray(false);return true;
                    case KeyEvent.KEYCODE_DPAD_UP:case KeyEvent.KEYCODE_BACK:showTray(false);return true;
                    default:return false;
                }
            }
            switch(key){
                case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:RadioService.toggle(activity);reveal();return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:case KeyEvent.KEYCODE_MEDIA_NEXT:RadioService.next(activity,1);reveal();return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:case KeyEvent.KEYCODE_MEDIA_PREVIOUS:RadioService.next(activity,-1);reveal();return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:if(!favs.isEmpty())showTray(true);else reveal();return true;
                case KeyEvent.KEYCODE_DPAD_UP:reveal();return true;
                case KeyEvent.KEYCODE_MEDIA_STOP:RadioService.stop(activity);return true;
                case KeyEvent.KEYCODE_BACK:dismiss();return true;
                default:return false;
            }
        }
        @Override protected void onDraw(Canvas c){
            RadioStations.Station s=RadioService.current();if(s==null)return;
            float W=getWidth(),H=getHeight();
            Bitmap logo=RadioDirectory.logo(s.favicon(),this::invalidate);
            int tint=logo!=null?MacDock.tileColor(logo):colorFor(s.name());if(logo!=null)RadioService.artwork(logo);
            // Background: the station colour, softly lit from behind the logo and falling to near black.
            p.setShader(null);p.setColor(0xFF03080A);c.drawRect(0,0,W,H,p);
            p.setShader(new RadialGradient(W*.30f,H*.46f,W*.75f,new int[]{mix(tint,0xFFFFFFFF,.05f),mix(tint,0xFF000000,.45f),mix(tint,0xFF000000,.82f),0xFF020507},new float[]{0,.35f,.7f,1},Shader.TileMode.CLAMP));c.drawRect(0,0,W,H,p);
            p.setShader(new LinearGradient(0,H*.6f,0,H,0x00000000,0x8C000000,Shader.TileMode.CLAMP));c.drawRect(0,0,W,H,p);p.setShader(null);
            // Layout: logo left, text right; both lift a little when the favourites tray is up.
            float lift=tray*H*.14f,size=H*(.46f-tray*.09f),lx=W*.13f,ly=(H-size)/2-H*.02f-lift;
            RectF art=new RectF(lx,ly,lx+size,ly+size);float r=size*.06f;
            p.setColor(0x73000000);p.setShadowLayer(u(40),0,u(24),0x99000000);c.drawRoundRect(art,r,r,p);p.clearShadowLayer();
            if(logo!=null){p.setColor(0xFFFFFFFF);c.drawRoundRect(art,r,r,p);float sc=Math.min((size*.84f)/logo.getWidth(),(size*.84f)/logo.getHeight());float w=logo.getWidth()*sc,h=logo.getHeight()*sc;
                c.save();android.graphics.Path clip=new android.graphics.Path();clip.addRoundRect(art,r,r,android.graphics.Path.Direction.CW);c.clipPath(clip);
                c.drawBitmap(logo,null,new RectF(art.centerX()-w/2,art.centerY()-h/2,art.centerX()+w/2,art.centerY()+h/2),p);c.restore();}
            else{p.setShader(new LinearGradient(art.left,art.top,art.right,art.bottom,mix(tint,0xFFFFFFFF,.25f),mix(tint,0xFF000000,.35f),Shader.TileMode.CLAMP));c.drawRoundRect(art,r,r,p);p.setShader(null);
                p.setColor(0xFFFFFFFF);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));fit(s.name(),size*.8f,size*.16f);c.drawText(s.name(),art.centerX(),art.centerY()+p.getTextSize()*.35f,p);}
            float tx=art.right+W*.045f,maxW=W*.9f-tx,cy=art.centerY();
            p.setTextAlign(Paint.Align.LEFT);p.setColor(0xFFFFFFFF);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));fit(s.name(),maxW,u(56));
            c.drawText(TextUtils.ellipsize(s.name(),new android.text.TextPaint(p),maxW,TextUtils.TruncateAt.END).toString(),tx,cy-u(10),p);
            p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));p.setTextSize(u(24));p.setColor(0xCCFFFFFF);
            String sub=s.subtitle().isEmpty()?"Radio Malaysia":s.subtitle();c.drawText(TextUtils.ellipsize(sub,new android.text.TextPaint(p),maxW,TextUtils.TruncateAt.END).toString(),tx,cy+u(26),p);
            // Capsule: LIVE, or what is happening instead.
            String cap=RadioService.pausedForAzan()?"DIJEDA UNTUK AZAN":!RadioService.error().isEmpty()?RadioService.error().toUpperCase(java.util.Locale.ROOT):RadioService.buffering()?"MENYAMBUNG…":RadioService.playing()?"LIVE":"DIJEDA";
            p.setTextSize(u(15));p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));p.setLetterSpacing(.08f);
            float cw=p.measureText(cap)+u(cap.equals("LIVE")?44:28),ch=u(32),cxp=tx,cyp=cy+u(48);
            p.setColor(0x26FFFFFF);c.drawRoundRect(cxp,cyp,cxp+cw,cyp+ch,ch/2,ch/2,p);
            float textX=cxp+u(14);if(cap.equals("LIVE")){p.setColor(0xFFEF4444);c.drawCircle(cxp+u(18),cyp+ch/2,u(5),p);textX=cxp+u(30);}
            p.setColor(RadioService.pausedForAzan()?0xFFFDE68A:0xFFFFFFFF);c.drawText(cap,textX,cyp+ch/2+u(5),p);p.setLetterSpacing(0);
            // Controls (only for a few seconds after a key press).
            if(controls>0.01f&&tray<0.5f){
                int a=(int)(255*controls);float by=H*.80f,cx=W/2,br=u(42);
                p.setAlpha(a);p.setColor((a<<24)|0xF2F2F2);c.drawCircle(cx,by,br,p);
                drawGlyph(c,RadioService.playing()||RadioService.buffering()?NowPlaying.PAUSE:NowPlaying.PLAY,cx,by,br*.7f,(a<<24)|0x0B0E10);
                drawGlyph(c,NowPlaying.PREV,cx-u(104),by,u(30),(a<<24)|0xFFFFFF);drawGlyph(c,NowPlaying.NEXT,cx+u(104),by,u(30),(a<<24)|0xFFFFFF);
                float ly2=H*.88f,l=W*.13f,rr=W*.87f;p.setColor(((int)(a*.25f)<<24)|0xFFFFFF);c.drawRoundRect(l,ly2-u(2),rr,ly2+u(2),u(2),u(2),p);
                p.setColor((a<<24)|0xFFFFFF);c.drawCircle(rr,ly2,u(7),p);
                p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));p.setTextSize(u(17));p.setColor(((int)(a*.7f)<<24)|0xFFFFFF);p.setTextAlign(Paint.Align.LEFT);c.drawText("Siaran langsung",l,ly2+u(32),p);
                p.setTextAlign(Paint.Align.RIGHT);c.drawText("●  LIVE",rr,ly2+u(32),p);p.setTextAlign(Paint.Align.LEFT);
            }
            // Favourites tray (▼).
            if(tray>0.01f){
                List<RadioStations.Station> favs=RadioFavourites.load(activity);int a=(int)(255*tray);
                p.setShader(new LinearGradient(0,H*.62f,0,H,0x00000000,(int)(0xBF*tray)<<24,Shader.TileMode.CLAMP));c.drawRect(0,H*.62f,W,H,p);p.setShader(null);
                float tw=W*.12f,th=tw*.6f,gap=W*.016f,x=W*.13f,y=H-th-H*.11f+(1-tray)*H*.2f;
                for(int i=0;i<favs.size();i++){RadioStations.Station f=favs.get(i);boolean on=i==trayIndex;RectF t=new RectF(x,y,x+tw,y+th);
                    if(on){float g=tw*.06f;t.inset(-g,-g*.6f);}
                    Bitmap fl=RadioDirectory.logo(f.favicon(),this::invalidate);
                    p.setColor(fl!=null?(a<<24)|0xFFFFFF:(a<<24)|(colorFor(f.name())&0xFFFFFF));c.drawRoundRect(t,u(14),u(14),p);
                    if(fl!=null){float sc=Math.min(t.width()*.8f/fl.getWidth(),t.height()*.8f/fl.getHeight());float w=fl.getWidth()*sc,h=fl.getHeight()*sc;p.setAlpha(a);c.drawBitmap(fl,null,new RectF(t.centerX()-w/2,t.centerY()-h/2,t.centerX()+w/2,t.centerY()+h/2),p);}
                    else{p.setColor((a<<24)|0xFFFFFF);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));p.setTextSize(u(18));c.drawText(RadioStations.initials(f.name()),t.centerX(),t.centerY()+u(7),p);}
                    if(on){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u(3));p.setColor((a<<24)|0xFFFFFF);c.drawRoundRect(t,u(14),u(14),p);p.setStyle(Paint.Style.FILL);}
                    p.setTextAlign(Paint.Align.LEFT);p.setTypeface(Fonts.of(on?"sans-serif-medium":"sans-serif",Typeface.NORMAL));p.setTextSize(u(15));p.setColor(((int)(a*(on?1f:.75f))<<24)|0xFFFFFF);
                    c.drawText(TextUtils.ellipsize(f.name(),new android.text.TextPaint(p),tw,TextUtils.TruncateAt.END).toString(),x,y+th+u(on?30:24),p);
                    x+=tw+gap;if(x>W*.9f)break;}
            }
        }
        private void fit(String text,float maxW,float start){float s=start;p.setTextSize(s);while(s>u(12)&&p.measureText(text)>maxW){s*=.92f;p.setTextSize(s);}}
        private void drawGlyph(Canvas c,int kind,float cx,float cy,float size,int color){p.setColor(color);NowPlaying.glyph(c,p,kind,cx,cy,size);}
    }
    private static int mix(int a,int b,float k){int r=(int)(((a>>16)&255)*(1-k)+((b>>16)&255)*k),g=(int)(((a>>8)&255)*(1-k)+((b>>8)&255)*k),bl=(int)((a&255)*(1-k)+(b&255)*k);return 0xFF000000|(r<<16)|(g<<8)|bl;}
}
