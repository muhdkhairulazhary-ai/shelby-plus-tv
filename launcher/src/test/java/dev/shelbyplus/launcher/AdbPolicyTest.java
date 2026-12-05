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
    @Test public void adBlockAndKeyboard(){
        assertArrayEquals(new String[]{"global","private_dns_mode","opportunistic"},AdbPolicy.adBlock(0)[0]);
        String[][] on=AdbPolicy.adBlock(1);
        assertEquals("settings put global private_dns_specifier dns.adguard-dns.com",AdbPolicy.setting(on[0][0],on[0][1],on[0][2]));
        assertEquals("settings put global private_dns_mode hostname",AdbPolicy.setting(on[1][0],on[1][1],on[1][2]));
        assertEquals(1,AdbPolicy.adBlockChoice("hostname","dns.adguard-dns.com"));assertEquals(2,AdbPolicy.adBlockChoice("hostname","family.adguard-dns.com"));
        assertEquals(0,AdbPolicy.adBlockChoice("opportunistic",null));assertEquals(-1,AdbPolicy.adBlockChoice("hostname","one.one.one.one"));
        assertEquals("input text 'cari%sresepi'",AdbPolicy.inputText("cari resepi"));
        assertEquals("input text 'it'\\''s;reboot'",AdbPolicy.inputText("it's;reboot"));
        for(String bad:new String[]{"","emoji \uD83D\uDE00","line\nbreak"})try{AdbPolicy.inputText(bad);fail(bad);}catch(IllegalArgumentException expected){}
        assertEquals("input keyevent 66",AdbPolicy.inputKey("enter"));assertEquals("input keyevent 19",AdbPolicy.inputKey("up"));
        try{AdbPolicy.inputKey("power");fail();}catch(IllegalArgumentException expected){}
        try{AdbPolicy.inputKey("sleep");fail();}catch(IllegalArgumentException expected){} // the phone cannot switch the TV off
        assertEquals("input keyevent 223",AdbPolicy.SLEEP);
    }
}
