package dev.shelbyplus.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.Toast;

/** "Tidur selepas": puts the TV to standby after 30 min, 1 h or 2 h (through ADB Tools, KEYCODE_SLEEP). */
public final class SleepTimer extends BroadcastReceiver {
    static final int[] CHOICES={0,30,60,120};
    static final String[] LABELS={"Mati","30m","1j","2j"};
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("sleep-timer",Context.MODE_PRIVATE);}
    private static PendingIntent intent(Context c){return PendingIntent.getBroadcast(c,47,new Intent(c,SleepTimer.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    /** When the TV will sleep (epoch ms), or 0. */
    static long end(Context c){long at=prefs(c).getLong("end",0);return at>System.currentTimeMillis()?at:0;}
    /** Index into CHOICES of the running timer (0 when off). */
    static int choice(Context c){if(end(c)==0)return 0;int m=prefs(c).getInt("minutes",0);for(int i=0;i<CHOICES.length;i++)if(CHOICES[i]==m)return i;return 0;}
    static void set(Context c,int minutes){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);PendingIntent pi=intent(c);
        if(am!=null)am.cancel(pi);
        if(minutes<=0){prefs(c).edit().clear().apply();return;}
        long at=System.currentTimeMillis()+minutes*60_000L;prefs(c).edit().putLong("end",at).putInt("minutes",minutes).apply();
        if(am!=null)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);
        if(!AdbTools.get(c).connected())AdbTools.get(c).connect(e->{}); // so the timer can switch the TV off later
    }
    @Override public void onReceive(Context context,Intent intent){
        Context c=context.getApplicationContext();prefs(c).edit().clear().apply();
        PendingResult pending=goAsync();AdbTools adb=AdbTools.get(c);
        Runnable sleep=()->adb.shell(AdbPolicy.SLEEP,r->{if(!r.ok())Toast.makeText(c,"Tidur selepas: TV tidak dapat ditutup ("+r.error()+")",Toast.LENGTH_LONG).show();pending.finish();});
        if(adb.connected())sleep.run();
        else adb.connect(error->{if(error==null)sleep.run();else{Toast.makeText(c,"Tidur selepas: perlukan ADB Tools",Toast.LENGTH_LONG).show();pending.finish();}});
    }
}
