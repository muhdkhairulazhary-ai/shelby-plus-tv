package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Favourite-team polling (TheSportsDB free V1, public key 123). Cached so Home shows it offline. */
final class TeamRepository {
    private static final String BASE="https://www.thesportsdb.com/api/v1/json/123/";
    private final SharedPreferences cache;
    private final LauncherPreferences preferences;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private TeamData.Snapshot snapshot;
    private long lastAttempt;private boolean fetching,closed;
    private final Context appContext;
    /** The favourite team's next fixture from the cache (for alarms; no network). */
    static TeamData.Fixture cachedNext(Context c){LauncherPreferences p=new LauncherPreferences(c);return decode(p.teamId(),p.teamName(),c.getSharedPreferences("football-team",Context.MODE_PRIVATE).getString("data",""),"",false).next();}
    TeamRepository(Context c){
        appContext=c.getApplicationContext();
        cache=c.getApplicationContext().getSharedPreferences("football-team",Context.MODE_PRIVATE);preferences=new LauncherPreferences(c);
        snapshot=decode(preferences.teamId(),preferences.teamName(),cache.getString("data",""),"",false);
    }
    TeamData.Snapshot snapshot(){
        if(!snapshot.teamId().equals(preferences.teamId()))snapshot=new TeamData.Snapshot(preferences.teamId(),preferences.teamName(),null,null,null,0,"",false);
        return snapshot;
    }
    void refresh(boolean manual,Runnable changed){
        if(closed||fetching)return;long now=System.currentTimeMillis();TeamData.Snapshot s=snapshot();
        boolean soon=s.next()!=null&&Math.abs(s.next().kickoff()-now)<3*3_600_000L;
        long interval=manual?30_000:soon?120_000:600_000;
        if(s.fetchedAt()>0&&now>=s.fetchedAt()&&now-s.fetchedAt()<interval&&s.error().isEmpty())return;
        if(lastAttempt>0&&now>=lastAttempt&&now-lastAttempt<(manual?30_000:120_000))return;
        fetching=true;lastAttempt=now;String id=s.teamId(),name=s.team();
        snapshot=new TeamData.Snapshot(id,name,s.next(),s.last(),s.standing(),s.fetchedAt(),s.error(),true);changed.run();
        io.execute(()->{
            String raw=null;
            try{
                JSONObject next=FootballRepository.fetch(BASE+"eventsnext.php?id="+id),last=FootballRepository.fetch(BASE+"eventslast.php?id="+id);
                List<TeamData.Fixture> all=new ArrayList<>(TeamData.parseEvents(next,"events",id));all.addAll(TeamData.parseEvents(last,"results",id));
                JSONObject table=null;
                try{table=FootballRepository.fetch(BASE+"lookuptable.php?l="+TeamData.LIGA_SUPER+"&s="+TeamData.season(all,System.currentTimeMillis()));}catch(Exception ignored){}
                JSONObject data=new JSONObject().put("teamId",id).put("next",next).put("last",last).put("fetchedAt",System.currentTimeMillis());if(table!=null)data.put("table",table);
                raw=data.toString();cache.edit().putString("data",raw).apply();
            }catch(Exception ignored){}
            String result=raw;
            main.post(()->{if(closed)return;fetching=false;
                if(!id.equals(preferences.teamId())){changed.run();return;}
                TeamData.Snapshot old=snapshot;
                snapshot=result!=null?decode(id,name,result,"",false):new TeamData.Snapshot(id,name,old.next(),old.last(),old.standing(),old.fetchedAt(),"Sumber tidak dapat dicapai",false);
                if(result!=null)MatchAlerts.schedule(appContext);
                changed.run();});
        });
    }
    /** Teams for the picker; falls back to the built-in Liga Super list. */
    void teams(Consumer<List<TeamData.Team>> done){
        io.execute(()->{List<TeamData.Team> teams=new ArrayList<>();
            try{teams=TeamData.parseTeams(FootballRepository.fetch(BASE+"search_all_teams.php?l=Malaysian_Super_League"));}catch(Exception ignored){}
            if(teams.size()<4){teams=new ArrayList<>();for(String[] t:TeamData.FALLBACK_TEAMS)teams.add(new TeamData.Team(t[0],t[1],""));}
            List<TeamData.Team> out=teams;main.post(()->{if(!closed)done.accept(out);});});
    }
    private static TeamData.Snapshot decode(String id,String name,String raw,String error,boolean loading){
        try{
            if(raw.isEmpty())throw new IllegalStateException();JSONObject data=new JSONObject(raw);
            if(!id.equals(data.optString("teamId")))throw new IllegalStateException();
            long now=System.currentTimeMillis();
            List<TeamData.Fixture> all=new ArrayList<>(TeamData.parseEvents(data.optJSONObject("next"),"events",id));all.addAll(TeamData.parseEvents(data.optJSONObject("last"),"results",id));
            TeamData.Standing standing=TeamData.parseTable(data.optJSONObject("table"),id);
            TeamData.Fixture next=TeamData.next(all,now),last=TeamData.last(all);
            // Use the source's own spelling of the team when it gives one.
            String shown=name;for(TeamData.Fixture f:all){if(id.equals(data.optString("teamId"))&&TeamData.same(f.home(),name)){shown=f.home();break;}if(TeamData.same(f.away(),name)){shown=f.away();break;}}
            return new TeamData.Snapshot(id,shown,next,last,standing,data.optLong("fetchedAt"),error,loading);
        }catch(Exception e){return new TeamData.Snapshot(id,name,null,null,null,0,error,loading);}
    }
    void close(){closed=true;main.removeCallbacksAndMessages(null);io.shutdownNow();}
}
