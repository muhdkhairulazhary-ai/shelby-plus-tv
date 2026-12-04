package dev.shelbyplus.launcher;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** "Baru dibuka": which apps to show and how long ago they were used. Pure, so it is unit-tested. */
final class RecentOrder {
    private RecentOrder(){}
    record Entry(String pkg,long at) {}
    /**
     * @param usage    last foreground time per package from Android's usage stats (may be empty)
     * @param own      last time Shelby+ itself opened each package
     * @param allowed  launchable TV apps (others are ignored)
     * @param hidden   package -> time it was hidden; shown again only after being used later
     */
    static List<Entry> order(Map<String,Long> usage,Map<String,Long> own,Set<String> allowed,Map<String,Long> hidden,String self,int limit){
        Map<String,Long> last=new HashMap<>(own);
        for(Map.Entry<String,Long> e:usage.entrySet())last.merge(e.getKey(),e.getValue(),Math::max);
        List<Entry> out=new ArrayList<>();
        for(Map.Entry<String,Long> e:last.entrySet()){
            String pkg=e.getKey();long at=e.getValue();
            if(pkg.equals(self)||!allowed.contains(pkg)||at<=0)continue;
            Long hid=hidden.get(pkg);if(hid!=null&&at<=hid)continue;
            out.add(new Entry(pkg,at));
        }
        out.sort((a,b)->Long.compare(b.at(),a.at()));
        return out.size()>limit?new ArrayList<>(out.subList(0,limit)):out;
    }
    static String ago(long at,long now){
        long m=Math.max(0,(now-at)/60_000);
        if(m<1)return "Baru sahaja";if(m<60)return m+" minit lalu";
        long h=m/60;if(h<24)return h+" jam lalu";
        long d=h/24;return d==1?"Semalam":d+" hari lalu";
    }
}
