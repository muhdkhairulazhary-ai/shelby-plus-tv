package dev.shelbyplus.launcher;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * "Susun widget" (Mockup Z5-4): every Desktop widget with an on/off switch. OK turns one on or off; RIGHT picks it
 * up (gold), then UP/DOWN moves it and OK, LEFT or BACK puts it down. Changes show on Home straight away.
 */
final class DesktopWidgetsEditor {
    private DesktopWidgetsEditor(){}

    static void show(Activity a,List<DesktopWidgets.Item> start,Consumer<List<DesktopWidgets.Item>> changed){
        float unit=Math.max(.5f,a.getResources().getDisplayMetrics().widthPixels/1920f);
        List<DesktopWidgets.Item> items=new ArrayList<>(start);
        LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);
        TextView hint=new TextView(a);hint.setTextColor(0xB3E6EBEE);hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.round(20*unit));hint.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));
        hint.setText("OK hidup/tutup  ·  ▶ angkat untuk alih  ·  ▲▼ alih  ·  OK letak");
        List<Row> rows=new ArrayList<>();int[] moving={-1};boolean[] swallowBack={false};
        Runnable[] rebind=new Runnable[1];
        rebind[0]=()->{for(int i=0;i<rows.size();i++)rows.get(i).bind(items.get(i),moving[0]==i);};
        for(int i=0;i<items.size();i++){
            Row r=new Row(a,unit);rows.add(r);final int[] at={i};
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(Math.round(560*unit),Math.round(66*unit));lp.bottomMargin=Math.round(6*unit);list.addView(r,lp);
            r.setOnKeyListener((v,code,e)->{
                int idx=rows.indexOf(r);
                boolean ok=code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER;
                if(code==KeyEvent.KEYCODE_BACK&&e.getAction()==KeyEvent.ACTION_UP&&swallowBack[0]){swallowBack[0]=false;return true;}
                if(moving[0]==idx){
                    if(ok){if(e.getAction()==KeyEvent.ACTION_UP){moving[0]=-1;rebind[0].run();}return true;}
                    if(e.getAction()!=KeyEvent.ACTION_DOWN)return code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN||code==KeyEvent.KEYCODE_DPAD_LEFT;
                    if(code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN){
                        int to=DesktopWidgets.move(items,idx,code==KeyEvent.KEYCODE_DPAD_UP?-1:1);
                        if(to!=idx){moving[0]=to;rebind[0].run();rows.get(to).requestFocus();changed.accept(new ArrayList<>(items));}
                        return true;
                    }
                    if(code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_BACK){swallowBack[0]=code==KeyEvent.KEYCODE_BACK;moving[0]=-1;rebind[0].run();return true;}
                    return true;
                }
                if(ok&&e.getAction()==KeyEvent.ACTION_UP){
                    DesktopWidgets.Item it=items.get(idx);items.set(idx,new DesktopWidgets.Item(it.key(),!it.on()));rebind[0].run();changed.accept(new ArrayList<>(items));return true;
                }
                if(ok)return true;
                if(code==KeyEvent.KEYCODE_DPAD_RIGHT&&e.getAction()==KeyEvent.ACTION_DOWN){moving[0]=idx;rebind[0].run();return true;}
                return false;
            });
            r.setOnClickListener(v->{int idx=rows.indexOf(r);DesktopWidgets.Item it=items.get(idx);items.set(idx,new DesktopWidgets.Item(it.key(),!it.on()));rebind[0].run();changed.accept(new ArrayList<>(items));});
        }
        rebind[0].run();
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.addView(list);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,-2);hp.topMargin=Math.round(10*unit);box.addView(hint,hp);
        Sheet.Builder b=new Sheet.Builder(a).setTitle("Susun widget").setView(box)
            .setPositiveButton("Siap",null)
            .setNeutralButton("Asal semula",(d,w)->changed.accept(DesktopWidgets.parse(DesktopWidgets.DEFAULT)));
        b.show();
        if(!rows.isEmpty())rows.get(0).post(()->rows.get(0).requestFocus());
    }

    /** One widget: grip, name, switch. White when focused, gold while being moved. */
    private static final class Row extends View {
        private final float unit;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private String name="";private boolean on,moving;
        Row(Activity a,float unit){super(a);this.unit=unit;setFocusable(true);setClickable(true);}
        void bind(DesktopWidgets.Item it,boolean moving){name=DesktopWidgets.name(it.key());on=it.on();this.moving=moving;
            setContentDescription(name+(on?", hidup":", tutup")+(moving?", sedang dialih":""));invalidate();}
        @Override protected void onFocusChanged(boolean f,int d,android.graphics.Rect r){super.onFocusChanged(f,d,r);invalidate();}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=h*.3f;boolean f=isFocused();
            p.setStyle(Paint.Style.FILL);
            if(moving){p.setColor(0xFFFFD65A);c.drawRoundRect(0,0,w,h,r,r,p);}
            else if(f){p.setColor(0xFFF2F4F3);c.drawRoundRect(0,0,w,h,r,r,p);}
            int ink=moving||f?0xFF0B0E10:0xFFF2F4F3;
            p.setColor(moving||f?0x990B0E10:0x99E6EBEE);float gx=h*.42f;for(int i=0;i<3;i++){float y=h/2+(i-1)*h*.12f;c.drawRoundRect(gx-h*.16f,y-1.5f*unit,gx+h*.16f,y+1.5f*unit,2*unit,2*unit,p);}
            p.setColor(ink);p.setTextSize(h*.36f);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextAlign(Paint.Align.LEFT);
            Paint.FontMetrics fm=p.getFontMetrics();c.drawText(name,h*.8f,h/2-(fm.ascent+fm.descent)/2,p);
            if(moving){p.setTextSize(h*.26f);p.setTextAlign(Paint.Align.RIGHT);c.drawText("▲▼ alih",w-h*1.75f,h/2-(fm.ascent+fm.descent)/2*.72f,p);}
            float sw=h*.92f,sh=h*.52f,sx=w-sw-h*.3f,sy=(h-sh)/2;
            p.setColor(on?0xFF34C759:(moving||f?0x330B0E10:0x40FFFFFF));c.drawRoundRect(sx,sy,sx+sw,sy+sh,sh/2,sh/2,p);
            p.setColor(0xFFFFFFFF);float cx=on?sx+sw-sh/2:sx+sh/2;c.drawCircle(cx,sy+sh/2,sh/2-2.5f*unit,p);
        }
    }
}
