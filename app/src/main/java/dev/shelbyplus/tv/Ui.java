package dev.shelbyplus.tv;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;

final class Ui {
    static final int BG=Color.rgb(11,16,20), FG=Color.rgb(240,245,236), LIME=Color.rgb(204,248,122);
    static int dp(Context c,int n){return (int)(n*c.getResources().getDisplayMetrics().density);}
    static LinearLayout page(Activity a) {
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ScrollView scroll=new ScrollView(a);LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(a,40),dp(a,26),dp(a,40),dp(a,26));box.setBackgroundColor(BG);scroll.addView(box);a.setContentView(scroll);return box;
    }
    static TextView text(Context c,String s,int size){TextView v=new TextView(c);v.setText(s);v.setTextColor(FG);v.setTextSize(size);v.setPadding(0,8,0,8);return v;}
    static TextView title(LinearLayout b,String s){TextView v=text(b.getContext(),s,30);v.setTypeface(null,Typeface.BOLD);b.addView(v);return v;}
    static void note(LinearLayout b,String s){b.addView(text(b.getContext(),s,16));}
    static Button button(LinearLayout box,String text,Runnable action){Button b=button(box.getContext(),text,action);box.addView(b);return b;}
    static Button button(Context c,String text,Runnable action){
        Button b=new Button(c);b.setText(text);b.setAllCaps(false);b.setTextColor(FG);b.setTextSize(17);b.setPadding(20,8,20,8);
        StateListDrawable states=new StateListDrawable();
        for(int mode:new int[]{android.R.attr.state_focused,android.R.attr.state_pressed,0}) {
            GradientDrawable d=new GradientDrawable();d.setColor(mode==0?Color.rgb(29,40,46):Color.rgb(65,83,48));d.setCornerRadius(dp(c,12));d.setStroke(dp(c,mode==0?1:3),mode==0?Color.rgb(49,64,70):LIME);
            states.addState(mode==0?new int[]{}:new int[]{mode},d);
        }
        b.setBackground(states);b.setMinHeight(dp(c,56));b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,4,0,8);b.setLayoutParams(p);return b;
    }
    static void toast(Context c,String s){Toast.makeText(c,s,Toast.LENGTH_LONG).show();}
    static void pin(Activity a,Runnable onSuccess){
        Store s=Store.get(a);LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(24,12,24,12);
        EditText input=new EditText(a);input.setHint("PIN ibu bapa · 6 digit");input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);box.addView(input);
        EditText confirm=new EditText(a);boolean setup=!s.hasPin();
        if(setup){confirm.setHint("Ulang PIN baharu");confirm.setInputType(input.getInputType());box.addView(confirm);}
        AlertDialog d=new AlertDialog.Builder(a).setTitle(setup?"Ibu bapa: tetapkan PIN pertama":"Kawasan ibu bapa").setMessage(setup?"Simpan PIN ini. Jangan benarkan anak menetapkan PIN atau memadankan telefon.":"5 cubaan gagal akan menangguhkan cubaan selama 60 saat.").setView(box).setNegativeButton("Batal",null).setPositiveButton("Teruskan",null).create();
        d.setOnShowListener(v->d.getButton(-1).setOnClickListener(w->{
            try{
                String pin=input.getText().toString();
                if(setup){if(!pin.equals(confirm.getText().toString()))throw new IllegalArgumentException("PIN tidak sepadan");s.setPin(pin);}
                else if(!s.checkPin(pin))throw new IllegalArgumentException("PIN salah atau cuba lagi selepas 60 saat");
                d.dismiss();onSuccess.run();
            }catch(RuntimeException e){toast(a,e.getMessage());}
        }));d.show();
    }
}
