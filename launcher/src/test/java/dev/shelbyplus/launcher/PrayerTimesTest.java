package dev.shelbyplus.launcher;
import org.junit.Test;
import java.time.*;
import java.util.*;
import static org.junit.Assert.*;
public class PrayerTimesTest {
 private PrayerTimes.Day day(String date){Map<String,LocalTime> times=new LinkedHashMap<>();String[] values={"05:52:00","13:05:00","16:27:00","19:02:00","20:16:00"};for(int n=0;n<5;n++)times.put(PrayerTimes.KEYS[n],PrayerTimes.parseTime(values[n]));return new PrayerTimes.Day(PrayerTimes.parseDate(date),"1448-06-20",times);}
 @Test public void officialAndMalayDates(){assertEquals(LocalDate.of(2026,11,30),PrayerTimes.parseDate("30-Nov-2026"));assertEquals(LocalDate.of(2026,12,1),PrayerTimes.parseDate("01-Dis-2026"));}
 @Test public void invalidDatesRejected(){assertThrows(DateTimeException.class,()->PrayerTimes.parseDate("31-Nov-2026"));assertThrows(DateTimeException.class,()->PrayerTimes.parseTime("25:01:00"));}
 @Test public void malaysiaEpoch(){assertEquals(LocalDate.of(2026,12,1),PrayerTimes.localDate(Instant.parse("2026-11-30T16:00:00Z").toEpochMilli()));}
 @Test public void strictFutureAfterExactPrayer(){PrayerTimes.Day d=day("30-Nov-2026");long now=PrayerTimes.events(d).get(0).epochMillis();assertEquals("Zohor",PrayerTimes.next(Collections.singletonList(d),now).label());}
 @Test public void missingTomorrowNeverInvented(){assertNull(PrayerTimes.next(Collections.singletonList(day("30-Nov-2026")),Instant.parse("2026-11-30T15:00:00Z").toEpochMilli()));}
 @Test public void crossesMonthWhenRealTomorrowExists(){List<PrayerTimes.Day> days=Arrays.asList(day("30-Nov-2026"),day("01-Dis-2026"));assertEquals("Subuh",PrayerTimes.next(days,Instant.parse("2026-11-30T15:00:00Z").toEpochMilli()).label());}
 @Test public void staleCacheDoesNotBecomeToday(){assertNull(PrayerTimes.today(Collections.singletonList(day("30-Nov-2026")),Instant.parse("2026-12-01T02:00:00Z").toEpochMilli()));}
}
