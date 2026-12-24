package dev.shelbyplus.launcher;
import org.junit.Test;
import java.time.*;
import java.util.*;
import static org.junit.Assert.*;
public class HijriSceneWeatherTest {
 private PrayerTimes.Day day(String date,String hijri){Map<String,LocalTime> t=new LinkedHashMap<>();String[] v={"05:41:00","12:58:00","16:21:00","18:57:00","20:12:00"};for(int i=0;i<5;i++)t.put(PrayerTimes.KEYS[i],PrayerTimes.parseTime(v[i]));return new PrayerTimes.Day(PrayerTimes.parseDate(date),hijri,t,LocalTime.of(5,31));}
 private long myt(String s){return LocalDateTime.parse(s).atZone(PrayerTimes.ZONE).toInstant().toEpochMilli();}
 @Test public void hijriParse(){assertEquals(new Hijri.Date(1448,6,24),Hijri.parse("1448-06-24"));assertNull(Hijri.parse("1448-13-01"));assertNull(Hijri.parse(""));assertNull(Hijri.parse(null));assertNull(Hijri.parse("x-y-z"));}
 @Test public void daysUntilRamadanEstimate(){
  int d=Hijri.daysUntilRamadan(Hijri.parse("1448-06-24"));assertTrue("~65 days, was "+d,d>=63&&d<=67);
  assertEquals(0,Hijri.daysUntilRamadan(Hijri.parse("1448-09-12")));
  int after=Hijri.daysUntilRamadan(Hijri.parse("1448-10-01"));assertTrue(after>320&&after<360);
  assertEquals(1449,Hijri.nextRamadanYear(Hijri.parse("1448-10-01")));assertEquals(1448,Hijri.nextRamadanYear(Hijri.parse("1448-06-24")));
  float p=Hijri.progressToRamadan(Hijri.parse("1448-06-24"));assertTrue(p>0.6f&&p<0.9f);
 }
 @Test public void ramadanDayFlag(){assertTrue(day("10-Feb-2027","1448-09-03").ramadan());assertFalse(day("04-Dec-2026","1448-06-24").ramadan());}
 @Test public void sceneFollowsPrayers(){
  List<PrayerTimes.Day> days=List.of(day("04-Dec-2026","1448-06-24"));
  assertEquals(HomeScene.GUNUNG,HomeScene.at(days,myt("2026-12-04T04:00:00")));
  assertEquals(HomeScene.BUKIT,HomeScene.at(days,myt("2026-12-04T08:05:00")));
  assertEquals(HomeScene.GURUN,HomeScene.at(days,myt("2026-12-04T17:42:00")));
  assertEquals(HomeScene.GUNUNG,HomeScene.at(days,myt("2026-12-04T22:20:00")));
  assertEquals(HomeScene.BUKIT,HomeScene.at(List.of(),myt("2026-12-04T09:00:00")));
  assertEquals(HomeScene.GUNUNG,HomeScene.at(List.of(),myt("2026-12-04T23:00:00")));
 }
 @Test public void everyZoneHasAWeatherPlace(){
  for(MalaysiaZones.State s:MalaysiaZones.STATES)for(MalaysiaZones.Zone z:s.zones()){WeatherInfo.Place p=WeatherInfo.place(z.code());assertNotNull(z.code(),p);assertTrue(p.lat()>0.8&&p.lat()<7.5&&p.lon()>99&&p.lon()<119.5);}
  assertNull(WeatherInfo.place("XXX01"));assertTrue(WeatherInfo.towns("JHR02").contains("Kota Tinggi"));assertTrue(WeatherInfo.towns("XXX01").isEmpty());assertEquals("Hujan",WeatherInfo.describe(63));assertEquals("rain",WeatherInfo.icon(81));assertEquals("Cerah",WeatherInfo.describe(0));
 }
 @Test public void remindersBeforeEnabledPrayersAndImsakInRamadan(){
  List<PrayerTimes.Day> days=List.of(day("04-Dec-2026","1448-06-24"),day("05-Dec-2026","1448-06-25"));
  AzanSchedule.Reminder r=AzanSchedule.nextReminder(days,myt("2026-12-04T13:00:00"),10,List.of(PrayerTimes.KEYS));
  assertEquals("Asar",r.label());assertEquals(myt("2026-12-04T16:11:00"),r.at());
  r=AzanSchedule.nextReminder(days,myt("2026-12-04T16:12:00"),10,List.of(PrayerTimes.KEYS));assertEquals("Maghrib",r.label());
  assertNull(AzanSchedule.nextReminder(days,myt("2026-12-04T13:00:00"),0,List.of(PrayerTimes.KEYS)));
  List<PrayerTimes.Day> ramadan=List.of(day("10-Feb-2027","1448-09-03"),day("11-Feb-2027","1448-09-04"));
  r=AzanSchedule.nextReminder(ramadan,myt("2027-02-10T21:00:00"),10,List.of(PrayerTimes.KEYS));
  assertEquals("Imsak",r.label());assertEquals(myt("2027-02-11T05:21:00"),r.at());
 }
}
