package dev.shelbyplus.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-arms the azan alarm after boot, an update or a clock change. Only reschedules; never plays. */
public final class AzanSystemReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        String action=intent==null?null:intent.getAction();
        if(!Intent.ACTION_BOOT_COMPLETED.equals(action)&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
            &&!Intent.ACTION_TIME_CHANGED.equals(action)&&!Intent.ACTION_TIMEZONE_CHANGED.equals(action))return;
        AzanScheduler.schedule(context);MatchAlerts.schedule(context);
        if(!Prayers.zone(context).isEmpty()&&PrayerTimes.today(Prayers.days(context),System.currentTimeMillis())==null)Prayers.refresh(context,null);
    }
}
