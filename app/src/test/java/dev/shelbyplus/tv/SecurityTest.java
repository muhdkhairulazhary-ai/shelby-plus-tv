package dev.shelbyplus.tv;
import org.junit.Test;
import static org.junit.Assert.*;

public class SecurityTest {
 @Test public void pinDependsOnSalt(){String salt=Security.salt();assertEquals(Security.pin("123456",salt),Security.pin("123456",salt));assertNotEquals(Security.pin("123456",salt),Security.pin("123456",Security.salt()));}
 @Test public void wrongPinRejected(){String s=Security.salt();assertFalse(Security.same(Security.pin("123456",s),Security.pin("123457",s)));}
 @Test public void tokensAreLongAndUnique(){String a=Security.token(),b=Security.token();assertEquals(43,a.length());assertNotEquals(a,b);assertTrue(a.matches("[A-Za-z0-9_-]+"));}
 @Test public void storedHashIsNotRawToken(){String t=Security.token();assertNotEquals(t,Security.hash(t));assertEquals(Security.hash(t),Security.hash(t));}
 @Test public void pairCodeIsSingleUse(){Pairing p=new Pairing();String c=p.issue(1000);assertTrue(p.accept(c,1001));assertFalse(p.accept(c,1002));}
 @Test public void expiredCodeRejected(){Pairing p=new Pairing();String c=p.issue(1000);assertFalse(p.accept(c,301000));}
 @Test public void attemptsAreCapped(){Pairing p=new Pairing();String c=p.issue(1000);for(int i=0;i<5;i++)assertFalse(p.accept("wrong",1001));assertFalse(p.accept(c,1002));assertTrue(p.accept(c,61000));}
 @Test public void rotateAndRevokeInvalidateOldCode(){Pairing p=new Pairing();String c=p.issue(1000);p.revoke();assertFalse(p.accept(c,1001));}
}
