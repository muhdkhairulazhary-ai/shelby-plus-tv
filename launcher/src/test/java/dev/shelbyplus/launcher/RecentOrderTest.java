package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class RecentOrderTest {
    @Test public void newestFirstOnlyLaunchableAndNotHidden(){
        Map<String,Long> usage=Map.of("com.youtube",500L,"com.netflix",300L,"com.android.systemui",900L,"dev.shelbyplus.launcher",999L,"com.astro",100L);
        Map<String,Long> own=Map.of("com.netflix",700L,"com.iptv",50L);
        Set<String> allowed=Set.of("com.youtube","com.netflix","com.astro","com.iptv","dev.shelbyplus.launcher");
        List<RecentOrder.Entry> r=RecentOrder.order(usage,own,allowed,Map.of("com.astro",200L),"dev.shelbyplus.launcher",8);
        assertEquals(List.of(new RecentOrder.Entry("com.netflix",700L),new RecentOrder.Entry("com.youtube",500L),new RecentOrder.Entry("com.iptv",50L)),r);
        // A hidden app comes back once it is used again after hiding.
        assertEquals("com.astro",RecentOrder.order(Map.of("com.astro",250L),Map.of(),allowed,Map.of("com.astro",200L),"x",8).get(0).pkg());
        assertEquals(2,RecentOrder.order(usage,own,allowed,Map.of(),"dev.shelbyplus.launcher",2).size());
    }
    @Test public void ago(){
        long now=10L*86_400_000L;
        assertEquals("Baru sahaja",RecentOrder.ago(now-20_000,now));
        assertEquals("5 minit lalu",RecentOrder.ago(now-5*60_000,now));
        assertEquals("2 jam lalu",RecentOrder.ago(now-2*3_600_000,now));
        assertEquals("Semalam",RecentOrder.ago(now-30*3_600_000L,now));
        assertEquals("3 hari lalu",RecentOrder.ago(now-3*86_400_000L,now));
    }
}
