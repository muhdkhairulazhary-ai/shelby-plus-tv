package dev.shelbyplus.tv;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.widget.LinearLayout;

public final class PrayerActivity extends Activity {
    @Override public void onCreate(Bundle state){super.onCreate(state);LinearLayout b=Ui.page(this);Ui.note(b,"SHELBY+ TV · WAKTU SOLAT");Ui.title(b,"Masuk waktu "+getIntent().getStringExtra("name"));Ui.note(b,"Mari berehat seketika dan bersedia untuk solat.");Ui.note(b,"Zon "+Store.get(this).text("zone")+" · Jadual e-Solat JAKIM");Ui.button(b,"Hentikan azan",()->{stopService(new Intent(this,AzanService.class));finish();});Ui.button(b,"Selesai · kembali",this::finish);}
}
