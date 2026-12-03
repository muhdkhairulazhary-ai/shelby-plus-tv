package dev.shelbyplus.launcher;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class MalaysiaZonesTest {
 @Test public void codesAreUniqueAndAcceptedByValidation(){
  Set<String> seen=new HashSet<>();
  for(MalaysiaZones.State state:MalaysiaZones.STATES)for(MalaysiaZones.Zone zone:state.zones()){
   assertTrue(zone.code(),zone.code().matches("(JHR|KDH|KTN|MLK|NGS|PHG|PRK|PLS|PNG|SBH|SWK|SGR|TRG|WLY)[0-9]{2}"));
   assertTrue("duplicate "+zone.code(),seen.add(zone.code()));assertFalse(zone.areas().isEmpty());
  }
  assertEquals(14,MalaysiaZones.STATES.length);assertTrue(seen.contains("WLY01"));assertTrue(seen.contains("SGR01"));
 }
}
