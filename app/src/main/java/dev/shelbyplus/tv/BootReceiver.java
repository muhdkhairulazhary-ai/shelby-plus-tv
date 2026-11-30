package dev.shelbyplus.tv;
import android.content.*;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){Prayer.schedule(c);if(Store.get(c).flag("panelEnabled"))try{PanelService.start(c);}catch(RuntimeException ignored){}}
}
