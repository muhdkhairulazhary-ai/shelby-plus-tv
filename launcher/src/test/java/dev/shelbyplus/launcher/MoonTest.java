package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class MoonTest {
    @Test public void phaseFollowsTheHijriDay(){
        assertTrue(Moon.illumination(1)<0.02f);          // new moon: nothing to draw
        assertTrue(Moon.illumination(3)>0.03f&&Moon.illumination(3)<0.12f); // thin crescent
        float half=Moon.illumination(8);assertTrue(half>0.4f&&half<0.65f);
        assertTrue(Moon.illumination(15)>0.99f);         // full
        assertTrue(Moon.illumination(12)>0.8f&&Moon.illumination(12)<0.99f); // gibbous
        assertTrue(Moon.waxing(10));assertFalse(Moon.waxing(22));
        assertTrue(Moon.illumination(22)<Moon.illumination(18));
    }
    @Test public void onlyNightScenesHaveAMoon(){
        assertNotNull(Moon.spot(HomeScene.PANTAI));assertNotNull(Moon.spot(HomeScene.MASJID));assertNotNull(Moon.spot(HomeScene.BANDAR));
        assertNull(Moon.spot(HomeScene.BUKIT));assertNull(Moon.spot(HomeScene.HUTAN));assertNull(Moon.spot("custom"));
        float[] p=Moon.spot(HomeScene.PANTAI);assertTrue(p[1]>470&&p[1]<620); // in the open sky between widgets and dock
    }
}
