package dev.shelbyplus.launcher;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** macOS-style Control Center: a glass panel under the menu bar with quick toggles and sliders. */
final class ControlCenter extends FrameLayout {
    interface Host { void inputs(); void remote(); void tvPage(int page); void close();
        /** Shortcuts in the fuller panel (Mockup Z2). */
        void clockSaver(); void search(); void prayers(); void football(); void radio(); void wallpaper(); void apps(); void update(); void settings(); }
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF9AA5A7,BLUE=0xFF3D8BFF;
    private final Activity activity;private final float unit;private final Host host;private final LauncherPreferences preferences;
    private final LinearLayout panel;private final List<Runnable> refreshers=new ArrayList<>();
    private View first;private final NowPlaying nowPlaying;

    ControlCenter(Activity activity,float unit,int right,int top,Host host){
        super(activity);this.activity=activity;this.unit=unit;this.host=host;preferences=new LauncherPreferences(activity);
        setBackgroundColor(0x40000000);setClickable(true);setOnClickListener(v->host.close());
        panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(u(14),u(14),u(14),u(14));panel.setClickable(true);
        panel.setBackground(new Glass(panel,u(24),Math.max(1,u(1))).tint(0x8C1C2224));
        LayoutParams lp=new LayoutParams(u(470),-2,Gravity.TOP|Gravity.END);lp.rightMargin=right;lp.topMargin=top;addView(panel,lp);
        TvControl tv=TvControl.get(activity);
        nowPlaying=new NowPlaying(activity,unit);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.bottomMargin=u(10);panel.addView(nowPlaying,np);
        nowPlaying.onVisibilityChanged(()->{if(panel.findFocus()==null&&first!=null)first.requestFocus();});

        LinearLayout big=row();
        Cell wifi=wide("wifi","Wi-Fi",()->{TvParse.WifiStatus w=tv.wifi();String net=TvHub.network(activity);return new Object[]{!net.startsWith("Tidak"),w!=null&&w.enabled()&&w.ssid()!=null&&!w.ssid().isEmpty()?w.ssid():net.startsWith("Tidak")?net:"Bersambung"};},()->host.tvPage(0));
        Cell bt=wide("bluetooth","Bluetooth",()->{Boolean on=tv.bluetoothOn();List<String[]> p=tv.paired();return new Object[]{on!=null&&on,on==null?"Tidak tersedia":!on?"Mati":p!=null&&!p.isEmpty()?p.get(0)[0]:"Hidup"};},()->host.tvPage(2));
        big.addView(wifi,weighted(0));big.addView(bt,weighted(u(10)));panel.addView(big,new LinearLayout.LayoutParams(-1,u(62)));first=wifi;
        LinearLayout big2=row();
        Cell saver=wide("jam","Mod jam",()->new Object[]{false,"Jam besar & waktu solat"},host::clockSaver);
        Cell clicks=wide("loceng","Bunyi klik",()->{int v=preferences.uiSound();return new Object[]{v>0,v==0?"Mati":v==1?"Perlahan":"Biasa"};},()->{int v=(preferences.uiSound()+1)%3;preferences.uiSound(v);UiSound.play(UiSound.SELECT);refresh();});
        big2.addView(saver,weighted(0));big2.addView(clicks,weighted(u(10)));LinearLayout.LayoutParams b2=new LinearLayout.LayoutParams(-1,u(62));b2.topMargin=u(10);panel.addView(big2,b2);

        LinearLayout four=row();
        four.addView(square("perisai","Sekat iklan",()->tv.adBlock()>0,()->{int s=tv.adBlock();if(s==-2){toast("Sekat iklan perlukan Android 9 ke atas.");return;}
            tv.adBlock(s>0?0:1,e->{if(e!=null)toast(e);else toast(s>0?"Sekat iklan dimatikan.":"Sekat iklan dihidupkan.");refresh();});}),weighted(0));
        four.addView(square("bulan","Skrin rehat",tv::restScreen,()->{boolean on=tv.restScreen();tv.restScreen(!on,e->{if(e!=null)toast(e);refresh();});}),weighted(u(10)));
        four.addView(square("input","Input",()->false,host::inputs),weighted(u(10)));
        four.addView(square("telefon","Remote",()->false,host::remote),weighted(u(10)));
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,u(80));fp.topMargin=u(10);panel.addView(four,fp);
        // Twelve quick tiles in all (Mockup Z2): the apps and pages people open most.
        LinearLayout four2=row();
        four2.addView(square("papan","Cari",()->false,host::search),weighted(0));
        four2.addView(square("azan","Solat",()->false,host::prayers),weighted(u(10)));
        four2.addView(square("bola","Bola",()->false,host::football),weighted(u(10)));
        four2.addView(square("bunyi","Radio",RadioService::playing,host::radio),weighted(u(10)));
        LinearLayout.LayoutParams fp2=new LinearLayout.LayoutParams(-1,u(80));fp2.topMargin=u(10);panel.addView(four2,fp2);
        LinearLayout four3=row();
        four3.addView(square("gambar","Wallpaper",()->false,host::wallpaper),weighted(0));
        four3.addView(square("apps","Aplikasi",()->false,host::apps),weighted(u(10)));
        four3.addView(square("kemas","Kemas kini",()->false,host::update),weighted(u(10)));
        four3.addView(square("tetapan","Tetapan",()->false,host::settings),weighted(u(10)));
        LinearLayout.LayoutParams fp3=new LinearLayout.LayoutParams(-1,u(80));fp3.topMargin=u(10);panel.addView(four3,fp3);

        panel.addView(new Slider("Kelantangan",()->new int[]{tv.volume(),tv.maxVolume()},d->{tv.volume(tv.volume()+d);}),block());
        panel.addView(new Slider("Azan",()->new int[]{preferences.azanVolume()/10,10},d->{int v=Math.max(2,Math.min(10,preferences.azanVolume()/10+d));preferences.azanVolume(v*10);}),block());
        panel.addView(new Segment(),block());
        refresh();
    }
    void focusFirst(){nowPlaying.refresh();if(nowPlaying.getVisibility()==VISIBLE&&nowPlaying.playButton().isFocusable())nowPlaying.playButton().requestFocus();else if(first!=null)first.requestFocus();}
    void refresh(){for(Runnable r:refreshers)r.run();}

    private int u(float v){return Math.round(v*unit);}
    private void toast(String s){Toast.makeText(activity,s,Toast.LENGTH_LONG).show();}
    private LinearLayout row(){LinearLayout r=new LinearLayout(activity);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private LinearLayout.LayoutParams weighted(int left){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);p.leftMargin=left;return p;}
    private LinearLayout.LayoutParams block(){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=u(10);return p;}
    private TextView text(float px,int color,boolean bold){TextView t=new TextView(activity);t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(px));t.setTypeface(Fonts.of(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);t.setMaxLines(1);t.setEllipsize(TextUtils.TruncateAt.END);t.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}

    /** Rounded tile: faint at rest, bright with a white ring when focused. */
    private class Cell extends LinearLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Cell(){super(activity);setWillNotDraw(false);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());
            setOnFocusChangeListener((v,f)->{invalidate();animate().scaleX(f?1.03f:1f).scaleY(f?1.03f:1f).setDuration(120).start();});}
        @Override protected void onDraw(Canvas c){
            RectF r=new RectF(0,0,getWidth(),getHeight());float rad=u(16);paint.setStyle(Paint.Style.FILL);paint.setColor(isFocused()?0x4DFFFFFF:0x1AFFFFFF);c.drawRoundRect(r,rad,rad,paint);
            paint.setStyle(Paint.Style.STROKE);float sw=isFocused()?u(2.5f):Math.max(1,u(1));paint.setStrokeWidth(sw);paint.setColor(isFocused()?0xFFFFFFFF:0x1AFFFFFF);r.inset(sw/2,sw/2);c.drawRoundRect(r,rad,rad,paint);
        }
    }
    /** Round icon: blue when the feature is on. */
    private class Dot extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final String spec;boolean on;
        Dot(String glyph){super(activity);GlyphPath.Glyph g=GlyphPath.GLYPHS.getOrDefault(glyph,GlyphPath.GLYPHS.get("apps"));spec=g.spec();}
        @Override protected void onDraw(Canvas c){float s=Math.min(getWidth(),getHeight());paint.setColor(on?BLUE:0x2EFFFFFF);c.drawCircle(s/2,s/2,s/2,paint);
            c.save();float k=s*.56f/24f;c.translate(s*.22f,s*.22f);c.scale(k,k);Icons.drawGlyph(c,spec,0xFFFFFFFF,2f);c.restore();}
    }
    private interface State { Object[] get(); }
    private interface Flag { boolean get(); }
    private Cell wide(String glyph,String title,State state,Runnable click){
        Cell cell=new Cell();cell.setOrientation(LinearLayout.HORIZONTAL);cell.setGravity(Gravity.CENTER_VERTICAL);cell.setPadding(u(12),0,u(10),0);
        Dot dot=new Dot(glyph);cell.addView(dot,new LinearLayout.LayoutParams(u(36),u(36)));
        LinearLayout col=new LinearLayout(activity);col.setOrientation(LinearLayout.VERTICAL);TextView t=text(15,WHITE,true);t.setText(title);col.addView(t);TextView sub=text(12,MUTED,false);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=u(3);col.addView(sub,sp);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.leftMargin=u(10);cell.addView(col,cp);
        cell.setOnClickListener(v->click.run());
        refreshers.add(()->{Object[] s=state.get();dot.on=(Boolean)s[0];dot.invalidate();sub.setText((String)s[1]);cell.setContentDescription(title+", "+s[1]);});
        return cell;
    }
    private Cell square(String glyph,String title,Flag state,Runnable click){
        Cell cell=new Cell();cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER);
        Dot dot=new Dot(glyph);cell.addView(dot,new LinearLayout.LayoutParams(u(34),u(34)));
        TextView t=text(12,WHITE,false);t.setText(title);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,-2);tp.topMargin=u(8);cell.addView(t,tp);
        cell.setOnClickListener(v->click.run());
        refreshers.add(()->{boolean on=state.get();dot.on=on;dot.invalidate();cell.setContentDescription(title+(on?", hidup":""));});
        return cell;
    }
    private interface Range { int[] get(); }
    private interface Step { void by(int delta); }
    /** Focus it, then LEFT/RIGHT to change. */
    private final class Slider extends Cell {
        private final Paint bar=new Paint(Paint.ANTI_ALIAS_FLAG);private final Range range;private final TextView value;private float fraction;
        Slider(String title,Range range,Step step){
            this.range=range;setOrientation(VERTICAL);setPadding(u(14),u(12),u(14),u(14));
            LinearLayout head=new LinearLayout(activity);TextView t=text(14,WHITE,true);t.setText(title);head.addView(t,new LinearLayout.LayoutParams(0,-2,1));value=text(13,MUTED,false);head.addView(value);addView(head);
            View track=new View(activity){@Override protected void onDraw(Canvas c){float h=getHeight(),w=getWidth();bar.setColor(0x2EFFFFFF);c.drawRoundRect(0,0,w,h,h/2,h/2,bar);bar.setColor(0xFFFFFFFF);c.drawRoundRect(0,0,Math.max(h,w*fraction),h,h/2,h/2,bar);}};
            LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,u(20));tp.topMargin=u(10);addView(track,tp);
            setOnKeyListener((v,key,e)->{if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){step.by(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1);update();track.invalidate();return true;}return false;});
            refreshers.add(()->{update();track.invalidate();});setContentDescription(title);
        }
        private void update(){int[] r=range.get();fraction=r[1]<=0?0:Math.max(0,Math.min(1,r[0]/(float)r[1]));value.setText(Math.round(fraction*100)+"%");}
    }
    /** "Tidur selepas": Mati / 30m / 1j / 2j, changed with LEFT/RIGHT. */
    private final class Segment extends Cell {
        private final Paint seg=new Paint(Paint.ANTI_ALIAS_FLAG);private final TextView sub;private int at;
        Segment(){
            setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(u(14),u(12),u(12),u(12));
            LinearLayout col=new LinearLayout(activity);col.setOrientation(VERTICAL);TextView t=text(14,WHITE,true);t.setText("Tidur selepas");col.addView(t);sub=text(12,MUTED,false);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=u(3);col.addView(sub,sp);
            addView(col,new LinearLayout.LayoutParams(0,-2,1));
            View pills=new View(activity){@Override protected void onDraw(Canvas c){
                float w=getWidth(),h=getHeight(),cw=w/SleepTimer.LABELS.length;seg.setColor(0x40000000);c.drawRoundRect(0,0,w,h,u(10),u(10),seg);
                seg.setTextSize(u(12));seg.setTextAlign(Paint.Align.CENTER);Paint.FontMetrics fm=seg.getFontMetrics();
                for(int i=0;i<SleepTimer.LABELS.length;i++){if(i==at){seg.setColor(0xE6FFFFFF);c.drawRoundRect(i*cw+u(3),u(3),(i+1)*cw-u(3),h-u(3),u(8),u(8),seg);}
                    seg.setColor(i==at?0xFF111111:0xCCFFFFFF);c.drawText(SleepTimer.LABELS[i],i*cw+cw/2,h/2-(fm.ascent+fm.descent)/2,seg);}}};
            addView(pills,new LinearLayout.LayoutParams(u(176),u(32)));
            setOnKeyListener((v,key,e)->{if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){int next=Math.max(0,Math.min(SleepTimer.CHOICES.length-1,at+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1)));
                    if(next!=at){SleepTimer.set(activity,SleepTimer.CHOICES[next]);if(next>0&&!TvControl.get(activity).adbReady())toast("Tidur selepas perlukan ADB Tools untuk menutup TV.");}refresh();return true;}return false;});
            refreshers.add(()->{at=SleepTimer.choice(activity);long end=SleepTimer.end(activity);
                String s=end==0?"TV tutup sendiri":"TV tutup pada "+Instant.ofEpochMilli(end).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm a",Locale.ENGLISH));
                sub.setText(s);pills.invalidate();setContentDescription("Tidur selepas, "+SleepTimer.LABELS[at]);});
        }
    }
}
