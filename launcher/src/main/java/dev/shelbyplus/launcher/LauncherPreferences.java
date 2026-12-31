package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class LauncherPreferences {
    private final SharedPreferences preferences;
    LauncherPreferences(Context context) { preferences=context.getSharedPreferences("launcher",Context.MODE_PRIVATE); }
    int screenMargin(){return preferences.getInt("screenMargin",5);}
    void screenMargin(int percent){if(percent!=3&&percent!=5&&percent!=7)throw new IllegalArgumentException("Unsupported screen margin");preferences.edit().putInt("screenMargin",percent).apply();}
    boolean wallpaper(){return preferences.getBoolean("wallpaper",true);}
    boolean clock24(){return preferences.getBoolean("clock24",false);}
    /** The user chose the plain chime: never download a recording on their behalf. */
    boolean azanChimeOnly(){return preferences.getBoolean("azan_chime_only",false);}
    void azanChimeOnly(boolean on){preferences.edit().putBoolean("azan_chime_only",on).apply();}
    /** The user removed the Subuh recording on purpose: Subuh uses the general azan, no download. */
    boolean azanFajrSame(){return preferences.getBoolean("azan_fajr_same",false);}
    void azanFajrSame(boolean on){preferences.edit().putBoolean("azan_fajr_same",on).apply();}
    boolean weatherFx(){return preferences.getBoolean("weatherFx",true);}
    void weatherFx(boolean on){preferences.edit().putBoolean("weatherFx",on).apply();}
    boolean skyTint(){return preferences.getBoolean("skyTint",true);}
    void skyTint(boolean on){preferences.edit().putBoolean("skyTint",on).apply();}
    boolean accentFollows(){return preferences.getBoolean("accentFollows",true);}
    void accentFollows(boolean on){preferences.edit().putBoolean("accentFollows",on).apply();}
    /** Interface sounds: 0 off, 1 quiet (default), 2 normal. */
    int uiSound(){int v=preferences.getInt("uiSound",1);return v<0||v>2?1:v;}
    void uiSound(int v){preferences.edit().putInt("uiSound",v).commit();}
    /** Tetapan shows everything (ADB Tools too); new installs start in the simple mode. */
    boolean settingsAdvanced(){return preferences.getBoolean("settingsAdvanced",true);}
    void settingsAdvanced(boolean on){preferences.edit().putBoolean("settingsAdvanced",on).commit();}
    /** Home style: "tv" (Apple TV, default) or "desktop" (Mac-like widgets and icon dock). */
    String homeStyle(){String v=preferences.getString("homeStyle","tv");return "desktop".equals(v)?v:"tv";}
    void homeStyle(String v){preferences.edit().putString("homeStyle",v).commit();}
    /** Desktop widgets, order and on/off (see DesktopWidgets). */
    String desktopWidgets(){return preferences.getString("desktopWidgets",DesktopWidgets.DEFAULT);}
    void desktopWidgets(String v){preferences.edit().putString("desktopWidgets",v).apply();}
    boolean desktopHome(){return "desktop".equals(homeStyle());}
    /** Desktop dock colour: "cerah" (light frosted, default) or "gelap" (dark glass). */
    boolean dockLight(){return !"gelap".equals(preferences.getString("dockStyle","cerah"));}
    void dockLight(boolean on){preferences.edit().putString("dockStyle",on?"cerah":"gelap").apply();}
    boolean bootSplash(){return preferences.getBoolean("bootSplash",true);}
    void bootSplash(boolean on){preferences.edit().putBoolean("bootSplash",on).apply();}
    boolean footballRow(){return preferences.getBoolean("footballRow",false);}
    void footballRow(boolean on){preferences.edit().putBoolean("footballRow",on).apply();}
    /** App folder chosen by the owner (empty = automatic). */
    String folder(String pkg){return preferences.getString("folder:"+pkg,"");}
    void folder(String pkg,String name){if(name==null||name.isEmpty())preferences.edit().remove("folder:"+pkg).apply();else preferences.edit().putString("folder:"+pkg,name).apply();}
    boolean topShelf(){return preferences.getBoolean("topShelf",true);}
    void topShelf(boolean on){preferences.edit().putBoolean("topShelf",on).apply();}
    boolean reducedMotion(){return preferences.getBoolean("reducedMotion",false);}
    String wallpaperUri(){return preferences.getString("wallpaperUri","");}
    void wallpaperUri(String uri){preferences.edit().putString("wallpaperUri",uri).putBoolean("wallpaper",true).apply();}
    void toggle(String name){preferences.edit().putBoolean(name,!preferences.getBoolean(name,name.equals("wallpaper"))).apply();}
    List<String> pins(){
        List<String> out=new ArrayList<>();
        try{JSONArray array=new JSONArray(preferences.getString("pins","[]"));for(int i=0;i<array.length();i++){String pkg=array.optString(i);if(!pkg.isEmpty()&&!out.contains(pkg))out.add(pkg);}}catch(Exception ignored){}
        return out;
    }
    boolean hasPins(){return preferences.contains("pins");}
    void pins(List<String> pins){JSONArray array=new JSONArray();for(String pin:pins)array.put(pin);preferences.edit().putString("pins",array.toString()).apply();}

    // Azan. On by default once a JAKIM zone exists; nothing plays without a real timetable.
    boolean azan(){return preferences.getBoolean("azan",true);}
    void azan(boolean enabled){preferences.edit().putBoolean("azan",enabled).commit();}
    Set<String> azanPrayers(){return new LinkedHashSet<>(preferences.getStringSet("azanPrayers",new LinkedHashSet<>(Arrays.asList(PrayerTimes.KEYS))));}
    void azanPrayers(Set<String> keys){preferences.edit().putStringSet("azanPrayers",new LinkedHashSet<>(keys)).commit();}
    int azanVolume(){int v=preferences.getInt("azanVolume",100);return v<20||v>100?100:v;}
    void azanVolume(int percent){preferences.edit().putInt("azanVolume",percent).commit();}
    /** Minutes of no remote input on Home before the clock screen; 0 = off. */
    int clockSaver(){int v=preferences.getInt("clockSaver",10);return v==0||v==5||v==10||v==30?v:10;}
    void clockSaver(int minutes){preferences.edit().putInt("clockSaver",minutes).apply();}
    // Phone remote: off until the owner turns it on; paired phones are kept only as token hashes.
    boolean remote(){return preferences.getBoolean("remote",false);}
    void remote(boolean on){preferences.edit().putBoolean("remote",on).commit();}
    List<String> remoteTokens(){List<String> out=new ArrayList<>();try{JSONArray a=new JSONArray(preferences.getString("remoteTokens","[]"));for(int i=0;i<a.length();i++)out.add(a.getString(i));}catch(Exception ignored){}return out;}
    void remoteTokens(List<String> hashes){JSONArray a=new JSONArray();for(String h:hashes)a.put(h);preferences.edit().putString("remoteTokens",a.toString()).commit();}
    /** Minutes before each prayer (and Imsak in Ramadan) for a short notice; 0 = off. */
    int reminderMinutes(){int v=preferences.getInt("reminderMinutes",10);return v==0||v==5||v==10||v==15?v:10;}
    void reminderMinutes(int minutes){preferences.edit().putInt("reminderMinutes",minutes).commit();}
    /** auto / auto-my (follow prayer times), any built-in picture, custom, none. Migrates the 0.4 settings. */
    String wallpaperMode(){
        String v=preferences.getString("wallpaperMode","");
        // New installs start on the Gunung picture (the night lake and mountains), the Shelby+ look.
        if(v.isEmpty())v=!preferences.getBoolean("wallpaper",true)?"none":!wallpaperUri().isEmpty()?"custom":HomeScene.GUNUNG;
        return HomeScene.validMode(v)?v:HomeScene.GUNUNG;
    }
    void wallpaperMode(String mode){preferences.edit().putString("wallpaperMode",mode).commit();}
    String azanSoundName(String kind){return preferences.getString("azanSound."+kind,"");}
    void azanSoundName(String kind,String name){preferences.edit().putString("azanSound."+kind,name).commit();}
    // Favourite football team (TheSportsDB id); Johor Darul Ta'zim unless the owner picks another.
    String teamId(){String v=preferences.getString("teamId",TeamData.DEFAULT_ID);return v.matches("[0-9]{1,12}")?v:TeamData.DEFAULT_ID;}
    String teamName(){return preferences.getString("teamName",TeamData.DEFAULT_NAME);}
    void team(String id,String name){preferences.edit().putString("teamId",id).putString("teamName",name).commit();}
    // "Tonton perlawanan dengan": the app the favourite team's widget opens around kickoff ("" = none).
    String matchApp(){String v=preferences.getString("matchApp","");return AdbPolicy.valid(v)?v:"";}
    void matchApp(String pkg){preferences.edit().putString("matchApp",pkg==null?"":pkg).commit();}
    // Phone keyboard & D-pad through ADB: off until the owner turns it on, on the TV.
    boolean phoneKeyboard(){return preferences.getBoolean("phoneKeyboard",false);}
    void phoneKeyboard(boolean on){preferences.edit().putBoolean("phoneKeyboard",on).commit();}
    // Favourite-team alerts (15 minutes before, goals, full time).
    boolean matchAlerts(){return preferences.getBoolean("matchAlerts",true);}
    void matchAlerts(boolean on){preferences.edit().putBoolean("matchAlerts",on).commit();}
    // Teruskan menonton row on Home (needs READ_TV_LISTINGS).
    boolean watchNext(){return preferences.getBoolean("watchNext",true);}
    void watchNext(boolean on){preferences.edit().putBoolean("watchNext",on).apply();}
    boolean watchAsked(){return preferences.getBoolean("watchAsked",false);}
    void watchAsked(boolean v){preferences.edit().putBoolean("watchAsked",v).apply();}
    // Reconnect ADB Tools quietly when Shelby+ starts, once the owner has connected before.
    /** The first-run wizard has been finished or skipped. */
    boolean setupDone(){return preferences.getBoolean("setupDone",false);}
    void setupDone(boolean done){preferences.edit().putBoolean("setupDone",done).apply();}
    /** Packages "Jadikan Home" switched off, so they can be switched back on. */
    java.util.List<String> homeDisabled(){String v=preferences.getString("homeDisabled","");java.util.List<String> out=new java.util.ArrayList<>();for(String s:v.split(","))if(AdbPolicy.valid(s.trim()))out.add(s.trim());return out;}
    void homeDisabled(java.util.List<String> list){preferences.edit().putString("homeDisabled",String.join(",",list)).apply();}
    boolean adbAuto(){return preferences.getBoolean("adbAuto",false);}
    void adbAuto(boolean on){preferences.edit().putBoolean("adbAuto",on).apply();}
    // Show apps used lately when no app publishes Watch Next (off: the row shows real "continue watching" only).
    boolean recentFallback(){return preferences.getBoolean("recentFallback",false);}
    void recentFallback(boolean on){preferences.edit().putBoolean("recentFallback",on).apply();}
}
