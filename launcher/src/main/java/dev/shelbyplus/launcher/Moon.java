package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.time.Instant;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;

/**
 * The moon on the night wallpapers (Pantai, Masjid, Bandar): placed in the open sky between the widgets and the
 * dock, and shaped by today's Hijri day: a thin crescent on the 1st, half on the 7th, full on the 14th–15th,
 * waning after. The pictures carry only its glow; the disc is drawn here, on the decoded bitmap.
 */
final class Moon {
    private Moon(){}
    /** Where the moon sits in a 1920×1080 scene, and its radius; null for scenes without one. */
    static float[] spot(String scene){
        if(HomeScene.PANTAI.equals(scene))return new float[]{1460,548,40};
        if(HomeScene.MASJID.equals(scene))return new float[]{1720,520,38};
        if(HomeScene.BANDAR.equals(scene))return new float[]{1250,520,36};
        return null;
    }
    /** Lit share of the disc for a Hijri day (1–30): 0 new, 1 full. Pure, tested. */
    static float illumination(int day){
        double age=Math.max(0,Math.min(29.53,day-0.5));
        return (float)((1-Math.cos(2*Math.PI*age/29.53))/2);
    }
    static boolean waxing(int day){return day<=15;}

    /** Today's Hijri day from the JAKIM timetable, else the Umm al-Qura calendar. */
    static int today(Context c){
        long now=System.currentTimeMillis();
        try{PrayerTimes.Day d=PrayerTimes.today(Prayers.days(c),now);Hijri.Date h=d==null?null:Hijri.parse(d.hijri());if(h!=null)return h.day();}catch(RuntimeException ignored){}
        try{return HijrahDate.from(Instant.ofEpochMilli(now).atZone(PrayerTimes.ZONE).toLocalDate()).get(ChronoField.DAY_OF_MONTH);}catch(RuntimeException e){return 14;}
    }

    /** Returns {@code b} (or a mutable copy) with the moon drawn for {@code scene}; untouched for other scenes. */
    static Bitmap onto(Bitmap b,String scene,int day){
        float[] s=spot(scene);if(b==null||s==null)return b;
        Bitmap out=b.isMutable()?b:b.copy(Bitmap.Config.ARGB_8888,true);if(out==null)return b;
        float k=out.getWidth()/1920f;
        draw(new Canvas(out),s[0]*k,s[1]*k,s[2]*k,illumination(day),waxing(day));
        return out;
    }
    /** The disc: a faint earthshine circle, then the lit part bounded by the limb and the terminator. */
    static void draw(Canvas c,float cx,float cy,float r,float lit,boolean waxing){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x1CDCE6FF);c.drawCircle(cx,cy,r,p);
        if(lit<=0.01f)return;
        p.setColor(0xFFEEF1F6);
        if(lit>=0.99f){c.drawCircle(cx,cy,r,p);return;}
        // Limb: the half on the lit side. Terminator: an ellipse whose half-width shrinks to 0 at half moon.
        float t=Math.abs(1-2*lit)*r;int side=waxing?1:-1;
        Path path=new Path();
        RectF limb=new RectF(cx-r,cy-r,cx+r,cy+r);
        path.arcTo(limb,-90,180*side,false);              // top → bottom around the lit side
        RectF term=new RectF(cx-t,cy-r,cx+t,cy+r);
        boolean gibbous=lit>0.5f;
        path.arcTo(term,90,(gibbous?180:-180)*side,false); // bottom → top along the terminator
        path.close();
        c.drawPath(path,p);
    }
}
