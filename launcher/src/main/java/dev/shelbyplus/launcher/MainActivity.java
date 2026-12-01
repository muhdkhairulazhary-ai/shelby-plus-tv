package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native TV home. Every visible app tile comes from the device's package manager. */
public final class MainActivity extends Activity {
    private static final int INK=Color.rgb(7,18,25), WHITE=Color.rgb(244,247,239), MUTED=Color.rgb(174,191,192), ACCENT=Color.rgb(208,245,144);
    private static final Locale MALAY=new Locale("ms","MY");
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private LauncherPreferences preferences;
    private Backdrop backdrop;
    private FrameLayout root;
    private LinearLayout home,dock;
    private HorizontalScrollView dockScroll;
    private TextView clock,meridiem,date,nextName,countdown,prayerEyebrow,footerHint,network;
    private FootballPanel football;
    private PrayerStrip prayerStrip;
    private final List<AppsCatalog.App> apps=new ArrayList<>();
    private final List<View> dockViews=new ArrayList<>();
    private List<AppsCatalog.App> dockApps=new ArrayList<>();
    private View appGrid,lastDockFocus,settingsButton,allAppsButton,inputsButton;
    private boolean compact,resumed,loading;
    private int reloadGeneration;
    private long nextDataRefresh;
    private Bitmap wallpaper;
    private final BroadcastReceiver packageChanges=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){loadApps();}};
    private final Runnable tick=new Runnable(){@Override public void run(){updateClockAndPrayer();if(android.os.SystemClock.elapsedRealtime()>=nextDataRefresh){nextDataRefresh=android.os.SystemClock.elapsedRealtime()+60_000;Prayers.ensureFresh(MainActivity.this,MainActivity.this::updateClockAndPrayer);football.refresh();}if(resumed)handler.postDelayed(this,1000);}};

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        preferences=new LauncherPreferences(this);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        compact=getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<620;
        buildHome();loadWallpaper();loadApps();
        IntentFilter filter=new IntentFilter();filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addDataScheme("package");
        if(android.os.Build.VERSION.SDK_INT>=33)registerReceiver(packageChanges,filter,Context.RECEIVER_EXPORTED);else registerReceiver(packageChanges,filter);
    }
    @Override protected void onResume(){super.onResume();resumed=true;handler.removeCallbacks(tick);handler.post(tick);Prayers.ensureFresh(this,this::updateClockAndPrayer);football.refresh();}
    @Override protected void onPause(){resumed=false;handler.removeCallbacks(tick);super.onPause();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);if(appGrid!=null)closeGrid();if(!dockViews.isEmpty())dockViews.get(Math.min(1,dockViews.size()-1)).requestFocus();}
    @Override public void onBackPressed(){if(appGrid!=null)closeGrid();else if(!dockViews.isEmpty())dockViews.get(0).requestFocus();}
    @Override public boolean onKeyDown(int code,KeyEvent event){if(code==KeyEvent.KEYCODE_MENU){showSettings();return true;}return super.onKeyDown(code,event);}
    @Override protected void onDestroy(){resumed=false;handler.removeCallbacksAndMessages(null);unregisterReceiver(packageChanges);work.shutdownNow();football.close();super.onDestroy();}

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color){TextView view=new TextView(this);view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setFontFeatureSettings("tnum");view.setIncludeFontPadding(false);return view;}
    private TextView label(String value){TextView v=text(value,10,MUTED);v.setLetterSpacing(.19f);v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;}
    private LinearLayout vertical(){LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);return layout;}
    private LinearLayout horizontal(){LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.HORIZONTAL);layout.setGravity(Gravity.CENTER_VERTICAL);return layout;}
    private void spacer(LinearLayout box,int height){box.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height)));}

    private void buildHome(){
        backdrop=new Backdrop(this);root=backdrop;setContentView(root);
        home=vertical();home.setPadding(dp(compact?42:56),dp(compact?20:30),dp(compact?42:56),dp(compact?14:22));home.setClipChildren(false);root.addView(home,new FrameLayout.LayoutParams(-1,-1));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->applySafeArea(r-l,b-t));
        LinearLayout top=horizontal();top.setClipChildren(false);home.addView(top,new LinearLayout.LayoutParams(-1,dp(compact?34:42)));
        LinearLayout wordmark=horizontal();TextView name=text("SHELBY",17,WHITE);name.setLetterSpacing(.20f);name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));wordmark.addView(name);
        TextView plus=text("+",25,ACCENT);LinearLayout.LayoutParams plusParams=new LinearLayout.LayoutParams(-2,-2);plusParams.leftMargin=dp(3);plusParams.bottomMargin=dp(2);wordmark.addView(plus,plusParams);top.addView(wordmark);
        TextView edition=label("  /  HOME");LinearLayout.LayoutParams editionParams=new LinearLayout.LayoutParams(0,-2,1);editionParams.leftMargin=dp(18);top.addView(edition,editionParams);
        network=label("W I - F I");network.setLetterSpacing(.10f);LinearLayout.LayoutParams networkParams=new LinearLayout.LayoutParams(-2,-2);networkParams.rightMargin=dp(20);top.addView(network,networkParams);
        inputsButton=iconButton("inputs","Input TV",this::openInputs);top.addView(inputsButton);
        allAppsButton=iconButton("grid","Semua aplikasi",this::showGrid);top.addView(allAppsButton);
        settingsButton=iconButton("settings","Tetapan Shelby",this::showSettings);top.addView(settingsButton);

        LinearLayout hero=horizontal();hero.setClipChildren(false);LinearLayout.LayoutParams heroParams=new LinearLayout.LayoutParams(-1,0,1);heroParams.topMargin=dp(5);heroParams.bottomMargin=dp(compact?9:18);home.addView(hero,heroParams);
        LinearLayout left=vertical();left.setGravity(Gravity.CENTER_VERTICAL);hero.addView(left,new LinearLayout.LayoutParams(0,-1,1.4f));
        LinearLayout clockLine=horizontal();clockLine.setGravity(Gravity.BOTTOM);clock=text("—:—",compact?58:78,WHITE);clock.setLetterSpacing(-.065f);clock.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));clockLine.addView(clock);
        meridiem=text("",compact?15:19,WHITE);LinearLayout.LayoutParams amParams=new LinearLayout.LayoutParams(-2,-2);amParams.leftMargin=dp(10);amParams.bottomMargin=dp(compact?7:9);clockLine.addView(meridiem,amParams);left.addView(clockLine);
        spacer(left,compact?6:10);date=text("",compact?12:14,MUTED);date.setMaxLines(1);left.addView(date);spacer(left,compact?13:22);
        prayerEyebrow=label("SOLAT SETERUSNYA");left.addView(prayerEyebrow);spacer(left,compact?5:7);
        LinearLayout nextLine=horizontal();nextName=text("Pilih zon waktu solat",compact?20:28,WHITE);nextName.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));nextLine.addView(nextName);
        countdown=text("",compact?23:31,ACCENT);countdown.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));countdown.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams countParams=new LinearLayout.LayoutParams(-2,-2);countParams.leftMargin=dp(15);nextLine.addView(countdown,countParams);left.addView(nextLine);

        LinearLayout right=vertical();right.setGravity(Gravity.CENTER_VERTICAL);right.setPadding(dp(24),0,0,0);right.setClipChildren(false);hero.addView(right,new LinearLayout.LayoutParams(0,-1,1));
        football=new FootballPanel(this,compact);right.addView(football.homeView(),new LinearLayout.LayoutParams(-1,-1));

        prayerStrip=new PrayerStrip(this);prayerStrip.setId(View.generateViewId());prayerStrip.setFocusable(true);prayerStrip.setContentDescription("Waktu solat. Tekan OK untuk memilih zon.");prayerStrip.setOnClickListener(v->showZoneDialog());home.addView(prayerStrip,new LinearLayout.LayoutParams(-1,dp(compact?66:82)));
        LinearLayout section=horizontal();section.setClipChildren(false);home.addView(section,new LinearLayout.LayoutParams(-1,dp(compact?34:44)));
        TextView heading=text("Aplikasi anda",compact?14:16,WHITE);heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));section.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView openAll=text("Semua aplikasi   ›",compact?11:12,MUTED);openAll.setPadding(dp(12),dp(8),dp(8),dp(8));openAll.setOnClickListener(v->showGrid());section.addView(openAll);
        dockScroll=new HorizontalScrollView(this);dockScroll.setHorizontalScrollBarEnabled(false);dockScroll.setFillViewport(false);dockScroll.setFocusable(false);dockScroll.setClipToPadding(false);
        dockScroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->v.setClipBounds(new android.graphics.Rect(0,0,r-l,b-t)));
        dock=horizontal();dock.setPadding(dp(7),dp(7),dp(7),dp(7));dock.setClipChildren(false);dock.setClipToPadding(false);
        dockScroll.addView(dock,new HorizontalScrollView.LayoutParams(-2,-1));home.addView(dockScroll,new LinearLayout.LayoutParams(-1,dp(compact?104:132)));
        LinearLayout footer=horizontal();LinearLayout.LayoutParams footParams=new LinearLayout.LayoutParams(-1,dp(compact?20:28));footParams.topMargin=dp(6);home.addView(footer,footParams);
        footerHint=text("↓  Semua aplikasi     ·     Tahan OK untuk susun",compact?9:10,MUTED);footerHint.setMaxLines(1);footerHint.setEllipsize(android.text.TextUtils.TruncateAt.END);footer.addView(footerHint,new LinearLayout.LayoutParams(0,-2,1));TextView version=label("SHELBY+  /  0.3.1");version.setTextSize(compact?8:9);footer.addView(version);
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
            int padding=dp(7),left=card.getLeft()-padding,right=card.getRight()+padding;
            int current=dockScroll.getScrollX(),width=dockScroll.getWidth(),target=current;
            if(left<current)target=left;else if(right>current+width)target=right-width;
            target=Math.max(0,Math.min(target,Math.max(0,dock.getWidth()-width)));
            if(preferences.reducedMotion())dockScroll.scrollTo(target,0);else dockScroll.smoothScrollTo(target,0);
        });
    }
    private View iconButton(String icon,String description,Runnable action){
        GlassCard button=new GlassCard(this,dp(15));button.setContentDescription(description);Glyph glyph=new Glyph(this,icon);button.addView(glyph,new FrameLayout.LayoutParams(dp(20),dp(20),Gravity.CENTER));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(compact?36:42),dp(compact?32:38));p.leftMargin=dp(8);button.setLayoutParams(p);button.setOnClickListener(v->action.run());button.setFocusAction(()->setHero(null,description,icon.equals("settings")?"Wallpaper, jam dan waktu solat":icon.equals("grid")?"Terokai aplikasi TV anda":"Tekan OK untuk teruskan"));button.setId(View.generateViewId());return button;
    }
    private void setTextChanged(TextView view,CharSequence value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private void updateClockAndPrayer(){
        if(clock==null)return;
        ZonedDateTime now=ZonedDateTime.now(PrayerTimes.ZONE);setTextChanged(clock,now.format(DateTimeFormatter.ofPattern(preferences.clock24()?"HH:mm":"h:mm",Locale.ROOT)));setTextChanged(meridiem,preferences.clock24()?"":now.format(DateTimeFormatter.ofPattern("a",Locale.ENGLISH)));
        String dateText=now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy",MALAY));
        Prayers.Snapshot snapshot=Prayers.snapshot(this);if(snapshot.hijriLabel()!=null&&!snapshot.hijriLabel().isEmpty())dateText+="   ·   "+snapshot.hijriLabel();setTextChanged(date,dateText);
        boolean ready=snapshot.nextEpochMillis()>0&&snapshot.times()!=null&&!snapshot.times().isEmpty();
        if(ready){
            setTextChanged(prayerEyebrow,"SOLAT SETERUSNYA  /  "+snapshot.zone());setTextChanged(nextName,snapshot.nextLabel());
            long seconds=Math.max(0,(snapshot.nextEpochMillis()-System.currentTimeMillis())/1000);String value=String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60);setTextChanged(countdown,value);
        }else{boolean hasToday=snapshot.times()!=null&&!snapshot.times().isEmpty();setTextChanged(prayerEyebrow,hasToday?"SOLAT SETERUSNYA  /  "+snapshot.zone():"WAKTU SOLAT MALAYSIA");setTextChanged(nextName,snapshot.zone().isEmpty()?"Pilih zon waktu solat":hasToday?"Waktu seterusnya belum tersedia":"Jadual belum tersedia");setTextChanged(countdown,"");}
        prayerStrip.snapshot=snapshot;prayerStrip.invalidate();
        ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);NetworkCapabilities capabilities=cm.getNetworkCapabilities(cm.getActiveNetwork());
        String status=capabilities==null?"LUAR TALIAN":capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"ETHERNET":capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"WI-FI":"RANGKAIAN";setTextChanged(network,status);
    }

    private void loadApps(){
        if(loading)return;loading=true;
        work.execute(()->{List<AppsCatalog.App> loaded=AppsCatalog.load(this);handler.post(()->{if(isFinishing()||isDestroyed())return;loading=false;apps.clear();apps.addAll(loaded);drawDock();if(appGrid!=null){closeGrid();showGrid();}});});
    }
    private void drawDock(){
        if(dock==null)return;
        View previous=getCurrentFocus();boolean restoreDockFocus=previous==null||previous.getParent()==dock;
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
    private void addDock(View card){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(compact?160:210),-1);if(!dockViews.isEmpty())p.leftMargin=dp(10);dock.addView(card,p);dockViews.add(card);}
    private GlassCard shortcut(String icon,String title,String subtitle,Runnable action){
        GlassCard card=new GlassCard(this,dp(15));LinearLayout content=vertical();content.setGravity(Gravity.CENTER);Glyph glyph=new Glyph(this,icon);content.addView(glyph,new LinearLayout.LayoutParams(dp(compact?23:28),dp(compact?23:28)));spacer(content,8);TextView t=text(title,compact?12:14,WHITE);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setGravity(Gravity.CENTER);content.addView(t);spacer(content,4);TextView sub=text(subtitle,compact?9:10,MUTED);sub.setGravity(Gravity.CENTER);content.addView(sub);card.addView(content,new FrameLayout.LayoutParams(-1,-1));card.setContentDescription(title);card.setOnClickListener(v->action.run());card.setFocusAction(()->setHero(null,title,subtitle));return card;
    }
    private View appTile(AppsCatalog.App app,boolean grid){
        GlassCard card=new GlassCard(this,dp(15));card.setTag(app.pkg());card.setContentDescription(app.name());
        if(!grid&&app.banner()!=null){ImageView art=new ImageView(this);art.setImageBitmap(app.banner());art.setScaleType(ImageView.ScaleType.CENTER_CROP);card.addView(art,new FrameLayout.LayoutParams(-1,-1));View shade=new View(this);shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xB0071219}));card.addView(shade,new FrameLayout.LayoutParams(-1,-1));}
        else{
            ImageView icon=new ImageView(this);icon.setImageBitmap(app.icon());icon.setScaleType(ImageView.ScaleType.FIT_CENTER);FrameLayout.LayoutParams iconParams=new FrameLayout.LayoutParams(dp(grid?42:compact?36:50),dp(grid?42:compact?36:50),Gravity.CENTER_HORIZONTAL|Gravity.TOP);iconParams.topMargin=dp(grid?16:compact?12:18);card.addView(icon,iconParams);
        }
        TextView name=text(app.name(),grid?12:compact?11:13,WHITE);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);name.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));name.setShadowLayer(dp(3),0,dp(1),0xCC000000);FrameLayout.LayoutParams nameParams=new FrameLayout.LayoutParams(-1,dp(24),Gravity.BOTTOM);nameParams.leftMargin=dp(9);nameParams.rightMargin=dp(9);nameParams.bottomMargin=dp(8);card.addView(name,nameParams);
        card.setOnClickListener(v->{lastDockFocus=card;if(!AppsCatalog.launch(this,app.pkg()))toast("Aplikasi ini tidak dapat dibuka. Cuba semula dari tetapan TV.");});
        card.setOnLongClickListener(v->{appOptions(app);return true;});card.setFocusAction(()->setHero(app,app.name(),"Tekan OK untuk buka"));return card;
    }
    private void setHero(AppsCatalog.App app,String name,String hint){
        if(footerHint!=null){View focused=getCurrentFocus();int index=dockViews.indexOf(focused);String count=index>=0?"  ·  "+(index+1)+"/"+dockViews.size():"";setTextChanged(footerHint,name+count+"  ·  ← → Aplikasi  ·  ↓ Semua aplikasi");}
    }

    private void showGrid(){
        if(appGrid!=null)return;lastDockFocus=getCurrentFocus();
        home.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout panel=vertical();panel.setPadding(home.getPaddingLeft(),home.getPaddingTop(),home.getPaddingRight(),home.getPaddingBottom());panel.setBackgroundColor(0xF5071219);panel.setClipChildren(false);
        LinearLayout heading=horizontal();TextView title=text("Semua aplikasi",28,WHITE);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));View close=iconButton("back","Kembali ke Home",this::closeGrid);heading.addView(close);panel.addView(heading,new LinearLayout.LayoutParams(-1,dp(48)));TextView tip=text("Tahan OK pada aplikasi untuk pin ke Pilihan anda.",12,MUTED);panel.addView(tip);spacer(panel,18);
        ScrollView scroll=new ScrollView(this);scroll.setClipChildren(false);scroll.setFillViewport(true);panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(5);grid.setClipChildren(false);grid.setPadding(dp(4),dp(4),dp(4),dp(12));scroll.addView(grid,new ScrollView.LayoutParams(-1,-2));
        List<View> tiles=new ArrayList<>();int width=(root.getWidth()-home.getPaddingLeft()-home.getPaddingRight()-dp(8))/5;
        for(AppsCatalog.App app:apps){View tile=appTile(app,true);GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=width-dp(10);p.height=dp(compact?98:116);p.setMargins(dp(5),dp(5),dp(5),dp(5));grid.addView(tile,p);tiles.add(tile);}
        for(int i=0;i<tiles.size();i++){View tile=tiles.get(i);int col=i%5;tile.setNextFocusLeftId(tiles.get(col==0?i:i-1).getId());tile.setNextFocusRightId(tiles.get(col==4||i+1>=tiles.size()?i:i+1).getId());tile.setNextFocusUpId(i>=5?tiles.get(i-5).getId():close.getId());int nextRow=(i/5+1)*5;tile.setNextFocusDownId(tiles.get(nextRow>=tiles.size()?i:Math.min(i+5,tiles.size()-1)).getId());}
        if(!tiles.isEmpty())close.setNextFocusDownId(tiles.get(0).getId());
        if(tiles.isEmpty()){TextView empty=text("Belum ada aplikasi TV yang boleh dibuka. Pasang aplikasi melalui Play Store pada TV anda.",18,MUTED);grid.addView(empty);}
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

    private void showSettings(){
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout box=vertical();box.setPadding(dp(28),dp(28),dp(28),dp(20));box.setBackgroundColor(0xFA0D1B23);
        TextView eyebrow=label("SHELBY+ LAUNCHER");box.addView(eyebrow);spacer(box,12);TextView title=text("Jadikan ruang ini anda.",25,WHITE);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));box.addView(title);spacer(box,20);
        addSetting(box,"Zon waktu solat",Prayers.snapshot(this).zone().isEmpty()?"Belum dipilih":Prayers.snapshot(this).zone(),()->{dialog.dismiss();showZoneDialog();});
        addSetting(box,"Ruang tepi skrin",preferences.screenMargin()+"% — tambah jika paparan terpotong",()->{dialog.dismiss();new AlertDialog.Builder(this).setTitle("Ruang tepi skrin").setSingleChoiceItems(new String[]{"3% — lebih luas","5% — biasa","7% — lebih ruang tepi"},preferences.screenMargin()==3?0:preferences.screenMargin()==5?1:2,(choice,which)->{preferences.screenMargin(new int[]{3,5,7}[which]);applySafeArea(root.getWidth(),root.getHeight());choice.dismiss();}).setNegativeButton("Batal",null).show();});
        addSetting(box,"Jam 24 jam",preferences.clock24()?"Aktif":"Format 12 jam",()->{preferences.toggle("clock24");updateClockAndPrayer();dialog.dismiss();showSettings();});
        addSetting(box,"Wallpaper",preferences.wallpaper()?"Aktif":"Latar minimal",()->{preferences.toggle("wallpaper");backdrop.invalidate();dialog.dismiss();showSettings();});
        addSetting(box,"Pilih gambar sendiri","Daripada storan atau USB",()->{dialog.dismiss();pickWallpaper();});
        addSetting(box,"Gerakan ringkas",preferences.reducedMotion()?"Aktif":"Animasi lembut",()->{preferences.toggle("reducedMotion");dialog.dismiss();showSettings();});
        addSetting(box,"Tetapan TV","Rangkaian, audio dan peranti",()->{dialog.dismiss();safeIntent(new Intent(Settings.ACTION_SETTINGS),"Tetapan TV tidak tersedia");});
        spacer(box,14);TextView footer=text("Shelby+ Launcher  ·  0.3.1",11,MUTED);footer.setLineSpacing(dp(3),1);box.addView(footer);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);dialog.setContentView(scroll);Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=.62f;window.setAttributes(params);window.setGravity(Gravity.RIGHT);window.setLayout(dp(compact?370:420),-1);}dialog.show();if(window!=null)window.setLayout(dp(compact?370:420),-1);
    }
    private void addSetting(LinearLayout box,String title,String subtitle,Runnable action){
        GlassCard row=new GlassCard(this,dp(12));LinearLayout lines=vertical();lines.setPadding(dp(16),dp(12),dp(16),dp(12));TextView heading=text(title,15,WHITE);lines.addView(heading);spacer(lines,4);lines.addView(text(subtitle,11,MUTED));row.addView(lines);row.setOnClickListener(v->action.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);box.addView(row,p);
    }
    private void showZoneDialog(){
        LinearLayout content=vertical();content.setPadding(dp(22),dp(8),dp(22),0);TextView note=text("Masukkan kod zon e-Solat untuk lokasi TV, contohnya SGR01 atau WLY01. Jadual disimpan untuk kegunaan luar talian.",14,MUTED);note.setLineSpacing(dp(3),1);content.addView(note);spacer(content,12);
        EditText zone=new EditText(this);zone.setSingleLine(true);zone.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);zone.setText(Prayers.snapshot(this).zone());zone.setHint("Kod zon JAKIM");zone.setTextColor(WHITE);content.addView(zone);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Waktu solat, di tempat anda").setView(content).setNegativeButton("Batal",null).setPositiveButton("Simpan zon",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String code=zone.getText().toString().trim().toUpperCase(Locale.ROOT);if(code.isEmpty()){zone.setError("Masukkan kod zon");return;}dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Mengambil jadual…");Prayers.setZone(this,code,()->{if(isFinishing()||isDestroyed())return;Prayers.Snapshot snapshot=Prayers.snapshot(this);dialog.dismiss();updateClockAndPrayer();toast(snapshot.error().isEmpty()?"Jadual waktu solat dikemas kini":snapshot.error());} );}));dialog.show();
    }
    private void pickWallpaper(){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(picker.resolveActivity(getPackageManager())==null){toast("TV ini tiada pemilih fail gambar. Wallpaper asal masih tersedia.");return;}try{startActivityForResult(picker,71);}catch(RuntimeException e){toast("Pemilih gambar tidak dapat dibuka pada TV ini.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==71&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri uri=data.getData();try{if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(RuntimeException ignored){}preferences.wallpaperUri(uri.toString());loadWallpaper();}}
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

    private final class Backdrop extends FrameLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Backdrop(Context c){super(c);setWillNotDraw(false);setClipChildren(false);}
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight();canvas.drawColor(INK);
            if(preferences.wallpaper()&&wallpaper!=null){float scale=Math.max((float)w/wallpaper.getWidth(),(float)h/wallpaper.getHeight());float bw=wallpaper.getWidth()*scale,bh=wallpaper.getHeight()*scale;canvas.drawBitmap(wallpaper,null,new RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2),paint);}
            else{paint.setShader(new RadialGradient(w*.77f,h*.3f,w*.8f,new int[]{0xFF24494D,0xFF071219},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);}
            paint.setShader(new LinearGradient(0,0,w,0,new int[]{0xB8071219,0x87071219,0x29071219},new float[]{0,.45f,1},Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);
            paint.setShader(new LinearGradient(0,0,0,h,new int[]{0x3D071219,0x05071219,0xDD071219},new float[]{0,.43f,1},Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
        }
    }
    private class GlassCard extends FrameLayout {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final float radius;private Runnable focusAction;
        GlassCard(Context c,float radius){super(c);this.radius=radius;setWillNotDraw(false);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setClipChildren(true);setClipToOutline(true);setOutlineProvider(new android.view.ViewOutlineProvider(){@Override public void getOutline(View view,android.graphics.Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),radius);}});setOnFocusChangeListener((v,focused)->{if(!preferences.reducedMotion())animate().scaleX(focused?1.035f:1).scaleY(focused?1.035f:1).setDuration(145).start();else{setScaleX(1);setScaleY(1);}setTranslationZ(focused?dp(7):0);invalidate();if(focused){if(focusAction!=null)focusAction.run();if(getParent()==dock)revealDockCard(this);}});}
        void setFocusAction(Runnable callback){focusAction=callback;}
        @Override protected void onDraw(Canvas canvas){paint.setStyle(Paint.Style.FILL);paint.setColor(isFocused()?0xDA263C38:0xB5203035);canvas.drawRoundRect(dp(1),dp(1),getWidth()-dp(1),getHeight()-dp(1),radius,radius,paint);}
        @Override protected void dispatchDraw(Canvas canvas){super.dispatchDraw(canvas);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(isFocused()?2:1));paint.setColor(isFocused()?ACCENT:0x427F999E);float inset=dp(isFocused()?1.5f:.75f);canvas.drawRoundRect(inset,inset,getWidth()-inset,getHeight()-inset,radius,radius,paint);paint.setStyle(Paint.Style.FILL);}
    }
    private final class PrayerStrip extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);Prayers.Snapshot snapshot;
        PrayerStrip(Context c){super(c);setOnFocusChangeListener((v,focused)->{invalidate();if(focused)setHero(null,"Waktu solat","Zon anda. Jadual e-Solat JAKIM.");});}
        @Override protected void onDraw(Canvas canvas){
            float w=getWidth(),h=getHeight(),r=dp(14);paint.setColor(0x9B11252C);canvas.drawRoundRect(0,0,w,h,r,r,paint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(isFocused()?2:1));paint.setColor(isFocused()?ACCENT:0x387D979D);canvas.drawRoundRect(dp(1),dp(1),w-dp(1),h-dp(1),r,r,paint);paint.setStyle(Paint.Style.FILL);
            if(snapshot==null||snapshot.times()==null||snapshot.times().isEmpty()){
                paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setColor(WHITE);paint.setTextSize(dp(compact?13:15));paint.setTextAlign(Paint.Align.LEFT);canvas.drawText("Waktu solat, mengikut tempat anda.",dp(22),h*.43f,paint);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setColor(MUTED);paint.setTextSize(dp(compact?10:11));canvas.drawText("Pilih zon JAKIM untuk paparan jadual dan kiraan seterusnya.",dp(22),h*.71f,paint);paint.setColor(ACCENT);paint.setTextAlign(Paint.Align.RIGHT);paint.setTextSize(dp(compact?11:12));canvas.drawText("Pilih zon   ›",w-dp(23),h*.58f,paint);return;
            }
            int count=snapshot.times().size();float column=w/count,y=dp(compact?15:18);paint.setStrokeWidth(dp(1));paint.setColor(0x4C7B969C);canvas.drawLine(column/2,y,w-column/2,y,paint);
            for(int i=0;i<count;i++){
                Prayers.Time t=snapshot.times().get(i);float x=column*(i+.5f);boolean next=t.epochMillis()==snapshot.nextEpochMillis();boolean passed=t.epochMillis()<=System.currentTimeMillis();
                paint.setColor(next?ACCENT:passed?0xFFB8CACC:0xFF52767E);if(next){paint.setColor(0x33D0F590);canvas.drawCircle(x,y,dp(7),paint);paint.setColor(ACCENT);}canvas.drawCircle(x,y,dp(next?3.6f:2.6f),paint);
                paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextSize(dp(compact?10:11));paint.setColor(next?ACCENT:MUTED);canvas.drawText(t.label(),x,y+dp(compact?19:23),paint);paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setTextSize(dp(compact?12:14));paint.setColor(next?ACCENT:WHITE);canvas.drawText(t.display(),x,y+dp(compact?36:43),paint);
            }
        }
    }
    private final class Glyph extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final String kind;
        Glyph(Context c,String kind){super(c);this.kind=kind;}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float scale=Math.min(getWidth(),getHeight())/24f;canvas.save();canvas.translate((getWidth()-24*scale)/2,(getHeight()-24*scale)/2);canvas.scale(scale,scale);paint.setColor(WHITE);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.6f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            if(kind.equals("grid")){for(int x:new int[]{3,14})for(int y:new int[]{3,14})canvas.drawRoundRect(x,y,x+7,y+7,1.5f,1.5f,paint);}
            else if(kind.equals("inputs")){canvas.drawRoundRect(2,4,22,18,2,2,paint);canvas.drawLine(8,22,16,22,paint);canvas.drawLine(12,18,12,22,paint);canvas.drawLine(7,11,17,11,paint);canvas.drawLine(13,7,17,11,paint);canvas.drawLine(17,11,13,15,paint);}
            else if(kind.equals("back")){canvas.drawLine(18,12,5,12,paint);canvas.drawLine(5,12,11,6,paint);canvas.drawLine(5,12,11,18,paint);}
            else{canvas.drawCircle(12,12,7,paint);canvas.drawCircle(12,12,2.6f,paint);for(int i=0;i<8;i++){double angle=i*Math.PI/4;canvas.drawLine(12+(float)Math.cos(angle)*8,12+(float)Math.sin(angle)*8,12+(float)Math.cos(angle)*10,12+(float)Math.sin(angle)*10,paint);}}
            canvas.restore();
        }
    }
}
