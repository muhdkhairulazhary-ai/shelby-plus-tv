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
    private TextView clock,meridiem,date,nextName,nextTime,countdown,prayerEyebrow,caption,network;
    private View nextBlock;
    private FootballPanel football;
    private PrayerStrip prayerStrip;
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
        if(android.os.SystemClock.elapsedRealtime()>=nextDataRefresh){nextDataRefresh=android.os.SystemClock.elapsedRealtime()+60_000;Prayers.ensureFresh(MainActivity.this,MainActivity.this::updateClockAndPrayer);football.refresh();}
        if(resumed)handler.postDelayed(this,1000);
    }};

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        preferences=new LauncherPreferences(this);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        compact=getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<620;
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
    @Override protected void onResume(){super.onResume();if(failed)return;resumed=true;lastInput=android.os.SystemClock.elapsedRealtime();handler.removeCallbacks(tick);handler.post(tick);Prayers.ensureFresh(this,this::updateClockAndPrayer);football.refresh();}
    @Override protected void onPause(){if(failed){super.onPause();return;}resumed=false;handler.removeCallbacks(tick);super.onPause();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);if(failed)return;lastInput=android.os.SystemClock.elapsedRealtime();if(clockSaver!=null)hideClockSaver();if(azanOverlay!=null)return;if(appGrid!=null)closeGrid();if(!dockViews.isEmpty())dockViews.get(Math.min(1,dockViews.size()-1)).requestFocus();}
    @Override public void onBackPressed(){if(failed){super.onBackPressed();return;}if(azanOverlay!=null)AzanService.stop(this);else if(appGrid!=null)closeGrid();else if(!dockViews.isEmpty())dockViews.get(0).requestFocus();}
    @Override public boolean onKeyDown(int code,KeyEvent event){if(failed)return super.onKeyDown(code,event);if(code==KeyEvent.KEYCODE_MENU&&azanOverlay==null){showSettings();return true;}return super.onKeyDown(code,event);}
    @Override protected void onDestroy(){resumed=false;handler.removeCallbacksAndMessages(null);if(receiverRegistered)unregisterReceiver(packageChanges);if(failed){work.shutdownNow();super.onDestroy();return;}work.shutdownNow();football.close();super.onDestroy();}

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
    private void buildHome(){
        backdrop=new Backdrop(this);root=backdrop;setContentView(root);
        home=vertical();home.setClipChildren(false);root.addView(home,new FrameLayout.LayoutParams(-1,-1));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->applySafeArea(r-l,b-t));

        // Top bar: quiet wordmark, connection, three round icon buttons.
        LinearLayout top=horizontal();top.setClipChildren(false);home.addView(top,new LinearLayout.LayoutParams(-1,dp(compact?36:44)));
        TextView name=text("shelby",compact?15:17,WHITE);name.setLetterSpacing(.06f);name.setTypeface(face("sans-serif-medium"));top.addView(name);
        TextView plus=text("+",compact?17:19,ACCENT);plus.setTypeface(face("sans-serif-medium"));top.addView(plus);
        top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        network=text("",compact?11:12,MUTED);LinearLayout.LayoutParams networkParams=new LinearLayout.LayoutParams(-2,-2);networkParams.rightMargin=dp(14);top.addView(network,networkParams);
        inputsButton=iconButton("inputs","Input TV",this::openInputs);top.addView(inputsButton);
        allAppsButton=iconButton("grid","Semua aplikasi",this::showGrid);top.addView(allAppsButton);
        settingsButton=iconButton("settings","Tetapan Shelby",this::showSettings);top.addView(settingsButton);

        // Hero: time on the left, football on the right.
        LinearLayout hero=horizontal();hero.setClipChildren(false);LinearLayout.LayoutParams heroParams=new LinearLayout.LayoutParams(-1,0,1);heroParams.bottomMargin=dp(compact?6:12);home.addView(hero,heroParams);
        LinearLayout left=vertical();left.setGravity(Gravity.CENTER_VERTICAL);hero.addView(left,new LinearLayout.LayoutParams(0,-1,1.45f));
        LinearLayout clockLine=horizontal();clockLine.setGravity(Gravity.BOTTOM);
        clock=text("—:—",compact?68:88,WHITE);clock.setLetterSpacing(-.04f);clock.setTypeface(face("sans-serif-thin"));clockLine.addView(clock);
        meridiem=text("",compact?14:17,MUTED);LinearLayout.LayoutParams amParams=new LinearLayout.LayoutParams(-2,-2);amParams.leftMargin=dp(10);amParams.bottomMargin=dp(compact?9:12);clockLine.addView(meridiem,amParams);left.addView(clockLine);
        spacer(left,compact?8:12);date=text("",compact?13:15,MUTED);date.setMaxLines(1);date.setEllipsize(TextUtils.TruncateAt.END);left.addView(date);
        spacer(left,compact?18:28);prayerEyebrow=label("SOLAT SETERUSNYA");left.addView(prayerEyebrow);spacer(left,compact?7:9);
        LinearLayout nextLine=horizontal();nextLine.setGravity(Gravity.BOTTOM);nextBlock=nextLine;
        nextName=text("Pilih zon waktu solat",compact?22:28,WHITE);nextName.setTypeface(face("sans-serif-light"));nextLine.addView(nextName);
        nextTime=text("",compact?14:16,MUTED);LinearLayout.LayoutParams timeParams=new LinearLayout.LayoutParams(-2,-2);timeParams.leftMargin=dp(12);timeParams.bottomMargin=dp(2);nextLine.addView(nextTime,timeParams);
        countdown=text("",compact?14:16,ACCENT);countdown.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams countParams=new LinearLayout.LayoutParams(-2,-2);countParams.leftMargin=dp(12);countParams.bottomMargin=dp(2);nextLine.addView(countdown,countParams);left.addView(nextLine);
        LinearLayout right=vertical();right.setGravity(Gravity.CENTER_VERTICAL);right.setPadding(dp(28),0,0,0);right.setClipChildren(false);hero.addView(right,new LinearLayout.LayoutParams(0,-1,1));
        football=new FootballPanel(this,compact);right.addView(football.homeView(),new LinearLayout.LayoutParams(-1,-1));

        // Prayer row, apps row and one caption line. Nothing else.
        prayerStrip=new PrayerStrip(this);prayerStrip.setId(View.generateViewId());prayerStrip.setFocusable(true);prayerStrip.setContentDescription("Waktu solat. Tekan OK untuk memilih zon.");prayerStrip.setOnClickListener(v->showZoneDialog());
        LinearLayout.LayoutParams stripParams=new LinearLayout.LayoutParams(-1,dp(compact?54:66));stripParams.bottomMargin=dp(compact?4:8);home.addView(prayerStrip,stripParams);
        dockScroll=new HorizontalScrollView(this);dockScroll.setHorizontalScrollBarEnabled(false);dockScroll.setFillViewport(false);dockScroll.setFocusable(false);dockScroll.setClipToPadding(false);
        dockScroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->v.setClipBounds(new android.graphics.Rect(0,0,r-l,b-t)));
        dock=horizontal();dock.setPadding(dp(10),dp(10),dp(10),dp(10));dock.setClipChildren(false);dock.setClipToPadding(false);
        dockScroll.addView(dock,new HorizontalScrollView.LayoutParams(-2,-1));home.addView(dockScroll,new LinearLayout.LayoutParams(-1,dp(compact?116:140)));
        LinearLayout footer=horizontal();home.addView(footer,new LinearLayout.LayoutParams(-1,dp(compact?20:26)));
        caption=text("",compact?12:13,WHITE);caption.setMaxLines(1);caption.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams captionParams=new LinearLayout.LayoutParams(0,-2,1);captionParams.leftMargin=dp(10);footer.addView(caption,captionParams);
        TextView hint=text("Tahan OK untuk susun   ·   ↓ Semua aplikasi",compact?10:11,MUTED);footer.addView(hint);
        drawDock();updateClockAndPrayer();
    }

    private void applySafeArea(int width,int height){
        if(home==null||width<=0||height<=0)return;int margin=preferences.screenMargin();
        int horizontal=width*margin/100,vertical=height*margin/100;
        if(home.getPaddingLeft()!=horizontal||home.getPaddingTop()!=vertical)home.setPadding(horizontal,vertical,horizontal,vertical);
    }
    private void revealDockCard(View card){
        if(dockScroll==null||card.getParent()!=dock)return;
        dockScroll.post(()->{if(!card.isAttachedToWindow()||card.getParent()!=dock)return;
            int padding=dp(10),left=card.getLeft()-padding,right=card.getRight()+padding;
            int current=dockScroll.getScrollX(),width=dockScroll.getWidth(),target=current;
            if(left<current)target=left;else if(right>current+width)target=right-width;
            target=Math.max(0,Math.min(target,Math.max(0,dock.getWidth()-width)));
            if(preferences.reducedMotion())dockScroll.scrollTo(target,0);else dockScroll.smoothScrollTo(target,0);
        });
    }
    private View iconButton(String icon,String description,Runnable action){
        Tile button=new Tile(this,dp(compact?18:21));button.round=true;button.setContentDescription(description);Glyph glyph=new Glyph(this,icon);button.addView(glyph,new FrameLayout.LayoutParams(dp(compact?18:20),dp(compact?18:20),Gravity.CENTER));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(compact?36:42),dp(compact?36:42));p.leftMargin=dp(6);button.setLayoutParams(p);button.setOnClickListener(v->action.run());button.setFocusAction(()->setCaption(description));return button;
    }
    private void updateClockAndPrayer(){
        if(clock==null)return;
        ZonedDateTime now=ZonedDateTime.now(PrayerTimes.ZONE);setTextChanged(clock,now.format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm",Locale.ROOT)));setTextChanged(meridiem,preferences.clock24()?"":now.format(DateTimeFormatter.ofPattern("a",Locale.ENGLISH)));
        String dateText=now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM",MALAY));
        Prayers.Snapshot snapshot=Prayers.snapshot(this);if(snapshot.hijriLabel()!=null&&!snapshot.hijriLabel().isEmpty())dateText+="  ·  "+snapshot.hijriLabel();setTextChanged(date,dateText);
        boolean ready=snapshot.nextEpochMillis()>0&&snapshot.times()!=null&&!snapshot.times().isEmpty();
        if(ready){
            setTextChanged(prayerEyebrow,"SOLAT SETERUSNYA  ·  "+snapshot.zone());setTextChanged(nextName,snapshot.nextLabel());
            setTextChanged(nextTime,Instant.ofEpochMilli(snapshot.nextEpochMillis()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH)));
            long seconds=Math.max(0,(snapshot.nextEpochMillis()-System.currentTimeMillis())/1000);setTextChanged(countdown,String.format(Locale.ROOT,"dalam %d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60));
        }else{boolean hasToday=snapshot.times()!=null&&!snapshot.times().isEmpty();setTextChanged(prayerEyebrow,hasToday?"SOLAT SETERUSNYA  ·  "+snapshot.zone():"WAKTU SOLAT");setTextChanged(nextName,snapshot.zone().isEmpty()?"Pilih zon waktu solat":hasToday?"Waktu seterusnya belum tersedia":"Jadual belum tersedia");setTextChanged(nextTime,"");setTextChanged(countdown,"");}
        // Without a zone the prayer row below already invites a choice; keep the hero to time and date.
        int visibility=snapshot.zone().isEmpty()?View.GONE:View.VISIBLE;if(nextBlock.getVisibility()!=visibility){nextBlock.setVisibility(visibility);prayerEyebrow.setVisibility(visibility);}
        prayerStrip.snapshot=snapshot;prayerStrip.invalidate();
        ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);NetworkCapabilities capabilities=cm==null?null:cm.getNetworkCapabilities(cm.getActiveNetwork());
        String status=capabilities==null?"Luar talian":capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":"Rangkaian";setTextChanged(network,status);
        network.setTextColor(capabilities==null?ACCENT:MUTED);
    }

    // ---------- apps ----------
    private void loadApps(){
        if(loading)return;loading=true;
        work.execute(()->{List<AppsCatalog.App> loaded=AppsCatalog.load(this);handler.post(()->{if(isFinishing()||isDestroyed())return;loading=false;apps.clear();apps.addAll(loaded);drawDock();if(appGrid!=null){closeGrid();showGrid();}});});
    }
    private void drawDock(){
        if(dock==null)return;
        View previous=getCurrentFocus();boolean restoreDockFocus=azanOverlay==null&&(previous==null||previous.getParent()==dock);
        Object restoreTag=previous!=null&&previous.getParent()==dock?previous.getTag():lastDockFocus==null?null:lastDockFocus.getTag();
        dock.removeAllViews();dockViews.clear();dockApps=AppsCatalog.dock(apps,preferences.pins(),preferences.hasPins());
        View input=shortcut("inputs","Input TV","HDMI & sumber",this::openInputs);input.setTag("__input");addDock(input);
        for(AppsCatalog.App app:dockApps)addDock(appTile(app,false));
        if(dockApps.isEmpty())addDock(shortcut("grid",loading?"Memuatkan aplikasi…":"Aplikasi anda","Buka semua aplikasi",this::showGrid));
        for(int i=0;i<dockViews.size();i++){
            View view=dockViews.get(i);view.setNextFocusLeftId(dockViews.get(Math.max(0,i-1)).getId());view.setNextFocusRightId(dockViews.get(Math.min(dockViews.size()-1,i+1)).getId());view.setNextFocusUpId(prayerStrip.getId());
            final int index=i;
            view.setOnKeyListener((v,key,event)->{
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(key==KeyEvent.KEYCODE_DPAD_DOWN){showGrid();return true;}
                if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){int next=Math.max(0,Math.min(dockViews.size()-1,index+(key==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1)));dockViews.get(next).requestFocus();revealDockCard(dockViews.get(next));return true;}
                return false;
            });
        }
        football.navigation(settingsButton,prayerStrip);prayerStrip.setNextFocusUpId(football.last().getId());if(!dockViews.isEmpty())prayerStrip.setNextFocusDownId(dockViews.get(0).getId());
        View[] headerButtons={inputsButton,allAppsButton,settingsButton};
        for(int i=0;i<headerButtons.length;i++){View header=headerButtons[i];header.setNextFocusDownId(football.first().getId());header.setNextFocusLeftId(headerButtons[Math.max(0,i-1)].getId());header.setNextFocusRightId(headerButtons[Math.min(headerButtons.length-1,i+1)].getId());header.setNextFocusUpId(header.getId());}
        if(!dockViews.isEmpty()){
            lastDockFocus=dockViews.get(Math.min(1,dockViews.size()-1));
            if(restoreTag!=null)for(View card:dockViews)if(restoreTag.equals(card.getTag())){lastDockFocus=card;break;}
            if(restoreDockFocus){lastDockFocus.requestFocus();revealDockCard(lastDockFocus);}
        }
    }
    private void addDock(View card){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(compact?170:213),-1);if(!dockViews.isEmpty())p.leftMargin=dp(compact?12:16);dock.addView(card,p);dockViews.add(card);}
    private Tile shortcut(String icon,String title,String subtitle,Runnable action){
        Tile card=new Tile(this,dp(14));LinearLayout content=vertical();content.setGravity(Gravity.CENTER);Glyph glyph=new Glyph(this,icon);content.addView(glyph,new LinearLayout.LayoutParams(dp(compact?24:28),dp(compact?24:28)));spacer(content,10);
        TextView t=text(title,compact?12:14,WHITE);t.setGravity(Gravity.CENTER);content.addView(t);card.addView(content,new FrameLayout.LayoutParams(-1,-1));
        card.setContentDescription(title);card.setOnClickListener(v->action.run());card.setFocusAction(()->setCaption(title+"  ·  "+subtitle));return card;
    }
    private View appTile(AppsCatalog.App app,boolean grid){
        Tile card=new Tile(this,dp(14));card.setTag(app.pkg());card.setContentDescription(app.name());
        if(!grid&&app.banner()!=null){card.dimWhenIdle=true;ImageView art=new ImageView(this);art.setImageBitmap(app.banner());art.setScaleType(ImageView.ScaleType.CENTER_CROP);card.addView(art,new FrameLayout.LayoutParams(-1,-1));}
        else{
            LinearLayout content=vertical();content.setGravity(Gravity.CENTER);
            ImageView icon=new ImageView(this);icon.setImageBitmap(app.icon());icon.setScaleType(ImageView.ScaleType.FIT_CENTER);int size=dp(grid?44:compact?40:48);content.addView(icon,new LinearLayout.LayoutParams(size,size));spacer(content,compact?8:10);
            TextView name=text(app.name(),grid?12:compact?11:13,WHITE);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);name.setPadding(dp(10),0,dp(10),0);content.addView(name,new LinearLayout.LayoutParams(-1,-2));
            card.addView(content,new FrameLayout.LayoutParams(-1,-1));
        }
        card.setOnClickListener(v->{lastDockFocus=card;if(!AppsCatalog.launch(this,app.pkg()))toast("Aplikasi ini tidak dapat dibuka. Cuba semula dari tetapan TV.");});
        card.setOnLongClickListener(v->{appOptions(app);return true;});card.setFocusAction(()->setCaption(app.name()));return card;
    }
    private void setCaption(String name){
        if(caption==null)return;View focused=getCurrentFocus();int index=dockViews.indexOf(focused);
        setTextChanged(caption,index>=0?name+"   "+(index+1)+"/"+dockViews.size():name);
    }

    private void showGrid(){
        if(appGrid!=null||azanOverlay!=null)return;lastDockFocus=getCurrentFocus();
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout panel=vertical();panel.setPadding(home.getPaddingLeft(),home.getPaddingTop(),home.getPaddingRight(),home.getPaddingBottom());panel.setBackgroundColor(0xF50B0F12);panel.setClipChildren(false);
        LinearLayout heading=horizontal();TextView title=text("Semua aplikasi",compact?24:28,WHITE);title.setTypeface(face("sans-serif-light"));heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView count=text(apps.size()+" aplikasi  ·  tahan OK untuk pin",12,MUTED);LinearLayout.LayoutParams countParams=new LinearLayout.LayoutParams(-2,-2);countParams.rightMargin=dp(12);heading.addView(count,countParams);
        View close=iconButton("back","Kembali ke Home",this::closeGrid);heading.addView(close);panel.addView(heading,new LinearLayout.LayoutParams(-1,dp(48)));spacer(panel,compact?12:18);
        ScrollView scroll=new ScrollView(this);scroll.setClipChildren(false);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(5);grid.setClipChildren(false);grid.setPadding(dp(4),dp(6),dp(4),dp(12));scroll.addView(grid,new ScrollView.LayoutParams(-1,-2));
        List<View> tiles=new ArrayList<>();int width=(root.getWidth()-home.getPaddingLeft()-home.getPaddingRight()-dp(8))/5;
        for(AppsCatalog.App app:apps){View tile=appTile(app,true);GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=width-dp(14);p.height=dp(compact?96:112);p.setMargins(dp(7),dp(7),dp(7),dp(7));grid.addView(tile,p);tiles.add(tile);}
        for(int i=0;i<tiles.size();i++){View tile=tiles.get(i);int col=i%5;tile.setNextFocusLeftId(tiles.get(col==0?i:i-1).getId());tile.setNextFocusRightId(tiles.get(col==4||i+1>=tiles.size()?i:i+1).getId());tile.setNextFocusUpId(i>=5?tiles.get(i-5).getId():close.getId());int nextRow=(i/5+1)*5;tile.setNextFocusDownId(tiles.get(nextRow>=tiles.size()?i:Math.min(i+5,tiles.size()-1)).getId());}
        if(!tiles.isEmpty())close.setNextFocusDownId(tiles.get(0).getId());
        if(tiles.isEmpty()){TextView empty=text("Belum ada aplikasi TV yang boleh dibuka. Pasang aplikasi melalui Play Store pada TV anda.",16,MUTED);grid.addView(empty);}
        appGrid=panel;root.addView(panel,new FrameLayout.LayoutParams(-1,-1));if(!tiles.isEmpty())tiles.get(0).requestFocus();else close.requestFocus();
    }
    private void closeGrid(){if(appGrid!=null){root.removeView(appGrid);appGrid=null;home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);if(lastDockFocus!=null&&lastDockFocus.isAttachedToWindow())lastDockFocus.requestFocus();else if(!dockViews.isEmpty())dockViews.get(0).requestFocus();}}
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
        if(!AzanScheduler.exactAllowed(this)&&Build.VERSION.SDK_INT>=Build.VERSION_CODES.S)addSetting(box,"Benarkan penggera tepat","Supaya azan tepat pada waktunya",()->{dialog.dismiss();if(!safeIntent(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())),null))toast("Tetapan penggera tidak tersedia pada TV ini.");});
        spacer(box,10);section(box,"TELEFON");
        RemoteServer remote=RemoteServer.get(this);
        addSetting(box,"Remote telefon",!preferences.remote()?"Mati  ·  kawal Home, kelantangan & azan dari telefon":!remote.error().isEmpty()?remote.error():"Hidup  ·  "+(remote.devices()==0?"belum ada telefon":remote.devices()+" telefon disambung"),()->{dialog.dismiss();showRemote();});
        spacer(box,10);section(box,"PAPARAN");
        addSetting(box,"Ruang tepi skrin",preferences.screenMargin()+"% — tambah jika paparan terpotong",()->{dialog.dismiss();new AlertDialog.Builder(this).setTitle("Ruang tepi skrin").setSingleChoiceItems(new String[]{"3% — lebih luas","5% — biasa","7% — lebih ruang tepi"},preferences.screenMargin()==3?0:preferences.screenMargin()==5?1:2,(choice,which)->{preferences.screenMargin(new int[]{3,5,7}[which]);applySafeArea(root.getWidth(),root.getHeight());choice.dismiss();}).setNegativeButton("Batal",null).show();});
        addSetting(box,"Jam 24 jam",preferences.clock24()?"Aktif":"Format 12 jam",()->{preferences.toggle("clock24");updateClockAndPrayer();dialog.dismiss();showSettings();});
        addSetting(box,"Wallpaper",preferences.wallpaper()?"Aktif":"Latar minimal",()->{preferences.toggle("wallpaper");backdrop.invalidate();dialog.dismiss();showSettings();});
        addSetting(box,"Pilih gambar sendiri","Daripada storan atau USB",()->{dialog.dismiss();pickWallpaper();});
        addSetting(box,"Mod jam",preferences.clockSaver()==0?"Mati":"Selepas "+preferences.clockSaver()+" minit tanpa remote di Home",()->{dialog.dismiss();int[] options={0,5,10,30};int at=2;for(int i=0;i<options.length;i++)if(options[i]==preferences.clockSaver())at=i;
            new AlertDialog.Builder(this).setTitle("Mod jam").setSingleChoiceItems(new String[]{"Mati","5 minit","10 minit","30 minit"},at,(d,which)->{preferences.clockSaver(options[which]);lastInput=android.os.SystemClock.elapsedRealtime();d.dismiss();showSettings();}).setNegativeButton("Batal",(d,w)->showSettings()).show();});
        addSetting(box,"Gerakan ringkas",preferences.reducedMotion()?"Aktif":"Animasi lembut",()->{preferences.toggle("reducedMotion");dialog.dismiss();showSettings();});
        spacer(box,10);section(box,"TV");
        addSetting(box,"Tetapan TV","Rangkaian, audio dan peranti",()->{dialog.dismiss();safeIntent(new Intent(Settings.ACTION_SETTINGS),"Tetapan TV tidak tersedia");});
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
        Prayers.setZone(this,code,()->{if(isFinishing()||isDestroyed())return;Prayers.Snapshot snapshot=Prayers.snapshot(this);if(pending!=null)pending.dismiss();updateClockAndPrayer();AzanScheduler.schedule(this);toast(snapshot.error().isEmpty()?"Jadual waktu solat dikemas kini":snapshot.error());});
    }

    // ---------- pickers, wallpaper, inputs ----------
    private void pickWallpaper(){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(picker.resolveActivity(getPackageManager())==null){toast("TV ini tiada pemilih fail gambar. Wallpaper asal masih tersedia.");return;}try{startActivityForResult(picker,REQUEST_WALLPAPER);}catch(RuntimeException e){toast("Pemilih gambar tidak dapat dibuka pada TV ini.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(request==REQUEST_WALLPAPER){try{if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}preferences.wallpaperUri(uri.toString());loadWallpaper();}
        else if(request==REQUEST_AZAN)importAudio(uri,AzanSound.DEFAULT);
        else if(request==REQUEST_AZAN_FAJR)importAudio(uri,AzanSound.FAJR);
    }
    private void loadWallpaper(){
        final int generation=++reloadGeneration;String custom=preferences.wallpaperUri();
        work.execute(()->{Bitmap decoded=null;boolean customFailed=false;try{decoded=decodeWallpaper(custom);}catch(Exception e){customFailed=!custom.isEmpty();try{decoded=decodeWallpaper("");}catch(Exception ignored){}}
            Bitmap ready=decoded;boolean failed=customFailed;handler.post(()->{if(isFinishing()||isDestroyed()||generation!=reloadGeneration)return;wallpaper=ready;backdrop.invalidate();if(failed)toast("Gambar pilihan tidak dapat dibaca. Wallpaper asal digunakan.");});});
    }
    private Bitmap decodeWallpaper(String custom)throws Exception{
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;try(InputStream in=wallpaperStream(custom)){BitmapFactory.decodeStream(in,null,bounds);}if(bounds.outWidth<=0)throw new java.io.IOException("Fail gambar tidak sah");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while(bounds.outWidth/options.inSampleSize>1920||bounds.outHeight/options.inSampleSize>1080)options.inSampleSize*=2;options.inPreferredConfig=Bitmap.Config.ARGB_8888;try(InputStream in=wallpaperStream(custom)){return BitmapFactory.decodeStream(in,null,options);}
    }
    private InputStream wallpaperStream(String custom)throws Exception{if(!custom.isEmpty()){InputStream in=getContentResolver().openInputStream(Uri.parse(custom));if(in==null)throw new java.io.IOException("Gambar tidak ditemui");return in;}try{return getAssets().open("wallpaper.png");}catch(java.io.IOException e){return getAssets().open("wallpaper.jpg");}}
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
    private final class Backdrop extends FrameLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Backdrop(Context c){super(c);setWillNotDraw(false);setClipChildren(false);}
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight();canvas.drawColor(INK);
            if(preferences.wallpaper()&&wallpaper!=null){
                float scale=Math.max((float)w/wallpaper.getWidth(),(float)h/wallpaper.getHeight());float bw=wallpaper.getWidth()*scale,bh=wallpaper.getHeight()*scale;canvas.drawBitmap(wallpaper,null,new RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2),paint);
                canvas.drawColor(0x8C0B0F12); // One calm, even veil keeps any photo quiet.
                paint.setShader(new LinearGradient(0,0,w,0,new int[]{0x990B0F12,0x000B0F12},new float[]{0,.6f},Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);
            }else{paint.setShader(new RadialGradient(w*.82f,h*.12f,w*.75f,new int[]{0xFF1A2327,0xFF0B0F12},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);}
            paint.setShader(new LinearGradient(0,h*.5f,0,h,new int[]{0x000B0F12,0xCC0B0F12},null,Shader.TileMode.CLAMP));canvas.drawRect(0,h*.5f,w,h,paint);paint.setShader(null);
        }
    }
    /** Flat focusable surface: a faint fill at rest, a white ring and slight lift when focused. */
    private class Tile extends FrameLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final float radius;private Runnable focusAction;
        boolean round,quiet,dimWhenIdle;
        Tile(Context c,float radius){super(c);this.radius=radius;setWillNotDraw(false);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setClipChildren(true);setClipToOutline(true);
            setOutlineProvider(new android.view.ViewOutlineProvider(){@Override public void getOutline(View view,android.graphics.Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),round?view.getHeight()/2f:radius);}});
            setOnFocusChangeListener((v,focused)->{float to=focused&&!quiet?(round?1.08f:1.06f):1f;if(!preferences.reducedMotion())animate().scaleX(to).scaleY(to).setDuration(150).start();else{setScaleX(to);setScaleY(to);}setTranslationZ(focused&&!quiet?dp(8):0);invalidate();if(focused){if(focusAction!=null)focusAction.run();if(getParent()==dock)revealDockCard(this);}});}
        void setFocusAction(Runnable callback){focusAction=callback;}
        private float corner(){return round?getHeight()/2f:radius;}
        @Override protected void onDraw(Canvas canvas){
            int fill=isFocused()?(quiet?0x1FFFFFFF:0x29FFFFFF):(round||quiet?0x00000000:0x14FFFFFF);
            if(fill!=0){paint.setStyle(Paint.Style.FILL);paint.setColor(fill);canvas.drawRoundRect(0,0,getWidth(),getHeight(),corner(),corner(),paint);}
        }
        @Override protected void dispatchDraw(Canvas canvas){
            super.dispatchDraw(canvas);float r=corner();
            if(dimWhenIdle&&!isFocused()){paint.setStyle(Paint.Style.FILL);paint.setColor(0x47000000);canvas.drawRoundRect(0,0,getWidth(),getHeight(),r,r,paint);}
            if(isFocused()){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(quiet?1.5f:2.5f));paint.setColor(quiet?0xB3FFFFFF:WHITE);float inset=paint.getStrokeWidth()/2;canvas.drawRoundRect(inset,inset,getWidth()-inset,getHeight()-inset,r,r,paint);}
        }
    }
    private final class PrayerStrip extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);Prayers.Snapshot snapshot;
        PrayerStrip(Context c){super(c);setOnFocusChangeListener((v,focused)->{invalidate();if(focused)setCaption("Waktu solat  ·  OK untuk tukar zon");});}
        @Override protected void onDraw(Canvas canvas){
            float w=getWidth(),h=getHeight(),r=dp(12);
            if(isFocused()){paint.setStyle(Paint.Style.FILL);paint.setColor(0x1FFFFFFF);canvas.drawRoundRect(0,0,w,h,r,r,paint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.5f));paint.setColor(0xB3FFFFFF);canvas.drawRoundRect(dp(.75f),dp(.75f),w-dp(.75f),h-dp(.75f),r,r,paint);}
            paint.setStyle(Paint.Style.FILL);
            if(snapshot==null||snapshot.times()==null||snapshot.times().isEmpty()){
                paint.setTypeface(face("sans-serif"));paint.setColor(WHITE);paint.setTextSize(dp(compact?13:15));paint.setTextAlign(Paint.Align.LEFT);canvas.drawText("Waktu solat & azan",dp(18),h*.44f,paint);
                paint.setColor(MUTED);paint.setTextSize(dp(compact?10:11));canvas.drawText(snapshot!=null&&!snapshot.error().isEmpty()?snapshot.error():"Pilih zon JAKIM untuk jadual dan azan.",dp(18),h*.74f,paint);
                paint.setColor(ACCENT);paint.setTextAlign(Paint.Align.RIGHT);paint.setTextSize(dp(compact?11:12));canvas.drawText("Pilih zon  ›",w-dp(18),h*.58f,paint);return;
            }
            int count=snapshot.times().size();float column=w/count;long now=System.currentTimeMillis();
            for(int i=0;i<count;i++){
                Prayers.Time t=snapshot.times().get(i);float x=column*(i+.5f);boolean next=t.epochMillis()==snapshot.nextEpochMillis();boolean passed=t.epochMillis()<=now;
                paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(face("sans-serif"));paint.setTextSize(dp(compact?10:11));paint.setColor(next?ACCENT:MUTED);paint.setAlpha(passed&&!next?120:255);canvas.drawText(t.label().toUpperCase(MALAY),x,h*.38f,paint);
                paint.setTypeface(face(next?"sans-serif-medium":"sans-serif-light"));paint.setTextSize(dp(compact?14:17));paint.setColor(next?ACCENT:WHITE);paint.setAlpha(passed&&!next?110:255);canvas.drawText(t.display(),x,h*.72f,paint);paint.setAlpha(255);
                if(next){paint.setColor(ACCENT);canvas.drawRoundRect(x-dp(10),h-dp(5),x+dp(10),h-dp(3),dp(1),dp(1),paint);}
            }
        }
    }
    private final class Glyph extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final String kind;
        Glyph(Context c,String kind){super(c);this.kind=kind;}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float scale=Math.min(getWidth(),getHeight())/24f;canvas.save();canvas.translate((getWidth()-24*scale)/2,(getHeight()-24*scale)/2);canvas.scale(scale,scale);paint.setColor(WHITE);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            if(kind.equals("grid")){for(int x:new int[]{4,14})for(int y:new int[]{4,14})canvas.drawRoundRect(x,y,x+6,y+6,1.5f,1.5f,paint);}
            else if(kind.equals("inputs")){canvas.drawRoundRect(2,4,22,17,2,2,paint);canvas.drawLine(8,21,16,21,paint);canvas.drawLine(7,10.5f,16,10.5f,paint);canvas.drawLine(13,7.5f,16,10.5f,paint);canvas.drawLine(16,10.5f,13,13.5f,paint);}
            else if(kind.equals("back")){canvas.drawLine(18,12,5,12,paint);canvas.drawLine(5,12,11,6,paint);canvas.drawLine(5,12,11,18,paint);}
            else{canvas.drawCircle(12,12,3,paint);canvas.drawCircle(12,12,8,paint);for(int i=0;i<6;i++){double angle=i*Math.PI/3;canvas.drawLine(12+(float)Math.cos(angle)*8,12+(float)Math.sin(angle)*8,12+(float)Math.cos(angle)*10.5f,12+(float)Math.sin(angle)*10.5f,paint);}}
            canvas.restore();
        }
    }
}
