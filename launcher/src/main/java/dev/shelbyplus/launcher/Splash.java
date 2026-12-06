package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;

/**
 * Boot splash: when the TV has just started, "shelby+" glows in the middle of a dark screen while a thin bar
 * fills, then the logo grows and fades away into Home. About 1.6 seconds; only once per boot.
 */
final class Splash extends View {
    private static boolean shown;
    private final float unit;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress,logo;

    /** First Home after the TV started (under 3 minutes of uptime), once per process. {@code force} for checks. */
    static boolean due(boolean force){
        if(force)return true;
        if(shown)return false;
        return SystemClock.elapsedRealtime()<180_000;
    }

    Splash(Context c,float unit){super(c);this.unit=unit;setWillNotDraw(false);setClickable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    private float u(float v){return v*unit;}

    /** Plays over {@code parent} and removes itself; {@code done} runs once Home is visible. */
    void play(ViewGroup parent,boolean reducedMotion,Runnable done){
        shown=true;
        parent.addView(this,new ViewGroup.LayoutParams(-1,-1));
        if(reducedMotion){progress=1;logo=1;invalidate();postDelayed(()->finish(parent,done),700);return;}
        Motion.run(this,0,420,new DecelerateInterpolator(),t->{logo=t;invalidate();},null);
        Motion.run(this,250,1050,new PathInterpolator(.4f,0,.2f,1),t->{progress=t;invalidate();},()->
            Motion.run(this,80,520,new PathInterpolator(.4f,0,.2f,1),t->{setAlpha(1-t);setScaleX(1+.12f*t);setScaleY(1+.12f*t);},()->finish(parent,done)));
    }
    private void finish(ViewGroup parent,Runnable done){parent.removeView(this);if(done!=null)done.run();}

    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2-u(10);
        c.drawColor(0xFF0B0F12);
        int accent=Accent.color;
        // Soft glow behind the logo.
        paint.setShader(new RadialGradient(cx,cy,u(320),new int[]{(accent&0x00FFFFFF)|((int)(0x30*logo)<<24),0x000B0F12},null,Shader.TileMode.CLAMP));
        c.drawCircle(cx,cy,u(320),paint);paint.setShader(null);
        // Logo: "shelby" in white, "+" in the accent.
        text.setTextSize(u(84));text.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));text.setLetterSpacing(-.03f);
        String a="shelby",b="+";float wa=text.measureText(a),wb=text.measureText(b),x=cx-(wa+wb)/2;
        Paint.FontMetrics fm=text.getFontMetrics();float base=cy-(fm.ascent+fm.descent)/2+u(14)*(1-logo);
        int alpha=Math.round(255*logo);
        text.setColor(0xFFF2F4F3);text.setAlpha(alpha);c.drawText(a,x,base,text);
        text.setColor(accent);text.setAlpha(alpha);c.drawText(b,x+wa,base,text);
        // Thin progress bar.
        float bw=u(180),bh=u(4),by=cy+u(92),bx=cx-bw/2;
        paint.setColor(0x1FFFFFFF);paint.setAlpha(Math.round(0x1F*logo));c.drawRoundRect(bx,by,bx+bw,by+bh,bh/2,bh/2,paint);
        paint.setColor(accent);paint.setAlpha(alpha);c.drawRoundRect(bx,by,bx+Math.max(bh,bw*progress),by+bh,bh/2,bh/2,paint);
    }
}
