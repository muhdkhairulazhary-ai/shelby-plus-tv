package dev.shelbyplus.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

/** Private (not exported): only this app's own alarm and notification PendingIntents reach it. */
public final class AzanAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null)return;
        if(AzanScheduler.ACTION_STOP.equals(intent.getAction())){AzanService.stop(context);return;}
        if(!AzanScheduler.ACTION_ALARM.equals(intent.getAction()))return;
        String kind=intent.getStringExtra(AzanScheduler.EXTRA_TYPE);
        if(MatchAlerts.TYPE_REMIND.equals(kind)||MatchAlerts.TYPE_POLL.equals(kind)){MatchAlerts.onAlarm(context,intent,goAsync());return;}
        long now=System.currentTimeMillis();
        if(AzanScheduler.TYPE_TEST.equals(intent.getStringExtra(AzanScheduler.EXTRA_TYPE))){AzanService.start(context,"test","Uji azan",now,"");return;}
        if(AzanScheduler.TYPE_REMINDER.equals(intent.getStringExtra(AzanScheduler.EXTRA_TYPE))){
            long at=intent.getLongExtra(AzanScheduler.EXTRA_AT,0),eventAt=intent.getLongExtra("eventAt",0);String label=intent.getStringExtra(AzanScheduler.EXTRA_LABEL);
            // A short notice over whatever is on screen; skipped if late or the TV is in standby.
            if(label!=null&&now<eventAt&&now-at<5*60_000L&&screenOn(context)){
                long minutes=Math.max(1,Math.round((eventAt-now)/60_000.0));
                String when=java.time.Instant.ofEpochMilli(eventAt).atZone(PrayerTimes.ZONE).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a",java.util.Locale.ENGLISH));
                android.widget.Toast.makeText(context,label+" dalam "+minutes+" minit  ·  "+when,android.widget.Toast.LENGTH_LONG).show();
            }
            AzanScheduler.scheduleReminder(context,Math.max(now,at)+1);return;
        }
        if(AzanScheduler.TYPE_AZAN.equals(intent.getStringExtra(AzanScheduler.EXTRA_TYPE))){
            String key=intent.getStringExtra(AzanScheduler.EXTRA_KEY),label=intent.getStringExtra(AzanScheduler.EXTRA_LABEL),zone=intent.getStringExtra(AzanScheduler.EXTRA_ZONE);
            long at=intent.getLongExtra(AzanScheduler.EXTRA_AT,0);
            LauncherPreferences preferences=new LauncherPreferences(context);
            boolean play=key!=null&&label!=null&&preferences.azan()&&preferences.azanPrayers().contains(key)
                &&Prayers.zone(context).equals(zone)&&AzanSchedule.onTime(at,now)&&screenOn(context);
            if(play)AzanService.start(context,key,label,at,zone);
            // Never re-arm the same prayer if the alarm fired a moment early.
            AzanScheduler.schedule(context,Math.max(now,at));
        }else AzanScheduler.schedule(context,now);
        if(PrayerTimes.today(Prayers.days(context),now)==null||AzanSchedule.next(Prayers.days(context),now,java.util.Arrays.asList(PrayerTimes.KEYS))==null)
            Prayers.refresh(context,null); // A successful fetch re-schedules by itself.
    }
    /** A TV in standby should stay silent. */
    private static boolean screenOn(Context context){PowerManager power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);return power==null||power.isInteractive();}
}
