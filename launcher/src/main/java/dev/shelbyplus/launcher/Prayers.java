package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Opt-in JAKIM cache. No location access, fabricated fallback or ADB; azan alarms follow this cache only. */
public final class Prayers {
    public record Time(String key,String label,long epochMillis,String display) {}
    public record Snapshot(String zone,String dateLabel,String hijriLabel,String nextLabel,long nextEpochMillis,List<Time> times,String error) {}
    private record Cache(String zone,List<PrayerTimes.Day> days,long fetchedAt,String error) {}
    private static final Object LOCK=new Object();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static Cache cache;
    private static boolean fetching;
    private static long lastAttempt;
    private static final Locale MALAY=new Locale("ms","MY");
    private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences("prayer_times",Context.MODE_PRIVATE);}
    private static Cache load(Context c){
        synchronized(LOCK){
            if(cache!=null)return cache;
            SharedPreferences p=prefs(c);String zone=p.getString("zone","");
            try{cache=new Cache(zone,parse(new JSONObject(p.getString("json","{}"))),p.getLong("updated",0),"");}
            catch(Exception e){cache=new Cache(zone,Collections.emptyList(),0,zone.isEmpty()?"":"Jadual tersimpan tidak tersedia. Kemas kini zon waktu solat.");}
            return cache;
        }
    }
    public static Snapshot snapshot(Context c){
        Cache saved=load(c);long now=System.currentTimeMillis();PrayerTimes.Day today=PrayerTimes.today(saved.days(),now);
        PrayerTimes.Event next=today==null?null:PrayerTimes.next(saved.days(),now);
        List<Time> times=new ArrayList<>();if(today!=null)for(PrayerTimes.Event event:PrayerTimes.events(today))times.add(new Time(event.key(),event.label(),event.epochMillis(),event.display()));
        String date=PrayerTimes.localDate(now).format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy",MALAY));
        String error=saved.error();if(error.isEmpty()&&!saved.zone().isEmpty()&&today==null)error="Jadual hari ini belum tersedia. Kemas kini apabila internet tersedia.";
        if(error.isEmpty()&&today!=null&&next==null)error="Jadual hari seterusnya belum tersedia; waktu tidak dianggarkan.";
        return new Snapshot(saved.zone(),date,today==null?"":hijri(today.hijri()),next==null?"":next.label(),next==null?0:next.epochMillis(),Collections.unmodifiableList(times),error);
    }
    static List<PrayerTimes.Day> days(Context c){return load(c).days();}
    static String zone(Context c){return load(c).zone();}
    public static void setZone(Context c,String zone,Runnable complete){
        final String candidate=zone==null?"":zone.trim().toUpperCase(Locale.ROOT);
        if(!candidate.matches("(JHR|KDH|KTN|MLK|NGS|PHG|PRK|PLS|PNG|SBH|SWK|SGR|TRG|WLY)[0-9]{2}")){
            fail(c,"Kod zon tidak sah. Gunakan kod e-Solat lokasi TV anda.");done(complete);return;
        }
        fetch(c,candidate,complete);
    }
    public static void refresh(Context c,Runnable complete){String zone=load(c).zone();if(zone.isEmpty()){done(complete);return;}fetch(c,zone,complete);}
    public static void ensureFresh(Context c,Runnable complete){
        Cache saved=load(c);if(saved.zone().isEmpty())return;
        long now=System.currentTimeMillis();
        // Fresh today, and (near the end of the month) tomorrow is there too: e-Solat's "month" stops on the last day,
        // so after Isyak on the 31st there was no next prayer until the new month was fetched.
        boolean tomorrowOk=!nearMonthEnd(now)||PrayerTimes.today(saved.days(),now+86_400_000L)!=null;
        if(PrayerTimes.today(saved.days(),now)!=null&&tomorrowOk&&PrayerTimes.localDate(saved.fetchedAt()).equals(PrayerTimes.localDate(now)))return;
        synchronized(LOCK){if(fetching||now-lastAttempt<15*60_000L)return;}
        fetch(c,saved.zone(),complete);
    }
    private static void fetch(Context c,String zone,Runnable complete){
        Context app=c.getApplicationContext();load(app);
        synchronized(LOCK){if(fetching){done(complete);return;}fetching=true;lastAttempt=System.currentTimeMillis();}
        IO.execute(()->{
            HttpsURLConnection connection=null;
            try{
                connection=(HttpsURLConnection)new URL("https://www.e-solat.gov.my/index.php?r=esolatApi/takwimsolat&period=month&zone="+zone).openConnection();
                connection.setConnectTimeout(10_000);connection.setReadTimeout(10_000);connection.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.4 (JAKIM timetable)");
                if(connection.getResponseCode()!=200)throw new IOException("e-Solat tidak tersedia. Jadual sah yang tersimpan dikekalkan.");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream in=connection.getInputStream()){byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1){bytes.write(buffer,0,count);if(bytes.size()>256*1024)throw new IOException("Jawapan jadual terlalu besar");}}
                JSONObject json=new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
                if(!zone.equals(json.optString("zone")))throw new IOException("e-Solat tidak memberikan zon yang diminta");
                if(nearMonthEnd(System.currentTimeMillis()))json=withNextMonth(json,zone);
                List<PrayerTimes.Day> days=parse(json);
                if(PrayerTimes.today(days,System.currentTimeMillis())==null)throw new IOException("Jadual hari ini belum tersedia daripada e-Solat");
                long now=System.currentTimeMillis();
                if(!prefs(app).edit().putString("zone",zone).putString("json",json.toString()).putLong("updated",now).commit())throw new IOException("Jadual tidak dapat disimpan");
                synchronized(LOCK){cache=new Cache(zone,days,now,"");}
                AzanScheduler.schedule(app);
            }catch(Exception e){fail(app,e.getMessage()==null?"Tidak dapat memuatkan jadual JAKIM. Cuba semula apabila internet tersedia.":e.getMessage());}
            finally{if(connection!=null)connection.disconnect();synchronized(LOCK){fetching=false;}done(complete);}
        });
    }
    /** The last week of the month, when the next month's timetable is needed soon. */
    static boolean nearMonthEnd(long now){LocalDate d=PrayerTimes.localDate(now);return d.lengthOfMonth()-d.getDayOfMonth()<7;}
    /**
     * Adds next month's days (e-Solat "duration" request) to this month's. If that request fails the month alone is
     * kept, exactly as before; the next try comes with the 15-minute retry once the new month is close.
     */
    private static JSONObject withNextMonth(JSONObject month,String zone){
        HttpsURLConnection connection=null;
        try{
            LocalDate first=PrayerTimes.localDate(System.currentTimeMillis()).withDayOfMonth(1).plusMonths(1),last=first.withDayOfMonth(first.lengthOfMonth());
            connection=(HttpsURLConnection)new URL("https://www.e-solat.gov.my/index.php?r=esolatApi/takwimsolat&period=duration&zone="+zone).openConnection();
            connection.setConnectTimeout(10_000);connection.setReadTimeout(10_000);connection.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.4 (JAKIM timetable)");
            connection.setRequestMethod("POST");connection.setDoOutput(true);connection.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
            byte[] body=("datestart="+first+"&dateend="+last).getBytes(StandardCharsets.UTF_8);
            try(java.io.OutputStream out=connection.getOutputStream()){out.write(body);}
            if(connection.getResponseCode()!=200)return month;
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1){bytes.write(buffer,0,count);if(bytes.size()>256*1024)return month;}}
            JSONObject next=new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
            return merge(month,next,zone);
        }catch(Exception e){return month;}
        finally{if(connection!=null)connection.disconnect();}
    }
    /** This month's rows plus the other's rows for dates not already present; checked like any timetable. */
    static JSONObject merge(JSONObject month,JSONObject next,String zone){
        try{
            if(!zone.equals(next.optString("zone")))return month;
            JSONArray a=month.optJSONArray("prayerTime"),b=next.optJSONArray("prayerTime");if(a==null||b==null||b.length()==0)return month;
            Set<String> seen=new HashSet<>();JSONArray out=new JSONArray();
            for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);seen.add(r.optString("date"));out.put(r);}
            for(int i=0;i<b.length();i++){JSONObject r=b.getJSONObject(i);if(seen.add(r.optString("date")))out.put(r);}
            JSONObject merged=new JSONObject(month.toString());merged.put("prayerTime",out);
            parse(merged);return merged; // a bad next month never spoils this month
        }catch(Exception e){return month;}
    }
    private static void fail(Context c,String error){synchronized(LOCK){Cache old=load(c);cache=new Cache(old.zone(),old.days(),old.fetchedAt(),error);}}
    private static void done(Runnable callback){if(callback!=null)MAIN.post(callback);}
    private static List<PrayerTimes.Day> parse(JSONObject json)throws JSONException{
        JSONArray rows=json.optJSONArray("prayerTime");if(rows==null||rows.length()<1||rows.length()>366)throw new JSONException("Jadual e-Solat tidak sah");
        List<PrayerTimes.Day> days=new ArrayList<>();Set<LocalDate> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);LocalDate date=PrayerTimes.parseDate(row.getString("date"));if(!seen.add(date))throw new JSONException("Tarikh jadual berulang");
            Map<String,LocalTime> times=new LinkedHashMap<>();LocalTime previous=null;
            for(String key:PrayerTimes.KEYS){LocalTime time=PrayerTimes.parseTime(row.getString(key));if(previous!=null&&!time.isAfter(previous))throw new JSONException("Turutan waktu solat tidak sah");times.put(key,time);previous=time;}
            LocalTime imsak=null;try{String raw=row.optString("imsak","");if(!raw.isEmpty()){LocalTime t=PrayerTimes.parseTime(raw);if(t.isBefore(times.get("fajr")))imsak=t;}}catch(RuntimeException ignored){}
            days.add(new PrayerTimes.Day(date,row.optString("hijri",""),times,imsak));
        }
        days.sort(Comparator.comparing(PrayerTimes.Day::date));return Collections.unmodifiableList(days);
    }
    /** Ramadan state from the real JAKIM cache; the countdown before Ramadan is an estimate. */
    public record RamadanInfo(boolean active,int day,int year,int daysUntil,float progress,long imsak,long berbuka,String zone) {}
    /** Today's Imsak, Subuh, Maghrib (berbuka) and Isyak for the Ramadan row; 0 when unknown. */
    public record RamadanDay(long imsak,long subuh,long berbuka,long isyak) {}
    public static RamadanDay ramadanDay(Context c,long now){
        Cache saved=load(c);PrayerTimes.Day today=PrayerTimes.today(saved.days(),now);if(today==null)return new RamadanDay(0,0,0,0);
        try{List<PrayerTimes.Event> e=PrayerTimes.events(today);long subuh=e.get(0).epochMillis();long imsak=today.imsakMillis()>0?today.imsakMillis():subuh-10*60_000L;
            return new RamadanDay(imsak,subuh,e.get(3).epochMillis(),e.get(4).epochMillis());}catch(RuntimeException ex){return new RamadanDay(0,0,0,0);}
    }
    /** Preview of Ramadan mode (emulator check and a look before Ramadan): until this time, Home acts as if it were Ramadan day 12. */
    static volatile long demoUntil;
    private static RamadanInfo demo(Context c,long now){
        RamadanDay d=ramadanDay(c,now);
        long berbuka=d.berbuka()>now?d.berbuka():now+(2*3600+14*60)*1000L;
        long imsak=d.imsak()>now?d.imsak():d.imsak()>0?d.imsak()+86_400_000L:now+12*3_600_000L;
        return new RamadanInfo(true,12,1448,0,12/30f,imsak,berbuka,load(c).zone());
    }
    public static RamadanInfo ramadan(Context c,long now){
        if(now<demoUntil)return demo(c,now);
        Cache saved=load(c);PrayerTimes.Day today=PrayerTimes.today(saved.days(),now);
        Hijri.Date h=today==null?null:Hijri.parse(today.hijri());
        if(h==null)return new RamadanInfo(false,0,0,-1,0,0,0,saved.zone());
        long berbuka=0,imsak=0;
        if(h.month()==9){
            berbuka=PrayerTimes.events(today).get(3).epochMillis();
            for(PrayerTimes.Day d:saved.days()){long t=d.imsakMillis();if(d.ramadan()&&t>now&&(imsak==0||t<imsak))imsak=t;}
            return new RamadanInfo(true,h.day(),h.year(),0,Math.min(1f,h.day()/30f),imsak,berbuka,saved.zone());
        }
        return new RamadanInfo(false,0,Hijri.nextRamadanYear(h),Hijri.daysUntilRamadan(h),Hijri.progressToRamadan(h),0,0,saved.zone());
    }
    private static String hijri(String raw){
        String[] months={"Muharam","Safar","Rabiulawal","Rabiulakhir","Jamadilawal","Jamadilakhir","Rejab","Syaaban","Ramadan","Syawal","Zulkaedah","Zulhijah"};
        try{String[] pieces=raw.split("-");int y=Integer.parseInt(pieces[0]),m=Integer.parseInt(pieces[1]),d=Integer.parseInt(pieces[2]);if(pieces.length!=3||m<1||m>12||d<1||d>30||y<1)return "";return d+" "+months[m-1]+" "+y;}catch(RuntimeException e){return "";}
    }
}
