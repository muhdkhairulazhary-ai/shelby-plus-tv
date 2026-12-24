package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/**
 * Top Shelf, like Apple TV: while an app in the dock has focus, the widgets above make room for a big card of
 * that app: its TV banner (or its icon on its own colour), its name, when it was last opened, and the keys.
 */
final class TopShelf extends View {
    private final float unit;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap banner,icon;private int tone=0xFF2C2C2E;
    private String name="",opened="",hint="OK buka  ·  tahan OK untuk pilihan";

    TopShelf(Context c,float unit){super(c);this.unit=unit;setWillNotDraw(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    private float u(float v){return v*unit;}
    /** Takes the widgets' height (the frame sizes it to them), never the free space below. */
    @Override protected void onMeasure(int w,int h){
        setMeasuredDimension(MeasureSpec.getSize(w),MeasureSpec.getMode(h)==MeasureSpec.EXACTLY?MeasureSpec.getSize(h):0);
    }

    void show(String name,Bitmap banner,Bitmap icon,String opened){
        this.name=name==null?"":name;this.banner=banner;this.icon=icon;this.opened=opened==null?"":opened;
        tone=icon==null?0xFF2C2C2E:average(icon);invalidate();
    }
    /** The icon's average colour, darkened a little, for a backdrop when the app has no banner. */
    static int average(Bitmap b){
        try{Bitmap s=Bitmap.createScaledBitmap(b,8,8,true);long r=0,g=0,bl=0,n=0;
            for(int y=0;y<8;y++)for(int x=0;x<8;x++){int p=s.getPixel(x,y);if(((p>>>24)&255)<128)continue;r+=(p>>16)&255;g+=(p>>8)&255;bl+=p&255;n++;}
            if(n==0)return 0xFF2C2C2E;
            return 0xFF000000|((int)(r/n*.7)<<16)|((int)(g/n*.7)<<8)|(int)(bl/n*.7);}catch(RuntimeException e){return 0xFF2C2C2E;}
    }

    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),r=u(24);if(w<=0||h<=0)return;
        RectF card=new RectF(0,0,w,h);
        Glass.paint(c,this,card,r,0x59141A1E,0,0);Glass.liquid(c,card,r,Math.max(1,u(1)),false);
        // Artwork: 16:9 on the left, as tall as the card allows.
        float pad=u(16),ah=h-pad*2,aw=Math.min(ah*16/9f,w*.55f);ah=Math.min(ah,aw*9/16f);
        RectF art=new RectF(pad,(h-ah)/2,pad+aw,(h+ah)/2);
        Path clip=new Path();clip.addRoundRect(art,u(16),u(16),Path.Direction.CW);
        c.save();c.clipPath(clip);
        if(banner!=null){
            float s=Math.max(art.width()/banner.getWidth(),art.height()/banner.getHeight()),bw=banner.getWidth()*s,bh=banner.getHeight()*s;
            c.drawBitmap(banner,null,new RectF(art.centerX()-bw/2,art.centerY()-bh/2,art.centerX()+bw/2,art.centerY()+bh/2),paint);
        }else{
            paint.setShader(new LinearGradient(art.left,art.top,art.right,art.bottom,lighten(tone),tone,Shader.TileMode.CLAMP));c.drawRect(art,paint);paint.setShader(null);
            if(icon!=null){float is=art.height()*.5f;c.drawBitmap(icon,null,new RectF(art.centerX()-is/2,art.centerY()-is/2,art.centerX()+is/2,art.centerY()+is/2),paint);}
        }
        c.restore();
        // Words on the right.
        float x=art.right+u(32),max=w-x-u(28);if(max<u(60))return;
        text.setTextAlign(Paint.Align.LEFT);
        text.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));text.setTextSize(u(12));text.setLetterSpacing(.2f);text.setColor(0xFF8F9A9C);
        float y=h/2-u(52);c.drawText("APLIKASI",x,y,text);
        text.setLetterSpacing(-.01f);text.setTypeface(Fonts.of("sans-serif-light",Typeface.NORMAL));text.setTextSize(u(46));text.setColor(0xFFF2F4F3);
        while(text.measureText(name)>max&&text.getTextSize()>u(26))text.setTextSize(text.getTextSize()-u(2));
        y+=u(54);c.drawText(TextUtils.ellipsize(name,text,max,TextUtils.TruncateAt.END).toString(),x,y,text);
        text.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));text.setTextSize(u(17));text.setLetterSpacing(0);
        if(!opened.isEmpty()){y+=u(34);text.setColor(Accent.color);c.drawText(TextUtils.ellipsize(opened,text,max,TextUtils.TruncateAt.END).toString(),x,y,text);}
        y+=u(opened.isEmpty()?40:30);text.setTextSize(u(14));text.setColor(0xFF8F9A9C);c.drawText(TextUtils.ellipsize(hint,text,max,TextUtils.TruncateAt.END).toString(),x,y,text);
    }
    private static int lighten(int c){int r=Math.min(255,((c>>16)&255)+40),g=Math.min(255,((c>>8)&255)+40),b=Math.min(255,(c&255)+40);return 0xFF000000|(r<<16)|(g<<8)|b;}
}
