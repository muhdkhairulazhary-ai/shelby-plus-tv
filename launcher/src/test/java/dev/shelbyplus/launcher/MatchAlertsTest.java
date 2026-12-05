package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class MatchAlertsTest {
    private static final String JDT="Johor Darul Ta'zim",KL="Kuala Lumpur City";
    @Test public void goalsAndFullTime(){
        assertTrue(MatchAlerts.changes(JDT,KL,-1,-1,0,0,false,false,JDT).isEmpty());          // kick-off, nothing yet
        List<String> goal=MatchAlerts.changes(JDT,KL,0,0,1,0,false,false,JDT);
        assertEquals(List.of("⚽ GOL JDT!  JDT 1 – 0 KL City"),goal);
        assertEquals(List.of("⚽ Gol  ·  JDT 1 – 1 KL City"),MatchAlerts.changes(JDT,KL,1,0,1,1,false,false,JDT));
        assertEquals(List.of("Menang!  JDT 2 – 1 KL City"),MatchAlerts.changes(JDT,KL,2,1,2,1,false,true,JDT));
        assertTrue(MatchAlerts.changes(JDT,KL,2,1,2,1,true,true,JDT).isEmpty());               // full time shown once
        assertEquals(List.of("⚽ Gol  ·  KL City 1 – 0 JDT"),MatchAlerts.changes(KL,JDT,-1,-1,1,0,false,false,JDT)); // first check mid-match
        assertEquals(List.of("Seri  ·  KL City 0 – 0 JDT"),MatchAlerts.changes(KL,JDT,0,0,0,0,false,true,JDT));
        assertTrue(MatchAlerts.changes(JDT,KL,0,0,-1,-1,false,false,JDT).isEmpty());           // no score in the source
    }
    @org.junit.Test public void bannerText(){
        org.junit.Assert.assertArrayEquals(new String[]{"GOL JDT!","JDT 2 – 1 KL City"},MatchAlerts.split("⚽ GOL JDT!  JDT 2 – 1 KL City"));
        org.junit.Assert.assertArrayEquals(new String[]{"GOL","KL City 1 – 0 JDT"},MatchAlerts.split("⚽ Gol  ·  KL City 1 – 0 JDT"));
        org.junit.Assert.assertArrayEquals(new String[]{"SERI","KL City 0 – 0 JDT"},MatchAlerts.split("Seri  ·  KL City 0 – 0 JDT"));
        org.junit.Assert.assertArrayEquals(new String[]{"MENANG!","JDT 3 – 0 KL City"},MatchAlerts.split("Menang!  JDT 3 – 0 KL City"));
    }
}
