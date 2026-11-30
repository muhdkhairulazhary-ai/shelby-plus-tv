package dev.shelbyplus.tv;
import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;

public final class MessageActivity extends Activity {
    @Override public void onCreate(Bundle b){super.onCreate(b);LinearLayout page=Ui.page(this);Ui.title(page,"Mesej daripada ibu bapa");Ui.title(page,getIntent().getStringExtra("text"));Ui.button(page,"Dah baca",()->{Store.get(this).read(getIntent().getStringExtra("id"));finish();});}
}
