package dev.shelbyplus.launcher;

import java.time.Instant;
import java.util.List;

/** Which built-in wallpaper fits the moment: morning hills, evening dunes, night mountains. */
final class HomeScene {
    static final String BUKIT="bukit",GURUN="gurun",GUNUNG="gunung";
    private HomeScene(){}
    /** Subuh until Asar: Bukit. Asar until Isyak: Gurun. Isyak until Subuh: Gunung. */
    static String at(List<PrayerTimes.Day> days,long now){
        PrayerTimes.Day today=PrayerTimes.today(days,now);
        if(today!=null){
            List<PrayerTimes.Event> e=PrayerTimes.events(today);
            if(now<e.get(0).epochMillis())return GUNUNG;
            if(now<e.get(2).epochMillis())return BUKIT;
            if(now<e.get(4).epochMillis())return GURUN;
            return GUNUNG;
        }
        int hour=Instant.ofEpochMilli(now).atZone(PrayerTimes.ZONE).getHour();
        return hour>=6&&hour<16?BUKIT:hour>=16&&hour<20?GURUN:GUNUNG;
    }
}
