package dev.shelbyplus.launcher;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Leagues, tables and day grouping for Pusat Bola. Pure (no Android), tested. Nothing invented. */
final class FootballCenterData {
    private FootballCenterData(){}
    private static final Locale MS=new Locale("ms","MY");

    enum League {
        UCL("uefa.champions","Liga Juara-Juara","UCL",0xFF1C2A6B),
        EPL("eng.1","Premier League","PL",0xFF3D195B),
        LALIGA("esp.1","La Liga","LL",0xFFEE8707),
        SERIEA("ita.1","Serie A","SA",0xFF0A5C36),
        BUNDESLIGA("ger.1","Bundesliga","BL",0xFFD20515),
        LIGUE1("fra.1","Ligue 1","L1",0xFF2B3A67),
        MALAYSIA("mys.1","Liga Super","MY",0xFFC8102E);
        final String slug,title,mark;final int color;
        League(String slug,String title,String mark,int color){this.slug=slug;this.title=title;this.mark=mark;this.color=color;}
        boolean espn(){return this!=MALAYSIA;}
        String source(){return espn()?"ESPN":"TheSportsDB";}
        /** Full name for the status line ("Liga Super Malaysia"). */
        String full(){return this==MALAYSIA?"Liga Super Malaysia":title;}
        static League of(FootballData.League l){return l==FootballData.League.MALAYSIA?MALAYSIA:EPL;}
    }

    /** One table row; {@code zone} is the source's own colour for that position (0 when none). */
    record Row(int rank,String team,String logo,int played,int won,int drawn,int lost,int goalsFor,int goalsAgainst,int points,int zone,String zoneName) {
        String difference(){int d=goalsFor-goalsAgainst;return d>0?"+"+d:String.valueOf(d);}
    }
    /** A titled table (one per group; most leagues have one). */
    record Table(String title,List<Row> rows) {}

    /** ESPN /apis/v2/sports/soccer/{slug}/standings. */
    static List<Table> parseEspnStandings(JSONObject json)throws Exception{
        List<Table> out=new ArrayList<>();
        JSONArray children=json.optJSONArray("children");
        if(children==null){JSONObject s=json.optJSONObject("standings");if(s!=null)children=new JSONArray().put(new JSONObject().put("name","").put("standings",s));}
        if(children==null)throw new IllegalArgumentException("Kedudukan tiada");
        for(int c=0;c<Math.min(children.length(),16);c++){
            JSONObject child=children.getJSONObject(c);JSONObject standings=child.optJSONObject("standings");if(standings==null)continue;
            JSONArray entries=standings.optJSONArray("entries");if(entries==null)continue;
            List<Row> rows=new ArrayList<>();
            for(int i=0;i<Math.min(entries.length(),40);i++)try{
                JSONObject e=entries.getJSONObject(i),team=e.getJSONObject("team");
                String name=clean(team.optString("shortDisplayName",team.optString("displayName")),40);if(name.isEmpty())continue;
                JSONArray logos=team.optJSONArray("logos");String logo=logos!=null&&logos.length()>0?FootballData.logoUrl(logos.getJSONObject(0).optString("href")):"";
                Map<String,Double> st=new HashMap<>();JSONArray stats=e.optJSONArray("stats");
                if(stats!=null)for(int s=0;s<stats.length();s++){JSONObject x=stats.getJSONObject(s);if(x.has("value")&&!x.isNull("value"))st.put(x.optString("name"),x.optDouble("value"));}
                if(!st.containsKey("points")||!st.containsKey("gamesPlayed"))continue;
                JSONObject note=e.optJSONObject("note");int zone=note==null?0:color(note.optString("color"));
                rows.add(new Row(n(st,"rank",i+1),name,logo,n(st,"gamesPlayed",0),n(st,"wins",0),n(st,"ties",0),n(st,"losses",0),
                        n(st,"pointsFor",0),n(st,"pointsAgainst",0),n(st,"points",0),zone,note==null?"":clean(note.optString("description"),40)));
            }catch(Exception ignored){ /* skip a malformed row */ }
            rows.sort(Comparator.comparingInt(Row::rank));
            if(!rows.isEmpty())out.add(new Table(children.length()>1?clean(child.optString("name"),40):"",Collections.unmodifiableList(rows)));
        }
        if(out.isEmpty())throw new IllegalArgumentException("Kedudukan kosong");
        return out;
    }
    /** TheSportsDB lookuptable.php. */
    static List<Table> parseSportsDbTable(JSONObject json){
        JSONArray table=json==null?null:json.optJSONArray("table");List<Row> rows=new ArrayList<>();
        if(table!=null)for(int i=0;i<Math.min(table.length(),40);i++){
            JSONObject r=table.optJSONObject(i);if(r==null)continue;
            String name=clean(r.optString("strTeam"),40);int rank=r.optInt("intRank",0),played=r.optInt("intPlayed",-1),points=r.optInt("intPoints",-1);
            if(name.isEmpty()||rank<=0||played<0||points<0)continue;
            rows.add(new Row(rank,name,FootballData.logoUrl(r.optString("strBadge")),played,r.optInt("intWin",0),r.optInt("intDraw",0),r.optInt("intLoss",0),
                    r.optInt("intGoalsFor",0),r.optInt("intGoalsAgainst",0),points,0,""));
        }
        rows.sort(Comparator.comparingInt(Row::rank));
        return rows.isEmpty()?Collections.emptyList():Collections.singletonList(new Table("",Collections.unmodifiableList(rows)));
    }

    /** Matches of one day under a heading such as "HARI INI · AHAD 13 DIS". */
    record Day(String title,List<FootballData.Match> matches) {}

    /** Keputusan: live and finished, newest day first. Jadual: live and upcoming, soonest first. */
    static List<Day> days(List<FootballData.Match> matches,boolean results,long now){
        List<FootballData.Match> pick=new ArrayList<>();
        for(FootballData.Match m:matches){
            boolean live=m.state().equals("in"),done=m.completed()||m.state().equals("post");
            if(results?(live||done):(live||m.state().equals("pre")))pick.add(m);
        }
        pick.sort(results?Comparator.comparingLong(FootballData.Match::kickoff).reversed():Comparator.comparingLong(FootballData.Match::kickoff));
        LocalDate today=Instant.ofEpochMilli(now).atZone(FootballData.ZONE).toLocalDate();
        Map<LocalDate,List<FootballData.Match>> byDay=new LinkedHashMap<>();
        for(FootballData.Match m:pick)byDay.computeIfAbsent(Instant.ofEpochMilli(m.kickoff()).atZone(FootballData.ZONE).toLocalDate(),d->new ArrayList<>()).add(m);
        List<Day> out=new ArrayList<>();
        for(Map.Entry<LocalDate,List<FootballData.Match>> e:byDay.entrySet()){
            List<FootballData.Match> list=e.getValue();
            if(results)list.sort(Comparator.comparingLong(FootballData.Match::kickoff)); // within a day, in kickoff order
            out.add(new Day(dayTitle(e.getKey(),today),Collections.unmodifiableList(list)));
        }
        return out;
    }
    static String dayTitle(LocalDate day,LocalDate today){
        String date=day.format(DateTimeFormatter.ofPattern("EEEE d MMM",MS)).toUpperCase(MS);
        if(day.equals(today))return "HARI INI · "+date;
        if(day.equals(today.minusDays(1)))return "SEMALAM · "+date;
        if(day.equals(today.plusDays(1)))return "ESOK · "+date;
        return date;
    }
    /** Score line and the small status under it, e.g. ("2 – 1","LANGSUNG · 67'"), ("21:30","SEDIA"), ("3 – 0","TAMAT"). */
    static String[] scoreLine(FootballData.Match m,long now,long fetched){
        if(m.special())return new String[]{"–",m.status(now,fetched).toUpperCase(MS)};
        if(m.state().equals("in"))return new String[]{m.hasScore()?m.homeScore()+" – "+m.awayScore():"vs",m.live(now,fetched)?"LANGSUNG · "+m.detail():"BERLANGSUNG"};
        if(m.completed()||m.state().equals("post"))return new String[]{m.hasScore()?m.homeScore()+" – "+m.awayScore():"–",m.detail().equals("PEN")?"TAMAT (PEN)":m.detail().equals("AET")?"TAMAT (AET)":"TAMAT"};
        return new String[]{m.timeConfirmed()?FootballData.time(m.kickoff()):"TBC",m.kickoff()-now<24*3_600_000L&&m.kickoff()>now?"SEDIA":"AKAN DATANG"};
    }
    /** Which tab to open first: results when something is live or just ended, else the fixtures. */
    static boolean startOnResults(List<FootballData.Match> matches,long now){
        boolean soon=false;
        for(FootballData.Match m:matches){
            if(m.state().equals("in"))return true;
            if(m.completed()&&now-m.kickoff()<18*3_600_000L)return true;
            if(m.state().equals("pre")&&m.kickoff()>now&&m.kickoff()-now<48*3_600_000L)soon=true;
        }
        return !soon;
    }
    private static int n(Map<String,Double> m,String k,int def){Double v=m.get(k);return v==null||v.isNaN()?def:(int)Math.round(v);}
    static int color(String hex){
        if(hex==null||!hex.matches("#?[0-9A-Fa-f]{6}"))return 0;
        return 0xFF000000|Integer.parseInt(hex.startsWith("#")?hex.substring(1):hex,16);
    }
    private static String clean(String value,int max){String s=value==null?"":value.replaceAll("[\\p{Cntrl}]"," ").trim();return s.substring(0,Math.min(max,s.length()));}
}
