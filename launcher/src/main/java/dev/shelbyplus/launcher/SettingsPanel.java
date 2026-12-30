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
        super(c);this.unit=unit;this.categories=categories;this.onClose=onClose;setClickable(true); // A nested panel fully covers the one below.
        // The wallpaper, blurred and dimmed, behind everything (tvOS settings over the Home backdrop).
        setBackground(new Glass(this,0,0).bar().tint(0x8C060A12));
        android.util.DisplayMetrics dm=c.getResources().getDisplayMetrics();int W=dm.widthPixels,H=dm.heightPixels;
        int padX=Math.round(W*.05f),gap=Math.round(W*.0125f),sideW=Math.round(W*.225f),rightW=profile?Math.round(W*.245f):0,top=Math.round(H*(profile?.215f:.17f)),bottom=Math.round(H*.06f);
        // Header: eyebrow, big title, one line of description.
        LinearLayout head=new LinearLayout(c);head.setOrientation(LinearLayout.VERTICAL);LayoutParams hp=new LayoutParams(-1,-2);hp.leftMargin=padX;hp.topMargin=Math.round(H*.055f);addView(head,hp);
        if(profile){
            TextView eyebrow=text("TETAPAN  ·  SHELBY+",12,0xD9E6EBEE,"sans-serif-medium");eyebrow.setLetterSpacing(.16f);head.addView(eyebrow);
            TextView heading=text(headingText,46,WHITE,"sans-serif-medium");heading.setLetterSpacing(-.01f);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,-2);tp.topMargin=u(6);head.addView(heading,tp);
            TextView sub=text("Sesuaikan rupa, solat, bola, remote dan TV ini.",15,0xB3E6EBEE,"sans-serif");LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=u(8);head.addView(sub,sp);
        }else{
            TextView heading=text(headingText,28,WHITE,"sans-serif-medium");head.addView(heading);
            TextView sub=text("Wi-Fi, bunyi, paparan dan lain-lain untuk TV ini.",15,0xB3E6EBEE,"sans-serif");LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=u(8);head.addView(sub,sp);
        }
        // Left: the categories in a glass panel.
        LinearLayout side=new LinearLayout(c);side.setOrientation(LinearLayout.VERTICAL);side.setPadding(u(10),u(12),u(10),u(12));side.setBackground(new Glass(side,u(24),Math.max(1,u(1))));side.setClipChildren(false);side.setClipToPadding(false);
        LayoutParams lp=new LayoutParams(sideW,-1);lp.leftMargin=padX;lp.topMargin=top;lp.bottomMargin=bottom;addView(side,lp);
        for(int i=0;i<categories.size();i++){View item=new CategoryItem(c,categories.get(i),i);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,u(48));if(i>0)ip.topMargin=u(4);side.addView(item,ip);items.add(item);}
        for(int i=0;i<items.size();i++){items.get(i).setNextFocusUpId(items.get(Math.max(0,i-1)).getId());items.get(i).setNextFocusDownId(items.get(Math.min(items.size()-1,i+1)).getId());}
        // Middle: the category's title, description and rows.
        LinearLayout main=new LinearLayout(c);main.setOrientation(LinearLayout.VERTICAL);main.setPadding(u(24),u(22),u(24),u(16));main.setClipChildren(false);main.setClipToPadding(false);main.setBackground(new Glass(main,u(24),Math.max(1,u(1))));
        LayoutParams mp=new LayoutParams(-1,-1);mp.leftMargin=padX+sideW+gap;mp.rightMargin=padX+(rightW>0?rightW+gap:0);mp.topMargin=top;mp.bottomMargin=bottom;addView(main,mp);
        title=text("",26,WHITE,"sans-serif-medium");title.setPadding(u(6),0,0,0);main.addView(title);
        about=text("",14,0xB3E6EBEE,"sans-serif");about.setPadding(u(6),u(6),0,0);main.addView(about);
        // The scroll view has no padding of its own (a padded, clipping ScrollView hid half of the focused
        // row on real TVs); the rows carry the breathing room, and the fading-edge length keeps a margin
        // above/below the focused row while scrolling.
        scroll=new ScrollView(c);scroll.setVerticalScrollBarEnabled(false);scroll.setClipChildren(true);scroll.setClipToPadding(true);scroll.setPadding(0,0,0,0);
        scroll.setVerticalFadingEdgeEnabled(true);scroll.setFadingEdgeLength(u(40));
        scroll.setOutlineProvider(android.view.ViewOutlineProvider.BOUNDS);scroll.setClipToOutline(true); // rows never show outside the list (under the hint)
        rows=new LinearLayout(c);rows.setOrientation(LinearLayout.VERTICAL);rows.setClipChildren(false);rows.setClipToPadding(false);rows.setPadding(u(4),u(14),u(4),u(14));scroll.addView(rows);main.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView hint=text(profile?"▲ ▼ pilih   ·   ◀ ▶ kategori / tetapan   ·   OK buka   ·   BACK tutup":"▲ ▼ pilih   ·   ◀ ▶ laras / kategori   ·   OK ubah   ·   BACK kembali",12,0x99E6EBEE,"sans-serif");LinearLayout.LayoutParams hlp=new LinearLayout.LayoutParams(-2,-2);hlp.topMargin=u(10);hlp.leftMargin=u(6);main.addView(hint,hlp);
        // Right (main settings only): a live preview of Home, and who/what this is.
        if(profile){
            LinearLayout right=new LinearLayout(c);right.setOrientation(LinearLayout.VERTICAL);LayoutParams rp=new LayoutParams(rightW,-1,Gravity.END);rp.rightMargin=padX;rp.topMargin=top;rp.bottomMargin=bottom;addView(right,rp);
            LinearLayout card=new LinearLayout(c);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(u(18),u(18),u(18),u(18));card.setBackground(new Glass(card,u(24),Math.max(1,u(1))));right.addView(card,new LinearLayout.LayoutParams(-1,-2));
            card.addView(text("Pratonton",19,WHITE,"sans-serif-medium"));TextView ps=text("Home dengan tetapan sekarang",13,0xB3E6EBEE,"sans-serif");LinearLayout.LayoutParams psp=new LinearLayout.LayoutParams(-2,-2);psp.topMargin=u(4);card.addView(ps,psp);
            preview=new Preview(c);LinearLayout.LayoutParams pvp=new LinearLayout.LayoutParams(-1,Math.round((rightW-u(36))*9f/16f));pvp.topMargin=u(14);card.addView(preview,pvp);
            LinearLayout who=new LinearLayout(c);who.setGravity(Gravity.CENTER_VERTICAL);who.setPadding(u(18),u(16),u(18),u(16));who.setBackground(new Glass(who,u(24),Math.max(1,u(1))));
            LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-1,-2);wp.topMargin=gap;right.addView(who,wp);
            who.addView(new Avatar(c),new LinearLayout.LayoutParams(u(48),u(48)));
            LinearLayout names=new LinearLayout(c);names.setOrientation(LinearLayout.VERTICAL);names.addView(text(name,18,WHITE,"sans-serif-medium"));
            TextView d=text(detail,13,0xB3E6EBEE,"sans-serif");d.setMaxLines(2);LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(-2,-2);dp.topMargin=u(4);names.addView(d,dp);
            LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-2,1);np.leftMargin=u(14);who.addView(names,np);
        }
        render(0);
    }
    private TextView about;private Preview preview;
    /** One line under each category title. */
    private static String describe(String category){
        switch(category){
            case "Waktu solat & Azan":return "Zon JAKIM, azan, peringatan dan Ramadan.";
            case "Bola sepak":return "Pasukan kegemaran, liga dan Pusat Bola.";
            case "Home & paparan":return "Gaya Home, widget, dok, bunyi klik dan gerakan.";
            case "Wallpaper & cuaca":return "Wallpaper, warna langit, aksen dan kesan cuaca.";
            case "Jam & skrin rehat":return "Format jam, mod jam dan skrin rehat bila TV tidak disentuh.";
            case "Remote telefon":return "Kawal TV dari telefon dengan kod QR.";
            case "Tetapan TV":return "Wi-Fi, bunyi, paparan dan lain-lain TV ini.";
            case "ADB Tools":return "Alat lanjutan: lumpuhkan aplikasi, kebenaran.";
            case "Tentang & kemas kini":return "Versi, kemas kini dari GitHub, TV ini dan sumber data.";
            default:return "";
        }
    }
    /** A small Home: blurred wallpaper, three glass cards and the app row, focus ring in the accent colour. */
    private final class Preview extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Preview(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas canvas){
            float w=getWidth(),h=getHeight(),r=u(12);android.graphics.Path clip=new android.graphics.Path();clip.addRoundRect(new android.graphics.RectF(0,0,w,h),r,r,android.graphics.Path.Direction.CW);canvas.save();canvas.clipPath(clip);
            android.graphics.Bitmap b=Glass.sharp!=null?Glass.sharp:Glass.current();
            if(b!=null){float s=Math.max(w/b.getWidth(),h/b.getHeight());android.graphics.Matrix m=new android.graphics.Matrix();m.setScale(s,s);m.postTranslate((w-b.getWidth()*s)/2,(h-b.getHeight()*s)/2);canvas.drawBitmap(b,m,p);}
            else{p.setColor(0xFF101826);canvas.drawRect(0,0,w,h,p);}
            float pad=w*.05f,cw=(w-pad*2-pad*.8f)/3,ch=h*.24f,ty=h*.12f;
            for(int i=0;i<3;i++){float x=pad+i*(cw+pad*.4f);p.setColor(0x4D141A28);canvas.drawRoundRect(x,ty,x+cw,ty+ch,u(5),u(5),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x33FFFFFF);canvas.drawRoundRect(x,ty,x+cw,ty+ch,u(5),u(5),p);p.setStyle(Paint.Style.FILL);}
            int n=7;float tg=w*.018f,tw=(w-pad*2-tg*(n-1))/n,th=tw*.6f,y=h*.62f;
            for(int i=0;i<n;i++){float x=pad+i*(tw+tg);p.setColor(i==n-1?0x40FFFFFF:0xCC2A3445);canvas.drawRoundRect(x,y,x+tw,y+th,u(3),u(3),p);}
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.5f,u(1.5f)));p.setColor(Accent.color);canvas.drawRoundRect(pad-u(2),y-u(2),pad+tw+u(2),y+th+u(2),u(4),u(4),p);p.setStyle(Paint.Style.FILL);
            canvas.restore();p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x33FFFFFF);canvas.drawRoundRect(.5f,.5f,w-.5f,h-.5f,r,r,p);p.setStyle(Paint.Style.FILL);
        }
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
        if(preview!=null)preview.invalidate();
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
        String why=describe(cat.name());about.setText(why);about.setVisibility(why.isEmpty()?GONE:VISIBLE);if(preview!=null)preview.invalidate();
        rows.removeAllViews();rowViews.clear();List<Row> list;
        try{list=cat.rows().get();}catch(RuntimeException e){list=new ArrayList<>();list.add(Row.of("Tidak dapat dibaca",String.valueOf(e.getMessage()),null));}
        List<View> focusable=new ArrayList<>();
        // Captions start a new group (shown as a small grey heading above it), like iOS sections.
        for(Row r:list){
            if(r.control() instanceof Caption){TextView cap=text(r.title().toUpperCase(new java.util.Locale("ms","MY")),12,0x99E6EBEE,"sans-serif-medium");cap.setLetterSpacing(.1f);cap.setPadding(u(10),u(14),u(10),u(8));rows.addView(cap);continue;}
            // Each row is its own rounded card, like tvOS.
            RowView v=new RowView(getContext(),r);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,u(54));rp.bottomMargin=u(8);rows.addView(v,rp);v.setNextFocusLeftId(items.get(index).getId());focusable.add(v);rowViews.add(v);}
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
        final int index;private TextView name;
        CategoryItem(Context c,Category cat,int index){
            super(c);this.index=index;setGravity(Gravity.CENTER_VERTICAL);setPadding(u(14),0,u(14),0);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setContentDescription(cat.name());setWillNotDraw(false);
            ImageView icon=new ImageView(c);icon.setImageBitmap(Icons.darkGlyph(cat.glyph(),u(68)));addView(icon,new LayoutParams(u(32),u(32)));
            name=text(cat.name(),17,WHITE,"sans-serif");name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);LayoutParams np=new LayoutParams(0,-2,1);np.leftMargin=u(16);addView(name,np);
            setOnFocusChangeListener((v,f)->{if(f&&selected!=index)render(index);for(View item:items)item.invalidate();animate().scaleX(f?1.03f:1f).scaleY(f?1.03f:1f).setDuration(140).start();});
            setOnClickListener(v->{View first=firstRow();if(first!=null)first.requestFocus();});
            setOnKeyListener((v,key,e)->{if(e.getAction()==KeyEvent.ACTION_DOWN&&key==KeyEvent.KEYCODE_DPAD_LEFT)return true;return false;});
        }
        @Override protected void onDraw(Canvas canvas){
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);float r=u(19);
            if(isFocused()){p.setColor(0xF2FFFFFF);p.setShadowLayer(u(10),0,u(4),0x66000000);canvas.drawRoundRect(0,0,getWidth(),getHeight(),r,r,p);p.clearShadowLayer();}
            else if(selected==index){p.setColor(0x1FFFFFFF);canvas.drawRoundRect(0,0,getWidth(),getHeight(),r,r,p);}
            name.setTextColor(isFocused()?INK:WHITE);
        }
    }
    private final class RowView extends LinearLayout {
        final TextView title,value,chevron;final Switch toggle;final ControlView control;
        RowView(Context c,Row row){
            super(c);setGravity(Gravity.CENTER_VERTICAL);setPadding(u(14),0,u(16),0);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setClickable(true);
            if(row.glyph()!=null){ImageView icon=new ImageView(c);icon.setImageBitmap(Icons.darkGlyph(row.glyph(),u(64)));LayoutParams ip=new LayoutParams(u(32),u(32));ip.rightMargin=u(14);addView(icon,ip);}
            title=text(row.title(),18,WHITE,"sans-serif");title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);addView(title,new LayoutParams(0,-2,1));
            value=text(row.value()==null?"":row.value(),16,MUTED,"sans-serif");value.setMaxLines(1);value.setEllipsize(TextUtils.TruncateAt.END);value.setGravity(Gravity.END);value.setMaxWidth(u(300)); // the title (what the row is) wins over a long value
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
            GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(u(16));bg.setColor(focused?0xF2FFFFFF:0x12FFFFFF);if(!focused)bg.setStroke(Math.max(1,u(1)),0x14FFFFFF);setBackground(bg);
            setElevation(focused?u(8):0);setScaleX(focused?1.015f:1f);setScaleY(focused?1.015f:1f);
            title.setTextColor(focused?INK:WHITE);value.setTextColor(focused?0xFF3A4048:0xB3E6EBEE);if(chevron!=null)chevron.setTextColor(focused?0xFF3A4048:0x80E6EBEE);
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
