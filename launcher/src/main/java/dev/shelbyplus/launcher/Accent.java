package dev.shelbyplus.launcher;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * The highlight colour (next prayer, countdowns, switches, live match). Lime by default; with "ikut wallpaper"
 * it follows the wallpaper: Bukit lime, Gunung ice blue, Gurun orange, a picture of your own its own soft hue.
 */
final class Accent {
    private Accent(){}
    static final int LIME=0xFFD0F590,ICE=0xFF8EC5FF,SAND=0xFFFFB36B,MINT=0xFF9EE6C8,PEACH=0xFFFFB39A,ROSE=0xFFF2A9C8,AMBER=0xFFFFD27A;
    static volatile int color=LIME;
    private static boolean loaded;
    private static final List<WeakReference<TextView>> TEXTS=new ArrayList<>();

    static void load(Context c){if(!loaded){loaded=true;color=c.getSharedPreferences("accent",Context.MODE_PRIVATE).getInt("color",LIME);}}
    /** Text that should follow the accent from now on. */
    static <T extends TextView> T tint(T t){t.setTextColor(color);synchronized(TEXTS){TEXTS.add(new WeakReference<>(t));}return t;}
    /** Stops following (e.g. a status line that turns grey when the match ends). */
    static void untint(TextView t){synchronized(TEXTS){TEXTS.removeIf(r->r.get()==null||r.get()==t);}}
    /** New accent: saved, applied to registered text, and every view under {@code root} redrawn. */
    static boolean set(Context c,int next,View root){
        loaded=true;if(next==color)return false;color=next;
        c.getSharedPreferences("accent",Context.MODE_PRIVATE).edit().putInt("color",next).apply();
        synchronized(TEXTS){TEXTS.removeIf(r->r.get()==null);for(WeakReference<TextView> r:TEXTS){TextView t=r.get();if(t!=null)t.setTextColor(next);}}
        if(root!=null)invalidateAll(root);
        return true;
    }
    private static void invalidateAll(View v){v.invalidate();if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)invalidateAll(g.getChildAt(i));}
    /** "#RRGGBB" for Html.fromHtml. */
    static String hex(){return String.format(java.util.Locale.ROOT,"#%06X",color&0xFFFFFF);}
    /** Same colour with a new alpha. */
    static int alpha(int a){return (color&0x00FFFFFF)|((a&255)<<24);}

    /** Built-in scenes have a hand-picked accent; a picture of your own gets one from its pixels. */
    static int forScene(String scene,int[] pixels){
        if(scene==null||scene.equals("none")||scene.equals(HomeScene.BUKIT))return LIME;
        if(scene.equals(HomeScene.GUNUNG))return ICE;
        if(scene.equals(HomeScene.GURUN))return SAND;
        if(scene.equals(HomeScene.HUTAN))return MINT;
        if(scene.equals(HomeScene.SAWAH))return PEACH;
        if(scene.equals(HomeScene.MASJID))return ROSE;
        if(scene.equals(HomeScene.PANTAI))return ICE;
        if(scene.equals(HomeScene.BANDAR))return AMBER;
        return pixels==null?LIME:fromPixels(pixels);
    }
    /**
     * The picture's most colourful hue (pixels weighted by saturation), as a soft, bright pastel that always
     * reads on the dark UI. Grey pictures keep lime. Pure, tested.
     */
    static int fromPixels(int[] px){
        double sx=0,sy=0,weight=0;
        for(int p:px){
            float r=((p>>16)&255)/255f,g=((p>>8)&255)/255f,b=(p&255)/255f;
            float max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),d=max-min;
            if(max<.12f||d<.08f)continue;
            float s=d/max,h;
            if(max==r)h=60*(((g-b)/d)%6);else if(max==g)h=60*((b-r)/d+2);else h=60*((r-g)/d+4);
            if(h<0)h+=360;
            double w=s*s*max;sx+=Math.cos(Math.toRadians(h))*w;sy+=Math.sin(Math.toRadians(h))*w;weight+=w;
        }
        if(px.length==0||weight<px.length*.004)return LIME;
        double hue=Math.toDegrees(Math.atan2(sy,sx));if(hue<0)hue+=360;
        return hsv((float)hue%360,.42f,.97f);
    }
    static int hsv(float h,float s,float v){
        float c=v*s,x=c*(1-Math.abs((h/60f)%2-1)),m=v-c;float r,g,b;
        if(h<60){r=c;g=x;b=0;}else if(h<120){r=x;g=c;b=0;}else if(h<180){r=0;g=c;b=x;}else if(h<240){r=0;g=x;b=c;}else if(h<300){r=x;g=0;b=c;}else{r=c;g=0;b=x;}
        return 0xFF000000|(Math.round((r+m)*255)<<16)|(Math.round((g+m)*255)<<8)|Math.round((b+m)*255);
    }
}
