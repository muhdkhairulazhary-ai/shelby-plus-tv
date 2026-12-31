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
import android.graphics.Path;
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
import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native TV home. Every visible app tile comes from the device's package manager. */
public final class MainActivity extends Activity {
    static final int INK=Color.rgb(11,15,18), WHITE=Color.rgb(242,244,243), MUTED=Color.rgb(143,154,156);
    private static final int REQUEST_WALLPAPER=71, REQUEST_AZAN=72, REQUEST_AZAN_FAJR=73, REQUEST_APK=74;
    private static final Locale MALAY=new Locale("ms","MY");
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private LauncherPreferences preferences;
    private Backdrop backdrop;
    private FrameLayout root;
    private LinearLayout home;
    private MacDock macDock;
    private SettingsPanel settingsPanel,tvPanel;
    private static final int DOCK_APPS=6,DESKTOP_DOCK_APPS=6; // 0.38.2: back to 6, nine felt crowded
    private int dockLimit(){return desktop?DESKTOP_DOCK_APPS:DOCK_APPS;}
    private TextView clock,date,heroEyebrow,heroTitle,heroTime,heroLeft,footballSub,weatherLabel,weatherTemp,weatherCond,weatherSub,ramadanLabel,ramadanValue,ramadanNote;
    private LinearLayout heroMeta,today,footballRow,menuBar;private TextView barPrayer,barTemp;private WeatherIcon barWeather;private View barSep1;private WeatherIcon heroGlyph;private View heroRule,forecastRule;
    private WeatherFx weatherFx;private long fxPreviewUntil;private WeatherIcon weatherIcon;private ProgressLine ramadanBar;private LinearLayout forecast;private boolean ramadanSoon;
    private View lastPill,remoteButton,radioButton,gridReturn,lastWatch;private RadioPanel radioPanel;private RadioNowPlaying radioNow;
    private LinearLayout heroRow;private View footballTitle,footballScroll,controlButton,searchButton;private ControlCenter controlCenter;private Spotlight spotlight;private ZoomCard zoom;
    private TextView watchTitle,watchSubtitle;
    private WatchNext watchNext;private LinearLayout watchSection,watchRow;private final List<View> watchCards=new ArrayList<>();private final List<ImageView> watchImages=new ArrayList<>();
    private List<WatchNext.Item> watchItems=new ArrayList<>();private boolean watchLoading,homeCompact;private String watchSignature="";private final List<View> ramadanViews=new ArrayList<>();
    private float unit=1f;
    private MiniPlayer miniPlayer;
    private String wallpaperKey="";private int wallpaperVersion=-1;private int moonDay;
    private FootballPanel football;private SetupWizard setup;
    private DesktopPanel desktopPanel;private LinearLayout desktopIsland;private boolean desktop;
    private PrayerChips chips;private MosqueArt heroArt;private RamadanBar ramadanProgress;private LinearLayout ramadanRow;private final TextView[] ramadanTimes=new TextView[4];private boolean ramadanOn;
    static final int GOLD=0xFFFCD34D;
    private final List<AppsCatalog.App> apps=new ArrayList<>();
    private List<AppsCatalog.App> dockApps=new ArrayList<>();
    private View clockSaver;private TextView saverClock,saverDate,saverPrayer;private long lastInput=android.os.SystemClock.elapsedRealtime(),saverMoved;
    private View appGrid,azanOverlay,lastDockFocus,settingsButton,allAppsButton,inputsButton;
    private boolean compact,resumed,loading,failed,receiverRegistered;
    private int reloadGeneration;private boolean azanScreenOpened;
    private long nextDataRefresh;
    private Bitmap wallpaper;
    private final BroadcastReceiver packageChanges=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){loadApps();}};
    private final Runnable tick=new Runnable(){@Override public void run(){
        updateClockAndPrayer();syncAzanOverlay();updateClockSaver();
        if(android.os.SystemClock.elapsedRealtime()>=nextDataRefresh){nextDataRefresh=android.os.SystemClock.elapsedRealtime()+60_000;Prayers.ensureFresh(MainActivity.this,MainActivity.this::updateClockAndPrayer);football.refresh();refreshWatch();
            String zone=Prayers.zone(MainActivity.this);if(!zone.isEmpty())Weather.refresh(MainActivity.this,zone,MainActivity.this::updateClockAndPrayer);
            Updater.check(MainActivity.this,false,error->updateBadge());updateBadge();updateSky();}
        if(!wallpaperKey.equals(wantedWallpaper())||wallpaperVersion!=Wallpapers.version||(Moon.spot(wallpaperKey)!=null&&moonDay!=Moon.today(MainActivity.this)))loadWallpaper();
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
        maybeSplash(getIntent(),false);
        UiSound.init(this);
        // First run: the setup wizard (only on a fresh install; an update counts as already set up).
        if(!preferences.setupDone()){if(freshInstall()){preferences.settingsAdvanced(false);handler.postDelayed(this::showSetup,900);}else preferences.setupDone(true);}
        if(getIntent()!=null&&getIntent().getBooleanExtra("radio_now",false))handler.postDelayed(this::showRadioNow,600);
        IntentFilter filter=new IntentFilter();filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addDataScheme("package");
        if(Build.VERSION.SDK_INT>=33)registerReceiver(packageChanges,filter,Context.RECEIVER_EXPORTED);else registerReceiver(packageChanges,filter);
        AzanScheduler.schedule(this);receiverRegistered=true;
        // ADB Tools: reconnect quietly (the TV already trusts Shelby+'s key), so its features work after an update or restart.
        if(preferences.adbAuto()&&!AdbTools.get(this).connected())AdbTools.get(this).connect(error->{if(error==null&&!isDestroyed()){TvControl.get(this).grantSelf();handler.postDelayed(()->{watchSignature="";refreshWatch();},2500);}});

        String previous=CrashLog.takePrevious(this);
        if(!previous.isEmpty())handler.postDelayed(()->{if(!isFinishing())new Sheet.Builder(this).setTitle("Launcher terhenti sebelum ini").setMessage(previous).setPositiveButton("Tutup",null).show();},1200);
    }
    /** A one-minute sample session so the Now Playing card can be seen without another app (emulator check). */
    private android.media.session.MediaSession demoSession;
    private void mediaDemo(){
        if(demoSession!=null)demoSession.release();
        android.media.session.MediaSession s=new android.media.session.MediaSession(this,"shelby-demo");demoSession=s;
        Bitmap art=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);android.graphics.Canvas c=new android.graphics.Canvas(art);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setShader(new LinearGradient(0,0,256,256,0xFF1DB98A,0xFF1F3B8F,Shader.TileMode.CLAMP));c.drawRect(0,0,256,256,p);p.setShader(null);
        p.setColor(0xE6FFFFFF);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(120);c.drawText("♪",128,170,p);
        s.setMetadata(new android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE,"Contoh lagu")
            .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST,"Pratonton Shelby+").putLong(android.media.MediaMetadata.METADATA_KEY_DURATION,215_000)
            .putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART,art).build());
        s.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(android.media.session.PlaybackState.STATE_PLAYING,72_000,1f)
            .setActions(android.media.session.PlaybackState.ACTION_PLAY_PAUSE|android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT|android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS|android.media.session.PlaybackState.ACTION_SEEK_TO).build());
        s.setActive(true);NowPlaying.demo=s.getController();
        handler.postDelayed(()->{if(demoSession==s){NowPlaying.demo=null;s.release();demoSession=null;}},60_000);
    }
    /** Boot splash after the TV starts (or on request from the emulator check). */
    private void maybeSplash(Intent intent,boolean onlyForced){
        boolean force=intent!=null&&intent.getBooleanExtra("splash",false);
        if(onlyForced&&!force)return;
        if(root==null||!(force||preferences.bootSplash()&&Splash.due(false)))return;
        new Splash(this,unit).play(root,preferences.reducedMotion(),null);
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
    @Override protected void onResume(){super.onResume();if(failed)return;ensureAzanVoice();Screenshots.home=this::captureHome;{String z=Prayers.zone(this);if(!z.isEmpty())Weather.refresh(this,z,this::updateClockAndPrayer);}resumed=true;lastInput=android.os.SystemClock.elapsedRealtime();returnZoom();if(weatherFx!=null)weatherFx.start();handler.removeCallbacks(tick);handler.post(tick);Prayers.ensureFresh(this,this::updateClockAndPrayer);football.refresh();refreshWatch();}
    @Override protected void onPause(){homeFront=false;if(failed){super.onPause();return;}if(weatherFx!=null)weatherFx.stop();resumed=false;handler.removeCallbacks(tick);super.onPause();}
    @Override protected void onNewIntent(Intent intent){
        // Preview of the weather effect (used by the emulator check): rain / storm / stars, until the next weather update.
        if(intent!=null&&intent.getBooleanExtra("mediademo",false))mediaDemo();
        if(intent!=null&&intent.getBooleanExtra("widgeteditor",false))handler.postDelayed(this::showWidgetEditor,500);
        if(intent!=null&&intent.getBooleanExtra("filesstack",false))handler.postDelayed(()->{if(macDock!=null)for(View v:macDock.icons())if("__files".equals(v.getTag())){v.requestFocus();showFilesStack(v);}},500);
        if(intent!=null&&intent.getBooleanExtra("radio_now",false))handler.post(this::showRadioNow);
        if(intent!=null&&intent.getBooleanExtra("radio",false))handler.post(this::showRadio);
        // Ramadan preview (emulator check, and a look before Ramadan): --ez ramadandemo true|false, --ez berbukademo true.
        if(intent!=null&&intent.hasExtra("ramadandemo")){Prayers.demoUntil=intent.getBooleanExtra("ramadandemo",false)?System.currentTimeMillis()+15*60_000L:0;handler.post(this::updateClockAndPrayer);}
        if(intent!=null&&intent.getBooleanExtra("berbukademo",false))handler.post(()->{if(azanOverlay==null)showAzanOverlay(new AzanService.Playing("maghrib-demo","Maghrib",System.currentTimeMillis(),Prayers.snapshot(this).zone()));});
        if(intent!=null&&intent.getBooleanExtra("setup",false))handler.post(this::showSetup);
        if(intent!=null&&intent.hasExtra("dockstyle")){boolean on=!"gelap".equals(intent.getStringExtra("dockstyle"));preferences.dockLight(on);if(macDock!=null)macDock.light(on);}
        if(intent!=null&&intent.hasExtra("homestyle")){String v="desktop".equals(intent.getStringExtra("homestyle"))?"desktop":"tv";if(!v.equals(preferences.homeStyle())){preferences.homeStyle(v);desktopWallpaper(v);handler.post(this::recreate);}}
        if(intent!=null&&intent.hasExtra("settingsadvanced"))preferences.settingsAdvanced(intent.getBooleanExtra("settingsadvanced",true));
        if(intent!=null&&Intent.ACTION_MAIN.equals(intent.getAction())&&intent.hasCategory(Intent.CATEGORY_HOME)&&setup!=null&&setup.showing())setup.homePressed();
        String wall=intent==null?null:intent.getStringExtra("wallpaper");
        if(wall!=null&&(HomeScene.builtIn(wall)||HomeScene.variant(wall))){previewWall=wall;previewWallUntil=android.os.SystemClock.elapsedRealtime()+60_000;loadWallpaper();}
        String fx=intent==null?null:intent.getStringExtra("weatherfx");
        String sky=intent==null?null:intent.getStringExtra("skyat");
        if(sky!=null)try{java.time.LocalTime lt=java.time.LocalTime.parse(sky);skyPreviewAt=java.time.ZonedDateTime.of(java.time.LocalDate.now(PrayerTimes.ZONE),lt,PrayerTimes.ZONE).toInstant().toEpochMilli();skyPreviewUntil=android.os.SystemClock.elapsedRealtime()+60_000;updateSky();}catch(RuntimeException ignored){}
        maybeSplash(intent,true);
        if(fx!=null&&weatherFx!=null)try{WeatherFx.Mode m=WeatherFx.Mode.valueOf(fx.toUpperCase(Locale.ROOT));weatherFx.set(m);fxPreviewUntil=m==WeatherFx.Mode.NONE?0:android.os.SystemClock.elapsedRealtime()+60_000;}catch(IllegalArgumentException ignored){}
super.onNewIntent(intent);if(failed)return;lastInput=android.os.SystemClock.elapsedRealtime();if(clockSaver!=null)hideClockSaver();if(azanOverlay!=null)return;closeControl();closeSpotlight();if(settingsPanel!=null)closeSettings();if(appGrid!=null)closeGrid();focusDock(true);}
    @Override public void onBackPressed(){if(failed){super.onBackPressed();return;}if(azanOverlay!=null)AzanService.stop(this);else if(controlCenter!=null)closeControl();else if(spotlight!=null)closeSpotlight();else if(tvPanel!=null)tvPanel.back();else if(settingsPanel!=null)settingsPanel.back();else if(appGrid!=null){if(openFolder!=null)showFolders();else closeGrid();}else if(homeExpanded){expandHome(false);focusDock(false);}else if(macDock!=null&&macDock.first()!=null)macDock.first().requestFocus();}
    @Override public boolean onKeyDown(int code,KeyEvent event){if(failed)return super.onKeyDown(code,event);if(code==KeyEvent.KEYCODE_SEARCH&&azanOverlay==null&&settingsPanel==null){if(spotlight==null)showSpotlight();return true;}
        if(code==KeyEvent.KEYCODE_MENU&&azanOverlay==null){closeControl();closeSpotlight();if(settingsPanel!=null)closeSettings();else showSettings();return true;}return super.onKeyDown(code,event);}
    @Override protected void onDestroy(){resumed=false;if(demoSession!=null){NowPlaying.demo=null;demoSession.release();demoSession=null;}MediaWatcher.onActive=null;if(Screenshots.home!=null)Screenshots.home=null;handler.removeCallbacksAndMessages(null);if(receiverRegistered)unregisterReceiver(packageChanges);if(failed){work.shutdownNow();super.onDestroy();return;}work.shutdownNow();football.close();if(watchNext!=null)watchNext.close();super.onDestroy();}

    // ---------- screenshot of Home itself (instant, no permission) ----------
    private volatile boolean homeFront;
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);homeFront=focus&&resumed&&!failed;if(focus)refreshSettings(); /* a settings sub-dialog just closed */}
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
    private TextView text(String value,float size,int color){TextView view=new TextView(this);view.setTypeface(Fonts.of("sans-serif",Typeface.NORMAL));view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setFontFeatureSettings("tnum");view.setIncludeFontPadding(false);return view;}
    private TextView label(String value){TextView v=text(value,10,MUTED);v.setLetterSpacing(.16f);v.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));return v;}
    private static Typeface face(String family){return Fonts.of(family,Typeface.NORMAL);}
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
        row.setPadding(u(10),u(8),u(10),u(8));row.setClipChildren(false);row.setClipToPadding(false);
        scroll.setOnScrollChangeListener((v,x,y,ox,oy)->{for(int i=0;i<row.getChildCount();i++)row.getChildAt(i).invalidate();}); /* glass follows the scroll */
        scroll.addView(row,new HorizontalScrollView.LayoutParams(-2,-1));return scroll;
    }
    private TextView brandName;private TopShelf shelf;private View heroWrapRow;private long skyPreviewAt;private long skyPreviewUntil;
    private void paintBrand(){if(brandName!=null)brandName.setText(android.text.Html.fromHtml("<b>shelby</b><font color='"+Accent.hex()+"'><b>+</b></font>",android.text.Html.FROM_HTML_MODE_LEGACY));}
    /** Accent for the wallpaper now showing (or lime); applied live, no restart. */
    private void applyAccent(String key,Bitmap small){
        int next=Accent.LIME;
        if(preferences.accentFollows()&&!key.equals(Wallpapers.NONE)){int[] px=null;
            if(key.equals(Wallpapers.CUSTOM)&&small!=null)try{px=new int[small.getWidth()*small.getHeight()];small.getPixels(px,0,small.getWidth(),0,0,small.getWidth(),small.getHeight());}catch(RuntimeException e){px=null;}
            next=Accent.forScene(key,px);}
        if(Accent.set(this,next,root))paintBrand();
    }
    /** Sky colour over the wallpaper for now (or the preview time). */
    private void updateSky(){
        if(backdrop==null)return;
        long now=System.currentTimeMillis();
        if(android.os.SystemClock.elapsedRealtime()<skyPreviewUntil)now=skyPreviewAt;
        backdrop.sky(preferences.skyTint()?SkyTint.at(Prayers.days(this),now):0);
    }
    /** Top Shelf: show the focused dock app above the dock in place of the widgets. */
    private Object shelfFor;private long lastDockMove;
    /** Only once you move along the dock: arriving on Home (focus lands in the dock) keeps the widgets. */
    private void showShelf(Object tag){
        if(shelf==null||heroRow==null||desktop)return;
        if(shelfFor==null&&android.os.SystemClock.uptimeMillis()-lastDockMove>600)return;
        AppsCatalog.App app=null;if(tag instanceof String pkg&&!pkg.startsWith("__"))for(AppsCatalog.App a:apps)if(a.pkg().equals(pkg)){app=a;break;}
        if(app==null||!preferences.topShelf()||settingsPanel!=null||appGrid!=null){hideShelf();return;}
        shelf.show(app.name(),app.banner(),Icons.app(app.pkg(),app.icon(),u(120)),RecentApps.ago(RecentApps.openedAt(this,app.pkg()),System.currentTimeMillis()));
        boolean was=shelfFor!=null;shelfFor=tag;
        if(was)return;
        shelf.setVisibility(View.VISIBLE);
        if(preferences.reducedMotion()){shelf.setAlpha(1);heroRow.setAlpha(0);heroRow.setVisibility(View.INVISIBLE);return;}
        Motion.run(shelf,0,260,new android.view.animation.DecelerateInterpolator(),t->{if(shelfFor==null)return;shelf.setAlpha(t);shelf.setTranslationY(u(14)*(1-t));heroRow.setAlpha(1-t);},()->{if(shelfFor!=null)heroRow.setVisibility(View.INVISIBLE);});
    }
    private void hideShelf(){
        if(shelf==null||shelfFor==null)return;shelfFor=null;heroRow.setVisibility(View.VISIBLE);
        if(preferences.reducedMotion()){shelf.setVisibility(View.GONE);heroRow.setAlpha(1);return;}
        Motion.run(shelf,0,220,new android.view.animation.DecelerateInterpolator(),t->{if(shelfFor!=null)return;shelf.setAlpha(1-t);heroRow.setAlpha(t);},()->{if(shelfFor==null){shelf.setVisibility(View.GONE);heroRow.setAlpha(1);}});
    }
    private void buildHome(){
        desktop=preferences.desktopHome();
        backdrop=new Backdrop(this);root=backdrop;setContentView(root);
        weatherFx=new WeatherFx(this,unit);root.addView(weatherFx,new FrameLayout.LayoutParams(-1,-1)); // over the wallpaper, under everything else
        home=vertical();home.setClipChildren(false);home.setClipToPadding(false);root.addView(home,new FrameLayout.LayoutParams(-1,-1));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->applySafeArea(r-l,b-t));

        // macOS-style menu bar: brand and menu on the left, status on the right. Edge to edge (applySafeArea).
        menuBar=horizontal();home.addView(menuBar,lp(-1,u(38))); // see-through, like macOS 27: text straight on the wallpaper
        brandName=utext("",17,WHITE);paintBrand();brandName.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);menuBar.addView(brandName);
        menuBar.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        searchButton=searchPill();menuBar.addView(searchButton);
        allAppsButton=menuItem("Aplikasi","Semua aplikasi",this::showGrid);menuBar.addView(allAppsButton);
        inputsButton=menuItem("Input","Input TV",this::openInputs);menuBar.addView(inputsButton);
        remoteButton=menuItem("Remote","Remote telefon",this::showRemote);menuBar.addView(remoteButton);
        radioButton=menuItem("Radio","Radio Malaysia",this::showRadio);menuBar.addView(radioButton);
        settingsButton=menuItem("Tetapan","Tetapan Shelby",this::showSettings);menuBar.addView(settingsButton);
        menuBar.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        barPrayer=Accent.tint(barText(Accent.color));barPrayer.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(14));menuBar.addView(barPrayer);
        barWeather=new WeatherIcon(this);LinearLayout.LayoutParams bwp=lp(u(22),u(22));bwp.leftMargin=u(18);menuBar.addView(barWeather,bwp);
        barTemp=barText(0xF2FFFFFF);barTemp.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(14));LinearLayout.LayoutParams btp=lp(-2,-2);btp.leftMargin=u(4);menuBar.addView(barTemp,btp);
        barSep1=barSeparator();menuBar.addView(barSep1);
        date=barText(0xF2FFFFFF);date.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(14));date.setMaxLines(1);menuBar.addView(date);
        menuBar.addView(barSeparator());
        clock=barText(0xFFFFFFFF);clock.setTypeface(face("sans-serif-medium"));menuBar.addView(clock);
        Tile cc=new Tile(this,u(9));cc.menu=true;cc.setContentDescription("Control Center");cc.setOnClickListener(v->showControl());
        cc.addView(new View(this){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(Canvas c){ // two little switches
            float w=getWidth(),h=getHeight(),bw=u(17),bh=u(7),x=(w-bw)/2,y1=h/2-bh-u(1.5f),y2=h/2+u(1.5f);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,u(1.4f)));p.setColor(WHITE);
            c.drawRoundRect(x,y1,x+bw,y1+bh,bh/2,bh/2,p);c.drawRoundRect(x,y2,x+bw,y2+bh,bh/2,bh/2,p);p.setStyle(Paint.Style.FILL);c.drawCircle(x+bh/2,y1+bh/2,bh*.28f,p);c.drawCircle(x+bw-bh/2,y2+bh/2,bh*.28f,p);}},new FrameLayout.LayoutParams(u(34),-1));
        LinearLayout.LayoutParams ccp=lp(u(34),u(26));ccp.leftMargin=u(14);menuBar.addView(cc,ccp);controlButton=cc;
        if(desktop)desktopMenuBar();
        shadowText(menuBar);
        if(desktop){ // see-through, but readable on bright pictures: a faint dark fade from the top and a deeper shadow
            menuBar.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x66000000,0x33000000,0x00000000}));
            deepShadow(menuBar);}

        // Hero (next prayer, or Berbuka/Imsak in Ramadan) and the "Hari ini" card.
        heroRow=horizontal();heroRow.setGravity(Gravity.TOP);heroRow.setClipChildren(false);LinearLayout.LayoutParams hp=lp(-1,-2);hp.topMargin=u(22);
        FrameLayout heroWrap=new FrameLayout(this);heroWrap.setClipChildren(false);heroWrap.addView(heroRow,new FrameLayout.LayoutParams(-1,-2));home.addView(heroWrap,hp);heroWrapRow=heroWrap;
        ramadanRow=buildRamadanRow();ramadanRow.setVisibility(View.GONE);LinearLayout.LayoutParams rrp=lp(-1,u(50));rrp.topMargin=u(16);home.addView(ramadanRow,rrp);
        shelf=new TopShelf(this,unit);shelf.setVisibility(View.GONE);heroWrap.addView(shelf,new FrameLayout.LayoutParams(-1,-1));
        // Widgets on the desktop: frosted glass cards, all the same height.
        FrameLayout heroCard=new FrameLayout(this);heroCard.setClipChildren(false);heroCard.setBackground(new Glass(heroCard,u(24),Math.max(1,u(1))));heroRow.addView(heroCard,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout hero=vertical();hero.setClipChildren(false);hero.setPadding(u(26),u(18),u(26),u(16));
        MosqueArt art=new MosqueArt(this);heroArt=art;heroCard.addView(art,new FrameLayout.LayoutParams(-1,-1));heroCard.addView(hero,new FrameLayout.LayoutParams(-1,-2));
        LinearLayout eyebrowRow=horizontal();heroGlyph=new WeatherIcon(this);heroGlyph.set("sun",true);eyebrowRow.addView(heroGlyph,lp(u(22),u(22)));
        heroEyebrow=utext("",12,0xD9E6EBEE);heroEyebrow.setLetterSpacing(.12f);heroEyebrow.setTypeface(face("sans-serif-medium"));LinearLayout.LayoutParams ep=lp(-2,-2);ep.leftMargin=u(10);eyebrowRow.addView(heroEyebrow,ep);hero.addView(eyebrowRow);
        heroTitle=utext("",64,WHITE);heroTitle.setTypeface(face("sans-serif-thin"));heroTitle.setLetterSpacing(-.02f);heroTitle.setMaxLines(1);
        heroTitle.setAutoSizeTextTypeUniformWithConfiguration(u(30),u(80),Math.max(1,u(2)),TypedValue.COMPLEX_UNIT_PX); // long words shrink to fit the widget
        LinearLayout.LayoutParams tp=lp(-1,u(86));tp.topMargin=u(6);hero.addView(heroTitle,tp);
        heroMeta=horizontal();heroMeta.setGravity(Gravity.BOTTOM);heroTime=utext("",24,0xFFE8ECEE);heroTime.setTypeface(face("sans-serif-light"));heroMeta.addView(heroTime);
        heroLeft=Accent.tint(utext("",24,Accent.color));heroLeft.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams lpl=lp(-2,-2);lpl.leftMargin=u(16);heroMeta.addView(heroLeft,lpl);
        LinearLayout.LayoutParams mp=lp(-2,-2);mp.topMargin=u(4);hero.addView(heroMeta,mp);
        heroRule=null;art.anchor=null;
        ramadanProgress=new RamadanBar(this);ramadanProgress.setVisibility(View.GONE);LinearLayout.LayoutParams rpp=lp(-1,u(40));rpp.topMargin=u(14);rpp.rightMargin=u(120);hero.addView(ramadanProgress,rpp);
        chips=new PrayerChips(this);chips.setId(View.generateViewId());chips.setFocusable(true);chips.setFocusableInTouchMode(true);chips.setContentDescription("Waktu solat. Tekan OK untuk lihat semua waktu.");chips.setOnClickListener(v->{if(ramadanOn)showRamadanSheet();else showPrayerTimes();});
        LinearLayout.LayoutParams cp=lp(-2,u(40));cp.topMargin=u(18);hero.addView(chips,cp);
        football=new FootballPanel(this,compact,unit);
        View team=football.teamWidget(desktop);LinearLayout.LayoutParams tw=lp(u(330),-1);tw.leftMargin=u(18);heroRow.addView(team,tw);
        today=buildTodayCard();LinearLayout.LayoutParams wp=lp(u(270),-1);wp.leftMargin=u(18);heroRow.addView(today,wp);
        // Desktop style (Mockup Z1): the same cards and chips, laid out as widgets on the wallpaper.
        if(desktop){heroRow.setVisibility(View.GONE);desktopPanel=new DesktopPanel(this,unit,chips,team);desktopPanel.arrange(DesktopWidgets.parse(preferences.desktopWidgets()));chips.setOnLongClickListener(v->{showWidgetEditor();return true;});heroWrap.addView(desktopPanel,new FrameLayout.LayoutParams(-1,-2));}

        // Expanded Home (after DOWN from the apps): the cards fold into this one line.
        summaryLine=utext("",13,0xD9E6EBEE);summaryLine.setLetterSpacing(.12f);summaryLine.setTypeface(face("sans-serif-medium"));summaryLine.setMaxLines(1);summaryLine.setVisibility(View.GONE);
        summaryLine.setShadowLayer(u(5),0,u(1),0x73000000);LinearLayout.LayoutParams slp=lp(-1,-2);slp.topMargin=u(14);home.addView(summaryLine,slp);
        spacerTop=new View(this);home.addView(spacerTop,new LinearLayout.LayoutParams(1,0,1));

        // Football: the favourite-team card, then match pills.
        TextView[] fsub=new TextView[1];footballTitle=(View)sectionTitle(home,"Bola sepak",fsub).getParent();footballSub=fsub[0];
        footballRow=horizontal();HorizontalScrollView fs=rowScroll(footballRow);LinearLayout.LayoutParams fl=lp(-1,u(92+16));fl.topMargin=u(4);home.addView(fs,fl);
        football.pills(footballRow,this::linkRows);footballScroll=fs;applyFootballRow();

        // Apple TV-style app row: six favourite apps, then all apps after a divider (Input TV lives in the menu bar).
        FrameLayout dockWrap=new FrameLayout(this);dockWrap.setClipChildren(false);dockWrap.setClipToPadding(false);LinearLayout.LayoutParams dw=lp(-1,u(desktop?MacDock.desktopHeight():MacDock.height()));dw.topMargin=u(20);home.addView(dockWrap,dw);
        macDock=new MacDock(this,unit,preferences.reducedMotion(),desktop);
        MediaWatcher.onActive=()->handler.post(()->{if(macDock!=null)macDock.refreshDots();});
        macDock.keys(new MacDock.Keys(){
            @Override public boolean up(){hideShelf();if(homeExpanded){expandHome(false);return true;}View target=aboveDock();if(target==null)return false;target.requestFocus();revealDockCard(target);return true;}
            @Override public boolean down(){if(watchCards.isEmpty()){showGrid();return true;}hideShelf();expandHome(true);View c=lastWatch!=null&&lastWatch.isAttachedToWindow()?lastWatch:watchCards.get(0);c.requestFocus();return true;}
        });
        dockWrap.addView(macDock,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER_HORIZONTAL|Gravity.TOP));

        // Teruskan menonton / Baru dibuka: under the apps, shown once you press DOWN (a hint says it is there).
        watchSection=vertical();watchSection.setClipChildren(false);watchSection.setClipToPadding(false);watchSection.setVisibility(View.GONE);
        TextView[] wsub=new TextView[1];watchTitle=sectionTitle(watchSection,"Teruskan menonton",wsub);watchSubtitle=wsub[0];
        watchRow=horizontal();watchRow.setGravity(Gravity.TOP);HorizontalScrollView ws=rowScroll(watchRow);LinearLayout.LayoutParams wl=lp(-1,u(99+50+16));wl.topMargin=u(2);watchSection.addView(ws,wl);
        LinearLayout.LayoutParams wsp=lp(-1,-2);wsp.topMargin=u(6);home.addView(watchSection,wsp);
        watchNext=new WatchNext(this);watchNext.onImage(this::refreshWatchImages);

        // Bottom: the mini player on the left, the "more below" hint in the middle.
        FrameLayout bottom=new FrameLayout(this);bottom.setClipChildren(false);LinearLayout.LayoutParams bp=lp(-1,u(58));bp.topMargin=u(4);home.addView(bottom,bp);
        Hint hint=new Hint(this);hint.setVisibility(View.GONE);hintView=hint;
        bottom.addView(hint,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_HORIZONTAL|Gravity.TOP));
        miniPlayer=new MiniPlayer(this,unit);miniPlayer.toDock(()->{if(macDock!=null&&macDock.first()!=null)macDock.first().requestFocus();});
        if(desktop&&desktopPanel!=null){miniPlayer.wide(1.3f);desktopPanel.addPlayer(miniPlayer);}else{FrameLayout.LayoutParams mpp=new FrameLayout.LayoutParams(u(250),-2,Gravity.START|Gravity.TOP);bottom.addView(miniPlayer,mpp);}
        spacerBottom=new View(this);home.addView(spacerBottom,new LinearLayout.LayoutParams(1,0,0));
        drawDock();updateClockAndPrayer();
    }
    private LinearLayout buildTodayCard(){
        LinearLayout card=vertical();card.setPadding(u(22),u(18),u(22),u(20));card.setBackground(new Glass(card,u(24),Math.max(1,u(1))));
        LinearLayout head=horizontal();
        head.addView(new View(this){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(Canvas c){ // map pin
            float w=getWidth(),h=getHeight(),r=w*.34f,cx=w/2,cy=h*.38f;p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.4f,u(1.6f)));p.setColor(0xD9E6EBEE);p.setStrokeJoin(Paint.Join.ROUND);
            Path pin=new Path();pin.addArc(new RectF(cx-r,cy-r,cx+r,cy+r),150,240);pin.lineTo(cx,h*.94f);pin.close();c.drawPath(pin,p);c.drawCircle(cx,cy,r*.36f,p);}},lp(u(16),u(18)));
        weatherLabel=utext("CUACA",12,0xD9E6EBEE);weatherLabel.setLetterSpacing(.12f);weatherLabel.setTypeface(face("sans-serif-medium"));LinearLayout.LayoutParams wlp=lp(-2,-2);wlp.leftMargin=u(8);head.addView(weatherLabel,wlp);card.addView(head);
        LinearLayout wx=horizontal();LinearLayout.LayoutParams wxp=lp(-1,-2);wxp.topMargin=u(8);card.addView(wx,wxp);
        weatherIcon=new WeatherIcon(this);wx.addView(weatherIcon,lp(u(40),u(40)));
        weatherTemp=utext("—",52,WHITE);weatherTemp.setTypeface(face("sans-serif-thin"));LinearLayout.LayoutParams tp=lp(-2,-2);tp.leftMargin=u(12);wx.addView(weatherTemp,tp);
        LinearLayout col=vertical();LinearLayout.LayoutParams cp=lp(0,-2);cp.weight=1;cp.leftMargin=u(12);wx.addView(col,cp);
        weatherCond=utext("",16,WHITE);weatherCond.setMaxLines(2);col.addView(weatherCond);weatherSub=utext("",13,MUTED);weatherSub.setMaxLines(2);LinearLayout.LayoutParams sp=lp(-2,-2);sp.topMargin=u(3);col.addView(weatherSub,sp);
        View rule=new View(this);rule.setBackgroundColor(0x24FFFFFF);LinearLayout.LayoutParams rlp=lp(-1,Math.max(1,u(1)));rlp.topMargin=u(14);card.addView(rule,rlp);forecastRule=rule;
        forecast=horizontal();LinearLayout.LayoutParams fcp=lp(-1,-2);fcp.topMargin=u(10);card.addView(forecast,fcp);
        for(int i=0;i<4;i++){LinearLayout fc=vertical();fc.setGravity(Gravity.CENTER_HORIZONTAL);TextView d=utext("",12,MUTED);fc.addView(d);
            WeatherIcon ic=new WeatherIcon(this);LinearLayout.LayoutParams ip=lp(u(26),u(26));ip.topMargin=u(4);fc.addView(ic,ip);TextView t=utext("",13,WHITE);LinearLayout.LayoutParams tp2=lp(-2,-2);tp2.topMargin=u(3);fc.addView(t,tp2);
            forecast.addView(fc,new LinearLayout.LayoutParams(0,-2,1));}
        View line=new View(this);line.setBackgroundColor(0x1AFFFFFF);LinearLayout.LayoutParams ln=lp(-1,Math.max(1,u(1)));ln.topMargin=u(16);ln.bottomMargin=u(16);card.addView(line,ln);ramadanViews.add(line);
        ramadanLabel=utext("RAMADAN",11,MUTED);ramadanLabel.setLetterSpacing(.18f);card.addView(ramadanLabel);
        LinearLayout ram=horizontal();ram.setGravity(Gravity.BOTTOM);LinearLayout.LayoutParams rp=lp(-1,-2);rp.topMargin=u(6);card.addView(ram,rp);
        ramadanValue=utext("",26,WHITE);ramadanValue.setTypeface(face("sans-serif-light"));ram.addView(ramadanValue,new LinearLayout.LayoutParams(0,-2,1));
        ramadanNote=utext("",12,MUTED);ram.addView(ramadanNote);
        ramadanBar=new ProgressLine(this);LinearLayout.LayoutParams bp=lp(-1,u(4));bp.topMargin=u(10);card.addView(ramadanBar,bp);ramadanViews.add(ramadanLabel);ramadanViews.add(ram);ramadanViews.add(ramadanBar);for(View v:ramadanViews)v.setVisibility(View.GONE);
        card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);return card;
    }

    private void applySafeArea(int width,int height){
        if(home==null||width<=0||height<=0)return;int margin=preferences.screenMargin();
        int horizontal=width*margin/100,vertical=height*margin/100;
        int top=(int)(vertical*.85f);
        if(home.getPaddingLeft()!=horizontal||home.getPaddingTop()!=top){home.setPadding(horizontal,top,horizontal,(int)(vertical*.7f));
            // The menu bar runs edge to edge (into the overscan margin) but keeps its content inside the safe area.
            LinearLayout.LayoutParams bp=(LinearLayout.LayoutParams)menuBar.getLayoutParams();bp.leftMargin=-horizontal;bp.rightMargin=-horizontal;int barTop=desktop?Math.round(top*.4f):top; // Desktop: a thin strip at the very top, like macOS
            bp.topMargin=-top;bp.height=barTop+u(34);menuBar.setLayoutParams(bp);
            menuBar.setPadding(horizontal+u(6),barTop,horizontal+u(6),0);
            if(desktopIsland!=null){FrameLayout.LayoutParams ip=(FrameLayout.LayoutParams)desktopIsland.getLayoutParams();ip.topMargin=barTop+(u(34)-u(26))/2;desktopIsland.setLayoutParams(ip);}}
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
    /** Menu-bar entry: plain text; focus fills it like a macOS menu highlight. */
    private Tile menuItem(String label,String description,Runnable action){
        Tile item=new Tile(this,u(9));item.menu=true;item.setContentDescription(description);
        TextView t=utext(label,15,0xF2FFFFFF);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(u(16),0,u(16),0);t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(t,new FrameLayout.LayoutParams(-2,-1));LinearLayout.LayoutParams p=lp(-2,u(30));p.leftMargin=u(8);item.setLayoutParams(p);
        item.setOnClickListener(v->action.run());return item;
    }
    /** "Cari" as a frosted pill with a magnifier, the first stop of the centred menu. */
    private Tile searchPill(){
        Tile item=new Tile(this,u(15));item.menu=true;item.round=true;item.setContentDescription("Spotlight");item.setBackground(new Glass(item,u(15),Math.max(1,u(1))).round().tint(0x33141A22));
        LinearLayout row=horizontal();row.setPadding(u(16),0,u(20),0);
        row.addView(new View(this){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight(),r=Math.min(w,h)*.3f,cx=w*.44f,cy=h*.44f;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.5f,u(1.8f)));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(WHITE);c.drawCircle(cx,cy,r,p);float d=r*.72f;c.drawLine(cx+d,cy+d,cx+r*1.7f,cy+r*1.7f,p);}},lp(u(18),u(18)));
        TextView t=utext("Cari",15,WHITE);t.setTypeface(face("sans-serif-medium"));t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams tp=lp(-2,-2);tp.leftMargin=u(9);row.addView(t,tp);
        item.addView(row,new FrameLayout.LayoutParams(-2,-1));item.setLayoutParams(lp(-2,u(30)));item.setOnClickListener(v->showSpotlight());return item;
    }
    /** A thin vertical hairline between groups of the status side. */
    private View barSeparator(){View v=new View(this);v.setBackgroundColor(0x40FFFFFF);LinearLayout.LayoutParams p=lp(Math.max(1,u(1)),u(16));p.leftMargin=u(14);p.rightMargin=u(14);v.setLayoutParams(p);return v;}
    /** A soft shadow so menu-bar text stays readable straight on any wallpaper. */
    /**
     * Desktop menu bar (Mockup Z4, see-through since 0.35.2): the menu right after the brand, and the
     * weather and next prayer in a black island in the middle; date, time and Control Center stay on the right.
     */
    private FrameLayout filesStack;
    /**
     * Mockup Z5-5: the dock folder opens like a Mac stack, a column of glass rows rising above it: downloads, gallery,
     * music and a file manager, whichever this TV has. BACK, DOWN from the bottom row, or moving away closes it.
     */
    private void showFilesStack(View anchor){
        if(anchor==null||root==null)return;closeFilesStack(false);
        List<String> names=new ArrayList<>();List<Intent> intents=new ArrayList<>();List<Integer> colors=new ArrayList<>();
        android.content.pm.PackageManager pm=getPackageManager();
        Intent dl=new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS);
        if(dl.resolveActivity(pm)!=null){names.add("Muat turun");intents.add(dl);colors.add(0xFF34C759);}
        Intent gal=Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_GALLERY);
        if(gal.resolveActivity(pm)!=null){names.add("Galeri");intents.add(gal);colors.add(0xFF0A84FF);}
        Intent mus=Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_MUSIC);
        if(mus.resolveActivity(pm)!=null){names.add("Muzik");intents.add(mus);colors.add(0xFFFF9F0A);}
        for(String pkg:new String[]{"com.lonelycatgames.Xplore","com.alphainventor.filemanager","com.estrongs.android.pop","com.mixplorer","com.ghisler.android.TotalCommander","com.google.android.apps.nbu.files","com.android.documentsui","com.google.android.documentsui"}){
            Intent i=pm.getLeanbackLaunchIntentForPackage(pkg);if(i==null)i=pm.getLaunchIntentForPackage(pkg);
            if(i!=null){names.add("Pengurus fail");intents.add(i);colors.add(0xFFFF453A);break;}
        }
        names.add("Urus storan");intents.add(new Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS));colors.add(0xFF8E8E93);
        int[] loc=new int[2],rootLoc=new int[2];anchor.getLocationInWindow(loc);root.getLocationInWindow(rootLoc);
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);col.setClipChildren(false);
        List<View> rows=new ArrayList<>();
        for(int i=names.size()-1;i>=0;i--){ // the first entry sits nearest the folder
            final Intent target=intents.get(i);final int color=colors.get(i);final String label=names.get(i);
            Tile row=new Tile(this,u(14));row.setContentDescription(label);
            LinearLayout in=horizontal();in.setPadding(u(9),0,u(18),0);android.graphics.drawable.GradientDrawable rowBg=new android.graphics.drawable.GradientDrawable();rowBg.setColor(0xD90B1220);rowBg.setCornerRadius(u(14));rowBg.setStroke(Math.max(1,u(1)),0x33FFFFFF);in.setBackground(rowBg);
            View dot=new View(this){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(Canvas c){p.setColor(color);c.drawRoundRect(0,0,getWidth(),getHeight(),getWidth()*.28f,getWidth()*.28f,p);}};
            in.addView(dot,lp(u(28),u(28)));TextView t=utext(label,15,WHITE);LinearLayout.LayoutParams tp=lp(-2,-2);tp.leftMargin=u(12);in.addView(t,tp);
            row.addView(in,new FrameLayout.LayoutParams(-1,-1));
            row.setOnClickListener(v->{closeFilesStack(false);try{startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException e){toast("Tidak dapat dibuka di TV ini");}});
            LinearLayout.LayoutParams rp=lp(u(190),u(44));rp.topMargin=u(8);rp.leftMargin=u((names.size()-1-i)*0f+ (i)*7f);col.addView(row,rp);rows.add(0,row);
        }
        for(View r:rows)r.setOnKeyListener((v,key,e)->{
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return key==KeyEvent.KEYCODE_BACK;
            if(key==KeyEvent.KEYCODE_BACK||(key==KeyEvent.KEYCODE_DPAD_DOWN&&v==rows.get(0))){closeFilesStack(true);return true;}
            if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)return true;
            return false;});
        for(View r:rows)r.setOnFocusChangeListener(chain(r.getOnFocusChangeListener(),(v,f)->{if(!f)handler.post(()->{if(filesStack!=null&&!filesStack.hasFocus())closeFilesStack(false);});}));
        filesStack=new FrameLayout(this);filesStack.setClipChildren(false);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);
        filesStack.addView(col,sp);root.addView(filesStack,new FrameLayout.LayoutParams(-1,-1));
        filesStack.setTag(anchor);
        col.measure(View.MeasureSpec.UNSPECIFIED,View.MeasureSpec.UNSPECIFIED);
        col.setX(loc[0]-rootLoc[0]+anchor.getWidth()/2f-u(30));col.setY(loc[1]-rootLoc[1]-col.getMeasuredHeight()-u(16));
        if(!preferences.reducedMotion()){for(int i=0;i<rows.size();i++){View r=rows.get(i);r.setAlpha(0f);r.setTranslationY(u(30)+i*u(10));r.animate().alpha(1f).translationY(0).setStartDelay(i*35L).setDuration(220).start();}}
        rows.get(0).requestFocus();
    }
    private void closeFilesStack(boolean refocus){
        if(filesStack==null)return;FrameLayout s=filesStack;filesStack=null;Object anchor=s.getTag();root.removeView(s);
        if(refocus&&anchor instanceof View v&&v.isAttachedToWindow())v.requestFocus();
    }
    /** Mockup Z5-4: turn Desktop widgets on/off and move them; Home follows as you go. */
    private void showWidgetEditor(){
        if(desktopPanel==null)return;
        DesktopWidgetsEditor.show(this,DesktopWidgets.parse(preferences.desktopWidgets()),items->{preferences.desktopWidgets(DesktopWidgets.format(items));desktopPanel.arrange(items);});
    }
    private void desktopMenuBar(){
        View first=menuBar.getChildAt(1);LinearLayout.LayoutParams fp=(LinearLayout.LayoutParams)first.getLayoutParams();fp.weight=0;fp.width=u(14);first.setLayoutParams(fp);
        // Compact menu, so it ends well before the island in the middle: a round search button, tighter items.
        if(searchButton instanceof ViewGroup sb&&sb.getChildAt(0) instanceof LinearLayout row){row.setPadding(u(7),0,u(7),0);if(row.getChildCount()>1)row.getChildAt(1).setVisibility(View.GONE);}
        for(View item:new View[]{allAppsButton,inputsButton,remoteButton,radioButton,settingsButton})
            if(item instanceof ViewGroup g&&g.getChildAt(0) instanceof TextView t){t.setPadding(u(9),0,u(9),0);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(14));LinearLayout.LayoutParams ip=(LinearLayout.LayoutParams)item.getLayoutParams();ip.leftMargin=u(3);item.setLayoutParams(ip);}
        LinearLayout island=horizontal();island.setPadding(u(14),0,u(14),0);island.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();pill.setColor(0xF2000000);pill.setCornerRadius(u(13));pill.setStroke(Math.max(1,u(1)),0x26FFFFFF);island.setBackground(pill);
        View[] parts={barWeather,barTemp,barSep1,barPrayer};int at=menuBar.indexOfChild(barPrayer);
        for(View v:parts)menuBar.removeView(v);
        LinearLayout.LayoutParams wp=lp(u(18),u(18));island.addView(barWeather,wp);
        LinearLayout.LayoutParams tp=lp(-2,-2);tp.leftMargin=u(5);island.addView(barTemp,tp);
        island.addView(barSep1);barPrayer.setTextColor(0xF2FFFFFF);island.addView(barPrayer);
        // In the exact middle of the screen, whatever the widths of the menu and the status on either side.
        desktopIsland=island;root.addView(island,new FrameLayout.LayoutParams(-2,u(26),Gravity.TOP|Gravity.CENTER_HORIZONTAL));
    }
    private void deepShadow(View v){if(v instanceof TextView t)t.setShadowLayer(u(8),0,u(1),0xB3000000);else if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)deepShadow(g.getChildAt(i));}
    private void shadowText(View v){if(v instanceof TextView t)t.setShadowLayer(u(5),0,u(1),0x73000000);else if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)shadowText(g.getChildAt(i));}
    private TextView barText(int color){TextView t=utext("",15,color);t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}
    private void updateClockAndPrayer(){
        if(clock==null)return;long nowMs=System.currentTimeMillis();
        ZonedDateTime now=ZonedDateTime.now(PrayerTimes.ZONE);
        setTextChanged(clock,now.format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm a",Locale.ENGLISH)));
        Prayers.Snapshot snapshot=Prayers.snapshot(this);
        setTextChanged(date,now.format(DateTimeFormatter.ofPattern("EEEE d MMM",MALAY)));
        String longDate=now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy",MALAY));
        if(snapshot.hijriLabel()!=null&&!snapshot.hijriLabel().isEmpty())longDate+="  ·  "+snapshot.hijriLabel();
        heroLong=longDate;int hour=now.getHour();heroGlyph.set("sun",hour>=7&&hour<19);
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
            setTextChanged(heroTime,zone.isEmpty()?"Pilih zon untuk waktu solat & azan":hasToday?"Menunggu jadual esok…":heroLong);setTextChanged(heroLeft,"");
            if(summaryLine!=null)setTextChanged(summaryLine,heroLong.toUpperCase(MALAY));
        }
        if(ready&&!(ramadan.active()&&ramadan.berbuka()>nowMs))setTextChanged(barPrayer,"● "+snapshot.nextLabel()+" "+Instant.ofEpochMilli(snapshot.nextEpochMillis()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm",Locale.ENGLISH)));
        else if(ramadan.active()&&ramadan.berbuka()>nowMs)setTextChanged(barPrayer,"● Berbuka "+Instant.ofEpochMilli(ramadan.berbuka()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm",Locale.ENGLISH)));
        else setTextChanged(barPrayer,"");
        chips.snapshot=snapshot;chips.requestLayout();chips.invalidate();
        applyRamadan(ramadan,nowMs);
        if(desktopPanel!=null)desktopPanel.update(ramadan.active()||zone.isEmpty()?heroEyebrow.getText():"SOLAT  ·  "+zone,heroTitle.getText(),heroTime.getText(),heroLeft.getText(),heroLeft.getCurrentTextColor(),snapshot==null?"":snapshot.hijriLabel(),snapshot==null?null:snapshot.times(),snapshot==null?0:snapshot.nextEpochMillis(),preferences.clock24());
        updateToday(zone,ramadan,nowMs);
        boolean status=desktop?barPrayer.length()>0&&barWeather.getVisibility()==View.VISIBLE:barPrayer.length()>0||barWeather.getVisibility()==View.VISIBLE;if(barSep1.getVisibility()!=(status?View.VISIBLE:View.GONE))barSep1.setVisibility(status?View.VISIBLE:View.GONE);
    }
    /** Next prayer (or Berbuka/Imsak in Ramadan): its name big, then its time and a live countdown. */
    private void hero(String eyebrow,String title,long at,long now){
        setTextChanged(heroEyebrow,eyebrow);setTextChanged(heroTitle,title);
        setTextChanged(heroTime,Instant.ofEpochMilli(at).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm a",Locale.ENGLISH))+"  ·");
        long seconds=Math.max(0,(at-now)/1000);setTextChanged(heroLeft,String.format(Locale.ROOT,"dalam %d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60));
        if(summaryLine!=null)setTextChanged(summaryLine,(title+"  "+heroTime.getText().toString().replace("  ·","")+"  ·  "+heroLeft.getText()+(weatherSummary.isEmpty()?"":"     ·     "+weatherSummary)).toUpperCase(MALAY));
    }
    private String heroLong="",weatherSummary="";
    private TextView summaryLine;
    /** "⌄ Teruskan menonton" under the apps: a chevron over the row's name, sized to its text. */
    private final class Hint extends View {
        private String label="";private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Hint(Context c){super(c);p.setTextSize(u(15));p.setTypeface(face("sans-serif"));p.setTextAlign(Paint.Align.CENTER);p.setShadowLayer(u(5),0,u(1),0x99000000);}
        void set(String text){if(text.equals(label))return;label=text;setContentDescription(text);requestLayout();invalidate();}
        @Override protected void onMeasure(int ws,int hs){setMeasuredDimension(resolveSize(Math.round(p.measureText(label)+u(24)),ws),resolveSize(u(42),hs));}
        @Override protected void onDraw(Canvas c){float w=getWidth(),a=u(6),cy=u(8);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.5f,u(1.8f)));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xB3FFFFFF);c.drawLine(w/2-a,cy-a/2,w/2,cy+a/2,p);c.drawLine(w/2,cy+a/2,w/2+a,cy-a/2,p);
            p.setStyle(Paint.Style.FILL);c.drawText(label,w/2,u(34),p);}
    }private View spacerTop,spacerBottom,hintView;private boolean homeExpanded;
    /**
     * Expanded Home: the three cards fold into one line, the apps move up and Teruskan menonton / Baru dibuka shows
     * underneath. UP from the apps (or BACK) folds it back.
     */
    private void expandHome(boolean on){
        if(heroWrapRow==null)return;boolean show=on&&!watchCards.isEmpty();if(show==homeExpanded&&watchSection.getVisibility()==(show?View.VISIBLE:View.GONE))return;homeExpanded=show;
        if(!preferences.reducedMotion())android.transition.TransitionManager.beginDelayedTransition(home,new android.transition.AutoTransition().setDuration(280));
        heroWrapRow.setVisibility(show?View.GONE:View.VISIBLE);summaryLine.setVisibility(show?View.VISIBLE:View.GONE);watchSection.setVisibility(show?View.VISIBLE:View.GONE);
        hintView.setVisibility(!show&&!watchCards.isEmpty()?View.VISIBLE:View.GONE);syncRamadanRow();
        LinearLayout.LayoutParams t=(LinearLayout.LayoutParams)spacerTop.getLayoutParams(),b=(LinearLayout.LayoutParams)spacerBottom.getLayoutParams();
        t.weight=show?0:1;t.height=show?u(26):0;b.weight=show?1:0;spacerTop.setLayoutParams(t);spacerBottom.setLayoutParams(b);
        linkRows();
    }
    /** Weather follows the prayer zone's main town; pick another town in the same zone (e.g. Kota Tinggi in JHR02). */
    private void chooseWeatherTown(){
        String zone=Prayers.zone(this);if(zone.isEmpty()){showZoneDialog();return;}
        List<String> towns=WeatherInfo.towns(zone);List<String> names=new ArrayList<>();WeatherInfo.Place def=WeatherInfo.place(zone);
        names.add("Ikut zon"+(def==null?"":" ("+def.name()+")"));names.addAll(towns);
        new Sheet.Builder(this).setTitle("Bandar cuaca  ·  "+zone).setItems(names.toArray(new String[0]),(d,which)->{
            if(which==0){Weather.clearTown(this);Weather.refresh(this,zone,this::updateClockAndPrayer);refreshSettings();toast("Cuaca ikut zon "+zone+".");return;}
            String town=towns.get(which-1);toast("Mencari "+town+"…");
            Weather.pickTown(this,zone,town,ok->{if(isFinishing()||isDestroyed())return;
                if(ok){Weather.refresh(this,zone,this::updateClockAndPrayer);updateClockAndPrayer();refreshSettings();toast("Cuaca kini untuk "+town+".");}
                else toast("Tak jumpa "+town+". Semak internet dan cuba lagi.");});
        }).setNegativeButton("Batal",null).show();
    }
    private boolean freshInstall(){
        try{android.content.pm.PackageInfo p=getPackageManager().getPackageInfo(getPackageName(),0);return p.firstInstallTime==p.lastUpdateTime;}catch(Exception e){return false;}
    }
    /** The first-run wizard (also from Tetapan → Tentang → Persediaan semula). */
    private void showSetup(){
        if(isFinishing()||isDestroyed()||(setup!=null&&setup.showing()))return;
        setup=new SetupWizard(this,unit,new SetupWizard.Host(){
            @Override public String zone(){return Prayers.snapshot(MainActivity.this).zone();}
            @Override public void zone(String code){applyZone(code,null);}
            @Override public String teamId(){return preferences.teamId();}
            @Override public void team(String id,String name){if(football!=null)football.setTeam(id,name);else preferences.team(id,name);}
            @Override public String wallpaper(){return preferences.wallpaperMode();}
            @Override public void wallpaper(String key){preferences.wallpaperMode(key);Wallpapers.version++;loadWallpaper();}
            @Override public void finished(){preferences.setupDone(true);if(macDock!=null&&macDock.first()!=null)macDock.first().requestFocus();}
        });
        setup.open();
    }
    /** Radio Malaysia: the station panel, then the Apple TV-style Now Playing. */
    private void showRadio(){if(radioPanel==null)radioPanel=new RadioPanel(this,unit,this::showRadioNow);if(!radioPanel.showing())radioPanel.open();}
    private void showRadioNow(){android.util.Log.i("ShelbyRadio","now "+RadioService.current());if(RadioService.current()==null){showRadio();return;}if(radioNow==null)radioNow=new RadioNowPlaying(this,unit);radioNow.open();}
    /** All of today's times, the Hijri date, and a way to change the zone. */
    private void showPrayerTimes(){
        Prayers.Snapshot snap=Prayers.snapshot(this);
        if(snap.times()==null||snap.times().isEmpty()){showZoneDialog();return;}
        List<String> rows=new ArrayList<>();
        for(Prayers.Time t:snap.times())rows.add(t.label()+"   "+(preferences.clock24()?Instant.ofEpochMilli(t.epochMillis()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT)):t.display())+(t.epochMillis()==snap.nextEpochMillis()?"   ← seterusnya":""));
        rows.add("Tukar zon…");String[] items=rows.toArray(new String[0]);
        String hijri=snap.hijriLabel()==null||snap.hijriLabel().isEmpty()?"":"  ·  "+snap.hijriLabel();
        new Sheet.Builder(this).setTitle("Waktu solat  ·  "+snap.zone()+hijri).setItems(items,(d,which)->{if(which==items.length-1)showZoneDialog();}).setNegativeButton("Tutup",null).show();
    }
    private void updateToday(String zone,Prayers.RamadanInfo ramadan,long now){
        if(today==null)return;
        Weather.Now w=zone.isEmpty()?null:Weather.cached(this,zone);
        WeatherInfo.Place place=WeatherInfo.place(this,zone);
        setTextChanged(weatherLabel,"CUACA"+(place==null?"":"  ·  "+place.name().toUpperCase(MALAY)));
        if(w!=null&&w.fresh(now)){
            setTextChanged(weatherTemp,w.temp()+"°");setTextChanged(weatherCond,WeatherInfo.describe(w.code()));weatherSummary=w.temp()+"° "+WeatherInfo.describe(w.code());
            setTextChanged(weatherSub,"Maks "+w.max()+"°"+(w.min()>-100?"\nMin "+w.min()+"°":(w.rain()>=0?"  ·  Hujan "+w.rain()+"%":"")));weatherIcon.set(WeatherInfo.icon(w.code()),w.day());
            if(android.os.SystemClock.elapsedRealtime()>fxPreviewUntil)weatherFx.set(preferences.weatherFx()&&!preferences.reducedMotion()?WeatherFx.mode(w.code(),w.day()):WeatherFx.Mode.NONE);
            setTextChanged(barTemp,w.temp()+"°");barWeather.set(WeatherInfo.icon(w.code()),w.day());barWeather.setVisibility(View.VISIBLE);
        }else{setTextChanged(weatherTemp,"—");setTextChanged(weatherCond,zone.isEmpty()?"Pilih zon dahulu":"Menunggu data");setTextChanged(weatherSub,zone.isEmpty()?"":"Open-Meteo");weatherIcon.set("cloud",true);setTextChanged(barTemp,"");barWeather.setVisibility(View.GONE);if(android.os.SystemClock.elapsedRealtime()>fxPreviewUntil)weatherFx.set(WeatherFx.Mode.NONE);}
        // Forecast: tomorrow onwards (day name, icon, high).
        List<int[]> days=zone.isEmpty()?new ArrayList<>():Weather.days(this,zone);
        if(desktopPanel!=null)desktopPanel.weather(place==null?"":place.name(),w,days,now);forecast.setVisibility(days.isEmpty()?View.GONE:View.VISIBLE);forecastRule.setVisibility(days.isEmpty()?View.GONE:View.VISIBLE);
        String[] names={"Isn","Sel","Rab","Kha","Jum","Sab","Ahd"};int dow=ZonedDateTime.now(PrayerTimes.ZONE).getDayOfWeek().getValue(); // 1=Isnin
        for(int i=0;i<forecast.getChildCount();i++){LinearLayout col=(LinearLayout)forecast.getChildAt(i);col.setVisibility(i<days.size()?View.VISIBLE:View.INVISIBLE);if(i>=days.size())continue;
            setTextChanged((TextView)col.getChildAt(0),names[(dow+i)%7]);((WeatherIcon)col.getChildAt(1)).set(WeatherInfo.icon(days.get(i)[0]),true);setTextChanged((TextView)col.getChildAt(2),days.get(i)[1]+"°");}
        // Ramadan block only when it matters (in Ramadan or within 30 days), and not while the Home is compact.
        boolean soon=ramadan.active()||(ramadan.daysUntil()>=0&&ramadan.daysUntil()<=30);if(soon!=ramadanSoon){ramadanSoon=soon;for(View v:ramadanViews)v.setVisibility(soon&&!homeCompact?View.VISIBLE:View.GONE);}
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

    // ---------- Teruskan menonton ----------
    private void refreshWatch(){
        if(watchNext==null||watchLoading)return;
        if(!preferences.watchNext()){renderWatch(new ArrayList<>());return;}
        watchLoading=true;
        List<AppsCatalog.App> known=new ArrayList<>(apps);
        work.execute(()->{
            List<WatchNext.Item> items=watchNext.load();
            // Plus what players reported through their media sessions (id -2), one per app not already listed.
            long nowMs=System.currentTimeMillis();
            for(MediaHistory.Entry e:MediaHistory.load(this)){
                boolean listed=false;for(WatchNext.Item i:items)if(i.pkg().equals(e.pkg()))listed=true;if(listed)continue;
                String name=e.pkg();for(AppsCatalog.App a:known)if(a.pkg().equals(e.pkg()))name=a.name();
                float progress=e.duration()>0?Math.min(1f,e.position()/(float)e.duration()):0;
                String left=e.duration()>0&&e.duration()>e.position()?"baki "+Math.max(1,(e.duration()-e.position())/60_000)+" min":"";
                items.add(new WatchNext.Item(-2,e.pkg(),e.title(),name+"  ·  "+RecentOrder.ago(e.at(),nowMs),"","",progress,left,e.at()));
            }
            if(items.isEmpty()&&preferences.recentFallback()){ // Optional: apps used lately when no app publishes Watch Next.
                long now=System.currentTimeMillis();
                for(RecentOrder.Entry e:RecentApps.load(this,known,8)){String name=e.pkg();for(AppsCatalog.App a:known)if(a.pkg().equals(e.pkg()))name=a.name();
                    items.add(new WatchNext.Item(-1,e.pkg(),name,RecentOrder.ago(e.at(),now),"","",0,"",e.at()));}
            }
            handler.post(()->{watchLoading=false;if(isFinishing()||isDestroyed())return;renderWatch(items);});});
    }
    private void renderWatch(List<WatchNext.Item> items){
        // "v:" so an empty list differs from the reset value "" (else turning the row off or removing the last card did nothing).
        StringBuilder sig=new StringBuilder("v:");for(WatchNext.Item i:items)sig.append(i.pkg()).append(i.id()).append(':').append(Math.round(i.progress()*100)).append(i.title()).append(i.subtitle()).append(';');
        if(sig.toString().equals(watchSignature))return;watchSignature=sig.toString();
        View focused=getCurrentFocus();Object focusTag=focused!=null&&watchCards.contains(focused)?focused.getTag():null;
        watchItems=items;watchRow.removeAllViews();watchCards.clear();watchImages.clear();
        for(WatchNext.Item item:items)watchCard(item);
        boolean show=!items.isEmpty(),recent=show&&items.get(0).id()==-1;
        watchTitle.setText(recent?"Baru dibuka":"Teruskan menonton");watchSubtitle.setText(recent?"aplikasi yang anda buka baru-baru ini":"dari YouTube, Netflix & aplikasi lain");
        ((Hint)hintView).set(recent?"Baru dibuka":"Teruskan menonton");
        if(!show&&homeExpanded)expandHome(false);
        watchSection.setVisibility(show&&homeExpanded?View.VISIBLE:View.GONE);hintView.setVisibility(show&&!homeExpanded?View.VISIBLE:View.GONE);
        if(focusTag!=null){for(View c:watchCards)if(focusTag.equals(c.getTag())){c.requestFocus();break;}}
        else if(focused!=null&&!focused.isAttachedToWindow()){if(show&&homeExpanded)watchCards.get(0).requestFocus();else focusDock(false);}
        linkRows();
    }
    /** Smaller hero and no Ramadan block while the Teruskan menonton row needs the room. */
    private void setHomeCompact(boolean compactHome){
        if(homeCompact==compactHome)return;homeCompact=compactHome;
        heroTitle.setAutoSizeTextTypeUniformWithConfiguration(u(28),u(compactHome?60:80),Math.max(1,u(2)),TypedValue.COMPLEX_UNIT_PX);
        LinearLayout.LayoutParams ttp=(LinearLayout.LayoutParams)heroTitle.getLayoutParams();ttp.height=u(compactHome?68:86);heroTitle.setLayoutParams(ttp);
        for(View v:ramadanViews)v.setVisibility(compactHome||!ramadanSoon?View.GONE:View.VISIBLE);
        // Room for the row: a little less space above the hero, slimmer prayer chips, no "Bola sepak" heading (the cards speak for themselves).
        LinearLayout.LayoutParams hp=(LinearLayout.LayoutParams)heroWrapRow.getLayoutParams();hp.topMargin=u(compactHome?12:22);heroWrapRow.setLayoutParams(hp);
        LinearLayout.LayoutParams cp=(LinearLayout.LayoutParams)chips.getLayoutParams();cp.topMargin=u(compactHome?10:18);chips.setLayoutParams(cp);
        // Fewer rows: with Teruskan menonton showing, the league pills step aside (the JDT widget stays on top).
        applyFootballRow();syncRamadanRow();
    }
    /** The league row is off unless the owner turns it on (Pusat Bola opens from the team card). */
    private void applyFootballRow(){
        if(footballTitle==null||footballScroll==null)return;int v=!homeCompact&&!desktop&&preferences.footballRow()?View.VISIBLE:View.GONE;
        footballTitle.setVisibility(v);footballScroll.setVisibility(v);linkRows();
    }
    private void watchCard(WatchNext.Item item){
        LinearLayout column=vertical();column.setClipChildren(false);
        Tile card=new Tile(this,u(14));card.setTag(item.pkg()+"#"+item.id());
        ImageView art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        android.graphics.drawable.GradientDrawable placeholder=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{0xFF26313A,0xFF141A1E});art.setBackground(placeholder);
        AppsCatalog.App owner=null;for(AppsCatalog.App a:apps)if(a.pkg().equals(item.pkg()))owner=a;
        boolean recent=item.id()==-1,media=item.id()==-2;
        android.graphics.Bitmap played=media?MediaHistory.image(this,item.pkg()):null;
        if(played!=null)art.setImageBitmap(played);
        else if(recent||media){ // App banner (TV apps ship a 16:9 one), else its icon on a tinted tile.
            if(owner!=null&&owner.banner()!=null)art.setImageBitmap(owner.banner());
            else{art.setScaleType(ImageView.ScaleType.CENTER_INSIDE);art.setPadding(u(30),u(18),u(30),u(18));art.setImageBitmap(Icons.app(item.pkg(),owner==null?null:owner.icon(),u(120)));}
        }else{android.graphics.Bitmap image=watchNext.image(item.image());if(image!=null)art.setImageBitmap(image);art.setTag(item.image());}
        card.addView(art,new FrameLayout.LayoutParams(-1,-1));watchImages.add(art);
        View shade=new View(this);shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0x99000000,0x00000000}));
        card.addView(shade,new FrameLayout.LayoutParams(-1,u(56),Gravity.BOTTOM));
        ImageView badge=new ImageView(this);if(recent||(media&&played==null))badge.setVisibility(View.GONE);badge.setImageBitmap(Icons.app(item.pkg(),owner==null?null:owner.icon(),u(52)));
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(u(26),u(26),Gravity.TOP|Gravity.START);bp.leftMargin=u(8);bp.topMargin=u(8);card.addView(badge,bp);
        if(!item.left().isEmpty()){TextView left=utext(item.left(),11,0xFFE8ECEA);left.setPadding(u(7),u(2),u(7),u(2));left.setBackground(rounded(u(8),0x73000000,0));
            FrameLayout.LayoutParams lpp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);lpp.rightMargin=u(8);lpp.bottomMargin=u(12);card.addView(left,lpp);}
        if(item.progress()>0){ProgressLine bar=new ProgressLine(this);bar.set(item.progress());card.addView(bar,new FrameLayout.LayoutParams(-1,u(4),Gravity.BOTTOM));}
        card.setContentDescription(item.title()+", "+item.subtitle()+(item.left().isEmpty()?"":", "+item.left()));
        AppsCatalog.App ownerApp=owner;
        card.setOnClickListener(v->{lastWatch=card;launchFrom(card,Icons.app(item.pkg(),ownerApp==null?null:ownerApp.icon(),u(84)),()->recent?AppsCatalog.launch(this,item.pkg()):media?MediaHistory.open(this,item.pkg()):watchNext.open(this,item));});
        card.setOnLongClickListener(v->{new Sheet.Builder(this).setTitle(item.title()).setItems(new String[]{recent?"Buang dari Baru dibuka":"Buang dari Teruskan menonton","Buka aplikasi"},(d,w)->{
            if(w==0){if(recent)RecentApps.hide(this,item.pkg());else if(media)MediaHistory.hide(this,item.pkg());else watchNext.hide(item);watchSignature="";refreshWatch();toast("Dibuang dari senarai.");}else if(!AppsCatalog.launch(this,item.pkg()))toast("Tidak dapat dibuka.");}).setNegativeButton("Tutup",null).show();return true;});
        card.setFocusAction(()->{lastWatch=card;revealDockCard(column);});
        card.setOnKeyListener((v,key,event)->{if(event.getAction()!=KeyEvent.ACTION_DOWN||key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;
            if(!pillsShown()){focusDock(false);return true;}View pill=lastPill!=null&&lastPill.isAttachedToWindow()?lastPill:football.first();if(pill==null)return false;pill.requestFocus();revealDockCard(pill);return true;});
        column.addView(card,lp(u(176),u(99)));
        TextView title=utext(item.title(),14,WHITE);title.setTypeface(face("sans-serif-medium"));title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp=lp(u(176),-2);tp.topMargin=u(8);column.addView(title,tp);
        TextView sub=utext(item.subtitle(),12,MUTED);sub.setMaxLines(1);sub.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams sp=lp(u(176),-2);sp.topMargin=u(3);column.addView(sub,sp);
        LinearLayout.LayoutParams cp=lp(u(176),-2);if(!watchCards.isEmpty())cp.leftMargin=u(16);watchRow.addView(column,cp);watchCards.add(card);
    }
    private void refreshWatchImages(){
        for(ImageView art:watchImages)if(art.getDrawable()==null&&art.getTag() instanceof String){android.graphics.Bitmap b=watchNext.image((String)art.getTag());if(b!=null)art.setImageBitmap(b);}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);watchSignature="";refreshWatch();refreshSettings();}

    // ---------- apps ----------
    private void loadApps(){
        if(loading)return;loading=true;
        work.execute(()->{List<AppsCatalog.App> loaded=AppsCatalog.load(this);handler.post(()->{if(isFinishing()||isDestroyed())return;loading=false;apps.clear();apps.addAll(loaded);drawDock();if(appGrid!=null){if(openFolder!=null)showFolder(openFolderKey,openFolder);else showFolders();}});});
    }
    private void drawDock(){
        if(macDock==null)return;
        View previous=getCurrentFocus();boolean inDock=previous!=null&&previous.getParent()==macDock;
        boolean restore=azanOverlay==null&&clockSaver==null&&appGrid==null&&settingsPanel==null&&(previous==null||inDock);
        Object tag=inDock?previous.getTag():lastDockFocus==null?null:lastDockFocus.getTag();
        dockApps=AppsCatalog.dock(apps,preferences.pins(),preferences.hasPins());
        List<MacDock.Item> items=new ArrayList<>();int size=u(84);
        for(int i=0;i<Math.min(dockLimit(),dockApps.size());i++){AppsCatalog.App app=dockApps.get(i);
            Bitmap art=Icons.app(app.pkg(),app.icon(),size);
            items.add(new MacDock.Item(app.pkg(),app.name(),art,app.banner(),()->launchFrom(getCurrentFocus(),app.banner()!=null?app.banner():art,()->AppsCatalog.launch(this,app.pkg())),()->appOptions(app)));}
        int separator=items.size();
        items.add(new MacDock.Item(apps.isEmpty()?"__loading":"__all",apps.isEmpty()&&loading?"Memuatkan aplikasi…":"Semua aplikasi ("+apps.size()+")",Icons.glyph("apps",size),null,this::showGrid,null));
        if(desktop)items.add(new MacDock.Item("__files","Fail & media",Icons.glyph("folder",size),null,()->showFilesStack(getCurrentFocus()),null));
        if(desktop)items.add(new MacDock.Item("__trash","Urus & buang aplikasi",Icons.glyph("storan",size),null,()->{try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException e){openTvPage(6);}},null));
        macDock.light(preferences.dockLight());macDock.set(items,separator,tag);
        for(View icon:macDock.icons())icon.setOnFocusChangeListener(chain(icon.getOnFocusChangeListener(),(v,f)->{if(f){lastDockFocus=v;showShelf(v.getTag());}else handler.post(()->{if(macDock==null||!macDock.hasFocus())hideShelf();});}));
        lastDockFocus=macDock.focusedOrFirst();
        if(restore&&lastDockFocus!=null)lastDockFocus.requestFocus();
        linkRows();
    }
    /** Focus the dock: the last focused icon, or (fresh) the first app. */
    private void focusDock(boolean fresh){
        if(macDock==null)return;if(fresh){hideShelf();expandHome(false);}View v=!fresh&&lastDockFocus!=null&&lastDockFocus.isAttachedToWindow()?lastDockFocus:macDock.first();
        if(v!=null)v.requestFocus();
    }
    private boolean pillsShown(){return footballScroll!=null&&footballScroll.getVisibility()==View.VISIBLE;}
    /** What UP from the dock reaches: league pills, else Teruskan menonton, else the prayer widget. */
    private View aboveDock(){
        if(pillsShown()){View pill=lastPill!=null&&lastPill.getVisibility()==View.VISIBLE&&lastPill.isAttachedToWindow()?lastPill:football.first();if(pill!=null)return pill;}
        if(!watchCards.isEmpty()&&watchSection.getVisibility()==View.VISIBLE)return lastWatch!=null&&lastWatch.isAttachedToWindow()?lastWatch:watchCards.get(0);
        return chips;
    }
    /** Explicit order: menu bar; widgets (prayer chips, JDT); Teruskan menonton; league pills; dock. */
    private void linkRows(){
        if(chips==null||football==null)return;
        View team=football.teamWidget(),firstPill=football.first();
        View[] headers={searchButton,allAppsButton,inputsButton,remoteButton,radioButton,settingsButton,controlButton};
        for(int i=0;i<headers.length;i++){View h=headers[i];h.setNextFocusDownId(i>=5?team.getId():chips.getId());h.setNextFocusUpId(h.getId());h.setNextFocusLeftId(headers[Math.max(0,i-1)].getId());h.setNextFocusRightId(headers[Math.min(headers.length-1,i+1)].getId());}
        View firstWatch=null; // the watch row sits under the apps now; DOWN from the cards goes to the apps
        View watchTarget=firstWatch==null?null:lastWatch!=null&&lastWatch.isAttachedToWindow()?lastWatch:firstWatch;
        int below=firstWatch!=null?firstWatch.getId():firstPill!=null&&pillsShown()?firstPill.getId():View.NO_ID;
        chips.setNextFocusUpId(allAppsButton.getId());chips.setNextFocusLeftId(chips.getId());chips.setNextFocusRightId(team.getId());chips.setNextFocusDownId(below);
        team.setNextFocusUpId(settingsButton.getId());team.setNextFocusLeftId(chips.getId());team.setNextFocusRightId(team.getId());team.setNextFocusDownId(below);
        if(team.getTag()==null){team.setTag("__team");team.setOnKeyListener((v,key,event)->{if(event.getAction()==KeyEvent.ACTION_DOWN&&key==KeyEvent.KEYCODE_DPAD_DOWN&&team.getNextFocusDownId()==View.NO_ID){focusDock(false);return true;}return false;});}
        View dockTarget=macDock==null?null:macDock.focusedOrFirst();for(View card:watchCards){card.setNextFocusUpId(dockTarget==null?chips.getId():dockTarget.getId());card.setNextFocusDownId(card.getId());}
        for(int i=0;i<footballRow.getChildCount();i++){
            View pill=footballRow.getChildAt(i);pill.setNextFocusUpId(watchTarget!=null?watchTarget.getId():chips.getId());
            if(!(pill.getTag() instanceof String)){pill.setTag("__pill");
                pill.setOnKeyListener((v,key,event)->{if(event.getAction()!=KeyEvent.ACTION_DOWN||key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;focusDock(false);return true;});
                pill.setOnFocusChangeListener(chain(pill.getOnFocusChangeListener(),(v,f)->{if(f){lastPill=v;revealDockCard(v);}}));}
        }
        if(footballSub!=null)setTextChanged(footballSub,football.summary());
    }
    private static View.OnFocusChangeListener chain(View.OnFocusChangeListener a,View.OnFocusChangeListener b){return (v,f)->{if(a!=null)a.onFocusChange(v,f);b.onFocusChange(v,f);};}
    private View appTile(AppsCatalog.App app,boolean grid){
        Tile card=new Tile(this,grid?dp(18):u(12));card.bare=grid;card.setTag(app.pkg());card.setContentDescription(app.name());
        {
            LinearLayout content=vertical();content.setGravity(Gravity.CENTER);
            int size=grid?dp(compact?56:68):u(40);ImageView icon=new ImageView(this);icon.setImageBitmap(Icons.app(app.pkg(),app.icon(),size));icon.setScaleType(ImageView.ScaleType.FIT_CENTER);content.addView(icon,new LinearLayout.LayoutParams(size,size));
            TextView name=grid?text(app.name(),12,WHITE):utext(app.name(),12,WHITE);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);name.setPadding(u(8),0,u(8),0);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=grid?dp(10):u(6);content.addView(name,np);
            card.addView(content,new FrameLayout.LayoutParams(-1,-1));
        }
        card.setOnClickListener(v->{lastDockFocus=card;launchFrom(card,Icons.app(app.pkg(),app.icon(),u(84)),()->AppsCatalog.launch(this,app.pkg()));});
        card.setOnLongClickListener(v->{appOptions(app);return true;});return card;
    }
    /** Semua aplikasi, like macOS 27: the wallpaper frosted behind one row of folders; a folder opens as a glass panel. */
    private String openFolder,openFolderKey,lastFolder;private FrameLayout gridBody;private TextView gridTitle,gridCount;private View gridClose;
    private final Map<String,Integer> appCategories=new HashMap<>();
    private String folderOf(AppsCatalog.App a){
        Integer cat=appCategories.get(a.pkg());
        if(cat==null){try{cat=getPackageManager().getApplicationInfo(a.pkg(),0).category;}catch(Exception e){cat=-1;}appCategories.put(a.pkg(),cat);}
        return AppFolders.of(a.pkg(),a.name(),cat,preferences.folder(a.pkg()));
    }
    private List<AppsCatalog.App> appsIn(String folder){List<AppsCatalog.App> out=new ArrayList<>();for(AppsCatalog.App a:apps)if(folder==null||folderOf(a).equals(folder))out.add(a);return out;}
    private void showGrid(){
        if(appGrid!=null||azanOverlay!=null)return;gridReturn=getCurrentFocus();openFolder=null;openFolderKey=null;
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout panel=vertical();panel.setPadding(home.getPaddingLeft(),home.getPaddingTop()+dp(8),home.getPaddingRight(),home.getPaddingBottom());panel.setBackground(new Glass(panel,0,0).bar().tint(0xA60B0F12));panel.setClipChildren(false);
        LinearLayout heading=horizontal();gridTitle=text("Aplikasi",compact?24:28,WHITE);gridTitle.setTypeface(face("sans-serif-light"));heading.addView(gridTitle,new LinearLayout.LayoutParams(0,-2,1));
        gridCount=text("",12,MUTED);LinearLayout.LayoutParams countParams=new LinearLayout.LayoutParams(-2,-2);countParams.rightMargin=dp(12);heading.addView(gridCount,countParams);
        gridClose=roundButton("back","Kembali ke Home",()->{if(openFolder!=null)showFolders();else closeGrid();});heading.addView(gridClose);panel.addView(heading,new LinearLayout.LayoutParams(-1,dp(48)));spacer(panel,compact?8:14);
        gridBody=new FrameLayout(this);gridBody.setClipChildren(false);gridBody.setClipToPadding(false);panel.addView(gridBody,new LinearLayout.LayoutParams(-1,0,1));
        appGrid=panel;root.addView(panel,new FrameLayout.LayoutParams(-1,-1));showFolders();
        if(!preferences.reducedMotion()){
            Motion.run(panel,0,280,new android.view.animation.DecelerateInterpolator(1.6f),t->{panel.setAlpha(t);panel.setScaleX(Motion.lerp(1.08f,1f,t));panel.setScaleY(Motion.lerp(1.08f,1f,t));
                if(appGrid==panel){home.setAlpha(1-t);home.setScaleX(Motion.lerp(1f,.94f,t));home.setScaleY(Motion.lerp(1f,.94f,t));}},null);
        }else home.setAlpha(0f);
    }
    /** The folder row: only folders that hold apps, then Semua (every app). */
    private void showFolders(){
        if(gridBody==null)return;openFolder=null;openFolderKey=null;gridBody.removeAllViews();
        gridTitle.setText("Aplikasi");gridCount.setText(apps.size()+" aplikasi  ·  tahan OK pada app untuk pilihan");
        LinearLayout column=vertical();column.setGravity(Gravity.CENTER_HORIZONTAL);column.setClipChildren(false);
        Tile search=new Tile(this,dp(24));search.menu=true;search.setContentDescription("Cari aplikasi");search.setBackground(new Glass(search,dp(24),Math.max(1,dp(1))).round());
        TextView st=text("⌕    Cari aplikasi",15,0xCCFFFFFF);st.setGravity(Gravity.CENTER_VERTICAL);st.setPadding(dp(24),0,dp(24),0);search.addView(st,new FrameLayout.LayoutParams(-1,-1));
        search.setOnClickListener(v->showSpotlight());column.addView(search,new LinearLayout.LayoutParams(dp(360),dp(48)));
        spacer(column,compact?30:56);
        LinearLayout row=horizontal();row.setGravity(Gravity.CENTER);row.setClipChildren(false);row.setClipToPadding(false);
        List<View> tiles=new ArrayList<>();
        // Fit the whole row on screen: six folders on a 1280×720 TV must not run off either edge.
        int count=1;for(String f:AppFolders.ORDER)if(!appsIn(f).isEmpty())count++;
        int gap=dp(compact?12:20),avail=Math.max(dp(400),(root.getWidth()>0?root.getWidth():getResources().getDisplayMetrics().widthPixels)-home.getPaddingLeft()-home.getPaddingRight()-dp(32));
        int tileW=Math.min(dp(156),(avail-gap*(count-1))/count);folderBox=tileW-dp(20);
        for(String f:AppFolders.ORDER){List<AppsCatalog.App> in=appsIn(f);if(!in.isEmpty())tiles.add(folderTile(f,f,in));}
        tiles.add(folderTile("Semua",null,apps));
        for(int i=0;i<tiles.size();i++){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(tileW,folderBox+dp(80));if(i>0)p.leftMargin=gap;row.addView(tiles.get(i),p);}
        column.addView(row,new LinearLayout.LayoutParams(-2,-2));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);cp.topMargin=dp(compact?4:18);gridBody.addView(column,cp);
        for(int i=0;i<tiles.size();i++){View t=tiles.get(i);t.setNextFocusLeftId(tiles.get(Math.max(0,i-1)).getId());t.setNextFocusRightId(tiles.get(Math.min(tiles.size()-1,i+1)).getId());t.setNextFocusUpId(search.getId());t.setNextFocusDownId(t.getId());}
        search.setNextFocusDownId(tiles.get(0).getId());search.setNextFocusUpId(gridClose.getId());gridClose.setNextFocusDownId(search.getId());
        View focus=tiles.get(0);if(lastFolder!=null)for(View t:tiles)if(("folder:"+lastFolder).equals(t.getTag()))focus=t;
        focus.requestFocus();
    }
    private int folderBox;
    private View folderTile(String title,String key,List<AppsCatalog.App> in){
        Tile card=new Tile(this,folderBox*.26f);card.bare=true;card.setTag("folder:"+title);card.setContentDescription(title+", "+in.size()+" aplikasi");
        LinearLayout content=vertical();content.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout box=new FrameLayout(this);box.setBackground(new Glass(box,folderBox*.24f,Math.max(1,dp(1))).tint(0x590E1216)); // smoky dark glass, not milky: bright wallpapers turned it lavender
        GridLayout mini=new GridLayout(this);mini.setColumnCount(3);int s=Math.min(dp(compact?28:32),(folderBox-dp(16))/3-dp(8));
        for(int i=0;i<Math.min(9,in.size());i++){ImageView iv=new ImageView(this);iv.setImageBitmap(Icons.app(in.get(i).pkg(),in.get(i).icon(),s));GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=s;p.height=s;p.setMargins(dp(4),dp(4),dp(4),dp(4));mini.addView(iv,p);}
        box.addView(mini,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        content.addView(box,new LinearLayout.LayoutParams(folderBox,folderBox));
        TextView name=text(title,15,WHITE);name.setTypeface(face("sans-serif-medium"));name.setGravity(Gravity.CENTER);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-2,-2);np.topMargin=dp(14);content.addView(name,np);
        TextView count=text(in.size()+" app",12,MUTED);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.topMargin=dp(3);content.addView(count,cp);
        card.addView(content,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_HORIZONTAL|Gravity.TOP));
        card.setOnClickListener(v->{lastFolder=title;showFolder(key,title);});
        return card;
    }
    /** One folder (or every app) as a glass panel of large icons under the folder's name. */
    private void showFolder(String key,String title){
        if(gridBody==null)return;openFolder=title;openFolderKey=key;gridBody.removeAllViews();
        List<AppsCatalog.App> in=appsIn(key);gridTitle.setText(title);gridCount.setText(in.size()+" aplikasi  ·  BACK kembali ke folder");
        FrameLayout glass=new FrameLayout(this);glass.setBackground(new Glass(glass,dp(36),Math.max(1,dp(1))).tint(0x4D0E1216));glass.setPadding(dp(14),dp(14),dp(14),dp(14));glass.setClipChildren(false);
        ScrollView scroll=new ScrollView(this);scroll.setClipChildren(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);scroll.setVerticalFadingEdgeEnabled(true);scroll.setFadingEdgeLength(dp(24));glass.addView(scroll,new FrameLayout.LayoutParams(-1,-2));
        final int columns=6;GridLayout grid=new GridLayout(this);grid.setColumnCount(columns);grid.setClipChildren(false);grid.setClipToPadding(false);grid.setPadding(dp(4),dp(10),dp(4),dp(10));scroll.addView(grid,new ScrollView.LayoutParams(-1,-2));
        List<View> tiles=new ArrayList<>();int width=(root.getWidth()-home.getPaddingLeft()-home.getPaddingRight()-dp(8)-dp(36))/columns;
        for(AppsCatalog.App app:in){View tile=appTile(app,true);GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=width-dp(14);p.height=dp(compact?104:122);p.setMargins(dp(7),dp(7),dp(7),dp(7));grid.addView(tile,p);tiles.add(tile);}
        for(int i=0;i<tiles.size();i++){View tile=tiles.get(i);int col=i%columns;tile.setNextFocusLeftId(tiles.get(col==0?i:i-1).getId());tile.setNextFocusRightId(tiles.get(col==columns-1||i+1>=tiles.size()?i:i+1).getId());tile.setNextFocusUpId(i>=columns?tiles.get(i-columns).getId():gridClose.getId());int nextRow=(i/columns+1)*columns;tile.setNextFocusDownId(tiles.get(nextRow>=tiles.size()?i:Math.min(i+columns,tiles.size()-1)).getId());}
        if(tiles.isEmpty()){TextView empty=text("Belum ada aplikasi TV yang boleh dibuka. Pasang aplikasi melalui Play Store pada TV anda.",16,MUTED);grid.addView(empty);}
        FrameLayout.LayoutParams gp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);gp.topMargin=dp(compact?4:16);gridBody.addView(glass,gp);
        gridClose.setNextFocusDownId(tiles.isEmpty()?gridClose.getId():tiles.get(0).getId());
        if(!tiles.isEmpty())tiles.get(0).requestFocus();else gridClose.requestFocus();
        if(!preferences.reducedMotion())Motion.run(glass,0,220,new android.view.animation.DecelerateInterpolator(1.6f),t->{glass.setAlpha(t);glass.setScaleX(Motion.lerp(.94f,1f,t));glass.setScaleY(Motion.lerp(.94f,1f,t));},null);
    }
    private void closeGrid(){
        if(appGrid==null)return;View panel=appGrid;appGrid=null;
        panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);if(panel instanceof ViewGroup)((ViewGroup)panel).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if(!preferences.reducedMotion()&&panel.isAttachedToWindow()){
            Motion.run(panel,0,240,new android.view.animation.DecelerateInterpolator(1.6f),t->{panel.setAlpha(1-t);panel.setScaleX(Motion.lerp(1f,1.08f,t));panel.setScaleY(Motion.lerp(1f,1.08f,t));
                if(appGrid==null){home.setAlpha(t);home.setScaleX(Motion.lerp(.94f,1f,t));home.setScaleY(Motion.lerp(.94f,1f,t));}},()->{root.removeView(panel);if(appGrid==null){home.setAlpha(1f);home.setScaleX(1f);home.setScaleY(1f);}});
        }else{root.removeView(panel);home.animate().cancel();home.setAlpha(1f);home.setScaleX(1f);home.setScaleY(1f);}
        View back=gridReturn!=null&&gridReturn.isAttachedToWindow()?gridReturn:lastDockFocus;if(back!=null&&back.isAttachedToWindow())back.requestFocus();else focusDock(false);
    }
    private void chooseFolder(AppsCatalog.App app){
        String now=folderOf(app),own=preferences.folder(app.pkg());String[] names=new String[AppFolders.ORDER.length+1];
        for(int i=0;i<AppFolders.ORDER.length;i++)names[i]=AppFolders.ORDER[i]+(AppFolders.ORDER[i].equals(now)?"  ✓":"");names[names.length-1]="Automatik"+(own.isEmpty()?"  ✓":"");
        new Sheet.Builder(this).setTitle(app.name()+" · folder").setItems(names,(d,w)->{
            preferences.folder(app.pkg(),w<AppFolders.ORDER.length?AppFolders.ORDER[w]:"");
            if(appGrid!=null){if(openFolder!=null)showFolder(openFolderKey,openFolder);else showFolders();}
        }).setNegativeButton("Batal",null).show();
    }
    private void appOptions(AppsCatalog.App app){
        List<String> pins=new ArrayList<>(preferences.pins());boolean pinned=pins.contains(app.pkg());
        List<String> options=new ArrayList<>();options.add(pinned?"Buang dari dok":"Pin ke dok");if(pinned){options.add("Alih ke kiri");options.add("Alih ke kanan");}options.add("Pindah ke folder…");options.add("Maklumat aplikasi");
        new Sheet.Builder(this).setTitle(app.name()).setItems(options.toArray(new String[0]),(dialog,which)->{
            String choice=options.get(which);
            if(choice.equals("Pindah ke folder…")){chooseFolder(app);return;}
            if(choice.equals("Maklumat aplikasi")){safeIntent(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+app.pkg())),"Maklumat aplikasi tidak tersedia");return;}
            if(choice.equals("Pin ke dok")){if(!preferences.hasPins())for(int i=0;i<Math.min(dockLimit(),dockApps.size());i++)if(!pins.contains(dockApps.get(i).pkg()))pins.add(dockApps.get(i).pkg());if(!pins.contains(app.pkg()))pins.add(0,app.pkg());}
            else if(choice.equals("Buang dari dok"))pins.remove(app.pkg());
            else{int at=pins.indexOf(app.pkg());int to=choice.equals("Alih ke kiri")?Math.max(0,at-1):Math.min(pins.size()-1,at+1);java.util.Collections.swap(pins,at,to);}
            preferences.pins(pins);drawDock();
        }).setNegativeButton("Tutup",null).show();
    }

    // ---------- clock screen (protects the panel when Home is left idle) ----------
    @Override public void onUserInteraction(){super.onUserInteraction();lastInput=android.os.SystemClock.elapsedRealtime();}
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        Parallax.key(event);UiSound.key(getWindow(),event);
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getKeyCode()==KeyEvent.KEYCODE_DPAD_LEFT&&miniPlayer!=null&&miniPlayer.getVisibility()==View.VISIBLE&&macDock!=null&&getCurrentFocus()==macDock.first()){miniPlayer.requestFocus();return true;}
        if(event.getAction()==KeyEvent.ACTION_DOWN&&(event.getKeyCode()==KeyEvent.KEYCODE_DPAD_LEFT||event.getKeyCode()==KeyEvent.KEYCODE_DPAD_RIGHT)){View f=getCurrentFocus();if(f!=null&&f.getParent()==macDock)lastDockMove=android.os.SystemClock.uptimeMillis();}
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
            if(minutes>0&&resumed&&hasWindowFocus()&&appGrid==null&&settingsPanel==null&&azanOverlay==null&&now-lastInput>=minutes*60_000L)showClockSaver();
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
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(Color.BLACK);
        LinearLayout box=vertical();box.setGravity(Gravity.CENTER_HORIZONTAL);
        saverClock=text("",compact?84:104,WHITE);saverClock.setTypeface(face("sans-serif-thin"));saverClock.setAlpha(.82f);saverClock.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(saverClock,new LinearLayout.LayoutParams(-2,-2));
        spacer(box,10);saverDate=text("",compact?14:16,MUTED);saverDate.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(saverDate,new LinearLayout.LayoutParams(-2,-2));
        spacer(box,6);saverPrayer=Accent.tint(text("",compact?14:16,Accent.color));saverPrayer.setAlpha(.8f);saverPrayer.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(saverPrayer,new LinearLayout.LayoutParams(-2,-2));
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
        focusDock(false);
    }

    // ---------- azan on Home ----------
    private void syncAzanOverlay(){
        AzanService.Playing playing=AzanService.current();
        // The azan screen is its own activity (it also shows over other apps); open it if it is not up yet.
        if(playing!=null&&resumed&&!AzanActivity.showing&&!azanScreenOpened){azanScreenOpened=true;try{startActivity(new android.content.Intent(this,AzanActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION));}catch(RuntimeException ignored){}}
        if(playing==null)azanScreenOpened=false;
        if(azanOverlay!=null&&playing==null&&!overlayDemo)hideAzanOverlay();
    }
    private void showAzanOverlay(AzanService.Playing playing){
        if(clockSaver!=null)hideClockSaver();
        if(appGrid!=null)closeGrid();
        if(settingsPanel!=null)closeSettings();
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        boolean test="test".equals(playing.key());
        if(!test&&playing.key()!=null&&playing.key().startsWith("maghrib")&&Prayers.ramadan(this,System.currentTimeMillis()).active()){showBerbuka(playing);return;}
        LinearLayout box=vertical();box.setGravity(Gravity.CENTER);box.setBackgroundColor(0xEB0B0F12);box.setFocusable(true);box.setFocusableInTouchMode(true);
        TextView eyebrow=label(test?"UJIAN AZAN":"MASUK WAKTU");eyebrow.setTextColor(Accent.color);eyebrow.setTextSize(12);eyebrow.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(eyebrow);spacer(box,18);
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
    /** Maghrib in Ramadan (Mockup U): "Selamat berbuka puasa" with the doa, while the azan plays. */
    private boolean overlayDemo;
    private void showBerbuka(AzanService.Playing playing){
        boolean demo=playing.key().endsWith("-demo");overlayDemo=demo;
        LinearLayout box=vertical();box.setGravity(Gravity.CENTER);box.setFocusable(true);box.setFocusableInTouchMode(true);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        bg.setColors(new int[]{0xF26B3410,0xF2281405,0xF7050301});bg.setGradientCenter(.5f,.36f);bg.setGradientRadius(Math.max(1,root.getWidth())*.62f);box.setBackground(bg);
        Crescent moon=new Crescent(this);box.addView(moon,lp(u(120),u(120)));spacer(box,22);
        String when=Instant.ofEpochMilli(playing.at()).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm a",Locale.ENGLISH));
        TextView eyebrow=utext(("MAGHRIB  ·  "+when+(playing.zone().isEmpty()?"":"  ·  "+playing.zone())).toUpperCase(MALAY),15,GOLD);eyebrow.setLetterSpacing(.2f);eyebrow.setTypeface(face("sans-serif-medium"));eyebrow.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(eyebrow);spacer(box,10);
        TextView title=utext("Selamat berbuka puasa",72,WHITE);title.setTypeface(face("sans-serif-medium"));title.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(title);spacer(box,26);
        TextView doa=utext(DOA_BERBUKA,36,0xFFFFF8E1);doa.setGravity(Gravity.CENTER_HORIZONTAL);doa.setTextDirection(View.TEXT_DIRECTION_RTL);box.addView(doa);spacer(box,12);
        TextView meaning=utext(DOA_BERBUKA_MS,19,0xC8FFFFFF);meaning.setGravity(Gravity.CENTER_HORIZONTAL);LinearLayout.LayoutParams mlp=lp(u(1100),-2);box.addView(meaning,mlp);spacer(box,40);
        TextView hint=utext("OK atau BACK untuk tutup"+(demo?"":" dan hentikan azan"),15,0x99FFFFFF);hint.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(hint);
        box.setContentDescription("Selamat berbuka puasa. "+DOA_BERBUKA_MS+" Tekan OK atau BACK untuk tutup.");
        Runnable close=()->{if(demo)hideAzanOverlay();else AzanService.stop(this);};
        box.setOnKeyListener((v,key,event)->{
            if(key==KeyEvent.KEYCODE_VOLUME_UP||key==KeyEvent.KEYCODE_VOLUME_DOWN||key==KeyEvent.KEYCODE_VOLUME_MUTE)return false;
            if(event.getAction()==KeyEvent.ACTION_UP&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_BACK))close.run();
            return true;
        });
        box.setOnClickListener(v->close.run());
        azanOverlay=box;root.addView(box,new FrameLayout.LayoutParams(-1,-1));
        if(!preferences.reducedMotion()){box.setAlpha(0);box.animate().alpha(1).setDuration(400).start();}
        box.requestFocus();
    }
    static final String DOA_BERBUKA="اللَّهُمَّ لَكَ صُمْتُ وَبِكَ آمَنْتُ وَعَلَى رِزْقِكَ أَفْطَرْتُ";
    static final String DOA_BERBUKA_MS="\"Ya Allah, kerana-Mu aku berpuasa, dengan-Mu aku beriman, dan dengan rezeki-Mu aku berbuka.\"";
    static final String NIAT_PUASA="نَوَيْتُ صَوْمَ غَدٍ عَنْ أَدَاءِ فَرْضِ شَهْرِ رَمَضَانَ هَذِهِ السَّنَةِ لِلّٰهِ تَعَالَى";
    static final String NIAT_PUASA_MS="\"Sahaja aku berpuasa esok hari bagi menunaikan fardu Ramadan tahun ini kerana Allah Taala.\"";

    // ---------- Ramadan mode (Mockup T) ----------
    /** IMSAK · SUBUH · BERBUKA · ISYAK & TARAWIH, under the cards, only in Ramadan. */
    private LinearLayout buildRamadanRow(){
        LinearLayout row=horizontal();row.setGravity(Gravity.CENTER_VERTICAL);row.setClipChildren(false);
        String[] keys={"IMSAK","SUBUH","BERBUKA","ISYAK & TARAWIH"};
        for(int i=0;i<keys.length;i++){
            LinearLayout pill=horizontal();pill.setGravity(Gravity.CENTER_VERTICAL);pill.setPadding(u(22),0,u(22),0);pill.setBackground(new Glass(pill,u(25),Math.max(1,u(1))).round());
            TextView k=utext(keys[i],12,0xB3E6EBEE);k.setLetterSpacing(.14f);k.setTypeface(face("sans-serif-medium"));pill.addView(k);
            TextView t=utext("—",19,i==2?GOLD:WHITE);t.setTypeface(face("sans-serif-medium"));LinearLayout.LayoutParams tl=lp(-2,-2);tl.leftMargin=u(12);pill.addView(t,tl);ramadanTimes[i]=t;
            LinearLayout.LayoutParams pl=lp(-2,-1);if(i>0)pl.leftMargin=u(14);row.addView(pill,pl);
        }
        return row;
    }
    private void syncRamadanRow(){if(ramadanRow==null)return;int v=ramadanOn&&!homeExpanded&&!homeCompact?View.VISIBLE:View.GONE;if(ramadanRow.getVisibility()!=v)ramadanRow.setVisibility(v);}
    private void applyRamadan(Prayers.RamadanInfo ramadan,long now){
        boolean on=ramadan.active();
        if(on!=ramadanOn){ramadanOn=on;heroArt.ramadan=on;heroArt.invalidate();ramadanProgress.setVisibility(on?View.VISIBLE:View.GONE);syncRamadanRow();
            heroEyebrow.setTextColor(on?GOLD:0xD9E6EBEE);if(!on)heroLeft.setTextColor(Accent.color);chips.requestLayout();chips.invalidate();}
        if(!on)return;
        heroLeft.setTextColor(GOLD);
        Prayers.RamadanDay d=Prayers.ramadanDay(this,now);String fmt=preferences.clock24()?"HH:mm":"h:mm a";
        long[] at={d.imsak(),d.subuh(),ramadan.berbuka()>0?ramadan.berbuka():d.berbuka(),d.isyak()};
        for(int i=0;i<4;i++)setTextChanged(ramadanTimes[i],at[i]>0?Instant.ofEpochMilli(at[i]).atZone(PrayerTimes.ZONE).format(DateTimeFormatter.ofPattern(fmt,Locale.ENGLISH)):"—");
        ramadanProgress.set(ramadan.day(),at[0]>0?"Imsak "+ramadanTimes[0].getText():"",at[2]>0?"Maghrib "+ramadanTimes[2].getText():"");
    }
    /** Chips in Ramadan: today's times, the doa berbuka and the niat. */
    private void showRamadanSheet(){
        Prayers.RamadanInfo r=Prayers.ramadan(this,System.currentTimeMillis());
        LinearLayout box=vertical();
        TextView times=text("Imsak "+ramadanTimes[0].getText()+"   ·   Subuh "+ramadanTimes[1].getText()+"   ·   Berbuka "+ramadanTimes[2].getText()+"   ·   Isyak "+ramadanTimes[3].getText(),17,MUTED);box.addView(times);spacer(box,22);
        String[][] texts={{"DOA BERBUKA PUASA",DOA_BERBUKA,DOA_BERBUKA_MS},{"NIAT PUASA RAMADAN",NIAT_PUASA,NIAT_PUASA_MS}};
        for(String[] t:texts){TextView k=text(t[0],12,GOLD);k.setLetterSpacing(.16f);box.addView(k);spacer(box,8);
            TextView ar=text(t[1],28,WHITE);ar.setTextDirection(View.TEXT_DIRECTION_RTL);ar.setGravity(Gravity.END);box.addView(ar,lp(-1,-2));spacer(box,6);
            TextView ms=text(t[2],16,0xC8FFFFFF);box.addView(ms);spacer(box,20);}
        new Sheet.Builder(this).setTitle("Ramadan "+r.year()+"  ·  Hari ke-"+r.day()).setView(box).setNeutralButton("Semua waktu solat",(d,w)->showPrayerTimes()).setPositiveButton("Tutup",null).show();
    }
    /** Day N of 30 with Imsak on the left and Maghrib on the right (gold, like the Ramadan accent). */
    private final class RamadanBar extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private int day;private String left="",right="";
        RamadanBar(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void set(int day,String left,String right){if(day==this.day&&left.equals(this.left)&&right.equals(this.right))return;this.day=day;this.left=left;this.right=right;invalidate();}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),bh=u(7);p.setStyle(Paint.Style.FILL);p.setShader(null);
            p.setColor(0x24FFFFFF);c.drawRoundRect(0,0,w,bh,bh/2,bh/2,p);
            float f=Math.max(.02f,Math.min(1f,day/30f));p.setShader(new android.graphics.LinearGradient(0,0,w*f,0,0xFFFBBF24,0xFFF59E0B,android.graphics.Shader.TileMode.CLAMP));c.drawRoundRect(0,0,w*f,bh,bh/2,bh/2,p);p.setShader(null);
            p.setColor(0xA6FFFFFF);p.setTextSize(u(14));p.setTypeface(face("sans-serif"));float y=bh+u(24);
            p.setTextAlign(Paint.Align.LEFT);c.drawText(left,0,y,p);p.setTextAlign(Paint.Align.CENTER);c.drawText(day+" / 30 hari",w/2,y,p);p.setTextAlign(Paint.Align.RIGHT);c.drawText(right,w,y,p);p.setTextAlign(Paint.Align.LEFT);
        }
    }
    /** A gold crescent with a soft glow (original drawing). */
    private final class Crescent extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Crescent(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=Math.min(w,h)*.42f,cx=w/2,cy=h/2;
            p.setShader(new android.graphics.RadialGradient(cx,cy,r*1.25f,new int[]{0x66FBBF24,0x00FBBF24},null,android.graphics.Shader.TileMode.CLAMP));c.drawCircle(cx,cy,r*1.25f,p);p.setShader(null);
            Path moon=new Path();moon.addCircle(cx,cy,r,Path.Direction.CW);Path cut=new Path();cut.addCircle(cx+r*.42f,cy-r*.22f,r*.86f,Path.Direction.CW);moon.op(cut,Path.Op.DIFFERENCE);
            p.setColor(0xFFFDE68A);c.drawPath(moon,p);
        }
    }
    private void hideAzanOverlay(){
        if(azanOverlay==null)return;root.removeView(azanOverlay);azanOverlay=null;overlayDemo=false;
        home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        focusDock(false);
    }

    // ---------- settings ----------
    private void showSettings(){
        if(settingsPanel!=null||azanOverlay!=null)return;
        closeControl();closeSpotlight();if(clockSaver!=null)hideClockSaver();if(appGrid!=null)closeGrid();
        gridReturn=getCurrentFocus();
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        settingsPanel=new SettingsPanel(this,unit,"Shelby+",TvHub.about().split(" · ")[0]+"  ·  "+versionName(),settingsCategories(),this::closeSettings);
        root.addView(settingsPanel,SettingsPanel.fill());settingsPanel.setPadding(0,0,0,0);
        if(!preferences.reducedMotion()){settingsPanel.setAlpha(0);settingsPanel.animate().alpha(1).setDuration(180).start();}
        settingsPanel.focusStart();
    }
    // ---------- Spotlight ----------
    private void showSpotlight(){
        if(spotlight!=null||azanOverlay!=null||settingsPanel!=null)return;closeControl();if(appGrid!=null)closeGrid();
        gridReturn=getCurrentFocus();home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        spotlight=new Spotlight(this,unit,u(118),spotlightIndex(),this::closeSpotlight);root.addView(spotlight,new FrameLayout.LayoutParams(-1,-1));spotlight.focusQuery();
        if(!preferences.reducedMotion()){Spotlight sp=spotlight;Motion.run(sp,0,200,new android.view.animation.DecelerateInterpolator(),t->{sp.setAlpha(t);sp.setScaleX(Motion.lerp(1.03f,1f,t));sp.setScaleY(Motion.lerp(1.03f,1f,t));},null);}
    }
    private void closeSpotlight(){
        if(spotlight==null)return;android.view.inputmethod.InputMethodManager im=(android.view.inputmethod.InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
        if(im!=null)im.hideSoftInputFromWindow(spotlight.getWindowToken(),0);root.removeView(spotlight);spotlight=null;
        home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        View back=gridReturn!=null&&gridReturn.isAttachedToWindow()?gridReturn:searchButton;if(back!=null)back.requestFocus();
    }
    /** Everything Spotlight can find: apps, Tetapan TV pages, Shelby+ settings, Control Center and the favourite team's match. */
    private List<Spotlight.Result> spotlightIndex(){
        List<Spotlight.Result> out=new ArrayList<>();int s=u(68);
        String[] pages={"Wi-Fi","Sekat iklan","Bluetooth","Bunyi","Paparan","Tarikh & masa","Aplikasi","Storan","Tentang TV"};
        String[] glyphs={"wifi","perisai","bluetooth","bunyi","paparan","jam","apps","storan","tentang"};
        String[] words={"wifi internet rangkaian network sambung","iklan ads dns adblock","bluetooth remote alat speaker","bunyi volume kelantangan audio suara","paparan skrin resolusi display","jam masa tarikh waktu zon","aplikasi app nyahpasang","storan ruang memori","tentang versi android tv info"};
        for(int i=0;i<pages.length;i++){int page=i;out.add(new Spotlight.Result("TETAPAN TV",pages[i],"Tetapan TV",Icons.glyph(glyphs[i],s),words[i],()->{closeSpotlight();openTvPage(page);}));}
        List<SettingsPanel.Category> cats=settingsCategories();
        for(int i=0;i<cats.size();i++){int at=i;SettingsPanel.Category c=cats.get(i);if(c.name().equals("Tetapan TV"))continue;
            String extra=c.name().startsWith("Paparan")?"wallpaper skrin rehat screensaver dok":c.name().startsWith("Waktu")?"azan solat zon":c.name().startsWith("Bola")?"bola pasukan jdt alert":"";
            out.add(new Spotlight.Result("TETAPAN",c.name(),"Tetapan Shelby+",Icons.glyph(c.glyph(),s),extra,()->{closeSpotlight();showSettings();if(settingsPanel!=null)settingsPanel.open(at);}));}
        out.add(new Spotlight.Result("TETAPAN","Control Center","Wi-Fi, kelantangan, tidur selepas",Icons.glyph("tetapan",s),"control centre pusat kawalan tidur sleep timer volume",()->{closeSpotlight();showControl();}));
        for(FootballCenterData.League l:FootballCenterData.League.values())
            out.add(new Spotlight.Result("BOLA SEPAK",l==FootballCenterData.League.EPL?"Pusat Bola":"Pusat Bola · "+l.title,l==FootballCenterData.League.EPL?"Jadual, keputusan & kedudukan 7 liga":"Jadual, keputusan & kedudukan",Icons.glyph("bola",s),
                (l==FootballCenterData.League.EPL?"pusat bola jadual keputusan kedudukan klasemen premier league epl":l.title+" "+l.mark+(l==FootballCenterData.League.UCL?" ucl champions league juara":"")).toLowerCase(Locale.ROOT),()->{closeSpotlight();football.openCenter(l,null);}));
        TeamData.Fixture f=TeamRepository.cachedNext(this);
        if(f!=null){String title=TeamData.shortName(f.home())+" vs "+TeamData.shortName(f.away());
            out.add(new Spotlight.Result("BOLA SEPAK",title,TeamData.when(f.kickoff(),f.timeConfirmed(),System.currentTimeMillis())+(f.timeConfirmed()?"  ·  "+FootballData.time(f.kickoff()):"")+"  ·  "+f.competition(),Icons.glyph("bola",s),
                (f.home()+" "+f.away()+" bola perlawanan jdt").toLowerCase(Locale.ROOT),()->{closeSpotlight();football.openTeam();}));}
        for(AppsCatalog.App a:apps){Bitmap icon=Icons.app(a.pkg(),a.icon(),s);
            out.add(new Spotlight.Result("APLIKASI",a.name(),"Aplikasi",icon,a.pkg().toLowerCase(Locale.ROOT),()->{closeSpotlight();AppsCatalog.launch(this,a.pkg());}));}
        // Shown before anything is typed: the dock's first apps, then Wi-Fi and Control Center.
        for(int i=0;i<Math.min(4,dockApps.size());i++){AppsCatalog.App a=dockApps.get(i);out.add(new Spotlight.Result("CADANGAN",a.name(),"Aplikasi",Icons.app(a.pkg(),a.icon(),s),"",()->{closeSpotlight();AppsCatalog.launch(this,a.pkg());}));}
        out.add(new Spotlight.Result("CADANGAN","Wi-Fi","Tetapan TV",Icons.glyph("wifi",s),"",()->{closeSpotlight();openTvPage(0);}));
        out.add(new Spotlight.Result("CADANGAN","Control Center","Wi-Fi, kelantangan, tidur selepas",Icons.glyph("tetapan",s),"",()->{closeSpotlight();showControl();}));
        return out;
    }

    // ---------- app opening animation ----------
    /** Bounce the icon, zoom a card in its colour to full screen, then open the app; reversed when Home returns. */
    private void launchFrom(View source,Bitmap icon,java.util.function.BooleanSupplier launch){
        if(zoom!=null)return;
        if(preferences.reducedMotion()||source==null||!source.isAttachedToWindow()||root.getWidth()<=0){if(!launch.getAsBoolean())toast("Aplikasi ini tidak dapat dibuka. Cuba semula dari tetapan TV.");return;}
        int[] at=new int[2],base=new int[2];source.getLocationInWindow(at);root.getLocationInWindow(base);
        float w=source.getWidth()*source.getScaleX(),h=source.getHeight()*source.getScaleY(),side=Math.min(w,h),x=at[0]-base[0],y=at[1]-base[1];
        RectF from=new RectF(x,y,x+w,y+h);
        ZoomCard card=new ZoomCard(this,icon,from);zoom=card;root.addView(card,new FrameLayout.LayoutParams(-1,-1));
        // Own clock (Motion), so it plays even when the TV's animation scale is 0 or 0.5. Like tvOS: the tile itself grows into the app.
        UiSound.play(UiSound.WHOOSH);
        Motion.run(card,0,380,new android.view.animation.DecelerateInterpolator(1.8f),card::set,()->{
            if(launch.getAsBoolean())overridePendingTransition(0,0);
            else{root.removeView(card);zoom=null;toast("Aplikasi ini tidak dapat dibuka. Cuba semula dari tetapan TV.");}});
    }
    /** Back on Home: the card shrinks into the icon it came from. */
    private void returnZoom(){
        ZoomCard card=zoom;if(card==null)return;zoom=null;UiSound.play(UiSound.WHOOSH);
        Motion.run(card,80,320,new android.view.animation.DecelerateInterpolator(1.6f),t->card.set(1-t),()->root.removeView(card));
    }
    private final class ZoomCard extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);private final Bitmap icon;private final RectF from;private final int color;private float t;
        ZoomCard(Context c,Bitmap icon,RectF from){super(c);this.icon=icon;this.from=from;int avg=0xFF26313A;
            try{Bitmap one=Bitmap.createScaledBitmap(icon,1,1,true);avg=one.getPixel(0,0)|0xFF000000;}catch(RuntimeException ignored){}color=avg;}
        void set(float v){t=v;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            float W=getWidth(),H=getHeight();RectF r=new RectF(from.left*(1-t),from.top*(1-t),from.right+(W-from.right)*t,from.bottom+(H-from.bottom)*t);float radius=u(22)*(1-t);
            // Home dims behind the growing tile.
            paint.setColor(0xFF000000);paint.setAlpha(Math.round(150*t));canvas.drawRect(0,0,W,H,paint);
            paint.setColor(color);paint.setAlpha(255);canvas.drawRoundRect(r,radius,radius,paint);
            boolean wide=icon.getWidth()>icon.getHeight()*1.3f;
            if(wide){ // an app banner: fills the tile, then settles to a large centred card
                float bw=from.width()+(Math.min(W*.42f,u(620))-from.width())*t,bh=bw*icon.getHeight()/icon.getWidth(),cx=r.centerX(),cy=r.centerY();
                canvas.save();float rr=radius;android.graphics.Path clip=new android.graphics.Path();RectF b=new RectF(cx-bw/2,cy-bh/2,cx+bw/2,cy+bh/2);clip.addRoundRect(b,Math.max(rr,u(14)*t),Math.max(rr,u(14)*t),android.graphics.Path.Direction.CW);
                canvas.clipPath(clip);canvas.drawBitmap(icon,null,b,paint);canvas.restore();
            }else{float s=from.height()*.7f+(u(150)-from.height()*.7f)*t,cx=r.centerX(),cy=r.centerY();canvas.drawBitmap(icon,null,new RectF(cx-s/2,cy-s/2,cx+s/2,cy+s/2),paint);}
        }
    }

    // ---------- Control Center ----------
    private void showControl(){
        if(controlCenter!=null||azanOverlay!=null||settingsPanel!=null)return;if(appGrid!=null)closeGrid();
        gridReturn=getCurrentFocus();home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        int top=menuBar.getBottom()+u(8);
        controlCenter=new ControlCenter(this,unit,home.getPaddingRight(),top,new ControlCenter.Host(){
            @Override public void inputs(){closeControl();openInputs();}
            @Override public void remote(){closeControl();showRemote();}
            @Override public void tvPage(int page){closeControl();openTvPage(page);}
            @Override public void close(){closeControl();}
            @Override public void clockSaver(){closeControl();showClockSaver();}
            @Override public void search(){closeControl();showSpotlight();}
            @Override public void prayers(){closeControl();if(ramadanOn)showRamadanSheet();else showPrayerTimes();}
            @Override public void football(){closeControl();football.openTeam();}
            @Override public void radio(){closeControl();showRadio();}
            @Override public void wallpaper(){closeControl();chooseWallpaper();}
            @Override public void apps(){closeControl();showGrid();}
            @Override public void update(){closeControl();runUpdate();}
            @Override public void settings(){closeControl();showSettings();}
        });
        root.addView(controlCenter,new FrameLayout.LayoutParams(-1,-1));controlCenter.focusFirst();
        if(!preferences.reducedMotion()){ControlCenter cc=controlCenter;Motion.run(cc,0,200,new android.view.animation.DecelerateInterpolator(),t->{cc.setAlpha(t);cc.setTranslationY(-u(14)*(1-t));},null);}
    }
    private void closeControl(){
        if(controlCenter==null)return;root.removeView(controlCenter);controlCenter=null;home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        View back=gridReturn!=null&&gridReturn.isAttachedToWindow()?gridReturn:controlButton;if(back!=null)back.requestFocus();
    }
    /** Settings → Tetapan TV → one page (Wi-Fi, Bluetooth…), as if opened by hand. */
    private void openTvPage(int page){
        showSettings();if(settingsPanel==null)return;List<SettingsPanel.Category> c=settingsCategories();
        for(int i=0;i<c.size();i++)if(c.get(i).name().equals("Tetapan TV")){settingsPanel.open(i);break;}
        showTvSettings(page);
    }
    private void closeSettings(){
        closeTvSettings();
        if(settingsPanel==null)return;root.removeView(settingsPanel);settingsPanel=null;
        home.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        View back=gridReturn!=null&&gridReturn.isAttachedToWindow()?gridReturn:null;if(back!=null)back.requestFocus();else focusDock(false);
    }
    private void refreshSettings(){if(tvPanel!=null)tvPanel.refresh();else if(settingsPanel!=null)settingsPanel.refresh();}
    private List<SettingsPanel.Category> settingsCategories(){
        List<SettingsPanel.Category> out=new ArrayList<>();
        out.add(new SettingsPanel.Category("Waktu solat & Azan","azan",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();Prayers.Snapshot snapshot=Prayers.snapshot(this);Set<String> enabled=preferences.azanPrayers();
            WeatherInfo.Place place=WeatherInfo.place(this,snapshot.zone());
            r.add(SettingsPanel.Row.of("Zon waktu solat",snapshot.zone().isEmpty()?"Belum dipilih":snapshot.zone()+(place==null?"":"  ·  "+place.name()),()->{closeSettings();showZoneDialog();}));
            r.add(SettingsPanel.Row.toggle("Azan",preferences.azan(),()->{preferences.azan(!preferences.azan());AzanScheduler.schedule(this);if(!preferences.azan())AzanService.stop(this);refreshSettings();}));
            r.add(SettingsPanel.Row.of("Waktu azan",enabled.size()==PrayerTimes.KEYS.length?"Semua 5 waktu":enabled.isEmpty()?"Tiada waktu dipilih":prayerNames(enabled),this::choosePrayers));
            r.add(SettingsPanel.Row.of("Suara azan",soundSummary(),this::chooseSound));
            r.add(SettingsPanel.Row.of("Kelantangan azan",preferences.azanVolume()+"%  ·  naik perlahan-lahan",()->{int[] levels={40,60,80,100};int at=3;for(int i=0;i<levels.length;i++)if(levels[i]==preferences.azanVolume())at=i;
                new Sheet.Builder(this).setTitle("Kelantangan azan").setSingleChoiceItems(new String[]{"40% — perlahan","60%","80%","100% — sama seperti TV"},at,(d,which)->{preferences.azanVolume(levels[which]);d.dismiss();}).setNegativeButton("Batal",null).show();}));
            r.add(SettingsPanel.Row.of("Peringatan sebelum waktu",preferences.reminderMinutes()==0?"Mati":preferences.reminderMinutes()+" minit (dan Imsak ketika Ramadan)",()->{int[] options={0,5,10,15};int at=2;for(int i=0;i<options.length;i++)if(options[i]==preferences.reminderMinutes())at=i;
                new Sheet.Builder(this).setTitle("Peringatan sebelum waktu").setSingleChoiceItems(new String[]{"Mati","5 minit","10 minit","15 minit"},at,(d,which)->{preferences.reminderMinutes(options[which]);AzanScheduler.schedule(this);d.dismiss();}).setNegativeButton("Batal",null).show();}));
            r.add(SettingsPanel.Row.of(AzanService.current()==null?"Uji azan":"Hentikan azan","Main sekarang",()->{closeSettings();if(AzanService.current()!=null)AzanService.stop(this);else{AzanService.start(this,"test","Uji azan",System.currentTimeMillis(),"");handler.postDelayed(this::syncAzanOverlay,400);}}));
            if(!AzanScheduler.exactAllowed(this)&&Build.VERSION.SDK_INT>=Build.VERSION_CODES.S)r.add(SettingsPanel.Row.of("Benarkan penggera tepat","Supaya azan tepat pada waktunya",()->{if(!safeIntent(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())),null))toast("Tetapan penggera tidak tersedia pada TV ini.");}));
            return r;}));
        out.add(new SettingsPanel.Category("Bola sepak","bola",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(new SettingsPanel.Row("Pasukan kegemaran",preferences.teamName(),null,()->football.chooseTeam(this::refreshSettings),"piala"));
            r.add(SettingsPanel.Row.toggle("Pemberitahuan "+TeamData.shortName(preferences.teamName()),preferences.matchAlerts(),()->{preferences.matchAlerts(!preferences.matchAlerts());MatchAlerts.schedule(this);refreshSettings();}));
            r.add(SettingsPanel.Row.caption("15 minit sebelum perlawanan, gol dan keputusan — muncul di atas apa-apa aplikasi"));
            r.add(new SettingsPanel.Row("Tonton perlawanan dengan",matchAppLabel(),null,this::chooseMatchApp,"tv"));
            r.add(SettingsPanel.Row.toggle("Baris perlawanan di Home",preferences.footballRow(),()->{preferences.footballRow(!preferences.footballRow());applyFootballRow();refreshSettings();}));
            r.add(SettingsPanel.Row.caption("30 minit sebelum sepak mula hingga tamat: OK pada widget pasukan buka app ini (tahan OK untuk butiran)"));
            r.add(new SettingsPanel.Row("Liga di Home","EPL  ·  Liga Super Malaysia",null,null,"bola"));
            r.add(new SettingsPanel.Row("Kemas kini skor","Semak ESPN & TheSportsDB sekarang",null,()->{football.refresh();toast("Menyemak skor terkini…");},"segar"));
            return r;}));
        out.add(new SettingsPanel.Category("Home & paparan","tv",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(SettingsPanel.Row.segment("Gaya Home",new String[]{"Apple TV","Desktop"},preferences.desktopHome()?1:0,i->{String v=i==1?"desktop":"tv";if(v.equals(preferences.homeStyle()))return;preferences.homeStyle(v);desktopWallpaper(v);closeSettings();handler.postDelayed(this::recreate,200);}));
            if(preferences.desktopHome())r.add(SettingsPanel.Row.segment("Warna dok",new String[]{"Cerah","Gelap"},preferences.dockLight()?0:1,i->{preferences.dockLight(i==0);if(macDock!=null)macDock.light(i==0);}));
            if(desktop)r.add(SettingsPanel.Row.of("Susun widget","Pilih & alih widget Desktop",()->{closeSettings();showWidgetEditor();}));
            r.add(SettingsPanel.Row.toggle("Top Shelf (kad besar aplikasi di dok)",preferences.topShelf(),()->{preferences.topShelf(!preferences.topShelf());refreshSettings();}));
            boolean wn=preferences.watchNext();
            r.add(SettingsPanel.Row.toggle("Teruskan menonton di Home",wn,()->{
                preferences.watchNext(!wn);if(!wn&&AdbTools.get(this).connected())TvControl.get(this).grantSelf();
                handler.postDelayed(()->{watchSignature="";refreshWatch();refreshSettings();},wn?0:1500);}));
            boolean rf=preferences.recentFallback();
            r.add(SettingsPanel.Row.toggle("Baru dibuka (bila tiada Teruskan menonton)",rf,()->{preferences.recentFallback(!rf);watchSignature="";refreshWatch();refreshSettings();}));
            r.add(SettingsPanel.Row.caption("Paparan"));
            r.add(SettingsPanel.Row.segment("Bunyi klik",new String[]{"Tutup","Perlahan","Biasa"},preferences.uiSound(),i->{preferences.uiSound(i);UiSound.play(UiSound.SELECT);refreshSettings();}));
            r.add(SettingsPanel.Row.toggle("Gerakan ringkas",preferences.reducedMotion(),()->{preferences.toggle("reducedMotion");refreshSettings();}));
            r.add(SettingsPanel.Row.of("Ruang tepi skrin",preferences.screenMargin()+"%  ·  tambah jika paparan terpotong",()->new Sheet.Builder(this).setTitle("Ruang tepi skrin").setSingleChoiceItems(new String[]{"3% — lebih luas","5% — biasa","7% — lebih ruang tepi"},preferences.screenMargin()==3?0:preferences.screenMargin()==5?1:2,(choice,which)->{preferences.screenMargin(new int[]{3,5,7}[which]);applySafeArea(root.getWidth(),root.getHeight());choice.dismiss();}).setNegativeButton("Batal",null).show()));
            if(preferences.settingsAdvanced())r.add(SettingsPanel.Row.of("Semak Teruskan menonton","Dari mana kad Teruskan menonton datang",this::watchDiagnostics));
            return r;}));
        out.add(new SettingsPanel.Category("Wallpaper & cuaca","gambar",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();String wmode=preferences.wallpaperMode();
            r.add(SettingsPanel.Row.of("Wallpaper",wmode.equals(Wallpapers.AUTO)?"Ikut waktu solat · Klasik":wmode.equals(Wallpapers.AUTO_MY)?"Ikut waktu solat · Malaysia":wmode.equals(Wallpapers.CUSTOM)?"Gambar sendiri":wmode.equals(Wallpapers.NONE)?"Latar gelap biasa":Character.toUpperCase(wmode.charAt(0))+wmode.substring(1),this::chooseWallpaper));
            r.add(SettingsPanel.Row.toggle("Langit ikut matahari (warna Subuh, senja, malam)",preferences.skyTint(),()->{preferences.skyTint(!preferences.skyTint());updateSky();refreshSettings();}));
            r.add(SettingsPanel.Row.segment("Warna aksen",new String[]{"Ikut wallpaper","Lime shelby+"},preferences.accentFollows()?0:1,i->{preferences.accentFollows(i==0);applyAccent(wallpaperKey,Glass.current());refreshSettings();}));
            r.add(SettingsPanel.Row.caption("Cuaca"));
            {String z=Prayers.zone(this);WeatherInfo.Place wp=WeatherInfo.place(this,z);
            r.add(SettingsPanel.Row.of("Bandar cuaca",z.isEmpty()?"Pilih zon waktu solat dahulu":(wp==null?"—":wp.name())+"  ·  dalam zon "+z,this::chooseWeatherTown));}
            r.add(SettingsPanel.Row.toggle("Kesan cuaca (hujan, bintang malam)",preferences.weatherFx(),()->{preferences.weatherFx(!preferences.weatherFx());updateClockAndPrayer();refreshSettings();}));
            return r;}));
        out.add(new SettingsPanel.Category("Jam & skrin rehat","jam",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(SettingsPanel.Row.toggle("Jam 24 jam",preferences.clock24(),()->{preferences.toggle("clock24");updateClockAndPrayer();refreshSettings();}));
            r.add(SettingsPanel.Row.of("Mod jam",preferences.clockSaver()==0?"Mati":"Selepas "+preferences.clockSaver()+" minit tanpa remote",()->{int[] options={0,5,10,30};int at=2;for(int i=0;i<options.length;i++)if(options[i]==preferences.clockSaver())at=i;
                new Sheet.Builder(this).setTitle("Mod jam").setSingleChoiceItems(new String[]{"Mati","5 minit","10 minit","30 minit"},at,(d,which)->{preferences.clockSaver(options[which]);lastInput=android.os.SystemClock.elapsedRealtime();d.dismiss();}).setNegativeButton("Batal",null).show();}));
            r.add(SettingsPanel.Row.toggle("Skrin pembuka bila TV dihidupkan",preferences.bootSplash(),()->{preferences.bootSplash(!preferences.bootSplash());refreshSettings();}));
            TvControl tvc=TvControl.get(this);boolean rest=tvc.restScreen();
            r.add(SettingsPanel.Row.caption("Skrin rehat"));
            r.add(SettingsPanel.Row.toggle("Skrin rehat Shelby+ (ganti penyelamat skrin)",rest,()->tvc.restScreen(!rest,e->report(e,rest?"Penyelamat skrin asal dipulihkan.":"Skrin rehat Shelby+ dihidupkan."))));
            r.add(SettingsPanel.Row.of("Pratonton skrin rehat","Tekan mana-mana butang untuk keluar",()->{try{startActivity(new Intent(this,RestPreviewActivity.class));}catch(RuntimeException e){toast("Tidak dapat dibuka.");}}));
            int off=tvc.screenOffMinutes();
            r.add(SettingsPanel.Row.of("Mula selepas",off>=24*60?"Tidak pernah":off+" minit tanpa remote",()->{
                int[] mins={5,15,30,60};String[] labels={"5 minit","15 minit","30 minit","1 jam"};int sel=-1;for(int i=0;i<mins.length;i++)if(mins[i]==off)sel=i;
                new Sheet.Builder(this).setTitle("Mula selepas").setSingleChoiceItems(labels,sel,(d,w)->{d.dismiss();tvc.put("system","screen_off_timeout",String.valueOf(mins[w]*60_000),e->report(e,null));}).setNegativeButton("Batal",null).show();}));
            return r;}));
        out.add(new SettingsPanel.Category("Remote telefon","remote",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();RemoteServer remote=RemoteServer.get(this);
            r.add(SettingsPanel.Row.of("Remote telefon",!preferences.remote()?"Mati":!remote.error().isEmpty()?remote.error():"Hidup  ·  "+(remote.devices()==0?"belum ada telefon":remote.devices()+" telefon"),()->{closeSettings();showRemote();}));
            boolean kb=preferences.phoneKeyboard();
            r.add(SettingsPanel.Row.toggle("Papan kekunci & D-pad telefon",kb,()->{
                if(kb){preferences.phoneKeyboard(false);refreshSettings();return;}
                confirm("Benarkan papan kekunci telefon?","Telefon yang sudah disambung boleh menaip dan menekan anak panah/OK/Back di TV melalui ADB Tools. Hanya teks dan kekunci itu — tiada arahan lain.","Benarkan",()->withAdb(()->{preferences.phoneKeyboard(true);if(!preferences.remote()){preferences.remote(true);RemoteServer.sync(this);}refreshSettings();toast("Papan kekunci telefon dihidupkan.");}));}));
            if(preferences.remote())r.add(SettingsPanel.Row.of("Matikan remote","Telefon tidak boleh mengawal TV",()->{preferences.remote(false);RemoteServer.sync(this);toast("Remote telefon dimatikan.");refreshSettings();}));
            if(remote.devices()>0)r.add(SettingsPanel.Row.of("Lupakan semua telefon",remote.devices()+" telefon disambung",()->{remote.forgetAll();toast("Semua telefon dilupakan.");refreshSettings();}));
            return r;}));
        out.add(new SettingsPanel.Category("Tetapan TV","tv",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();List<SettingsPanel.Category> pages=tvPages();String[] summary=tvSummaries();
            for(int i=0;i<pages.size();i++){int page=i;r.add(new SettingsPanel.Row(pages.get(i).name(),summary[i],null,()->showTvSettings(page),pages.get(i).glyph()));}
            r.add(new SettingsPanel.Row("Menu tetapan Android","Tetapan asal TV",null,()->safeIntent(new Intent(Settings.ACTION_SETTINGS),"Tetapan TV tidak tersedia"),"tetapan"));
            return r;}));
        // Simple mode (Mockup G): ADB Tools only with Tunjuk lanjutan on (Tentang).
        if(preferences.settingsAdvanced())out.add(new SettingsPanel.Category("ADB Tools","dev",this::adbRows));
        out.add(new SettingsPanel.Category("Tentang & kemas kini","tentang",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(SettingsPanel.Row.of("Versi","Shelby+ "+versionName(),null));
            r.add(SettingsPanel.Row.of("Kemas kini Shelby+",updateSummary(),this::runUpdate));
            r.add(SettingsPanel.Row.of("TV",TvHub.about(),null));
            r.add(SettingsPanel.Row.of("Sumber data","JAKIM e-Solat · Open-Meteo · ESPN · TheSportsDB",null));
            r.add(SettingsPanel.Row.of("Kod sumber","github.com/muhdkhairulazhary-ai/shelby-plus-tv",null));
            r.add(SettingsPanel.Row.of("Persediaan semula","Zon, pasukan, wallpaper, butang Home, petua",()->{closeSettings();showSetup();}));
            r.add(SettingsPanel.Row.toggle("Tunjuk tetapan lanjutan",preferences.settingsAdvanced(),()->{preferences.settingsAdvanced(!preferences.settingsAdvanced());closeSettings();handler.postDelayed(this::showSettings,250);}));
            return r;}));
        return out;
    }
    // ---------- ADB Tools (TV remote only; every action is confirmed) ----------
    private List<SettingsPanel.Row> adbRows(){
        AdbTools adb=AdbTools.get(this);List<SettingsPanel.Row> r=new ArrayList<>();
        r.add(new SettingsPanel.Row("Sambungan",adb.status(),null,()->{if(adb.connected())confirm("Putuskan sambungan ADB?","Shelby+ berhenti menggunakan ADB sehingga anda sambung semula.","Putuskan",()->{adb.disconnect();handler.postDelayed(this::refreshSettings,400);});else adbConnect(null);},"kunci"));
        if(Build.VERSION.SDK_INT>=30)r.add(new SettingsPanel.Row("Pasangkan Wireless debugging",adb.pairingOpen()?"Menunggu kod dari remote telefon…":adb.pairingResult().isEmpty()?"Android 11+ · sekali sahaja":adb.pairingResult(),null,this::adbPairing,"wifi"));
        r.add(new SettingsPanel.Row("TV Debloat","Matikan / hidupkan semula aplikasi sistem",null,()->withAdb(this::debloat),"apps"));
        r.add(new SettingsPanel.Row("Paksa henti aplikasi","Tutup aplikasi yang tersangkut",null,()->withAdb(this::forceStopPicker),"main"));
        r.add(new SettingsPanel.Row("Kosongkan cache","Cache semua aplikasi (data anda kekal)",null,()->withAdb(()->confirm("Kosongkan cache?","Fail sementara semua aplikasi dibuang. Log masuk dan tetapan aplikasi kekal.","Kosongkan",()->adbRun(AdbPolicy.TRIM_CACHES,"Cache dikosongkan."))),"storan"));
        r.add(new SettingsPanel.Row("Tetapkan Shelby+ sebagai Home","Tanpa AirAPK",null,()->withAdb(()->confirm("Jadikan Shelby+ Home?","Butang Home akan sentiasa membuka Shelby+.","Tetapkan",()->adbRun(AdbPolicy.setHome(getPackageName()+"/.MainActivity"),"Shelby+ kini Home anda."))),"tv"));
        r.add(new SettingsPanel.Row("Pulihkan launcher asal","Hidupkan semula launcher TV · buat sebelum kemas kini sistem",null,()->confirm("Pulihkan launcher asal?","Launcher asal TV (dan skrin pemulihan Google TV) dihidupkan semula. Shelby+ kekal dipasang; pilih Home semula bila TV bertanya.","Pulihkan",()->{toast("Memulihkan…");HomeSetup.restore(this,error->{if(isFinishing()||isDestroyed())return;toast(error==null?"Launcher asal dihidupkan semula.":error);refreshSettings();});}),"segar"));
        r.add(new SettingsPanel.Row("Pasang APK dari USB","Pilih fail .apk",null,()->withAdb(this::pickApk),"kemas"));
        r.add(new SettingsPanel.Row("Mula semula TV","Reboot",null,()->withAdb(()->confirm("Mula semula TV sekarang?","TV akan dimatikan dan dihidupkan semula.","Mula semula",()->adbRun(AdbPolicy.REBOOT,null))),"segar"));
        r.add(SettingsPanel.Row.of("Cara bermula","Pilihan pembangun → Network debugging atau Wireless debugging",this::adbHelp));
        return r;
    }
    private void adbHelp(){
        new Sheet.Builder(this).setTitle("ADB Tools — persediaan sekali").setMessage(
            "1. Tetapan TV → Peranti → Tentang → tekan \"Binaan\" 7 kali.\n"+
            "2. Pilihan pembangun → hidupkan USB debugging dan Network debugging (atau Wireless debugging pada Android 11+).\n"+
            "3. Kembali ke sini → Sambungan. Jika TV bertanya \"Benarkan penyahpepijatan?\", pilih Sentiasa benarkan.\n\n"+
            "Keselamatan: hanya dari remote TV; aplikasi sistem hanya dimatikan (boleh dihidupkan semula), tidak dibuang; komponen penting TV dilindungi.")
            .setPositiveButton("Buka Pilihan pembangun",(d,w)->{if(!safeIntent(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),null))safeIntent(new Intent(Settings.ACTION_SETTINGS),"Tetapan TV tidak tersedia");})
            .setNegativeButton("Tutup",null).show();
    }
    private void adbConnect(Runnable then){
        toast("Menyambung ke ADB TV…  Jika TV bertanya, pilih Benarkan.");
        AdbTools.get(this).connect(error->{if(isFinishing()||isDestroyed())return;refreshSettings();
            if(error!=null){new Sheet.Builder(this).setTitle("Tidak dapat bersambung").setMessage(error).setPositiveButton("Cara bermula",(d,w)->adbHelp()).setNegativeButton("Tutup",null).show();return;}
            toast("ADB bersambung.");preferences.adbAuto(true);TvControl.get(this).grantSelf();handler.postDelayed(()->{watchSignature="";refreshWatch();},2500);if(then!=null)then.run();});
    }
    private void withAdb(Runnable action){if(AdbTools.get(this).connected())action.run();else adbConnect(action);}
    private void adbPairing(){
        AdbTools adb=AdbTools.get(this);adb.openPairing();if(!preferences.remote()){preferences.remote(true);RemoteServer.sync(this);}
        String address=RemoteServer.address(this);
        new Sheet.Builder(this).setTitle("Pasangkan Wireless debugging").setMessage(
            "1. Buka remote telefon Shelby+ ("+(address.isEmpty()?"Wi-Fi yang sama":address)+").\n"+
            "2. Di TV: Pilihan pembangun → Wireless debugging → Pasangkan peranti dengan kod. Biarkan skrin kod itu terbuka.\n"+
            "3. Taip kod 6 digit itu dalam kad \"Pasangan ADB\" di telefon.\n"+
            "4. Kembali ke sini dan pilih Sambungan.\n\nTetingkap pasangan dibuka 5 minit.")
            .setPositiveButton("Buka Wireless debugging",(d,w)->{if(!safeIntent(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),null))safeIntent(new Intent(Settings.ACTION_SETTINGS),null);})
            .setNegativeButton("Tutup",null).show();
        refreshSettings();
    }
    private void confirm(String title,String message,String yes,Runnable action){
        new Sheet.Builder(this).setTitle(title).setMessage(message).setPositiveButton(yes,(d,w)->action.run()).setNegativeButton("Batal",null).show();
    }
    private void adbRun(String command,String success){
        AdbTools.get(this).shell(command,result->{if(isFinishing()||isDestroyed())return;
            String problem=result.ok()?AdbPolicy.outcome(result.output()):result.error();
            if(problem.isEmpty()){if(success!=null)toast(success);}else toast(problem);refreshSettings();});
    }
    private String keyboardPackage(){
        try{String ime=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);return ime==null?"":ime.split("/")[0];}catch(RuntimeException e){return "";}
    }
    private String appLabel(String pkg){
        try{return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception e){return pkg;}
    }
    /** System apps, with the core ones hidden; suggestions first; disabled ones can be switched back on. */
    private void debloat(){
        toast("Membaca senarai aplikasi sistem…");AdbTools adb=AdbTools.get(this);
        adb.shell(AdbPolicy.LIST_SYSTEM,system->adb.shell(AdbPolicy.LIST_DISABLED,disabled->{
            if(isFinishing()||isDestroyed())return;
            if(!system.ok()){toast(system.error());return;}
            List<String> off=AdbPolicy.parsePackages(disabled.output());
            Set<String> all=new java.util.TreeSet<>(AdbPolicy.parsePackages(system.output()));all.addAll(off);
            for(AppsCatalog.App a:apps)if(AdbPolicy.SUGGESTED.containsKey(a.pkg()))all.add(a.pkg());
            String keyboard=keyboardPackage();
            List<String> pkgs=new ArrayList<>(),labels=new ArrayList<>();
            for(String p:off)if(!AdbPolicy.isProtected(p,getPackageName(),keyboard)){pkgs.add(p);labels.add("●  "+appLabel(p)+"  —  dimatikan");}
            for(String p:AdbPolicy.SUGGESTED.keySet())if(all.contains(p)&&!off.contains(p)){pkgs.add(p);labels.add("★  "+AdbPolicy.SUGGESTED.get(p));}
            int protectedCount=0;
            for(String p:all){if(pkgs.contains(p))continue;if(AdbPolicy.isProtected(p,getPackageName(),keyboard)){protectedCount++;continue;}pkgs.add(p);labels.add(appLabel(p)+"  ·  "+p);}
            if(pkgs.isEmpty()){toast("Tiada aplikasi sistem yang boleh dimatikan.");return;}
            new Sheet.Builder(this).setTitle("TV Debloat  ·  "+protectedCount+" komponen penting dilindungi")
                .setItems(labels.toArray(new String[0]),(d,which)->{String p=pkgs.get(which);boolean isOff=off.contains(p);
                    if(isOff)confirm("Hidupkan semula "+appLabel(p)+"?",p,"Hidupkan",()->adbRun(AdbPolicy.enable(p),appLabel(p)+" dihidupkan semula."));
                    else confirm("Matikan "+appLabel(p)+"?",p+"\n\nAplikasi ini dimatikan sahaja (tidak dibuang). Anda boleh hidupkan semula di TV Debloat bila-bila masa.","Matikan",()->adbRun(AdbPolicy.disable(p),appLabel(p)+" dimatikan."));})
                .setNegativeButton("Tutup",null).show();
        }));
    }
    private void forceStopPicker(){
        if(apps.isEmpty()){toast("Senarai aplikasi belum sedia.");return;}
        String[] names=new String[apps.size()];for(int i=0;i<names.length;i++)names[i]=apps.get(i).name();
        new Sheet.Builder(this).setTitle("Paksa henti").setItems(names,(d,which)->{AppsCatalog.App a=apps.get(which);
            confirm("Paksa henti "+a.name()+"?","Aplikasi ditutup serta-merta. Kerja yang belum disimpan dalam aplikasi itu mungkin hilang.","Paksa henti",()->adbRun(AdbPolicy.forceStop(a.pkg()),a.name()+" dihentikan."));})
            .setNegativeButton("Tutup",null).show();
    }
    private void pickApk(){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/vnd.android.package-archive").addCategory(Intent.CATEGORY_OPENABLE);
        if(picker.resolveActivity(getPackageManager())==null)picker=new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        if(picker.resolveActivity(getPackageManager())==null){toast("TV ini tiada pemilih fail.");return;}
        try{startActivityForResult(picker,REQUEST_APK);}catch(RuntimeException e){toast("Pemilih fail tidak dapat dibuka.");}
    }
    private void installApk(Uri uri){
        long size=-1;String name=displayName(uri);
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))size=c.getLong(0);}catch(RuntimeException ignored){}
        if(size<=0){toast("Saiz fail tidak diketahui.");return;}
        long bytes=size;
        confirm("Pasang "+(name.isEmpty()?"APK":name)+"?",String.format(Locale.ROOT,"%.1f MB  ·  dipasang terus melalui ADB.",bytes/1e6),"Pasang",()->{
            InputStream in;try{in=getContentResolver().openInputStream(uri);}catch(Exception e){toast("Fail tidak dapat dibaca.");return;}
            if(in==null){toast("Fail tidak dapat dibaca.");return;}
            toast("Memasang…");AdbTools.get(this).install(in,bytes,result->{if(isFinishing()||isDestroyed())return;
                String problem=result.ok()?AdbPolicy.outcome(result.output()):result.error();toast(problem.isEmpty()?"APK dipasang.":problem);});
        });
    }
    // ---------- Tetapan TV: Shelby+'s own pages (iPad-style), backed by TvControl ----------
    private String[] tvSummaries(){
        TvControl tv=TvControl.get(this);Boolean bt=tv.bluetoothOn();
        int ad=tv.adBlock();
        return new String[]{TvHub.network(this),ad==-2?"Perlukan Android 9+":ad==0?"Mati":ad==1?"Hidup · iklan":ad==2?"Hidup · iklan & keluarga":"DNS lain",bt==null?"Alat & remote":bt?"Hidup":"Mati",TvHub.volume(this),TvHub.display(this),
            java.util.TimeZone.getDefault().getID(),apps.size()+" aplikasi",TvHub.storage(this),TvHub.about()};
    }
    private void showTvSettings(int page){
        if(tvPanel!=null||settingsPanel==null)return;
        TvControl tv=TvControl.get(this);tv.listen(this::refreshSettings);
        tvPanel=new SettingsPanel(this,unit,"","",tvPages(),this::closeTvSettings,"‹  TETAPAN TV",false);
        settingsPanel.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);settingsPanel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        root.addView(tvPanel,SettingsPanel.fill());
        if(!preferences.reducedMotion()){tvPanel.setTranslationX(u(60));tvPanel.setAlpha(0);tvPanel.animate().translationX(0).alpha(1).setDuration(180).start();}
        tvPanel.open(page);
    }
    private void closeTvSettings(){
        if(tvPanel==null)return;root.removeView(tvPanel);tvPanel=null;TvControl.get(this).listen(null);
        if(settingsPanel!=null){settingsPanel.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);settingsPanel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);settingsPanel.refresh();settingsPanel.focusStart();}
    }
    /** A row that needs ADB Tools first. */
    private SettingsPanel.Row needAdb(){return new SettingsPanel.Row("Sambung ADB Tools","Diperlukan untuk tetapan ini",null,()->adbConnect(this::refreshSettings),"kunci");}
    private void report(String error,String success){if(error!=null)toast(error);else if(success!=null)toast(success);refreshSettings();}
    private static String bars(int n){StringBuilder b=new StringBuilder();for(int i=0;i<4;i++)b.append(i<n?"●":"○");return b.toString();}
    private List<SettingsPanel.Category> tvPages(){
        TvControl tv=TvControl.get(this);List<SettingsPanel.Category> out=new ArrayList<>();
        out.add(new SettingsPanel.Category("Wi-Fi","wifi",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            if(!tv.adbReady()){r.add(SettingsPanel.Row.of("Rangkaian",TvHub.network(this),null));r.add(needAdb());
                r.add(new SettingsPanel.Row("Tetapan Wi-Fi Android","Menu asal",null,()->safeIntent(new Intent(Settings.ACTION_WIFI_SETTINGS),"Tidak tersedia"),"tetapan"));return r;}
            tv.refreshWifi(false);TvParse.WifiStatus w=tv.wifi();
            if(w==null){
                if(tv.wifiError().isEmpty()){r.add(SettingsPanel.Row.of("Membaca Wi-Fi…","",null));return r;}
                r.add(SettingsPanel.Row.of("Wi-Fi tidak dapat dibaca",tv.wifiError(),()->{tv.refreshWifi(true);toast("Cuba lagi…");}));
                r.add(SettingsPanel.Row.of("Rangkaian",TvHub.network(this),null));
                r.add(new SettingsPanel.Row("Tetapan Wi-Fi Android","Menu asal",null,()->safeIntent(new Intent(Settings.ACTION_WIFI_SETTINGS),"Tidak tersedia"),"tetapan"));return r;}
            r.add(SettingsPanel.Row.toggle("Wi-Fi",w.enabled(),()->tv.wifiPower(!w.enabled(),e->report(e,w.enabled()?"Wi-Fi dimatikan.":"Wi-Fi dihidupkan."))));
            if(!w.enabled())return r;
            if(!w.ssid().isEmpty()){String ip=RemoteServer.address(this).replace("http://","");
                r.add(SettingsPanel.Row.of("✓  "+w.ssid(),bars(new TvParse.Network(w.ssid(),w.rssi(),"").bars())+(ip.isEmpty()?"":"   "+ip),null));}
            r.add(SettingsPanel.Row.caption("Rangkaian lain"));
            int shown=0;
            for(TvParse.Network n:tv.networks()){if(n.ssid().equals(w.ssid())||shown>=12)continue;shown++;
                r.add(SettingsPanel.Row.of(n.ssid(),(n.security().equals("open")?"Terbuka  ":"🔒  ")+bars(n.bars()),()->joinWifi(n)));}
            if(shown==0)r.add(SettingsPanel.Row.of("Tiada rangkaian lain ditemui","",null));
            r.add(new SettingsPanel.Row("Imbas semula","",null,()->{tv.refreshWifi(true);toast("Mengimbas Wi-Fi…");},"segar"));
            r.add(new SettingsPanel.Row("Tetapan Wi-Fi Android","Rangkaian tersembunyi, proksi, lupakan rangkaian",null,()->safeIntent(new Intent(Settings.ACTION_WIFI_SETTINGS),"Tidak tersedia"),"tetapan"));
            return r;}));
        out.add(new SettingsPanel.Category("Sekat iklan","perisai",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();int ad=tv.adBlock();
            if(ad==-2){r.add(SettingsPanel.Row.of("Tidak disokong","Sekat iklan perlukan Android 9 atau lebih baharu",null));return r;}
            r.add(SettingsPanel.Row.segment("Sekat iklan",new String[]{"Mati","Iklan","Iklan + keluarga"},Math.max(0,ad),i->tv.adBlock(i,e->report(e,i==0?"Sekat iklan dimatikan.":"Sekat iklan dihidupkan."))));
            if(ad==-1)r.add(SettingsPanel.Row.of("Private DNS semasa",tv.privateDns(),null));
            if(!tv.adbReady())r.add(needAdb());
            r.add(SettingsPanel.Row.caption("Guna Private DNS Android (AdGuard DNS)"));
            r.add(SettingsPanel.Row.of("Iklan","Sekat iklan & penjejak dalam kebanyakan aplikasi dan laman web",null));
            r.add(SettingsPanel.Row.of("Iklan + keluarga","Juga sekat laman dewasa & carian selamat",null));
            r.add(SettingsPanel.Row.caption("YouTube biasanya tidak tersekat. Jika internet terputus, pilih Mati."));
            return r;}));
        out.add(new SettingsPanel.Category("Bluetooth","bluetooth",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();Boolean on=tv.bluetoothOn();
            if(on!=null)r.add(SettingsPanel.Row.toggle("Bluetooth",on,()->{if(on)confirm("Matikan Bluetooth?","Remote atau alat Bluetooth akan terputus. Jika remote TV anda guna Bluetooth, anda perlu remote telefon atau butang TV untuk menghidupkannya semula.","Matikan",()->tv.bluetoothPower(false,e->report(e,"Bluetooth dimatikan.")));else tv.bluetoothPower(true,e->report(e,"Bluetooth dihidupkan."));}));
            List<String[]> paired=tv.paired();
            r.add(SettingsPanel.Row.caption("Alat dipasangkan"));
            if(paired==null)r.add(tv.adbReady()?SettingsPanel.Row.of("Senarai belum dibenarkan","Sambung semula ADB Tools",()->adbConnect(this::refreshSettings)):needAdb());
            else if(paired.isEmpty())r.add(SettingsPanel.Row.of("Tiada alat dipasangkan","",null));
            else for(String[] d:paired)r.add(SettingsPanel.Row.of(d[0],d[1],null));
            r.add(new SettingsPanel.Row("Pasangkan alat baharu","Menu Bluetooth Android",null,()->safeIntent(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS),"Tidak tersedia"),"tetapan"));
            return r;}));
        out.add(new SettingsPanel.Category("Bunyi","bunyi",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(SettingsPanel.Row.slider("Kelantangan",tv.volume(),tv.maxVolume(),1,tv::volume));
            r.add(SettingsPanel.Row.toggle("Senyap",tv.muted(),()->{tv.mute(!tv.muted());refreshSettings();}));
            boolean clicks=tv.clickSounds();
            r.add(SettingsPanel.Row.toggle("Bunyi klik menu",clicks,()->tv.put("system","sound_effects_enabled",clicks?"0":"1",e->report(e,null))));
            r.add(new SettingsPanel.Row("Output audio & bunyi sekeliling","Menu bunyi Android",null,()->safeIntent(new Intent(Settings.ACTION_SOUND_SETTINGS),"Tidak tersedia"),"tetapan"));
            return r;}));
        out.add(new SettingsPanel.Category("Paparan","paparan",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(SettingsPanel.Row.of("Resolusi",TvHub.display(this),()->safeIntent(new Intent(Settings.ACTION_DISPLAY_SETTINGS),"Tidak tersedia")));
            tv.refreshDensity();
            if(tv.density()!=null)r.add(SettingsPanel.Row.segment("Saiz teks & paparan",new String[]{"Kecil","Biasa","Besar"},tv.densityChoice(),i->tv.density(i,e->report(e,"Saiz paparan ditukar."))));
            else r.add(tv.adbReady()?SettingsPanel.Row.of("Saiz teks & paparan","Membaca…",null):SettingsPanel.Row.of("Saiz teks & paparan","Perlukan ADB Tools",()->adbConnect(this::refreshSettings)));
            float a=tv.animation();int at=a==0?0:a<=0.5f?1:2;
            r.add(SettingsPanel.Row.segment("Kelajuan animasi",new String[]{"Mati","0.5×","1×"},at,i->tv.putAll("global",new String[]{"animator_duration_scale","transition_animation_scale","window_animation_scale"},i==0?"0":i==1?"0.5":"1",e->{if(e!=null)toast(e);})));
            int off=tv.screenOffMinutes();
            r.add(SettingsPanel.Row.of("Penyelamat skrin selepas",off>=24*60?"Tidak pernah":off+" minit",()->{
                int[] mins={5,15,30,60};String[] labels={"5 minit","15 minit","30 minit","1 jam"};int sel=-1;for(int i=0;i<mins.length;i++)if(mins[i]==off)sel=i;
                new Sheet.Builder(this).setTitle("Penyelamat skrin selepas").setSingleChoiceItems(labels,sel,(d,w)->{d.dismiss();tv.put("system","screen_off_timeout",String.valueOf(mins[w]*60_000),e->report(e,null));}).setNegativeButton("Batal",null).show();}));
            r.add(SettingsPanel.Row.caption("Kelajuan animasi 0.5× buat TV terasa lebih laju"));
            return r;}));
        out.add(new SettingsPanel.Category("Tarikh & masa","kalendar",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();boolean auto=tv.autoTime(),h24=tv.clock24();
            r.add(SettingsPanel.Row.toggle("Masa automatik",auto,()->tv.put("global","auto_time",auto?"0":"1",e->report(e,null))));
            r.add(SettingsPanel.Row.toggle("Format 24 jam (sistem)",h24,()->tv.put("system","time_12_24",h24?"12":"24",e->report(e,null))));
            r.add(SettingsPanel.Row.of("Zon waktu",java.util.TimeZone.getDefault().getID(),()->safeIntent(new Intent(Settings.ACTION_DATE_SETTINGS),"Tidak tersedia")));
            r.add(SettingsPanel.Row.of("Jam Home Shelby+",preferences.clock24()?"24 jam":"12 jam",()->{preferences.toggle("clock24");updateClockAndPrayer();refreshSettings();}));
            return r;}));
        out.add(new SettingsPanel.Category("Aplikasi","apps",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(new SettingsPanel.Row("TV Debloat","Aplikasi sistem",null,()->withAdb(this::debloat),"apps"));
            r.add(SettingsPanel.Row.caption(apps.size()+" aplikasi dipasang"));
            for(AppsCatalog.App a:apps)r.add(SettingsPanel.Row.of(a.name(),a.pkg(),()->manageApp(a)));
            return r;}));
        out.add(new SettingsPanel.Category("Storan","storan",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(SettingsPanel.Row.of("Storan dalaman",TvHub.storage(this),null));
            r.add(new SettingsPanel.Row("Kosongkan cache","Semua aplikasi · data anda kekal",null,()->withAdb(()->confirm("Kosongkan cache?","Fail sementara semua aplikasi dibuang.","Kosongkan",()->adbRun(AdbPolicy.TRIM_CACHES,"Cache dikosongkan."))),"storan"));
            r.add(new SettingsPanel.Row("Tetapan storan Android","Menu asal",null,()->safeIntent(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),"Tidak tersedia"),"tetapan"));
            return r;}));
        out.add(new SettingsPanel.Category("Tentang TV","tentang",()->{
            List<SettingsPanel.Row> r=new ArrayList<>();
            r.add(SettingsPanel.Row.of("Model",TvHub.about().split(" · ")[0],null));
            r.add(SettingsPanel.Row.of("Android",Build.VERSION.RELEASE+"  ·  API "+Build.VERSION.SDK_INT,null));
            r.add(SettingsPanel.Row.of("Binaan",Build.DISPLAY,null));
            r.add(SettingsPanel.Row.of("Paparan",TvHub.display(this),null));
            r.add(SettingsPanel.Row.of("Rangkaian",TvHub.network(this),null));
            r.add(SettingsPanel.Row.of("Shelby+",versionName()+(tv.adbReady()?"  ·  ADB bersambung":""),null));
            return r;}));
        return out;
    }
    private void joinWifi(TvParse.Network n){
        TvControl tv=TvControl.get(this);
        if(!n.supported()){new Sheet.Builder(this).setTitle(n.ssid()).setMessage("Rangkaian jenis ini ("+n.security()+") perlu disambung melalui menu Wi-Fi Android.").setPositiveButton("Buka menu Wi-Fi",(d,w)->safeIntent(new Intent(Settings.ACTION_WIFI_SETTINGS),null)).setNegativeButton("Tutup",null).show();return;}
        if(n.security().equals("open")){confirm("Sambung ke "+n.ssid()+"?","Rangkaian terbuka (tanpa kata laluan).","Sambung",()->{toast("Menyambung…");tv.connect(n,null,e->report(e,"Menyambung ke "+n.ssid()+"…"));});return;}
        LinearLayout box=vertical();box.setPadding(dp(22),dp(8),dp(22),0);
        EditText pass=new EditText(this);pass.setSingleLine(true);pass.setHint("Kata laluan Wi-Fi");pass.setTextColor(WHITE);pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);box.addView(pass);
        Sheet dialog=new Sheet.Builder(this).setTitle(n.ssid()).setView(box).setNegativeButton("Batal",null).setPositiveButton("Sambung",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String p=pass.getText().toString();if(p.length()<8){pass.setError("Sekurang-kurangnya 8 aksara");return;}
            dialog.dismiss();toast("Menyambung ke "+n.ssid()+"…");tv.connect(n,p,e->report(e,null));}));
        dialog.show();pass.requestFocus();
    }
    private void manageApp(AppsCatalog.App a){
        List<String> options=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        options.add("Buka");actions.add(()->{if(!AppsCatalog.launch(this,a.pkg()))toast("Tidak dapat dibuka.");});
        options.add("Paksa henti");actions.add(()->withAdb(()->confirm("Paksa henti "+a.name()+"?","Aplikasi ditutup serta-merta.","Paksa henti",()->adbRun(AdbPolicy.forceStop(a.pkg()),a.name()+" dihentikan."))));
        if(!AdbPolicy.isProtected(a.pkg(),getPackageName(),keyboardPackage())){options.add("Matikan (boleh dihidupkan semula di TV Debloat)");actions.add(()->withAdb(()->confirm("Matikan "+a.name()+"?","Aplikasi dimatikan sahaja, tidak dibuang.","Matikan",()->adbRun(AdbPolicy.disable(a.pkg()),a.name()+" dimatikan."))));}
        options.add("Maklumat aplikasi (Android)");actions.add(()->safeIntent(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.pkg())),"Tidak tersedia"));
        new Sheet.Builder(this).setTitle(a.name()).setItems(options.toArray(new String[0]),(d,w)->actions.get(w).run()).setNegativeButton("Tutup",null).show();
    }
    private void showRemote(){
        if(!preferences.remote()){preferences.remote(true);RemoteServer.sync(this);}
        RemoteServer remote=RemoteServer.get(this);String address=RemoteServer.address(this),code=remote.newCode();
        boolean online=!address.isEmpty();
        LinearLayout box=vertical();box.setPadding(dp(26),dp(12),dp(26),dp(4));box.setGravity(Gravity.CENTER_HORIZONTAL);
        if(online){
            Bitmap qr=QrImage.of(address,dp(190));
            if(qr!=null){
                android.widget.ImageView img=new android.widget.ImageView(this);img.setImageBitmap(qr);
                int pad=dp(10);img.setPadding(pad,pad,pad,pad);img.setBackgroundColor(Color.WHITE);
                LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(190),dp(190));box.addView(img,ip);spacer(box,10);
                TextView scan=text("Imbas dengan kamera telefon",14,MUTED);scan.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(scan,new LinearLayout.LayoutParams(-1,-2));spacer(box,14);
            }
        }
        TextView step=text(online?"Atau buka di pelayar telefon (Wi-Fi sama):":"TV tidak bersambung ke Wi-Fi",14,MUTED);step.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(step,new LinearLayout.LayoutParams(-1,-2));
        if(online){spacer(box,6);
            TextView url=text(address.replace("http://",""),22,WHITE);url.setGravity(Gravity.CENTER_HORIZONTAL);url.setTypeface(face("sans-serif-medium"));box.addView(url,new LinearLayout.LayoutParams(-1,-2));}
        spacer(box,18);
        TextView label=text("Kemudian masukkan kod:",14,MUTED);label.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(label,new LinearLayout.LayoutParams(-1,-2));spacer(box,6);
        TextView digits=text(code.substring(0,3)+" "+code.substring(3),40,Accent.color);digits.setLetterSpacing(.12f);digits.setGravity(Gravity.CENTER_HORIZONTAL);digits.setContentDescription("Kod "+code);box.addView(digits,new LinearLayout.LayoutParams(-1,-2));spacer(box,8);
        TextView tip=text("Di telefon, tekan \"Add to Home Screen\" untuk jadikan ikon — buka terus tanpa imbas lagi.",12,MUTED);tip.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(tip,new LinearLayout.LayoutParams(-1,-2));spacer(box,10);
        TextView note=text((remote.error().isEmpty()?"":remote.error()+". ")+"Kod sah 10 minit, sekali guna. "+(remote.devices()>0?remote.devices()+" telefon sudah disambung.":""),12,MUTED);note.setGravity(Gravity.CENTER_HORIZONTAL);box.addView(note,new LinearLayout.LayoutParams(-1,-2));
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(box);box=null;
        android.widget.ScrollView host=scroll;
        new Sheet.Builder(this).setTitle("Remote telefon").setView(host).setPositiveButton("Selesai",null)
            .setNeutralButton("Lupakan semua telefon",(d,w)->{remote.forgetAll();toast("Semua telefon dilupakan.");})
            .setNegativeButton("Matikan remote",(d,w)->{preferences.remote(false);RemoteServer.sync(this);toast("Remote telefon dimatikan.");}).show();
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
        new Sheet.Builder(this).setTitle("Azan untuk waktu").setMultiChoiceItems(PrayerTimes.LABELS,checked,(d,which,on)->checked[which]=on)
            .setPositiveButton("Simpan",(d,w)->{Set<String> keys=new LinkedHashSet<>();for(int i=0;i<checked.length;i++)if(checked[i])keys.add(PrayerTimes.KEYS[i]);preferences.azanPrayers(keys);AzanScheduler.schedule(this);refreshSettings();})
            .setNegativeButton("Batal",null).show();
    }
    /** First run (or after a reinstall): fetch a freely licensed azan once, so azan works without adding a file. */
    private boolean azanFetching;
    private void ensureAzanVoice(){
        if(azanFetching||preferences.azanChimeOnly())return;
        boolean needMain=!AzanSound.has(this,AzanSound.DEFAULT)&&!AzanSound.hasAsset(this,AzanSound.ASSET_DEFAULT);
        boolean needFajr=!AzanSound.has(this,AzanSound.FAJR)&&!AzanSound.hasAsset(this,AzanSound.ASSET_FAJR)&&!preferences.azanFajrSame();
        if(!needMain&&!needFajr)return;
        azanFetching=true;AzanSound.Voice v=AzanSound.VOICES[0],f=AzanSound.FAJR_VOICE;
        work.execute(()->{boolean main=false,fajr=false;
            if(needMain)try{AzanSound.download(this,v,AzanSound.DEFAULT);main=true;}catch(Exception ignored){}
            if(needFajr)try{AzanSound.download(this,f,AzanSound.FAJR);fajr=true;}catch(Exception ignored){}
            boolean gotMain=main,gotFajr=fajr;handler.post(()->{azanFetching=false;if(isFinishing()||isDestroyed())return;
                if(gotMain){preferences.azanSoundName(AzanSound.DEFAULT,v.name());AzanEnvelope.prepare(this,AzanSound.DEFAULT);}
                if(gotFajr){preferences.azanSoundName(AzanSound.FAJR,f.name());AzanEnvelope.prepare(this,AzanSound.FAJR);}
                if(gotMain||gotFajr)refreshSettings();});});
    }
    private void useFajrVoice(){
        AzanSound.Voice f=AzanSound.FAJR_VOICE;toast("Memuat turun azan Subuh…");
        work.execute(()->{String error=null;try{AzanSound.download(this,f,AzanSound.FAJR);}catch(Exception e){error=e.getMessage()==null?"Muat turun gagal":e.getMessage();}
            String failure=error;handler.post(()->{if(isFinishing()||isDestroyed())return;if(failure!=null){toast(failure+". Semak internet dan cuba lagi.");return;}
                preferences.azanFajrSame(false);preferences.azanSoundName(AzanSound.FAJR,f.name());AzanEnvelope.prepare(this,AzanSound.FAJR);refreshSettings();toast("Azan Subuh: "+f.name()+".");});});
    }
    private void useVoice(AzanSound.Voice v){
        toast("Memuat turun suara azan "+v.name()+"…");
        work.execute(()->{String error=null;try{AzanSound.download(this,v,AzanSound.DEFAULT);}catch(Exception e){error=e.getMessage()==null?"Muat turun gagal":e.getMessage();}
            String failure=error;handler.post(()->{if(isFinishing()||isDestroyed())return;if(failure!=null){toast(failure+". Semak internet dan cuba lagi.");return;}
                preferences.azanChimeOnly(false);preferences.azanSoundName(AzanSound.DEFAULT,v.name());AzanEnvelope.prepare(this,AzanSound.DEFAULT);refreshSettings();toast("Suara azan: "+v.name()+".");});});
    }
    private void chooseSound(){
        List<String> options=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        String current=preferences.azanSoundName(AzanSound.DEFAULT);
        for(AzanSound.Voice v:AzanSound.VOICES){options.add((v.name().equals(current)&&AzanSound.has(this,AzanSound.DEFAULT)?"✓  ":"")+v.name()+"   ·   "+v.credit());actions.add(()->useVoice(v));}
        boolean fajrVoice=AzanSound.FAJR_VOICE.name().equals(preferences.azanSoundName(AzanSound.FAJR))&&AzanSound.has(this,AzanSound.FAJR);
        options.add((fajrVoice?"✓  ":"")+AzanSound.FAJR_VOICE.name()+" (dengan \"Assolatu khairum minan naum\")   ·   "+AzanSound.FAJR_VOICE.credit());actions.add(this::useFajrVoice);
        options.add(AzanSound.has(this,AzanSound.DEFAULT)?"Tukar fail azan…":"Pilih fail azan…");actions.add(()->pickAudio(REQUEST_AZAN));
        options.add(AzanSound.has(this,AzanSound.FAJR)?"Tukar fail azan Subuh…":"Pilih fail azan Subuh (pilihan)…");actions.add(()->pickAudio(REQUEST_AZAN_FAJR));
        if(AzanSound.has(this,AzanSound.FAJR)){options.add("Buang fail azan Subuh");actions.add(()->{AzanSound.clear(this,AzanSound.FAJR);preferences.azanSoundName(AzanSound.FAJR,"");preferences.azanFajrSame(true);toast("Subuh menggunakan fail azan biasa.");});}
        if(AzanSound.has(this,AzanSound.DEFAULT)){boolean bundled=AzanSound.hasAsset(this,AzanSound.ASSET_DEFAULT);options.add(bundled?"Guna azan terbina dalam APK":"Guna bunyi loceng asas");actions.add(()->{AzanSound.clear(this,AzanSound.DEFAULT);preferences.azanSoundName(AzanSound.DEFAULT,"");if(!bundled)preferences.azanChimeOnly(true);toast(bundled?"Azan terbina digunakan.":"Bunyi loceng asas digunakan.");});}
        new Sheet.Builder(this).setTitle("Suara azan").setItems(options.toArray(new String[0]),(d,which)->actions.get(which).run()).setNegativeButton("Tutup",null).show();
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
            String failure=error;handler.post(()->{if(isFinishing()||isDestroyed())return;if(failure!=null){toast(failure);return;}preferences.azanChimeOnly(false);if(AzanSound.FAJR.equals(kind))preferences.azanFajrSame(false);preferences.azanSoundName(kind,name);AzanEnvelope.prepare(this,kind);toast(AzanSound.FAJR.equals(kind)?"Azan Subuh disimpan.":"Fail azan disimpan. Pilih Uji azan untuk dengar.");});});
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
        new Sheet.Builder(this).setTitle("Waktu solat — pilih negeri").setItems(states,(d,which)->{if(which==states.length-1)showZoneCodeDialog();else showStateZones(MalaysiaZones.STATES[which]);}).setNegativeButton("Batal",null).show();
    }
    private void showStateZones(MalaysiaZones.State state){
        String[] items=new String[state.zones().length];String current=Prayers.snapshot(this).zone();int checked=-1;
        for(int i=0;i<items.length;i++){MalaysiaZones.Zone zone=state.zones()[i];items[i]=zone.code()+"  ·  "+zone.areas();if(zone.code().equals(current))checked=i;}
        new Sheet.Builder(this).setTitle(state.name()).setSingleChoiceItems(items,checked,(d,which)->{d.dismiss();applyZone(state.zones()[which].code(),null);}).setNegativeButton("Kembali",(d,w)->showZoneDialog()).show();
    }
    private void showZoneCodeDialog(){
        LinearLayout content=vertical();content.setPadding(dp(22),dp(8),dp(22),0);TextView note=text("Masukkan kod zon e-Solat untuk lokasi TV, contohnya SGR01 atau WLY01. Jadual disimpan untuk kegunaan luar talian.",14,MUTED);note.setLineSpacing(dp(3),1);content.addView(note);spacer(content,12);
        EditText zone=new EditText(this);zone.setSingleLine(true);zone.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);zone.setText(Prayers.snapshot(this).zone());zone.setHint("Kod zon JAKIM");zone.setTextColor(WHITE);content.addView(zone);
        Sheet dialog=new Sheet.Builder(this).setTitle("Waktu solat, di tempat anda").setView(content).setNegativeButton("Batal",null).setPositiveButton("Simpan zon",null).create();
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
        else if(request==REQUEST_APK)installApk(uri);
    }
    /** Which picture Home should show now: a scene for the time of day, a fixed one, custom, or none. */
    private String previewWall;private long previewWallUntil;
    private String wantedWallpaper(){
        if(previewWall!=null&&android.os.SystemClock.elapsedRealtime()<previewWallUntil)return previewWall;
        String mode=preferences.wallpaperMode();
        if(mode.equals(Wallpapers.CUSTOM)||mode.equals(Wallpapers.NONE))return mode;
        return HomeScene.forMode(mode,Prayers.days(this),System.currentTimeMillis());
    }
    private void loadWallpaper(){
        final int generation=++reloadGeneration;final String key=wantedWallpaper();final int version=Wallpapers.version;
        wallpaperKey=key;wallpaperVersion=version;final int day=Moon.today(this);moonDay=day;
        if(key.equals(Wallpapers.NONE)){backdrop.show(null,false);Glass.sharp=null;Glass.set(null);applyAccent(key,null);updateSky();return;}
        final String uri=preferences.wallpaperUri();
        work.execute(()->{Bitmap decoded=null;boolean customFailed=false;
            try{decoded=Moon.onto(decodeWallpaper(key,uri),key,day);}catch(Exception e){customFailed=key.equals(Wallpapers.CUSTOM);try{decoded=decodeWallpaper(HomeScene.at(Prayers.days(this),System.currentTimeMillis()),"");}catch(Exception ignored){}}
            Bitmap ready=decoded;boolean failed=customFailed;Bitmap frosted=Glass.blur(decoded);
            handler.post(()->{if(isFinishing()||isDestroyed()||generation!=reloadGeneration)return;backdrop.show(ready,key.equals(Wallpapers.CUSTOM)&&!failed);Glass.sharp=ready;Glass.set(frosted);applyAccent(failed?HomeScene.at(Prayers.days(this),System.currentTimeMillis()):key,frosted);updateSky();if(failed)toast("Gambar pilihan tidak dapat dibaca. Wallpaper asal digunakan.");});});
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
    private String matchAppLabel(){
        String pkg=preferences.matchApp();if(pkg.isEmpty())return "Tiada";
        for(AppsCatalog.App a:apps)if(a.pkg().equals(pkg))return a.name();return "Tiada (app dibuang)";
    }
    /** Any installed app; streaming apps people use for football are listed first. */
    private void chooseMatchApp(){
        List<AppsCatalog.App> list=new ArrayList<>(apps);
        list.sort((a,b)->{int ka=sportsRank(a.name()),kb=sportsRank(b.name());return ka!=kb?Integer.compare(ka,kb):a.name().compareToIgnoreCase(b.name());});
        String[] names=new String[list.size()+1];names[0]="Tiada";int at=0;
        for(int i=0;i<list.size();i++){names[i+1]=list.get(i).name();if(list.get(i).pkg().equals(preferences.matchApp()))at=i+1;}
        new Sheet.Builder(this).setTitle("Tonton perlawanan dengan").setSingleChoiceItems(names,at,(d,w)->{preferences.matchApp(w==0?"":list.get(w-1).pkg());d.dismiss();football.refresh();refreshSettings();}).setNegativeButton("Batal",null).show();
    }
    private static int sportsRank(String name){String n=name.toLowerCase(Locale.ROOT);return n.contains("astro")||n.contains("sooka")||n.contains("unifi")||n.contains("rtm")||n.contains("tonton")||n.contains("sport")?0:1;}
    /** What feeds Teruskan menonton on this TV: Watch Next, and each app's media session. */
    private void watchDiagnostics(){
        work.execute(()->{
            int watch=watchNext==null?0:watchNext.load().size();boolean media=MediaHistory.allowed(this);java.util.Map<String,String> seen=MediaHistory.seen(this);
            handler.post(()->{
                StringBuilder b=new StringBuilder();
                b.append("Watch Next (senarai rasmi Android): ").append(watch==0?"kosong":watch+" rancangan").append("\n");
                b.append("Akses sesi media: ").append(media?"ada":"tiada — sambung ADB Tools supaya Shelby+ boleh beri kebenaran").append("\n\n");
                if(seen.isEmpty())b.append("Belum ada app yang dikesan. Main satu video dalam app, kemudian kembali ke Home dan semak semula.");
                else{b.append("App yang dikesan:\n");for(java.util.Map.Entry<String,String> e:seen.entrySet()){String n=e.getKey();for(AppsCatalog.App a:apps)if(a.pkg().equals(n))n=a.name();b.append("• ").append(n).append("\n   ").append(e.getValue()).append("\n");}}
                new Sheet.Builder(this).setTitle("Semak Teruskan menonton").setMessage(b.toString()).setPositiveButton("OK",null).show();});});
    }
    /** Desktop comes with its own picture (Bilik Shelby+), unless the wallpaper was changed from the default; back to Gunung when leaving. */
    private void desktopWallpaper(String style){
        String mode=preferences.wallpaperMode();
        if("desktop".equals(style)&&HomeScene.GUNUNG.equals(mode)){preferences.wallpaperMode(HomeScene.BILIK);Wallpapers.version++;}
        else if(!"desktop".equals(style)&&HomeScene.BILIK.equals(mode)){preferences.wallpaperMode(HomeScene.GUNUNG);Wallpapers.version++;}
    }
    private void chooseWallpaper(){
        String mode=preferences.wallpaperMode();
        String[] labels={"Ikut waktu solat · Klasik","Ikut waktu solat · Malaysia","Bukit (pagi)","Gurun (petang)","Gunung & tasik (malam)","Hutan hujan berkabus","Sawah senja","Masjid senja","Pantai malam","Bandar malam","Bilik Shelby+ (malam hujan)","Gambar sendiri…","Latar gelap biasa"};
        String[] modes={Wallpapers.AUTO,Wallpapers.AUTO_MY,HomeScene.BUKIT,HomeScene.GURUN,HomeScene.GUNUNG,HomeScene.HUTAN,HomeScene.SAWAH,HomeScene.MASJID,HomeScene.PANTAI,HomeScene.BANDAR,HomeScene.BILIK,Wallpapers.CUSTOM,Wallpapers.NONE};
        int at=java.util.Arrays.asList(modes).indexOf(mode);
        new Sheet.Builder(this).setTitle("Wallpaper").setSingleChoiceItems(labels,at,(d,which)->{d.dismiss();
            if(modes[which].equals(Wallpapers.CUSTOM)&&!Wallpapers.customFile(this).isFile()&&preferences.wallpaperUri().isEmpty()){pickWallpaper();return;}
            if(modes[which].equals(Wallpapers.CUSTOM)){new Sheet.Builder(this).setTitle("Gambar sendiri").setItems(new String[]{"Guna gambar semasa","Pilih gambar lain (USB/storan)"},(d2,w2)->{if(w2==0){preferences.wallpaperMode(Wallpapers.CUSTOM);Wallpapers.version++;loadWallpaper();}else pickWallpaper();}).show();return;}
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
        new Sheet.Builder(this).setTitle("Kemas kini Shelby+ "+r.version()).setMessage("Fail akan dimuat turun dari GitHub, disemak (SHA-256 dan tandatangan sama seperti versi sekarang), kemudian Android akan minta pengesahan. Tetapan anda kekal.")
            .setPositiveButton("Pasang",(d,w)->Updater.install(this,r,this::toast)).setNegativeButton("Nanti",null).show();
    }
    private void openInputs(){
        TvInputManager manager=(TvInputManager)getSystemService(TV_INPUT_SERVICE);List<TvInputInfo> inputs=new ArrayList<>();List<String> labels=new ArrayList<>();
        if(manager!=null)try{for(TvInputInfo input:manager.getTvInputList())if(input.isPassthroughInput()){CharSequence loaded=input.loadCustomLabel(this);if(loaded==null||loaded.length()==0)loaded=input.loadLabel(this);String label=loaded==null?"Input TV":loaded.toString();inputs.add(input);labels.add(label);}}catch(RuntimeException ignored){}
        if(inputs.isEmpty()){inputSettings();return;}
        new Sheet.Builder(this).setTitle("Input TV").setItems(labels.toArray(new String[0]),(dialog,which)->{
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
        private int sky;
        Backdrop(Context c){super(c);setWillNotDraw(false);setClipChildren(false);}
        void sky(int argb){if(argb!=sky){sky=argb;invalidate();}}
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
            if((sky>>>24)!=0){paint.setShader(new LinearGradient(0,0,0,h,new int[]{sky,(sky&0x00FFFFFF)|((sky>>>24)*2/5<<24)},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);paint.setShader(null);} // the sky, strongest at the top
            paint.setShader(new LinearGradient(0,0,w,0,new int[]{0x730B0F12,0x000B0F12},new float[]{0,.55f},Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);
            paint.setShader(new LinearGradient(0,h*.55f,0,h,new int[]{0x000B0F12,0x990B0F12},null,Shader.TileMode.CLAMP));canvas.drawRect(0,h*.55f,w,h,paint);paint.setShader(null);
            if(t<1f)postInvalidateOnAnimation();else previous=null;
        }
    }
    /** Flat focusable surface: a faint fill at rest, a white ring and slight lift when focused. */
    private class Tile extends FrameLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final float radius;private Runnable focusAction;private float glare=.5f;
        boolean round,quiet,dimWhenIdle,outlined,badge,menu,bare;
        Tile(Context c,float radius){super(c);this.radius=radius;setWillNotDraw(false);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setClipChildren(true);setClipToOutline(true);
            setOutlineProvider(new android.view.ViewOutlineProvider(){@Override public void getOutline(View view,android.graphics.Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),round?view.getHeight()/2f:radius);}});
            setOnFocusChangeListener((v,focused)->{if(!quiet&&!menu){if(focused)glare=Parallax.glareX();Parallax.focus(this,focused,preferences.reducedMotion(),unit);}float to=focused&&!quiet&&!menu?(bare?1.12f:round?1.08f:1.06f):1f;if(!preferences.reducedMotion())animate().scaleX(to).scaleY(to).setDuration(150).start();else{setScaleX(to);setScaleY(to);}setTranslationZ(focused&&!quiet&&!menu&&!bare?dp(8):0);invalidate();if(focused&&focusAction!=null)focusAction.run();});}
        void setFocusAction(Runnable callback){focusAction=callback;}
        private float corner(){return round?getHeight()/2f:radius;}
        @Override protected void onDraw(Canvas canvas){
            int fill=menu||bare?(isFocused()?(menu?0x40FFFFFF:0x24FFFFFF):0):isFocused()?(quiet?0x1FFFFFFF:0x29FFFFFF):outlined?0x17FFFFFF:(round||quiet?0x00000000:0x14FFFFFF);
            if(fill!=0){paint.setStyle(Paint.Style.FILL);paint.setColor(fill);canvas.drawRoundRect(0,0,getWidth(),getHeight(),corner(),corner(),paint);}
            if(outlined&&!isFocused()){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,u(1)));paint.setColor(0x1FFFFFFF);float i=paint.getStrokeWidth()/2;canvas.drawRoundRect(i,i,getWidth()-i,getHeight()-i,corner(),corner(),paint);}
        }
        @Override protected void dispatchDraw(Canvas canvas){
            super.dispatchDraw(canvas);float r=corner();
            if(dimWhenIdle&&!isFocused()){paint.setStyle(Paint.Style.FILL);paint.setColor(0x47000000);canvas.drawRoundRect(0,0,getWidth(),getHeight(),r,r,paint);}
            if(badge){paint.setStyle(Paint.Style.FILL);paint.setColor(Accent.color);float br=Math.min(getWidth(),getHeight())*.13f;canvas.drawCircle(getWidth()-br*1.4f,br*1.4f,br,paint);}
            if(isFocused()&&!menu&&!quiet&&!preferences.reducedMotion()){ // tvOS glare, on the side the card leans to
                float w=getWidth(),h=getHeight();paint.setStyle(Paint.Style.FILL);
                paint.setShader(new android.graphics.RadialGradient(w*glare,-h*.15f,Math.max(w,h)*.85f,new int[]{0x40FFFFFF,0x00FFFFFF},null,android.graphics.Shader.TileMode.CLAMP));
                canvas.drawRoundRect(0,0,w,h,r,r,paint);paint.setShader(null);}
            if(isFocused()&&!menu&&!bare){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(quiet?1.5f:2.5f));paint.setColor(quiet?0xB3FFFFFF:WHITE);float inset=paint.getStrokeWidth()/2;canvas.drawRoundRect(inset,inset,getWidth()-inset,getHeight()-inset,r,r,paint);}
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
        private String label(){boolean empty=snapshot==null||snapshot.times()==null||snapshot.times().isEmpty();if(ramadanOn&&!empty)return "Waktu & doa Ramadan";return empty?(snapshot!=null&&!snapshot.zone().isEmpty()?"Kemas kini jadual":"Pilih zon waktu solat"):"Lihat waktu solat";}
        /** A pill button: clock glyph, label, chevron; white with dark text when focused, like tvOS. */
        @Override protected void onMeasure(int ws,int hs){paint.setTextSize(u(16));paint.setTypeface(face("sans-serif-medium"));int w=Math.round(paint.measureText(label())+u(16+18+10+14+18));setMeasuredDimension(resolveSize(w,ws),resolveSize(u(40),hs));}
        private String measured="";
        @Override protected void onDraw(Canvas canvas){
            String label=label();if(!label.equals(measured)){measured=label;post(this::requestLayout);}
            float w=getWidth(),h=getHeight(),r=h/2;boolean f=isFocused();
            paint.setStyle(Paint.Style.FILL);paint.setColor(f?0xF2FFFFFF:0x1FFFFFFF);canvas.drawRoundRect(0,0,w,h,r,r,paint);
            if(!f){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,u(1)));paint.setColor(0x33FFFFFF);canvas.drawRoundRect(.5f,.5f,w-.5f,h-.5f,r,r,paint);}
            int ink=f?INK:WHITE;float cx=u(16)+u(9),cy=h/2,cr=u(8);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1.4f,u(1.6f)));paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(ink);
            canvas.drawCircle(cx,cy,cr,paint);canvas.drawLine(cx,cy,cx,cy-cr*.55f,paint);canvas.drawLine(cx,cy,cx+cr*.45f,cy,paint);
            paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.LEFT);paint.setTextSize(u(16));paint.setTypeface(face("sans-serif-medium"));
            Paint.FontMetrics fm=paint.getFontMetrics();float tx=u(16+18+10);canvas.drawText(label,tx,cy-(fm.ascent+fm.descent)/2,paint);
            float ax=tx+paint.measureText(label)+u(10),as=u(4);paint.setStyle(Paint.Style.STROKE);canvas.drawLine(ax,cy-as,ax+as,cy,paint);canvas.drawLine(ax+as,cy,ax,cy+as,paint);paint.setStyle(Paint.Style.FILL);
        }
    }
    /**
     * A mosque silhouette with a soft dusk glow on the right of the prayer card, fading out toward the clock.
     * Drawn from simple shapes (original art); it stands on {@link #anchor}, the rule above the prayer times.
     */
    private final class MosqueArt extends View {
        View anchor;boolean ramadan;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        MosqueArt(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        /** Takes no room of its own: the card's size comes from its text, the art just fills it. */
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(resolveSize(0,w),resolveSize(0,h));}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
            float base=anchor!=null&&anchor.getParent() instanceof View?((View)anchor.getParent()).getTop()+anchor.getTop()-u(2):h;
            float r=u(24);Path clip=new Path();clip.addRoundRect(new RectF(0,0,w,h),r,r,Path.Direction.CW);c.save();c.clipPath(clip);
            float cx=w*.74f,size=Math.min(base*.86f,w*.25f);
            // Dusk glow behind the domes. (Opaque paint: the windows below leave a low alpha behind.)
            p.setColor(0xFF000000);p.setStyle(Paint.Style.FILL);p.setShader(new android.graphics.RadialGradient(cx,base-size*.42f,size*1.25f,ramadan?new int[]{0xB0F59E0B,0x5CB45309,0x00000000}:new int[]{0xB08E70E0,0x58684FC0,0x00000000},new float[]{0,.45f,1},android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,base,p);
            if(ramadan){ // a gold crescent over the mosque in Ramadan
                float mr=size*.17f,mx=cx+size*.66f,my=base-size*1.12f;p.setShader(null);Path moon=new Path();moon.addCircle(mx,my,mr,Path.Direction.CW);Path cut=new Path();cut.addCircle(mx+mr*.42f,my-mr*.22f,mr*.86f,Path.Direction.CW);moon.op(cut,Path.Op.DIFFERENCE);p.setColor(0xFFFDE68A);c.drawPath(moon,p);}
            // Silhouette: a horizontal gradient fill fades it in toward the right, away from the clock.
            p.setShader(new android.graphics.LinearGradient(w*.56f,0,w*.70f,0,0x00080A16,0xFF080A16,android.graphics.Shader.TileMode.CLAMP));p.setColor(0xFF000000);
            float dr=size*.26f,drum=size*.30f;
            // Prayer hall.
            c.drawRect(cx-size*.62f,base-drum*.82f,cx+size*.62f,base,p);
            // Main dome on a drum, with a finial and crescent.
            c.drawRect(cx-dr,base-drum*1.25f,cx+dr,base-drum*.7f,p);
            Path dome=new Path();float dy=base-drum*1.25f;dome.moveTo(cx-dr*1.04f,dy);dome.cubicTo(cx-dr*1.15f,dy-dr*1.05f,cx-dr*.25f,dy-dr*1.45f,cx,dy-dr*1.75f);dome.cubicTo(cx+dr*.25f,dy-dr*1.45f,cx+dr*1.15f,dy-dr*1.05f,cx+dr*1.04f,dy);dome.close();c.drawPath(dome,p);
            float tip=dy-dr*1.75f;c.drawRect(cx-u(1),tip-dr*.35f,cx+u(1),tip,p);
            Path cres=new Path();cres.addCircle(cx,tip-dr*.45f,dr*.13f,Path.Direction.CW);Path cut=new Path();cut.addCircle(cx+dr*.06f,tip-dr*.49f,dr*.11f,Path.Direction.CW);cres.op(cut,Path.Op.DIFFERENCE);c.drawPath(cres,p);
            // Two small domes on the wings.
            for(int sgn=-1;sgn<=1;sgn+=2){float sx=cx+sgn*size*.42f,sr=dr*.48f,sy=base-drum*.82f;
                Path d=new Path();d.moveTo(sx-sr,sy);d.cubicTo(sx-sr*1.1f,sy-sr*1.1f,sx-sr*.2f,sy-sr*1.4f,sx,sy-sr*1.7f);d.cubicTo(sx+sr*.2f,sy-sr*1.4f,sx+sr*1.1f,sy-sr*1.1f,sx+sr,sy);d.close();c.drawPath(d,p);}
            // Minarets either side.
            for(int sgn=-1;sgn<=1;sgn+=2){float mx=cx+sgn*size*.82f,mw=size*.045f,top=base-size*(sgn>0?1.02f:.86f);
                c.drawRect(mx-mw,top,mx+mw,base,p);c.drawRect(mx-mw*1.7f,top+size*.18f,mx+mw*1.7f,top+size*.2f+u(2),p);c.drawRect(mx-mw*1.5f,top-u(2),mx+mw*1.5f,top+u(1),p);
                Path cone=new Path();cone.moveTo(mx-mw*1.3f,top);cone.lineTo(mx,top-size*.14f);cone.lineTo(mx+mw*1.3f,top);cone.close();c.drawPath(cone,p);}
            c.restore();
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
        @Override protected void onDraw(Canvas canvas){float h=getHeight(),w=getWidth();paint.setColor(0x1AFFFFFF);canvas.drawRoundRect(0,0,w,h,h/2,h/2,paint);paint.setColor(Accent.color);canvas.drawRoundRect(0,0,Math.max(h,w*value),h,h/2,h/2,paint);}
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
