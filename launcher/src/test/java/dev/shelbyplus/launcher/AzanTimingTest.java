package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class AzanTimingTest {
    /** Loud lines of {@code seconds} each, separated by 2.5 s breaths, then a quiet tail. */
    private static float[] recording(int lines,int seconds){
        int frames=(lines*(seconds*10+25))+50;float[] db=new float[frames];int i=0;
        for(int l=0;l<lines;l++){for(int k=0;k<seconds*10;k++)db[i++]=72+(k%7);for(int k=0;k<25;k++)db[i++]=24;}
        while(i<frames)db[i++]=20;
        return db;
    }
    @Test public void fajrRecordingSplitsIntoFourteenLines(){
        long[] s=AzanTiming.segment(recording(14,11),100,true);
        assertNotNull(s);assertEquals(28,s.length);
        assertEquals(0,s[0],200);assertEquals(13500,s[2],200); // second line starts after 11 s + 2.5 s breath
        assertEquals(0,AzanTiming.phraseAt(s,true,1000,0));
        assertEquals(1,AzanTiming.phraseAt(s,true,s[4]+100,0));   // 3rd line -> 2nd phrase (Asyhadu)
        assertEquals(5,AzanTiming.phraseAt(s,true,s[20]+100,0));  // 11th line -> As-salatu khairum minan-naum
        assertEquals(7,AzanTiming.phraseAt(s,true,s[26]+5000,0)); // last line -> La ilaha illallah
        assertEquals("الصَّلَاةُ خَيْرٌ مِنَ النَّوْمِ",AzanTiming.PHRASES[AzanTiming.phrases(true)[5]][0]);
    }
    @Test public void normalRecordingIgnoresOutro(){
        float[] db=recording(13,12); // one extra part after the 12 lines (e.g. closing music)
        long[] s=AzanTiming.segment(db,100,false);
        assertNotNull(s);assertEquals(24,s.length);
        assertEquals(6,AzanTiming.phraseAt(s,false,s[22]+100,0));
        assertEquals(7,AzanTiming.phrases(false).length);
    }
    @Test public void unclearRecordingsFallBackToProportions(){
        float[] flat=new float[2000];java.util.Arrays.fill(flat,70);
        assertNull(AzanTiming.segment(flat,100,false));
        assertEquals(0,AzanTiming.phraseAt(null,false,0,200_000));
        assertEquals(6,AzanTiming.phraseAt(null,false,199_000,200_000));
        assertEquals(3,AzanTiming.phraseAt(null,false,100_000,200_000));
        assertEquals(0,AzanTiming.phraseAt(null,true,5_000,0));
    }
    @Test public void cacheFormat(){
        long[] s={1200,10900,15300};assertArrayEquals(s,AzanTiming.decode(AzanTiming.encode(s)));
        assertNull(AzanTiming.decode(""));assertNull(AzanTiming.decode("1,x"));assertEquals("",AzanTiming.encode(null));
    }
}
