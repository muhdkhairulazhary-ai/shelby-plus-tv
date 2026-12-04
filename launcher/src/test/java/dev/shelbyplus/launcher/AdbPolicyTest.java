package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class AdbPolicyTest {
    private static final String OWN="dev.shelbyplus.launcher";
    @Test public void coreSystemIsProtected(){
        for(String p:new String[]{"android","com.android.systemui","com.android.tv.settings","com.android.shell","com.google.android.gms",
                "com.android.providers.media","com.google.android.inputmethod.latin","com.droidlogic.bluetooth.remote","com.vendor.wifi.service",
                "com.android.bluetooth",OWN,"com.vendor.keyboard"})
            assertTrue(p,AdbPolicy.isProtected(p,OWN,""));
        assertTrue(AdbPolicy.isProtected("com.example.myime2",OWN,"com.example.myime2"));
        assertTrue("invalid names are protected",AdbPolicy.isProtected("com.x; reboot",OWN,""));
        assertTrue(AdbPolicy.isProtected(null,OWN,""));
    }
    @Test public void extrasMayBeDisabled(){
        for(String p:new String[]{"com.google.android.videos","com.google.android.apps.tv.launcherx","com.google.android.tungsten.setupwraith","com.netflix.ninja"})
            assertFalse(p,AdbPolicy.isProtected(p,OWN,""));
        for(String p:AdbPolicy.SUGGESTED.keySet())assertFalse("suggested but protected: "+p,AdbPolicy.isProtected(p,OWN,""));
    }
    @Test public void commandsAreFixedAndValidated(){
        assertEquals("pm disable-user --user 0 com.google.android.videos",AdbPolicy.disable("com.google.android.videos"));
        assertEquals("pm enable com.google.android.videos",AdbPolicy.enable("com.google.android.videos"));
        assertEquals("am force-stop com.netflix.ninja",AdbPolicy.forceStop("com.netflix.ninja"));
        assertEquals("cmd package set-home-activity dev.shelbyplus.launcher/.MainActivity",AdbPolicy.setHome("dev.shelbyplus.launcher/.MainActivity"));
        assertEquals("exec:cmd package install -r -S 1234",AdbPolicy.install(1234));
        for(String bad:new String[]{"com.x;reboot","com.x && rm -rf /","com.x\nreboot","$(id)","noDots",""}){
            try{AdbPolicy.disable(bad);fail(bad);}catch(IllegalArgumentException expected){}
        }
        try{AdbPolicy.setHome("x/.A;reboot");fail();}catch(IllegalArgumentException expected){}
        try{AdbPolicy.install(0);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void parsesPackageLists(){
        List<String> p=AdbPolicy.parsePackages("package:com.b.app\r\npackage:com.a.app\nWARNING: junk\npackage:bad name\npackage:com.a.app\n");
        assertEquals(List.of("com.a.app","com.b.app"),p);
        assertTrue(AdbPolicy.parsePackages(null).isEmpty());
    }
    @Test public void outcomes(){
        assertEquals("",AdbPolicy.outcome("Package com.x new state: disabled-user"));
        assertEquals("",AdbPolicy.outcome("Success\n"));
        assertEquals("",AdbPolicy.outcome(""));
        assertEquals("Gagal: INSTALL_FAILED_UPDATE_INCOMPATIBLE",AdbPolicy.outcome("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: x]".replace(": x","")));
        assertEquals("TV tidak membenarkan tindakan ini",AdbPolicy.outcome("java.lang.SecurityException: Shell cannot change component state"));
    }
}
