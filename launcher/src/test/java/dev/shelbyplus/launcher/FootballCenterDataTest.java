package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.*;

public class FootballCenterDataTest {
    private static JSONObject stat(String name,double value)throws Exception{return new JSONObject().put("name",name).put("value",value);}
    private static JSONObject entry(String team,int rank,int played,int w,int d,int l,int gf,int ga,int pts,String noteColor)throws Exception{
        JSONObject e=new JSONObject().put("team",new JSONObject().put("displayName",team).put("shortDisplayName",team)
                .put("logos",new JSONArray().put(new JSONObject().put("href","https://a.espncdn.com/i/teamlogos/soccer/500/359.png"))));
        e.put("stats",new JSONArray().put(stat("rank",rank)).put(stat("gamesPlayed",played)).put(stat("wins",w)).put(stat("ties",d)).put(stat("losses",l))
                .put(stat("pointsFor",gf)).put(stat("pointsAgainst",ga)).put(stat("points",pts)));
        if(noteColor!=null)e.put("note",new JSONObject().put("color",noteColor).put("description","Champions League"));
        return e;
    }
    @Test public void espnStandings()throws Exception{
        JSONObject json=new JSONObject().put("children",new JSONArray().put(new JSONObject().put("name","Premier League")
                .put("standings",new JSONObject().put("entries",new JSONArray()
                        .put(entry("Liverpool",2,15,10,3,2,30,13,33,null))
                        .put(entry("Arsenal",1,15,11,3,1,30,8,36,"#81D6AC"))))));
        List<FootballCenterData.Table> t=FootballCenterData.parseEspnStandings(json);
        assertEquals(1,t.size());assertEquals("",t.get(0).title());
        FootballCenterData.Row first=t.get(0).rows().get(0);
        assertEquals("Arsenal",first.team());assertEquals(36,first.points());assertEquals("+22",first.difference());
        assertEquals(0xFF81D6AC,first.zone());assertEquals("Champions League",first.zoneName());
        assertTrue(first.logo().startsWith("https://a.espncdn.com/"));
        assertEquals(0,t.get(0).rows().get(1).zone());
    }
    @Test(expected=IllegalArgumentException.class) public void emptyStandingsRejected()throws Exception{
        FootballCenterData.parseEspnStandings(new JSONObject().put("children",new JSONArray()));
    }
    @Test public void sportsDbTable()throws Exception{
        JSONObject json=new JSONObject().put("table",new JSONArray()
                .put(new JSONObject().put("intRank","2").put("strTeam","Selangor").put("intPlayed","10").put("intWin","6").put("intDraw","2").put("intLoss","2").put("intGoalsFor","20").put("intGoalsAgainst","12").put("intPoints","20"))
                .put(new JSONObject().put("intRank","1").put("strTeam","Johor Darul Ta'zim").put("intPlayed","10").put("intWin","10").put("intDraw","0").put("intLoss","0").put("intGoalsFor","35").put("intGoalsAgainst","3").put("intPoints","30").put("strBadge","https://evil.example/x.png")));
        List<FootballCenterData.Table> t=FootballCenterData.parseSportsDbTable(json);
        assertEquals("Johor Darul Ta'zim",t.get(0).rows().get(0).team());
        assertEquals("",t.get(0).rows().get(0).logo()); // untrusted host dropped
        assertEquals("+32",t.get(0).rows().get(0).difference());
        assertTrue(FootballCenterData.parseSportsDbTable(new JSONObject()).isEmpty());
    }
    private static FootballData.Match m(String id,ZonedDateTime at,String state,boolean done,String hs,String as,String detail){
        return new FootballData.Match(id,at.toInstant().toEpochMilli(),"Home "+id,"Away "+id,hs,as,"",state,done?"STATUS_FULL_TIME":state.equals("in")?"STATUS_IN_PROGRESS":"STATUS_SCHEDULED",detail,done,true,"","");
    }
    @Test public void daysSplitIntoResultsAndFixtures(){
        ZonedDateTime now=ZonedDateTime.of(2026,12,13,14,0,0,0,FootballData.ZONE);
        List<FootballData.Match> all=Arrays.asList(
                m("1",now.minusDays(1).withHour(23),"post",true,"3","0","FT"),
                m("2",now.minusMinutes(60),"in",false,"2","1","67'"),
                m("3",now.withHour(21).withMinute(30),"pre",false,"","",""),
                m("4",now.plusDays(1).withHour(3),"pre",false,"","",""),
                m("5",now.minusDays(1).withHour(20),"post",true,"1","1","FT"));
        long t=now.toInstant().toEpochMilli();
        List<FootballCenterData.Day> results=FootballCenterData.days(all,true,t);
        assertEquals(2,results.size());
        assertTrue(results.get(0).title().startsWith("HARI INI · "));
        assertEquals("2",results.get(0).matches().get(0).id());
        assertTrue(results.get(1).title().startsWith("SEMALAM · "));
        assertEquals("5",results.get(1).matches().get(0).id()); // earlier kickoff first within the day
        List<FootballCenterData.Day> fixtures=FootballCenterData.days(all,false,t);
        assertEquals("2",fixtures.get(0).matches().get(0).id()); // live first
        assertEquals("3",fixtures.get(0).matches().get(1).id());
        assertTrue(fixtures.get(1).title().startsWith("ESOK · "));
        assertTrue(FootballCenterData.startOnResults(all,t));
    }
    @Test public void scoreLines(){
        ZonedDateTime now=ZonedDateTime.of(2026,12,13,14,0,0,0,FootballData.ZONE);long t=now.toInstant().toEpochMilli();
        assertArrayEquals(new String[]{"3 – 0","TAMAT"},FootballCenterData.scoreLine(m("1",now.minusHours(20),"post",true,"3","0","FT"),t,t));
        assertArrayEquals(new String[]{"21:30","SEDIA"},FootballCenterData.scoreLine(m("3",now.withHour(21).withMinute(30),"pre",false,"","",""),t,t));
        assertArrayEquals(new String[]{"2 – 1","LANGSUNG · 67'"},FootballCenterData.scoreLine(m("2",now.minusMinutes(60),"in",false,"2","1","67'"),t,t));
        assertEquals(0,FootballCenterData.color("bad"));assertEquals(0xFF112233,FootballCenterData.color("#112233"));
        assertEquals("HARI INI · AHAD 13 DIS",FootballCenterData.dayTitle(LocalDate.of(2026,12,13),LocalDate.of(2026,12,13)));
    }
}
