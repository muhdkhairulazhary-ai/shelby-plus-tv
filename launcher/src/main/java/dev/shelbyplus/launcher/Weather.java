package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/**
 * Current weather for the prayer zone's town from Open-Meteo (free, no key, no account).
 * No location permission: the place comes from the JAKIM zone. Cached; refreshed every 30 minutes.
 */
final class Weather {
    record Now(String place,int temp,int code,boolean day,int max,int min,int rain,long fetchedAt) {
        boolean fresh(long now){return fetchedAt>0&&now-fetchedAt<3*3_600_000L;}
    }
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static volatile boolean fetching;
    private static long lastAttempt;
    private Weather(){}

    private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences("weather",Context.MODE_PRIVATE);}
    static Now cached(Context c,String zone){
        SharedPreferences p=prefs(c);if(!zone.equals(p.getString("zone","")))return null;
        long at=p.getLong("at",0);if(at==0)return null;
        return new Now(p.getString("place",""),p.getInt("temp",0),p.getInt("code",0),p.getBoolean("day",true),p.getInt("max",0),p.getInt("min",-999),p.getInt("rain",-1),at);
    }
    /** Coming days as {weather code, max °C}, tomorrow first (empty until fetched). */
    static java.util.List<int[]> days(Context c,String zone){
        java.util.List<int[]> out=new java.util.ArrayList<>();SharedPreferences p=prefs(c);if(!zone.equals(p.getString("zone","")))return out;
        for(String d:p.getString("days","").split(";")){String[] kv=d.split(":");if(kv.length!=2)continue;try{out.add(new int[]{Integer.parseInt(kv[0]),Integer.parseInt(kv[1])});}catch(NumberFormatException ignored){}}
        return out;
    }
    static void refresh(Context c,String zone,Runnable changed){
        WeatherInfo.Place place=WeatherInfo.place(c,zone);if(place==null||fetching)return;
        long now=System.currentTimeMillis();Now old=cached(c,zone);
        if(old!=null&&now-old.fetchedAt()<30*60_000L)return;
        if(now-lastAttempt<10*60_000L)return;
        fetching=true;lastAttempt=now;Context app=c.getApplicationContext();
        IO.execute(()->{
            try{
                String url=String.format(Locale.ROOT,"https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&timezone=Asia%%2FKuala_Lumpur&forecast_days=5",place.lat(),place.lon());
                JSONObject json=fetch(url),current=json.getJSONObject("current"),daily=json.getJSONObject("daily");
                int temp=(int)Math.round(current.getDouble("temperature_2m")),code=current.getInt("weather_code");
                if(temp<-10||temp>50)throw new IOException("Suhu tidak munasabah");
                int max=(int)Math.round(daily.getJSONArray("temperature_2m_max").optDouble(0,temp));
                org.json.JSONArray mins=daily.optJSONArray("temperature_2m_min");int min=mins==null?-999:(int)Math.round(mins.optDouble(0,-999));
                int rain=daily.has("precipitation_probability_max")?daily.getJSONArray("precipitation_probability_max").optInt(0,-1):-1;
                // Next four days: "code:max" pairs for the Home widget.
                StringBuilder days=new StringBuilder();org.json.JSONArray codes=daily.optJSONArray("weather_code"),maxes=daily.getJSONArray("temperature_2m_max");
                for(int i=1;codes!=null&&i<Math.min(5,Math.min(codes.length(),maxes.length()));i++){if(days.length()>0)days.append(';');days.append(codes.optInt(i,3)).append(':').append((int)Math.round(maxes.optDouble(i,max)));}
                prefs(app).edit().putString("days",days.toString()).putString("zone",zone).putString("place",place.name()).putInt("temp",temp).putInt("code",code).putBoolean("day",current.optInt("is_day",1)==1)
                    .putInt("max",max).putInt("min",min).putInt("rain",rain).putLong("at",System.currentTimeMillis()).apply();
                if(changed!=null)MAIN.post(changed);
            }catch(Exception ignored){/* Keep the last good reading; the card says when data is missing. */}
            finally{fetching=false;}
        });
    }
    /** Forget the last reading so the next refresh fetches at once (a new town was picked). */
    static void invalidate(Context c){prefs(c).edit().putLong("at",0).apply();lastAttempt=0;}
    /** Look a Malaysian town up (Open-Meteo geocoding, no key) and keep it for this zone; null on failure. */
    static void pickTown(Context c,String zone,String town,java.util.function.Consumer<Boolean> done){
        Context app=c.getApplicationContext();
        IO.execute(()->{
            boolean ok=false;
            try{
                String url="https://geocoding-api.open-meteo.com/v1/search?count=1&language=ms&format=json&countryCode=MY&name="+java.net.URLEncoder.encode(town,"UTF-8");
                org.json.JSONArray res=fetch(url).optJSONArray("results");
                if(res!=null&&res.length()>0){JSONObject r=res.getJSONObject(0);double lat=r.getDouble("latitude"),lon=r.getDouble("longitude");
                    if(lat>0&&lat<8&&lon>99&&lon<120){app.getSharedPreferences("weather_town",Context.MODE_PRIVATE).edit().putString("zone",zone).putString("name",town).putLong("lat",Double.doubleToLongBits(lat)).putLong("lon",Double.doubleToLongBits(lon)).apply();ok=true;}}
            }catch(Exception ignored){}
            if(ok)invalidate(app);
            boolean result=ok;MAIN.post(()->done.accept(result));
        });
    }
    /** Back to the zone's own town. */
    static void clearTown(Context c){c.getApplicationContext().getSharedPreferences("weather_town",Context.MODE_PRIVATE).edit().clear().apply();invalidate(c);}
    private static JSONObject fetch(String address)throws Exception{
        HttpsURLConnection connection=(HttpsURLConnection)new URL(address).openConnection();
        connection.setConnectTimeout(8_000);connection.setReadTimeout(8_000);connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.5 (home weather)");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Cuaca tidak tersedia");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){bytes.write(b,0,n);if(bytes.size()>64*1024)throw new IOException("Terlalu besar");}}
            return new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
        }finally{connection.disconnect();}
    }
}
