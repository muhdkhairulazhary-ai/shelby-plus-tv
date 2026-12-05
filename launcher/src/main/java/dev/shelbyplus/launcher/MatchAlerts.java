package dev.shelbyplus.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Favourite-team alerts over whatever is on screen: 15 minutes before kickoff, each goal, and full
 * time. Alarms wake a short check of TheSportsDB (free) during the match; nothing runs otherwise.
 * TheSportsDB's free data updates during matches only every few minutes, so alerts can lag.
 */
final class MatchAlerts {
    private MatchAlerts(){}
    static final String TYPE_REMIND="match-remind",TYPE_POLL="match-poll";
    private static final int CODE_REMIND=45,CODE_POLL=46;
    private static final long POLL=3*60_000L,WINDOW=3*3_600_000L;

    /** What changed between two checks of the same match, as messages to show. Pure, so it is tested. */
    static List<String> changes(String home,String away,int prevHome,int prevAway,int home2,int away2,boolean finishedBefore,boolean finished,String team){
        List<String> out=new ArrayList<>();String h=TeamData.shortName(home),a=TeamData.shortName(away);
        if(home2>=0&&away2>=0&&(home2>Math.max(0,prevHome)||away2>Math.max(0,prevAway))&&(prevHome>=0||home2+away2>0)){
            boolean ours=(home2>Math.max(0,prevHome)&&TeamData.same(home,team))||(away2>Math.max(0,prevAway)&&TeamData.same(away,team));
            out.add((ours?"⚽ GOL "+TeamData.shortName(team)+"!  ":"⚽ Gol  ·  ")+h+" "+home2+" – "+away2+" "+a);
        }
        if(finished&&!finishedBefore&&home2>=0&&away2>=0){
            boolean home_=TeamData.same(home,team);int mine=home_?home2:away2,theirs=home_?away2:home2;
            out.add((mine>theirs?"Menang!  ":mine==theirs?"Seri  ·  ":"Tamat  ·  ")+h+" "+home2+" – "+away2+" "+a);
        }
        return out;
    }

    /** (Re)arm the reminder for the cached next fixture of the favourite team. */
    static void schedule(Context context){
        Context app=context.getApplicationContext();AlarmManager alarms=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);if(alarms==null)return;
        PendingIntent remind=pending(app,CODE_REMIND,null);
        TeamData.Fixture next=TeamRepository.cachedNext(app);LauncherPreferences preferences=new LauncherPreferences(app);
        long now=System.currentTimeMillis();
        if(!preferences.matchAlerts()||next==null||!next.timeConfirmed()||next.kickoff()+WINDOW<now){alarms.cancel(remind);return;}
        Intent intent=base(app).putExtra(AzanScheduler.EXTRA_TYPE,TYPE_REMIND).putExtra("event",next.id()).putExtra("kickoff",next.kickoff())
            .putExtra("home",next.home()).putExtra("away",next.away()).putExtra("competition",next.competition());
        long at=Math.max(now+1000,next.kickoff()-15*60_000L);
        set(alarms,at,PendingIntent.getBroadcast(app,CODE_REMIND,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
    }
    private static Intent base(Context app){return new Intent(app,AzanAlarmReceiver.class).setAction(AzanScheduler.ACTION_ALARM);}
    private static PendingIntent pending(Context app,int code,Intent intent){return PendingIntent.getBroadcast(app,code,intent==null?base(app):intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    private static void set(AlarmManager alarms,long at,PendingIntent op){
        try{if(Build.VERSION.SDK_INT<Build.VERSION_CODES.S||alarms.canScheduleExactAlarms())alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,op);else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,op);}
        catch(SecurityException e){alarms.set(AlarmManager.RTC_WAKEUP,at,op);}
    }

    /** Called by AzanAlarmReceiver for the two match alarm types. */
    static void onAlarm(Context context,Intent intent,BroadcastReceiver.PendingResult result){
        Context app=context.getApplicationContext();String type=intent.getStringExtra(AzanScheduler.EXTRA_TYPE);
        String event=intent.getStringExtra("event"),home=intent.getStringExtra("home"),away=intent.getStringExtra("away");long kickoff=intent.getLongExtra("kickoff",0);
        LauncherPreferences preferences=new LauncherPreferences(app);long now=System.currentTimeMillis();
        if(event==null||home==null||away==null||!event.matches("[0-9]{1,20}")||!preferences.matchAlerts()){result.finish();return;}
        if(TYPE_REMIND.equals(type)){
            if(now<kickoff&&screenOn(app)){
                long minutes=Math.max(1,Math.round((kickoff-now)/60_000.0));
                String competition=intent.getStringExtra("competition");
                Banner.show(app,new Banner.Note("SEPAK MULA "+minutes+" MINIT LAGI",TeamData.shortName(home)+" vs "+TeamData.shortName(away),FootballData.time(kickoff)+(competition==null||competition.isEmpty()?"":"  ·  "+competition),TeamData.shortName(preferences.teamName()),Banner.TEAM));
            }
            poll(app,intent,Math.max(now+POLL,kickoff+5*60_000L));result.finish();return;
        }
        // TYPE_POLL: check the score on a worker thread, then re-arm until the match is over.
        new Thread(()->{
            try{
                JSONObject json=FootballRepository.fetch("https://www.thesportsdb.com/api/v1/json/123/lookupevent.php?id="+event);
                JSONArray events=json.optJSONArray("events");JSONObject e=events==null||events.length()==0?null:events.getJSONObject(0);
                boolean finished=false;
                if(e!=null&&event.equals(e.optString("idEvent"))){
                    int h=score(e.optString("intHomeScore")),a=score(e.optString("intAwayScore"));String status=e.optString("strStatus").toUpperCase(Locale.ROOT);
                    finished=status.equals("FT")||status.equals("AET")||status.equals("PEN")||status.equals("MATCH FINISHED");
                    SharedPreferences seen=app.getSharedPreferences("match-alerts",Context.MODE_PRIVATE);
                    int ph=seen.getInt(event+".h",-1),pa=seen.getInt(event+".a",-1);boolean pf=seen.getBoolean(event+".ft",false);
                    List<String> messages=changes(home,away,ph,pa,h,a,pf,finished,preferences.teamName());
                    seen.edit().putInt(event+".h",h).putInt(event+".a",a).putBoolean(event+".ft",pf||finished).apply();
                    if(screenOn(app))for(String m:messages){String[] parts=split(m);Banner.show(app,new Banner.Note(parts[0],parts[1],"Liga Super",TeamData.shortName(preferences.teamName()),Banner.TEAM));}
                }
                if(!finished&&System.currentTimeMillis()<kickoff+WINDOW)poll(app,intent,System.currentTimeMillis()+POLL);
                else schedule(app); // On to the next fixture once known.
            }catch(Exception ignored){if(System.currentTimeMillis()<kickoff+WINDOW)poll(app,intent,System.currentTimeMillis()+POLL);}
            finally{result.finish();}
        },"shelby-match").start();
    }
    private static void poll(Context app,Intent from,long at){
        AlarmManager alarms=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);if(alarms==null)return;
        Intent intent=new Intent(from).setClass(app,AzanAlarmReceiver.class).putExtra(AzanScheduler.EXTRA_TYPE,TYPE_POLL);
        set(alarms,at,PendingIntent.getBroadcast(app,CODE_POLL,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
    }
    private static int score(String v){return v!=null&&v.matches("[0-9]{1,2}")?Integer.parseInt(v):-1;}
    private static boolean screenOn(Context c){PowerManager p=(PowerManager)c.getSystemService(Context.POWER_SERVICE);return p==null||p.isInteractive();}
    /** A change message as banner {eyebrow, title}: "⚽ GOL JDT!  JDT 2 – 1 KLC" → {"GOL JDT!", "JDT 2 – 1 KLC"}. Pure, tested. */
    static String[] split(String message){
        String m=message.startsWith("⚽ ")?message.substring(2):message;
        int at=m.indexOf("  ·  ");if(at<0)at=m.indexOf("  ");
        if(at<0)return new String[]{"",m.trim()};
        return new String[]{m.substring(0,at).trim().toUpperCase(Locale.ROOT),m.substring(at).replaceFirst("^\\s*(·\\s*)?","").trim()};
    }
}
