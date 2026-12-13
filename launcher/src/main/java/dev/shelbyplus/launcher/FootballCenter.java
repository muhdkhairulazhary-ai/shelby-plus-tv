package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Pusat Bola: seven competitions in one full-screen panel, each with fixtures (Jadual), results (Keputusan) and
 * the table (Kedudukan). Chips and tabs follow focus, like tvOS. ESPN for the European leagues, TheSportsDB for
 * Liga Super (the same sources as the Home row). Fetched only while open; nothing is invented.
 */
final class FootballCenter {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF8F9A9C,DIM=0xFF6F7A7C,INK=0xFF0B0E10;
    private static final String[] TABS={"Jadual","Keputusan","Kedudukan"};
    private final Activity activity;private final float unit;
    private final FootballRepository repository;private final FootballLogos logos;private final LauncherPreferences preferences;
    private final Runnable refreshMalaysia;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newFixedThreadPool(4),outer=Executors.newSingleThreadExecutor();
    private final Map<FootballCenterData.League,Entry> cache=new EnumMap<>(FootballCenterData.League.class);
    private Dialog dialog;private Runnable onClosed;
    private FootballCenterData.League league=FootballCenterData.League.EPL;private int tab=1;
    private final List<TextView> chips=new ArrayList<>(),segments=new ArrayList<>();
    private LinearLayout content;private ScrollView scroll;private TextView status,meta;
    private long malaysiaSeen=-1;private boolean closed;
    private final Runnable tick=new Runnable(){@Override public void run(){if(dialog==null)return;Entry e=entry(league);if(stale(e))fetch(league);paintStatus();main.postDelayed(this,30_000);}};

    /** What we have for one competition. */
    private static final class Entry {
        List<FootballData.Match> matches=Collections.emptyList();List<FootballCenterData.Table> tables=Collections.emptyList();
        long fetchedAt;String error="",tableError="";boolean loading;
    }

    FootballCenter(Activity activity,float unit,FootballRepository repository,FootballLogos logos,LauncherPreferences preferences,Runnable refreshMalaysia){
        this.activity=activity;this.unit=unit;this.repository=repository;this.logos=logos;this.preferences=preferences;this.refreshMalaysia=refreshMalaysia;
    }
    private int u(float v){return Math.round(v*unit);}
    boolean showing(){return dialog!=null&&dialog.isShowing();}

    void open(FootballCenterData.League start,Runnable onClosed){
        if(closed||activity.isFinishing())return;
        this.onClosed=onClosed;league=start;
        Entry e=entry(league);
        tab=FootballCenterData.startOnResults(matches(league),System.currentTimeMillis())?1:0;
        build();
        if(stale(e))fetch(league);
        main.removeCallbacks(tick);main.postDelayed(tick,30_000);
    }
    void close(){closed=true;main.removeCallbacksAndMessages(null);if(dialog!=null)dialog.dismiss();outer.shutdownNow();io.shutdownNow();}

    /** The Home panel calls this whenever its data (or a crest) changes. */
    void panelChanged(){
        if(!showing())return;
        if(league==FootballCenterData.League.MALAYSIA){FootballData.Snapshot s=repository.snapshot(FootballData.League.MALAYSIA);long key=s.fetchedAt()*2+(s.loading()?1:0);if(key!=malaysiaSeen){malaysiaSeen=key;render(true);return;}}
        invalidateAll(content);
    }

    // ---------------- data ----------------
    private Entry entry(FootballCenterData.League l){return cache.computeIfAbsent(l,k->new Entry());}
    private List<FootballData.Match> matches(FootballCenterData.League l){
        if(l==FootballCenterData.League.MALAYSIA)return repository.snapshot(FootballData.League.MALAYSIA).matches();
        return entry(l).matches;
    }
    private long fetchedAt(FootballCenterData.League l){
        if(l==FootballCenterData.League.MALAYSIA){long a=repository.snapshot(FootballData.League.MALAYSIA).fetchedAt(),b=entry(l).fetchedAt;return a==0?b:b==0?a:Math.min(a,b);}
        return entry(l).fetchedAt;
    }
    private boolean stale(Entry e){
        if(e.loading)return false;long now=System.currentTimeMillis();if(e.fetchedAt<=0||now<e.fetchedAt)return true;
        boolean live=false;for(FootballData.Match m:e.matches)if(m.state().equals("in"))live=true;
        return now-e.fetchedAt>(live?60_000:300_000);
    }
    private void fetch(FootballCenterData.League l){
        Entry e=entry(l);if(e.loading||closed)return;e.loading=true;
        if(l==FootballCenterData.League.MALAYSIA&&refreshMalaysia!=null)refreshMalaysia.run();
        if(l==league)render(true);
        outer.execute(()->{
            List<FootballData.Match> found=null;List<FootballCenterData.Table> tables=null;String error="",tableError="";
            if(l.espn()){
                String base="https://site.api.espn.com/apis/site/v2/sports/soccer/"+l.slug+"/scoreboard?dates=";
                LocalDate today=LocalDate.now(FootballData.ZONE);List<Future<List<FootballData.Match>>> days=new ArrayList<>();
                for(int d=-6;d<=7;d++){String date=today.plusDays(d).format(DateTimeFormatter.BASIC_ISO_DATE);
                    days.add(io.submit(()->FootballData.parse(l.slug,FootballRepository.fetch(base+date))));}
                Map<String,FootballData.Match> byId=new LinkedHashMap<>();int failures=0;
                for(Future<List<FootballData.Match>> f:days)try{for(FootballData.Match m:f.get())byId.put(m.id(),m);}catch(Exception x){failures++;}
                if(failures==days.size())error="Sumber tidak dapat dicapai";else found=new ArrayList<>(byId.values());
            }
            try{
                JSONObject json=l.espn()?FootballRepository.fetch("https://site.api.espn.com/apis/v2/sports/soccer/"+l.slug+"/standings")
                        :FootballRepository.fetch("https://www.thesportsdb.com/api/v1/json/123/lookuptable.php?l="+TeamData.LIGA_SUPER+"&s="+TeamData.season(Collections.emptyList(),System.currentTimeMillis()));
                tables=l.espn()?FootballCenterData.parseEspnStandings(json):FootballCenterData.parseSportsDbTable(json);
            }catch(Exception x){tableError="Kedudukan tidak dapat dimuatkan";}
            List<FootballData.Match> m=found;List<FootballCenterData.Table> t=tables;String err=error,terr=tableError;
            main.post(()->{
                if(closed)return;
                e.loading=false;
                if(m!=null){e.matches=Collections.unmodifiableList(m);e.error="";}else if(l.espn())e.error=err;
                if(t!=null){e.tables=t;e.tableError="";}else e.tableError=terr;
                if(m!=null||t!=null||!l.espn())e.fetchedAt=System.currentTimeMillis();
                if(l==league&&showing())render(true);
            });
        });
    }

    // ---------------- UI ----------------
    private void build(){
        dialog=new Dialog(activity,android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        FrameLayout root=new FrameLayout(activity);root.setBackgroundColor(0xC205080C);
        LinearLayout panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(u(38),u(30),u(38),u(22));
        panel.setBackground(new Glass(panel,u(30),Math.max(1,u(1))).tint(0xB3121A1F));
        FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,-1);pp.setMargins(u(54),u(38),u(54),u(38));root.addView(panel,pp);

        LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text("Pusat Bola",27,WHITE,"sans-serif-medium");top.addView(title);
        status=text("",12,MUTED,"sans-serif");status.setGravity(Gravity.END);top.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        panel.addView(top);

        HorizontalScrollView chipScroll=new HorizontalScrollView(activity);chipScroll.setHorizontalScrollBarEnabled(false);chipScroll.setClipToPadding(false);chipScroll.setPadding(u(4),u(6),u(4),u(6));
        LinearLayout chipRow=new LinearLayout(activity);chipRow.setGravity(Gravity.CENTER_VERTICAL);chipScroll.addView(chipRow);
        chips.clear();
        for(FootballCenterData.League l:FootballCenterData.League.values()){
            TextView chip=chip(l);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,u(38));if(l.ordinal()>0)cp.leftMargin=u(10);chipRow.addView(chip,cp);chips.add(chip);
        }
        LinearLayout.LayoutParams csp=new LinearLayout.LayoutParams(-1,-2);csp.topMargin=u(14);panel.addView(chipScroll,csp);

        LinearLayout segRow=new LinearLayout(activity);segRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout seg=new LinearLayout(activity);seg.setPadding(u(4),u(4),u(4),u(4));seg.setBackground(round(0x12FFFFFF,u(17),0,0));
        segments.clear();
        for(int i=0;i<TABS.length;i++){TextView s=segment(i);seg.addView(s,new LinearLayout.LayoutParams(-2,u(34)));segments.add(s);}
        segRow.addView(seg);
        meta=text("",11.5f,DIM,"sans-serif");meta.setSingleLine(true);meta.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(0,-2,1);mp.leftMargin=u(18);segRow.addView(meta,mp);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=u(12);panel.addView(segRow,sp);

        scroll=new ScrollView(activity);scroll.setVerticalScrollBarEnabled(false);scroll.setClipToPadding(false);scroll.setPadding(u(4),u(4),u(4),u(16));
        content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        LinearLayout.LayoutParams scp=new LinearLayout.LayoutParams(-1,0,1);scp.topMargin=u(6);panel.addView(scroll,scp);

        TextView hint=text("◀ ▶  tukar liga     ▲ ▼  perlawanan     OK  "+(watchApp()==null?"pilih app tonton di Tetapan":"tonton dengan "+watchApp()),11,DIM,"sans-serif");
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,-2);hp.topMargin=u(8);panel.addView(hint,hp);

        dialog.setContentView(root);
        dialog.setOnDismissListener(d->{main.removeCallbacks(tick);dialog=null;content=null;chips.clear();segments.clear();if(onClosed!=null)onClosed.run();});
        Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(-1,-1);w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);}
        dialog.show();
        render(false);
        chips.get(league.ordinal()).requestFocus();
    }

    private TextView chip(FootballCenterData.League l){
        TextView chip=new TextView(activity){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                super.onDraw(c);float r=u(13),cx=u(8)+r,cy=getHeight()/2f;p.setColor(l.color);c.drawCircle(cx,cy,r,p);
                p.setColor(0xFFFFFFFF);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.BOLD));p.setTextSize(u(l.mark.length()>2?8.5f:10));
                Paint.FontMetrics fm=p.getFontMetrics();c.drawText(l.mark,cx,cy-(fm.ascent+fm.descent)/2,p);
            }
        };
        chip.setText(l.title);chip.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(13.5f));chip.setGravity(Gravity.CENTER_VERTICAL);chip.setIncludeFontPadding(false);
        chip.setPadding(u(42),0,u(16),0);chip.setFocusable(true);chip.setFocusableInTouchMode(true);chip.setId(View.generateViewId());chip.setContentDescription(l.title);
        chip.setOnFocusChangeListener((v,f)->{paintChips();if(f){main.removeCallbacks(pickLeague);pending=l;main.postDelayed(pickLeague,220);}});
        chip.setOnClickListener(v->{main.removeCallbacks(pickLeague);pending=l;pickLeague.run();});
        chip.setOnKeyListener((v,k,e)->{if(e.getAction()==KeyEvent.ACTION_DOWN&&k==KeyEvent.KEYCODE_DPAD_DOWN){segments.get(tab).requestFocus();return true;}return false;});
        return chip;
    }
    private FootballCenterData.League pending;
    private final Runnable pickLeague=()->{
        if(pending==null||pending==league||dialog==null)return;league=pending;
        Entry e=entry(league);render(false);if(stale(e))fetch(league);
    };
    private TextView segment(int i){
        TextView s=text(TABS[i],13.5f,WHITE,"sans-serif");s.setGravity(Gravity.CENTER);s.setPadding(u(24),0,u(24),0);s.setFocusable(true);s.setFocusableInTouchMode(true);s.setId(View.generateViewId());
        s.setOnFocusChangeListener((v,f)->{if(f&&tab!=i){tab=i;render(false);}paintSegments();});
        s.setOnKeyListener((v,k,e)->{
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(k==KeyEvent.KEYCODE_DPAD_UP){chips.get(league.ordinal()).requestFocus();return true;}
            if(k==KeyEvent.KEYCODE_DPAD_DOWN){View first=firstFocusable(content);if(first!=null){first.requestFocus();scroll.smoothScrollTo(0,0);}return true;}
            return false;
        });
        return s;
    }
    private void paintChips(){
        for(FootballCenterData.League l:FootballCenterData.League.values()){
            TextView c=chips.get(l.ordinal());boolean f=c.isFocused(),sel=l==league;
            c.setBackground(round(f?WHITE:sel?0x33FFFFFF:0x12FFFFFF,u(19),0,0));
            c.setTextColor(f?INK:WHITE);c.setTypeface(Fonts.of(f||sel?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
            float to=f?1.06f:1f;c.setScaleX(to);c.setScaleY(to);
        }
    }
    private void paintSegments(){
        for(int i=0;i<segments.size();i++){
            TextView s=segments.get(i);boolean f=s.isFocused(),sel=i==tab;
            s.setBackground(round(f?WHITE:sel?0x29FFFFFF:0,u(14),0,0));s.setTextColor(f?INK:sel?WHITE:0xFFAAB3B1);
            s.setTypeface(Fonts.of(f||sel?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        }
    }
    private void paintStatus(){
        if(status==null)return;Entry e=entry(league);long at=fetchedAt(league),now=System.currentTimeMillis();
        boolean loading=e.loading||(league==FootballCenterData.League.MALAYSIA&&repository.snapshot(FootballData.League.MALAYSIA).loading());
        String s=loading?"Menyemak…":at<=0?"Belum dikemas kini":"Dikemas kini "+ago(at,now);
        status.setText(s);status.setTextColor(loading?MUTED:0xFF9FB0BB);
        String source=league.full()+" · "+league.source()+" · "+(at>0?"Disemak "+FootballData.date(at)+" · "+FootballData.time(at)+" MYT":"Belum disemak");
        if(league==FootballCenterData.League.MALAYSIA)source+=" · Kemas kini berkala";
        String err=tab==2?e.tableError:league.espn()?e.error:repository.snapshot(FootballData.League.MALAYSIA).error();
        if(!err.isEmpty())source+=" · "+err;
        meta.setText(source);
    }
    static String ago(long at,long now){long m=Math.max(0,(now-at)/60_000);return m<1?"sebentar tadi":m<60?m+" minit lalu":(m/60)+" jam lalu";}

    /** Rebuild the list; {@code keep} tries to keep focus on the same match or row after a refresh. */
    private void render(boolean keep){
        if(content==null)return;
        Object focusedTag=null;View f=dialog==null?null:dialog.getCurrentFocus();
        if(keep&&f!=null&&isInside(f,content))focusedTag=f.getTag();
        paintChips();paintSegments();paintStatus();
        content.removeAllViews();long now=System.currentTimeMillis();
        if(tab==2)renderTable();else renderMatches(tab==1,now);
        View target=null;
        if(focusedTag!=null)target=findTag(content,focusedTag);
        if(target==null&&focusedTag!=null)target=firstFocusable(content);
        if(target!=null)target.requestFocus();
        if(!keep)scroll.scrollTo(0,0);
    }
    private void renderMatches(boolean results,long now){
        List<FootballData.Match> all=matches(league);
        Entry e=entry(league);boolean loading=e.loading||(league==FootballCenterData.League.MALAYSIA&&repository.snapshot(FootballData.League.MALAYSIA).loading());
        long fetched=fetchedAt(league);
        List<FootballCenterData.Day> days=FootballCenterData.days(all,results,now);
        if(days.isEmpty()){empty(loading?"Menyemak perlawanan…":results?"Tiada keputusan dalam tempoh terdekat.":"Tiada perlawanan dijadualkan dalam tempoh terdekat.");return;}
        int shown=0;boolean firstRow=true;
        for(FootballCenterData.Day d:days){
            if(shown>=60)break;
            TextView h=text(d.title(),10.5f,MUTED,"sans-serif-medium");h.setLetterSpacing(.2f);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,-2);hp.topMargin=u(shown==0?6:18);hp.bottomMargin=u(8);content.addView(h,hp);
            List<FootballData.Match> list=d.matches();
            for(int i=0;i<list.size();i+=2){
                LinearLayout row=new LinearLayout(activity);row.setClipChildren(false);
                for(int j=i;j<Math.min(i+2,list.size());j++){
                    View card=card(list.get(j),now,fetched);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,u(70),1);if(j>i)cp.leftMargin=u(11);row.addView(card,cp);
                    if(firstRow)card.setNextFocusUpId(segments.get(tab).getId());shown++;
                }
                if(row.getChildCount()==1){View spacer=new View(activity);LinearLayout.LayoutParams xp=new LinearLayout.LayoutParams(0,u(70),1);xp.leftMargin=u(11);row.addView(spacer,xp);}
                LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.bottomMargin=u(11);content.addView(row,rp);firstRow=false;
            }
        }
    }
    private View card(FootballData.Match m,long now,long fetched){
        LinearLayout card=new LinearLayout(activity);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(u(18),0,u(18),0);card.setFocusable(true);card.setFocusableInTouchMode(true);card.setTag("m:"+m.id());
        String[] line=FootballCenterData.scoreLine(m,now,fetched);boolean live=m.state().equals("in")&&m.live(now,fetched);int winner=m.winner();
        card.addView(crest(m.home(),m.homeLogo(),u(34)));
        TextView home=text(m.home(),15,winner<0?MUTED:WHITE,winner>0?"sans-serif-medium":"sans-serif");home.setSingleLine(true);home.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,-2,1);hp.leftMargin=u(12);card.addView(home,hp);
        LinearLayout mid=new LinearLayout(activity);mid.setOrientation(LinearLayout.VERTICAL);mid.setGravity(Gravity.CENTER);
        TextView score=text(line[0],line[0].contains(":")?22:25,live?Accent.color:WHITE,"sans-serif-medium");score.setGravity(Gravity.CENTER);score.setFontFeatureSettings("tnum");if(live)Accent.tint(score);
        TextView small=text(line[1],9.5f,live?Accent.color:MUTED,"sans-serif-medium");small.setLetterSpacing(.08f);small.setGravity(Gravity.CENTER);small.setSingleLine(true);small.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(score);LinearLayout.LayoutParams smp=new LinearLayout.LayoutParams(-2,-2);smp.topMargin=u(3);mid.addView(small,smp);
        card.addView(mid,new LinearLayout.LayoutParams(u(124),-2));
        TextView away=text(m.away(),15,winner>0?MUTED:WHITE,winner<0?"sans-serif-medium":"sans-serif");away.setGravity(Gravity.END);away.setSingleLine(true);away.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,-2,1);ap.rightMargin=u(12);card.addView(away,ap);
        card.addView(crest(m.away(),m.awayLogo(),u(34)));
        card.setContentDescription(m.home()+(m.hasScore()?" "+m.homeScore()+" – "+m.awayScore()+" ":" lawan ")+m.away()+". "+line[1]+". "+m.status(now,fetched)+".");
        focusStyle(card,u(17),0x0EFFFFFF,1.02f);
        card.setOnClickListener(v->watch());
        return card;
    }
    private void renderTable(){
        Entry e=entry(league);
        if(e.tables.isEmpty()){empty(e.loading?"Menyemak kedudukan…":e.tableError.isEmpty()?"Kedudukan belum tersedia.":e.tableError+". Cuba semula sebentar lagi.");return;}
        String fav=preferences.teamName();Map<Integer,String> zones=new LinkedHashMap<>();boolean first=true;
        for(FootballCenterData.Table t:e.tables){
            if(!t.title().isEmpty()){TextView h=text(t.title().toUpperCase(new Locale("ms","MY")),10.5f,MUTED,"sans-serif-medium");h.setLetterSpacing(.2f);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,-2);hp.topMargin=u(first?4:16);hp.bottomMargin=u(4);content.addView(h,hp);}
            content.addView(tableRow(null,false),new LinearLayout.LayoutParams(-1,u(28)));
            for(FootballCenterData.Row r:t.rows()){
                boolean mine=!fav.isEmpty()&&TeamData.same(fav,r.team());
                View row=tableRow(r,mine);if(first)row.setNextFocusUpId(segments.get(tab).getId());first=false;
                LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,u(38));rp.bottomMargin=u(5);content.addView(row,rp);
                if(r.zone()!=0&&!r.zoneName().isEmpty())zones.putIfAbsent(r.zone(),r.zoneName());
            }
        }
        LinearLayout key=new LinearLayout(activity);key.setGravity(Gravity.CENTER_VERTICAL);
        for(Map.Entry<Integer,String> z:zones.entrySet())legend(key,z.getKey(),z.getValue());
        if(!fav.isEmpty())legend(key,Accent.color,"Pasukan kegemaran");
        LinearLayout.LayoutParams kp=new LinearLayout.LayoutParams(-2,-2);kp.topMargin=u(8);content.addView(key,kp);
        if(league==FootballCenterData.League.MALAYSIA){TextView n=text("Sumber percuma mungkin hanya memberi sebahagian jadual kedudukan.",10.5f,DIM,"sans-serif");LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-2,-2);np.topMargin=u(6);content.addView(n,np);}
    }
    private static final String[] HEAD={"MAIN","M","S","K","GOL","+/-","MATA"};
    private View tableRow(FootballCenterData.Row r,boolean mine){
        LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(u(4),0,u(14),0);
        boolean head=r==null;
        View strip=new View(activity);strip.setBackground(round(head||r.zone()==0?0:r.zone(),u(2),0,0));row.addView(strip,new LinearLayout.LayoutParams(u(3),u(head?1:24)));
        TextView rank=text(head?"#":String.valueOf(r.rank()),head?10:14,head?DIM:MUTED,head?"sans-serif-medium":"sans-serif");rank.setGravity(Gravity.CENTER);rank.setFontFeatureSettings("tnum");row.addView(rank,new LinearLayout.LayoutParams(u(38),-2));
        LinearLayout team=new LinearLayout(activity);team.setGravity(Gravity.CENTER_VERTICAL);
        if(!head)team.addView(crest(r.team(),r.logo(),u(24)));
        TextView name=text(head?"PASUKAN":r.team(),head?10:14.5f,head?DIM:WHITE,head?"sans-serif-medium":mine?"sans-serif-medium":"sans-serif");name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);if(head)name.setLetterSpacing(.18f);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-2,-2);np.leftMargin=head?0:u(12);team.addView(name,np);
        row.addView(team,new LinearLayout.LayoutParams(0,-2,1));
        String[] cells=head?HEAD:new String[]{String.valueOf(r.played()),String.valueOf(r.won()),String.valueOf(r.drawn()),String.valueOf(r.lost()),r.goalsFor()+":"+r.goalsAgainst(),r.difference(),String.valueOf(r.points())};
        for(int i=0;i<cells.length;i++){
            boolean pts=i==cells.length-1;
            TextView c=text(cells[i],head?10:14,head?DIM:pts?(mine?Accent.color:WHITE):0xFFCFD6D4,head||pts?"sans-serif-medium":"sans-serif");c.setGravity(Gravity.CENTER);c.setFontFeatureSettings("tnum");if(head)c.setLetterSpacing(.12f);
            row.addView(c,new LinearLayout.LayoutParams(u(i==4?64:pts?62:50),-2));
        }
        if(!head){
            row.setFocusable(true);row.setFocusableInTouchMode(true);row.setTag("r:"+r.rank()+":"+r.team());
            row.setContentDescription("Tempat "+r.rank()+", "+r.team()+", "+r.points()+" mata, "+r.played()+" perlawanan, menang "+r.won()+", seri "+r.drawn()+", kalah "+r.lost()+".");
            focusStyle(row,u(11),mine?Accent.alpha(0x22):0x0BFFFFFF,1.01f);
        }
        return row;
    }
    private void legend(LinearLayout key,int color,String name){
        View dot=new View(activity);dot.setBackground(round(color,u(2),0,0));LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(u(9),u(9));dp.leftMargin=key.getChildCount()==0?u(4):u(20);key.addView(dot,dp);
        TextView t=text(name,10.5f,DIM,"sans-serif");LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,-2);tp.leftMargin=u(7);key.addView(t,tp);
    }
    private void empty(String message){
        TextView t=text(message,15,MUTED,"sans-serif");t.setFocusable(true);t.setTag("empty");t.setPadding(u(6),u(18),u(6),u(18));content.addView(t,new LinearLayout.LayoutParams(-1,-2));
        t.setNextFocusUpId(segments.get(tab).getId());
    }
    private String watchApp(){
        String pkg=preferences.matchApp();if(pkg.isEmpty())return null;
        try{android.content.pm.PackageManager pm=activity.getPackageManager();return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();}catch(Exception e){return null;}
    }
    private void watch(){
        if(watchApp()!=null&&AppsCatalog.launch(activity,preferences.matchApp())){if(dialog!=null)dialog.dismiss();return;}
        Toast.makeText(activity,"Pilih app di Tetapan → Tonton perlawanan dengan",Toast.LENGTH_LONG).show();
    }

    // ---------------- small helpers ----------------
    private View crest(String team,String url,int size){
        View v=new View(activity){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final String letters=FootballData.monogram(team);
            @Override protected void onDraw(Canvas c){
                float w=getWidth(),h=getHeight();Bitmap logo=logos.get(url);
                if(logo!=null){float s=Math.min(w/logo.getWidth(),h/logo.getHeight()),lw=logo.getWidth()*s,lh=logo.getHeight()*s;c.drawBitmap(logo,null,new RectF((w-lw)/2,(h-lh)/2,(w+lw)/2,(h+lh)/2),p);return;}
                p.setColor(0x24FFFFFF);c.drawCircle(w/2,h/2,Math.min(w,h)/2,p);
                p.setColor(WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));p.setTextSize(h*(letters.length()>1?.36f:.44f));
                Paint.FontMetrics fm=p.getFontMetrics();c.drawText(letters,w/2,h/2-(fm.ascent+fm.descent)/2,p);
            }
        };
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);v.setLayoutParams(new LinearLayout.LayoutParams(size,size));return v;
    }
    private void focusStyle(View v,int radius,int rest,float scale){
        v.setBackground(round(rest,radius,0,0));
        v.setOnFocusChangeListener((x,f)->{
            x.setBackground(round(f?0x26FFFFFF:rest,radius,f?WHITE:0,f?Math.max(2,u(2)):0));
            float to=f&&!preferences.reducedMotion()?scale:1f;x.animate().scaleX(to).scaleY(to).setDuration(120).start();
            if(f&&scroll!=null){int[] a=new int[2],b=new int[2];x.getLocationOnScreen(a);scroll.getLocationOnScreen(b);int top=a[1]-b[1],bottom=top+x.getHeight(),pad=u(40);
                if(top<pad)scroll.smoothScrollBy(0,top-pad);else if(bottom>scroll.getHeight()-pad)scroll.smoothScrollBy(0,bottom-scroll.getHeight()+pad);}
        });
    }
    private GradientDrawable round(int color,int radius,int stroke,int width){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);if(width>0)d.setStroke(width,stroke);return d;}
    private TextView text(String value,float size,int color,String family){
        TextView t=new TextView(activity);t.setText(value);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(size));t.setTextColor(color);t.setIncludeFontPadding(false);t.setTypeface(Fonts.of(family,Typeface.NORMAL));return t;
    }
    private static boolean isInside(View v,View parent){for(Object p=v;p instanceof View;p=((View)p).getParent())if(p==parent)return true;return false;}
    private static View findTag(View v,Object tag){
        if(tag.equals(v.getTag())&&v.isFocusable())return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=findTag(g.getChildAt(i),tag);if(r!=null)return r;}
        return null;
    }
    private static View firstFocusable(View v){
        if(v==null||v.getVisibility()!=View.VISIBLE)return null;if(v.isFocusable())return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=firstFocusable(g.getChildAt(i));if(r!=null)return r;}
        return null;
    }
    private static void invalidateAll(View v){if(v==null)return;v.invalidate();if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)invalidateAll(g.getChildAt(i));}
}
