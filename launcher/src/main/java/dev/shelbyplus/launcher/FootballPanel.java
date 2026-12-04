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

/** Two quiet Home cards. Details are opt-in, scrollable and remote-friendly. */
final class FootballPanel {
    private static final int WHITE=0xFFF2F4F3,MUTED=0xFF8F9A9C,ACCENT=0xFFD0F590;
    private final Activity activity;
    private final boolean compact;
    private final FootballRepository repository;
    private final FootballLogos logos;
    private final LinearLayout home;
    private final Map<FootballData.League,Card> cards=new EnumMap<>(FootballData.League.class);
    private Dialog details;
    private LinearLayout detailRows;
    private TextView detailNote;
    private FootballData.League selected=FootballData.League.EPL;
    FootballPanel(Activity activity,boolean compact){
        this.activity=activity;this.compact=compact;repository=new FootballRepository(activity);logos=new FootballLogos(activity,dp(48));logos.onChanged(this::render);
        home=vertical();home.setGravity(Gravity.CENTER_VERTICAL);home.setClipChildren(false);
        TextView heading=text("BOLA SEPAK",10,MUTED);heading.setLetterSpacing(.16f);heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));home.addView(heading);space(home,10);
        for(FootballData.League league:FootballData.League.values()){
            Card card=new Card(false);card.setOnClickListener(v->show(league));cards.put(league,card);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(compact?92:108));p.bottomMargin=dp(8);home.addView(card,p);
        }
        home.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int available=(b-t)-dp(30),height=Math.max(dp(80),Math.min(dp(compact?92:108),available/2));
            for(Card card:cards.values()){android.view.ViewGroup.LayoutParams params=card.getLayoutParams();if(params.height!=height){params.height=height;card.setLayoutParams(params);}}
        });
        render();
    }
    View homeView(){return home;}
    View first(){return cards.get(FootballData.League.EPL);}
    View last(){return cards.get(FootballData.League.MALAYSIA);}
    void navigation(View above,View below){
        first().setNextFocusUpId(above.getId());first().setNextFocusDownId(last().getId());
        last().setNextFocusUpId(first().getId());last().setNextFocusDownId(below.getId());
        for(Card c:cards.values()){c.setNextFocusLeftId(c.getId());c.setNextFocusRightId(c.getId());}
    }
    void refresh(){repository.refresh(false,this::render);render();}
    void close(){if(details!=null)details.dismiss();repository.close();logos.close();}
    private void render(){
        if(activity.isDestroyed()||activity.isFinishing())return;
        long now=System.currentTimeMillis();
        for(FootballData.League league:FootballData.League.values()){
            FootballData.Snapshot s=repository.snapshot(league);cards.get(league).bind(league.title,s.featured(now),s,now);
        }
        if(details!=null&&details.isShowing())renderDetails();
    }
    private void show(FootballData.League league){
        selected=league;details=new Dialog(activity);details.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=vertical();box.setBackgroundColor(0xFF111619);box.setPadding(dp(24),dp(20),dp(24),dp(18));
        TextView title=text("Bola sepak",26,WHITE);title.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));box.addView(title);space(box,12);
        LinearLayout controls=new LinearLayout(activity);controls.setGravity(Gravity.CENTER_VERTICAL);
        for(FootballData.League tab:FootballData.League.values()){
            TextView button=button(tab.title,()->{selected=tab;renderDetails();});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(38),1);p.rightMargin=dp(8);controls.addView(button,p);
        }
        controls.addView(button("Kemas kini",()->{repository.refresh(true,this::render);render();}));
        TextView close=button("Tutup",()->details.dismiss());LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(38));cp.leftMargin=dp(8);controls.addView(close,cp);box.addView(controls);
        space(box,10);detailNote=text("",11,MUTED);detailNote.setLineSpacing(dp(3),1);box.addView(detailNote);space(box,12);
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);detailRows=vertical();scroll.addView(detailRows);box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        space(box,8);box.addView(text("ESPN / TheSportsDB · Masa MYT · Kemas kini mengikut liputan sumber.",10,MUTED));
        details.setContentView(box);details.setOnDismissListener(d->{details=null;detailRows=null;detailNote=null;cards.get(selected).requestFocus();});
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
            league=text("",compact?10:11,MUTED);league.setLetterSpacing(.08f);league.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));league.setMaxLines(1);top.addView(league,new LinearLayout.LayoutParams(-2,-2));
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
                changed(status,live?"●  "+state:state);status.setTextColor(live?ACCENT:MUTED);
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
            score=text("",compact?15:18,WHITE);score.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));score.setGravity(Gravity.END);score.setMinWidth(dp(22));row.addView(score);
            parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        void bind(String team,String logo,String goals,boolean lost){
            changed(name,team);changed(score,goals);crest.set(team,logos.get(logo));crest.setVisibility(View.VISIBLE);
            int color=lost?MUTED:WHITE;name.setTextColor(color);score.setTextColor(color);
            name.setTypeface(Typeface.create(lost?"sans-serif":"sans-serif-medium",Typeface.NORMAL));
        }
        void empty(String message){changed(name,message);changed(score,"");crest.setVisibility(View.GONE);name.setTextColor(WHITE);name.setTypeface(Typeface.DEFAULT);}
    }
    /** Team crest, or a quiet monogram disc until (or unless) the crest is available. */
    private final class Crest extends View {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG|android.graphics.Paint.FILTER_BITMAP_FLAG);
        private String letters="";private android.graphics.Bitmap logo;
        Crest(){super(activity);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void set(String team,android.graphics.Bitmap bitmap){String next=FootballData.monogram(team);if(next.equals(letters)&&bitmap==logo)return;letters=next;logo=bitmap;invalidate();}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            float w=getWidth(),h=getHeight();
            if(logo!=null){float scale=Math.min(w/logo.getWidth(),h/logo.getHeight());float lw=logo.getWidth()*scale,lh=logo.getHeight()*scale;canvas.drawBitmap(logo,null,new android.graphics.RectF((w-lw)/2,(h-lh)/2,(w+lw)/2,(h+lh)/2),paint);return;}
            paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(0x24FFFFFF);canvas.drawCircle(w/2,h/2,Math.min(w,h)/2,paint);
            paint.setColor(WHITE);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setTextSize(h*(letters.length()>1?.36f:.44f));
            android.graphics.Paint.FontMetrics m=paint.getFontMetrics();canvas.drawText(letters,w/2,h/2-(m.ascent+m.descent)/2,paint);
        }
    }
    private static void changed(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private int dp(float value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color){TextView v=new TextView(activity);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setFontFeatureSettings("tnum");v.setIncludeFontPadding(false);return v;}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(activity);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void space(LinearLayout parent,int height){parent.addView(new View(activity),new LinearLayout.LayoutParams(1,dp(height)));}
}
