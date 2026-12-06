package dev.shelbyplus.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * What ADB Tools may do, kept in one small, testable place. Only fixed commands are built here and
 * every package name is validated, so nothing typed or received can turn into an arbitrary shell
 * command. System apps are only ever disabled (never uninstalled) and core parts of the TV are
 * protected so the TV, its remote, its network and Shelby+ itself keep working.
 */
final class AdbPolicy {
    private AdbPolicy(){}
    private static final String PACKAGE="[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+";

    /** Never disabled: Android itself, settings, input, network, installers, ADB's own shell. */
    private static final Set<String> PROTECTED=new TreeSet<>(Arrays.asList(
        "android","com.android.systemui","com.android.settings","com.android.tv.settings","com.android.shell",
        "com.android.phone","com.android.packageinstaller","com.google.android.packageinstaller",
        "com.android.permissioncontroller","com.google.android.permissioncontroller","com.android.externalstorage",
        "com.android.keychain","com.android.se","com.android.certinstaller","com.android.location.fused",
        "com.android.server.telecom","com.android.inputdevices","com.android.documentsui","com.google.android.documentsui",
        "com.google.android.gms","com.google.android.gsf","com.android.webview","com.google.android.webview",
        "com.google.android.tv.remote.service","com.android.tv.remote.service","com.google.android.tvsetup.tvsetupupdater"));
    /** Prefixes and words that mark parts of the system the TV needs to stay usable and reachable. */
    private static final String[] PROTECTED_PREFIX={"com.android.providers.","com.android.inputmethod","com.google.android.inputmethod",
        "com.android.networkstack","com.google.android.networkstack","com.android.connectivity","com.android.wifi","com.android.tethering",
        "com.android.bluetooth","com.android.ext.","com.google.android.ext.","com.android.mediaprovider","com.google.android.mediaprovider",
        "com.android.media.","com.android.adbd","com.google.android.adbd","com.android.permission","com.google.android.permission"};
    private static final String[] PROTECTED_WORDS={"inputmethod","keyboard",".ime","remote","bluetooth","wifi","network","systemui","settings","provider","packageinstaller","permission"};

    /**
     * @param own       Shelby+'s package
     * @param keyboard  the TV's current keyboard package ("" if unknown)
     */
    static boolean isProtected(String pkg,String own,String keyboard){
        if(pkg==null||!valid(pkg))return true;
        if(pkg.equals(own)||pkg.equals(keyboard)||PROTECTED.contains(pkg))return true;
        for(String p:PROTECTED_PREFIX)if(pkg.startsWith(p))return true;
        String lower=pkg.toLowerCase(Locale.ROOT);
        for(String w:PROTECTED_WORDS)if(lower.contains(w))return true;
        return false;
    }
    static boolean valid(String pkg){return pkg!=null&&pkg.length()<=200&&pkg.matches(PACKAGE);}

    /** Known extras on Android/Google TV that are safe to switch off (and back on). */
    static final Map<String,String> SUGGESTED=new LinkedHashMap<>();
    static {
        SUGGESTED.put("com.google.android.videos","Google TV / Play Movies");
        SUGGESTED.put("com.google.android.music","Google Play Music (lama)");
        SUGGESTED.put("com.google.android.youtube.tvmusic","YouTube Music");
        SUGGESTED.put("com.google.android.play.games","Google Play Games");
        SUGGESTED.put("com.google.android.tvrecommendations","Cadangan di skrin utama Google");
        SUGGESTED.put("com.google.android.leanbacklauncher.recommendations","Cadangan launcher lama");
        SUGGESTED.put("com.google.android.feedback","Maklum balas Google");
        SUGGESTED.put("com.google.android.backdrop","Ambient mode / Backdrop");
        SUGGESTED.put("com.android.dreams.basic","Penyelamat skrin asas");
        SUGGESTED.put("com.android.printspooler","Perkhidmatan cetak");
        SUGGESTED.put("com.google.android.marvin.talkback","TalkBack (pembaca skrin)");
        SUGGESTED.put("com.google.android.tvlauncher","Launcher Google TV asal");
        SUGGESTED.put("com.google.android.apps.tv.launcherx","Launcher Google TV (launcherx)");
        SUGGESTED.put("com.google.android.leanbacklauncher","Launcher Android TV lama");
        SUGGESTED.put("com.google.android.apps.tv.dreamx","Ambient mode Google TV");
        SUGGESTED.put("com.netflix.ninja","Netflix (jika tidak digunakan)");
        SUGGESTED.put("com.amazon.amazonvideo.livingroom","Prime Video (jika tidak digunakan)");
        SUGGESTED.put("com.disney.disneyplus","Disney+ (jika tidak digunakan)");
    }

    /** "package:com.x.y" lines from {@code pm list packages}; anything malformed is dropped. */
    static List<String> parsePackages(String output){
        List<String> out=new ArrayList<>();if(output==null)return out;
        for(String line:output.split("\\r?\\n")){String l=line.trim();if(!l.startsWith("package:"))continue;String pkg=l.substring(8).trim();if(valid(pkg)&&!out.contains(pkg))out.add(pkg);}
        Collections.sort(out);return out;
    }

    // Fixed commands only; each validates its package name.
    static String disable(String pkg){return "pm disable-user --user 0 "+checked(pkg);}
    static String enable(String pkg){return "pm enable "+checked(pkg);}
    static String forceStop(String pkg){return "am force-stop "+checked(pkg);}
    static String setHome(String component){if(!component.matches(PACKAGE+"/(\\.?"+"[A-Za-z0-9_.]+)"))throw new IllegalArgumentException("Komponen tidak sah");return "cmd package set-home-activity "+component;}
    static final String LIST_SYSTEM="pm list packages -s",LIST_DISABLED="pm list packages -d",TRIM_CACHES="pm trim-caches 999G",REBOOT="reboot";
    static String install(long size){if(size<=0||size>2_000_000_000L)throw new IllegalArgumentException("Saiz APK tidak sah");return "exec:cmd package install -r -S "+size;}
    /** One shell word in single quotes; refuses characters a shell line cannot carry safely. */
    static String quote(String s){return quote(s,64);}
    static String quote(String s,int max){
        if(s==null||s.isEmpty()||s.length()>max||s.indexOf('\0')>=0||s.indexOf('\n')>=0||s.indexOf('\r')>=0)throw new IllegalArgumentException("Teks tidak sah");
        return "'"+s.replace("'","'\\''")+"'";
    }
    // Wi-Fi, Bluetooth, display: fixed verbs only.
    static String wifi(boolean on){return "svc wifi "+(on?"enable":"disable");}
    static final String WIFI_SCAN="cmd wifi start-scan",WIFI_RESULTS="cmd wifi list-scan-results",WIFI_STATUS="cmd wifi status",
        // Older Android TV (9/10) has no "cmd wifi status/list-scan-results"; dumpsys carries the same facts.
        WIFI_STATUS_OLD="dumpsys wifi | grep -m 4 -E 'Wi-Fi is|Wifi is|mWifiInfo'",WIFI_RESULTS_OLD="dumpsys wifi | grep -A 80 'Latest scan results:'",DENSITY="wm density",DENSITY_RESET="wm density reset";
    static String wifiConnect(String ssid,String security,String password){
        if(!security.equals("open")&&!security.equals("wpa2")&&!security.equals("wpa3"))throw new IllegalArgumentException("Jenis keselamatan tidak disokong");
        if(!security.equals("open")&&(password==null||password.length()<8))throw new IllegalArgumentException("Kata laluan sekurang-kurangnya 8 aksara");
        return "cmd wifi connect-network "+quote(ssid)+" "+security+(security.equals("open")?"":" "+quote(password));
    }
    static String bluetooth(boolean on,boolean legacy){return legacy?"cmd bluetooth_manager "+(on?"enable":"disable"):"svc bluetooth "+(on?"enable":"disable");}
    static String density(int dpi){if(dpi<120||dpi>640)throw new IllegalArgumentException("Kepadatan tidak sah");return "wm density "+dpi;}
    /** Settings Shelby+ may change for the user; nothing else. */
    static final java.util.Set<String> SETTINGS=new java.util.TreeSet<>(Arrays.asList(
        "global/animator_duration_scale","global/transition_animation_scale","global/window_animation_scale","global/auto_time","global/auto_time_zone",
        "system/screen_off_timeout","system/sound_effects_enabled","system/time_12_24","secure/sleep_timeout",
        "global/private_dns_mode","global/private_dns_specifier","secure/screensaver_enabled","secure/screensaver_components"));
    static String setting(String namespace,String key,String value){
        if(!SETTINGS.contains(namespace+"/"+key))throw new IllegalArgumentException("Tetapan tidak dibenarkan");
        boolean component=key.equals("screensaver_components");
        // The screensaver is named by component(s) ("pkg/.Class", comma-separated); everything else is a plain value.
        if(value==null||!(component?value.matches("[A-Za-z][A-Za-z0-9_.]*/[A-Za-z0-9_.$]+(,[A-Za-z][A-Za-z0-9_.]*/[A-Za-z0-9_.$]+)*")&&value.length()<=300:value.matches("[0-9A-Za-z._-]{1,40}")))throw new IllegalArgumentException("Nilai tidak sah");
        return "settings put "+namespace+" "+key+" "+value;
    }
    // Ad blocking: Android's own Private DNS (9+) pointed at a filtering resolver. Off = Android's default.
    static final String[] AD_DNS={"","dns.adguard-dns.com","family.adguard-dns.com"};
    static String[][] adBlock(int choice){
        if(choice<0||choice>=AD_DNS.length)throw new IllegalArgumentException("Pilihan tidak sah");
        if(choice==0)return new String[][]{{"global","private_dns_mode","opportunistic"}};
        return new String[][]{{"global","private_dns_specifier",AD_DNS[choice]},{"global","private_dns_mode","hostname"}};
    }
    static int adBlockChoice(String mode,String host){
        if(!"hostname".equals(mode)||host==null)return 0;
        for(int i=1;i<AD_DNS.length;i++)if(AD_DNS[i].equalsIgnoreCase(host.trim()))return i;
        return -1; // Some other Private DNS the owner set
    }
    // Phone keyboard: printable ASCII typed with "input text" (spaces as %s), and a few named keys.
    static String inputText(String text){
        if(text==null||text.isEmpty()||text.length()>200)throw new IllegalArgumentException("Teks 1–200 aksara");
        for(char ch:text.toCharArray())if(ch<0x20||ch>0x7E)throw new IllegalArgumentException("Hanya huruf, nombor dan simbol biasa (tanpa emoji)");
        return "input text "+quote(text.replace(" ","%s"),600);
    }
    private static final java.util.Map<String,Integer> KEYS=java.util.Map.ofEntries(
        java.util.Map.entry("up",19),java.util.Map.entry("down",20),java.util.Map.entry("left",21),java.util.Map.entry("right",22),java.util.Map.entry("ok",23),
        java.util.Map.entry("back",4),java.util.Map.entry("enter",66),java.util.Map.entry("del",67),java.util.Map.entry("play",85),java.util.Map.entry("search",84));
    /** Sleep timer: put the TV to standby (KEYCODE_SLEEP). Only Shelby+ itself sends this, never the phone. */
    static final String SLEEP="input keyevent 223";
    static String inputKey(String name){Integer code=name==null?null:KEYS.get(name);if(code==null)throw new IllegalArgumentException("Kekunci tidak dikenali");return "input keyevent "+code;}
    /** One-off grants to Shelby+ itself so it can change those settings without ADB later. */
    static List<String> grants(String own,int sdk){
        checked(own);List<String> out=new ArrayList<>();
        out.add("pm grant "+own+" android.permission.WRITE_SECURE_SETTINGS");
        out.add("appops set "+own+" WRITE_SETTINGS allow");
        out.add("appops set "+own+" SYSTEM_ALERT_WINDOW allow");
        out.add("pm grant "+own+" android.permission.READ_TV_LISTINGS");
        out.add("appops set "+own+" GET_USAGE_STATS allow");
        if(sdk>=31)out.add("pm grant "+own+" android.permission.BLUETOOTH_CONNECT");
        // Notification-listener access, only to read what other apps report as playing (title, artwork) for Teruskan menonton.
        out.add("cmd notification allow_listener "+own+"/"+own+".MediaWatcher");
        return out;
    }
    private static String checked(String pkg){if(!valid(pkg))throw new IllegalArgumentException("Nama pakej tidak sah");return pkg;}

    /** Turns command output into a short Malay message. */
    static String outcome(String output){
        String o=output==null?"":output.trim();
        if(o.isEmpty()||o.startsWith("Success")||o.contains("new state: disabled")||o.contains("new state: enabled")||o.contains("new state: default"))return "";
        if(o.contains("SecurityException")||o.contains("not allowed")||o.contains("Permission Denial"))return "TV tidak membenarkan tindakan ini";
        if(o.contains("Unknown package")||o.contains("not found"))return "Aplikasi tidak ditemui";
        if(o.startsWith("Failure")){int a=o.indexOf('['),b=o.indexOf(']');return "Gagal"+(a>=0&&b>a?": "+o.substring(a+1,b):"");}
        return o.length()>120?o.substring(0,120)+"…":o;
    }
}
