package dev.shelbyplus.tv;

import android.app.*;
import android.content.*;
import android.os.Build;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.*;
import java.util.*;

final class Prayer {
    private static final String[] KEYS={"fajr","dhuhr","asr","maghrib","isha"};
    private static final String[] NAMES={"Subuh","Zohor","Asar","Maghrib","Isyak"};
    private static final DateTimeFormatter DATE=new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMM-uuuu").toFormatter(Locale.ENGLISH);
    private static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("prayer",Context.MODE_PRIVATE);}
    private static JSONObject cache(Context c){try{return new JSONObject(prefs(c).getString("cache","{}"));}catch(JSONException e){return new JSONObject();}}
    static synchronized void refresh(Context c,String zone) throws Exception {
        if(!zone.matches("(JHR|KDH|KTN|MLK|NGS|PHG|PRK|PLS|PNG|SBH|SWK|SGR|TRG|WLY)[0-9]{2}"))throw new IllegalArgumentException("Gunakan kod zon e-Solat, contohnya SGR01 atau WLY01");
        HttpsURLConnection connection=(HttpsURLConnection)new URL("https://www.e-solat.gov.my/index.php?r=esolatApi/takwimsolat&period=month&zone="+zone).openConnection();
        connection.setConnectTimeout(10000);connection.setReadTimeout(10000);connection.setRequestProperty("User-Agent","ShelbyPlusTV/0.1 (family prayer timetable)");
        try {
            if(connection.getResponseCode()!=200)throw new IOException("e-Solat tidak tersedia; jadual lama dikekalkan");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=connection.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){bytes.write(b,0,n);if(bytes.size()>150000)throw new IOException("Jadual terlalu besar");}}
            JSONObject json=new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
            if(!zone.equals(json.optString("zone"))||json.optJSONArray("prayerTime")==null||json.getJSONArray("prayerTime").length()==0)throw new IOException("JAKIM tidak mengembalikan jadual bagi zon ini");
            for(int i=0;i<json.getJSONArray("prayerTime").length();i++) {
                JSONObject day=json.getJSONArray("prayerTime").getJSONObject(i);date(day);
                for(String key:KEYS)LocalTime.parse(day.getString(key));
            }
            if(!prefs(c).edit().putString("cache",json.toString()).putLong("updated",System.currentTimeMillis()).commit())throw new IOException("Tidak dapat simpan jadual");
            Store.get(c).set("zone",zone);schedule(c);
        }finally{connection.disconnect();}
    }
    private static LocalDate date(JSONObject j){return LocalDate.parse(j.optString("date").replace("-Dis-","-Dec-"),DATE);}
    static JSONObject today(Context c){
        JSONObject cache=cache(c);JSONArray days=cache.optJSONArray("prayerTime");if(days==null)return null;
        LocalDate today=LocalDate.now(Policy.ZONE);
        for(int i=0;i<days.length();i++)try{JSONObject day=days.getJSONObject(i);if(date(day).equals(today))return day;}catch(RuntimeException|JSONException ignored){}
        return null;
    }
    static JSONObject status(Context c){return Store.object("zone",Store.get(c).text("zone"),"today",today(c)==null?JSONObject.NULL:today(c),"updated",prefs(c).getLong("updated",0),"audio",new File(c.getFilesDir(),"azan.audio").isFile(),"enabled",Store.get(c).flag("azanEnabled"),"exact",Build.VERSION.SDK_INT<31||((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms());}
    static String summary(Context c){
        JSONObject day=today(c);if(day==null)return "Waktu solat belum tersedia untuk hari ini · pilih zon / kemas kini melalui panel iPhone";
        StringBuilder s=new StringBuilder("Solat · "+Store.get(c).text("zone")+"\n");for(int n=0;n<KEYS.length;n++)s.append(NAMES[n]).append(" ").append(day.optString(KEYS[n]).substring(0,5)).append("   ");return s.toString();
    }
    static void schedule(Context c){
        AlarmManager manager=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);long now=System.currentTimeMillis();long next=Long.MAX_VALUE;String name="";
        JSONArray days=cache(c).optJSONArray("prayerTime");
        if(days!=null)for(int i=0;i<days.length();i++)try{
            JSONObject d=days.getJSONObject(i);LocalDate date=date(d);
            for(int n=0;n<KEYS.length;n++){long t=ZonedDateTime.of(date,LocalTime.parse(d.getString(KEYS[n])),Policy.ZONE).toInstant().toEpochMilli();if(t>now&&t<next){next=t;name=NAMES[n];}}
        }catch(RuntimeException|JSONException ignored){}
        PendingIntent cancel=PendingIntent.getBroadcast(c,0,new Intent(c,PrayerReceiver.class).setAction("azan"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);manager.cancel(cancel);
        if(next!=Long.MAX_VALUE&&Store.get(c).flag("azanEnabled")){
            Intent intent=new Intent(c,PrayerReceiver.class).setAction("azan").putExtra("name",name).putExtra("scheduled",next);
            alarm(manager,next,PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        }
        if(!Store.get(c).text("zone").isEmpty()){
            long tomorrow=LocalDate.now(Policy.ZONE).plusDays(1).atTime(0,3).atZone(Policy.ZONE).toInstant().toEpochMilli();
            alarm(manager,tomorrow,PendingIntent.getBroadcast(c,1,new Intent(c,PrayerReceiver.class).setAction("refresh"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        }
    }
    private static void alarm(AlarmManager manager,long at,PendingIntent i){
        if(Build.VERSION.SDK_INT<31||manager.canScheduleExactAlarms())manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,i);
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,i);
    }
}
