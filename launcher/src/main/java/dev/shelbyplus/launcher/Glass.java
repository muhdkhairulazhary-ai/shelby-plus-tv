package dev.shelbyplus.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * macOS-style frosted glass without RenderEffect (works on every Android TV): each surface draws the part of a
 * tiny, heavily blurred copy of the wallpaper that lies behind it, then a tint, a hairline and a soft top highlight.
 */
final class Glass extends Drawable {
    private static Bitmap blurred;
    private static final Set<View> HOSTS=Collections.newSetFromMap(new WeakHashMap<>());
    private static final Paint PAINT=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private static final Matrix MATRIX=new Matrix();
    private static final Path PATH=new Path();
    private static final int[] LOCATION=new int[2];

    /** Downscale to 64 px wide and box-blur three times: smooth, and cheap enough for the UI thread's helper. */
    static Bitmap blur(Bitmap source){
        if(source==null||source.getWidth()<=0)return null;
        int w=64,h=Math.max(1,Math.round(source.getHeight()*64f/source.getWidth()));
        Bitmap small=Bitmap.createScaledBitmap(source,w,h,true);int[] px=new int[w*h];small.getPixels(px,0,w,0,0,w,h);if(small!=source)small.recycle();
        for(int pass=0;pass<3;pass++){boxBlur(px,w,h,2,true);boxBlur(px,w,h,2,false);}
        return Bitmap.createBitmap(px,w,h,Bitmap.Config.ARGB_8888);
    }
    private static void boxBlur(int[] px,int w,int h,int r,boolean horizontal){
        int lines=horizontal?h:w,len=horizontal?w:h;int[] out=new int[len];
        for(int line=0;line<lines;line++){
            for(int i=0;i<len;i++){int rs=0,gs=0,bs=0,n=0;
                for(int k=-r;k<=r;k++){int j=Math.max(0,Math.min(len-1,i+k));int c=px[horizontal?line*w+j:j*w+line];rs+=(c>>16)&255;gs+=(c>>8)&255;bs+=c&255;n++;}
                out[i]=0xFF000000|((rs/n)<<16)|((gs/n)<<8)|(bs/n);}
            for(int i=0;i<len;i++)px[horizontal?line*w+i:i*w+line]=out[i];
        }
    }
    /** New wallpaper (or null for the plain dark background): every glass surface redraws. */
    static void set(Bitmap next){blurred=next;for(View v:new ArrayList<>(HOSTS))if(v!=null)v.invalidate();}
    static void track(View host){HOSTS.add(host);}
    static Bitmap current(){return blurred;}
    /** The wallpaper itself (not blurred), for small previews such as the one in Tetapan. */
    static Bitmap sharp;

    /** Paint glass into {@code rect} (host-local coordinates). */
    static void paint(Canvas canvas,View host,RectF rect,float radius,int tint,int stroke,float strokeWidth){
        HOSTS.add(host);
        PATH.reset();PATH.addRoundRect(rect,radius,radius,Path.Direction.CW);
        canvas.save();canvas.clipPath(PATH);
        Bitmap b=blurred;View root=host.getRootView();
        if(b!=null&&root!=null&&root.getWidth()>0){
            host.getLocationInWindow(LOCATION);float sx=host.getScaleX()==0?1:host.getScaleX(),sy=host.getScaleY()==0?1:host.getScaleY();
            float W=root.getWidth(),H=root.getHeight(),scale=Math.max(W/b.getWidth(),H/b.getHeight());
            float offX=(W-b.getWidth()*scale)/2,offY=(H-b.getHeight()*scale)/2;
            MATRIX.reset();MATRIX.postScale(scale/sx,scale/sy);MATRIX.postTranslate((offX-LOCATION[0])/sx,(offY-LOCATION[1])/sy);
            PAINT.setAlpha(255);canvas.drawBitmap(b,MATRIX,PAINT);
        }
        PAINT.setStyle(Paint.Style.FILL);if(b==null){PAINT.setColor(0xB8141A1E);canvas.drawRect(rect,PAINT);}PAINT.setColor(tint);canvas.drawRect(rect,PAINT);
        canvas.restore();
        PAINT.setStyle(Paint.Style.STROKE);PAINT.setStrokeWidth(strokeWidth);PAINT.setColor(stroke);float i=strokeWidth/2;
        canvas.drawRoundRect(rect.left+i,rect.top+i,rect.right-i,rect.bottom-i,Math.max(0,radius-i),Math.max(0,radius-i),PAINT);
    }

    private final View host;private final float radius;private final float hairline;
    private boolean focused,round,bar;private int tint=0x591A2226;
    Glass(View host,float radius,float hairline){this.host=host;this.radius=radius;this.hairline=hairline;HOSTS.add(host);}
    Glass round(){round=true;return this;}
    /** Edge-to-edge strip (the menu bar): no outline, a hairline along the bottom. */
    Glass bar(){bar=true;return this;}
    Glass tint(int color){tint=color;return this;}
    Glass focused(boolean on){if(focused!=on){focused=on;invalidateSelf();}return this;}
    @Override public void draw(Canvas canvas){
        RectF r=new RectF(getBounds());float corner=round?r.height()/2f:radius;
        if(bar){paint(canvas,host,r,0,tint,0,0);PAINT.setStyle(Paint.Style.FILL);PAINT.setColor(0x1FFFFFFF);canvas.drawRect(r.left,r.bottom-hairline,r.right,r.bottom,PAINT);return;}
        paint(canvas,host,r,corner,focused?0x3DFFFFFF:tint,focused?0xFFFFFFFF:0x29FFFFFF,focused?hairline*2.5f:hairline);
        if(!focused){PAINT.setStyle(Paint.Style.STROKE);PAINT.setStrokeWidth(hairline);PAINT.setColor(0x14FFFFFF); // soft top highlight
            canvas.drawLine(r.left+corner,r.top+hairline*1.5f,r.right-corner,r.top+hairline*1.5f,PAINT);}
    }
    @Override public void setAlpha(int alpha){}
    @Override public void setColorFilter(ColorFilter filter){}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
