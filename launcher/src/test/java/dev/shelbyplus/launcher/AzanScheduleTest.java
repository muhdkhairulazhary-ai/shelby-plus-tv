package dev.shelbyplus.launcher;
import org.junit.Test;
import java.time.*;
import java.util.*;
import static org.junit.Assert.*;
public class AzanScheduleTest {
 private static final List<String> ALL=Arrays.asList(PrayerTimes.KEYS);
 private PrayerTimes.Day day(String date){Map<String,LocalTime> times=new LinkedHashMap<>();String[] values={"05:52:00","13:05:00","16:27:00","19:02:00","20:16:00"};for(int n=0;n<5;n++)times.put(PrayerTimes.KEYS[n],PrayerTimes.parseTime(values[n]));return new PrayerTimes.Day(PrayerTimes.parseDate(date),"1448-06-20",times);}
 private long myt(String local){return LocalDateTime.parse(local).atZone(PrayerTimes.ZONE).toInstant().toEpochMilli();}
 @Test public void fridayZohorIsJumaat(){assertEquals("Jumaat",AzanSchedule.next(List.of(day("04-Dec-2026")),myt("2026-12-04T07:48:00"),ALL).label());}
 @Test public void nextEnabledPrayerOnWeekday(){assertEquals("Zohor",AzanSchedule.next(List.of(day("03-Dec-2026")),myt("2026-12-03T07:48:00"),ALL).label());}
 @Test public void skipsDisabledPrayers(){assertEquals("Maghrib",AzanSchedule.next(List.of(day("04-Dec-2026")),myt("2026-12-04T07:48:00"),List.of("fajr","maghrib")).label());}
 @Test public void exactTimeIsNotRepeated(){assertEquals("Asar",AzanSchedule.next(List.of(day("04-Dec-2026")),myt("2026-12-04T13:05:00"),ALL).label());}
 @Test public void crossesIntoTomorrow(){PrayerTimes.Event e=AzanSchedule.next(List.of(day("04-Dec-2026"),day("05-Dec-2026")),myt("2026-12-04T21:00:00"),ALL);assertEquals("Subuh",e.label());assertEquals(myt("2026-12-05T05:52:00"),e.epochMillis());}
 @Test public void nothingInventedAfterLastCachedDay(){assertNull(AzanSchedule.next(List.of(day("04-Dec-2026")),myt("2026-12-04T21:00:00"),ALL));}
 @Test public void noPrayersEnabled(){assertNull(AzanSchedule.next(List.of(day("04-Dec-2026")),myt("2026-12-04T07:00:00"),List.of()));}
 @Test public void refreshAfterMidnightWhenMonthEnds(){assertEquals(myt("2026-12-05T00:02:00"),AzanSchedule.refreshAt(List.of(day("04-Dec-2026")),myt("2026-12-04T21:00:00")));}
 @Test public void retrySoonWithoutToday(){long now=myt("2026-12-04T21:00:00");assertEquals(now+AzanSchedule.RETRY_MS,AzanSchedule.refreshAt(List.of(day("01-Dec-2026")),now));}
 @Test public void lateAlarmIsSkipped(){long at=myt("2026-12-04T13:05:00");assertTrue(AzanSchedule.onTime(at,at+30_000));assertTrue(AzanSchedule.onTime(at,at+AzanSchedule.LATE_TOLERANCE_MS));assertFalse(AzanSchedule.onTime(at,at+AzanSchedule.LATE_TOLERANCE_MS+1));assertFalse(AzanSchedule.onTime(at,at-5*60_000));assertFalse(AzanSchedule.onTime(0,at));}
}
