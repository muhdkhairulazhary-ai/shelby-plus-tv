package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** The Radio panel: tabs of Malaysian stations from Radio Browser, ★ favourites, OK plays (Mockup H). */
final class RadioPanel {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xB3E6EBEE,INK=0xFF0B0E10;
    private static final int COLUMNS=6;
    private final Activity activity;private final float unit;private final Runnable openNow;
    private Dialog dialog;private LinearLayout grid;private TextView status;private ScrollView scroll;private final List<TextView> tabs=new ArrayList<>();
    private int tab=0;private List<RadioStations.Station> all=new ArrayList<>();private View nowStrip;private TextView nowText;
    private final RadioService.Listener listener=this::paintNow;

    RadioPanel(Activity activity,float unit,Runnable openNow){this.activity=activity;this.unit=unit;this.openNow=openNow;}
    private int u(float v){return Math.round(v*unit);}
    boolean showing(){return dialog!=null&&dialog.isShowing();}

    void open(){
        if(activity.isFinishing())return;
        moved=false;focusFirst=false;
        dialog=new Dialog(activity,android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        FrameLayout root=new FrameLayout(activity);root.setBackgroundColor(0xB805080C);
        LinearLayout panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(u(34),u(28),u(34),u(20));
        panel.setBackground(new Glass(panel,u(30),Math.max(1,u(1))).tint(0xA6121A1F));
        FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,-1);pp.setMargins(u(64),u(40),u(64),u(36));root.addView(panel,pp);
        LinearLayout head=new LinearLayout(activity);head.setGravity(Gravity.BOTTOM);
        LinearLayout titles=new LinearLayout(activity);titles.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow=text("RADIO  ·  MALAYSIA",12,MUTED,"sans-serif-medium");eyebrow.setLetterSpacing(.16f);titles.addView(eyebrow);
        titles.addView(text("Radio",34,WHITE,"sans-serif-medium"));
        titles.addView(text("Stesen percuma. Pilih, dan ia terus main di Home.",14,MUTED,"sans-serif"));
        head.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        head.addView(text("★ kegemaran  ·  tahan OK untuk tambah atau buang",13,MUTED,"sans-serif"));
        panel.addView(head);
        LinearLayout tabRow=new LinearLayout(activity);tabRow.setClipChildren(false);tabRow.setPadding(u(4),u(6),u(4),u(6));
        for(int i=0;i<RadioStations.TABS.length;i++){final int at=i;TextView t=text(RadioStations.TABS[i],15,WHITE,"sans-serif-medium");t.setPadding(u(16),u(8),u(16),u(8));t.setFocusable(true);t.setId(View.generateViewId());
            t.setOnClickListener(v->select(at));t.setOnFocusChangeListener((v,f)->{if(f&&moved&&tab!=at)select(at);paintTabs();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);if(i>0)lp.leftMargin=u(8);tabRow.addView(t,lp);tabs.add(t);}
        HorizontalScrollView tabScroll=new HorizontalScrollView(activity);tabScroll.setHorizontalScrollBarEnabled(false);tabScroll.setClipChildren(false);tabScroll.addView(tabRow);
        LinearLayout.LayoutParams tsp=new LinearLayout.LayoutParams(-1,-2);tsp.topMargin=u(14);panel.addView(tabScroll,tsp);
        status=text("",15,MUTED,"sans-serif");LinearLayout.LayoutParams stp=new LinearLayout.LayoutParams(-2,-2);stp.topMargin=u(10);panel.addView(status,stp);
        scroll=new ScrollView(activity);scroll.setVerticalScrollBarEnabled(false);scroll.setClipToPadding(false);
        grid=new LinearLayout(activity);grid.setOrientation(LinearLayout.VERTICAL);grid.setPadding(u(8),u(10),u(8),u(14));grid.setClipChildren(false);scroll.addView(grid);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        // Now playing strip (only while the radio is on).
        LinearLayout strip=new LinearLayout(activity);strip.setGravity(Gravity.CENTER_VERTICAL);strip.setPadding(u(18),u(10),u(18),u(10));strip.setFocusable(true);
        strip.setBackground(new Glass(strip,u(18),Math.max(1,u(1))).tint(0x33FFFFFF));
        nowText=text("",17,WHITE,"sans-serif-medium");strip.addView(nowText,new LinearLayout.LayoutParams(0,-2,1));
        strip.addView(text("OK  buka  ·  ⏯ jeda",14,MUTED,"sans-serif"));
        strip.setOnClickListener(v->{dismiss();openNow.run();});
        strip.setOnFocusChangeListener((v,f)->((Glass)v.getBackground()).focused(f));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=u(8);panel.addView(strip,sp);nowStrip=strip;
        dialog.setContentView(root);
        dialog.setOnKeyListener((d,key,e)->{android.util.Log.i("ShelbyRadio","key "+key+" "+e.getAction()+" focus="+dialog.getCurrentFocus());if(e.getAction()==KeyEvent.ACTION_DOWN)moved=true;
            // OK on a station plays it (handled here too, so it works whichever view swallows the key).
            if((key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER)&&dialog.getCurrentFocus() instanceof Tile){Tile t=(Tile)dialog.getCurrentFocus();
                if(e.getAction()==KeyEvent.ACTION_DOWN){if(e.getRepeatCount()==1&&!t.longDone){t.longDone=true;t.performLongClick();}return true;} // held = favourite
                if(e.getAction()==KeyEvent.ACTION_UP){if((e.getFlags()&KeyEvent.FLAG_CANCELED_LONG_PRESS)==0&&!t.longDone)play(t.s);t.longDone=false;return true;}}
            if(if(e.getAction()==KeyEvent.ACTION_DOWN&&key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){RadioService.toggle(activity);return true;}return false;});
        dialog.setOnDismissListener(d->RadioService.unlisten(listener));
        RadioService.listen(listener);
        dialog.show();
        tab=RadioFavourites.load(activity).isEmpty()?1:0;paintTabs();paintNow();
        all=new ArrayList<>(RadioDirectory.cached());render();
        status.setText(all.isEmpty()?"Memuatkan stesen…":"");
        RadioDirectory.load(activity,list->{all=new ArrayList<>(list);if(tab==0&&RadioFavourites.load(activity).isEmpty())tab=1;paintTabs();render();status.setText("");},
            ()->status.setText("Senarai stesen tidak dapat dimuatkan. Semak internet."));
        focusFirst=true;View tabView=tabs.get(tab);tabView.postDelayed(()->{if(dialog!=null&&dialog.getCurrentFocus()==null)tabView.requestFocus();},600);
        if(grid.getChildCount()>0)render();
    }
    private boolean focusFirst,moved;
    void dismiss(){if(dialog!=null)dialog.dismiss();dialog=null;}
    private void select(int at){tab=at;paintTabs();render();}
    private void paintTabs(){for(int i=0;i<tabs.size();i++){TextView t=tabs.get(i);boolean f=t.isFocused(),on=i==tab;
        android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();g.setCornerRadius(u(18));g.setColor(f?0xF2FFFFFF:on?0x33FFFFFF:0x12FFFFFF);t.setBackground(g);t.setTextColor(f?INK:WHITE);}}
    private void paintNow(){
        if(nowStrip==null)return;RadioStations.Station s=RadioService.current();nowStrip.setVisibility(s==null?View.GONE:View.VISIBLE);
        if(s!=null)nowText.setText((RadioService.playing()?"▶  ":RadioService.buffering()?"…  ":"⏸  ")+s.name()+(RadioService.pausedForAzan()?"  ·  dijeda untuk azan":RadioService.error().isEmpty()?"  ·  siaran langsung":"  ·  "+RadioService.error()));
        for(int r=0;grid!=null&&r<grid.getChildCount();r++){ViewGroup row=(ViewGroup)grid.getChildAt(r);for(int i=0;i<row.getChildCount();i++)row.getChildAt(i).invalidate();}
    }
    private void render(){
        if(grid==null)return;grid.removeAllViews();
        List<RadioStations.Station> list=RadioStations.tab(all,tab,RadioFavourites.load(activity));
        if(list.isEmpty()&&!all.isEmpty())status.setText(tab==0?"Belum ada kegemaran. Pilih tab Semua, kemudian tahan OK pada stesen.":"Tiada stesen dalam kategori ini.");
        else if(!all.isEmpty())status.setText("");
        LinearLayout row=null;
        for(int i=0;i<list.size();i++){
            if(i%COLUMNS==0){row=new LinearLayout(activity);row.setClipChildren(false);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);if(i>0)rp.topMargin=u(16);grid.addView(row,rp);}
            Tile t=new Tile(list.get(i));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,u(150),1);if(i%COLUMNS>0)lp.leftMargin=u(14);row.addView(t,lp);
        }
        if(row!=null)for(int k=row.getChildCount();k<COLUMNS;k++){View pad=new View(activity);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,1,1);lp.leftMargin=u(14);row.addView(pad,lp);}
        // UP from the first row goes back to the tabs.
        if(grid.getChildCount()>0){ViewGroup first=(ViewGroup)grid.getChildAt(0);for(int i=0;i<first.getChildCount();i++)first.getChildAt(i).setNextFocusUpId(tabs.get(tab).getId());}
        scroll.scrollTo(0,0);
        // Like Apple TV, the first station is in focus as soon as the list is there.
        if(focusFirst&&grid.getChildCount()>0){focusFirst=false;View first=((ViewGroup)grid.getChildAt(0)).getChildAt(0);first.setFocusedByDefault(true);first.post(first::requestFocus);first.postDelayed(()->{if(!moved)first.requestFocus();},400);}
    }
    private void play(RadioStations.Station s){
        android.util.Log.i("ShelbyRadio","play "+s.name());
        if(s.astro()){openSyok(s);return;}
        RadioFavourites.last(activity,s);RadioService.play(activity,s);dismiss();openNow.run();
    }
    /** Astro stations play in Astro's own SYOK app (we never use their streams). */
    private void openSyok(RadioStations.Station s){
        android.content.pm.PackageManager pm=activity.getPackageManager();
        for(android.content.pm.ApplicationInfo a:pm.getInstalledApplications(0)){
            CharSequence label=pm.getApplicationLabel(a);if(label!=null&&label.toString().toUpperCase(java.util.Locale.ROOT).contains("SYOK")){
                android.content.Intent i=pm.getLeanbackLaunchIntentForPackage(a.packageName);if(i==null)i=pm.getLaunchIntentForPackage(a.packageName);
                if(i!=null){try{activity.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));dismiss();return;}catch(RuntimeException ignored){}}}
        }
        Toast.makeText(activity,s.name()+" ialah stesen Astro: pasang app SYOK dari Play Store untuk dengar.",Toast.LENGTH_LONG).show();
        try{activity.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("market://search?q=SYOK")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException ignored){}
    }

    /** One station: logo (or a tinted mark), name, a line of detail, ★ when it is a favourite. */
    private final class Tile extends View {
        final RadioStations.Station s;boolean longDone;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);private final int tint;
        Tile(RadioStations.Station s){super(activity);this.s=s;setFocusable(true);setContentDescription(s.name()+", "+s.subtitle());tint=RadioNowPlaying.colorFor(s.name());
            setOnClickListener(v->play(s));
            setOnLongClickListener(v->{boolean on=RadioFavourites.toggle(activity,s);Toast.makeText(activity,on?"★ "+s.name()+" ditambah ke Kegemaran":s.name()+" dibuang dari Kegemaran",Toast.LENGTH_SHORT).show();if(tab==0)render();else invalidate();return true;});
            setOnFocusChangeListener((v,f)->{animate().scaleX(f?1.07f:1f).scaleY(f?1.07f:1f).setDuration(140).start();setElevation(f?u(10):0);invalidate();});}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=u(18);boolean f=isFocused();
            p.setStyle(Paint.Style.FILL);p.setColor(f?0xF2FFFFFF:0x12FFFFFF);c.drawRoundRect(0,0,w,h,r,r,p);
            if(!f){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,u(1)));p.setColor(0x1AFFFFFF);c.drawRoundRect(.5f,.5f,w-.5f,h-.5f,r,r,p);p.setStyle(Paint.Style.FILL);}
            float pad=u(10);RectF art=new RectF(pad,pad,w-pad,h*.62f);
            Bitmap logo=RadioDirectory.logo(s.favicon(),this::invalidate);
            p.setColor(logo!=null?0xFFFFFFFF:tint);c.drawRoundRect(art,u(12),u(12),p);
            if(logo!=null){float sc=Math.min((art.width()-u(12))/logo.getWidth(),(art.height()-u(12))/logo.getHeight());float lw=logo.getWidth()*sc,lh=logo.getHeight()*sc;
                c.drawBitmap(logo,null,new RectF(art.centerX()-lw/2,art.centerY()-lh/2,art.centerX()+lw/2,art.centerY()+lh/2),p);}
            else{p.setColor(WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));p.setTextSize(u(24));c.drawText(RadioStations.initials(s.name()),art.centerX(),art.centerY()+u(9),p);}
            p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(u(14));p.setColor(f?INK:WHITE);
            c.drawText(TextUtils.ellipsize(s.name(),new android.text.TextPaint(p),w-pad*2,TextUtils.TruncateAt.END).toString(),w/2,h*.62f+u(22),p);
            p.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));p.setTextSize(u(11));p.setColor(f?0xFF3A4048:0x99E6EBEE);
            c.drawText(TextUtils.ellipsize(s.subtitle(),new android.text.TextPaint(p),w-pad*2,TextUtils.TruncateAt.END).toString(),w/2,h*.62f+u(40),p);
            if(RadioFavourites.has(activity,s)){p.setColor(0xFFFBBF24);p.setTextSize(u(16));p.setTextAlign(Paint.Align.RIGHT);c.drawText("★",art.right-u(6),art.top+u(18),p);}
            RadioStations.Station now=RadioService.current();
            if(now!=null&&now.id().equals(s.id())){p.setColor(0xFFEF4444);c.drawRoundRect(art.left+u(6),art.top+u(6),art.left+u(46),art.top+u(22),u(5),u(5),p);
                p.setColor(0xFFFFFFFF);p.setTextSize(u(10));p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));c.drawText("LIVE",art.left+u(26),art.top+u(18),p);}
        }
    }
    private TextView text(String value,float size,int color,String face){TextView t=new TextView(activity);t.setText(value);t.setTextColor(color);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(size));t.setTypeface(Fonts.of(face,Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}
}
