package dev.shelbyplus.launcher;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "Baru dibuka": apps used lately. Shelby+ remembers what it opens itself; with usage access
 * (granted once through ADB Tools) it also sees apps opened any other way.
 */
final class RecentApps {
    private RecentApps(){}
    private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences("recent-apps",Context.MODE_PRIVATE);}
    static void record(Context c,String pkg){prefs(c).edit().putLong("o:"+pkg,System.currentTimeMillis()).apply();}
    /** When Shelby+ last opened {@code pkg} (0 = never). */
    static long openedAt(Context c,String pkg){return prefs(c).getLong("o:"+pkg,0);}
    /** "Dibuka 5 minit lalu" and so on; empty when never opened from Shelby+. Pure, tested. */
    static String ago(long at,long now){
        if(at<=0||at>now+60_000)return "";
        long m=(now-at)/60_000;
        if(m<1)return "Dibuka sebentar tadi";
        if(m<60)return "Dibuka "+m+" minit lalu";
        long h=m/60;if(h<24)return "Dibuka "+h+" jam lalu";
        long d=h/24;if(d==1)return "Dibuka semalam";
        if(d<30)return "Dibuka "+d+" hari lalu";
        return "Lama tidak dibuka";
    }
    static void hide(Context c,String pkg){prefs(c).edit().putLong("h:"+pkg,System.currentTimeMillis()).apply();}
    static boolean usageAllowed(Context c){
        try{AppOpsManager ops=(AppOpsManager)c.getSystemService(Context.APP_OPS_SERVICE);
            int mode=Build.VERSION.SDK_INT>=29?ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName()):ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName());
            return mode==AppOpsManager.MODE_ALLOWED;}catch(RuntimeException e){return false;}
    }
    /** Blocking (usage query); call off the main thread. */
    static List<RecentOrder.Entry> load(Context c,List<AppsCatalog.App> apps,int limit){
        Map<String,Long> own=new HashMap<>(),hidden=new HashMap<>(),usage=new HashMap<>();
        for(Map.Entry<String,?> e:prefs(c).getAll().entrySet()){if(!(e.getValue() instanceof Long))continue;
            if(e.getKey().startsWith("o:"))own.put(e.getKey().substring(2),(Long)e.getValue());else if(e.getKey().startsWith("h:"))hidden.put(e.getKey().substring(2),(Long)e.getValue());}
        if(usageAllowed(c))try{
            UsageStatsManager m=(UsageStatsManager)c.getSystemService(Context.USAGE_STATS_SERVICE);long now=System.currentTimeMillis();
            UsageEvents events=m.queryEvents(now-7*86_400_000L,now);UsageEvents.Event e=new UsageEvents.Event();
            while(events!=null&&events.hasNextEvent()){events.getNextEvent(e);
                if(e.getEventType()==UsageEvents.Event.MOVE_TO_FOREGROUND)usage.merge(e.getPackageName(),e.getTimeStamp(),Math::max);}
        }catch(RuntimeException ignored){}
        Set<String> allowed=new HashSet<>();for(AppsCatalog.App a:apps)allowed.add(a.pkg());
        return RecentOrder.order(usage,own,allowed,hidden,c.getPackageName(),limit);
    }
}
