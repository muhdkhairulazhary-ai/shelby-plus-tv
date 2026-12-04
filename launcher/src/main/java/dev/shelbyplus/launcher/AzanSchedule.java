package dev.shelbyplus.launcher;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.List;

/** Pure azan timing rules: only real JAKIM times, never estimated ones. */
final class AzanSchedule {
    /** An alarm only counts as "this prayer" if it fires within this window. */
    static final long LATE_TOLERANCE_MS=3*60_000L;
    static final long RETRY_MS=30*60_000L;
    private AzanSchedule(){}

    /** Next enabled prayer strictly after {@code now}, or null when the cache has none. */
    static PrayerTimes.Event next(List<PrayerTimes.Day> days,long now,Collection<String> enabled){
        PrayerTimes.Event next=null;
        for(PrayerTimes.Day day:days)for(PrayerTimes.Event event:PrayerTimes.events(day))
            if(enabled.contains(event.key())&&event.epochMillis()>now&&(next==null||event.epochMillis()<next.epochMillis()))next=event;
        return next;
    }

    /**
     * When no prayer can be scheduled: shortly after the next Malaysian midnight if today's
     * timetable exists (the month ended), otherwise a retry soon.
     */
    static long refreshAt(List<PrayerTimes.Day> days,long now){
        if(PrayerTimes.today(days,now)!=null){
            LocalDate tomorrow=PrayerTimes.localDate(now).plusDays(1);
            return ZonedDateTime.of(tomorrow,LocalTime.of(0,2),PrayerTimes.ZONE).toInstant().toEpochMilli();
        }
        return now+RETRY_MS;
    }

    record Reminder(String label,long at,long eventAt) {}
    /**
     * The next "in N minutes" notice: before each enabled prayer, and before Imsak on Ramadan
     * days. Null when switched off (0 minutes) or nothing is cached.
     */
    static Reminder nextReminder(List<PrayerTimes.Day> days,long now,int minutes,Collection<String> enabled){
        if(minutes<=0)return null;long lead=minutes*60_000L;Reminder best=null;
        for(PrayerTimes.Day day:days){
            for(PrayerTimes.Event e:PrayerTimes.events(day))if(enabled.contains(e.key())){long at=e.epochMillis()-lead;if(at>now&&(best==null||at<best.at()))best=new Reminder(e.label(),at,e.epochMillis());}
            if(day.ramadan()&&day.imsakMillis()>0){long at=day.imsakMillis()-lead;if(at>now&&(best==null||at<best.at()))best=new Reminder("Imsak",at,day.imsakMillis());}
        }
        return best;
    }

    /** A delayed alarm (TV asleep, process frozen) must not play azan long after the time. */
    static boolean onTime(long scheduled,long now){return scheduled>0&&now>=scheduled-60_000L&&now-scheduled<=LATE_TOLERANCE_MS;}
}
