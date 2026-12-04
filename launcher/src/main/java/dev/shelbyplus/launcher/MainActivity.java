package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native TV home. Every visible app tile comes from the device's package manager. */
public final class MainActivity extends Activity {
    static final int INK=Color.rgb(11,15,18), WHITE=Color.rgb(242,244,243), MUTED=Color.rgb(143,154,156), ACCENT=Color.rgb(208,245,144);
    private static final int REQUEST_WALLPAPER=71, REQUEST_AZAN=72, REQUEST_AZAN_FAJR=73;
    private static final Locale MALAY=new Locale("ms","MY");
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private LauncherPreferences preferences;
    private Backdrop backdrop;
    private FrameLayout root;
    private LinearLayout home,dock;
    private HorizontalScrollView dockScroll;
    private TextView clock,date,heroEyebrow,heroTitle,heroTime,heroLeft,appsSubtitle,weatherLabel,weatherTemp,weatherCond,weatherSub,ramadanLabel,ramadanValue,ramadanNote;
    private LinearLayout heroMeta,today,footballRow,favDock;
    private WeatherIcon weatherIcon;private ProgressLine ramadanBar;
    private final List<View> favViews=new ArrayList<>();
    private View lastPill,lastFav,remoteButton,gridReturn;
    private float unit=1f;
    private String wallpaperKey="";private int wallpaperVersion=-1;
    private FootballPanel football;
    private PrayerChips chips;
    private final List<AppsCatalog.App> apps=new ArrayList<>();
    private final List<View> dockViews=new ArrayList<>();
    private List<AppsCatalog.App> dockApps=new ArrayList<>();
    private View clockSaver;private TextView saverClock,saverDate,saverPrayer;private long lastInput=android.os.SystemClock.elapsedRealtime(),saverMoved;
    private View appGrid,azanOverlay,lastDockFocus,settingsButton,allAppsButton,inputsButton;
    private boolean compact,resumed,loading,failed,receiverRegistered;
    private int reloadGeneration;
    private long nextDataRefresh;
    private Bitmap wallpaper;
    private final BroadcastReceiver packageChanges=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){loadApps();}};
    private final Runnable tick=new Runnable(){@Override public void run(){
        updateClockAndPrayer();syncAzanOverlay();updateClockSaver();
        if(android.os.SystemClock.elapsedRealtime()>=nextDataRefresh){nextDataRefresh=android.os.SystemClock.elapsedRealtime()+60_000;Prayers.ensureFresh(MainActivity.this,MainActivity.this::updateClockAndPrayer);football.refresh();
            String zone=Prayers.zone(MainActivity.this);if(!zone.isEmpty())Weather.refresh(MainActivity.this,zone,MainActivity.this::updateClockAndPrayer);
            Updater.check(MainActivity.this,false,error->updateBadge());updateBadge();}
        if(!wallpaperKey.equals(wantedWallpaper())||wallpaperVersion!=Wallpapers.version)loadWallpaper();
        if(resumed)handler.postDelayed(this,1000);
    }};

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        preferences=new LauncherPreferences(this);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        compact=getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<620;
        unit=Math.min(getResources().getDisplayMetrics().heightPixels/720f,getResources().getDisplayMetrics().widthPixels/1280f);
        try{buildHome();}catch(RuntimeException e){CrashLog.save(this,e);failed=true;showStartupError(e);return;}
        loadWallpaper();loadApps();
        IntentFilter filter=new IntentFilter();filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addDataScheme("package");
        if(Build.VERSION.SDK_INT>=33)registerReceiver(packageChanges,filter,Context.RECEIVER_EXPORTED);else registerReceiver(packageChanges,filter);
        AzanScheduler.schedule(this);receiverRegistered=true;
        String previous=CrashLog.takePrevious(this);
        if(!previous.isEmpty())handler.postDelayed(()->{if(!isFinishing())new AlertDialog.Builder(this).setTitle("Launcher terhenti sebelum ini").setMessage(previous).setPositiveButton("Tutup",null).show();},1200);
    }
    /** If Home cannot be built, show why (readable on the TV, no ADB needed) instead of a crash loop. */
    private void showStartupError(Throwable error){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(48),dp(36),dp(48),dp(36));box.setBackgroundColor(INK);
        TextView title=new TextView(this);title.setText("Shelby+ tidak dapat dibuka");title.setTextSize(24);title.setTextColor(WHITE);box.addView(title);
        TextView hint=new TextView(this);hint.setText("Ambil gambar skrin ini dan hantar kepada pembangun. Tekan OK untuk Tetapan TV.");hint.setTextSize(14);hint.setTextColor(MUTED);hint.setPadding(0,dp(8),0,dp(16));box.addView(hint);
        TextView trace=new TextView(this);trace.setText(CrashLog.describe(this,error));trace.setTextSize(12);trace.setTextColor(WHITE);trace.setTypeface(Typeface.MONOSPACE);
        ScrollView scroll=new ScrollView(this);scroll.addView(trace);scroll.setFocusable(true);scroll.setOnClickListener(v->safeIntent(new Intent(Settings.ACTION_SETTINGS),null));box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(box);scroll.requestFocus();
    }
    @Override protected void onResume(){super.onResume();if(failed)return;Screenshots.home=this::captureHome;{String z=Prayers.zone(this);if(!z.isEmpty())Weather.refresh(this,z,this::updateClockAndPrayer);}resumed=true;lastInput=android.os.SystemClock.elapsedRealtime();handler.removeCallbacks(tick);handler.post(tick);Prayers.ensureFresh(this,this::updateClockAndPrayer);football.refresh();}
    @Override protected void onPause(){homeFront=false;if(failed){super.onPause();return;}resumed=false;handler.removeCallbacks(tick);super.onPause();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);if(failed)return;lastInput=android.os.SystemClock.elapsedRealtime();if(clockSaver!=null)hideClockSaver();if(azanOverlay!=null)return;if(appGrid!=null)closeGrid();if(!dockViews.isEmpty())dockViews.get(Math.min(1,dockViews.size()-1)).requestFocus();}
    @Override public void onBackPressed(){if(failed){super.onBackPressed();return;}if(azanOverlay!=null)AzanService.stop(this);else if(appGrid!=null)closeGrid();else if(!dockViews.isEmpty())dockViews.get(0).requestFocus();}
    @Override public boolean onKeyDown(int code,KeyEvent event){if(failed)return super.onKeyDown(code,event);if(code==KeyEvent.KEYCODE_MENU&&azanOverlay==null){showSettings();return true;}return super.onKeyDown(code,event);}
    @Override protected void onDestroy(){resumed=false;if(Screenshots.home!=null)Screenshots.home=null;handler.removeCallbacksAndMessages(null);if(receiverRegistered)unregisterReceiver(packageChanges);if(failed){work.shutdownNow();super.onDestroy();return;}work.shutdownNow();football.close();super.onDestroy();}

    // ---------- screenshot of Home itself (instant, no permission) ----------
    private volatile boolean homeFront;
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);homeFront=focus&&resumed&&!failed;}
    private boolean captureHome(){
        if(!homeFront)return false;
        handler.post(()->{
            View v=getWindow().getDecorView();if(v.getWidth()<=0){Screenshots.fail("Skrin belum sedia");return;}
            Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
            try{android.view.PixelCopy.request(getWindow(),b,result->{if(result==android.view.PixelCopy.SUCCESS)work.execute(()->Screenshots.save(getApplicationContext(),b));else{b.recycle();Screenshots.fail("Gambar skrin gagal");}},handler);}
            catch(RuntimeException e){b.recycle();Screenshots.fail("Gambar skrin gagal");}
        });
        return true;
    }

    // ---------- small view helpers ----------
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color){TextView view=new TextView(this);view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setFontFeatureSettings("tnum");view.setIncludeFontPadding(false);return view;}
    private TextView label(String value){TextView v=text(value,10,MUTED);v.setLetterSpacing(.16f);v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;}
    private static Typeface face(String family){return Typeface.create(family,Typeface.NORMAL);}
    private LinearLayout vertical(){LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);return layout;}
    private LinearLayout horizontal(){LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.HORIZONTAL);layout.setGravity(Gravity.CENTER_VERTICAL);return layout;}
    private void spacer(LinearLayout box,int height){box.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height)));}
    private void setTextChanged(TextView view,CharSequence value){if(!TextUtils.equals(view.getText(),value))view.setText(value);}
    private String versionName(){try{String v=getPackageManager().getPackageInfo(getPackageName(),0).versionName;return v==null?"":v;}catch(Exception e){return "";}}

    // ---------- home ----------
    // Laid out on a 1280x720 design grid scaled to the screen (u()), so every TV looks the same.
    private int u(float v){return Math.round(v*unit);}
    private TextView utext(String value,float size,int color){TextView t=text(value,12,color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,size*unit);return t;}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private GradientDrawable rounded(float radius,int fill,int stroke){GradientDrawable d=new GradientDrawable();d.setCornerRadius(radius);d.setColor(fill);if(stroke!=0)d.setStroke(Math.max(1,u(1)),stroke);return d;}
    private TextView sectionTitle(LinearLayout parent,String title,TextView[] subtitleOut){
        LinearLayout row=horizontal();row.setGravity(Gravity.BOTTOM);TextView t=utext(title,19,WHITE);t.setTypeface(face("sans-serif-medium"));row.addView(t);
        TextView sub=utext("",12,MUTED);LinearLayout.LayoutParams p=lp(-2,-2);p.leftMargin=u(12);p.bottomMargin=u(2);row.addView(sub,p);subtitleOut[0]=sub;parent.addView(row);return t;
    }
    private HorizontalScrollView rowScroll(LinearLayout row){
        HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);scroll.setFillViewport(false);scroll.setFocusable(false);scroll.setClipToPadding(false);scroll.setClipChildren(false);
        row.setPadding(u(10),u(8),u(10),u(8));row.setClipChildren(false);row.setClipToPadding(false);scroll.addView(row,new HorizontalScrollView.LayoutParams(-2,-1));return scroll;
    }
    private void buildHome(){
        backdrop=new Backdrop(this);root=backdrop;setContentView(root);
        home=vertical();home.setClipChildren(false);home.setClipToPadding(false);root.addView(home,new FrameLayout.LayoutParams(-1,-1));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->applySafeArea(r-l,b-t));

        // Top bar: brand pill, clock in the middle, four round buttons.
        FrameLayout top=new FrameLayout(this);top.setClipChildren(false);home.addView(top,lp(-1,u(40)));
        LinearLayout brand=horizontal();brand.setPadding(u(16),0,u(18),0);brand.setBackground(rounded(u(20),0x17FFFFFF,0x24FFFFFF));
        TextView mark=utext("◉",13,WHITE);brand.addView(mark);
        TextView name=utext("shelby",17,WHITE);name.setTypeface(face("sans-serif-medium"));LinearLayout.LayoutParams np=lp(-2,-2);np.leftMargin=u(8);brand.addView(name,np);
        TextView plus=utext("+",19,ACCENT);plus.setTypeface(face("sans-serif-medium"));brand.addView(plus);
        top.addView(brand,new FrameLayout.LayoutParams(-2,-1,Gravity.START|Gravity.CENTER_VERTICAL));
        LinearLayout center=horizontal();clock=utext("—:—",20,0xFFE8ECEA);clock.setTypeface(face("sans-serif-light"));center.addView(clock);
        date=utext("",15,0xFF9AA5A7);date.setMaxLines(1);LinearLayout.LayoutParams dp1=lp(-2,-2);dp1.leftMargin=u(14);center.addView(date,dp1);
        top.addView(center,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));
        LinearLayout icons=horizontal();
        inputsButton=roundButton("inputs","Input TV",this::openInputs);icons.addView(inputsButton);
        remoteButton=roundButton("phone","Remote telefon",this::showRemote);icons.addView(remoteButton);
        allAppsButton=roundButton("grid","Semua aplikasi",this::showGrid);icons.addView(allAppsButton);
        settingsButton=roundButton("settings","Tetapan Shelby",this::showSettings);icons.addView(settingsButton);
        top.addView(icons,new FrameLayout.LayoutParams(-2,-1,Gravity.END|Gravity.CENTER_VERTICAL));

        // Hero (next prayer, or Berbuka/Imsak in Ramadan) and the "Hari ini" card.
        LinearLayout heroRow=horizontal();heroRow.setGravity(Gravity.TOP);heroRow.setClipChildren(false);LinearLayout.LayoutParams hp=lp(-1,-2);hp.topMargin=u(24);home.addView(heroRow,hp);
        LinearLayout hero=vertical();hero.setClipChildren(false);heroRow.addView(hero,new LinearLayout.LayoutParams(0,-2,1));
        heroEyebrow=utext("",12,MUTED);heroEyebrow.setLetterSpacing(.22f);heroEyebrow.setTypeface(face("sans-serif-medium"));hero.addView(heroEyebrow);
        heroTitle=utext("",84,WHITE);heroTitle.setTypeface(face("sans-serif-thin"));heroTitle.setLetterSpacing(-.02f);heroTitle.setMaxLines(1);LinearLayout.LayoutParams tp=lp(-2,-2);tp.topMargin=u(6);hero.addView(heroTitle,tp);
        heroMeta=horizontal();heroMeta.setGravity(Gravity.BOTTOM);heroTime=utext("",20,0xFFC9D0D1);heroTime.setTypeface(face("sans-serif-light"));heroMeta.addView(heroTime);
        heroLeft=utext("",20,ACCENT);heroLeft.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams lpl=lp(-2,-2);lpl.leftMargin=u(16);heroMeta.addView(heroLeft,lpl);
        LinearLayout.LayoutParams mp=lp(-2,-2);mp.topMargin=u(8);hero.addView(heroMeta,mp);
        chips=new PrayerChips(this);chips.setId(View.generateViewId());chips.setFocusable(true);chips.setFocusableInTouchMode(true);chips.setContentDescription("Waktu solat. Tekan OK untuk memilih zon.");chips.setOnClickListener(v->showZoneDialog());
        LinearLayout.LayoutParams cp=lp(-1,u(40));cp.topMargin=u(14);hero.addView(chips,cp);
        today=buildTodayCard();LinearLayout.LayoutParams wp=lp(u(300),-2);wp.leftMargin=u(24);heroRow.addView(today,wp);

        home.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));

        // Football pills.
        TextView[] fsub=new TextView[1];sectionTitle(home,"Bola sepak",fsub);fsub[0].setText("EPL · Liga Super");
        footballRow=horizontal();HorizontalScrollView fs=rowScroll(footballRow);LinearLayout.LayoutParams fl=lp(-1,u(76+16));fl.topMargin=u(4);home.addView(fs,fl);
        football=new FootballPanel(this,compact,unit);football.pills(footballRow,this::linkRows);

        // Apps: every launchable TV app, banners as they ship.
        TextView[] asub=new TextView[1];LinearLayout.LayoutParams gap=lp(-1,u(10));home.addView(new View(this),gap);sectionTitle(home,"Aplikasi",asub);appsSubtitle=asub[0];
        dock=horizontal();dockScroll=rowScroll(dock);LinearLayout.LayoutParams dl=lp(-1,u(84+16));dl.topMargin=u(4);home.addView(dockScroll,dl);
        dockScroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->v.setClipBounds(new android.graphics.Rect(-u(10),-u(10),r-l+u(10),b-t+u(10))));

        // Floating favourites dock.
        FrameLayout favWrap=new FrameLayout(this);favWrap.setClipChildren(false);LinearLayout.LayoutParams fw=lp(-1,u(64));fw.topMargin=u(10);home.addView(favWrap,fw);
        favDock=horizontal();favDock.setPadding(u(14),u(8),u(14),u(8));favDock.setBackground(rounded(u(32),0xBF1E2428,0x24FFFFFF));favDock.setClipChildren(false);favDock.setClipToPadding(false);
        favWrap.addView(favDock,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));
        drawDock();updateClockAndPrayer();
    }
    private LinearLayout buildTodayCard(){
        LinearLayout card=vertical();card.setPadding(u(22),u(18),u(22),u(20));card.setBackground(rounded(u(22),0x8C0E1317,0x1FFFFFFF));
        weatherLabel=utext("CUACA",11,MUTED);weatherLabel.setLetterSpacing(.18f);card.addView(weatherLabel);
        LinearLayout wx=horizontal();LinearLayout.LayoutParams wxp=lp(-1,-2);wxp.topMargin=u(8);card.addView(wx,wxp);
        weatherIcon=new WeatherIcon(this);wx.addView(weatherIcon,lp(u(40),u(40)));
        weatherTemp=utext("—",52,WHITE);weatherTemp.setTypeface(face("sans-serif-thin"));LinearLayout.LayoutParams tp=lp(-2,-2);tp.leftMargin=u(12);wx.addView(weatherTemp,tp);
        LinearLayout col=vertical();LinearLayout.LayoutParams cp=lp(0,-2);cp.weight=1;cp.leftMargin=u(12);wx.addView(col,cp);
        weatherCond=utext("",15,WHITE);weatherCond.setMaxLines(2);col.addView(weatherCond);weatherSub=utext("",13,MUTED);weatherSub.setMaxLines(2);LinearLayout.LayoutParams sp=lp(-2,-2);sp.topMargin=u(3);col.addView(weatherSub,sp);
        View line=new View(this);line.setBackgroundColor(0x1AFFFFFF);LinearLayout.LayoutParams ln=lp(-1,Math.max(1,u(1)));ln.topMargin=u(16);ln.bottomMargin=u(16);card.addView(line,ln);
        ramadanLabel=utext("RAMADAN",11,MUTED);ramadanLabel.setLetterSpacing(.18f);card.addView(ramadanLabel);
        LinearLayout ram=horizontal();ram.setGravity(Gravity.BOTTOM);LinearLayout.LayoutParams rp=lp(-1,-2);rp.topMargin=u(6);card.addView(ram,rp);
        ramadanValue=utext("",26,WHITE);ramadanValue.setTypeface(face("sans-serif-light"));ram.addView(ramadanValue,new LinearLayout.LayoutParams(0,-2,1));
        ramadanNote=utext("",12,MUTED);ram.addView(ramadanNote);
        ramadanBar=new ProgressLine(this);LinearLayout.LayoutParams bp=lp(-1,u(4));bp.topMargin=u(10);card.addView(ramadanBar,bp);
        card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);return card;
    }

    private void applySafeArea(int width,int height){
        if(home==null||width<=0||height<=0)return;int margin=preferences.screenMargin();
        int horizontal=width*margin/100,vertical=height*margin/100;
        if(home.getPaddingLeft()!=horizontal||home.getPaddingTop()!=vertical)home.setPadding(horizontal,(int)(vertical*.85f),horizontal,(int)(vertical*.7f));
    }
    private void revealDockCard(View card){
        if(!(card.getParent() instanceof LinearLayout)||!(card.getParent().getParent() instanceof HorizontalScrollView))return;
        HorizontalScrollView scroll=(HorizontalScrollView)card.getParent().getParent();LinearLayout row=(LinearLayout)card.getParent();
        scroll.post(()->{if(!card.isAttachedToWindow())return;
            int padding=u(10),left=card.getLeft()-padding,right=card.getRight()+padding;
            int current=scroll.getScrollX(),width=scroll.getWidth(),target=current;
            if(left<current)target=left;else if(right>current+width)target=right-width;
            target=Math.max(0,Math.min(target,Math.max(0,row.getWidth()-width)));
            if(preferences.reducedMotion())scroll.scrollTo(target,0);else scroll.smoothScrollTo(target,0);
        });
    }
    private Tile roundButton(String icon,String description,Runnable action){
        Tile button=new Tile(this,u(19));button.round=true;button.outlined=true;button.setContentDescription(description);Glyph glyph=new Glyph(this,icon);button.addView(glyph,new FrameLayout.LayoutParams(u(18),u(18),Gravity.CENTER));
        LinearLayout.LayoutParams p=lp(u(38),u(38));p.leftMargin=u(12);button.setLayoutParams(p);button.setOnClickListener(v->action.run());return button;
    }
    private void updateClockAndPrayer(){
        if(clock==null)return;long nowMs=System.currentTimeMillis();
        ZonedDateTime now=ZonedDateTime.now(PrayerTimes.ZONE);
        setTextChanged(clock,now.format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm a",Locale.ENGLISH)));
        Prayers.Snapshot snapshot=Prayers.snapshot(this);
        String dateText=now.format(DateTimeFormatter.ofPattern("EEEE, d MMM",MALAY));
        if(snapshot.hijriLabel()!=null&&!snapshot.hijriLabel().isEmpty())dateText+="  ·  "+snapshot.hijriLabel().replaceAll(" [0-9]+$","");setTextChanged(date,dateText);
        Prayers.RamadanInfo ramadan=Prayers.ramadan(this,nowMs);
        boolean ready=snapshot.nextEpochMillis()>0&&snapshot.times()!=null&&!snapshot.times().isEmpty();
        String zone=snapshot.zone();
        if(ramadan.active()&&ramadan.berbuka()>nowMs){
            hero("RAMADAN "+ramadan.year()+"  ·  HARI KE-"+ramadan.day()+"  ·  "+zone,"Berbuka",ramadan.berbuka(),nowMs);
        }else if(ramadan.active()&&ramadan.imsak()>nowMs&&ramadan.imsak()-nowMs<12*3_600_000L){
            hero("RAMADAN "+ramadan.year()+"  ·  "+zone,"Imsak",ramadan.imsak(),nowMs);
        }else if(ready){
            hero("SOLAT SETERUSNYA  ·  "+zone,snapshot.nextLabel(),snapshot.nextEpochMillis(),nowMs);
        }else{
            boolean hasToday=snapshot.times()!=null&&!snapshot.times().isEmpty();
            setTextChanged(heroEyebrow,zone.isEmpty()?"WAKTU SOLAT":"SOLAT SETERUSNYA  ·  "+zone);
            setTextChanged(heroTitle,zone.isEmpty()?"Assalamualaikum":hasToday?"Esok":"Jadual belum tersedia");
            setTextChanged(heroTime,zone.isEmpty()?"Pilih zon untuk waktu solat & azan":"");setTextChanged(heroLeft,"");
        }
        chips.snapshot=snapshot;chips.requestLayout();chips.invalidate();
        updateToday(zone,ramadan,nowMs);
    }
    private void hero(String eyebrow,String title,long at,long now){
        setTextChanged(heroEyebrow,eyebrow);setTextChanged(heroTitle,title);
        setTextChanged(heroTime,Instant.ofEpochMilli(at).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm a",Locale.ENGLISH)));
        long seconds=Math.max(0,(at-now)/1000);setTextChanged(heroLeft,String.format(Locale.ROOT,"dalam %d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60));
    }
    private void updateToday(String zone,Prayers.RamadanInfo ramadan,long now){
        if(today==null)return;
        Weather.Now w=zone.isEmpty()?null:Weather.cached(this,zone);
        WeatherInfo.Place place=WeatherInfo.place(zone);
        setTextChanged(weatherLabel,"CUACA"+(place==null?"":"  ·  "+place.name().toUpperCase(MALAY)));
        if(w!=null&&w.fresh(now)){
            setTextChanged(weatherTemp,w.temp()+"°");setTextChanged(weatherCond,WeatherInfo.describe(w.code()));
            setTextChanged(weatherSub,"Maks "+w.max()+"°"+(w.rain()>=0?"  ·  Hujan "+w.rain()+"%":""));weatherIcon.set(WeatherInfo.icon(w.code()),w.day());
        }else{setTextChanged(weatherTemp,"—");setTextChanged(weatherCond,zone.isEmpty()?"Pilih zon dahulu":"Menunggu data");setTextChanged(weatherSub,zone.isEmpty()?"":"Open-Meteo");weatherIcon.set("cloud",true);}
        if(ramadan.active()){
            setTextChanged(ramadanLabel,"RAMADAN "+ramadan.year()+"  ·  HARI KE-"+ramadan.day());
            String fmt=preferences.clock24()?"HH:mm":"h:mm";
            setTextChanged(ramadanValue,ramadan.imsak()>0?"Imsak "+Instant.ofEpochMilli(ramadan.imsak()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(fmt,Locale.ENGLISH)):"Ramadan");
            setTextChanged(ramadanNote,ramadan.berbuka()>0?"Berbuka "+Instant.ofEpochMilli(ramadan.berbuka()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(fmt,Locale.ENGLISH)):"");
        }else if(ramadan.daysUntil()>=0){
            setTextChanged(ramadanLabel,"RAMADAN "+ramadan.year());setTextChanged(ramadanValue,"± "+ramadan.daysUntil()+" hari lagi");setTextChanged(ramadanNote,"anggaran");
        }else{setTextChanged(ramadanLabel,"RAMADAN");setTextChanged(ramadanValue,"—");setTextChanged(ramadanNote,"perlu jadual JAKIM");}
        ramadanBar.set(ramadan.progress());
        today.setContentDescription("Cuaca "+weatherTemp.getText()+" "+weatherCond.getText()+". "+ramadanLabel.getText()+" "+ramadanValue.getText());
    }

    // ---------- apps ----------
    private void loadApps(){
        if(loading)return;loading=true;
        work.execute(()->{List<AppsCatalog.App> loaded=AppsCatalog.load(this);handler.post(()->{if(isFinishing()||isDestroyed())return;loading=false;apps.clear();apps.addAll(loaded);drawDock();if(appGrid!=null){closeGrid();showGrid();}});});
    }
    private void drawDock(){
        if(dock==null)return;
        View previous=getCurrentFocus();boolean restoreDockFocus=azanOverlay==null&&clockSaver==null&&(previous==null||previous.getParent()==dock);
        Object restoreTag=previous!=null&&previous.getParent()==dock?previous.getTag():lastDockFocus==null?null:lastDockFocus.getTag();
        dock.removeAllViews();dockViews.clear();dockApps=AppsCatalog.dock(apps,preferences.pins(),preferences.hasPins());
        View input=shortcut("inputs","Input TV","HDMI & sumber",this::openInputs);input.setTag("__input");addDock(input);
        for(AppsCatalog.App app:dockApps)addDock(appTile(app,false));
        if(dockApps.isEmpty())addDock(shortcut("grid",loading?"Memuatkan aplikasi…":"Aplikasi anda","Buka semua aplikasi",this::showGrid));
        for(int i=0;i<dockViews.size();i++){
            View view=dockViews.get(i);view.setNextFocusLeftId(dockViews.get(Math.max(0,i-1)).getId());view.setNextFocusRightId(dockViews.get(Math.min(dockViews.size()-1,i+1)).getId());
            final int index=i;
            view.setOnKeyListener((v,key,event)->{
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){int next=Math.max(0,Math.min(dockViews.size()-1,index+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1)));dockViews.get(next).requestFocus();revealDockCard(dockViews.get(next));return true;}
                if(key==KeyEvent.KEYCODE_DPAD_UP){View pill=lastPill!=null&&lastPill.getVisibility()==View.VISIBLE?lastPill:football.first();if(pill!=null){pill.requestFocus();return true;}}
                if(key==KeyEvent.KEYCODE_DPAD_DOWN){View fav=lastFav!=null&&lastFav.isAttachedToWindow()?lastFav:favViews.isEmpty()?null:favViews.get(0);if(fav!=null){fav.requestFocus();return true;}}
                return false;
            });
        }
        drawFavourites();
        setTextChanged(appsSubtitle,apps.isEmpty()?"":apps.size()+" dipasang  ·  tahan OK untuk susun");
        if(!dockViews.isEmpty()){
            lastDockFocus=dockViews.get(Math.min(1,dockViews.size()-1));
            if(restoreTag!=null)for(View card:dockViews)if(restoreTag.equals(card.getTag())){lastDockFocus=card;break;}
            if(restoreDockFocus){lastDockFocus.requestFocus();revealDockCard(lastDockFocus);}
        }
        linkRows();
    }
    /** Pinned apps (or the first few) as round icons, then the all-apps chevron. */
    private void drawFavourites(){
        Object focusedTag=getCurrentFocus()!=null&&getCurrentFocus().getParent()==favDock?getCurrentFocus().getTag():null;
        favDock.removeAllViews();favViews.clear();
        Tile more=roundButton("down","Semua aplikasi",this::showGrid);more.setTag("__more");LinearLayout.LayoutParams mp=lp(u(46),u(46));more.setLayoutParams(mp);more.outlined=false;favDock.addView(more);favViews.add(more);
        int count=0;
        for(AppsCatalog.App app:dockApps){
            if(count>=6)break;if(app.icon()==null)continue;count++;
            Tile dot=new Tile(this,u(23));dot.round=true;dot.setTag(app.pkg());dot.setContentDescription(app.name()+" (kegemaran)");
            ImageView icon=new ImageView(this);icon.setImageBitmap(app.icon());icon.setScaleType(ImageView.ScaleType.FIT_CENTER);dot.addView(icon,new FrameLayout.LayoutParams(u(34),u(34),Gravity.CENTER));
            dot.setOnClickListener(v->{if(!AppsCatalog.launch(this,app.pkg()))toast("Aplikasi ini tidak dapat dibuka.");});dot.setOnLongClickListener(v->{appOptions(app);return true;});
            LinearLayout.LayoutParams p=lp(u(46),u(46));p.leftMargin=u(12);favDock.addView(dot,p);favViews.add(dot);
        }
        for(int i=0;i<favViews.size();i++){
            View v=favViews.get(i);((Tile)v).setFocusAction(()->lastFav=v);v.setNextFocusLeftId(favViews.get(Math.max(0,i-1)).getId());v.setNextFocusRightId(favViews.get(Math.min(favViews.size()-1,i+1)).getId());
            v.setOnKeyListener((view,key,event)->{
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(key==KeyEvent.KEYCODE_DPAD_DOWN){showGrid();return true;}
                if(key==KeyEvent.KEYCODE_DPAD_UP){View back=lastDockFocus!=null&&lastDockFocus.isAttachedToWindow()?lastDockFocus:dockViews.isEmpty()?null:dockViews.get(0);if(back!=null){back.requestFocus();revealDockCard(back);return true;}}
                return false;
            });
            if(focusedTag!=null&&focusedTag.equals(v.getTag()))v.requestFocus();
        }
    }
    /** Explicit vertical order: top buttons, prayer chips, football, apps, favourites. */
    private void linkRows(){
        if(chips==null||football==null)return;
        View firstPill=football.first();
        View[] headers={inputsButton,remoteButton,allAppsButton,settingsButton};
        for(int i=0;i<headers.length;i++){View h=headers[i];h.setNextFocusDownId(chips.getId());h.setNextFocusUpId(h.getId());h.setNextFocusLeftId(headers[Math.max(0,i-1)].getId());h.setNextFocusRightId(headers[Math.min(headers.length-1,i+1)].getId());}
        chips.setNextFocusUpId(settingsButton.getId());chips.setNextFocusLeftId(chips.getId());chips.setNextFocusRightId(chips.getId());
        if(firstPill!=null)chips.setNextFocusDownId(firstPill.getId());
        for(int i=0;i<footballRow.getChildCount();i++){
            View pill=footballRow.getChildAt(i);pill.setNextFocusUpId(chips.getId());
            if(!(pill.getTag() instanceof String)){pill.setTag("__pill");
                pill.setOnKeyListener((v,key,event)->{if(event.getAction()!=KeyEvent.ACTION_DOWN||key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;View back=lastDockFocus!=null&&lastDockFocus.isAttachedToWindow()?lastDockFocus:dockViews.isEmpty()?null:dockViews.get(0);if(back==null)return false;back.requestFocus();revealDockCard(back);return true;});
                pill.setOnFocusChangeListener(chain(pill.getOnFocusChangeListener(),(v,f)->{if(f){lastPill=v;revealDockCard(v);}}));}
        }
    }
    private static View.OnFocusChangeListener chain(View.OnFocusChangeListener a,View.OnFocusChangeListener b){return (v,f)->{if(a!=null)a.onFocusChange(v,f);b.onFocusChange(v,f);};}
    private void addDock(View card){LinearLayout.LayoutParams p=lp(u(150),-1);if(!dockViews.isEmpty())p.leftMargin=u(14);dock.addView(card,p);dockViews.add(card);}
    private Tile shortcut(String icon,String title,String subtitle,Runnable action){
        Tile card=new Tile(this,u(12));LinearLayout content=vertical();content.setGravity(Gravity.CENTER);Glyph glyph=new Glyph(this,icon);content.addView(glyph,lp(u(24),u(24)));
        TextView t=utext(title,14,WHITE);t.setGravity(Gravity.CENTER);LinearLayout.LayoutParams p=lp(-2,-2);p.topMargin=u(8);content.addView(t,p);card.addView(content,new FrameLayout.LayoutParams(-1,-1));
        card.setContentDescription(title);card.setOnClickListener(v->action.run());card.setFocusAction(()->setCaption(title+"  ·  "+subtitle));return card;
    }
    private View appTile(AppsCatalog.App app,boolean grid){
        Tile card=new Tile(this,grid?dp(14):u(12));card.setTag(app.pkg());card.setContentDescription(app.name());
        if(!grid&&app.banner()!=null){card.dimWhenIdle=true;ImageView art=new ImageView(this);art.setImageBitmap(app.banner());art.setScaleType(ImageView.ScaleType.CENTER_CROP);card.addView(art,new FrameLayout.LayoutParams(-1,-1));}
        else{
            LinearLayout content=vertical();content.setGravity(Gravity.CENTER);
            ImageView icon=new ImageView(this);icon.setImageBitmap(app.icon());icon.setScaleType(ImageView.ScaleType.FIT_CENTER);int size=grid?dp(44):u(36);content.addView(icon,new LinearLayout.LayoutParams(size,size));
            TextView name=grid?text(app.name(),12,WHITE):utext(app.name(),12,WHITE);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);name.setPadding(u(8),0,u(8),0);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=grid?dp(10):u(6);content.addView(name,np);
            card.addView(content,new FrameLayout.LayoutParams(-1,-1));
        }
        card.setOnClickListener(v->{lastDockFocus=card;if(!AppsCatalog.launch(this,app.pkg()))toast("Aplikasi ini tidak dapat dibuka. Cuba semula dari tetapan TV.");});
        card.setOnLongClickListener(v->{appOptions(app);return true;});card.setFocusAction(()->setCaption(app.name()));return card;
    }
    private void setCaption(String name){
        if(appsSubtitle==null)return;View focused=getCurrentFocus();int index=dockViews.indexOf(focused);
        if(index>=0)setTextChanged(appsSubtitle,name+"  ·  "+(index+1)+"/"+dockViews.size());
    }

    private void showGrid(){
        if(appGrid!=null||azanOverlay!=null)return;gridReturn=getCurrentFocus();
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout panel=vertical();panel.setPadding(home.getPaddingLeft(),home.getPaddingTop(),home.getPaddingRight(),home.getPaddingBottom());panel.setBackgroundColor(0xF50B0F12);panel.setClipChildren(false);
        LinearLayout heading=horizontal();TextView title=text("Semua aplikasi",compact?24:28,WHITE);title.setTypeface(face("sans-serif-light"));heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView count=text(apps.size()+" aplikasi  ·  tahan OK untuk pin",12,MUTED);LinearLayout.LayoutParams countParams=new LinearLayout.LayoutParams(-2,-2);countParams.rightMargin=dp(12);heading.addView(count,countParams);
        View close=roundButton("back","Kembali ke Home",this::closeGrid);heading.addView(close);panel.addView(heading,new LinearLayout.LayoutParams(-1,dp(48)));spacer(panel,compact?12:18);
        ScrollView scroll=new ScrollView(this);scroll.setClipChildren(false);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(5);grid.setClipChildren(false);grid.setPadding(dp(4),dp(6),dp(4),dp(12));scroll.addView(grid,new ScrollView.LayoutParams(-1,-2));
        List<View> tiles=new ArrayList<>();int width=(root.getWidth()-home.getPaddingLeft()-home.getPaddingRight()-dp(8))/5;
        for(AppsCatalog.App app:apps){View tile=appTile(app,true);GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=width-dp(14);p.height=dp(compact?96:112);p.setMargins(dp(7),dp(7),dp(7),dp(7));grid.addView(tile,p);tiles.add(tile);}
        for(int i=0;i<tiles.size();i++){View tile=tiles.get(i);int col=i%5;tile.setNextFocusLeftId(tiles.get(col==0?i:i-1).getId());tile.setNextFocusRightId(tiles.get(col==4||i+1>=tiles.size()?i:i+1).getId());tile.setNextFocusUpId(i>=5?tiles.get(i-5).getId():close.getId());int nextRow=(i/5+1)*5;tile.setNextFocusDownId(tiles.get(nextRow>=tiles.size()?i:Math.min(i+5,tiles.size()-1)).getId());}
        if(!tiles.isEmpty())close.setNextFocusDownId(tiles.get(0).getId());
        if(tiles.isEmpty()){TextView empty=text("Belum ada aplikasi TV yang boleh dibuka. Pasang aplikasi melalui Play Store pada TV anda.",16,MUTED);grid.addView(empty);}
        appGrid=panel;root.addView(panel,new FrameLayout.LayoutParams(-1,-1));if(!tiles.isEmpty())tiles.get(0).requestFocus();else close.requestFocus();
    }
    private void closeGrid(){if(appGrid!=null){root.removeView(appGrid);appGrid=null;home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);View back=gridReturn!=null&&gridReturn.isAttachedToWindow()?gridReturn:lastDockFocus;if(back!=null&&back.isAttachedToWindow())back.requestFocus();else if(!dockViews.isEmpty())dockViews.get(0).requestFocus();}}
    private void appOptions(AppsCatalog.App app){
        List<String> pins=new ArrayList<>(preferences.pins());boolean pinned=pins.contains(app.pkg());
        List<String> options=new ArrayList<>();options.add(pinned?"Nyahpin":"Pin ke hadapan");if(pinned){options.add("Alih ke kiri");options.add("Alih ke kanan");}options.add("Maklumat aplikasi");
        new AlertDialog.Builder(this).setTitle(app.name()).setItems(options.toArray(new String[0]),(dialog,which)->{
            String choice=options.get(which);
            if(choice.equals("Maklumat aplikasi")){safeIntent(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+app.pkg())),"Maklumat aplikasi tidak tersedia");return;}
            if(choice.equals("Pin ke hadapan")){pins.add(app.pkg());}
            else if(choice.equals("Nyahpin"))pins.remove(app.pkg());
            else{int at=pins.indexOf(app.pkg());int to=choice.equals("Alih ke kiri")?Math.max(0,at-1):Math.min(pins.size()-1,at+1);java.util.Collections.swap(pins,at,to);}
            preferences.pins(pins);drawDock();
        }).setNegativeButton("Tutup",null).show();
    }

    // ---------- clock screen (protects the panel when Home is left idle) ----------
    @Override public void onUserInteraction(){super.onUserInteraction();lastInput=android.os.SystemClock.elapsedRealtime();}
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(clockSaver!=null&&azanOverlay==null){
            int key=event.getKeyCode();
            if(key==KeyEvent.KEYCODE_VOLUME_UP||key==KeyEvent.KEYCODE_VOLUME_DOWN||key==KeyEvent.KEYCODE_VOLUME_MUTE)return super.dispatchKeyEvent(event);
            lastInput=android.os.SystemClock.elapsedRealtime();if(event.getAction()==KeyEvent.ACTION_UP)hideClockSaver();return true; // Wake only; never act on the key.
        }
        return super.dispatchKeyEvent(event);
    }
    private void updateClockSaver(){
        long now=android.os.SystemClock.elapsedRealtime();int minutes=preferences.clockSaver();
        if(clockSaver==null){
            if(minutes>0&&resumed&&hasWindowFocus()&&appGrid==null&&azanOverlay==null&&now-lastInput>=minutes*60_000L)showClockSaver();
            return;
        }
        ZonedDateTime time=ZonedDateTime.now(PrayerTimes.ZONE);
        setTextChanged(saverClock,time.format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm",Locale.ROOT)));
        setTextChanged(saverDate,time.format(DateTimeFormatter.ofPattern("EEEE, d MMMM",MALAY)));
        Prayers.Snapshot snapshot=Prayers.snapshot(this);
        setTextChanged(saverPrayer,snapshot.nextEpochMillis()>0?snapshot.nextLabel()+"  "+Instant.ofEpochMilli(snapshot.nextEpochMillis()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH)):"");
        if(now-saverMoved>=60_000)moveClockSaver();
    }
    private void showClockSaver(){
        lastDockFocus=getCurrentFocus()!=null&&getCurrentFocus().getParent()==dock?getCurrentFocus():lastDockFocus;
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(Color.BLACK);
        LinearLayout box=vertical();box.setGravity(Gravity.CENTER_HORIZONTAL);
        saverClock=text("",compact?84:104,WHITE);saverClock.setTypeface(face("sans-serif-thin"));saverClock.setAlpha(.82f);saverClock.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(saverClock,new LinearLayout.LayoutParams(-2,-2));
        spacer(box,10);saverDate=text("",compact?14:16,MUTED);saverDate.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(saverDate,new LinearLayout.LayoutParams(-2,-2));
        spacer(box,6);saverPrayer=text("",compact?14:16,ACCENT);saverPrayer.setAlpha(.8f);saverPrayer.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(saverPrayer,new LinearLayout.LayoutParams(-2,-2));
        screen.addView(box,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));screen.setContentDescription("Mod jam. Tekan mana-mana butang untuk kembali.");
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        clockSaver=screen;root.addView(screen,new FrameLayout.LayoutParams(-1,-1));saverMoved=android.os.SystemClock.elapsedRealtime();
        if(!preferences.reducedMotion()){screen.setAlpha(0);screen.animate().alpha(1).setDuration(800).start();}
        updateClockSaver();
    }
    /** Shift the clock a little every minute so no pixel shows the same thing for hours. */
    private void moveClockSaver(){
        if(clockSaver==null)return;View box=((ViewGroup)clockSaver).getChildAt(0);saverMoved=android.os.SystemClock.elapsedRealtime();
        float rangeX=Math.max(0,(root.getWidth()-box.getWidth())/2f-dp(40)),rangeY=Math.max(0,(root.getHeight()-box.getHeight())/2f-dp(30));
        box.setTranslationX((float)((Math.random()*2-1)*rangeX));box.setTranslationY((float)((Math.random()*2-1)*rangeY));
    }
    private void hideClockSaver(){
        if(clockSaver==null)return;root.removeView(clockSaver);clockSaver=null;
        home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if(lastDockFocus!=null&&lastDockFocus.isAttachedToWindow())lastDockFocus.requestFocus();else if(!dockViews.isEmpty())dockViews.get(0).requestFocus();
    }

    // ---------- azan on Home ----------
    private void syncAzanOverlay(){
        AzanService.Playing playing=AzanService.current();
        if(playing!=null&&azanOverlay==null&&resumed)showAzanOverlay(playing);
        else if(playing==null&&azanOverlay!=null)hideAzanOverlay();
    }
    private void showAzanOverlay(AzanService.Playing playing){
        if(clockSaver!=null)hideClockSaver();
        if(appGrid!=null)closeGrid();
        lastDockFocus=getCurrentFocus()!=null&&getCurrentFocus().getParent()==dock?getCurrentFocus():lastDockFocus;
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        boolean test="test".equals(playing.key());
        LinearLayout box=vertical();box.setGravity(Gravity.CENTER);box.setBackgroundColor(0xEB0B0F12);box.setFocusable(true);box.setFocusableInTouchMode(true);
        TextView eyebrow=label(test?"UJIAN AZAN":"MASUK WAKTU");eyebrow.setTextColor(ACCENT);eyebrow.setTextSize(12);eyebrow.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(eyebrow);spacer(box,18);
        TextView name=text(test?"Azan":playing.label(),compact?64:80,WHITE);name.setTypeface(face("sans-serif-thin"));name.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(name);spacer(box,14);
        String when=Instant.ofEpochMilli(playing.at()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH));
        TextView detail=text(test?"Bunyi seperti yang akan dimainkan pada waktu solat":when+(playing.zone().isEmpty()?"":"   ·   "+playing.zone()),compact?14:16,MUTED);detail.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(detail);spacer(box,compact?40:56);
        TextView hint=text("OK atau BACK untuk hentikan azan",compact?12:13,MUTED);hint.setAlpha(.8f);hint.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(hint);
        box.setContentDescription((test?"Ujian azan":"Masuk waktu "+playing.label())+". Tekan OK atau BACK untuk hentikan azan.");
        box.setOnKeyListener((v,key,event)->{
            if(key==KeyEvent.KEYCODE_VOLUME_UP||key==KeyEvent.KEYCODE_VOLUME_DOWN||key==KeyEvent.KEYCODE_VOLUME_MUTE)return false;
            if(event.getAction()==KeyEvent.ACTION_UP&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_BACK))AzanService.stop(this);
            return true;
        });
        box.setOnClickListener(v->AzanService.stop(this));
        azanOverlay=box;root.addView(box,new FrameLayout.LayoutParams(-1,-1));
        if(!preferences.reducedMotion()){box.setAlpha(0);box.animate().alpha(1).setDuration(300).start();}
        box.requestFocus();
    }
    private void hideAzanOverlay(){
        if(azanOverlay==null)return;root.removeView(azanOverlay);azanOverlay=null;
        home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if(lastDockFocus!=null&&lastDockFocus.isAttachedToWindow())lastDockFocus.requestFocus();else if(!dockViews.isEmpty())dockViews.get(0).requestFocus();
    }

    // ---------- settings ----------
    private void showSettings(){
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout box=vertical();box.setPadding(dp(28),dp(30),dp(28),dp(22));box.setBackgroundColor(0xFA111619);
        TextView title=text("Tetapan",compact?24:28,WHITE);title.setTypeface(face("sans-serif-light"));box.addView(title);spacer(box,compact?16:22);
        Prayers.Snapshot snapshot=Prayers.snapshot(this);
        section(box,"WAKTU SOLAT & AZAN");
        addSetting(box,"Zon waktu solat",snapshot.zone().isEmpty()?"Belum dipilih":snapshot.zone(),()->{dialog.dismiss();showZoneDialog();});
        Set<String> enabled=preferences.azanPrayers();
        addSetting(box,"Azan",!preferences.azan()?"Mati":enabled.isEmpty()?"Hidup  ·  tiada waktu dipilih":"Hidup  ·  "+prayerNames(enabled),()->{preferences.azan(!preferences.azan());AzanScheduler.schedule(this);if(!preferences.azan())AzanService.stop(this);dialog.dismiss();showSettings();});
        addSetting(box,"Waktu azan",enabled.size()==PrayerTimes.KEYS.length?"Semua 5 waktu":enabled.size()+" daripada 5 waktu",()->{dialog.dismiss();choosePrayers();});
        addSetting(box,"Suara azan",soundSummary(),()->{dialog.dismiss();chooseSound();});
        addSetting(box,"Kelantangan azan",preferences.azanVolume()+"% daripada kelantangan TV  ·  naik perlahan-lahan",()->{dialog.dismiss();int[] levels={40,60,80,100};int at=3;for(int i=0;i<levels.length;i++)if(levels[i]==preferences.azanVolume())at=i;
            new AlertDialog.Builder(this).setTitle("Kelantangan azan").setSingleChoiceItems(new String[]{"40% — perlahan","60%","80%","100% — sama seperti TV"},at,(d,which)->{preferences.azanVolume(levels[which]);d.dismiss();showSettings();}).setNegativeButton("Batal",(d,w)->showSettings()).show();});
        addSetting(box,AzanService.current()==null?"Uji azan":"Hentikan azan","Main sekarang pada kelantangan TV",()->{dialog.dismiss();if(AzanService.current()!=null)AzanService.stop(this);else{AzanService.start(this,"test","Uji azan",System.currentTimeMillis(),"");handler.postDelayed(this::syncAzanOverlay,400);}});
        addSetting(box,"Peringatan sebelum waktu",preferences.reminderMinutes()==0?"Mati":preferences.reminderMinutes()+" minit sebelum setiap waktu (dan Imsak ketika Ramadan)",()->{dialog.dismiss();int[] options={0,5,10,15};int at=2;for(int i=0;i<options.length;i++)if(options[i]==preferences.reminderMinutes())at=i;
            new AlertDialog.Builder(this).setTitle("Peringatan sebelum waktu").setSingleChoiceItems(new String[]{"Mati","5 minit","10 minit","15 minit"},at,(d,which)->{preferences.reminderMinutes(options[which]);AzanScheduler.schedule(this);d.dismiss();showSettings();}).setNegativeButton("Batal",(d,w)->showSettings()).show();});
                if(!AzanScheduler.exactAllowed(this)&&Build.VERSION.SDK_INT>=Build.VERSION_CODES.S)addSetting(box,"Benarkan penggera tepat","Supaya azan tepat pada waktunya",()->{dialog.dismiss();if(!safeIntent(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())),null))toast("Tetapan penggera tidak tersedia pada TV ini.");});
        spacer(box,10);section(box,"TELEFON");
        RemoteServer remote=RemoteServer.get(this);
        addSetting(box,"Remote telefon",!preferences.remote()?"Mati  ·  kawal Home, kelantangan & azan dari telefon":!remote.error().isEmpty()?remote.error():"Hidup  ·  "+(remote.devices()==0?"belum ada telefon":remote.devices()+" telefon disambung"),()->{dialog.dismiss();showRemote();});
        spacer(box,10);section(box,"PAPARAN");
        addSetting(box,"Ruang tepi skrin",preferences.screenMargin()+"% — tambah jika paparan terpotong",()->{dialog.dismiss();new AlertDialog.Builder(this).setTitle("Ruang tepi skrin").setSingleChoiceItems(new String[]{"3% — lebih luas","5% — biasa","7% — lebih ruang tepi"},preferences.screenMargin()==3?0:preferences.screenMargin()==5?1:2,(choice,which)->{preferences.screenMargin(new int[]{3,5,7}[which]);applySafeArea(root.getWidth(),root.getHeight());choice.dismiss();}).setNegativeButton("Batal",null).show();});
        addSetting(box,"Jam 24 jam",preferences.clock24()?"Aktif":"Format 12 jam",()->{preferences.toggle("clock24");updateClockAndPrayer();dialog.dismiss();showSettings();});
        String wmode=preferences.wallpaperMode();
        addSetting(box,"Wallpaper",wmode.equals(Wallpapers.AUTO)?"Automatik  ·  Bukit, Gurun, Gunung ikut waktu solat":wmode.equals(Wallpapers.CUSTOM)?"Gambar sendiri":wmode.equals(Wallpapers.NONE)?"Latar gelap biasa":Character.toUpperCase(wmode.charAt(0))+wmode.substring(1),()->{dialog.dismiss();chooseWallpaper();});
        addSetting(box,"Mod jam",preferences.clockSaver()==0?"Mati":"Selepas "+preferences.clockSaver()+" minit tanpa remote di Home",()->{dialog.dismiss();int[] options={0,5,10,30};int at=2;for(int i=0;i<options.length;i++)if(options[i]==preferences.clockSaver())at=i;
            new AlertDialog.Builder(this).setTitle("Mod jam").setSingleChoiceItems(new String[]{"Mati","5 minit","10 minit","30 minit"},at,(d,which)->{preferences.clockSaver(options[which]);lastInput=android.os.SystemClock.elapsedRealtime();d.dismiss();showSettings();}).setNegativeButton("Batal",(d,w)->showSettings()).show();});
        addSetting(box,"Gerakan ringkas",preferences.reducedMotion()?"Aktif":"Animasi lembut",()->{preferences.toggle("reducedMotion");dialog.dismiss();showSettings();});
        spacer(box,10);section(box,"TV");
        addSetting(box,"Tetapan TV","Rangkaian, audio dan peranti",()->{dialog.dismiss();safeIntent(new Intent(Settings.ACTION_SETTINGS),"Tetapan TV tidak tersedia");});
        addSetting(box,"Kemas kini Shelby+",updateSummary(),()->{dialog.dismiss();runUpdate();});
        spacer(box,16);box.addView(text("Shelby+ Launcher  ·  "+versionName(),11,MUTED));
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.addView(box);dialog.setContentView(scroll);Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=.55f;window.setAttributes(params);window.setGravity(Gravity.END);window.setLayout(dp(compact?380:430),-1);}
        dialog.show();if(window!=null)window.setLayout(dp(compact?380:430),-1);
    }
    private void showRemote(){
        if(!preferences.remote()){preferences.remote(true);RemoteServer.sync(this);}
        RemoteServer remote=RemoteServer.get(this);String address=RemoteServer.address(this),code=remote.newCode();
        LinearLayout box=vertical();box.setPadding(dp(26),dp(10),dp(26),dp(4));box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView step=text("Di telefon (Wi-Fi yang sama), buka:",14,MUTED);step.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(step,new LinearLayout.LayoutParams(-1,-2));spacer(box,8);
        TextView url=text(address.isEmpty()?"TV tidak bersambung ke Wi-Fi":address,22,WHITE);url.setGravity(Gravity.CENTER_HORIZONTAL);url.setTypeface(face("sans-serif-medium"));box.addView(url,new LinearLayout.LayoutParams(-1,-2));spacer(box,18);
        TextView label=text("Kemudian masukkan kod:",14,MUTED);label.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(label,new LinearLayout.LayoutParams(-1,-2));spacer(box,6);
        TextView digits=text(code.substring(0,3)+" "+code.substring(3),40,ACCENT);digits.setLetterSpacing(.12f);digits.setGravity(Gravity.CENTER_HORIZONTAL);digits.setContentDescription("Kod "+code);box.addView(digits,new LinearLayout.LayoutParams(-1,-2));spacer(box,12);
        TextView note=text((remote.error().isEmpty()?"":remote.error()+". ")+"Kod sah 10 minit, sekali guna. "+(remote.devices()>0?remote.devices()+" telefon sudah disambung.":""),12,MUTED);note.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(note,new LinearLayout.LayoutParams(-1,-2));
        new AlertDialog.Builder(this).setTitle("Remote telefon").setView(box).setPositiveButton("Selesai",null)
            .setNeutralButton("Lupakan semua telefon",(d,w)->{remote.forgetAll();toast("Semua telefon dilupakan.");})
            .setNegativeButton("Matikan remote",(d,w)->{preferences.remote(false);RemoteServer.sync(this);toast("Remote telefon dimatikan.");}).show();
    }
    private void section(LinearLayout box,String title){TextView v=label(title);v.setPadding(dp(4),0,0,dp(8));box.addView(v);}
    private void addSetting(LinearLayout box,String title,String subtitle,Runnable action){
        Tile row=new Tile(this,dp(12));row.quiet=true;LinearLayout lines=vertical();lines.setPadding(dp(16),dp(12),dp(16),dp(12));TextView heading=text(title,15,WHITE);lines.addView(heading);spacer(lines,5);
        TextView sub=text(subtitle,12,MUTED);sub.setMaxLines(2);sub.setEllipsize(TextUtils.TruncateAt.END);lines.addView(sub);row.addView(lines);row.setContentDescription(title);row.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(4);box.addView(row,p);
    }
    private String prayerNames(Set<String> keys){
        if(keys.size()==PrayerTimes.KEYS.length)return "5 waktu";
        List<String> names=new ArrayList<>();for(int i=0;i<PrayerTimes.KEYS.length;i++)if(keys.contains(PrayerTimes.KEYS[i]))names.add(PrayerTimes.LABELS[i]);return TextUtils.join(", ",names);
    }
    private String soundSummary(){
        boolean picked=AzanSound.has(this,AzanSound.DEFAULT),pickedFajr=AzanSound.has(this,AzanSound.FAJR);
        boolean bundled=AzanSound.hasAsset(this,AzanSound.ASSET_DEFAULT),bundledFajr=AzanSound.hasAsset(this,AzanSound.ASSET_FAJR);
        String main=preferences.azanSoundName(AzanSound.DEFAULT),fajr=preferences.azanSoundName(AzanSound.FAJR);
        String summary=picked?(main.isEmpty()?"Fail azan pilihan anda":main):bundled?"Azan terbina dalam APK":"Bunyi loceng asas  ·  pilih fail azan (MP3) dari USB";
        if(pickedFajr)summary+="  ·  Subuh: "+(fajr.isEmpty()?"fail khas":fajr);else if(bundledFajr)summary+="  ·  Subuh: azan Subuh terbina";
        return summary;
    }
    private void choosePrayers(){
        boolean[] checked=new boolean[PrayerTimes.KEYS.length];Set<String> enabled=preferences.azanPrayers();
        for(int i=0;i<checked.length;i++)checked[i]=enabled.contains(PrayerTimes.KEYS[i]);
        new AlertDialog.Builder(this).setTitle("Azan untuk waktu").setMultiChoiceItems(PrayerTimes.LABELS,checked,(d,which,on)->checked[which]=on)
            .setPositiveButton("Simpan",(d,w)->{Set<String> keys=new LinkedHashSet<>();for(int i=0;i<checked.length;i++)if(checked[i])keys.add(PrayerTimes.KEYS[i]);preferences.azanPrayers(keys);AzanScheduler.schedule(this);showSettings();})
            .setNegativeButton("Batal",(d,w)->showSettings()).show();
    }
    private void chooseSound(){
        List<String> options=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        options.add(AzanSound.has(this,AzanSound.DEFAULT)?"Tukar fail azan…":"Pilih fail azan…");actions.add(()->pickAudio(REQUEST_AZAN));
        options.add(AzanSound.has(this,AzanSound.FAJR)?"Tukar fail azan Subuh…":"Pilih fail azan Subuh (pilihan)…");actions.add(()->pickAudio(REQUEST_AZAN_FAJR));
        if(AzanSound.has(this,AzanSound.FAJR)){options.add("Buang fail azan Subuh");actions.add(()->{AzanSound.clear(this,AzanSound.FAJR);preferences.azanSoundName(AzanSound.FAJR,"");toast("Subuh menggunakan fail azan biasa.");});}
        if(AzanSound.has(this,AzanSound.DEFAULT)){boolean bundled=AzanSound.hasAsset(this,AzanSound.ASSET_DEFAULT);options.add(bundled?"Guna azan terbina dalam APK":"Guna bunyi loceng asas");actions.add(()->{AzanSound.clear(this,AzanSound.DEFAULT);preferences.azanSoundName(AzanSound.DEFAULT,"");toast(bundled?"Azan terbina digunakan.":"Bunyi loceng asas digunakan.");});}
        new AlertDialog.Builder(this).setTitle("Suara azan").setItems(options.toArray(new String[0]),(d,which)->actions.get(which).run()).setNegativeButton("Tutup",null).show();
    }
    private void pickAudio(int request){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE);
        if(picker.resolveActivity(getPackageManager())==null)picker=new Intent(Intent.ACTION_GET_CONTENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE);
        if(picker.resolveActivity(getPackageManager())==null){toast("TV ini tiada pemilih fail audio. Bunyi loceng asas akan digunakan.");return;}
        try{startActivityForResult(picker,request);}catch(RuntimeException e){toast("Pemilih fail tidak dapat dibuka pada TV ini.");}
    }
    private void importAudio(Uri uri,String kind){
        toast("Menyimpan fail azan…");String name=displayName(uri);
        work.execute(()->{String error=null;try{AzanSound.copy(this,uri,kind);}catch(Exception e){error=e.getMessage()==null?"Fail tidak dapat dibaca":e.getMessage();}
            String failure=error;handler.post(()->{if(isFinishing()||isDestroyed())return;if(failure!=null){toast(failure);return;}preferences.azanSoundName(kind,name);toast(AzanSound.FAJR.equals(kind)?"Azan Subuh disimpan.":"Fail azan disimpan. Pilih Uji azan untuk dengar.");});});
    }
    private String displayName(Uri uri){
        try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst()){String name=cursor.getString(0);if(name!=null)return name.replaceAll("\\.[A-Za-z0-9]{2,4}$","");}}catch(RuntimeException ignored){}
        return "";
    }

    // ---------- prayer zone ----------
    private void showZoneDialog(){
        String[] states=new String[MalaysiaZones.STATES.length+1];
        for(int i=0;i<MalaysiaZones.STATES.length;i++)states[i]=MalaysiaZones.STATES[i].name();
        states[states.length-1]="Masukkan kod zon sendiri";
        new AlertDialog.Builder(this).setTitle("Waktu solat — pilih negeri").setItems(states,(d,which)->{if(which==states.length-1)showZoneCodeDialog();else showStateZones(MalaysiaZones.STATES[which]);}).setNegativeButton("Batal",null).show();
    }
    private void showStateZones(MalaysiaZones.State state){
        String[] items=new String[state.zones().length];String current=Prayers.snapshot(this).zone();int checked=-1;
        for(int i=0;i<items.length;i++){MalaysiaZones.Zone zone=state.zones()[i];items[i]=zone.code()+"  ·  "+zone.areas();if(zone.code().equals(current))checked=i;}
        new AlertDialog.Builder(this).setTitle(state.name()).setSingleChoiceItems(items,checked,(d,which)->{d.dismiss();applyZone(state.zones()[which].code(),null);}).setNegativeButton("Kembali",(d,w)->showZoneDialog()).show();
    }
    private void showZoneCodeDialog(){
        LinearLayout content=vertical();content.setPadding(dp(22),dp(8),dp(22),0);TextView note=text("Masukkan kod zon e-Solat untuk lokasi TV, contohnya SGR01 atau WLY01. Jadual disimpan untuk kegunaan luar talian.",14,MUTED);note.setLineSpacing(dp(3),1);content.addView(note);spacer(content,12);
        EditText zone=new EditText(this);zone.setSingleLine(true);zone.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);zone.setText(Prayers.snapshot(this).zone());zone.setHint("Kod zon JAKIM");zone.setTextColor(WHITE);content.addView(zone);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Waktu solat, di tempat anda").setView(content).setNegativeButton("Batal",null).setPositiveButton("Simpan zon",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String code=zone.getText().toString().trim().toUpperCase(Locale.ROOT);if(code.isEmpty()){zone.setError("Masukkan kod zon");return;}dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Mengambil jadual…");applyZone(code,dialog);}));dialog.show();
    }
    private void applyZone(String code,Dialog pending){
        if(pending==null)toast("Mengambil jadual "+code+"…");
        Prayers.setZone(this,code,()->{if(isFinishing()||isDestroyed())return;Prayers.Snapshot snapshot=Prayers.snapshot(this);if(!snapshot.zone().isEmpty())Weather.refresh(this,snapshot.zone(),this::updateClockAndPrayer);if(pending!=null)pending.dismiss();updateClockAndPrayer();AzanScheduler.schedule(this);toast(snapshot.error().isEmpty()?"Jadual waktu solat dikemas kini":snapshot.error());});
    }

    // ---------- pickers, wallpaper, inputs ----------
    private void pickWallpaper(){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(picker.resolveActivity(getPackageManager())==null){toast("TV ini tiada pemilih fail gambar. Wallpaper asal masih tersedia.");return;}try{startActivityForResult(picker,REQUEST_WALLPAPER);}catch(RuntimeException e){toast("Pemilih gambar tidak dapat dibuka pada TV ini.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(request==REQUEST_WALLPAPER){try{if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}preferences.wallpaperUri(uri.toString());Wallpapers.customFile(this).delete();preferences.wallpaperMode(Wallpapers.CUSTOM);Wallpapers.version++;loadWallpaper();}
        else if(request==REQUEST_AZAN)importAudio(uri,AzanSound.DEFAULT);
        else if(request==REQUEST_AZAN_FAJR)importAudio(uri,AzanSound.FAJR);
    }
    /** Which picture Home should show now: a scene for the time of day, a fixed one, custom, or none. */
    private String wantedWallpaper(){
        String mode=preferences.wallpaperMode();
        if(mode.equals(Wallpapers.AUTO))return HomeScene.at(Prayers.days(this),System.currentTimeMillis());
        return mode;
    }
    private void loadWallpaper(){
        final int generation=++reloadGeneration;final String key=wantedWallpaper();final int version=Wallpapers.version;
        wallpaperKey=key;wallpaperVersion=version;
        if(key.equals(Wallpapers.NONE)){backdrop.show(null,false);return;}
        final String uri=preferences.wallpaperUri();
        work.execute(()->{Bitmap decoded=null;boolean customFailed=false;
            try{decoded=decodeWallpaper(key,uri);}catch(Exception e){customFailed=key.equals(Wallpapers.CUSTOM);try{decoded=decodeWallpaper(HomeScene.at(Prayers.days(this),System.currentTimeMillis()),"");}catch(Exception ignored){}}
            Bitmap ready=decoded;boolean failed=customFailed;
            handler.post(()->{if(isFinishing()||isDestroyed()||generation!=reloadGeneration)return;backdrop.show(ready,key.equals(Wallpapers.CUSTOM)&&!failed);if(failed)toast("Gambar pilihan tidak dapat dibaca. Wallpaper asal digunakan.");});});
    }
    private Bitmap decodeWallpaper(String key,String uri)throws Exception{
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;try(InputStream in=wallpaperStream(key,uri)){BitmapFactory.decodeStream(in,null,bounds);}if(bounds.outWidth<=0)throw new java.io.IOException("Fail gambar tidak sah");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while(bounds.outWidth/options.inSampleSize>1920||bounds.outHeight/options.inSampleSize>1080)options.inSampleSize*=2;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        try(InputStream in=wallpaperStream(key,uri)){Bitmap b=BitmapFactory.decodeStream(in,null,options);if(b==null)throw new java.io.IOException("Fail gambar tidak sah");return b;}
    }
    private InputStream wallpaperStream(String key,String uri)throws Exception{
        if(key.equals(Wallpapers.CUSTOM)){
            java.io.File f=Wallpapers.customFile(this);if(f.isFile())return new java.io.FileInputStream(f);
            if(!uri.isEmpty()){InputStream in=getContentResolver().openInputStream(Uri.parse(uri));if(in!=null)return in;}
            throw new java.io.IOException("Gambar tidak ditemui");
        }
        return getAssets().open(Wallpapers.asset(key));
    }
    private void chooseWallpaper(){
        String mode=preferences.wallpaperMode();
        String[] labels={"Automatik ikut waktu solat","Bukit (pagi)","Gurun (petang)","Gunung (malam)","Gambar sendiri…","Latar gelap biasa"};
        String[] modes={Wallpapers.AUTO,HomeScene.BUKIT,HomeScene.GURUN,HomeScene.GUNUNG,Wallpapers.CUSTOM,Wallpapers.NONE};
        int at=java.util.Arrays.asList(modes).indexOf(mode);
        new AlertDialog.Builder(this).setTitle("Wallpaper").setSingleChoiceItems(labels,at,(d,which)->{d.dismiss();
            if(modes[which].equals(Wallpapers.CUSTOM)&&!Wallpapers.customFile(this).isFile()&&preferences.wallpaperUri().isEmpty()){pickWallpaper();return;}
            if(modes[which].equals(Wallpapers.CUSTOM)){new AlertDialog.Builder(this).setTitle("Gambar sendiri").setItems(new String[]{"Guna gambar semasa","Pilih gambar lain (USB/storan)"},(d2,w2)->{if(w2==0){preferences.wallpaperMode(Wallpapers.CUSTOM);Wallpapers.version++;loadWallpaper();}else pickWallpaper();}).show();return;}
            preferences.wallpaperMode(modes[which]);Wallpapers.version++;loadWallpaper();}).setNegativeButton("Batal",null).show();
    }
    private void updateBadge(){if(settingsButton instanceof Tile){Tile t=(Tile)settingsButton;boolean on=Updater.available(this)!=null;if(t.badge!=on){t.badge=on;t.invalidate();}}}
    private String updateSummary(){
        ReleaseInfo.Release r=Updater.available(this);
        if(r!=null)return "Versi "+r.version()+" tersedia  ·  tekan untuk pasang";
        long last=Updater.lastCheck(this);
        return "Versi "+versionName()+"  ·  "+(last==0?"belum disemak":"disemak "+Instant.ofEpochMilli(last).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("d MMM, h:mm a",MALAY)));
    }
    private void runUpdate(){
        ReleaseInfo.Release r=Updater.available(this);
        if(r==null){toast("Menyemak kemas kini…");Updater.check(this,true,error->{if(isFinishing())return;updateBadge();if(error!=null)toast(error);else if(Updater.available(this)==null)toast("Shelby+ sudah versi terkini ("+versionName()+").");else runUpdate();});return;}
        new AlertDialog.Builder(this).setTitle("Kemas kini Shelby+ "+r.version()).setMessage("Fail akan dimuat turun dari GitHub, disemak (SHA-256 dan tandatangan sama seperti versi sekarang), kemudian Android akan minta pengesahan. Tetapan anda kekal.")
            .setPositiveButton("Pasang",(d,w)->Updater.install(this,r,this::toast)).setNegativeButton("Nanti",null).show();
    }
    private void openInputs(){
        TvInputManager manager=(TvInputManager)getSystemService(TV_INPUT_SERVICE);List<TvInputInfo> inputs=new ArrayList<>();List<String> labels=new ArrayList<>();
        if(manager!=null)try{for(TvInputInfo input:manager.getTvInputList())if(input.isPassthroughInput()){CharSequence loaded=input.loadCustomLabel(this);if(loaded==null||loaded.length()==0)loaded=input.loadLabel(this);String label=loaded==null?"Input TV":loaded.toString();inputs.add(input);labels.add(label);}}catch(RuntimeException ignored){}
        if(inputs.isEmpty()){inputSettings();return;}
        new AlertDialog.Builder(this).setTitle("Input TV").setItems(labels.toArray(new String[0]),(dialog,which)->{
            Intent view=new Intent(Intent.ACTION_VIEW,TvContract.buildChannelUriForPassthroughInput(inputs.get(which).getId()));
            if(!safeIntent(view,null)){toast("Input tidak dapat dibuka secara langsung. Membuka menu input TV.");inputSettings();}
        }).setNegativeButton("Batal",null).show();
    }
    private void inputSettings(){if(!safeIntent(new Intent("android.settings.TV_INPUT_SETTINGS"),null)){toast("Menu input khusus tidak tersedia. Membuka tetapan TV.");safeIntent(new Intent(Settings.ACTION_SETTINGS),"Gunakan butang Input pada remote TV anda.");}}
    private boolean safeIntent(Intent intent,String failure){if(intent.resolveActivity(getPackageManager())==null){if(failure!=null)toast(failure);return false;}try{startActivity(intent);return true;}catch(RuntimeException e){if(failure!=null)toast(failure);return false;}}
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}

    // ---------- drawing ----------
    /** Wallpaper with a slow cross-fade and gentle veils for legible text. */
    private final class Backdrop extends FrameLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private Bitmap current,previous;private boolean photo;private long fadeStart;private static final long FADE=1400;
        Backdrop(Context c){super(c);setWillNotDraw(false);setClipChildren(false);}
        void show(Bitmap next,boolean isPhoto){
            if(next==current)return;previous=current;current=next;photo=isPhoto;
            fadeStart=previous==null||preferences.reducedMotion()?0:android.os.SystemClock.uptimeMillis();invalidate();
        }
        private void draw(Canvas canvas,Bitmap b,int alpha){
            int w=getWidth(),h=getHeight();float scale=Math.max((float)w/b.getWidth(),(float)h/b.getHeight());float bw=b.getWidth()*scale,bh=b.getHeight()*scale;
            paint.setAlpha(alpha);canvas.drawBitmap(b,null,new RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2),paint);paint.setAlpha(255);
        }
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight();canvas.drawColor(INK);
            float t=fadeStart==0?1f:Math.min(1f,(android.os.SystemClock.uptimeMillis()-fadeStart)/(float)FADE);
            if(previous!=null&&t<1f)draw(canvas,previous,255);
            if(current!=null)draw(canvas,current,Math.round(255*t));
            else{paint.setShader(new RadialGradient(w*.82f,h*.12f,w*.75f,new int[]{0xFF1A2327,0xFF0B0F12},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);paint.setShader(null);}
            if(photo)canvas.drawColor(0x660B0F12); // Photos get an even veil; the built-in scenes are already calm.
            paint.setShader(new LinearGradient(0,0,w,0,new int[]{0x730B0F12,0x000B0F12},new float[]{0,.55f},Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);
            paint.setShader(new LinearGradient(0,h*.55f,0,h,new int[]{0x000B0F12,0x990B0F12},null,Shader.TileMode.CLAMP));canvas.drawRect(0,h*.55f,w,h,paint);paint.setShader(null);
            if(t<1f)postInvalidateOnAnimation();else previous=null;
        }
    }
    /** Flat focusable surface: a faint fill at rest, a white ring and slight lift when focused. */
    private class Tile extends FrameLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final float radius;private Runnable focusAction;
        boolean round,quiet,dimWhenIdle,outlined,badge;
        Tile(Context c,float radius){super(c);this.radius=radius;setWillNotDraw(false);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setClipChildren(true);setClipToOutline(true);
            setOutlineProvider(new android.view.ViewOutlineProvider(){@Override public void getOutline(View view,android.graphics.Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),round?view.getHeight()/2f:radius);}});
            setOnFocusChangeListener((v,focused)->{float to=focused&&!quiet?(round?1.08f:1.06f):1f;if(!preferences.reducedMotion())animate().scaleX(to).scaleY(to).setDuration(150).start();else{setScaleX(to);setScaleY(to);}setTranslationZ(focused&&!quiet?dp(8):0);invalidate();if(focused){if(focusAction!=null)focusAction.run();if(getParent()==dock)revealDockCard(this);}});}
        void setFocusAction(Runnable callback){focusAction=callback;}
        private float corner(){return round?getHeight()/2f:radius;}
        @Override protected void onDraw(Canvas canvas){
            int fill=isFocused()?(quiet?0x1FFFFFFF:0x29FFFFFF):outlined?0x17FFFFFF:(round||quiet?0x00000000:0x14FFFFFF);
            if(fill!=0){paint.setStyle(Paint.Style.FILL);paint.setColor(fill);canvas.drawRoundRect(0,0,getWidth(),getHeight(),corner(),corner(),paint);}
            if(outlined&&!isFocused()){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,u(1)));paint.setColor(0x1FFFFFFF);float i=paint.getStrokeWidth()/2;canvas.drawRoundRect(i,i,getWidth()-i,getHeight()-i,corner(),corner(),paint);}
        }
        @Override protected void dispatchDraw(Canvas canvas){
            super.dispatchDraw(canvas);float r=corner();
            if(dimWhenIdle&&!isFocused()){paint.setStyle(Paint.Style.FILL);paint.setColor(0x47000000);canvas.drawRoundRect(0,0,getWidth(),getHeight(),r,r,paint);}
            if(badge){paint.setStyle(Paint.Style.FILL);paint.setColor(ACCENT);float br=getWidth()*.13f;canvas.drawCircle(getWidth()-br*1.4f,br*1.4f,br,paint);}
            if(isFocused()){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(quiet?1.5f:2.5f));paint.setColor(quiet?0xB3FFFFFF:WHITE);float inset=paint.getStrokeWidth()/2;canvas.drawRoundRect(inset,inset,getWidth()-inset,getHeight()-inset,r,r,paint);}
        }
    }
    /** Five rounded chips ("Subuh 5:41"); the next prayer is filled. One focus stop opens the zone picker. */
    private final class PrayerChips extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);Prayers.Snapshot snapshot;
        PrayerChips(Context c){super(c);setOnFocusChangeListener((v,focused)->invalidate());}
        private List<String> labels(){
            List<String> out=new ArrayList<>();
            if(snapshot==null||snapshot.times()==null||snapshot.times().isEmpty()){out.add(snapshot!=null&&!snapshot.zone().isEmpty()?"Kemas kini jadual  ›":"Pilih zon waktu solat  ›");return out;}
            for(Prayers.Time t:snapshot.times())out.add(t.label()+" "+(preferences.clock24()?Instant.ofEpochMilli(t.epochMillis()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT)):t.display().replace(" AM","").replace(" PM","")));
            return out;
        }
        @Override protected void onDraw(Canvas canvas){
            float h=getHeight(),chipH=u(30),y=(h-chipH)/2,x=u(4),gap=u(8),pad=u(12);
            paint.setTextSize(u(13));paint.setTypeface(face("sans-serif"));
            List<String> labels=labels();long now=System.currentTimeMillis();float end=x;
            float[] widths=new float[labels.size()];for(int i=0;i<labels.size();i++){widths[i]=paint.measureText(labels.get(i))+pad*2;end+=widths[i]+(i>0?gap:0);}
            if(isFocused()){paint.setStyle(Paint.Style.FILL);paint.setColor(0x1FFFFFFF);canvas.drawRoundRect(0,y-u(5),end+u(4),y+chipH+u(5),u(20),u(20),paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(u(2));paint.setColor(WHITE);canvas.drawRoundRect(u(1),y-u(4),end+u(3),y+chipH+u(4),u(19),u(19),paint);}
            boolean empty=snapshot==null||snapshot.times()==null||snapshot.times().isEmpty();
            for(int i=0;i<labels.size();i++){
                boolean next=!empty&&snapshot.times().get(i).epochMillis()==snapshot.nextEpochMillis(),past=!empty&&snapshot.times().get(i).epochMillis()<=now&&!next;
                paint.setStyle(Paint.Style.FILL);paint.setColor(next||empty?ACCENT:0x10FFFFFF);canvas.drawRoundRect(x,y,x+widths[i],y+chipH,chipH/2,chipH/2,paint);
                paint.setColor(next||empty?INK:past?0x80AEB8BA:0xFFC3CCCE);paint.setTypeface(face(next?"sans-serif-medium":"sans-serif"));paint.setTextAlign(Paint.Align.CENTER);
                Paint.FontMetrics fm=paint.getFontMetrics();canvas.drawText(labels.get(i),x+widths[i]/2,y+chipH/2-(fm.ascent+fm.descent)/2,paint);
                x+=widths[i]+gap;
            }
        }
    }
    /** Small line-art weather glyph (sun/moon, cloud, rain, storm, fog). */
    private final class WeatherIcon extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private String kind="cloud";private boolean day=true;
        WeatherIcon(Context c){super(c);}
        void set(String k,boolean d){if(k.equals(kind)&&d==day)return;kind=k;day=d;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            float s=Math.min(getWidth(),getHeight())/48f;canvas.save();canvas.scale(s,s);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.6f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(WHITE);
            boolean sky=kind.equals("sun")||kind.equals("partly");
            if(sky){if(day){canvas.drawCircle(18,18,7,paint);for(int i=0;i<8;i++){double a=i*Math.PI/4;canvas.drawLine(18+(float)Math.cos(a)*10,18+(float)Math.sin(a)*10,18+(float)Math.cos(a)*13,18+(float)Math.sin(a)*13,paint);}}
                else{android.graphics.Path moon=new android.graphics.Path();moon.addCircle(18,18,9,android.graphics.Path.Direction.CW);android.graphics.Path cut=new android.graphics.Path();cut.addCircle(23,14,8,android.graphics.Path.Direction.CW);moon.op(cut,android.graphics.Path.Op.DIFFERENCE);canvas.drawPath(moon,paint);}}
            if(!kind.equals("sun")){
                android.graphics.Path cloud=new android.graphics.Path();cloud.moveTo(14,36);cloud.lineTo(36,36);cloud.cubicTo(43,36,43,25,36,24);cloud.cubicTo(35,16,23,15,21,23);cloud.cubicTo(15,22,12,30,14,36);cloud.close();
                paint.setStyle(Paint.Style.FILL);paint.setColor(0xFF10161A);canvas.drawPath(cloud,paint);paint.setStyle(Paint.Style.STROKE);paint.setColor(WHITE);canvas.drawPath(cloud,paint);
                if(kind.equals("rain")){for(int i=0;i<3;i++)canvas.drawLine(19+i*7,40,17+i*7,45,paint);}
                if(kind.equals("storm")){canvas.drawLine(26,38,22,44,paint);canvas.drawLine(22,44,27,44,paint);canvas.drawLine(27,44,24,48,paint);}
                if(kind.equals("fog")){canvas.drawLine(12,41,36,41,paint);canvas.drawLine(16,45,40,45,paint);}
            }
            canvas.restore();
        }
    }
    private final class ProgressLine extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private float value;
        ProgressLine(Context c){super(c);}
        void set(float v){if(Math.abs(v-value)<0.001f)return;value=v;invalidate();}
        @Override protected void onDraw(Canvas canvas){float h=getHeight(),w=getWidth();paint.setColor(0x1AFFFFFF);canvas.drawRoundRect(0,0,w,h,h/2,h/2,paint);paint.setColor(ACCENT);canvas.drawRoundRect(0,0,Math.max(h,w*value),h,h/2,h/2,paint);}
    }
    private final class Glyph extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final String kind;
        Glyph(Context c,String kind){super(c);this.kind=kind;}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float scale=Math.min(getWidth(),getHeight())/24f;canvas.save();canvas.translate((getWidth()-24*scale)/2,(getHeight()-24*scale)/2);canvas.scale(scale,scale);paint.setColor(WHITE);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            if(kind.equals("grid")){for(int x:new int[]{4,14})for(int y:new int[]{4,14})canvas.drawRoundRect(x,y,x+6,y+6,1.5f,1.5f,paint);}
            else if(kind.equals("inputs")){canvas.drawRoundRect(2,4,22,17,2,2,paint);canvas.drawLine(8,21,16,21,paint);canvas.drawLine(7,10.5f,16,10.5f,paint);canvas.drawLine(13,7.5f,16,10.5f,paint);canvas.drawLine(16,10.5f,13,13.5f,paint);}
            else if(kind.equals("phone")){canvas.drawRoundRect(7,2,17,22,2,2,paint);canvas.drawLine(11,18.5f,13,18.5f,paint);}
            else if(kind.equals("down")){canvas.drawLine(6,9,12,15,paint);canvas.drawLine(12,15,18,9,paint);}
                        else if(kind.equals("back")){canvas.drawLine(18,12,5,12,paint);canvas.drawLine(5,12,11,6,paint);canvas.drawLine(5,12,11,18,paint);}
            else{canvas.drawCircle(12,12,3,paint);canvas.drawCircle(12,12,8,paint);for(int i=0;i<6;i++){double angle=i*Math.PI/3;canvas.drawLine(12+(float)Math.cos(angle)*8,12+(float)Math.sin(angle)*8,12+(float)Math.cos(angle)*10.5f,12+(float)Math.sin(angle)*10.5f,paint);}}
            canvas.restore();
        }
    }
}
