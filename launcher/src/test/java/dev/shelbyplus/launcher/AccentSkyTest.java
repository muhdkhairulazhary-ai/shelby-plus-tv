package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class AccentSkyTest {
    private static final long H=3_600_000L,M=60_000L;
    @Test public void skyFollowsTheSun(){
        long fajr=5*H+42*M,dhuhr=12*H+58*M,asr=16*H+21*M,maghrib=18*H+58*M,isha=20*H+13*M;
        assertEquals(SkyTint.NIGHT,SkyTint.at(2*H,fajr,dhuhr,asr,maghrib,isha));
        assertEquals(SkyTint.DAWN,SkyTint.at(fajr,fajr,dhuhr,asr,maghrib,isha));
        assertEquals(SkyTint.CLEAR,SkyTint.at(10*H,fajr,dhuhr,asr,maghrib,isha));
        assertEquals(SkyTint.GOLD,SkyTint.at(maghrib-30*M,fajr,dhuhr,asr,maghrib,isha));
        assertEquals(SkyTint.NIGHT,SkyTint.at(23*H,fajr,dhuhr,asr,maghrib,isha));
        int mid=SkyTint.at(fajr+40*M,fajr,dhuhr,asr,maghrib,isha);
        assertNotEquals(SkyTint.DAWN,mid);assertNotEquals(SkyTint.SUNRISE,mid);
        assertEquals(0xFF808080,SkyTint.mix(0xFF000000,0xFFFFFFFF,.5f));
        // One minute later is only a small step.
        int a=SkyTint.at(maghrib,fajr,dhuhr,asr,maghrib,isha),b=SkyTint.at(maghrib+M,fajr,dhuhr,asr,maghrib,isha);
        assertTrue(Math.abs(((a>>>24)&255)-((b>>>24)&255))<=3);
    }
    @Test public void malaysiaPackFollowsPrayerTimes(){
        java.time.ZoneId z=PrayerTimes.ZONE;java.util.List<PrayerTimes.Day> none=java.util.Collections.emptyList();
        long morning=java.time.ZonedDateTime.of(2026,12,13,10,0,0,0,z).toInstant().toEpochMilli();
        long evening=java.time.ZonedDateTime.of(2026,12,13,18,0,0,0,z).toInstant().toEpochMilli();
        long night=java.time.ZonedDateTime.of(2026,12,13,23,0,0,0,z).toInstant().toEpochMilli();
        assertEquals(HomeScene.HUTAN,HomeScene.forMode(Wallpapers.AUTO_MY,none,morning));
        assertEquals(HomeScene.SAWAH,HomeScene.forMode(Wallpapers.AUTO_MY,none,evening));
        assertEquals(HomeScene.MASJID,HomeScene.forMode(Wallpapers.AUTO_MY,none,night));
        assertEquals(HomeScene.BUKIT,HomeScene.forMode(Wallpapers.AUTO,none,morning));
        assertEquals(HomeScene.PANTAI,HomeScene.forMode("pantai",none,night));
        assertEquals(HomeScene.BILIK_SIANG,HomeScene.forMode("bilik",none,morning));
        assertEquals(HomeScene.BILIK_SENJA,HomeScene.forMode("bilik",none,evening));
        assertEquals(HomeScene.BILIK,HomeScene.forMode("bilik",none,night));
        assertEquals(HomeScene.GUNUNG,HomeScene.forMode(Wallpapers.CUSTOM,none,night));
        assertTrue(HomeScene.builtIn("bandar"));assertFalse(HomeScene.builtIn("auto-my"));
        for(String m:new String[]{"auto","auto-my","custom","none","bukit","pantai","masjid","hutan","sawah","bandar"})assertTrue(m,HomeScene.validMode(m));
        assertFalse(HomeScene.validMode("gelombang"));assertFalse(HomeScene.validMode(""));
    }
    @Test public void openedAgo(){
        long now=100*24*H;
        assertEquals("",RecentApps.ago(0,now));
        assertEquals("Dibuka sebentar tadi",RecentApps.ago(now-20_000,now));
        assertEquals("Dibuka 5 minit lalu",RecentApps.ago(now-5*M,now));
        assertEquals("Dibuka 3 jam lalu",RecentApps.ago(now-3*H-10*M,now));
        assertEquals("Dibuka semalam",RecentApps.ago(now-30*H,now));
        assertEquals("Dibuka 4 hari lalu",RecentApps.ago(now-4*24*H,now));
    }
    @Test public void accentPerWallpaper(){
        assertEquals(Accent.LIME,Accent.forScene("bukit",null));
        assertEquals(Accent.ICE,Accent.forScene("gunung",null));
        assertEquals(Accent.SAND,Accent.forScene("gurun",null));
        assertEquals(Accent.LIME,Accent.forScene("none",null));
        assertEquals(Accent.MINT,Accent.forScene("hutan",null));
        assertEquals(Accent.PEACH,Accent.forScene("sawah",null));
        assertEquals(Accent.ROSE,Accent.forScene("masjid",null));
        assertEquals(Accent.ICE,Accent.forScene("pantai",null));
        assertEquals(Accent.AMBER,Accent.forScene("bandar",null));
        assertEquals(Accent.LIME,Accent.forScene("custom",new int[]{0xFF808080,0xFF7F7F7F}));
        int[] blue=new int[400];java.util.Arrays.fill(blue,0xFF1E5AC8);
        int c=Accent.forScene("custom",blue);int r=(c>>16)&255,g=(c>>8)&255,b=c&255;
        assertTrue("blue picture gives a blue accent",b>r&&b>g&&b>200);
        int[] red=new int[400];java.util.Arrays.fill(red,0xFFC8321E);
        int rc=Accent.fromPixels(red);assertTrue(((rc>>16)&255)>(rc&255));
    }
}
