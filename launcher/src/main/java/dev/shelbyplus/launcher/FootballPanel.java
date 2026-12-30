package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import java.util.*;

/** Home row of match pills (crests overlapping, like a "continue watching" row). Details stay opt-in. */
final class FootballPanel {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF8F9A9C;
    static final int PILLS=4;
    private final Activity activity;
    private final boolean compact;
    private final float unit;
    private final FootballRepository repository;
    private final FootballLogos logos;
    private final TeamRepository team;
    private final LauncherPreferences preferences;
    private final List<Pill> pills=new ArrayList<>();
    private TeamCard teamCard;
    private Dialog teamDetails;
    private LinearLayout teamRows;
    private Dialog details;
    private LinearLayout detailRows;
    private TextView detailNote;
    private FootballData.League selected=FootballData.League.EPL;
    private Runnable changed;
    private FootballCenter center;
    /** @param unit pixels per 1/720 of the screen height (the Home design grid) */
    FootballPanel(Activity activity,boolean compact,float unit){
        this.activity=activity;this.compact=compact;this.unit=unit;repository=new FootballRepository(activity);team=new TeamRepository(activity);preferences=new LauncherPreferences(activity);logos=new FootballLogos(activity,dp(64));logos.onChanged(this::render);
    }
    private int u(float v){return Math.round(v*unit);}
    /** Builds the favourite-team card, then the fixed pill slots, into {@code row}; hidden slots appear when data arrives. */
    List<? extends View> pills(LinearLayout row,Runnable onChanged){
        changed=onChanged;
        for(int i=0;i<PILLS;i++){Pill pill=new Pill();LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,u(76));if(i>0)p.leftMargin=u(14);row.addView(pill,p);pills.add(pill);}
        render();return pills;
    }
    /** The favourite-team card, shown as a Home widget (between the prayer and weather widgets). */
    View teamWidget(){return teamWidget(false);}
    /** compact: the small Desktop widget (crests, kickoff, no table). */
    View teamWidget(boolean compact){if(teamCard==null)teamCard=new TeamCard(compact);return teamCard;}
    View first(){return pills.isEmpty()?null:pills.get(0);}
    View firstPill(){return pills.isEmpty()?null:pills.get(0);}
    void refresh(){repository.refresh(false,this::render);team.refresh(false,this::render);render();}
    void close(){if(center!=null)center.close();if(details!=null)details.dismiss();if(teamDetails!=null)teamDetails.dismiss();repository.close();team.close();logos.close();}
    /** One line for the section heading: "JDT · Liga Super tempat ke-2 · 18 mata". */
    String summary(){
        TeamData.Snapshot s=team.snapshot();String name=TeamData.shortName(s.team());
        if(s.standing()!=null)return "Kegemaran: "+name+"  ·  Liga Super tempat ke-"+s.standing().rank()+"  ·  "+s.standing().points()+" mata";
        return "Kegemaran: "+name+"  ·  EPL  ·  Liga Super";
    }
    /** Set the favourite team directly (the first-run wizard). */
    void setTeam(String id,String name){preferences.team(id,name);team.refresh(true,this::render);render();}
    /** Lets the owner pick the favourite team (Liga Super clubs). */
    void chooseTeam(Runnable done){
        android.widget.Toast.makeText(activity,"Memuatkan senarai pasukan…",android.widget.Toast.LENGTH_SHORT).show();
        team.teams(list->{
            if(activity.isFinishing()||activity.isDestroyed())return;
            String[] names=new String[list.size()];int at=-1;for(int i=0;i<names.length;i++){names[i]=list.get(i).name();if(list.get(i).id().equals(preferences.teamId()))at=i;}
            new Sheet.Builder(activity).setTitle("Pasukan kegemaran").setSingleChoiceItems(names,at,(d,which)->{d.dismiss();
                TeamData.Team t=list.get(which);preferences.team(t.id(),t.name());team.refresh(true,this::render);render();if(done!=null)done.run();})
                .setNegativeButton("Batal",null).show();
        });
    }
    private void render(){
        if(activity.isDestroyed()||activity.isFinishing())return;
        long now=System.currentTimeMillis();
        // EPL first, then Liga Super, alternating: up to two of each, soonest/live first.
        List<Object[]> entries=new ArrayList<>();
        for(int i=0;i<2;i++)for(FootballData.League league:FootballData.League.values()){
            FootballData.Snapshot s=repository.snapshot(league);List<FootballData.Match> ordered=FootballData.ordered(s.matches(),now,s.fetchedAt());
            if(i<ordered.size())entries.add(new Object[]{league,ordered.get(i),s});
            else if(i==0)entries.add(new Object[]{league,null,s});
        }
        for(int i=0;i<pills.size();i++){
            Pill pill=pills.get(i);
            if(i<entries.size()){Object[] e=entries.get(i);pill.bind((FootballData.League)e[0],(FootballData.Match)e[1],(FootballData.Snapshot)e[2],now);if(pill.getVisibility()!=View.VISIBLE)pill.setVisibility(View.VISIBLE);}
            else if(pill.getVisibility()!=View.GONE&&!pill.hasFocus())pill.setVisibility(View.GONE);
        }
        if(teamCard!=null)teamCard.bind(team.snapshot(),now);
        if(details!=null&&details.isShowing())renderDetails();
        if(center!=null)center.panelChanged();
        if(teamDetails!=null&&teamDetails.isShowing())renderTeam();
        if(changed!=null)changed.run();
    }
    /** A rounded "pill": two overlapping crests, the fixture and a short status. */
    private final class Pill extends LinearLayout {
        final Crest home=new Crest(),away=new Crest();final TextView title,sub;FootballData.League league=FootballData.League.EPL;
        Pill(){
            super(activity);home.solid=true;away.solid=true;setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(u(12),0,u(24),0);setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());setMinimumWidth(u(300));
            Glass bg=new Glass(this,u(40),Math.max(1,u(1))).round();setBackground(bg);setOnFocusChangeListener((v,f)->{bg.focused(f);Parallax.focus(this,f,preferences.reducedMotion(),unit);float to=f?1.04f:1f;animate().scaleX(to).scaleY(to).setDuration(150).start();});
            FrameLayout crests=new FrameLayout(activity);int c=u(44);
            crests.addView(home,new FrameLayout.LayoutParams(c,c,Gravity.START|Gravity.CENTER_VERTICAL));
            FrameLayout.LayoutParams second=new FrameLayout.LayoutParams(c,c,Gravity.START|Gravity.CENTER_VERTICAL);second.leftMargin=u(32);crests.addView(away,second);
            addView(crests,new LinearLayout.LayoutParams(u(76),c));
            LinearLayout text=new LinearLayout(activity);text.setOrientation(VERTICAL);
            title=new TextView(activity);title.setTextColor(WHITE);title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(16));title.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setIncludeFontPadding(false);
            sub=new TextView(activity);sub.setTextColor(MUTED);sub.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(13));sub.setMaxLines(1);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);sub.setIncludeFontPadding(false);sub.setFontFeatureSettings("tnum");
            text.addView(title);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,-2);sp.topMargin=u(5);text.addView(sub,sp);
            LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(u(310),-2);tp.leftMargin=u(12);addView(text,tp); // Fixed width: every pill the same size
            setOnClickListener(v->openCenter(FootballCenterData.League.of(league),this));
        }
        void bind(FootballData.League l,FootballData.Match match,FootballData.Snapshot s,long now){
            league=l;String short_=l==FootballData.League.EPL?"EPL":"Liga Super";
            if(match==null){
                home.set(l==FootballData.League.EPL?"EPL":"LS",null);away.setVisibility(View.GONE);
                changed(title,l.title);changed(sub,s.loading()?"Menyemak perlawanan…":s.error().isEmpty()?(s.fetchedAt()==0?"Data belum tersedia":"Jadual baharu belum diterbitkan"):s.error());sub.setTextColor(MUTED);
                setContentDescription(l.title+". "+sub.getText()+". Tekan OK untuk butiran.");return;
            }
            away.setVisibility(View.VISIBLE);home.set(match.home(),logos.get(match.homeLogo()));away.set(match.away(),logos.get(match.awayLogo()));
            long verified=s.error().isEmpty()?s.fetchedAt():0;boolean live=match.live(now,verified);
            changed(title,match.hasScore()?match.home()+" "+match.homeScore()+" – "+match.awayScore()+" "+match.away():match.home()+" vs "+match.away());
            String state=match.shortStatus(now,verified);if(!s.error().isEmpty())state+=" · luar talian";
            changed(sub,short_+"  ·  "+(live?"● ":"")+state);sub.setTextColor(live?Accent.color:MUTED);
            String desc=l.title+". "+match.home()+" lawan "+match.away()+". "+(match.hasScore()?match.score()+". ":"")+match.status(now,verified)+". "+s.checked()+". Tekan OK untuk butiran.";
            if(!desc.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(desc);
        }
    }
    /** Favourite team as a Home widget: competition and day on top, crests either side of the kickoff (or the latest score), then the countdown, table and form. */
    private final class TeamCard extends LinearLayout {
        final Crest left=new Crest(),right=new Crest();final TextView leftName,rightName,big,line,accent,table;final FormDots form=new FormDots();
        final boolean compact;
        /** The small widget keeps names to one word ("Kelantan RW" becomes "Kelantan"), so none is cut off. */
        private String name(String team){String n=TeamData.shortName(team);if(!compact||n.length()<=9)return n;int sp=n.indexOf(' ');return sp>0?n.substring(0,sp):n;}
        TeamCard(boolean compact){
            super(activity);this.compact=compact;setOrientation(VERTICAL);setGravity(Gravity.CENTER);if(compact)setPadding(u(14),u(12),u(14),u(10));else setPadding(u(16),u(14),u(16),u(14));setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());
            Glass bg=new Glass(this,u(24),Math.max(1,u(1)));setBackground(bg);setOnFocusChangeListener((v,f)->{bg.focused(f);Parallax.focus(this,f,preferences.reducedMotion(),unit);float to=f?1.03f:1f;animate().scaleX(to).scaleY(to).setDuration(150).start();});
            LinearLayout head=new LinearLayout(activity);head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(new View(activity){final android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);@Override protected void onDraw(android.graphics.Canvas c){ // football
                float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2,r=Math.min(w,h)/2-u(1);p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.4f,u(1.5f)));p.setColor(0xD9E6EBEE);c.drawCircle(cx,cy,r,p);
                android.graphics.Path pent=new android.graphics.Path();for(int i=0;i<5;i++){double a=-Math.PI/2+i*2*Math.PI/5;float x=cx+(float)Math.cos(a)*r*.38f,y=cy+(float)Math.sin(a)*r*.38f;if(i==0)pent.moveTo(x,y);else pent.lineTo(x,y);
                    c.drawLine(x,y,cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,p);}pent.close();p.setStyle(android.graphics.Paint.Style.FILL);c.drawPath(pent,p);}},new LinearLayout.LayoutParams(u(compact?13:18),u(compact?13:18)));
            line=label(compact?11:14,0xD9E6EBEE,"sans-serif-medium");line.setLetterSpacing(.04f);line.setMaxLines(1);LinearLayout.LayoutParams lnp=new LinearLayout.LayoutParams(-2,-2);lnp.leftMargin=u(compact?6:10);head.addView(line,lnp);addView(head,new LinearLayout.LayoutParams(-2,-2));
            LinearLayout match=new LinearLayout(activity);match.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=u(compact?8:12);addView(match,mp);
            leftName=side(match,left);
            big=label(compact?24:34,WHITE,"sans-serif-medium");big.setMaxLines(1);big.setGravity(Gravity.CENTER);match.addView(big,new LinearLayout.LayoutParams(0,-2,1));
            rightName=side(match,right);
            accent=Accent.tint(label(13,Accent.color,"sans-serif"));accent.setGravity(Gravity.CENTER_HORIZONTAL);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=u(compact?6:12);addView(accent,ap);if(compact)accent.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(11.5f)); // Z7: "dalam 10 hari" shows on the Desktop card too
            LinearLayout bottom=new LinearLayout(activity);bottom.setGravity(Gravity.CENTER_VERTICAL);table=label(12,MUTED,"sans-serif");bottom.addView(table);
            LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(u(66),u(8));fp.leftMargin=u(8);bottom.addView(form,fp);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);bp.topMargin=u(8);addView(bottom,bp);if(compact)bottom.setVisibility(GONE);
            // Around kickoff (30 min before to 2.5 h after) OK opens the chosen watching app; otherwise, and on long-press, the team details.
            setOnClickListener(v->{if(!watchMatch())openCenter(FootballCenterData.League.MALAYSIA,this);});
            setOnLongClickListener(v->{showTeam();return true;});
        }
        private TextView side(LinearLayout parent,Crest crest){
            LinearLayout col=new LinearLayout(activity);col.setOrientation(VERTICAL);col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(crest,new LinearLayout.LayoutParams(u(compact?40:56),u(compact?40:56)));TextView name=label(compact?12.5f:15,0xFFE8ECEA,"sans-serif");name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=u(compact?5:6);col.addView(name,np);parent.addView(col,new LinearLayout.LayoutParams(u(compact?54:96),-2));return name;
        }
        private TextView label(float px,int color,String family){TextView t=new TextView(activity);t.setTextColor(color);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(px));t.setTypeface(Fonts.of(family,Typeface.NORMAL));t.setIncludeFontPadding(false);t.setFontFeatureSettings("tnum");t.setMaxLines(1);return t;}
        void bind(TeamData.Snapshot s,long now){
            String me=s.team();TeamData.Fixture f=s.next()!=null?s.next():s.last();form.set(s.standing()==null?"":s.standing().form());
            changed(table,s.standing()==null?"":"Tempat ke-"+s.standing().rank()+"  ·  "+s.standing().points()+" mata");
            String desc;
            if(f==null){
                left.set(me,null);changed(leftName,name(me));right.setVisibility(INVISIBLE);changed(rightName,"");
                changed(big,TeamData.shortName(me));changed(line,s.loading()?"Menyemak perlawanan…":s.error().isEmpty()?"Jadual belum tersedia":"Luar talian");changed(accent,"");
                desc="Pasukan kegemaran "+me+". "+line.getText()+".";
            }else{
                right.setVisibility(VISIBLE);
                left.set(f.home(),logos.get(f.homeLogo()));right.set(f.away(),logos.get(f.awayLogo()));changed(leftName,name(f.home()));changed(rightName,name(f.away()));
                if(f==s.next()){
                    changed(big,f.timeConfirmed()?FootballData.time(f.kickoff()):"vs");
                    changed(line,TeamData.when(f.kickoff(),f.timeConfirmed(),now)+"  ·  "+f.competition());
                    boolean started=f.kickoff()<=now;String app=liveWindow(f,now)?watchAppName():null;
                    changed(accent,app!=null?"▶ OK tonton di "+app:started?"Sedang / baru berlangsung":f.timeConfirmed()?TeamData.countdown(f.kickoff(),now):"Masa belum disahkan");
                    desc="Pasukan kegemaran "+me+". Seterusnya: "+f.home()+" lawan "+f.away()+", "+line.getText()+(f.timeConfirmed()?", "+FootballData.time(f.kickoff()):"")+".";
                }else{
                    changed(big,f.homeScore()+" – "+f.awayScore());
                    changed(line,"Keputusan terakhir  ·  "+f.competition());
                    String o=f.outcome(me);changed(accent,o.equals("M")?"Menang":o.equals("S")?"Seri":o.equals("K")?"Kalah":"Tamat");
                    desc="Pasukan kegemaran "+me+". Keputusan terakhir: "+f.home()+" "+f.homeScore()+", "+f.away()+" "+f.awayScore()+".";
                }
            }
            if(s.standing()!=null)desc+=" Liga Super tempat ke-"+s.standing().rank()+", "+s.standing().points()+" mata.";
            desc+=" Tekan OK untuk butiran.";
            if(!desc.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(desc);
        }
    }
    /** Last five league results as small dots (W green, D grey, L red). */
    private final class FormDots extends View {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);private String form="";
        FormDots(){super(activity);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void set(String f){if(f.equals(form))return;form=f;setVisibility(f.isEmpty()?GONE:VISIBLE);invalidate();}
        @Override protected void onDraw(android.graphics.Canvas c){
            float r=getHeight()/2f,gap=r*1.2f,x=r;
            for(char ch:form.toCharArray()){paint.setColor(ch=='W'?0xFF7BD88F:ch=='L'?0xFFFF8A80:0xFF9AA5A7);c.drawCircle(x,r,r,paint);x+=2*r+gap;}
        }
    }
    void openTeam(){showTeam();}
    /** Pusat Bola, starting on {@code league}; focus returns to {@code back} (or the first pill) when it closes. */
    void openCenter(FootballCenterData.League league,View back){
        if(center==null)center=new FootballCenter(activity,unit,repository,logos,preferences,()->repository.refresh(true,this::render));
        center.open(league,()->{View to=back!=null&&back.isAttachedToWindow()&&back.getVisibility()==View.VISIBLE?back:first();if(to!=null)to.requestFocus();});
    }
    private static boolean liveWindow(TeamData.Fixture f,long now){return f!=null&&f.timeConfirmed()&&now>=f.kickoff()-30*60_000L&&now<=f.kickoff()+150*60_000L;}
    /** The chosen app's label when it is still installed, else null. */
    private String watchAppName(){
        String pkg=preferences.matchApp();if(pkg.isEmpty())return null;
        try{android.content.pm.PackageManager pm=activity.getPackageManager();return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();}catch(Exception e){return null;}
    }
    private boolean watchMatch(){
        TeamData.Fixture f=TeamRepository.cachedNext(activity);if(!liveWindow(f,System.currentTimeMillis())||watchAppName()==null)return false;
        return AppsCatalog.launch(activity,preferences.matchApp());
    }
    private void showTeam(){
        teamDetails=new Dialog(activity);teamDetails.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=vertical();box.setBackgroundColor(0xFF111619);box.setPadding(dp(24),dp(20),dp(24),dp(18));
        TextView title=text(team.snapshot().team(),26,WHITE);title.setTypeface(Fonts.of("sans-serif-light",Typeface.NORMAL));box.addView(title);space(box,12);
        LinearLayout controls=new LinearLayout(activity);controls.setGravity(Gravity.CENTER_VERTICAL);
        TextView change=button("Tukar pasukan",()->chooseTeam(()->{if(teamDetails!=null)teamDetails.dismiss();}));controls.addView(change,new LinearLayout.LayoutParams(-2,dp(38)));
        TextView again=button("Kemas kini",()->{team.refresh(true,this::render);render();});LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-2,dp(38));ap.leftMargin=dp(8);controls.addView(again,ap);
        TextView close=button("Tutup",()->teamDetails.dismiss());LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(38));cp.leftMargin=dp(8);controls.addView(close,cp);box.addView(controls);
        space(box,14);teamRows=vertical();ScrollView scroll=new ScrollView(activity);scroll.addView(teamRows);box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        space(box,8);box.addView(text("TheSportsDB (percuma) · Masa MYT · Sumber percuma mungkin hanya menunjukkan sebahagian jadual.",10,MUTED));
        teamDetails.setContentView(box);teamDetails.setOnDismissListener(d->{teamDetails=null;teamRows=null;if(teamCard!=null)teamCard.requestFocus();});
        teamDetails.show();Window w=teamDetails.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(dp(compact?700:820),dp(compact?440:520));}
        renderTeam();again.requestFocus();team.refresh(false,this::render);
    }
    private void renderTeam(){
        if(teamRows==null)return;TeamData.Snapshot s=team.snapshot();long now=System.currentTimeMillis();teamRows.removeAllViews();
        teamRows.addView(text(s.checked()+(s.loading()?" · Menyemak…":"")+(s.error().isEmpty()?"":" · "+s.error()),11,MUTED));space(teamRows,12);
        section("PERLAWANAN SETERUSNYA");
        if(s.next()!=null)fixtureRow(s.next(),s.team(),now,true);else note(s.loading()?"Menyemak…":"Belum ada perlawanan seterusnya dalam sumber.");
        section("KEPUTUSAN TERAKHIR");
        if(s.last()!=null)fixtureRow(s.last(),s.team(),now,false);else note("Tiada keputusan dalam sumber.");
        section("LIGA SUPER");
        if(s.standing()!=null){TeamData.Standing t=s.standing();note("Tempat ke-"+t.rank()+"  ·  "+t.points()+" mata  ·  "+t.played()+" perlawanan"+(t.form().isEmpty()?"":"  ·  Bentuk: "+t.form().replace('W','M').replace('D','S').replace('L','K')));}
        else note("Kedudukan tidak tersedia (sumber percuma hanya memberi beberapa baris teratas).");
    }
    private void section(String title){space(teamRows,8);TextView t=text(title,11,MUTED);t.setLetterSpacing(.14f);teamRows.addView(t);space(teamRows,6);}
    private void note(String value){teamRows.addView(text(value,15,WHITE));space(teamRows,4);}
    private void fixtureRow(TeamData.Fixture f,String me,long now,boolean upcoming){
        LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(10),dp(14),dp(10));row.setFocusable(true);focusBackground(row,14);
        Crest a=new Crest();a.set(f.home(),logos.get(f.homeLogo()));row.addView(a,new LinearLayout.LayoutParams(dp(28),dp(28)));
        TextView names=text(f.home()+(upcoming||!f.hasScore()?"  vs  ":"  "+f.homeScore()+" – "+f.awayScore()+"  ")+f.away(),16,WHITE);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-2,1);np.leftMargin=dp(12);np.rightMargin=dp(12);row.addView(names,np);
        Crest b=new Crest();b.set(f.away(),logos.get(f.awayLogo()));row.addView(b,new LinearLayout.LayoutParams(dp(28),dp(28)));
        String when=TeamData.when(f.kickoff(),f.timeConfirmed(),now)+(f.timeConfirmed()?" · "+FootballData.time(f.kickoff()):"");
        String o=f.outcome(me);
        TextView meta=text(f.competition()+"  ·  "+when+(upcoming?"":o.isEmpty()?"":"  ·  "+(o.equals("M")?"Menang":o.equals("S")?"Seri":"Kalah")),12,MUTED);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-2,-2);mp.leftMargin=dp(14);row.addView(meta,mp);
        row.setContentDescription(names.getText()+". "+meta.getText());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(6);teamRows.addView(row,p);
    }
    private void show(FootballData.League league){
        selected=league;details=new Dialog(activity);details.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=vertical();box.setBackgroundColor(0xFF111619);box.setPadding(dp(24),dp(20),dp(24),dp(18));
        TextView title=text("Bola sepak",26,WHITE);title.setTypeface(Fonts.of("sans-serif-light",Typeface.NORMAL));box.addView(title);space(box,12);
        LinearLayout controls=new LinearLayout(activity);controls.setGravity(Gravity.CENTER_VERTICAL);
        for(FootballData.League tab:FootballData.League.values()){
            TextView button=button(tab.title,()->{selected=tab;renderDetails();});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(38),1);p.rightMargin=dp(8);controls.addView(button,p);
        }
        controls.addView(button("Kemas kini",()->{repository.refresh(true,this::render);render();}));
        TextView close=button("Tutup",()->details.dismiss());LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(38));cp.leftMargin=dp(8);controls.addView(close,cp);box.addView(controls);
        space(box,10);detailNote=text("",11,MUTED);detailNote.setLineSpacing(dp(3),1);box.addView(detailNote);space(box,12);
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);detailRows=vertical();scroll.addView(detailRows);box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        space(box,8);box.addView(text("ESPN / TheSportsDB · Masa MYT · Kemas kini mengikut liputan sumber.",10,MUTED));
        details.setContentView(box);details.setOnDismissListener(d->{details=null;detailRows=null;detailNote=null;for(Pill p:pills)if(p.league==selected&&p.getVisibility()==View.VISIBLE){p.requestFocus();break;}});
        details.show();Window w=details.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(dp(compact?790:930),dp(compact?465:560));}
        renderDetails();controls.getChildAt(league.ordinal()).requestFocus();
    }
    private void renderDetails(){
        if(detailRows==null)return;
        FootballData.Snapshot s=repository.snapshot(selected);long now=System.currentTimeMillis();
        String note=selected.title+" · "+selected.source()+" · "+s.checked();
        if(s.loading())note+=" · Menyemak…";
        else if(!s.error().isEmpty())note+="\n"+s.error()+". Paparan tersimpan; cuba semula apabila internet tersedia.";
        else if(s.stale(now))note+="\nData tersimpan; belum disahkan semula.";
        FootballData.Match featured=s.featured(now);
        if(selected==FootballData.League.MALAYSIA)note+="\nKemas kini berkala. Sumber percuma boleh mengehadkan senarai perlawanan.";
        if(featured!=null&&featured.completed()&&now-featured.kickoff()>48*3_600_000L)note+="\nData terkini belum tersedia. Rekod lama ditunjukkan bersama tarikh asal.";
        int focusedRow=-1;for(int i=0;i<detailRows.getChildCount();i++)if(detailRows.getChildAt(i).hasFocus())focusedRow=i;
        detailNote.setText(note);detailRows.removeAllViews();
        List<FootballData.Match> ordered=FootballData.ordered(s.matches(),now,s.fetchedAt());
        if(ordered.isEmpty()){
            detailRows.addView(text(s.loading()?"Menyemak perlawanan…":s.fetchedAt()==0?"Data belum tersedia. Tekan Kemas kini untuk cuba semula.":"Tiada perlawanan diterbitkan dalam respons sumber. Jadual baharu belum disahkan.",16,WHITE));return;
        }
        for(FootballData.Match m:ordered){
            Card row=new Card(true);row.bind(selected.title,m,s,now);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(compact?92:106));p.bottomMargin=dp(9);detailRows.addView(row,p);
        }
        if(focusedRow>=0&&detailRows.getChildCount()>0)detailRows.getChildAt(Math.min(focusedRow,detailRows.getChildCount()-1)).requestFocus();
    }
    private TextView button(String title,Runnable action){
        TextView button=text(title,12,WHITE);button.setGravity(Gravity.CENTER);button.setPadding(dp(12),dp(8),dp(12),dp(8));button.setFocusable(true);button.setFocusableInTouchMode(true);button.setOnClickListener(v->action.run());focusBackground(button,10);button.setContentDescription(title);return button;
    }
    private void focusBackground(View view,int radius){
        view.setBackground(background(false,radius));view.setOnFocusChangeListener((v,focused)->v.setBackground(background(focused,radius)));
    }
    private GradientDrawable background(boolean focused,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(focused?0x29FFFFFF:0x14FFFFFF);d.setCornerRadius(dp(radius));if(focused)d.setStroke(dp(2),WHITE);return d;
    }
    /** Scoreboard card: league and status on top, one row per team with crest and score. */
    private final class Card extends LinearLayout {
        final TextView league,status;final Team home,away;final boolean detail;
        Card(boolean detail){
            super(activity);this.detail=detail;setOrientation(VERTICAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(16),dp(10),dp(16),dp(10));setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());focusBackground(this,14);
            LinearLayout top=new LinearLayout(activity);top.setGravity(Gravity.CENTER_VERTICAL);
            league=text("",compact?10:11,MUTED);league.setLetterSpacing(.08f);league.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));league.setMaxLines(1);top.addView(league,new LinearLayout.LayoutParams(-2,-2));
            status=text("",compact?10:11,MUTED);status.setGravity(Gravity.END);status.setMaxLines(1);status.setEllipsize(android.text.TextUtils.TruncateAt.END);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,-2,1);sp.leftMargin=dp(12);top.addView(status,sp);
            addView(top);space(this,compact?7:9);home=new Team(this);space(this,compact?4:6);away=new Team(this);
        }
        void bind(String title,FootballData.Match match,FootballData.Snapshot snapshot,long now){
            changed(league,detail?"":title.toUpperCase(new Locale("ms","MY")));status.setTextColor(MUTED);
            if(match==null){
                changed(status,"");home.empty(snapshot.loading()?"Menyemak perlawanan…":snapshot.error().isEmpty()?snapshot.fetchedAt()==0?"Data belum tersedia":"Jadual baharu belum diterbitkan":snapshot.error());away.row.setVisibility(GONE);
            }else{
                long verified=snapshot.error().isEmpty()?snapshot.fetchedAt():0;boolean live=match.live(now,verified);
                String state=detail?match.status(now,verified):match.shortStatus(now,verified);
                if(!snapshot.error().isEmpty())state+=" · luar talian";else if(snapshot.stale(now)&&!match.completed())state+=" · tersimpan";
                changed(status,live?"●  "+state:state);status.setTextColor(live?Accent.color:MUTED);
                int winner=match.winner();boolean scored=match.hasScore();
                home.bind(match.home(),match.homeLogo(),scored?match.homeScore():"",winner<0);
                away.bind(match.away(),match.awayLogo(),scored?match.awayScore():"",winner>0);away.row.setVisibility(VISIBLE);
            }
            String scoreText=match==null||!match.hasScore()?"":" "+match.score()+".";
            String desc=title+". "+(match==null?home.name.getText()+".":match.home()+" lawan "+match.away()+"."+scoreText+" "+match.status(now,snapshot.error().isEmpty()?snapshot.fetchedAt():0)+".")+" "+snapshot.checked()+". Tekan OK untuk butiran.";
            if(!desc.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(desc);
        }
    }
    private final class Team {
        final LinearLayout row;final Crest crest;final TextView name,score;
        Team(LinearLayout parent){
            row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);int size=dp(compact?20:24);
            crest=new Crest();row.addView(crest,new LinearLayout.LayoutParams(size,size));
            name=text("",compact?13:15,WHITE);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-2,1);np.leftMargin=dp(10);row.addView(name,np);
            score=text("",compact?15:18,WHITE);score.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));score.setGravity(Gravity.END);score.setMinWidth(dp(22));row.addView(score);
            parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        void bind(String team,String logo,String goals,boolean lost){
            changed(name,team);changed(score,goals);crest.set(team,logos.get(logo));crest.setVisibility(View.VISIBLE);
            int color=lost?MUTED:WHITE;name.setTextColor(color);score.setTextColor(color);
            name.setTypeface(Fonts.of(lost?"sans-serif":"sans-serif-medium",Typeface.NORMAL));
        }
        void empty(String message){changed(name,message);changed(score,"");crest.setVisibility(View.GONE);name.setTextColor(WHITE);name.setTypeface(Typeface.DEFAULT);}
    }
    /** Team crest, or a quiet monogram disc until (or unless) the crest is available. */
    private final class Crest extends View {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG|android.graphics.Paint.FILTER_BITMAP_FLAG);
        private String letters="";private android.graphics.Bitmap logo;boolean solid;
        Crest(){super(activity);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void set(String team,android.graphics.Bitmap bitmap){String next=FootballData.monogram(team);if(next.equals(letters)&&bitmap==logo)return;letters=next;logo=bitmap;invalidate();}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            float w=getWidth(),h=getHeight();
            if(solid){ // Opaque disc so two overlapping crests stay clean.
                paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(0xFF20282D);canvas.drawCircle(w/2,h/2,Math.min(w,h)/2,paint);
                paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(Math.max(2,w*.05f));paint.setColor(0xFF141A1E);canvas.drawCircle(w/2,h/2,Math.min(w,h)/2-paint.getStrokeWidth()/2,paint);paint.setStyle(android.graphics.Paint.Style.FILL);
                if(logo!=null){float inset=w*.18f,box=w-2*inset,scale=Math.min(box/logo.getWidth(),box/logo.getHeight());float lw=logo.getWidth()*scale,lh=logo.getHeight()*scale;canvas.drawBitmap(logo,null,new android.graphics.RectF((w-lw)/2,(h-lh)/2,(w+lw)/2,(h+lh)/2),paint);return;}
                paint.setColor(WHITE);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));paint.setTextSize(h*(letters.length()>1?.32f:.4f));
                android.graphics.Paint.FontMetrics fm=paint.getFontMetrics();canvas.drawText(letters,w/2,h/2-(fm.ascent+fm.descent)/2,paint);return;
            }
            if(logo!=null){float scale=Math.min(w/logo.getWidth(),h/logo.getHeight());float lw=logo.getWidth()*scale,lh=logo.getHeight()*scale;canvas.drawBitmap(logo,null,new android.graphics.RectF((w-lw)/2,(h-lh)/2,(w+lw)/2,(h+lh)/2),paint);return;}
            paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(0x24FFFFFF);canvas.drawCircle(w/2,h/2,Math.min(w,h)/2,paint);
            paint.setColor(WHITE);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));paint.setTextSize(h*(letters.length()>1?.36f:.44f));
            android.graphics.Paint.FontMetrics m=paint.getFontMetrics();canvas.drawText(letters,w/2,h/2-(m.ascent+m.descent)/2,paint);
        }
    }
    private static void changed(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private int dp(float value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color){TextView v=new TextView(activity);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setFontFeatureSettings("tnum");v.setIncludeFontPadding(false);return v;}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(activity);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void space(LinearLayout parent,int height){parent.addView(new View(activity),new LinearLayout.LayoutParams(1,dp(height)));}
}
