package dev.shelbyplus.tv;
import org.junit.Test;
import java.time.*;
import static org.junit.Assert.*;

public class PolicyTest {
 @Test public void quotaHasMillisecondPrecision(){assertEquals(1,Policy.remaining(1,0,59999));assertEquals(0,Policy.remaining(1,0,60000));}
 @Test public void bonusIncreasesBudget(){assertEquals(15*60000L,Policy.remaining(60,15,60*60000L));}
 @Test public void overuseCannotBecomeNegative(){assertEquals(0,Policy.remaining(1,0,Long.MAX_VALUE));}
 @Test public void bedtimeAcrossMidnight(){assertTrue(Policy.bedtime("21:00","07:00",LocalTime.of(23,0)));assertTrue(Policy.bedtime("21:00","07:00",LocalTime.of(6,59)));assertFalse(Policy.bedtime("21:00","07:00",LocalTime.of(7,0)));}
 @Test public void daytimeIntervalAndBoundary(){assertTrue(Policy.bedtime("12:00","14:00",LocalTime.NOON));assertFalse(Policy.bedtime("12:00","14:00",LocalTime.of(14,0)));assertFalse(Policy.bedtime("12:00","14:00",LocalTime.of(23,0)));}
 @Test public void equalBedtimeMeansNoInterval(){assertFalse(Policy.bedtime("00:00","00:00",LocalTime.NOON));}
 @Test public void invalidBedtimeRejected(){assertThrows(DateTimeException.class,()->Policy.bedtime("99:99","07:00",LocalTime.NOON));}
 @Test public void malaysiaDateRollsAtUtc16(){assertEquals("2026-12-01",Policy.day(Instant.parse("2026-11-30T16:00:00Z").toEpochMilli()));}
 @Test public void hardLockAndBedtimeWinOverBonus(){assertFalse(Policy.reason(true,false,900000).isEmpty());assertFalse(Policy.reason(false,true,900000).isEmpty());assertEquals("",Policy.reason(false,false,900000));}
 @Test public void zeroBudgetIsBlocked(){assertFalse(Policy.reason(false,false,0).isEmpty());}
}
