package dev.shelbyplus.launcher;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Shelby+'s own dialog (Mockup Y): a glass sheet over the blurred wallpaper, rows that turn white
 * in focus, pill buttons. Same calls as AlertDialog.Builder, so every old dialog switches over as is.
 */
final class Sheet extends Dialog {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xB3E6EBEE,DIM=0x80E6EBEE,INK=0xFF0B0E10,ACCENT=0xFF5AC8FA;
    private final float unit;private final Pill[] buttons=new Pill[3]; // positive, negative, neutral
    private final List<View> focusables=new ArrayList<>();

    private Sheet(Context c){super(c,android.R.style.Theme_DeviceDefault_NoActionBar);unit=Math.max(.5f,c.getResources().getDisplayMetrics().widthPixels/1920f);}
    private int u(float v){return Math.round(v*unit);}

    /** AlertDialog's BUTTON_POSITIVE / NEGATIVE / NEUTRAL. */
    Pill getButton(int which){return which==BUTTON_POSITIVE?buttons[0]:which==BUTTON_NEGATIVE?buttons[1]:which==BUTTON_NEUTRAL?buttons[2]:null;}

    static final class Builder {
        private final Context c;private CharSequence title,message;private View view;
        private CharSequence[] items;private int checked=-1;private boolean single;private boolean[] multi;
        private DialogInterface.OnClickListener itemClick;private DialogInterface.OnMultiChoiceClickListener multiClick;
        private final CharSequence[] labels=new CharSequence[3];private final DialogInterface.OnClickListener[] clicks=new DialogInterface.OnClickListener[3];private final boolean[] has=new boolean[3];
        Builder(Context c){this.c=c;}
        Builder setTitle(CharSequence t){title=t;return this;}
        Builder setMessage(CharSequence m){message=m;return this;}
        Builder setView(View v){view=v;return this;}
        Builder setItems(CharSequence[] list,DialogInterface.OnClickListener l){items=list;itemClick=l;single=false;multi=null;return this;}
        Builder setSingleChoiceItems(CharSequence[] list,int at,DialogInterface.OnClickListener l){items=list;checked=at;itemClick=l;single=true;multi=null;return this;}
        Builder setMultiChoiceItems(CharSequence[] list,boolean[] on,DialogInterface.OnMultiChoiceClickListener l){items=list;multi=on==null?new boolean[list.length]:on;multiClick=l;single=false;return this;}
        Builder setPositiveButton(CharSequence t,DialogInterface.OnClickListener l){labels[0]=t;clicks[0]=l;has[0]=true;return this;}
        Builder setNegativeButton(CharSequence t,DialogInterface.OnClickListener l){labels[1]=t;clicks[1]=l;has[1]=true;return this;}
        Builder setNeutralButton(CharSequence t,DialogInterface.OnClickListener l){labels[2]=t;clicks[2]=l;has[2]=true;return this;}
        Sheet show(){Sheet s=create();s.show();return s;}
        Sheet create(){Sheet s=new Sheet(c);s.build(this);return s;}
    }

    private void build(Builder b){
        Context c=getContext();
        FrameLayout root=new FrameLayout(c){
            @Override protected void dispatchDraw(Canvas canvas){
                Bitmap w=Glass.current();
                if(w!=null){float s=Math.max(getWidth()/(float)w.getWidth(),getHeight()/(float)w.getHeight());Matrix m=new Matrix();m.setScale(s,s);m.postTranslate((getWidth()-w.getWidth()*s)/2,(getHeight()-w.getHeight()*s)/2);canvas.drawBitmap(w,m,new Paint(Paint.FILTER_BITMAP_FLAG));canvas.drawColor(0xB0050910);}
                else canvas.drawColor(0xE6070B11);
                super.dispatchDraw(canvas);}
        };
        root.setWillNotDraw(false);
        LinearLayout card=new LinearLayout(c);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(u(50),u(42),u(50),u(34));
        card.setBackground(new Glass(card,u(34),Math.max(1,u(1))).tint(0xB30E1520));
        if(b.title!=null){TextView t=text(b.title,b.items!=null||b.view!=null?38:34,WHITE,"sans-serif-medium");card.addView(t);}
        if(b.message!=null){TextView m=text(b.message,20,MUTED,"sans-serif");m.setLineSpacing(u(5),1);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=u(b.title!=null?14:0);
            ScrollView ms=new ScrollView(c);ms.setVerticalScrollBarEnabled(false);ms.addView(m);card.addView(ms,mp);
            ((LinearLayout.LayoutParams)ms.getLayoutParams()).height=-2;}
        if(b.items!=null){
            LinearLayout list=new LinearLayout(c);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(u(6),u(6),u(6),u(6));list.setClipChildren(false);list.setClipToPadding(false);
            Row[] rows=new Row[b.items.length];
            final boolean dense=b.items.length>7;
            for(int i=0;i<b.items.length;i++){final int at=i;Row r=new Row(b.items[i]==null?"":b.items[i].toString());r.dense=dense;rows[i]=r;
                r.mark=b.single?(i==b.checked?1:0):b.multi!=null?(b.multi[i]?2:3):-1;
                r.setOnClickListener(v->{
                    if(b.multi!=null){b.multi[at]=!b.multi[at];r.mark=b.multi[at]?2:3;r.invalidate();if(b.multiClick!=null)b.multiClick.onClick(this,at,b.multi[at]);}
                    else if(b.single){for(Row o:rows){o.mark=o==r?1:0;o.invalidate();}if(b.itemClick!=null)b.itemClick.onClick(this,at);}
                    else{if(b.itemClick!=null)b.itemClick.onClick(this,at);dismiss();}
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);if(i>0)lp.topMargin=u(dense?6:10);list.addView(r,lp);focusables.add(r);}
            ScrollView scroll=new ScrollView(c){@Override protected void onMeasure(int w,int h){super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.max(u(400),getResources().getDisplayMetrics().heightPixels-u(300)),MeasureSpec.AT_MOST));}};
            scroll.setVerticalScrollBarEnabled(false);scroll.setClipToPadding(false);scroll.setFillViewport(false);scroll.addView(list);
            LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=u(22);card.addView(scroll,sp);
            final int first=b.single&&b.checked>=0&&b.checked<rows.length?b.checked:0;
            if(rows.length>0){rows[first].setFocusedByDefault(true);rows[first].post(rows[first]::requestFocus);}
        }
        if(b.view!=null){
            if(b.view.getParent() instanceof ViewGroup)((ViewGroup)b.view.getParent()).removeView(b.view);
            LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,-2);vp.topMargin=u(18);card.addView(b.view,vp);
            tint(b.view);
        }
        if(b.has[0]||b.has[1]||b.has[2]){
            LinearLayout bar=new LinearLayout(c);bar.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);bar.setClipChildren(false);
            int[] order={2,1,0}; // neutral, negative, positive (positive last, like tvOS)
            for(int k:order){if(!b.has[k])continue;final int which=k==0?BUTTON_POSITIVE:k==1?BUTTON_NEGATIVE:BUTTON_NEUTRAL;final DialogInterface.OnClickListener l=b.clicks[k];
                Pill p=new Pill(b.labels[k]==null?"":b.labels[k].toString(),k==0);p.setOnClickListener(v->{if(l!=null)l.onClick(this,which);dismiss();});buttons[k]=p;
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,u(62));lp.leftMargin=u(14);bar.addView(p,lp);focusables.add(p);}
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.topMargin=u(26);card.addView(bar,bp);
            if(b.items==null&&b.view==null){View main=buttons[0]!=null?buttons[0]:buttons[1]!=null?buttons[1]:buttons[2];if(main!=null){main.setFocusedByDefault(true);main.post(main::requestFocus);}}
        }
        int width=b.items!=null||b.view!=null?980:860;
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(Math.min(u(width),c.getResources().getDisplayMetrics().widthPixels-u(80)),-2,Gravity.CENTER);
        root.addView(card,cp);
        setContentView(root);
        // The on-screen keyboard pushes the sheet up instead of covering its buttons.
        if(getWindow()!=null)getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setOnKeyListener((d,key,e)->{
            UiSound.key(getWindow(),e);
            View f=getCurrentFocus();
            if((key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER)&&(f instanceof Row||f instanceof Pill)){
                if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled())f.performClick();
                return true;
            }
            return false;
        });
    }

    /** EditTexts and TextViews inside a custom view: light text on the dark sheet. */
    private void tint(View v){
        if(v instanceof android.widget.EditText){android.widget.EditText e=(android.widget.EditText)v;e.setTextColor(WHITE);e.setHintTextColor(DIM);}
        else if(v instanceof TextView){TextView t=(TextView)v;int c=t.getCurrentTextColor();if(Math.abs(((c>>16)&255)-128)<100&&((c>>16)&255)<140)t.setTextColor(MUTED);}
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)tint(g.getChildAt(i));}
    }
    private TextView text(CharSequence value,float size,int color,String face){TextView t=new TextView(getContext());t.setText(value);t.setTextColor(color);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(size));t.setTypeface(Fonts.of(face,Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}

    /** A choice row: glass at rest, white in focus. mark: -1 none, 0/1 single choice, 2/3 multi on/off. */
    private final class Row extends View {
        final String label;int mark=-1;boolean dense;private final TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);private final Path tick=new Path();
        Row(String label){super(Sheet.this.getContext());this.label=label;setFocusable(true);setClickable(true);setContentDescription(label);
            setOnFocusChangeListener((v,f)->{animate().scaleX(f?1.02f:1f).scaleY(f?1.02f:1f).setDuration(140).start();invalidate();});}
        @Override protected void onMeasure(int w,int h){
            int width=MeasureSpec.getSize(w);p.setTextSize(u(22));
            int lines=p.measureText(label)>width-u(110)?2:1;setMeasuredDimension(width,u(lines==2?(dense?80:92):(dense?56:68)));}
        @Override protected void onDraw(Canvas c){
            boolean f=isFocused();float w=getWidth(),h=getHeight(),r=u(18);
            p.setStyle(Paint.Style.FILL);p.setColor(f?0xF7FFFFFF:mark==1||mark==2?0x24FFFFFF:0x12FFFFFF);c.drawRoundRect(0,0,w,h,r,r,p);
            float left=u(26),right=mark>=0?u(64):u(26);
            p.setColor(f?INK:WHITE);p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));p.setTextSize(u(22));
            CharSequence shown=TextUtils.ellipsize(label,p,(w-left-right)*(h>u(72)?1.9f:1f),TextUtils.TruncateAt.END);
            if(h>u(72)){android.text.StaticLayout lay=android.text.StaticLayout.Builder.obtain(shown,0,shown.length(),p,Math.round(w-left-right)).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();c.save();c.translate(left,(h-lay.getHeight())/2f);lay.draw(c);c.restore();}
            else c.drawText(shown.toString(),left,h/2+u(8),p);
            if(mark==1||mark==2){float cx=w-u(38),cy=h/2;p.setColor(f?0xFF0A84FF:ACCENT);c.drawCircle(cx,cy,u(13),p);
                p.setColor(0xFFFFFFFF);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u(3));p.setStrokeCap(Paint.Cap.ROUND);tick.reset();tick.moveTo(cx-u(6),cy);tick.lineTo(cx-u(1.5f),cy+u(5));tick.lineTo(cx+u(6.5f),cy-u(5));c.drawPath(tick,p);p.setStyle(Paint.Style.FILL);}
            else if(mark==0||mark==3){float cx=w-u(38),cy=h/2;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,u(2)));p.setColor(f?0x66000000:0x55FFFFFF);c.drawCircle(cx,cy,u(12),p);p.setStyle(Paint.Style.FILL);}
        }
    }

    /** A pill button; the positive one is the brighter. */
    final class Pill extends View {
        private String label;final boolean primary;private final TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        Pill(String label,boolean primary){super(Sheet.this.getContext());this.label=label;this.primary=primary;setFocusable(true);setClickable(true);setContentDescription(label);
            setOnFocusChangeListener((v,f)->{animate().scaleX(f?1.06f:1f).scaleY(f?1.06f:1f).setDuration(140).start();invalidate();});}
        @Override protected void onMeasure(int w,int h){p.setTextSize(u(21));setMeasuredDimension(Math.max(u(150),Math.round(p.measureText(label))+u(64)),MeasureSpec.getSize(h)>0?MeasureSpec.getSize(h):u(62));}
        @Override public void setEnabled(boolean on){super.setEnabled(on);setAlpha(on?1f:.45f);}
        void setText(CharSequence t){label=t==null?"":t.toString();setContentDescription(label);requestLayout();invalidate();}
        @Override protected void onDraw(Canvas c){
            boolean f=isFocused();float w=getWidth(),h=getHeight();
            p.setStyle(Paint.Style.FILL);p.setColor(f?0xFFFFFFFF:primary?0x38FFFFFF:0x1FFFFFFF);c.drawRoundRect(0,0,w,h,h/2,h/2,p);
            p.setColor(f?INK:WHITE);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(u(21));p.setTextAlign(Paint.Align.CENTER);
            c.drawText(label,w/2,h/2+u(7.5f),p);p.setTextAlign(Paint.Align.LEFT);
        }
    }
}
