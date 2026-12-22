package dev.shelbyplus.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * A macOS-style dock: a frosted shelf of squircle icons that magnify around the focused one
 * (the focused icon most, its neighbours a little), with the name above while focused and a dot below apps that
 * are playing something.
 */
final class MacDock extends LinearLayout {
    record Item(Object tag,String label,Bitmap icon,Runnable click,Runnable longClick) {}
    interface Keys { boolean up(); boolean down(); }
    private final float unit;private final boolean reducedMotion;
    private final List<Icon> icons=new ArrayList<>();
    private Keys keys;private Icon focused,last;

    MacDock(Context c,float unit,boolean reducedMotion){
        super(c);this.unit=unit;this.reducedMotion=reducedMotion;setOrientation(HORIZONTAL);setGravity(Gravity.BOTTOM);setClipChildren(false);setClipToPadding(false);setWillNotDraw(false);
        setPadding(u(16),0,u(16),u(10));
    }
    private int u(float v){return Math.round(v*unit);}
    static float base(){return 64;}
    void keys(Keys k){keys=k;}
    List<? extends View> icons(){return icons;}
    View first(){return icons.isEmpty()?null:icons.get(0);}
    View focusedOrFirst(){return last!=null&&last.isAttachedToWindow()?last:first();}
    /** Redraw the "playing" dots. */
    void refreshDots(){for(Icon i:icons)i.invalidate();}
    /** Replace the icons; {@code separatorBefore} is the index of the first icon after the divider (-1 for none). */
    void set(List<Item> items,int separatorBefore,Object focusTag){
        removeAllViews();icons.clear();focused=null;last=null;
        for(int i=0;i<items.size();i++){
            if(i==separatorBefore&&i>0){View sep=new View(getContext());sep.setBackgroundColor(0x40FFFFFF);LayoutParams sp=new LayoutParams(Math.max(1,u(1.5f)),u(48));sp.leftMargin=u(10);sp.rightMargin=u(10);sp.bottomMargin=u(6);addView(sep,sp);}
            Icon icon=new Icon(items.get(i),i);LayoutParams p=new LayoutParams(u(base()),u(base()));if(i>0&&i!=separatorBefore)p.leftMargin=u(18);addView(icon,p);icons.add(icon);
        }
        for(int i=0;i<icons.size();i++){Icon v=icons.get(i);v.setNextFocusLeftId(icons.get(Math.max(0,i-1)).getId());v.setNextFocusRightId(icons.get(Math.min(icons.size()-1,i+1)).getId());}
        if(focusTag!=null)for(Icon v:icons)if(focusTag.equals(v.item.tag())){last=v;break;}
    }
    @Override protected void onDraw(Canvas canvas){
        // The shelf keeps a fixed height; magnified icons rise above it.
        float h=u(base()+20),top=getHeight()-h;
        RectF r=new RectF(0,top,getWidth(),getHeight());
        Glass.paint(canvas,this,r,u(26),0x4D141A1E,0x38FFFFFF,Math.max(1,u(1)));
    }
    private void magnify(){
        int at=focused==null?-1:icons.indexOf(focused);
        for(int i=0;i<icons.size();i++){int d=at<0?9:Math.abs(i-at);icons.get(i).to(d==0?88:d==1?75:d==2?68:base());}
    }

    final class Icon extends View {
        final Item item;final int index;private float size=base(),from=base(),target=base();private ValueAnimator anim;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG),text=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Item item,int index){
            super(MacDock.this.getContext());this.item=item;this.index=index;setId(View.generateViewId());setFocusable(true);setFocusableInTouchMode(true);setContentDescription(item.label());setTag(item.tag());
            setOnClickListener(v->item.click().run());if(item.longClick()!=null)setOnLongClickListener(v->{item.longClick().run();return true;});
            setOnFocusChangeListener((v,f)->{Parallax.focus(this,f,reducedMotion,unit);if(f){focused=this;last=this;magnify();}else post(()->{if(!MacDock.this.hasFocus()){focused=null;magnify();}});invalidate();});
            setOnKeyListener((v,key,e)->{
                if(e.getAction()!=KeyEvent.ACTION_DOWN||keys==null)return false;
                if(key==KeyEvent.KEYCODE_DPAD_UP)return keys.up();
                if(key==KeyEvent.KEYCODE_DPAD_DOWN)return keys.down();
                return false;
            });
            text.setColor(0xFFF2F4F3);text.setTextSize(u(13));text.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));text.setTextAlign(Paint.Align.CENTER);
        }
        void to(float next){
            if(next==target)return;target=next;if(anim!=null)anim.cancel();
            if(reducedMotion){apply(next);return;}
            from=size;anim=ValueAnimator.ofFloat(0,1);anim.setDuration(170);anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(a->apply(from+(target-from)*(float)a.getAnimatedValue()));anim.start();
        }
        private void apply(float s){size=s;LayoutParams p=(LayoutParams)getLayoutParams();int px=u(s);if(p.width!=px){p.width=px;p.height=px;setLayoutParams(p);}invalidate();}
        @Override protected void onDraw(Canvas canvas){
            float w=getWidth(),h=getHeight();
            // Soft shadow, then the squircle icon itself.
            paint.setColor(0x40000000);canvas.save();canvas.translate(0,u(3));canvas.drawPath(Icons.squircle(w*.04f,h*.04f,w*.92f),paint);canvas.restore();
            paint.setColor(0xFF000000);if(item.icon()!=null)canvas.drawBitmap(item.icon(),null,new RectF(0,0,w,h),paint);
            if(isFocused()){
                // Accent ring with a soft glow around the focused icon.
                Paint ring=new Paint(Paint.ANTI_ALIAS_FLAG);ring.setStyle(Paint.Style.STROKE);float o=u(5);
                ring.setStrokeWidth(u(7));ring.setColor((Accent.color&0x00FFFFFF)|0x33000000);canvas.drawPath(Icons.squircle(-o,-o,w+o*2),ring);
                ring.setStrokeWidth(Math.max(2,u(2.5f)));ring.setColor(Accent.color);canvas.drawPath(Icons.squircle(-o,-o,w+o*2),ring);
                // Name above (drawn outside our bounds; the dock does not clip) and a dot below.
                String label=item.label();float tw=text.measureText(label),pad=u(10),y=-u(14);
                Paint.FontMetrics fm=text.getFontMetrics();float th=fm.descent-fm.ascent;
                paint.setColor(0xE6141A1E);canvas.drawRoundRect(w/2-tw/2-pad,y-th-u(6),w/2+tw/2+pad,y+u(4),u(8),u(8),paint);
                canvas.drawText(label,w/2,y-fm.descent+u(1),text);
            }
            if(item.tag() instanceof String pkg&&MediaWatcher.ACTIVE.contains(pkg)){paint.setColor(0xD9F2F4F3);canvas.drawCircle(w/2,h+u(7),u(2.5f),paint);}
        }
    }
}
