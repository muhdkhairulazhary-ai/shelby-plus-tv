package dev.shelbyplus.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The first-run wizard (Mockups D, E, F): welcome, prayer zone, football team, wallpaper,
 * "Jadikan Home" in one press, and four remote tips. Every step can be skipped and changed
 * later in Tetapan; BACK goes to the step before.
 */
final class SetupWizard {
    interface Host {
        String zone(); void zone(String code);
        String teamId(); void team(String id,String name);
        String wallpaper(); void wallpaper(String key);
        void finished();
    }
    private static final int WHITE=0xFFF2F4F3,MUTED=0xB3E6EBEE,FAINT=0x80E6EBEE,INK=0xFF0B0E10,BLUE=0xFF5AC8FA,GREEN=0xFF30D158,RED=0xFFFF6B5E;
    static final int STEPS=6;
    private final Activity activity;private final float unit;private final Host host;
    private Dialog dialog;private FrameLayout root;private LinearLayout card;private final List<View> dots=new ArrayList<>();
    private int step;private MalaysiaZones.State state;private boolean homeRunning;
    private final View[] homeRows=new View[5];private final int[] homeState=new int[5];private final String[] homeNote=new String[5];
    private TextView homeButton,homeMessage;

    SetupWizard(Activity activity,float unit,Host host){this.activity=activity;this.unit=unit;this.host=host;}
    // Laid out on a 960-wide grid; MainActivity's unit is screen height / 720.
    private int u(float v){return Math.round(v*unit*1.33f);}
    boolean showing(){return dialog!=null&&dialog.isShowing();}

    void open(){
        if(activity.isFinishing()||showing())return;
        dialog=new Dialog(activity,android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        root=new FrameLayout(activity);root.setBackgroundColor(0xC705080C);
        LinearLayout column=new LinearLayout(activity);column.setOrientation(LinearLayout.VERTICAL);column.setGravity(Gravity.CENTER_HORIZONTAL);column.setClipChildren(false);
        LinearLayout dotRow=new LinearLayout(activity);
        for(int i=0;i<STEPS;i++){View d=new View(activity);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(u(23),u(3));if(i>0)lp.leftMargin=u(6);dotRow.addView(d,lp);dots.add(d);}
        column.addView(dotRow);
        card=new LinearLayout(activity);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(u(32),u(28),u(32),u(26));card.setClipChildren(false);card.setClipToPadding(false);
        card.setBackground(new Glass(card,u(26),Math.max(1,u(1))).tint(0xC20E141A));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(u(590),-2);cp.topMargin=u(18);column.addView(card,cp);
        root.addView(column,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        dialog.setContentView(root);
        dialog.setCancelable(false);
        dialog.setOnKeyListener((d,key,e)->{
            UiSound.key(dialog.getWindow(),e);
            if(key==KeyEvent.KEYCODE_BACK&&e.getAction()==KeyEvent.ACTION_UP){back();return true;}
            return key==KeyEvent.KEYCODE_BACK;});
        dialog.show();
        show(0);
    }
    void dismiss(){try{if(dialog!=null)dialog.dismiss();}catch(RuntimeException ignored){}dialog=null;}

    /** The Home key was pressed while the wizard was open (the "test" row of Jadikan Home). */
    void homePressed(){if(step==4&&homeState[HomeSetup.TEST]==HomeSetup.RUNNING){setHome(HomeSetup.TEST,HomeSetup.DONE,"berjaya");homeButton.setText("Teruskan");homeMessage.setText("Butang Home kini membuka Shelby+.");}}

    private void back(){
        if(step==1&&state!=null){state=null;pickState=true;show(1);return;}
        if(step==2)pickState=false;
        if(step>0&&!homeRunning)show(step-1);
    }
    private void finish(){dismiss();host.finished();}

    private void show(int at){
        step=at;card.removeAllViews();
        for(int i=0;i<dots.size();i++){GradientDrawable g=new GradientDrawable();g.setCornerRadius(u(2));g.setColor(i==at?BLUE:i<at?0xFF3A8FB7:0x40FFFFFF);dots.get(i).setBackground(g);}
        switch(at){
            case 0:welcome();break;
            case 1:zone();break;
            case 2:team();break;
            case 3:wallpaper();break;
            case 4:home();break;
            default:tips();break;
        }
    }
    // ---------- steps ----------
    private void welcome(){
        header("Selamat datang ke Shelby+","Launcher TV untuk rumah Malaysia. Kita sediakan dalam satu minit: waktu solat, pasukan bola, wallpaper dan butang Home.");
        LinearLayout list=new LinearLayout(activity);list.setOrientation(LinearLayout.VERTICAL);
        String[][] items={{"Waktu solat & azan","Ikut zon JAKIM anda, azan dimuat turun sendiri"},{"Bola sepak","Perlawanan dan skor pasukan kegemaran"},{"Radio Malaysia","IKIMfm, RTM, Traxx FM dan banyak lagi"},{"Remote telefon","Kawal TV dari telefon, imbas kod QR"}};
        for(String[] it:items){LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,u(7),0,u(7));
            View dot=new View(activity);GradientDrawable g=new GradientDrawable();g.setShape(GradientDrawable.OVAL);g.setColor(BLUE);dot.setBackground(g);row.addView(dot,new LinearLayout.LayoutParams(u(7),u(7)));
            LinearLayout t=new LinearLayout(activity);t.setOrientation(LinearLayout.VERTICAL);t.addView(text(it[0],16,WHITE,"sans-serif-medium"));TextView s=text(it[1],12.5f,MUTED,"sans-serif");s.setPadding(0,u(2),0,0);t.addView(s);
            LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,-2);tp.leftMargin=u(14);row.addView(t,tp);list.addView(row);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=u(16);card.addView(list,lp);
        footer("◀ ▶ pilih  ·  OK teruskan","Boleh ubah semua dalam Tetapan",
            button("Langkau semua",false,this::finish),button("Mula",true,()->show(1)));
    }
    private boolean pickState;
    private void zone(){
        String current=host.zone();
        if(state==null&&!pickState&&!current.isEmpty())for(MalaysiaZones.State s:MalaysiaZones.STATES)for(MalaysiaZones.Zone z:s.zones())if(z.code().equals(current))state=s;
        if(state==null){
            header("Di mana anda tinggal?","Untuk waktu solat, azan dan cuaca. Pilih negeri dahulu.");
            List<View> tiles=new ArrayList<>();View focus=null;
            for(MalaysiaZones.State s:MalaysiaZones.STATES){boolean on=false;for(MalaysiaZones.Zone z:s.zones())if(z.code().equals(current))on=true;
                View t=choice(s.name(),s.zones().length==1?s.zones()[0].areas():s.zones().length+" zon",on,()->{state=s;pickState=false;show(1);});tiles.add(t);if(focus==null||on)focus=t;}
            tiles.add(choice("Langkau","Boleh pilih nanti dalam Tetapan",false,()->show(2)));
            grid(tiles,4,u(48));
            footer("◀ ▶ ▲ ▼ pilih  ·  OK teruskan  ·  BACK langkah sebelum","Seterusnya: zon");
            focus(focus);return;
        }
        header("Di mana anda tinggal?","Untuk waktu solat, azan dan cuaca. "+state.name()+" dipilih — pilih zon anda.");
        List<View> tiles=new ArrayList<>();View focus=null;
        for(MalaysiaZones.Zone z:state.zones()){boolean on=z.code().equals(current);View t=choice(z.code(),z.areas(),on,()->{host.zone(z.code());show(2);});tiles.add(t);if(focus==null||on)focus=t;}
        tiles.add(choice("‹ Tukar negeri","Sekarang: "+state.name(),false,()->{state=null;pickState=true;show(1);}));
        tiles.add(choice("Langkau","Boleh pilih nanti dalam Tetapan",false,()->show(2)));
        grid(tiles,3,u(56));
        footer("◀ ▶ ▲ ▼ pilih  ·  OK teruskan  ·  BACK langkah sebelum","Seterusnya: pasukan bola");
        focus(focus);
    }
    private void team(){
        header("Pasukan kegemaran anda?","Perlawanan, skor dan pemberitahuan gol di Home. Liga Super Malaysia.");
        String current=host.teamId();List<View> tiles=new ArrayList<>();View focus=null;
        for(String[] t:TeamData.FALLBACK_TEAMS){boolean on=t[0].equals(current);View v=choice(TeamData.shortName(t[1]),t[1],on,()->{host.team(t[0],t[1]);show(3);});tiles.add(v);if(focus==null||on)focus=v;}
        tiles.add(choice("Langkau","Kekal "+TeamData.shortName(new LauncherPreferences(activity).teamName()),false,()->show(3)));
        grid(tiles,4,u(48));focus(focus);
        footer("◀ ▶ ▲ ▼ pilih  ·  OK teruskan  ·  BACK langkah sebelum","Seterusnya: wallpaper");
    }
    private void wallpaper(){
        header("Pilih wallpaper","Gunung & tasik ialah rupa Shelby+. Gambar lain atau gambar sendiri boleh dipilih dalam Tetapan.");
        String[][] walls={{HomeScene.GUNUNG,"Gunung & tasik"},{HomeScene.MASJID,"Masjid senja"},{HomeScene.HUTAN,"Hutan hujan"},{HomeScene.PANTAI,"Pantai malam"},
            {HomeScene.SAWAH,"Sawah senja"},{HomeScene.BANDAR,"Bandar malam"},{HomeScene.BUKIT,"Bukit pagi"},{Wallpapers.AUTO,"Ikut waktu solat"}};
        String current=host.wallpaper();List<View> tiles=new ArrayList<>();View focus=null;
        for(String[] w:walls){boolean on=w[0].equals(current);View v=thumb(w[0],w[1],on,()->{host.wallpaper(w[0]);show(4);});tiles.add(v);if(focus==null||on)focus=v;}
        grid(tiles,4,u(92));focus(focus);
        footer("◀ ▶ ▲ ▼ pilih  ·  OK teruskan  ·  BACK langkah sebelum","Seterusnya: butang Home");
    }
    private void home(){
        header("Jadikan Shelby+ butang Home","Sekali tekan. Shelby+ buat semuanya sendiri — boleh undo bila-bila masa.");
        boolean already=HomeSetup.isHome(activity)&&HomeSetup.activeLaunchers(activity).isEmpty();
        String[] labels={"Sambung ke TV (ADB)","Tetapkan Shelby+ sebagai Home","Matikan launcher asal supaya tak ambil alih","Elak skrin pemulihan Google TV","Uji: tekan butang Home pada remote"};
        String[] notes={"Pilihan pembangun → Network debugging","set-home-activity","launcherx · tvlauncher","setupwraith · Google TV sahaja","menunggu…"};
        LinearLayout list=new LinearLayout(activity);list.setOrientation(LinearLayout.VERTICAL);
        for(int i=0;i<5;i++){if(!homeRunning){homeState[i]=already&&i<4?HomeSetup.DONE:HomeSetup.WAITING;homeNote[i]=already&&i<4?"sedia":notes[i];}
            if(already&&i==HomeSetup.TEST&&!homeRunning){homeState[i]=HomeSetup.RUNNING;homeNote[i]="tekan Home pada remote";}
            homeRows[i]=homeRow(i,labels[i]);list.addView(homeRows[i]);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=u(14);card.addView(list,lp);
        homeMessage=text(already?"Shelby+ sudah menjadi Home. Tekan butang Home pada remote untuk menguji.":"Perlu \"Network debugging\" (Pilihan pembangun). Undo: Tetapan → ADB Tools → Pulihkan launcher asal. Pulihkan dahulu sebelum kemas kini sistem atau set semula kilang.",12.5f,FAINT,"sans-serif");
        homeMessage.setLineSpacing(u(2),1);
        homeButton=button(already?"Teruskan":"Tetapkan sekarang",true,()->{
            if(homeRunning)return;
            if(homeButton.getText().toString().equals("Teruskan")){show(5);return;}
            runHome();});
        TextView skip=button("Langkau",false,()->{if(!homeRunning)show(5);});
        LinearLayout foot=new LinearLayout(activity);foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.addView(homeMessage,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);bp.leftMargin=u(14);foot.addView(skip,bp);
        LinearLayout.LayoutParams bp2=new LinearLayout.LayoutParams(-2,-2);bp2.leftMargin=u(10);foot.addView(homeButton,bp2);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.topMargin=u(18);card.addView(foot,fp);
        focus(homeButton);
    }
    private void runHome(){
        homeRunning=true;homeButton.setText("Sedang menetapkan…");homeButton.setAlpha(.7f);
        for(int i=0;i<5;i++)setHome(i,HomeSetup.WAITING,i==HomeSetup.TEST?"menunggu…":"");
        HomeSetup.run(activity,new HomeSetup.Progress(){
            @Override public void step(int s,int st,String note){if(dialog!=null)setHome(s,st,note);}
            @Override public void finished(String problem){if(dialog==null)return;homeRunning=false;homeButton.setAlpha(1f);
                if(problem==null){homeButton.setText("Teruskan");homeMessage.setText("Siap. Tekan butang Home pada remote untuk menguji. Undo: Tetapan → ADB Tools → Pulihkan launcher asal.");}
                else{homeButton.setText("Cuba lagi");homeMessage.setText(problem.length()>220?problem.substring(0,220)+"…":problem);}
                homeButton.requestFocus();}
        });
        homeButton.setOnClickListener(v->{if(homeRunning)return;if(homeButton.getText().toString().equals("Teruskan"))show(5);else runHome();});
    }
    private void setHome(int i,int st,String note){homeState[i]=st;if(note!=null&&!note.isEmpty())homeNote[i]=note;if(homeRows[i]!=null){ViewGroup row=(ViewGroup)homeRows[i];row.getChildAt(0).invalidate();((TextView)row.getChildAt(2)).setText(homeNote[i]);}}
    private void tips(){
        header("4 petua remote","Itu sahaja yang perlu diingat.");
        String[][] tips={{"Tahan OK","Pilihan app","Pindah, sorok, buang dari Home"},{"▼","Teruskan menonton","Dari barisan app, tekan bawah"},
            {"◀","Muzik sedang main","Kiri dari app pertama"},{"QR","Remote telefon","Menu Remote → imbas dengan kamera"}};
        LinearLayout grid=new LinearLayout(activity);grid.setOrientation(LinearLayout.VERTICAL);
        for(int r=0;r<2;r++){LinearLayout row=new LinearLayout(activity);
            for(int c=0;c<2;c++){String[] t=tips[r*2+c];LinearLayout cell=new LinearLayout(activity);cell.setGravity(Gravity.CENTER_VERTICAL);
                TextView key=text(t[0],t[0].length()>2?13:17,WHITE,"sans-serif-medium");key.setGravity(Gravity.CENTER);GradientDrawable g=new GradientDrawable();g.setCornerRadius(u(10));g.setColor(0x24FFFFFF);g.setStroke(Math.max(1,u(1)),0x26FFFFFF);key.setBackground(g);
                cell.addView(key,new LinearLayout.LayoutParams(u(60),u(40)));
                LinearLayout words=new LinearLayout(activity);words.setOrientation(LinearLayout.VERTICAL);words.addView(text(t[1],15,WHITE,"sans-serif-medium"));TextView s=text(t[2],11.5f,MUTED,"sans-serif");s.setPadding(0,u(3),0,0);words.addView(s);
                LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-2,-2);wp.leftMargin=u(13);cell.addView(words,wp);
                row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));}
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);if(r>0)rp.topMargin=u(16);grid.addView(row,rp);}
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,-2);gp.topMargin=u(18);card.addView(grid,gp);
        TextView go=button("Mula guna Shelby+",true,this::finish);
        footer("Boleh ulang wizard: Tetapan → Tentang → Persediaan semula",null,go);
        focus(go);
    }
    // ---------- pieces ----------
    private void header(String title,String subtitle){
        TextView eyebrow=text("LANGKAH "+(step+1)+" DARI "+STEPS,11,MUTED,"sans-serif-medium");eyebrow.setLetterSpacing(.16f);card.addView(eyebrow);
        TextView t=text(title,28,WHITE,"sans-serif-medium");t.setPadding(0,u(8),0,0);card.addView(t);
        if(!subtitle.isEmpty()){TextView s=text(subtitle,14,MUTED,"sans-serif");s.setPadding(0,u(8),0,0);s.setLineSpacing(u(2),1);card.addView(s);}
    }
    private void footer(String hint,String next,TextView... buttons){
        LinearLayout foot=new LinearLayout(activity);foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.addView(text(hint,12,FAINT,"sans-serif"),new LinearLayout.LayoutParams(0,-2,1));
        if(next!=null&&buttons.length==0)foot.addView(text(next,12,FAINT,"sans-serif"));
        for(int i=0;i<buttons.length;i++){LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);bp.leftMargin=u(10);foot.addView(buttons[i],bp);}
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.topMargin=u(20);card.addView(foot,fp);
        if(buttons.length>0)focus(buttons[buttons.length-1]);
    }
    private void grid(List<View> tiles,int columns,int height){
        LinearLayout g=new LinearLayout(activity);g.setOrientation(LinearLayout.VERTICAL);g.setClipChildren(false);
        for(int i=0;i<tiles.size();i+=columns){LinearLayout row=new LinearLayout(activity);row.setClipChildren(false);
            for(int c=0;c<columns;c++){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,height,1);if(c>0)lp.leftMargin=u(8);
                if(i+c<tiles.size())row.addView(tiles.get(i+c),lp);else row.addView(new View(activity),lp);}
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);if(i>0)rp.topMargin=u(8);g.addView(row,rp);}
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,-2);gp.topMargin=u(16);card.addView(g,gp);
    }
    private void focus(View v){if(v!=null)v.post(v::requestFocus);}
    /** A choice tile: white with dark text when focused (Apple TV), a soft glass tile otherwise; ✓ marks the current choice. */
    private View choice(String title,String sub,boolean current,Runnable click){
        LinearLayout tile=new LinearLayout(activity);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER_VERTICAL);tile.setPadding(u(13),u(6),u(13),u(6));
        tile.setFocusable(true);tile.setClickable(true);
        TextView t=text((current?"✓ ":"")+title,15,WHITE,"sans-serif-medium");t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);tile.addView(t);
        TextView s=text(sub,11,MUTED,"sans-serif");s.setMaxLines(2);s.setEllipsize(TextUtils.TruncateAt.END);s.setPadding(0,u(3),0,0);tile.addView(s);
        GradientDrawable g=new GradientDrawable();g.setCornerRadius(u(13));tile.setBackground(g);
        Runnable paint=()->{boolean f=tile.isFocused();g.setColor(f?0xFFF2F4F3:current?0x38FFFFFF:0x1FFFFFFF);g.setStroke(Math.max(1,u(1)),f?0x00FFFFFF:current?0x66FFFFFF:0x1FFFFFFF);t.setTextColor(f?INK:WHITE);s.setTextColor(f?0xCC0B0E10:MUTED);};
        paint.run();
        tile.setOnFocusChangeListener((v,f)->{paint.run();v.animate().scaleX(f?1.04f:1f).scaleY(f?1.04f:1f).setDuration(140).start();});
        tile.setOnClickListener(v->click.run());
        tile.setContentDescription(title+", "+sub+(current?", dipilih":""));
        return tile;
    }
    private View thumb(String key,String label,boolean current,Runnable click){
        LinearLayout tile=new LinearLayout(activity);tile.setOrientation(LinearLayout.VERTICAL);tile.setFocusable(true);tile.setClickable(true);tile.setPadding(u(4),u(4),u(4),u(4));
        ImageView img=new ImageView(activity);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setClipToOutline(true);
        GradientDrawable ig=new GradientDrawable();ig.setCornerRadius(u(9));ig.setColor(0xFF1B2430);img.setBackground(ig);
        String scene=key.equals(Wallpapers.AUTO)?HomeScene.BUKIT:key;
        new Thread(()->{Bitmap b=load(Wallpapers.asset(scene));if(b!=null)img.post(()->img.setImageBitmap(b));}).start();
        tile.addView(img,new LinearLayout.LayoutParams(-1,0,1));
        TextView t=text((current?"✓ ":"")+label,12.5f,WHITE,"sans-serif-medium");t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);t.setPadding(u(4),u(5),u(4),u(2));tile.addView(t);
        GradientDrawable g=new GradientDrawable();g.setCornerRadius(u(12));tile.setBackground(g);
        Runnable paint=()->{boolean f=tile.isFocused();g.setColor(f?0xFFF2F4F3:current?0x38FFFFFF:0x14FFFFFF);t.setTextColor(f?INK:WHITE);};
        paint.run();
        tile.setOnFocusChangeListener((v,f)->{paint.run();v.animate().scaleX(f?1.05f:1f).scaleY(f?1.05f:1f).setDuration(140).start();});
        tile.setOnClickListener(v->click.run());tile.setContentDescription("Wallpaper "+label+(current?", dipilih":""));
        return tile;
    }
    private Bitmap load(String asset){
        try(InputStream in=activity.getAssets().open(asset)){BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=8;return BitmapFactory.decodeStream(in,null,o);}catch(Exception e){return null;}
    }
    private View homeRow(int i,String label){
        LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,u(9),0,u(9));
        Badge b=new Badge(i);row.addView(b,new LinearLayout.LayoutParams(u(19),u(19)));
        TextView t=text(label,15,WHITE,"sans-serif");LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-2,1);tp.leftMargin=u(14);row.addView(t,tp);
        TextView n=text(homeNote[i]==null?"":homeNote[i],11.5f,FAINT,"sans-serif");row.addView(n);
        return row;
    }
    /** The round status mark of a Jadikan Home row: number, spinner dots, ✓ or ✕. */
    private final class Badge extends View {
        private final int index;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Badge(int index){super(activity);this.index=index;}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),r=Math.min(w,h)/2f;int st=homeState[index];
            p.setStyle(Paint.Style.FILL);p.setColor(st==HomeSetup.DONE?GREEN:st==HomeSetup.FAILED?RED:st==HomeSetup.RUNNING?BLUE:st==HomeSetup.SKIPPED?0x33FFFFFF:0x26FFFFFF);
            c.drawCircle(w/2,h/2,r,p);
            p.setColor(st==HomeSetup.WAITING||st==HomeSetup.SKIPPED?WHITE:0xFFFFFFFF);
            if(st==HomeSetup.DONE){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(r*.22f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);Path k=new Path();k.moveTo(w/2-r*.42f,h/2);k.lineTo(w/2-r*.1f,h/2+r*.32f);k.lineTo(w/2+r*.45f,h/2-r*.32f);c.drawPath(k,p);}
            else if(st==HomeSetup.FAILED){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(r*.22f);p.setStrokeCap(Paint.Cap.ROUND);float d=r*.36f;c.drawLine(w/2-d,h/2-d,w/2+d,h/2+d,p);c.drawLine(w/2+d,h/2-d,w/2-d,h/2+d,p);}
            else if(st==HomeSetup.RUNNING){p.setStyle(Paint.Style.FILL);for(int i=-1;i<=1;i++)c.drawCircle(w/2+i*r*.42f,h/2,r*.12f,p);}
            else if(st==HomeSetup.SKIPPED){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(r*.18f);c.drawLine(w/2-r*.4f,h/2,w/2+r*.4f,h/2,p);}
            else{p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(r*1.1f);p.setTypeface(Fonts.of("sans-serif-medium",Typeface.NORMAL));Paint.FontMetrics m=p.getFontMetrics();c.drawText(String.valueOf(index+1),w/2,h/2-(m.ascent+m.descent)/2,p);}
        }
    }
    private TextView button(String label,boolean primary,Runnable click){
        TextView b=text(label,15,primary?INK:WHITE,"sans-serif-medium");b.setPadding(u(17),u(9),u(17),u(9));b.setFocusable(true);b.setClickable(true);b.setGravity(Gravity.CENTER);
        GradientDrawable g=new GradientDrawable();g.setCornerRadius(u(22));b.setBackground(g);
        Runnable paint=()->{boolean f=b.isFocused();g.setColor(f?0xFFFFFFFF:primary?0xD9F2F4F3:0x29FFFFFF);b.setTextColor(f||primary?INK:WHITE);};
        paint.run();
        b.setOnFocusChangeListener((v,f)->{paint.run();v.animate().scaleX(f?1.06f:1f).scaleY(f?1.06f:1f).setDuration(140).start();});
        b.setOnClickListener(v->click.run());
        return b;
    }
    private TextView text(String value,float size,int color,String face){TextView t=new TextView(activity);t.setText(value);t.setTextColor(color);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(size));t.setTypeface(Fonts.of(face,Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}
}
