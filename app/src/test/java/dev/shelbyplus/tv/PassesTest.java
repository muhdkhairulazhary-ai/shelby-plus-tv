package dev.shelbyplus.tv;
import org.junit.Test;
import static org.junit.Assert.*;
public class PassesTest {
 @Test public void initialStateHasNoPass(){assertFalse(new Passes().has("child|app",10));}
 @Test public void passIsBoundToChildAndApp(){Passes p=new Passes();p.grant("a|app",10);assertTrue(p.has("a|app",11));assertFalse(p.has("b|app",11));assertFalse(p.has("a|other",11));}
 @Test public void expiresAfterLeavingForOneMinute(){Passes p=new Passes();p.grant("a",10);assertTrue(p.has("a",60009));assertFalse(p.has("a",60010));}
 @Test public void activeSessionKeepsItsPass(){Passes p=new Passes();p.grant("a",10);p.active("a",50000);assertTrue(p.has("a",100000));p.clear();assertFalse(p.has("a",100001));}
 @Test public void expiredPassCannotBeRevivedByCounterTick(){Passes p=new Passes();p.grant("a",10);p.active("a",60010);assertFalse(p.has("a",60011));}
}
