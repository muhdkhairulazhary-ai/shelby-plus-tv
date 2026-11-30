package dev.shelbyplus.launcher;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Validated provider data and honest status formatting; no invented fixtures/scores. */
final class FootballData {
    static final ZoneId ZONE=ZoneId.of("Asia/Kuala_Lumpur");
    private static final Locale MS=new Locale("ms","MY");
    enum League {
        EPL("eng.1","EPL"), MALAYSIA("mys.1","Liga Super Malaysia");
        final String slug,title;
        League(String slug,String title){this.slug=slug;this.title=title;}
    }
    record Match(String id,long kickoff,String home,String away,String homeScore,String awayScore,
                 String penalties,String state,String type,String detail,boolean completed,boolean timeConfirmed) {
        boolean special(){return type.contains("POSTPON")||type.contains("CANCEL")||type.contains("SUSPEND")||type.contains("ABANDON")||type.contains("DELAY");}
        boolean live(long now,long fetched){return state.equals("in")&&!special()&&now>=fetched&&now-fetched<120_000&&now>=kickoff-15*60_000L&&now-kickoff<6*3_600_000L;}
        String score(){return !special()&&(state.equals("in")||completed)&&!homeScore.isEmpty()&&!awayScore.isEmpty()?homeScore+" – "+awayScore+penalties:"vs";}
        String status(long now,long fetched){
            if(type.contains("POSTPON"))return "Ditunda";
            if(type.contains("CANCEL"))return "Dibatalkan";
            if(type.contains("ABANDON"))return "Dihentikan";
            if(type.contains("SUSPEND"))return "Digantung";
            if(type.contains("DELAY"))return "Tertangguh";
            if(state.equals("in"))return live(now,fetched)?"LANGSUNG · "+detail:"Skor tersimpan · belum disahkan semula";
            if(completed)return now-kickoff>48*3_600_000L?"Rekod lama · "+date(kickoff):"Tamat · "+date(kickoff);
            if(!state.equals("pre"))return "Status belum tersedia";
            if(kickoff<now)return "Jadual belum dikemas kini";
            return timeConfirmed?"Akan datang · "+date(kickoff)+" · "+time(kickoff):"Masa belum disahkan · "+date(kickoff);
        }
    }
    record Snapshot(List<Match> matches,long fetchedAt,String error,boolean loading) {
        Match featured(long now){return ordered(matches,now,fetchedAt).stream().findFirst().orElse(null);}
        String checked(){return fetchedAt>0?"Disemak "+date(fetchedAt)+" · "+time(fetchedAt)+" MYT":"Belum dikemas kini";}
        boolean stale(long now){return fetchedAt<=0||now<fetchedAt||now-fetchedAt>10*60_000L;}
    }
    static String date(long millis){return Instant.ofEpochMilli(millis).atZone(ZONE).format(DateTimeFormatter.ofPattern("d MMM yyyy",MS));}
    static String time(long millis){return Instant.ofEpochMilli(millis).atZone(ZONE).format(DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT));}
    static List<Match> parse(League league,JSONObject json)throws Exception{
        JSONArray leagues=json.optJSONArray("leagues");boolean correct=false;
        if(leagues!=null)for(int i=0;i<leagues.length();i++)if(league.slug.equals(leagues.getJSONObject(i).optString("slug")))correct=true;
        if(!correct)throw new IllegalArgumentException("Liga sumber tidak sepadan");
        JSONArray events=json.getJSONArray("events");if(events.length()>150)throw new IllegalArgumentException("Senarai terlalu besar");
        List<Match> result=new ArrayList<>();
        for(int i=0;i<events.length();i++)try{
            JSONObject e=events.getJSONObject(i),c=e.getJSONArray("competitions").getJSONObject(0);
            JSONArray teams=c.getJSONArray("competitors");if(teams.length()!=2)continue;
            JSONObject home=null,away=null;
            for(int t=0;t<2;t++){JSONObject team=teams.getJSONObject(t);if(team.optString("homeAway").equals("home"))home=team;else if(team.optString("homeAway").equals("away"))away=team;}
            if(home==null||away==null)continue;
            String id=e.getString("id");if(!id.matches("[0-9]{1,20}"))continue;
            long kickoff=java.time.OffsetDateTime.parse(e.getString("date")).toInstant().toEpochMilli();
            JSONObject status=c.optJSONObject("status");if(status==null)status=e.getJSONObject("status");
            JSONObject type=status.getJSONObject("type");String state=type.optString("state");
            if(!Arrays.asList("pre","in","post").contains(state))continue;
            String hp=score(home.optString("shootoutScore")),ap=score(away.optString("shootoutScore"));
            String penalties=hp.isEmpty()||ap.isEmpty()?"":" ("+hp+"–"+ap+" pen)";
            result.add(new Match(id,kickoff,name(home),name(away),score(home.optString("score")),score(away.optString("score")),penalties,state,
                    type.optString("name"),clean(type.optString("shortDetail",status.optString("displayClock")),36),type.optBoolean("completed"),c.optBoolean("timeValid",false)));
        }catch(Exception ignored){ /* Skip malformed events, never substitute teams or scores. */ }
        if(events.length()>0&&result.isEmpty())throw new IllegalArgumentException("Rekod perlawanan tidak sah");
        return Collections.unmodifiableList(result);
    }
    private static String name(JSONObject competitor)throws Exception{
        JSONObject team=competitor.getJSONObject("team");String name=clean(team.optString("shortDisplayName",team.optString("displayName")),60);
        if(name.isEmpty())throw new IllegalArgumentException("Nama pasukan tiada");return name;
    }
    private static String score(String value){return value.matches("[0-9]{1,2}")?value:"";}
    private static String clean(String value,int max){String s=value.replaceAll("[\\p{Cntrl}]"," ").trim();return s.substring(0,Math.min(max,s.length()));}
    static List<Match> merge(List<Match> nearby,List<Match> today){
        Map<String,Match> map=new LinkedHashMap<>();for(Match m:nearby)map.put(m.id(),m);for(Match m:today)map.put(m.id(),m);return Collections.unmodifiableList(new ArrayList<>(map.values()));
    }
    static List<Match> ordered(List<Match> input,long now,long fetched){
        List<Match> out=new ArrayList<>(input);
        out.sort(Comparator.comparingInt((Match m)->rank(m,now,fetched)).thenComparingLong(m->m.completed()?-m.kickoff():m.kickoff()));return out;
    }
    private static int rank(Match m,long now,long fetched){if(m.live(now,fetched))return 0;if(m.state().equals("pre")&&!m.special()&&m.kickoff()>=now)return 1;if(m.completed())return 2;return 3;}
}
