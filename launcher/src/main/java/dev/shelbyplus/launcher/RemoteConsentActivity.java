package dev.shelbyplus.launcher;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Asked on the TV when the phone remote wants arrows, OK and typing: the TV owner says yes once, with the real remote. */
public final class RemoteConsentActivity extends Activity {
    private float unit;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        unit=Math.min(getResources().getDisplayMetrics().widthPixels/1280f,getResources().getDisplayMetrics().heightPixels/720f);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xB3000000);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER_HORIZONTAL);box.setPadding(u(36),u(30),u(36),u(28));
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xFF1C1C1E);bg.setCornerRadius(u(28));box.setBackground(bg);
        box.addView(text("Benarkan telefon kawal TV?",26,0xFFFFFFFF,"sans-serif-medium"));
        TextView sub=text("Telefon yang dibuka remote shelby+ akan boleh guna anak panah, OK, Kembali dan menaip di TV ini. Boleh dimatikan semula di Tetapan → Remote telefon.",15,0xFF9AA5A7,"sans-serif");
        sub.setGravity(Gravity.CENTER);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(u(520),-2);sp.topMargin=u(12);box.addView(sub,sp);
        LinearLayout buttons=new LinearLayout(this);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);bp.topMargin=u(26);box.addView(buttons,bp);
        TextView no=button("Tidak",false),yes=button("Benarkan",true);
        buttons.addView(no,new LinearLayout.LayoutParams(u(180),u(52)));LinearLayout.LayoutParams yp=new LinearLayout.LayoutParams(u(180),u(52));yp.leftMargin=u(16);buttons.addView(yes,yp);
        no.setOnClickListener(v->finish());
        yes.setOnClickListener(v->{new LauncherPreferences(this).phoneKeyboard(true);finish();});
        root.addView(box,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));setContentView(root);
        yes.requestFocus();
    }
    private int u(float v){return Math.round(v*unit);}
    private TextView text(String s,float px,int color,String family){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTypeface(Typeface.create(family,Typeface.NORMAL));return t;}
    private TextView button(String label,boolean primary){
        TextView b=text(label,17,primary?0xFF0B0F0C:0xFFFFFFFF,"sans-serif-medium");b.setGravity(Gravity.CENTER);b.setFocusable(true);b.setClickable(true);
        Runnable paint=()->{GradientDrawable d=new GradientDrawable();d.setCornerRadius(u(26));d.setColor(primary?0xFFD0F590:0xFF2C2C2E);if(b.isFocused())d.setStroke(u(3),0xFFFFFFFF);b.setBackground(d);};
        paint.run();b.setOnFocusChangeListener((v,f)->paint.run());return b;
    }
}
