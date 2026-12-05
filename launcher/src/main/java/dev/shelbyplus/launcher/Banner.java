package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayDeque;

/**
 * macOS-style notification: a dark glass banner that slides in at the top right over any app (overlay permission,
 * granted once through ADB Tools), stays 8 seconds, then slides out. Without the permission it falls back to a toast.
 */
final class Banner {
    private Banner(){}
    record Note(String eyebrow,String title,String subtitle,String badge,int badgeColor) {}
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ArrayDeque<Note> QUEUE=new ArrayDeque<>();
    private static boolean showing;
    static final int TEAM=0xFF2A5BD7,PRAYER=0xFFF0A020;

    static void show(Context context,Note note){
        Context app=context.getApplicationContext();
        MAIN.post(()->{QUEUE.add(note);if(!showing)next(app);});
    }
    private static void next(Context app){
        Note note=QUEUE.poll();if(note==null){showing=false;return;}
        if(!Settings.canDrawOverlays(app)){showing=false;Toast.makeText(app,(note.eyebrow().isEmpty()?"":note.eyebrow()+"  ·  ")+note.title()+(note.subtitle().isEmpty()?"":"  ·  "+note.subtitle()),Toast.LENGTH_LONG).show();next(app);return;}
        WindowManager wm=(WindowManager)app.getSystemService(Context.WINDOW_SERVICE);if(wm==null){showing=false;return;}
        DisplayMetrics dm=app.getResources().getDisplayMetrics();float unit=Math.min(Math.max(dm.widthPixels,dm.heightPixels)/1280f,Math.min(dm.widthPixels,dm.heightPixels)/720f);
        View view=build(app,note,unit);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(Math.round(360*unit),WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.END;lp.x=Math.round(28*unit);lp.y=Math.round(28*unit);
        try{wm.addView(view,lp);}catch(RuntimeException e){showing=false;Toast.makeText(app,note.title(),Toast.LENGTH_LONG).show();next(app);return;}
        showing=true;float away=420*unit;view.setTranslationX(away);view.setAlpha(0f);
        Motion.run(view,0,360,new android.view.animation.DecelerateInterpolator(2f),t->{view.setTranslationX(away*(1-t));view.setAlpha(t);},null);
        MAIN.postDelayed(()->Motion.run(view,0,280,new android.view.animation.AccelerateInterpolator(1.5f),t->{view.setTranslationX(away*t);view.setAlpha(1-t);},
            ()->{try{wm.removeView(view);}catch(RuntimeException ignored){}MAIN.postDelayed(()->next(app),250);}),8000);
    }
    private static View build(Context c,Note note,float unit){
        LinearLayout box=new LinearLayout(c);box.setOrientation(LinearLayout.HORIZONTAL);box.setGravity(Gravity.CENTER_VERTICAL);int p=Math.round(16*unit);box.setPadding(p,Math.round(14*unit),p,Math.round(14*unit));
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(18*unit);bg.setColor(0xE61C2224);bg.setStroke(Math.max(1,Math.round(unit)),0x33FFFFFF);box.setBackground(bg);
        View badge=new View(c){final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(Canvas k){
            float s=getWidth();paint.setColor(note.badgeColor());k.drawRoundRect(0,0,s,s,s*.26f,s*.26f,paint);paint.setColor(0xFFFFFFFF);paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));paint.setTextSize(s*(note.badge().length()>2?.3f:.42f));Paint.FontMetrics fm=paint.getFontMetrics();k.drawText(note.badge(),s/2,s/2-(fm.ascent+fm.descent)/2,paint);}};
        int b=Math.round(42*unit);box.addView(badge,new LinearLayout.LayoutParams(b,b));
        LinearLayout col=new LinearLayout(c);col.setOrientation(LinearLayout.VERTICAL);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=Math.round(14*unit);box.addView(col,cp);
        if(!note.eyebrow().isEmpty())col.addView(text(c,note.eyebrow(),11*unit,0xFFD0F590,"sans-serif-medium"));
        TextView title=text(c,note.title(),(note.eyebrow().isEmpty()?16:20)*unit,0xFFFFFFFF,"sans-serif-medium");col.addView(title);
        if(!note.subtitle().isEmpty()){TextView sub=text(c,note.subtitle(),13*unit,0xBFFFFFFF,"sans-serif");LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=Math.round(3*unit);col.addView(sub,sp);}
        return box;
    }
    private static TextView text(Context c,String s,float px,int color,String family){
        TextView t=new TextView(c);t.setText(s);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px);t.setTextColor(color);t.setTypeface(Typeface.create(family,Typeface.NORMAL));t.setIncludeFontPadding(false);t.setMaxLines(2);return t;
    }
}
