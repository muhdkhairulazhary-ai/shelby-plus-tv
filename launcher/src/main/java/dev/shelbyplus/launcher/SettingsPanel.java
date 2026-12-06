package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Two-pane settings in the style of iOS 26: black, rows in dark rounded groups with coloured glyphs on dark tiles,
 * a white ring on the focused row, lime switches. Categories on the left, the chosen category's rows on the right.
 */
final class SettingsPanel extends FrameLayout {
    /** {@code toggle} null for a normal row, otherwise the switch state. {@code glyph} optional icon name. */
    record Row(String title,String value,Boolean toggle,Runnable action,String glyph,Control control) {
        Row(String title,String value,Boolean toggle,Runnable action,String glyph){this(title,value,toggle,action,glyph,null);}
        static Row of(String title,String value,Runnable action){return new Row(title,value,null,action,null);}
        static Row toggle(String title,boolean on,Runnable action){return new Row(title,"",on,action,null);}
        /** A small grey heading between groups of rows (not focusable). */
        static Row caption(String text){return new Row(text,"",null,null,null,new Caption());}
        /** ◀ ▶ moves the slider by {@code step}. */
        static Row slider(String title,int value,int max,int step,java.util.function.IntConsumer change){return new Row(title,"",null,null,null,new Slider(value,max,step,change));}
        /** ◀ ▶ picks one of the options. */
        static Row segment(String title,String[] options,int selected,java.util.function.IntConsumer pick){return new Row(title,"",null,null,null,new Segment(options,selected,pick));}
    }
    interface Control {}
    record Caption() implements Control {}
    record Slider(int value,int max,int step,java.util.function.IntConsumer change) implements Control {}
    record Segment(String[] options,int selected,java.util.function.IntConsumer pick) implements Control {}
    record Category(String name,String glyph,Supplier<List<Row>> rows) {}
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF8E8E93,INK=0xFF0B0F12,GROUP=0xFF1C1C1E,FILL=0xFF2C2C2E,SEP=0xFF38383A;
    private final float unit;private final List<Category> categories;private final Runnable onClose;
    private final List<View> items=new ArrayList<>();private final List<View> rowViews=new ArrayList<>();
    private final LinearLayout rows;private final TextView title;private final ScrollView scroll;
    private int selected;

    SettingsPanel(Context c,float unit,String name,String detail,List<Category> categories,Runnable onClose){this(c,unit,name,detail,categories,onClose,"Tetapan",true);}
    /** {@code profile} false: a nested panel (e.g. Tetapan TV) with only a heading over its list. */
    SettingsPanel(Context c,float unit,String name,String detail,List<Category> categories,Runnable onClose,String headingText,boolean profile){
        super(c);this.unit=unit;this.categories=categories;this.onClose=onClose;setBackgroundColor(0xFF000000);setClickable(true); // A nested panel fully covers the one below.
        // Left: who/what this is, then the categories.
        LinearLayout side=new LinearLayout(c);side.setOrientation(LinearLayout.VERTICAL);side.setPadding(u(28),u(34),u(20),u(24));
        addView(side,new LayoutParams(u(400),-1));
        TextView heading=text(headingText,30,WHITE,"sans-serif-medium");heading.setPadding(u(10),0,0,u(18));side.addView(heading);
        if(profile){LinearLayout card=new LinearLayout(c);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(u(8),0,0,u(24));
        card.addView(new Avatar(c),new LinearLayout.LayoutParams(u(56),u(56)));
        LinearLayout who=new LinearLayout(c);who.setOrientation(LinearLayout.VERTICAL);who.addView(text(name,19,WHITE,"sans-serif-medium"));
        TextView d=text(detail,14,0xFF9AA5A7,"sans-serif");LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(-2,-2);dp.topMargin=u(4);who.addView(d,dp);
        LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-2,-2);wp.leftMargin=u(14);card.addView(who,wp);side.addView(card);}
        LinearLayout group=group(c);side.addView(group,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<categories.size();i++){if(i>0)group.addView(separator(c,u(56)));View item=new CategoryItem(c,categories.get(i),i);group.addView(item,new LinearLayout.LayoutParams(-1,u(52)));items.add(item);}
        for(int i=0;i<items.size();i++){items.get(i).setNextFocusUpId(items.get(Math.max(0,i-1)).getId());items.get(i).setNextFocusDownId(items.get(Math.min(items.size()-1,i+1)).getId());}
        // Right: the category's title and rows.
        LinearLayout main=new LinearLayout(c);main.setOrientation(LinearLayout.VERTICAL);main.setPadding(u(56),u(40),u(56),u(20));main.setClipChildren(false);main.setClipToPadding(false);
        LayoutParams mp=new LayoutParams(-1,-1);mp.leftMargin=u(400);addView(main,mp);
        title=text("",30,WHITE,"sans-serif-medium");title.setPadding(u(14),0,0,u(4));main.addView(title);
        // The scroll view has no padding of its own (a padded, clipping ScrollView hid half of the focused
        // row on real TVs); the rows carry the breathing room, and the fading-edge length keeps a margin
        // above/below the focused row while scrolling.
        scroll=new ScrollView(c);scroll.setVerticalScrollBarEnabled(false);scroll.setClipChildren(true);scroll.setClipToPadding(true);scroll.setPadding(0,0,0,0);
        scroll.setVerticalFadingEdgeEnabled(true);scroll.setFadingEdgeLength(u(48));
        rows=new LinearLayout(c);rows.setOrientation(LinearLayout.VERTICAL);rows.setClipChildren(false);rows.setClipToPadding(false);rows.setPadding(u(14),u(18),u(14),u(18));scroll.addView(rows);main.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView hint=text(profile?"▲ ▼ pilih   ·   ◀ ▶ kategori / tetapan   ·   OK buka   ·   BACK tutup":"▲ ▼ pilih   ·   ◀ ▶ laras / kategori   ·   OK ubah   ·   BACK kembali",13,MUTED,"sans-serif");LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,-2);hp.topMargin=u(16);hp.leftMargin=u(14);main.addView(hint,hp);
        render(0);
    }
    private int u(float v){return Math.round(v*unit);}
    /** A dark rounded group holding rows (iOS grouped list). */
    private LinearLayout group(Context c){LinearLayout g=new LinearLayout(c);g.setOrientation(LinearLayout.VERTICAL);g.setPadding(u(5),u(5),u(5),u(5));GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(u(24));bg.setColor(GROUP);g.setBackground(bg);g.setClipChildren(false);g.setClipToPadding(false);return g;}
    /** Hairline between rows, indented past the icon. */
    private View separator(Context c,int indent){View v=new View(c);v.setBackgroundColor(SEP);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,Math.max(1,u(1)));p.leftMargin=indent;p.rightMargin=u(14);v.setLayoutParams(p);return v;}
    private TextView text(String value,float px,int color,String family){TextView t=new TextView(getContext());t.setText(value);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTextColor(color);t.setTypeface(Fonts.of(family,Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}

    void focusStart(){items.get(selected).requestFocus();}
    void open(int index){render(Math.max(0,Math.min(categories.size()-1,index)));focusStart();}
    /** Re-read the current category's rows (after a change), keeping the focused row. */
    void refresh(){
        int focusedRow=-1;for(int i=0;i<rowViews.size();i++)if(rowViews.get(i).isFocused())focusedRow=i;
        int y=scroll.getScrollY();render(selected);scroll.scrollTo(0,y);
        if(focusedRow>=0&&!rowViews.isEmpty())rowViews.get(Math.min(focusedRow,rowViews.size()-1)).requestFocus();
    }
    /** BACK: rows → categories → close. */
    void back(){
        View f=findFocus();
        if(f!=null&&rowViews.contains(f)){items.get(selected).requestFocus();return;}
        onClose.run();
    }
    private void render(int index){
        selected=index;Category cat=categories.get(index);if(!TextUtils.equals(title.getText(),cat.name()))title.setText(cat.name());
        rows.removeAllViews();rowViews.clear();List<Row> list;
        try{list=cat.rows().get();}catch(RuntimeException e){list=new ArrayList<>();list.add(Row.of("Tidak dapat dibaca",String.valueOf(e.getMessage()),null));}
        List<View> focusable=new ArrayList<>();
        // Captions start a new group (shown as a small grey heading above it), like iOS sections.
        LinearLayout group=null;
        for(Row r:list){
            if(r.control() instanceof Caption){group=null;TextView cap=text(r.title().toUpperCase(new java.util.Locale("ms","MY")),12,MUTED,"sans-serif-medium");cap.setLetterSpacing(.06f);cap.setPadding(u(18),u(16),u(18),u(8));rows.addView(cap);continue;}
            if(group==null){group=group(getContext());LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,-2);gp.bottomMargin=u(6);rows.addView(group,gp);}
            else group.addView(separator(getContext(),r.glyph()!=null?u(62):u(18)));
            RowView v=new RowView(getContext(),r);group.addView(v,new LinearLayout.LayoutParams(-1,u(54)));v.setNextFocusLeftId(items.get(index).getId());focusable.add(v);rowViews.add(v);}
        for(int i=0;i<focusable.size();i++){View v=focusable.get(i);v.setNextFocusUpId(focusable.get(Math.max(0,i-1)).getId());v.setNextFocusDownId(focusable.get(Math.min(focusable.size()-1,i+1)).getId());}
        for(View item:items){item.setNextFocusRightId(focusable.isEmpty()?item.getId():focusable.get(0).getId());item.invalidate();}
        scroll.scrollTo(0,0);
    }

    private View firstRow(){return rowViews.isEmpty()?null:rowViews.get(0);}
    /** "S+" disc in the accent colour. */
    private final class Avatar extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Avatar(Context c){super(c);}
        @Override protected void onDraw(Canvas canvas){
            float w=getWidth();paint.setShader(new LinearGradient(0,0,0,w,0xFFD0F590,0xFF8FC45A,Shader.TileMode.CLAMP));canvas.drawCircle(w/2,w/2,w/2,paint);paint.setShader(null);
            paint.setColor(INK);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(w*.38f);paint.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));
            Paint.FontMetrics fm=paint.getFontMetrics();canvas.drawText("S+",w/2,w/2-(fm.ascent+fm.descent)/2,paint);
        }
    }
    private final class CategoryItem extends LinearLayout {
        final int index;
        CategoryItem(Context c,Category cat,int index){
            super(c);this.index=index;setGravity(Gravity.CENTER_VERTICAL);setPadding(u(14),0,u(14),0);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setContentDescription(cat.name());setWillNotDraw(false);
            ImageView icon=new ImageView(c);icon.setImageBitmap(Icons.darkGlyph(cat.glyph(),u(68)));addView(icon,new LayoutParams(u(32),u(32)));
            TextView name=text(cat.name(),17,WHITE,"sans-serif");name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);LayoutParams np=new LayoutParams(0,-2,1);np.leftMargin=u(16);addView(name,np);
            setOnFocusChangeListener((v,f)->{if(f&&selected!=index)render(index);for(View item:items)item.invalidate();});
            setOnClickListener(v->{View first=firstRow();if(first!=null)first.requestFocus();});
            setOnKeyListener((v,key,e)->{if(e.getAction()==KeyEvent.ACTION_DOWN&&key==KeyEvent.KEYCODE_DPAD_LEFT)return true;return false;});
        }
        @Override protected void onDraw(Canvas canvas){
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);float r=u(19);
            if(isFocused()){p.setColor(FILL);canvas.drawRoundRect(0,0,getWidth(),getHeight(),r,r,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u(2.5f));p.setColor(WHITE);float i=p.getStrokeWidth()/2;canvas.drawRoundRect(i,i,getWidth()-i,getHeight()-i,r,r,p);}
            else if(selected==index){p.setColor(0xFF262628);canvas.drawRoundRect(0,0,getWidth(),getHeight(),r,r,p);}
        }
    }
    private final class RowView extends LinearLayout {
        final TextView title,value,chevron;final Switch toggle;final ControlView control;
        RowView(Context c,Row row){
            super(c);setGravity(Gravity.CENTER_VERTICAL);setPadding(u(14),0,u(16),0);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setClickable(true);
            if(row.glyph()!=null){ImageView icon=new ImageView(c);icon.setImageBitmap(Icons.darkGlyph(row.glyph(),u(64)));LayoutParams ip=new LayoutParams(u(32),u(32));ip.rightMargin=u(14);addView(icon,ip);}
            title=text(row.title(),18,WHITE,"sans-serif");title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);addView(title,new LayoutParams(0,-2,1));
            value=text(row.value()==null?"":row.value(),16,MUTED,"sans-serif");value.setMaxLines(1);value.setEllipsize(TextUtils.TruncateAt.END);value.setGravity(Gravity.END);value.setMaxWidth(u(420));
            LayoutParams vp=new LayoutParams(-2,-2);vp.leftMargin=u(16);addView(value,vp);
            if(row.control()!=null){
                control=new ControlView(c,row.control());toggle=null;chevron=null;
                boolean slider=row.control() instanceof Slider;LayoutParams cp=new LayoutParams(slider?0:-2,u(34),slider?1.4f:0);cp.leftMargin=u(24);addView(control,cp);
                if(slider){value.setMinWidth(u(52));removeView(value);LayoutParams vp2=new LayoutParams(-2,-2);vp2.leftMargin=u(14);addView(value,vp2);}
                setOnKeyListener((v,key,e)->{if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
                    if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){control.nudge(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1);value.setText(control.label());setContentDescription(row.title()+", "+control.label());return true;}
                    return false;});
                value.setText(control.label());if(!slider)value.setVisibility(GONE);
            }else if(row.toggle()!=null){control=null;toggle=new Switch(c,row.toggle());LayoutParams sp=new LayoutParams(u(50),u(30));sp.leftMargin=u(12);addView(toggle,sp);chevron=null;}
            else{control=null;toggle=null;chevron=text(row.action()==null?"":"›",22,0xFF5A5A5E,"sans-serif");LayoutParams cp=new LayoutParams(-2,-2);cp.leftMargin=u(12);addView(chevron,cp);}
            String desc=row.title()+(control!=null?", "+control.label():row.toggle()!=null?(row.toggle()?", hidup":", mati"):row.value()==null||row.value().isEmpty()?"":", "+row.value());setContentDescription(desc);
            style(false);
            setOnFocusChangeListener((v,f)->style(f));
            setOnClickListener(v->{if(row.action()!=null)row.action().run();});
        }
        private void style(boolean focused){
            // iOS 26 on a TV: the focused row lifts to a lighter fill with a white ring; text stays white.
            GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(u(19));bg.setColor(focused?FILL:0x00000000);if(focused)bg.setStroke(u(2.5f),WHITE);setBackground(bg);
            title.setTextColor(WHITE);value.setTextColor(focused?0xFFC7C7CC:MUTED);if(chevron!=null)chevron.setTextColor(focused?0xFFC7C7CC:0xFF5A5A5E);
            if(control!=null){control.focused=focused;control.invalidate();}
        }
    }
    /** Slider (track + knob) or segmented control; changes apply as ◀ ▶ are pressed. */
    private final class ControlView extends View {
        private final Control c;private int value;boolean focused;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        ControlView(Context ctx,Control c){super(ctx);this.c=c;value=c instanceof Slider s?s.value():c instanceof Segment g?g.selected():0;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void nudge(int dir){
            if(c instanceof Slider s){int next=Math.max(0,Math.min(s.max(),value+dir*s.step()));if(next!=value){value=next;s.change().accept(value);}}
            else if(c instanceof Segment g){int next=Math.max(0,Math.min(g.options().length-1,value+dir));if(next!=value){value=next;g.pick().accept(value);}}
            invalidate();
        }
        String label(){if(c instanceof Slider s)return Math.round(value*100f/Math.max(1,s.max()))+"%";if(c instanceof Segment g)return value>=0&&value<g.options().length?g.options()[value]:"";return "";}
        @Override protected void onMeasure(int w,int h){
            if(c instanceof Segment g){paint.setTextSize(u(15));float total=0;for(String o:g.options())total+=paint.measureText(o)+u(30);setMeasuredDimension(Math.round(total+u(4)),resolveSize(u(34),h));return;}
            super.onMeasure(w,h);
        }
        @Override protected void onDraw(Canvas canvas){
            float w=getWidth(),h=getHeight();
            if(c instanceof Slider s){
                float track=u(6),y=h/2,r=u(11),x0=r,x1=w-r,x=x0+(x1-x0)*value/Math.max(1f,s.max());
                paint.setColor(0xFF3A3A3C);canvas.drawRoundRect(x0,y-track/2,x1,y+track/2,track/2,track/2,paint);
                paint.setColor(Accent.color);canvas.drawRoundRect(x0,y-track/2,x,y+track/2,track/2,track/2,paint);
                paint.setColor(0xFFFFFFFF);paint.setShadowLayer(u(2),0,u(1),0x66000000);canvas.drawCircle(x,y,r,paint);paint.clearShadowLayer();
            }else if(c instanceof Segment g){
                paint.setColor(0xFF2C2C2E);canvas.drawRoundRect(0,0,w,h,u(9),u(9),paint);
                paint.setTextSize(u(15));paint.setTextAlign(Paint.Align.CENTER);float x=u(2);Paint.FontMetrics fm=paint.getFontMetrics();
                for(int i=0;i<g.options().length;i++){String o=g.options()[i];float ow=paint.measureText(o)+u(30);
                    if(i==value){paint.setColor(0xFF636366);canvas.drawRoundRect(x,u(2),x+ow,h-u(2),u(7),u(7),paint);}
                    paint.setColor(i==value?WHITE:0xFFC7C7CC);paint.setTypeface(Fonts.of(i==value?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
                    canvas.drawText(o,x+ow/2,h/2-(fm.ascent+fm.descent)/2,paint);x+=ow;}
            }
        }
    }
    /** iOS-style switch: lime (Shelby+ accent) when on. */
    private final class Switch extends View {
        private final boolean on;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Switch(Context c,boolean on){super(c);this.on=on;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas canvas){
            float w=getWidth(),h=getHeight(),r=h/2;paint.setColor(on?Accent.color:0xFF39393D);canvas.drawRoundRect(0,0,w,h,r,r,paint);
            paint.setColor(0xFFFFFFFF);float knob=r-u(3);canvas.drawCircle(on?w-r:r,r,knob,paint);
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getKeyCode()==KeyEvent.KEYCODE_BACK){if(event.getAction()==KeyEvent.ACTION_UP)back();return true;}
        return super.dispatchKeyEvent(event);
    }
    static ViewGroup.LayoutParams fill(){return new FrameLayout.LayoutParams(-1,-1);}
}
