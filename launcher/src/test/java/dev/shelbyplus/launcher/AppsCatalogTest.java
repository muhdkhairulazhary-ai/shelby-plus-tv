package dev.shelbyplus.launcher;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public final class AppsCatalogTest {
    private AppsCatalog.App app(String pkg){return new AppsCatalog.App(pkg,pkg,null,null);}
    private List<String> names(List<AppsCatalog.App> apps){List<String> names=new ArrayList<>();for(AppsCatalog.App app:apps)names.add(app.pkg());return names;}

    @Test public void preferredAppsOnlyAppearWhenInstalled(){
        List<AppsCatalog.App> installed=Arrays.asList(app("local.player"),app("com.netflix.ninja"),app("com.google.android.youtube.tv"));
        assertEquals(Arrays.asList("com.google.android.youtube.tv","com.netflix.ninja","local.player"),names(AppsCatalog.dock(installed,new ArrayList<>(),false)));
    }
    @Test public void explicitOrderWinsOverPreferredOrder(){
        List<AppsCatalog.App> installed=Arrays.asList(app("com.netflix.ninja"),app("com.google.android.youtube.tv"),app("local.player"));
        assertEquals(Arrays.asList("local.player","com.netflix.ninja","com.google.android.youtube.tv"),names(AppsCatalog.dock(installed,Arrays.asList("local.player","com.netflix.ninja"),true)));
    }
    @Test public void removedAndDuplicatePinsDoNotCreateTiles(){
        List<AppsCatalog.App> installed=Arrays.asList(app("local.player"));
        assertEquals(Arrays.asList("local.player"),names(AppsCatalog.dock(installed,Arrays.asList("removed.app","local.player","local.player"),true)));
    }
    @Test public void everyInstalledAppRemainsReachableBeyondFive(){
        List<AppsCatalog.App> installed=new ArrayList<>();List<String> pins=new ArrayList<>();
        for(int n=0;n<8;n++){installed.add(app("installed."+n));pins.add("installed."+n);}
        assertEquals(8,AppsCatalog.dock(installed,pins,true).size());
        assertEquals(8,AppsCatalog.dock(installed,new ArrayList<>(),false).size());
    }
    @Test public void emptyPinListDoesNotHideInstalledApps(){
        assertEquals(1,AppsCatalog.dock(Arrays.asList(app("com.google.android.youtube.tv")),new ArrayList<>(),true).size());
    }
    @Test public void fallbackFillsFromInstalledAppsAndEmptyDeviceIsHonest(){
        List<AppsCatalog.App> installed=Arrays.asList(app("installed.one"),app("installed.two"));
        assertEquals(Arrays.asList("installed.one","installed.two"),names(AppsCatalog.dock(installed,new ArrayList<>(),false)));
        assertTrue(AppsCatalog.dock(new ArrayList<>(),Arrays.asList("missing"),false).isEmpty());
    }
}
