package dev.shelbyplus.launcher;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Favourite-team data from TheSportsDB's free API: the team's next fixture, its latest result and
 * its Liga Super position. Each part is optional; anything missing is simply not shown.
 */
final class TeamData {
    static final String DEFAULT_ID="139018",DEFAULT_NAME="Johor Darul Ta'zim";
    static final String LIGA_SUPER="4792";
    /** Liga Super clubs as a fallback for the picker when the team list cannot be fetched. */
    static final String[][] FALLBACK_TEAMS={{"139018","Johor Darul Ta'zim"},{"139334","Selangor"},{"139324","Kuala Lumpur City"},{"156307","Kelantan Red Warrior"},
        {"139395","DPMM"},{"139346","Kuching City"},{"139453","Sabah"},{"139343","Penang"},{"139342","Negeri Sembilan"},{"150506","Melaka"}};
    private static final Locale MS=new Locale("ms","MY");

    record Fixture(String id,long kickoff,boolean timeConfirmed,String home,String away,String homeScore,String awayScore,
                   String competition,String status,boolean completed,String homeLogo,String awayLogo,String leagueId,String season) {
        boolean hasScore(){return completed&&!homeScore.isEmpty()&&!awayScore.isEmpty();}
        /** From the favourite's point of view: "M" win, "S" draw, "K" loss, "" unknown. */
        String outcome(String team){
            if(!hasScore())return "";int h=Integer.parseInt(homeScore),a=Integer.parseInt(awayScore);
            boolean home=same(this.home,team);if(h==a)return "S";return (h>a)==home?"M":"K";
        }
        String opponent(String team){return same(home,team)?away:home;}
        boolean atHome(String team){return same(home,team);}
    }
    record Standing(int rank,String team,int played,int points,String form) {}
    record Team(String id,String name,String badge) {}
    record Snapshot(String teamId,String team,Fixture next,Fixture last,Standing standing,long fetchedAt,String error,boolean loading) {
        boolean empty(){return next==null&&last==null&&standing==null;}
        String checked(){return fetchedAt>0?"Disemak "+FootballData.date(fetchedAt)+" · "+FootballData.time(fetchedAt)+" MYT":"Belum dikemas kini";}
    }

    static boolean same(String a,String b){return a!=null&&b!=null&&normal(a).equals(normal(b));}
    private static String normal(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}

    /** {@code key} is "events" (eventsnext) or "results" (eventslast). Keeps only fixtures of {@code teamId}. */
    static List<Fixture> parseEvents(JSONObject json,String key,String teamId){
        JSONArray events=json==null?null:json.optJSONArray(key);if(events==null)return Collections.emptyList();
        List<Fixture> out=new ArrayList<>();
        for(int i=0;i<Math.min(events.length(),40);i++)try{
            JSONObject e=events.getJSONObject(i);
            if(!teamId.equals(e.optString("idHomeTeam"))&&!teamId.equals(e.optString("idAwayTeam")))continue;
            String id=e.getString("idEvent");if(!id.matches("[0-9]{1,20}"))continue;
            String home=clean(e.optString("strHomeTeam"),60),away=clean(e.optString("strAwayTeam"),60);if(home.isEmpty()||away.isEmpty())continue;
            String timestamp=e.optString("strTimestamp"),time=e.optString("strTime");boolean confirmed=!timestamp.isEmpty()&&!timestamp.equals("null")||!time.isEmpty()&&!time.equals("null")&&!time.startsWith("00:00");
            long kickoff;
            if(!timestamp.isEmpty()&&!timestamp.equals("null")){
                try{kickoff=java.time.OffsetDateTime.parse(timestamp).toInstant().toEpochMilli();}
                catch(java.time.DateTimeException noOffset){kickoff=java.time.LocalDateTime.parse(timestamp).toInstant(java.time.ZoneOffset.UTC).toEpochMilli();}
            }else kickoff=LocalDate.parse(e.getString("dateEvent")).atTime(time.isEmpty()||time.equals("null")?java.time.LocalTime.MIDNIGHT:java.time.LocalTime.parse(time)).toInstant(java.time.ZoneOffset.UTC).toEpochMilli();
            String status=e.optString("strStatus").toUpperCase(Locale.ROOT);
            boolean completed=status.equals("FT")||status.equals("AET")||status.equals("PEN")||status.equals("MATCH FINISHED");
            out.add(new Fixture(id,kickoff,confirmed,home,away,score(e.optString("intHomeScore")),score(e.optString("intAwayScore")),
                competition(e.optString("strLeague")),status,completed,FootballData.logoUrl(e.optString("strHomeTeamBadge")),FootballData.logoUrl(e.optString("strAwayTeamBadge")),
                e.optString("idLeague"),clean(e.optString("strSeason"),12)));
        }catch(Exception ignored){ /* Skip malformed events; never invent a fixture. */ }
        return out;
    }
    /** The row of {@code teamId} in a lookuptable response, or null if absent (e.g. outside the free top rows). */
    static Standing parseTable(JSONObject json,String teamId){
        JSONArray table=json==null?null:json.optJSONArray("table");if(table==null)return null;
        for(int i=0;i<Math.min(table.length(),40);i++){
            JSONObject row=table.optJSONObject(i);if(row==null||!teamId.equals(row.optString("idTeam")))continue;
            int rank=row.optInt("intRank",0),played=row.optInt("intPlayed",-1),points=row.optInt("intPoints",-1);
            if(rank<=0||played<0||points<0)return null;
            String form=row.optString("strForm").toUpperCase(Locale.ROOT).replaceAll("[^WDL]","");
            return new Standing(rank,clean(row.optString("strTeam"),60),played,points,form.substring(0,Math.min(5,form.length())));
        }
        return null;
    }
    static List<Team> parseTeams(JSONObject json){
        JSONArray teams=json==null?null:json.optJSONArray("teams");List<Team> out=new ArrayList<>();if(teams==null)return out;
        for(int i=0;i<Math.min(teams.length(),40);i++){JSONObject t=teams.optJSONObject(i);if(t==null)continue;String id=t.optString("idTeam"),name=clean(t.optString("strTeam"),60);
            if(id.matches("[0-9]{1,12}")&&!name.isEmpty())out.add(new Team(id,name,FootballData.logoUrl(t.optString("strBadge"))));}
        out.sort((a,b)->a.name().compareToIgnoreCase(b.name()));return out;
    }
    /** Soonest upcoming fixture (not finished, not more than 3h past kickoff). */
    static Fixture next(List<Fixture> fixtures,long now){
        Fixture best=null;
        for(Fixture f:fixtures)if(!f.completed()&&f.kickoff()>now-3*3_600_000L&&(best==null||f.kickoff()<best.kickoff()))best=f;
        return best;
    }
    /** Latest finished fixture with a score. */
    static Fixture last(List<Fixture> fixtures){
        Fixture best=null;for(Fixture f:fixtures)if(f.hasScore()&&(best==null||f.kickoff()>best.kickoff()))best=f;return best;
    }
    /** Liga Super season label, e.g. "2026-2027"; prefers what the source itself reports. */
    static String season(List<Fixture> fixtures,long now){
        for(Fixture f:fixtures)if(LIGA_SUPER.equals(f.leagueId())&&f.season().matches("[0-9]{4}-[0-9]{4}"))return f.season();
        LocalDate d=Instant.ofEpochMilli(now).atZone(FootballData.ZONE).toLocalDate();int start=d.getMonthValue()>=7?d.getYear():d.getYear()-1;
        return start+"-"+(start+1);
    }
    /** Short competition names for the card. */
    static String competition(String league){
        String l=clean(league==null?"":league,60);
        switch(l){
            case "Malaysian Super League":return "Liga Super";
            case "Malaysia Cup":return "Piala Malaysia";
            case "Malaysia FA Cup":return "Piala FA";
            case "Malaysian Charity Shield":case "Malaysia Charity Shield":return "Piala Sumbangsih";
            case "AFC Champions League Elite":return "ACL Elite";
            case "AFC Champions League Two":return "ACL Two";
            case "AFC Champions League":return "Liga Juara AFC";
            case "ASEAN Club Championship":return "Kejohanan Kelab ASEAN";
            default:return l.length()>22?l.substring(0,21)+"…":l;
        }
    }
    /** Names that fit under a crest. */
    static String shortName(String team){
        if(team==null)return "";
        switch(normal(team)){
            case "johordarultazim":return "JDT";
            case "kualalumpurcity":return "KL City";
            case "kelantanredwarrior":return "Kelantan RW";
            case "negerisembilan":return "N. Sembilan";
            case "kuchingcity":return "Kuching City";
            default:return team.length()>14?team.substring(0,13)+"…":team;
        }
    }
    static String when(long kickoff,boolean confirmed,long now){
        LocalDate day=Instant.ofEpochMilli(kickoff).atZone(FootballData.ZONE).toLocalDate(),today=Instant.ofEpochMilli(now).atZone(FootballData.ZONE).toLocalDate();
        String d=day.equals(today)?"Hari ini":day.equals(today.plusDays(1))?"Esok":day.equals(today.minusDays(1))?"Semalam":Instant.ofEpochMilli(kickoff).atZone(FootballData.ZONE).format(DateTimeFormatter.ofPattern("EEE, d MMM",MS));
        return d;
    }
    static String countdown(long kickoff,long now){
        long s=(kickoff-now)/1000;if(s<=0)return "";
        if(s>=48*3600)return "dalam "+(s/86400)+" hari";
        return String.format(Locale.ROOT,"dalam %d:%02d:%02d",s/3600,(s/60)%60,s%60);
    }
    private static String score(String value){return value!=null&&value.matches("[0-9]{1,2}")?value:"";}
    private static String clean(String value,int max){if(value==null||value.equals("null"))return "";String s=value.replaceAll("[\\p{Cntrl}]"," ").trim();return s.substring(0,Math.min(max,s.length()));}
}
