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
    private final LinearLayout home;
    private final Map<FootballData.League,Card> cards=new EnumMap<>(FootballData.League.class);
    private Dialog details;
    private LinearLayout detailRows;
    private TextView detailNote;
    private FootballData.League selected=FootballData.League.EPL;
    FootballPanel(Activity activity,boolean compact){
        this.activity=activity;this.compact=compact;repository=new FootballRepository(activity);
        home=vertical();home.setGravity(Gravity.CENTER_VERTICAL);home.setClipChildren(false);
        TextView heading=text("BOLA SEPAK",10,MUTED);heading.setLetterSpacing(.16f);heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));home.addView(heading);space(home,9);
        for(FootballData.League league:FootballData.League.values()){
            Card card=new Card();card.setOnClickListener(v->show(league));cards.put(league,card);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(compact?83:99));p.bottomMargin=dp(8);home.addView(card,p);
        }
        TextView source=text("Waktu Malaysia  ·  OK untuk butiran",compact?9:10,MUTED);source.setAlpha(.8f);home.addView(source);
        home.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int available=(b-t)-dp(44),height=Math.max(dp(64),Math.min(dp(compact?83:99),available/2));
            for(Card card:cards.values()){card.status.setMaxLines(height<dp(78)?1:2);android.view.ViewGroup.LayoutParams params=card.getLayoutParams();if(params.height!=height){params.height=height;card.setLayoutParams(params);}}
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
    void close(){if(details!=null)details.dismiss();repository.close();}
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
            Card row=new Card();row.bind(selected.title,m,s,now);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(compact?86:100));p.bottomMargin=dp(9);detailRows.addView(row,p);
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
    private final class Card extends LinearLayout {
        final TextView league,teams,score,status;
        Card(){
            super(activity);setOrientation(VERTICAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(16),dp(10),dp(16),dp(10));setFocusable(true);setFocusableInTouchMode(true);setId(View.generateViewId());focusBackground(this,13);
            league=text("",compact?10:11,MUTED);addView(league);space(this,5);
            LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);
            teams=text("",compact?13:16,WHITE);teams.setMaxLines(1);teams.setEllipsize(android.text.TextUtils.TruncateAt.END);teams.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));row.addView(teams,new LinearLayout.LayoutParams(0,-2,1));
            score=text("",compact?17:21,WHITE);score.setPadding(dp(8),0,0,0);score.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));row.addView(score);addView(row);
            space(this,5);status=text("",compact?9:11,MUTED);status.setMaxLines(2);status.setEllipsize(android.text.TextUtils.TruncateAt.END);addView(status);
        }
        void bind(String title,FootballData.Match match,FootballData.Snapshot snapshot,long now){
            changed(league,title.toUpperCase(new Locale("ms","MY"))+(snapshot.fetchedAt()>0?"  ·  "+FootballData.time(snapshot.fetchedAt())+" MYT":""));status.setTextColor(MUTED);
            if(match==null){changed(teams,snapshot.loading()?"Menyemak perlawanan…":"Data belum tersedia");changed(score,"");changed(status,snapshot.error().isEmpty()?snapshot.fetchedAt()==0?"Keputusan & jadual perlawanan":"Jadual baharu belum diterbitkan":snapshot.error());}
            else{
                changed(teams,match.home()+"  /  "+match.away());changed(score,match.score());
                long verified=snapshot.error().isEmpty()?snapshot.fetchedAt():0;
                String state=match.status(now,verified);
                if(!snapshot.error().isEmpty())state+=" · Luar talian / sumber gagal";
                else if(snapshot.stale(now))state+=" · Tersimpan";
                changed(status,state);status.setTextColor(match.live(now,verified)?ACCENT:MUTED);
            }
            String desc=title+". "+teams.getText()+". "+score.getText()+". "+status.getText()+". "+snapshot.checked()+". Tekan OK untuk butiran.";
            if(!desc.contentEquals(getContentDescription()==null?"":getContentDescription()))setContentDescription(desc);
        }
    }
    private static void changed(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private int dp(float value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color){TextView v=new TextView(activity);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setFontFeatureSettings("tnum");v.setIncludeFontPadding(false);return v;}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(activity);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void space(LinearLayout parent,int height){parent.addView(new View(activity),new LinearLayout.LayoutParams(1,dp(height)));}
}
