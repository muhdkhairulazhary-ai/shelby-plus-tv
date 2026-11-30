package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/** On-device HTTPS polling, only requested by visible UI. No keys, server or service. */
final class FootballRepository {
    private final SharedPreferences prefs;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<FootballData.League,FootballData.Snapshot> snapshots=new EnumMap<>(FootballData.League.class);
    private long lastAttempt;
    private boolean fetching,closed;
    FootballRepository(Context c){
        prefs=c.getApplicationContext().getSharedPreferences("football-cache",Context.MODE_PRIVATE);
        for(FootballData.League league:FootballData.League.values()){
            FootballData.Snapshot snapshot=new FootballData.Snapshot(Collections.emptyList(),0,"",false);
            try{String raw=prefs.getString(league.slug,"");if(!raw.isEmpty()){JSONObject cache=new JSONObject(raw);snapshot=new FootballData.Snapshot(decode(league,cache),cache.getLong("fetchedAt"),"",false);}}catch(Exception ignored){}
            snapshots.put(league,snapshot);
        }
    }
    FootballData.Snapshot snapshot(FootballData.League league){return snapshots.get(league);}
    void refresh(boolean manual,Runnable changed){
        if(closed||fetching)return;
        long now=System.currentTimeMillis();boolean live=false;
        for(FootballData.Snapshot snapshot:snapshots.values())for(FootballData.Match m:snapshot.matches())if(m.state().equals("in"))live=true;
        long interval=manual?30_000:live?60_000:300_000;
        if(lastAttempt>0&&now>=lastAttempt&&now-lastAttempt<interval)return;
        if(!manual&&lastAttempt==0){long oldest=Long.MAX_VALUE;for(FootballData.Snapshot s:snapshots.values())oldest=Math.min(oldest,s.fetchedAt());if(now>=oldest&&now-oldest<interval)return;}
        fetching=true;lastAttempt=now;
        for(FootballData.League league:FootballData.League.values()){FootballData.Snapshot old=snapshot(league);snapshots.put(league,new FootballData.Snapshot(old.matches(),old.fetchedAt(),old.error(),true));}
        changed.run();
        io.execute(()->{
            Map<FootballData.League,FootballData.Snapshot> updates=new EnumMap<>(FootballData.League.class);
            for(FootballData.League league:FootballData.League.values()){
                try{
                    JSONObject cache;
                    if(league==FootballData.League.MALAYSIA){
                        // Public free V1 key 123 is documented by TheSportsDB; not a private credential.
                        String base="https://www.thesportsdb.com/api/v1/json/123/";
                        JSONObject past=fetch(base+"eventspastleague.php?id=4792"),next=fetch(base+"eventsnextleague.php?id=4792");
                        cache=new JSONObject().put("past",past).put("next",next).put("fetchedAt",System.currentTimeMillis());
                    }else{
                        String base="https://site.api.espn.com/apis/site/v2/sports/soccer/"+league.slug+"/scoreboard";
                        java.time.LocalDate day=Instant.now().atZone(FootballData.ZONE).toLocalDate();
                        String date=day.format(DateTimeFormatter.BASIC_ISO_DATE),previous=day.minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE);
                        JSONObject today=fetch(base+"?dates="+date),recent=fetch(base+"?dates="+previous),nearby=fetch(base);
                        cache=new JSONObject().put("today",today).put("recent",recent).put("nearby",nearby).put("fetchedAt",System.currentTimeMillis());
                    }
                    List<FootballData.Match> matches=decode(league,cache);long fetched=cache.getLong("fetchedAt");
                    prefs.edit().putString(league.slug,cache.toString()).apply();
                    updates.put(league,new FootballData.Snapshot(matches,fetched,"",false));
                }catch(Exception e){updates.put(league,null);}
            }
            main.post(()->{
                if(closed)return;
                for(FootballData.League league:FootballData.League.values()){
                    FootballData.Snapshot update=updates.get(league),old=snapshot(league);
                    snapshots.put(league,update!=null?update:new FootballData.Snapshot(old.matches(),old.fetchedAt(),"Sumber tidak dapat dicapai",false));
                }
                fetching=false;changed.run();
            });
        });
    }
    private static List<FootballData.Match> decode(FootballData.League league,JSONObject json)throws Exception{
        if(league==FootballData.League.MALAYSIA)return FootballData.merge(FootballData.parseMalaysia(json.getJSONObject("past")),FootballData.parseMalaysia(json.getJSONObject("next")));
        List<FootballData.Match> recent=json.has("recent")?FootballData.parse(league,json.getJSONObject("recent")):Collections.emptyList();
        return FootballData.merge(FootballData.merge(recent,FootballData.parse(league,json.getJSONObject("nearby"))),FootballData.parse(league,json.getJSONObject("today")));
    }
    private static JSONObject fetch(String address)throws Exception{
        HttpsURLConnection connection=(HttpsURLConnection)new URL(address).openConnection();
        connection.setConnectTimeout(8_000);connection.setReadTimeout(8_000);connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.3 (personal TV scores)");connection.setRequestProperty("Accept","application/json");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Sumber tidak tersedia");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){bytes.write(buffer,0,n);if(bytes.size()>1024*1024)throw new IOException("Jawapan terlalu besar");}}
            return new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()));
        }finally{connection.disconnect();}
    }
    void close(){closed=true;main.removeCallbacksAndMessages(null);io.shutdownNow();}
}
