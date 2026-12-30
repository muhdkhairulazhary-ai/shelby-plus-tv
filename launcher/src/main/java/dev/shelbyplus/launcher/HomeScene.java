package dev.shelbyplus.launcher;

import java.time.Instant;
import java.util.List;

/** Which built-in wallpaper fits the moment: morning hills, evening dunes, night mountains (or the Malaysia pack). */
final class HomeScene {
    static final String BUKIT="bukit",GURUN="gurun",GUNUNG="gunung";
    static final String HUTAN="hutan",SAWAH="sawah",MASJID="masjid",PANTAI="pantai",BANDAR="bandar",BILIK="bilik";
    /** Every built-in picture, in the order the chooser lists them. */
    static final String[] ALL={BUKIT,GURUN,GUNUNG,HUTAN,SAWAH,MASJID,PANTAI,BANDAR,BILIK};
    /** Bilik Shelby+ by day and at dusk; the plain BILIK picture is the night one. */
    static final String BILIK_SIANG="bilik-siang",BILIK_SENJA="bilik-senja";
    static boolean variant(String key){return BILIK_SIANG.equals(key)||BILIK_SENJA.equals(key);}
    static boolean builtIn(String key){for(String s:ALL)if(s.equals(key))return true;return false;}
    /** Every wallpaper mode the settings may hold. */
    static boolean validMode(String mode){return builtIn(mode)||Wallpapers.AUTO.equals(mode)||Wallpapers.AUTO_MY.equals(mode)||Wallpapers.CUSTOM.equals(mode)||Wallpapers.NONE.equals(mode);}
    /** Malaysia pack: rainforest from Subuh, paddy fields from Asar, the mosque at night. */
    static String malaysia(List<PrayerTimes.Day> days,long now){
        String classic=at(days,now);
        return classic.equals(BUKIT)?HUTAN:classic.equals(GURUN)?SAWAH:MASJID;
    }
    /** The built-in picture for a wallpaper mode (custom and none fall back to the classic scene of the moment). */
    static String forMode(String mode,List<PrayerTimes.Day> days,long now){
        if(Wallpapers.AUTO_MY.equals(mode))return malaysia(days,now);
        if(BILIK.equals(mode))return bilik(days,now);
        if(builtIn(mode))return mode;
        return at(days,now);
    }
    private HomeScene(){}
    /** Bilik Shelby+ follows the day: daylight from Subuh, dusk from Asar, night from Maghrib. */
    static String bilik(List<PrayerTimes.Day> days,long now){
        PrayerTimes.Day today=PrayerTimes.today(days,now);
        if(today!=null){
            List<PrayerTimes.Event> e=PrayerTimes.events(today);
            if(now<e.get(0).epochMillis())return BILIK;
            if(now<e.get(2).epochMillis())return BILIK_SIANG;
            if(now<e.get(3).epochMillis())return BILIK_SENJA;
            return BILIK;
        }
        int hour=Instant.ofEpochMilli(now).atZone(PrayerTimes.ZONE).getHour();
        return hour>=6&&hour<16?BILIK_SIANG:hour>=16&&hour<19?BILIK_SENJA:BILIK;
    }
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
