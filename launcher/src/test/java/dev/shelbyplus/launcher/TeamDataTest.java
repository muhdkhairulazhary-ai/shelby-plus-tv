package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class TeamDataTest {
    private static JSONObject event(String id,String league,String leagueName,String home,String homeId,String away,String awayId,String ts,String status,String hs,String as) throws Exception{
        return new JSONObject().put("idEvent",id).put("idLeague",league).put("strLeague",leagueName).put("strHomeTeam",home).put("idHomeTeam",homeId).put("strAwayTeam",away).put("idAwayTeam",awayId)
            .put("strTimestamp",ts).put("dateEvent",ts.substring(0,10)).put("strTime",ts.substring(11)).put("strStatus",status).put("intHomeScore",hs).put("intAwayScore",as)
            .put("strSeason","2026-2027").put("strHomeTeamBadge","https://r2.thesportsdb.com/images/media/team/badge/a.png").put("strAwayTeamBadge","https://evil.example/b.png");
    }
    private static long utc(String s){return java.time.LocalDateTime.parse(s).toInstant(java.time.ZoneOffset.UTC).toEpochMilli();}

    @Test public void parsesNextAndLastForTheTeamOnly() throws Exception{
        JSONObject next=new JSONObject().put("events",new JSONArray()
            .put(event("2546198","4792","Malaysian Super League","Johor Darul Ta'zim","139018","Kuala Lumpur City","139324","2026-12-06T12:15:00","NS",JSONObject.NULL.toString(),"null"))
            .put(event("1","4792","Malaysian Super League","Sabah","139453","Penang","139343","2026-12-06T10:00:00","NS","","")));
        JSONObject last=new JSONObject().put("results",new JSONArray()
            .put(event("2579987","4719","AFC Champions League Elite","Johor Darul Ta'zim","139018","Daejeon Hana Citizen","1","2026-12-01T11:00:00","FT","3","1")));
        List<TeamData.Fixture> all=new ArrayList<>(TeamData.parseEvents(next,"events","139018"));all.addAll(TeamData.parseEvents(last,"results","139018"));
        assertEquals(2,all.size());
        TeamData.Fixture n=TeamData.next(all,utc("2026-12-04T07:00:00"));
        assertEquals("Kuala Lumpur City",n.away());assertEquals("Liga Super",n.competition());assertTrue(n.timeConfirmed());
        assertEquals("20:15",FootballData.time(n.kickoff())); // 12:15 UTC is 20:15 in Malaysia
        assertEquals("",n.awayLogo()); // untrusted crest hosts are dropped
        assertFalse(n.hasScore());
        TeamData.Fixture l=TeamData.last(all);
        assertEquals("ACL Elite",l.competition());assertEquals("M",l.outcome("Johor Darul Ta'zim"));assertEquals("K",l.outcome("Daejeon Hana Citizen"));
        assertEquals("Daejeon Hana Citizen",l.opponent("Johor Darul Ta'zim"));
        assertEquals("2026-2027",TeamData.season(all,utc("2026-12-04T07:00:00")));
    }
    @Test public void missingDataStaysMissing() throws Exception{
        assertTrue(TeamData.parseEvents(new JSONObject().put("events",JSONObject.NULL),"events","139018").isEmpty());
        assertTrue(TeamData.parseEvents(null,"events","139018").isEmpty());
        assertNull(TeamData.next(new ArrayList<>(),0));assertNull(TeamData.last(new ArrayList<>()));
        assertEquals("2026-2027",TeamData.season(new ArrayList<>(),utc("2026-12-04T07:00:00")));
        assertEquals("2025-2026",TeamData.season(new ArrayList<>(),utc("2026-03-04T07:00:00")));
    }
    @Test public void standingRowForTeam() throws Exception{
        JSONObject table=new JSONObject().put("table",new JSONArray()
            .put(new JSONObject().put("intRank","1").put("idTeam","139334").put("strTeam","Selangor").put("intPlayed","7").put("intPoints","21").put("strForm","WWWWW"))
            .put(new JSONObject().put("intRank","2").put("idTeam","139018").put("strTeam","Johor Darul Ta'zim").put("intPlayed","6").put("intPoints","18").put("strForm","WWDLW")));
        TeamData.Standing s=TeamData.parseTable(table,"139018");
        assertEquals(2,s.rank());assertEquals(18,s.points());assertEquals(6,s.played());assertEquals("WWDLW",s.form());
        assertNull(TeamData.parseTable(table,"156307"));
        assertNull(TeamData.parseTable(new JSONObject(),"139018"));
    }
    @Test public void namesAndCompetitions(){
        assertEquals("JDT",TeamData.shortName("Johor Darul Ta'zim"));assertEquals("JDT",TeamData.shortName("Johor Darul Tazim"));
        assertEquals("Kelantan RW",TeamData.shortName("Kelantan Red Warrior"));assertEquals("Sabah",TeamData.shortName("Sabah"));
        assertEquals("Piala Malaysia",TeamData.competition("Malaysia Cup"));
        assertTrue(TeamData.same("Johor Darul Ta'zim","johor darul tazim"));
        assertEquals("dalam 2 hari",TeamData.countdown(utc("2026-12-06T12:15:00"),utc("2026-12-04T07:00:00")));
        assertEquals("dalam 1:15:00",TeamData.countdown(utc("2026-12-06T12:15:00"),utc("2026-12-06T11:00:00")));
        assertEquals("",TeamData.countdown(utc("2026-12-06T12:15:00"),utc("2026-12-06T13:00:00")));
    }
}
