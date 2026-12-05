package dev.shelbyplus.launcher;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** macOS-style Spotlight: one search box for apps, settings and the favourite team's match. */
final class Spotlight extends FrameLayout {
    /** One thing to find. {@code keywords} are extra words that should also match (lower case). */
    record Result(String section,String title,String subtitle,Bitmap icon,String keywords,Runnable open) {}
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF9AA5A7;
    private final Activity activity;private final float unit;private final List<Result> all;
    private final EditText query;private final LinearLayout results;private final List<View> rows=new ArrayList<>();private Runnable firstOpen;

    Spotlight(Activity activity,float unit,int top,List<Result> all,Runnable close){
        super(activity);this.activity=activity;this.unit=unit;this.all=all;
        setBackground(new Glass(this,0,0).bar().tint(0x990B0F12));setClickable(true);setOnClickListener(v->close.run());
        LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);box.setClickable(true);box.setPadding(0,0,0,u(10));
        box.setBackground(new Glass(box,u(22),Math.max(1,u(1))).tint(0xA61C2224));
        LayoutParams lp=new LayoutParams(u(620),-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);lp.topMargin=top;addView(box,lp);
        LinearLayout bar=new LinearLayout(activity);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(u(20),u(14),u(20),u(14));
        View lens=new View(activity){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(Canvas c){float s=getWidth();p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(s*.09f);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xCCFFFFFF);c.drawCircle(s*.42f,s*.42f,s*.28f,p);c.drawLine(s*.63f,s*.63f,s*.9f,s*.9f,p);}};
        bar.addView(lens,new LinearLayout.LayoutParams(u(24),u(24)));
        query=new EditText(activity);query.setBackground(null);query.setTextColor(WHITE);query.setHintTextColor(0x80FFFFFF);query.setHint("Cari app, tetapan, pasukan…");query.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(24));
        query.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));query.setSingleLine(true);query.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setPadding(u(14),0,0,0);query.setContentDescription("Spotlight");query.setId(View.generateViewId());
        bar.addView(query,new LinearLayout.LayoutParams(0,-2,1));
        TextView hint=text("telefon boleh menaip",12,0x80FFFFFF,false);bar.addView(hint);
        box.addView(bar);
        View line=new View(activity);line.setBackgroundColor(0x1AFFFFFF);box.addView(line,new LinearLayout.LayoutParams(-1,Math.max(1,u(1))));
        results=new LinearLayout(activity);results.setOrientation(LinearLayout.VERTICAL);box.addView(results,new LinearLayout.LayoutParams(-1,-2));
        query.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            @Override public void onTextChanged(CharSequence s,int a,int b,int c){}
            @Override public void afterTextChanged(Editable s){render(s.toString());}
        });
        query.setOnEditorActionListener((v,action,e)->{if(firstOpen!=null){firstOpen.run();return true;}return false;});
        query.setOnKeyListener((v,key,e)->{if(e.getAction()==KeyEvent.ACTION_DOWN&&key==KeyEvent.KEYCODE_DPAD_DOWN&&!rows.isEmpty()){rows.get(0).requestFocus();return true;}return false;});
        render("");
    }
    void focusQuery(){query.requestFocus();}

    private int u(float v){return Math.round(v*unit);}
    private TextView text(String s,float px,int color,boolean medium){TextView t=new TextView(activity);t.setText(s);t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);t.setMaxLines(1);t.setEllipsize(TextUtils.TruncateAt.END);t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}

    /** Ranked matches: titles that start with the query first, then any word or keyword containing it; at most 8. */
    static List<Result> search(List<Result> all,String raw,int limit){
        String q=raw==null?"":raw.trim().toLowerCase(Locale.ROOT);List<Result> first=new ArrayList<>(),rest=new ArrayList<>();
        for(Result r:all){
            String t=r.title().toLowerCase(Locale.ROOT);
            if(q.isEmpty()){if(r.section().equals("CADANGAN"))first.add(r);continue;}
            if(r.section().equals("CADANGAN"))continue;
            if(t.startsWith(q))first.add(r);else if(t.contains(" "+q)||t.contains(q)||r.keywords().contains(q))rest.add(r);
        }
        first.addAll(rest);return first.size()>limit?new ArrayList<>(first.subList(0,limit)):first;
    }
    private void render(String q){
        results.removeAllViews();rows.clear();firstOpen=null;
        List<Result> found=search(all,q,8);
        if(found.isEmpty()){TextView none=text("Tiada hasil untuk \""+q.trim()+"\"",15,MUTED,false);none.setPadding(u(22),u(16),u(22),u(8));results.addView(none);return;}
        Map<String,List<Result>> grouped=new LinkedHashMap<>();for(Result r:found)grouped.computeIfAbsent(r.section(),k->new ArrayList<>()).add(r);
        for(Map.Entry<String,List<Result>> g:grouped.entrySet()){
            TextView head=text(g.getKey(),11,0x80FFFFFF,true);head.setLetterSpacing(.14f);head.setPadding(u(22),u(12),u(22),u(4));results.addView(head);
            for(Result r:g.getValue())results.addView(row(r));
        }
        firstOpen=found.get(0).open();
        for(int i=0;i<rows.size();i++){View v=rows.get(i);v.setNextFocusUpId(i==0?query.getId():rows.get(i-1).getId());v.setNextFocusDownId(rows.get(Math.min(rows.size()-1,i+1)).getId());}
    }
    private View row(Result r){
        LinearLayout row=new LinearLayout(activity){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);{setWillNotDraw(false);}
            @Override protected void onDraw(Canvas c){if(isFocused()){p.setColor(0xE63D8BFF);c.drawRoundRect(u(8),0,getWidth()-u(8),getHeight(),u(12),u(12),p);}}};
        row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(u(20),u(8),u(22),u(8));row.setFocusable(true);row.setFocusableInTouchMode(true);row.setId(View.generateViewId());
        row.setOnFocusChangeListener((v,f)->v.invalidate());row.setContentDescription(r.title()+", "+r.subtitle());row.setOnClickListener(v->r.open().run());
        ImageView icon=new ImageView(activity);icon.setImageBitmap(r.icon());icon.setScaleType(ImageView.ScaleType.FIT_CENTER);row.addView(icon,new LinearLayout.LayoutParams(u(34),u(34)));
        LinearLayout col=new LinearLayout(activity);col.setOrientation(LinearLayout.VERTICAL);col.addView(text(r.title(),17,WHITE,false));
        TextView sub=text(r.subtitle(),12,0xB3FFFFFF,false);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=u(3);col.addView(sub,sp);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=u(14);row.addView(col,cp);
        rows.add(row);return row;
    }
}
