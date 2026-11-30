package dev.shelbyplus.tv;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

public final class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TextView status,prayers;
    private final Runnable update=new Runnable(){public void run(){if(status!=null){Store s=Store.get(MainActivity.this);org.json.JSONObject p=s.profile();long left=Policy.remaining(p.optInt("minutes"),p.optInt("bonus"),p.optLong("usedMs"));String statusText=LocalTime.now(Policy.ZONE).format(DateTimeFormatter.ofPattern("HH:mm"))+"   ·   "+p.optString("name")+"   ·   Baki "+((left+59999)/60000)+" minit\n"+(MonitorService.current==null?"Kawalan luar Shelby belum aktif — hidupkan Accessibility":"Kawalan keluarga aktif")+"   ·   "+(PanelService.running()?PanelService.address():"Panel iPhone dimatikan");status.setText(statusText);prayers.setText(Prayer.summary(MainActivity.this));}handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){super.onCreate(b);render();if(Store.get(this).flag("panelEnabled"))PanelService.start(this);Prayer.schedule(this);}
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(update);handler.post(update);}
    @Override protected void onPause(){handler.removeCallbacks(update);super.onPause();}
    private void render(){
        LinearLayout box=Ui.page(this);Ui.title(box,"Shelby+ TV");Ui.note(box,"Ruang keluarga. Masa yang lebih bermakna.");
        status=Ui.text(this,"",18);box.addView(status);prayers=Ui.text(this,"",20);prayers.setTextColor(Ui.LIME);box.addView(prayers);
        Ui.button(box,"Ibu bapa · PIN & sambung iPhone",()->Ui.pin(this,this::parents));
        Ui.title(box,"Aplikasi keluarga");
        GridLayout grid=new GridLayout(this);grid.setColumnCount(4);box.addView(grid);
        int width=(getResources().getDisplayMetrics().widthPixels-Ui.dp(this,100))/4;
        for(Apps.App app:Apps.list(this)){
            Button button=Ui.button(this,app.name(),()->GateActivity.open(this,app.pkg()));
            GridLayout.LayoutParams p=new GridLayout.LayoutParams();p.width=width;p.height=Ui.dp(this,76);p.setMargins(4,4,4,4);button.setLayoutParams(p);grid.addView(button);
        }
        Ui.note(box,"Versi awal 0.1.0 · Zon masa Malaysia · Google TV kekal dipasang dan aktif.");
    }
    private void parents(){
        Store s=Store.get(this);LinearLayout b=Ui.page(this);Ui.title(b,"Untuk ibu bapa");
        Ui.note(b,"1. Hidupkan Accessibility untuk kuiz dan had pada aplikasi terpilih. Shelby hanya membaca nama aplikasi, bukan kandungan skrin. Boleh dimatikan semula dalam tetapan Android.");
        Ui.button(b,"Buka tetapan Accessibility",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        Ui.note(b,"2. Panel iPhone menggunakan HTTP pada Wi-Fi rumah. Gunakan rangkaian dipercayai sahaja. Jangan buka port pada router. iPhone dan TV mesti pada Wi-Fi yang sama.");
        Ui.button(b,"Hidupkan panel & paparkan kod padanan",()->{
            s.set("panelEnabled",true);PanelService.start(this);String code=PanelService.newCode();
            new AlertDialog.Builder(this).setTitle("Padankan iPhone").setMessage("Buka Safari:\n"+PanelService.address()+"\n\nKod: "+code+"\nSah 5 minit. Padanan baharu menggantikan telefon lama.\n\nJika URL belum tersedia, tunggu dan buka semula skrin ini.").setPositiveButton("Selesai",null).show();
        });
        Ui.button(b,"Matikan panel iPhone",()->{s.set("panelEnabled",false);stopService(new Intent(this,PanelService.class));Ui.toast(this,"Panel dihentikan");});
        Ui.button(b,"Batalkan padanan telefon",()->{s.revoke();PanelService.revokeCode();Ui.toast(this,"Token telefon dibatalkan");});
        Ui.note(b,"3. Pilih zon solat, profil anak dan aplikasi yang dikawal melalui panel iPhone. Untuk azan audio, muat naik rakaman MP3 milik anda dari panel. Tiada rakaman pihak lain dibundel.");
        if(Build.VERSION.SDK_INT>=31)Ui.button(b,"Izin penggera tepat (Android 12+)",()->startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,android.net.Uri.parse("package:"+getPackageName()))));
        if(Build.VERSION.SDK_INT>=33)Ui.button(b,"Izin notifikasi (Android 13+)",()->requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1));
        Ui.button(b,"Kembali ke Shelby+ TV",this::render);
    }
}
