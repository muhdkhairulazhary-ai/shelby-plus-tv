package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class QrCodeTest {
    @Test public void encodesUrl(){
        QrCode q=QrCode.of("http://192.168.0.16:8642",QrCode.Ecc.MEDIUM);
        assertNotNull(q);
        assertEquals(25,q.size); // version 2
        // Three finder patterns: dark ring, light gap, dark 3x3 core.
        for(int[] c:new int[][]{{0,0},{q.size-7,0},{0,q.size-7}}){
            int x=c[0],y=c[1];
            assertTrue(q.module(x,y));            // outer corner dark
            assertFalse(q.module(x+1,y+1));       // inner gap light
            assertTrue(q.module(x+3,y+3));        // centre dark
        }
    }
    @Test public void growsWithLength(){
        QrCode a=QrCode.of("hi",QrCode.Ecc.MEDIUM);
        QrCode b=QrCode.of("http://192.168.1.254:8642/#apps/football/match",QrCode.Ecc.MEDIUM);
        assertNotNull(a);assertNotNull(b);
        assertTrue(b.size>=a.size);
    }
    @Test public void returnsNullWhenTooLong(){
        StringBuilder sb=new StringBuilder();
        for(int i=0;i<4000;i++)sb.append('x'); // beyond version-40 byte capacity
        assertNull(QrCode.of(sb.toString(),QrCode.Ecc.HIGH));
    }
}
