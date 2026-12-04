package dev.shelbyplus.launcher;

import java.time.*;
import java.time.format.*;
import java.util.*;

/** JAKIM date/time conversion and future selection, independent of Android and I/O. */
public final class PrayerTimes {
    public static final ZoneId ZONE=ZoneId.of("Asia/Kuala_Lumpur");
    public static final String[] KEYS={"fajr","dhuhr","asr","maghrib","isha"};
    public static final String[] LABELS={"Subuh","Zohor","Asar","Maghrib","Isyak"};
    private static final DateTimeFormatter DATE=new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMM-uuuu").toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DISPLAY=DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH);
    /** One JAKIM day. Imsak is optional (older caches lack it) and never used for azan. */
    public record Day(LocalDate date,String hijri,Map<String,LocalTime> times,LocalTime imsak) {
        public Day { times=Collections.unmodifiableMap(new LinkedHashMap<>(times)); }
        public Day(LocalDate date,String hijri,Map<String,LocalTime> times){this(date,hijri,times,null);}
        public boolean ramadan(){Hijri.Date h=Hijri.parse(hijri);return h!=null&&h.month()==9;}
        public long imsakMillis(){return imsak==null?0:ZonedDateTime.of(date,imsak,ZONE).toInstant().toEpochMilli();}
    }
    public record Event(String key,String label,long epochMillis,String display) {}
    public static LocalDate parseDate(String raw) {
        if(raw.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return LocalDate.parse(raw);
        String value=raw.replaceAll("(?i)-Dis-","-Dec-").replaceAll("(?i)-Okt-","-Oct-").replaceAll("(?i)-Mac-","-Mar-").replaceAll("(?i)-Mei-","-May-").replaceAll("(?i)-Ogos-","-Aug-");
        return LocalDate.parse(value,DATE);
    }
    public static LocalTime parseTime(String raw) {return LocalTime.parse(raw,DateTimeFormatter.ISO_LOCAL_TIME.withResolverStyle(ResolverStyle.STRICT));}
    public static LocalDate localDate(long epochMillis){return Instant.ofEpochMilli(epochMillis).atZone(ZONE).toLocalDate();}
    public static List<Event> events(Day day) {
        List<Event> out=new ArrayList<>();
        for(int i=0;i<KEYS.length;i++){
            LocalTime time=day.times().get(KEYS[i]);if(time==null)throw new IllegalArgumentException("Jadual tidak lengkap: "+KEYS[i]);
            String label=i==1&&day.date().getDayOfWeek()==DayOfWeek.FRIDAY?"Jumaat":LABELS[i]; // Zohor on Friday
            out.add(new Event(KEYS[i],label,ZonedDateTime.of(day.date(),time,ZONE).toInstant().toEpochMilli(),time.format(DISPLAY)));
        }
        return Collections.unmodifiableList(out);
    }
    public static Day today(List<Day> days,long now){LocalDate date=localDate(now);for(Day day:days)if(day.date().equals(date))return day;return null;}
    /** Strictly later; a missed prayer is never relabelled as tomorrow's prayer. */
    public static Event next(List<Day> days,long now){
        Event next=null;for(Day day:days)for(Event event:events(day))if(event.epochMillis()>now&&(next==null||event.epochMillis()<next.epochMillis()))next=event;return next;
    }
}
