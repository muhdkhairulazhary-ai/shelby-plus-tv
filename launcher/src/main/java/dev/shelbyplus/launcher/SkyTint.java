package dev.shelbyplus.launcher;

import java.util.List;

/**
 * Dynamic wallpaper: a sky colour laid over any wallpaper that drifts with the sun, from the zone's own prayer
 * times. Blue-violet at Subuh, a warm blush after sunrise, clear by mid-morning, gold toward Maghrib, rose at
 * dusk, deep navy at night. Changes a little every minute, never in jumps. Pure, tested.
 */
final class SkyTint {
    private SkyTint(){}
    static final int NIGHT=0x6B0A1230,DAWN=0x5E3C4FA0,SUNRISE=0x2EFF9A7A,CLEAR=0x00FFFFFF,AFTERNOON=0x14FFB060,GOLD=0x4DFF7A3C,DUSK=0x59A2455A,EVENING=0x66141A3A;
    private static final long MIN=60_000L;

    /** ARGB to lay over the wallpaper (strongest at the top) at {@code now}, given today's five prayer times. */
    static int at(long now,long fajr,long dhuhr,long asr,long maghrib,long isha){
        long[] t={fajr-60*MIN,fajr,fajr+80*MIN,fajr+150*MIN,dhuhr,asr,maghrib-30*MIN,maghrib+10*MIN,isha,isha+60*MIN};
        int[] c={NIGHT,DAWN,SUNRISE,CLEAR,CLEAR,AFTERNOON,GOLD,DUSK,EVENING,NIGHT};
        if(now<=t[0])return NIGHT;
        for(int i=1;i<t.length;i++)if(now<=t[i]){float f=(now-t[i-1])/(float)Math.max(1,t[i]-t[i-1]);return mix(c[i-1],c[i],f);}
        return NIGHT;
    }
    /** Tint for now from the cached timetable; a clock-only fallback (6:00 / 13:15 / 16:30 / 19:20 / 20:35) when it is missing. */
    static int at(List<PrayerTimes.Day> days,long now){
        PrayerTimes.Day day=PrayerTimes.today(days,now);
        if(day!=null)try{List<PrayerTimes.Event> e=PrayerTimes.events(day);
            return at(now,e.get(0).epochMillis(),e.get(1).epochMillis(),e.get(2).epochMillis(),e.get(3).epochMillis(),e.get(4).epochMillis());}catch(RuntimeException ignored){}
        long mid=java.time.Instant.ofEpochMilli(now).atZone(PrayerTimes.ZONE).toLocalDate().atStartOfDay(PrayerTimes.ZONE).toInstant().toEpochMilli();
        return at(now,mid+360*MIN,mid+795*MIN,mid+990*MIN,mid+1160*MIN,mid+1235*MIN);
    }
    /** Per-channel blend, alpha included. */
    static int mix(int a,int b,float f){
        f=Math.max(0,Math.min(1,f));int out=0;
        for(int s=0;s<32;s+=8){int x=(a>>>s)&255,y=(b>>>s)&255;out|=(Math.round(x+(y-x)*f)&255)<<s;}
        return out;
    }
}
