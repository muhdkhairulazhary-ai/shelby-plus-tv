package dev.shelbyplus.tv;
import android.content.*;
import java.io.File;

public final class PrayerReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if("azan".equals(i.getAction())){
            long scheduled=i.getLongExtra("scheduled",0);
            if(Store.get(c).flag("azanEnabled")&&Math.abs(System.currentTimeMillis()-scheduled)<180000&&new File(c.getFilesDir(),"azan.audio").isFile()){
                try{c.startForegroundService(new Intent(c,AzanService.class).putExtra("name",i.getStringExtra("name")));}catch(RuntimeException ignored){}
            }
            Prayer.schedule(c);
        }else{
            PendingResult result=goAsync();new Thread(()->{try{String zone=Store.get(c).text("zone");if(!zone.isEmpty())Prayer.refresh(c,zone);}catch(Exception ignored){}finally{Prayer.schedule(c);result.finish();}},"prayer-refresh").start();
        }
    }
}
