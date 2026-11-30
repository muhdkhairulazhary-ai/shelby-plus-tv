package dev.shelbyplus.launcher;

import org.junit.Test;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

public class FootballDataTest {
    private JSONObject sample(String slug)throws Exception{
        try(java.io.InputStream in=getClass().getResourceAsStream("/football/"+slug+".json")){
            return new JSONObject(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
    }
    private JSONObject competition(JSONObject json)throws Exception{return json.getJSONArray("events").getJSONObject(0).getJSONArray("competitions").getJSONObject(0);}
    private FootballData.Match modified(String state,String type,boolean complete)throws Exception{
        JSONObject json=sample("eng.1");JSONObject status=competition(json).getJSONObject("status");
        status.getJSONObject("type").put("state",state).put("name",type).put("completed",complete).put("shortDetail","HT");
        return FootballData.parse(FootballData.League.EPL,json).get(0);
    }
    @Test public void primaryProviderPayloadParsesBothLeagues()throws Exception{
        assertEquals("Coventry",FootballData.parse(FootballData.League.EPL,sample("eng.1")).get(0).home());
        assertEquals(2,FootballData.parse(FootballData.League.MALAYSIA,sample("mys.1")).size());
    }
    @Test public void mismatchedLeagueRejected()throws Exception{
        assertThrows(IllegalArgumentException.class,()->FootballData.parse(FootballData.League.EPL,sample("mys.1")));
    }
    @Test public void homeAwayOrderIndependent()throws Exception{
        JSONObject json=sample("eng.1");JSONArray teams=competition(json).getJSONArray("competitors");
        Object home=teams.get(0),away=teams.get(1);teams.put(0,away).put(1,home);
        assertEquals("Coventry",FootballData.parse(FootballData.League.EPL,json).get(0).home());
    }
    @Test public void scheduledProviderZeroScoresAreNotResults()throws Exception{
        FootballData.Match m=FootballData.parse(FootballData.League.EPL,sample("eng.1")).get(0);
        assertEquals("vs",m.score());assertTrue(m.status(m.kickoff()-1000,m.kickoff()-1000).contains("Akan datang"));
    }
    @Test public void halftimeLiveExpiresAndNeverInventsMinutes()throws Exception{
        FootballData.Match m=modified("in","STATUS_HALFTIME",false);long now=m.kickoff()+45*60_000;
        assertTrue(m.live(now,now));assertEquals("LANGSUNG · HT",m.status(now,now));
        assertFalse(m.live(now+121_000,now));assertTrue(m.status(now+121_000,now).startsWith("Skor tersimpan"));
        assertFalse(m.live(now+7*3_600_000L,now+7*3_600_000L));
    }
    @Test public void postponedAndCancelledNeverClaimLiveOrScore()throws Exception{
        FootballData.Match m=modified("in","STATUS_POSTPONED",false);assertFalse(m.live(m.kickoff(),m.kickoff()));assertEquals("Ditunda",m.status(m.kickoff(),m.kickoff()));assertEquals("vs",m.score());
        assertEquals("Dibatalkan",modified("post","STATUS_CANCELED",false).status(0,0));
    }
    @Test public void staleHistoricalResultClearlyDated()throws Exception{
        FootballData.Match m=FootballData.parse(FootballData.League.MALAYSIA,sample("mys.1")).get(0);
        assertEquals("1 – 0",m.score());String status=m.status(Instant.parse("2026-11-30T22:00:00Z").toEpochMilli(),Instant.parse("2026-11-30T22:00:00Z").toEpochMilli());
        assertTrue(status.startsWith("Rekod lama"));assertTrue(status.contains("2026"));assertFalse(status.contains("LANGSUNG"));
    }
    @Test public void futureKickoffConvertedToMalaysiaAcrossMidnight()throws Exception{
        FootballData.Match m=FootballData.parse(FootballData.League.EPL,sample("eng.1")).get(0);
        assertEquals("04:00",FootballData.time(m.kickoff()));assertTrue(FootballData.date(m.kickoff()).startsWith("2 Dis"));
    }
    @Test public void missingTeamOrMalformedScoreIsNotInvented()throws Exception{
        JSONObject json=sample("eng.1");competition(json).getJSONArray("competitors").getJSONObject(0).remove("team");
        JSONObject missingTeam=json;assertThrows(IllegalArgumentException.class,()->FootballData.parse(FootballData.League.EPL,missingTeam));
        json=sample("mys.1");competition(json).getJSONArray("competitors").getJSONObject(0).put("score","null");
        assertEquals("vs",FootballData.parse(FootballData.League.MALAYSIA,json).get(0).score());
    }
    @Test public void todayOverridesDuplicateAndLiveRanksFirst()throws Exception{
        FootballData.Match scheduled=FootballData.parse(FootballData.League.EPL,sample("eng.1")).get(0),live=modified("in","STATUS_IN_PROGRESS",false);
        List<FootballData.Match> merged=FootballData.merge(List.of(scheduled),List.of(live));assertEquals(1,merged.size());assertEquals("in",merged.get(0).state());
        FootballData.Match past=FootballData.parse(FootballData.League.MALAYSIA,sample("mys.1")).get(0);
        assertEquals(live,FootballData.ordered(List.of(past,live),live.kickoff(),live.kickoff()).get(0));
    }
    @Test public void staleScheduledMatchNeverBecomesAutomaticLive()throws Exception{
        FootballData.Match m=FootballData.parse(FootballData.League.EPL,sample("eng.1")).get(0);
        assertFalse(m.live(m.kickoff()+60_000,m.kickoff()+60_000));assertEquals("Jadual belum dikemas kini",m.status(m.kickoff()+60_000,m.kickoff()+60_000));
    }
}
