package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class TvParseTest {
    @Test public void scanResults(){
        String out="    BSSID              Frequency      RSSI           Age(sec)     SSID                                 Flags\n"+
            "  aa:bb:cc:dd:ee:01       5180        -48          1.234          Unifi_Rumah_5G                       [WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]\n"+
            "  aa:bb:cc:dd:ee:02       2437        -61          0.900          Unifi_Rumah_5G                       [WPA2-PSK-CCMP][ESS]\n"+
            "  aa:bb:cc:dd:ee:03       2412        -70          >1000.0        Kedai Kopi Ali                       [ESS]\n"+
            "  aa:bb:cc:dd:ee:04       5745        -80          3.0                                                 [WPA2-PSK-CCMP][ESS]\n"+
            "  aa:bb:cc:dd:ee:05       5745        -66          3.0            Rumah WPA3                           [RSN-SAE-CCMP][ESS]\n"+
            "  aa:bb:cc:dd:ee:06       5745        -90          3.0            Pejabat                              [WPA2-EAP-CCMP][ESS]\n";
        List<TvParse.Network> n=TvParse.scan(out);
        assertEquals(4,n.size());
        assertEquals("Unifi_Rumah_5G",n.get(0).ssid());assertEquals(-48,n.get(0).rssi());assertEquals("wpa2",n.get(0).security());assertEquals(4,n.get(0).bars());
        assertEquals("Rumah WPA3",n.get(1).ssid());assertEquals("wpa3",n.get(1).security());
        assertEquals("Kedai Kopi Ali",n.get(2).ssid());assertEquals("open",n.get(2).security());
        assertEquals("enterprise",n.get(3).security());assertFalse(n.get(3).supported());
        assertTrue(TvParse.scan(null).isEmpty());assertTrue(TvParse.scan("garbage").isEmpty());
    }
    @Test public void status(){
        TvParse.WifiStatus s=TvParse.status("Wifi is enabled\nWifi is connected to \"Unifi_Rumah_5G\"\nWifiInfo: SSID: \"Unifi_Rumah_5G\", BSSID: aa:bb:cc:dd:ee:01, RSSI: -52, Link speed: 433Mbps");
        assertTrue(s.enabled());assertEquals("Unifi_Rumah_5G",s.ssid());assertEquals(-52,s.rssi());
        TvParse.WifiStatus off=TvParse.status("Wifi is disabled");assertFalse(off.enabled());assertEquals("",off.ssid());
        assertEquals("",TvParse.status("Wifi is enabled\nWifiInfo: SSID: \"<unknown ssid>\", BSSID: x").ssid());
        TvParse.WifiStatus old=TvParse.status("Wi-Fi is enabled\nmWifiInfo SSID: Rumah Kita, BSSID: aa:bb:cc:dd:ee:ff, MAC: x, Supplicant state: COMPLETED, RSSI: -58, Link speed: 72Mbps");
        assertTrue(old.enabled());assertEquals("Rumah Kita",old.ssid());assertEquals(-58,old.rssi());
        assertTrue(TvParse.knowsWifi("Wi-Fi is disabled"));assertFalse(TvParse.knowsWifi("Unknown command: status"));
    }
    @Test public void density(){
        assertArrayEquals(new int[]{320,0},TvParse.density("Physical density: 320"));
        assertArrayEquals(new int[]{320,288},TvParse.density("Physical density: 320\nOverride density: 288\n"));
        assertArrayEquals(new int[]{0,0},TvParse.density(null));
    }
    @Test public void shellWordsAndSettings(){
        assertEquals("'Unifi'",AdbPolicy.quote("Unifi"));
        assertEquals("'Ali'\\''s Wi-Fi'",AdbPolicy.quote("Ali's Wi-Fi"));
        assertEquals("cmd wifi connect-network 'Kopi; reboot' wpa2 '$(id)`x`12'",AdbPolicy.wifiConnect("Kopi; reboot","wpa2","$(id)`x`12"));
        assertEquals("cmd wifi connect-network 'Kedai' open",AdbPolicy.wifiConnect("Kedai","open",null));
        for(String bad:new String[]{"a\nreboot","","x\0y"})try{AdbPolicy.quote(bad);fail(bad);}catch(IllegalArgumentException expected){}
        try{AdbPolicy.wifiConnect("x","wpa2","short");fail();}catch(IllegalArgumentException expected){}
        try{AdbPolicy.wifiConnect("x","enterprise","password1");fail();}catch(IllegalArgumentException expected){}
        assertEquals("settings put global animator_duration_scale 0.5",AdbPolicy.setting("global","animator_duration_scale","0.5"));
        try{AdbPolicy.setting("global","adb_enabled","0");fail();}catch(IllegalArgumentException expected){}
        try{AdbPolicy.setting("system","screen_off_timeout","1; reboot");fail();}catch(IllegalArgumentException expected){}
        assertEquals("wm density 288",AdbPolicy.density(288));
        assertEquals("settings put secure screensaver_components dev.shelbyplus.launcher/.ShelbyDream",AdbPolicy.setting("secure","screensaver_components","dev.shelbyplus.launcher/.ShelbyDream"));
        assertEquals("settings put secure screensaver_components com.google.android.apps.tv.dreamx/.service.Backdrop",AdbPolicy.setting("secure","screensaver_components","com.google.android.apps.tv.dreamx/.service.Backdrop"));
        for(String bad:new String[]{"x/.A;reboot","x/.A b","/.A",""})try{AdbPolicy.setting("secure","screensaver_components",bad);fail(bad);}catch(IllegalArgumentException expected){}
        assertEquals(7,AdbPolicy.grants("dev.shelbyplus.launcher",33).size());assertEquals(6,AdbPolicy.grants("dev.shelbyplus.launcher",30).size());
        assertTrue(AdbPolicy.grants("dev.shelbyplus.launcher",33).contains("cmd notification allow_listener dev.shelbyplus.launcher/dev.shelbyplus.launcher.MediaWatcher"));
    }
}
