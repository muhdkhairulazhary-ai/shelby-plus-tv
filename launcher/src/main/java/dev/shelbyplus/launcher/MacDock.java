package dev.shelbyplus.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * The Home app row, Apple TV style: wide rounded tiles showing each app's TV banner (or its icon on a tile tinted
 * from the icon), no shelf behind them. The focused tile lifts, leans the way the remote moved (see {@link Parallax})
 * with a moving glare, and shows its name underneath. Name kept from the earlier macOS-style dock.
 */
final class MacDock extends LinearLayout {
    record Item(Object tag,String label,Bitmap icon,Bitmap banner,Runnable click,Runnable longClick) {}
    interface Keys { boolean up(); boolean down(); }
    /** Tile size in units: 5:3, like Apple TV app tiles. Shrinks to fit when the row is wider than the screen. */
    static final float TILE_W=128,TILE_H=77,GAP=18,LABEL=40;
    private final float unit;private final boolean reducedMotion;
    /** Desktop style (Mockup Z3): app icons on a light glass dock that magnify around the focused one, like a Mac. */
    private final boolean desktop;private final float tileW,tileH,gap;
    static final float ICON=62,ICON_GAP=13; // six apps: big, TV-sized icons (as 0.37)
    private final List<Icon> icons=new ArrayList<>();
    /** Apps opened from the dock in this session (newest last): they get a dot, like running apps on a Mac. */
    static final java.util.LinkedHashSet<String> RECENT=new java.util.LinkedHashSet<>();
    static void opened(String pkg){if(pkg==null||pkg.startsWith("__"))return;RECENT.remove(pkg);RECENT.add(pkg);while(RECENT.size()>4)RECENT.remove(RECENT.iterator().next());}
    private Keys keys;private Icon last;private int separatorAt=-1;
    /** Desktop dock colour (Mockup Z9-E / Z9-F): light frosted glass or dark glass, the user's choice. */
    private boolean light=true;
    void light(boolean on){if(light==on)return;light=on;for(int i=0;i<getChildCount();i++)if(!(getChildAt(i) instanceof Icon))getChildAt(i).setBackgroundColor(on?0x4D283040:0x40FFFFFF);invalidate();}

    MacDock(Context c,float unit,boolean reducedMotion){this(c,unit,reducedMotion,false);}
    MacDock(Context c,float unit,boolean reducedMotion,boolean desktop){
        super(c);this.unit=unit;this.reducedMotion=reducedMotion;this.desktop=desktop;setOrientation(HORIZONTAL);setGravity(desktop?Gravity.BOTTOM:Gravity.TOP);setClipChildren(false);setClipToPadding(false);
        tileW=desktop?ICON:TILE_W;tileH=desktop?ICON:TILE_H;gap=desktop?ICON_GAP:GAP;
        if(desktop){setWillNotDraw(false);setPadding(u(27),u(7),u(27),u(17));}else setPadding(u(18),u(14),u(18),0);
    }
    /** Height of the desktop dock row, in units (the magnified icon and its name rise above it). */
    static float desktopHeight(){return ICON+26;}
    private int u(float v){return Math.round(v*unit);}
    /** Height the row needs (tiles, lift and the name underneath), in units. */
    static float height(){return TILE_H+14+LABEL;}
    void keys(Keys k){keys=k;}
    List<? extends View> icons(){return icons;}
    View first(){return icons.isEmpty()?null:icons.get(0);}
    View focusedOrFirst(){return last!=null&&last.isAttachedToWindow()?last:first();}
    void refreshDots(){for(Icon i:icons)i.invalidate();}
    /** Replace the tiles; {@code separatorBefore} is the index of the first tile after the divider (-1 for none). */
    void set(List<Item> items,int separatorBefore,Object focusTag){
        removeAllViews();icons.clear();last=null;separatorAt=separatorBefore;
        for(int i=0;i<items.size();i++){
            if(i==separatorBefore&&i>0){View sep=new View(getContext());sep.setBackgroundColor(desktop&&light?0x4D283040:0x40FFFFFF);LayoutParams sp=new LayoutParams(Math.max(1,u(1.5f)),u(tileH*.5f));sp.leftMargin=u(gap*.75f);sp.topMargin=u(tileH*.25f);addView(sep,sp);}
            Icon icon=new Icon(items.get(i));LayoutParams p=new LayoutParams(u(tileW),u(tileH));if(i>0)p.leftMargin=u(i==separatorBefore?gap*.75f:gap);addView(icon,p);icons.add(icon);
        }
        for(int i=0;i<icons.size();i++){Icon v=icons.get(i);v.setNextFocusLeftId(icons.get(Math.max(0,i-1)).getId());v.setNextFocusRightId(icons.get(Math.min(icons.size()-1,i+1)).getId());}
        if(focusTag!=null)for(Icon v:icons)if(focusTag.equals(v.item.tag())){last=v;break;}
    }
    /** Fit the row in the width we are given: tiles shrink (keeping 5:3) rather than run off the screen. */
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int avail=MeasureSpec.getSize(widthSpec);
        if(MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED&&!icons.isEmpty()){
            float gaps=0;for(int i=1;i<icons.size();i++)gaps+=i==separatorAt?gap*1.5f+1.5f:gap;
            float room=avail-getPaddingLeft()-getPaddingRight()-u(gaps)-(desktop?u(ICON*.45f):0); // desktop: room to magnify
            float w=Math.min(u(tileW),room/icons.size()),h=w*tileH/tileW;
            for(Icon i:icons){LayoutParams p=(LayoutParams)i.getLayoutParams();if(p.width!=Math.round(w)){p.width=Math.round(w);p.height=Math.round(h);}}
        }
        super.onMeasure(widthSpec,heightSpec);
    }

    final class Icon extends View {
        final Item item;private float lift=0,glare=-1;private ValueAnimator anim,sweep;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int tint=0;
        Icon(Item item){
            super(MacDock.this.getContext());this.item=item;setId(View.generateViewId());setFocusable(true);setFocusableInTouchMode(true);setContentDescription(item.label());setTag(item.tag());
            setOnClickListener(v->{
                if(desktop&&item.tag() instanceof String pkg&&!pkg.startsWith("__")){opened(pkg);bounce();postDelayed(item.click(),reducedMotion?0:230);}
                else item.click().run();});if(item.longClick()!=null)setOnLongClickListener(v->{item.longClick().run();return true;});
            setOnFocusChangeListener((v,f)->{if(f)last=this;
                if(desktop){post(MacDock.this::magnify);invalidate();return;}
                Parallax.focus(this,f,reducedMotion,unit);liftTo(f?1:0);if(f)sweepGlare();invalidate();});
            setOnKeyListener((v,key,e)->{
                if(e.getAction()!=KeyEvent.ACTION_DOWN||keys==null)return false;
                if(key==KeyEvent.KEYCODE_DPAD_UP)return keys.up();
                if(key==KeyEvent.KEYCODE_DPAD_DOWN)return keys.down();
                return false;
            });
            // Real, soft shadow from the system (elevation on a rounded outline), deeper when lifted.
            setOutlineProvider(new android.view.ViewOutlineProvider(){@Override public void getOutline(View v,android.graphics.Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),v.getHeight()*.14f);}});
            setElevation(desktop?0:u(3));if(desktop)setPivotY(0);
            text.setColor(0xFFF2F4F3);text.setTextSize(u(15));text.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));text.setTextAlign(Paint.Align.CENTER);text.setShadowLayer(u(4),0,u(1),0x99000000);
            if(item.banner()==null&&item.icon()!=null)tint=tileColor(item.icon());
        }
        /** Desktop: the icon hops twice as its app opens, like a Mac dock. */
        private void bounce(){
            if(reducedMotion)return;float h=getHeight()*.55f;
            ValueAnimator b=ValueAnimator.ofFloat(0,1);b.setDuration(620);
            b.addUpdateListener(a->{float t=(float)a.getAnimatedValue();float y=t<.55f?(float)Math.sin(t/.55f*Math.PI):(float)Math.sin((t-.55f)/.45f*Math.PI)*.45f;setTranslationY(-h*y);MacDock.this.invalidate();});
            b.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){setTranslationY(0);MacDock.this.invalidate();}});b.start();
        }
        /** Lift: 1.12× and a deeper shadow while focused. */
        private void liftTo(float target){
            if(anim!=null)anim.cancel();
            if(reducedMotion){applyLift(target);return;}
            float from=lift;anim=ValueAnimator.ofFloat(0,1);anim.setDuration(target>from?260:180);anim.setInterpolator(target>from?new OvershootInterpolator(1.4f):new DecelerateInterpolator());
            anim.addUpdateListener(a->applyLift(from+(target-from)*(float)a.getAnimatedValue()));anim.start();
        }
        private void applyLift(float v){lift=v;float s=1+.12f*v;setScaleX(s);setScaleY(s);setTranslationZ(u(12)*v);invalidate();}
        /** A light glare sweeps across the tile the way the remote moved, then rests near the leading edge. */
        private void sweepGlare(){
            if(sweep!=null)sweep.cancel();float end=Parallax.glareX();
            if(reducedMotion){glare=end;return;}
            float start=Parallax.dx>0?-.3f:Parallax.dx<0?1.3f:-.3f;
            sweep=ValueAnimator.ofFloat(0,1);sweep.setDuration(520);sweep.setInterpolator(new DecelerateInterpolator(1.4f));
            sweep.addUpdateListener(a->{glare=start+(end-start)*(float)a.getAnimatedValue();invalidate();});sweep.start();
        }
        /** Desktop: the app's squircle icon with a soft gloss, a dot when it is playing, its name above when focused. */
        private void drawDesktop(Canvas canvas){
            float w=getWidth(),h=getHeight(),r=w*.225f;paint.setShader(null);paint.setColor(0xFF000000);
            boolean special=item.tag() instanceof String t&&t.startsWith("__");
            if(special){boolean folder="__files".equals(item.tag());paint.setShader(new LinearGradient(0,0,0,h,folder?0xFF5AAAFA:0xFF969CA8,folder?0xFF3C82E6:0xFF767C88,Shader.TileMode.CLAMP));canvas.drawRoundRect(0,0,w,h,r,r,paint);paint.setShader(null); // Z9: clean grey glass (Fail in blue)
                if(item.icon()!=null){float s=h*.56f;canvas.drawBitmap(item.icon(),null,new RectF((w-s)/2,(h-s)/2,(w+s)/2,(h+s)/2),paint);}}
            else if(item.icon()!=null)canvas.drawBitmap(item.icon(),null,new RectF(0,0,w,h),paint);
            // gloss on the top half
            Path clip=new Path();clip.addRoundRect(new RectF(0,0,w,h),r,r,Path.Direction.CW);canvas.save();canvas.clipPath(clip);
            paint.setShader(new LinearGradient(0,0,0,h*.5f,0x2EFFFFFF,0x00FFFFFF,Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h*.5f,paint);paint.setShader(null);canvas.restore();
            if(item.tag() instanceof String pkg&&(MediaWatcher.ACTIVE.contains(pkg)||RECENT.contains(pkg))){paint.setColor(MediaWatcher.ACTIVE.contains(pkg)?Accent.color:0xE6FFFFFF);float k=1/Math.max(.01f,getScaleX());canvas.drawCircle(w/2,h-getTranslationY()+u(7)*k,u(2.4f)*k,paint);}
            if(isFocused()){
                float k=1/Math.max(.01f,getScaleX());canvas.save();canvas.scale(k,k,w/2,0);
                String label=item.label();text.setShadowLayer(0,0,0,0);text.setColor(0xFF111418);text.setTextSize(u(11));float tw=text.measureText(label),ph=u(22),py=-u(11)-ph;
                paint.setColor(0xF2F0F2F7);canvas.drawRoundRect(w/2-tw/2-u(10),py,w/2+tw/2+u(10),py+ph,u(7),u(7),paint);
                canvas.drawText(label,w/2,py+ph/2+u(4f),text);canvas.restore();text.setColor(0xFFF2F4F3);text.setShadowLayer(u(4),0,u(1),0x99000000);
            }
        }
        @Override protected void onDraw(Canvas canvas){
            if(desktop){drawDesktop(canvas);return;}
            float w=getWidth(),h=getHeight(),r=h*.14f;
            paint.setShader(null);
            Path clip=new Path();clip.addRoundRect(new RectF(0,0,w,h),r,r,Path.Direction.CW);canvas.save();canvas.clipPath(clip);
            if(item.banner()!=null){
                // App's own TV banner, centre-cropped to the tile.
                Bitmap b=item.banner();float s=Math.max(w/b.getWidth(),h/b.getHeight());Matrix m=new Matrix();m.setScale(s,s);m.postTranslate((w-b.getWidth()*s)/2,(h-b.getHeight()*s)/2);
                paint.setColor(0xFF000000);canvas.drawBitmap(b,m,paint);
            }else if(item.tag() instanceof String t&&t.startsWith("__")){
                // "Semua aplikasi": frosted tile with the grid glyph.
                Glass.paint(canvas,this,new RectF(0,0,w,h),r,0x40FFFFFF,0,0);Glass.liquid(canvas,new RectF(0,0,w,h),r,Math.max(1,u(1)),false);
                if(item.icon()!=null){float s=h*.5f;canvas.drawBitmap(item.icon(),null,new RectF((w-s)/2,(h-s)/2,(w+s)/2,(h+s)/2),paint);}
            }else{
                // No banner: the icon on a tile tinted from it, with a soft top light.
                paint.setShader(new LinearGradient(0,0,0,h,lighten(tint,.10f),darken(tint,.22f),Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
                if(item.icon()!=null){float s=h*.66f;canvas.drawBitmap(item.icon(),null,new RectF((w-s)/2,(h-s)/2,(w+s)/2,(h+s)/2),paint);}
            }
            // Glare: a soft diagonal band of light while focused.
            if(lift>0.01f&&glare>-1){
                float gx=glare*w,band=w*.55f;
                paint.setShader(new LinearGradient(gx-band,0,gx+band,h*.6f,new int[]{0x00FFFFFF,(int)(0x47*lift)<<24|0xFFFFFF,0x00FFFFFF},new float[]{0,.5f,1},Shader.TileMode.CLAMP));
                canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
            }
            canvas.restore();
            // Hairline: light edge, brighter when focused.
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,u(lift>0.5f?2f:1f)));paint.setColor(lift>0.5f?0xD9FFFFFF:0x26FFFFFF);
            float i=paint.getStrokeWidth()/2;canvas.drawRoundRect(i,i,w-i,h-i,r-i,r-i,paint);paint.setStyle(Paint.Style.FILL);
            // Playing something: a small accent dot in the corner.
            if(item.tag() instanceof String pkg&&MediaWatcher.ACTIVE.contains(pkg)){float cx=w-u(10),cy=u(10);paint.setColor(0x99000000);canvas.drawCircle(cx,cy,u(5.5f),paint);paint.setColor(Accent.color);canvas.drawCircle(cx,cy,u(3.5f),paint);}
            // Name under the focused tile (outside our bounds; the row does not clip).
            if(isFocused()){String label=item.label();float ty=h+u(26);canvas.save();float k=1/Math.max(.01f,getScaleX());canvas.scale(k,k,w/2,h);canvas.drawText(label,w/2,ty,text);canvas.restore();}
        }
    }
    // ---------- Desktop dock (Mockup Z3) ----------
    private float magnifyOf(int distance){return distance==0?1.25f:distance==1?1.08f:1f;} // Z9: a gentle magnify
    /** Grow the focused icon and its neighbours, spreading the others so nothing overlaps (pivot at the bottom). */
    void magnify(){
        if(!desktop)return;int at=-1;for(int i=0;i<icons.size();i++)if(icons.get(i).isFocused()){at=i;break;}
        float w=icons.isEmpty()?0:icons.get(0).getWidth();float[] scale=new float[icons.size()];
        for(int i=0;i<icons.size();i++)scale[i]=at<0?1f:magnifyOf(Math.abs(i-at));
        for(int i=0;i<icons.size();i++){
            float shift=0;
            if(at>=0&&i!=at){int dir=i>at?1:-1;shift+=(scale[at]-1)*w/2;for(int k=at+dir;k!=i;k+=dir)shift+=(scale[k]-1)*w;shift+=(scale[i]-1)*w/2;shift*=dir;}
            Icon v=icons.get(i);v.setPivotX(v.getWidth()/2f);v.setPivotY(v.getHeight());
            if(reducedMotion){v.setScaleX(scale[i]);v.setScaleY(scale[i]);v.setTranslationX(shift);continue;}
            v.animate().scaleX(scale[i]).scaleY(scale[i]).translationX(shift).setDuration(180).setInterpolator(new DecelerateInterpolator()).setUpdateListener(a->invalidate()).start();
        }
        invalidate();
    }
    private final Paint dockPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    /** The light frosted dock behind the icons, wide enough for the magnified ones. */
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);if(!desktop||icons.isEmpty())return;
        float left=Float.MAX_VALUE,right=-Float.MAX_VALUE,bottom=0;
        for(Icon v:icons){float w=v.getWidth()*v.getScaleX();float cx=v.getLeft()+v.getWidth()/2f+v.getTranslationX();left=Math.min(left,cx-w/2);right=Math.max(right,cx+w/2);bottom=Math.max(bottom,v.getBottom());}
        float h=icons.get(0).getHeight();RectF r=new RectF(left-u(12),bottom-h-u(9),right+u(12),bottom+u(12));float rad=u(20);
        Glass.paint(canvas,this,r,rad,light?0x8CE4E7EE:0x8C141A28,0,0); // light frosted (Z9-E) or dark glass (Z9-F)
        dockPaint.setShader(new LinearGradient(0,r.top,0,r.bottom,light?0x38FFFFFF:0x1FFFFFFF,light?0x0AFFFFFF:0x05FFFFFF,Shader.TileMode.CLAMP));canvas.drawRoundRect(r,rad,rad,dockPaint);dockPaint.setShader(null);
        dockPaint.setStyle(Paint.Style.STROKE);dockPaint.setStrokeWidth(Math.max(1,u(1.5f)));dockPaint.setColor(light?0xBFFFFFFF:0x40FFFFFF);canvas.drawRoundRect(r.left+.5f,r.top+.5f,r.right-.5f,r.bottom-.5f,rad,rad,dockPaint);dockPaint.setStyle(Paint.Style.FILL);
    }
    /** A rich, dark-enough tile colour from an icon: the average of its saturated pixels. */
    static int tileColor(Bitmap icon){
        int w=icon.getWidth(),h=icon.getHeight(),step=Math.max(1,Math.min(w,h)/24);long r=0,g=0,b=0,n=0;float[] hsv=new float[3];
        for(int y=step/2;y<h;y+=step)for(int x=step/2;x<w;x+=step){int c=icon.getPixel(x,y);if((c>>>24)<200)continue;android.graphics.Color.colorToHSV(c,hsv);if(hsv[1]<.25f||hsv[2]<.15f)continue;r+=(c>>16)&255;g+=(c>>8)&255;b+=c&255;n++;}
        if(n<4)return 0xFF2A3240;
        int c=0xFF000000|((int)(r/n)<<16)|((int)(g/n)<<8)|(int)(b/n);android.graphics.Color.colorToHSV(c,hsv);hsv[2]=Math.min(hsv[2],.62f);hsv[1]=Math.min(1,hsv[1]*1.05f);return android.graphics.Color.HSVToColor(hsv);
    }
    private static int lighten(int c,float k){return mix(c,0xFFFFFFFF,k);}
    private static int darken(int c,float k){return mix(c,0xFF000000,k);}
    private static int mix(int a,int b,float k){int r=(int)(((a>>16)&255)*(1-k)+((b>>16)&255)*k),g=(int)(((a>>8)&255)*(1-k)+((b>>8)&255)*k),bl=(int)((a&255)*(1-k)+(b&255)*k);return 0xFF000000|(r<<16)|(g<<8)|bl;}
}
