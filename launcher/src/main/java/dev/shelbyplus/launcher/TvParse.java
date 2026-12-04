package dev.shelbyplus.launcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the output of the TV's own shell tools (via ADB Tools). Pure, so it is unit-tested. */
final class TvParse {
    private TvParse(){}
    record Network(String ssid,int rssi,String security) {
        /** 0..4 signal bars. */
        int bars(){return rssi>=-55?4:rssi>=-65?3:rssi>=-75?2:rssi>=-85?1:0;}
        boolean supported(){return security.equals("open")||security.equals("wpa2")||security.equals("wpa3");}
    }
    record WifiStatus(boolean enabled,String ssid,int rssi) {}

    private static final Pattern SCAN=Pattern.compile("^\\s*([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})\\s+(\\d+)\\s+(-?\\d+)\\s+(>?[\\d.]+)\\s+(.*?)\\s*((?:\\[[^\\]]*\\])*)\\s*$");
    /** {@code cmd wifi list-scan-results}: one entry per network name, strongest signal first. */
    static List<Network> scan(String output){
        Map<String,Network> best=new LinkedHashMap<>();
        if(output!=null)for(String line:output.split("\\r?\\n")){
            Matcher m=SCAN.matcher(line);if(!m.matches())continue;
            String ssid=m.group(5).trim();if(ssid.isEmpty()||ssid.length()>32)continue;
            int rssi;try{rssi=Integer.parseInt(m.group(3));}catch(NumberFormatException e){continue;}
            Network n=new Network(ssid,rssi,security(m.group(6)));Network old=best.get(ssid);
            if(old==null||n.rssi()>old.rssi())best.put(ssid,n);
        }
        List<Network> out=new ArrayList<>(best.values());out.sort((a,b)->Integer.compare(b.rssi(),a.rssi()));return out;
    }
    static String security(String flags){
        String f=flags==null?"":flags.toUpperCase(Locale.ROOT);
        if(f.contains("EAP"))return "enterprise";
        if(f.contains("SAE")&&!f.contains("PSK"))return "wpa3";
        if(f.contains("PSK")||f.contains("SAE"))return "wpa2";
        if(f.contains("WEP"))return "wep";
        return "open";
    }
    private static final Pattern CONNECTED=Pattern.compile("(?:connected to|SSID:) \"(.*?)\"");
    private static final Pattern OLD_SSID=Pattern.compile("mWifiInfo SSID: ([^,\"]+),");
    private static final Pattern RSSI=Pattern.compile("RSSI: (-?\\d+)");
    /** {@code cmd wifi status}. */
    static WifiStatus status(String output){
        String o=output==null?"":output;boolean enabled=o.contains("Wifi is enabled")||o.contains("Wi-Fi is enabled");
        Matcher m=CONNECTED.matcher(o);String ssid=enabled&&m.find()?m.group(1):"";
        if(enabled&&ssid.isEmpty()){Matcher old=OLD_SSID.matcher(o);if(old.find())ssid=old.group(1).trim();} // Android 9/10 dumpsys: unquoted
        if(ssid.equals("<unknown ssid>"))ssid="";
        Matcher r=RSSI.matcher(o);int rssi=r.find()?Integer.parseInt(r.group(1)):-127;
        return new WifiStatus(enabled,ssid,rssi);
    }
    /** True when the output came from a tool that knows Wi-Fi state ({@code cmd wifi status} or dumpsys). */
    static boolean knowsWifi(String output){return output!=null&&(output.contains("Wifi is ")||output.contains("Wi-Fi is "));}
    /** {@code wm density}: {physical, override or 0}. */
    static int[] density(String output){
        int physical=0,override=0;
        if(output!=null)for(String line:output.split("\\r?\\n")){
            Matcher m=Pattern.compile("(Physical|Override) density: (\\d+)").matcher(line.trim());
            if(m.find()){int v=Integer.parseInt(m.group(2));if(m.group(1).equals("Physical"))physical=v;else override=v;}
        }
        return new int[]{physical,override};
    }
}
