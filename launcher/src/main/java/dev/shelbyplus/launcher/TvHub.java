package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.StatFs;
import android.provider.Settings;
import android.util.DisplayMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * "Tetapan TV" in Shelby+ style: a quick read-out of the TV's state, and each row opens the TV's
 * own settings page for that area (falling back to the main TV settings when a page is missing).
 * Nothing here changes a system setting by itself.
 */
final class TvHub {
    private TvHub(){}
    static List<SettingsPanel.Row> rows(Context c,int appCount,Predicate<Intent> open){
        List<SettingsPanel.Row> out=new ArrayList<>();
        out.add(row("Rangkaian",network(c),"wifi",open,Settings.ACTION_WIFI_SETTINGS));
        out.add(row("Bluetooth & alat kawalan","Remote, papan kekunci, pembesar suara","bluetooth",open,Settings.ACTION_BLUETOOTH_SETTINGS));
        out.add(row("Bunyi",volume(c),"bunyi",open,Settings.ACTION_SOUND_SETTINGS));
        out.add(row("Paparan",display(c),"paparan",open,Settings.ACTION_DISPLAY_SETTINGS));
        out.add(row("Aplikasi",appCount>0?appCount+" aplikasi TV dipasang":"Urus aplikasi","apps",open,Settings.ACTION_APPLICATION_SETTINGS));
        out.add(row("Storan",storage(c),"storan",open,Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        out.add(row("Tarikh & masa",Settings.Global.getInt(c.getContentResolver(),Settings.Global.AUTO_TIME,1)==1?"Automatik dari rangkaian":"Ditetapkan sendiri","kalendar",open,Settings.ACTION_DATE_SETTINGS));
        if(Settings.Global.getInt(c.getContentResolver(),Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,0)==1)
            out.add(row("Pilihan pembangun","Dihidupkan","dev",open,Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        out.add(row("Tentang TV",about(),"tentang",open,Settings.ACTION_DEVICE_INFO_SETTINGS));
        out.add(row("Semua tetapan TV","Menu tetapan penuh Android TV","tetapan",open,Settings.ACTION_SETTINGS));
        return out;
    }
    private static SettingsPanel.Row row(String title,String value,String glyph,Predicate<Intent> open,String action){
        return new SettingsPanel.Row(title,value,null,()->{if(!open.test(new Intent(action)))open.test(new Intent(Settings.ACTION_SETTINGS));},glyph);
    }
    static String network(Context c){
        try{
            ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities n=cm==null?null:cm.getNetworkCapabilities(cm.getActiveNetwork());
            if(n==null)return "Tidak bersambung";
            String kind=n.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":"Bersambung";
            String ip=RemoteServer.address(c).replace("http://","").replaceAll(":[0-9]+/?$","");
            return kind+(n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?"":" · tiada internet")+(ip.isEmpty()?"":" · "+ip);
        }catch(RuntimeException e){return "Status rangkaian";}
    }
    static String volume(Context c){
        try{AudioManager a=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);int v=a.getStreamVolume(AudioManager.STREAM_MUSIC),m=Math.max(1,a.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            return a.isStreamMute(AudioManager.STREAM_MUSIC)?"Senyap":"Kelantangan "+Math.round(v*100f/m)+"%";}catch(RuntimeException e){return "Audio & output";}
    }
    static String display(Context c){
        DisplayMetrics m=c.getResources().getDisplayMetrics();
        int w=Math.max(m.widthPixels,m.heightPixels),h=Math.min(m.widthPixels,m.heightPixels);
        try{android.view.Display d=((android.hardware.display.DisplayManager)c.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(android.view.Display.DEFAULT_DISPLAY);
            if(d!=null){android.view.Display.Mode mode=d.getMode();w=Math.max(mode.getPhysicalWidth(),mode.getPhysicalHeight());h=Math.min(mode.getPhysicalWidth(),mode.getPhysicalHeight());
                return label(w,h)+" · "+Math.round(mode.getRefreshRate())+" Hz";}}catch(RuntimeException ignored){}
        return label(w,h);
    }
    private static String label(int w,int h){return (h>=2160?"4K ":h>=1080?"Full HD ":h>=720?"HD ":"")+w+"×"+h;}
    static String storage(Context c){
        try{StatFs s=new StatFs(c.getFilesDir().getAbsolutePath());long free=s.getAvailableBytes(),total=s.getTotalBytes();
            return String.format(Locale.ROOT,"%.1f GB kosong daripada %.1f GB",free/1e9,total/1e9);}catch(RuntimeException e){return "Ruang storan";}
    }
    static String about(){
        String maker=Build.MANUFACTURER==null?"":Build.MANUFACTURER.trim();String model=Build.MODEL==null?"":Build.MODEL.trim();
        String name=model.toLowerCase(Locale.ROOT).startsWith(maker.toLowerCase(Locale.ROOT))?model:(maker+" "+model).trim();
        return name+" · Android "+Build.VERSION.RELEASE;
    }
}
