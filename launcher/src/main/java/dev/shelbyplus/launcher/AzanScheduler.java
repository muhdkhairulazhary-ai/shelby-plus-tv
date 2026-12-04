package dev.shelbyplus.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.util.List;
import java.util.Set;

/** One pending alarm at a time: the next enabled prayer, or a timetable refresh. */
final class AzanScheduler {
    /** One action for every alarm so the PendingIntent always matches; the type is an extra. */
    static final String ACTION_ALARM="dev.shelbyplus.launcher.AZAN_ALARM";
    static final String ACTION_STOP="dev.shelbyplus.launcher.AZAN_STOP";
    static final String EXTRA_TYPE="type",TYPE_AZAN="azan",TYPE_REFRESH="refresh",TYPE_TEST="test",TYPE_REMINDER="reminder";
    static final String EXTRA_KEY="key",EXTRA_LABEL="label",EXTRA_AT="at",EXTRA_ZONE="zone";
    private AzanScheduler(){}

    /** Safe to call from any thread and as often as needed; never throws. */
    static void schedule(Context context){schedule(context,System.currentTimeMillis());scheduleReminder(context,System.currentTimeMillis());}
    /** The separate "in N minutes" alarm (request code 44); independent of azan on/off. */
    static void scheduleReminder(Context context,long after){
        try{
            Context app=context.getApplicationContext();AlarmManager alarms=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);if(alarms==null)return;
            LauncherPreferences preferences=new LauncherPreferences(app);long now=Math.max(System.currentTimeMillis(),after);
            AzanSchedule.Reminder r=Prayers.zone(app).isEmpty()?null:AzanSchedule.nextReminder(Prayers.days(app),now,preferences.reminderMinutes(),java.util.Arrays.asList(PrayerTimes.KEYS));
            Intent intent=new Intent(app,AzanAlarmReceiver.class).setAction(ACTION_ALARM);
            if(r==null){PendingIntent old=PendingIntent.getBroadcast(app,44,intent,PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);if(old!=null){alarms.cancel(old);old.cancel();}return;}
            intent.putExtra(EXTRA_TYPE,TYPE_REMINDER).putExtra(EXTRA_LABEL,r.label()).putExtra(EXTRA_AT,r.at()).putExtra("eventAt",r.eventAt());
            PendingIntent operation=PendingIntent.getBroadcast(app,44,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            if(exactAllowed(alarms)){try{alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,r.at(),operation);return;}catch(SecurityException ignored){}}
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,r.at(),operation);
        }catch(RuntimeException ignored){}
    }
    /** Schedules the first enabled prayer strictly after {@code after} (and after now). */
    static void schedule(Context context,long after){
        try{
            Context app=context.getApplicationContext();
            AlarmManager alarms=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);if(alarms==null)return;
            PendingIntent existing=pending(app,new Intent(app,AzanAlarmReceiver.class).setAction(ACTION_ALARM),PendingIntent.FLAG_NO_CREATE);
            LauncherPreferences preferences=new LauncherPreferences(app);String zone=Prayers.zone(app);
            if(!preferences.azan()||zone.isEmpty()){if(existing!=null){alarms.cancel(existing);existing.cancel();}return;}
            List<PrayerTimes.Day> days=Prayers.days(app);long now=Math.max(System.currentTimeMillis(),after);Set<String> enabled=preferences.azanPrayers();
            PrayerTimes.Event next=AzanSchedule.next(days,now,enabled);
            Intent intent=new Intent(app,AzanAlarmReceiver.class).setAction(ACTION_ALARM);long at;
            if(next!=null){intent.putExtra(EXTRA_TYPE,TYPE_AZAN).putExtra(EXTRA_KEY,next.key()).putExtra(EXTRA_LABEL,next.label()).putExtra(EXTRA_AT,next.epochMillis()).putExtra(EXTRA_ZONE,zone);at=next.epochMillis();}
            else if(enabled.isEmpty()){if(existing!=null){alarms.cancel(existing);existing.cancel();}return;}
            else{intent.putExtra(EXTRA_TYPE,TYPE_REFRESH);at=AzanSchedule.refreshAt(days,now);}
            PendingIntent operation=pending(app,intent,PendingIntent.FLAG_UPDATE_CURRENT);
            if(exactAllowed(alarms)){
                try{alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,operation);return;}catch(SecurityException ignored){}
            }
            // Without exact-alarm access Android may deliver late; the receiver then skips a stale azan.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,operation);
        }catch(RuntimeException ignored){}
    }
    /**
     * Test azan requested from the phone while another app is on screen. Android only lets a
     * background app start a media service from an exact alarm, so the test goes through one.
     */
    static void testSoon(Context context){
        Context app=context.getApplicationContext();AlarmManager alarms=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);
        PendingIntent operation=PendingIntent.getBroadcast(app,43,new Intent(app,AzanAlarmReceiver.class).setAction(ACTION_ALARM).putExtra(EXTRA_TYPE,TYPE_TEST),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        if(alarms!=null&&exactAllowed(alarms)){try{alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,System.currentTimeMillis()+300,operation);return;}catch(SecurityException ignored){}}
        AzanService.start(app,"test","Uji azan",System.currentTimeMillis(),"");
    }
    static boolean exactAllowed(Context context){AlarmManager alarms=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);return alarms!=null&&exactAllowed(alarms);}
    private static boolean exactAllowed(AlarmManager alarms){return Build.VERSION.SDK_INT<Build.VERSION_CODES.S||alarms.canScheduleExactAlarms();}
    private static PendingIntent pending(Context app,Intent intent,int flags){return PendingIntent.getBroadcast(app,41,intent,flags|PendingIntent.FLAG_IMMUTABLE);}
}
