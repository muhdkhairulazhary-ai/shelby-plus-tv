package dev.shelbyplus.launcher;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.ContentResolver;
import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.content.SharedPreferences;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Backing for Shelby+'s own "Tetapan TV" pages. Reads use public APIs; changes use the normal API
 * when Android allows it, then the one-off grants made through ADB Tools, then ADB Tools itself,
 * always limited to the fixed settings and commands in {@link AdbPolicy}.
 */
final class TvControl {
    private static TvControl instance;
    static synchronized TvControl get(Context c){if(instance==null)instance=new TvControl(c.getApplicationContext());return instance;}
    private final Context app;private final Handler main=new Handler(Looper.getMainLooper());
    private Runnable listener;
    private volatile TvParse.WifiStatus wifi;private volatile List<TvParse.Network> networks=Collections.emptyList();
    private volatile long wifiAt;private volatile boolean wifiBusy,legacyWifi;private volatile int[] density;private volatile String wifiError="";
    private TvControl(Context app){this.app=app;}
    void listen(Runnable r){listener=r;}
    private void changed(){main.post(()->{if(listener!=null)listener.run();});}
    private AdbTools adb(){return AdbTools.get(app);}
    boolean adbReady(){return adb().connected();}

    // ---------- reading ----------
    private ContentResolver cr(){return app.getContentResolver();}
    private AudioManager audio(){return (AudioManager)app.getSystemService(Context.AUDIO_SERVICE);}
    int volume(){try{return audio().getStreamVolume(AudioManager.STREAM_MUSIC);}catch(RuntimeException e){return 0;}}
    int maxVolume(){try{return Math.max(1,audio().getStreamMaxVolume(AudioManager.STREAM_MUSIC));}catch(RuntimeException e){return 15;}}
    boolean muted(){try{return audio().isStreamMute(AudioManager.STREAM_MUSIC);}catch(RuntimeException e){return false;}}
    boolean clickSounds(){return Settings.System.getInt(cr(),Settings.System.SOUND_EFFECTS_ENABLED,1)==1;}
    float animation(){return Settings.Global.getFloat(cr(),Settings.Global.ANIMATOR_DURATION_SCALE,1f);}
    int screenOffMinutes(){return Settings.System.getInt(cr(),Settings.System.SCREEN_OFF_TIMEOUT,15*60_000)/60_000;}
    boolean autoTime(){return Settings.Global.getInt(cr(),Settings.Global.AUTO_TIME,1)==1;}
    boolean clock24(){String v=Settings.System.getString(cr(),Settings.System.TIME_12_24);return v==null?android.text.format.DateFormat.is24HourFormat(app):"24".equals(v);}
    TvParse.WifiStatus wifi(){return wifi;}
    /** Why Wi-Fi could not be read (after an attempt), else "". */
    String wifiError(){return wifiError;}
    List<TvParse.Network> networks(){return networks;}
    int[] density(){return density;}
    /** null when Bluetooth state cannot be read on this TV. */
    @android.annotation.SuppressLint("MissingPermission") // Permission is granted through ADB Tools; SecurityException is handled.
    Boolean bluetoothOn(){try{BluetoothAdapter a=adapter();return a==null?null:a.isEnabled();}catch(RuntimeException e){return null;}}
    /** Paired devices as {name, kind}; null when Shelby+ has no Bluetooth permission yet. */
    @android.annotation.SuppressLint("MissingPermission")
    List<String[]> paired(){
        try{BluetoothAdapter a=adapter();if(a==null)return Collections.emptyList();List<String[]> out=new ArrayList<>();
            for(BluetoothDevice d:a.getBondedDevices()){String name=d.getName();BluetoothClass k=d.getBluetoothClass();out.add(new String[]{name==null||name.isEmpty()?d.getAddress():name,kind(k)});}
            return out;}catch(SecurityException e){return null;}catch(RuntimeException e){return Collections.emptyList();}
    }
    private BluetoothAdapter adapter(){BluetoothManager m=(BluetoothManager)app.getSystemService(Context.BLUETOOTH_SERVICE);return m==null?null:m.getAdapter();}
    private static String kind(BluetoothClass k){
        if(k==null)return "Alat";
        switch(k.getMajorDeviceClass()){
            case BluetoothClass.Device.Major.AUDIO_VIDEO:return "Audio";
            case BluetoothClass.Device.Major.PERIPHERAL:return "Remote / papan kekunci";
            case BluetoothClass.Device.Major.PHONE:return "Telefon";
            case BluetoothClass.Device.Major.COMPUTER:return "Komputer";
            default:return "Alat";
        }
    }

    static final String DREAM="dev.shelbyplus.launcher/.ShelbyDream";
    /** Shelby+ is the TV's screensaver. */
    boolean restScreen(){String c=Settings.Secure.getString(cr(),"screensaver_components");return c!=null&&(c.equals(DREAM)||c.startsWith(DREAM+",")||c.contains("dev.shelbyplus.launcher/dev.shelbyplus.launcher.ShelbyDream"));}
    /** Switch the screensaver to Shelby+, or back to what it was before. */
    void restScreen(boolean on,Consumer<String> done){
        SharedPreferences p=app.getSharedPreferences("rest-screen",Context.MODE_PRIVATE);
        if(on){String before=Settings.Secure.getString(cr(),"screensaver_components");
            if(before!=null&&!before.isEmpty()&&!before.contains("ShelbyDream"))p.edit().putString("before",before).apply();
            putSteps(new String[][]{{"secure","screensaver_components",DREAM},{"secure","screensaver_enabled","1"}},0,done);}
        else{String before=p.getString("before","");
            if(before.isEmpty())putSteps(new String[][]{{"secure","screensaver_enabled","0"}},0,done); // Nothing to go back to: switch the screensaver off.
            else putSteps(new String[][]{{"secure","screensaver_components",before}},0,done);}
    }
    /** -2 unsupported (Android < 9), -1 another Private DNS, 0 off, 1 ads, 2 ads + family. */
    int adBlock(){if(Build.VERSION.SDK_INT<28)return -2;return AdbPolicy.adBlockChoice(Settings.Global.getString(cr(),"private_dns_mode"),Settings.Global.getString(cr(),"private_dns_specifier"));}
    String privateDns(){String h=Settings.Global.getString(cr(),"private_dns_specifier");return h==null?"":h;}
    void adBlock(int choice,Consumer<String> done){
        String[][] steps=AdbPolicy.adBlock(choice);putSteps(steps,0,done);
    }
    private void putSteps(String[][] steps,int i,Consumer<String> done){
        if(i>=steps.length){done.accept(null);changed();return;}
        put(steps[i][0],steps[i][1],steps[i][2],e->{if(e!=null){done.accept(e);return;}putSteps(steps,i+1,done);});
    }
    // ---------- changing ----------
    void volume(int v){try{audio().setStreamVolume(AudioManager.STREAM_MUSIC,Math.max(0,Math.min(maxVolume(),v)),0);}catch(RuntimeException ignored){}}
    void mute(boolean on){try{audio().adjustStreamVolume(AudioManager.STREAM_MUSIC,on?AudioManager.ADJUST_MUTE:AudioManager.ADJUST_UNMUTE,0);}catch(RuntimeException ignored){}}
    /** Write an allow-listed setting: directly if permitted, otherwise through ADB Tools. {@code done} gets null or an error. */
    void put(String ns,String key,String value,Consumer<String> done){
        String command;try{command=AdbPolicy.setting(ns,key,value);}catch(IllegalArgumentException e){done.accept(e.getMessage());return;}
        try{
            boolean ok;
            switch(ns){
                case "global":ok=Settings.Global.putString(cr(),key,value);break;
                case "secure":ok=Settings.Secure.putString(cr(),key,value);break;
                default:ok=Settings.System.canWrite(app)&&Settings.System.putString(cr(),key,value);
            }
            if(ok){done.accept(null);changed();return;}
        }catch(SecurityException|IllegalArgumentException ignored){ /* fall back to ADB */ }
        if(!adbReady()){done.accept("Sambung ADB Tools dahulu (Tetapan → ADB Tools → Sambungan)");return;}
        adb().shell(command,r->{done.accept(r.ok()?emptyToNull(AdbPolicy.outcome(r.output())):r.error());changed();});
    }
    void putAll(String ns,String[] keys,String value,Consumer<String> done){
        if(keys.length==0){done.accept(null);return;}
        put(ns,keys[0],value,error->{if(error!=null){done.accept(error);return;}putAll(ns,java.util.Arrays.copyOfRange(keys,1,keys.length),value,done);});
    }
    /** Runs fixed ADB commands one after another; stops at the first error. */
    void run(List<String> commands,Consumer<String> done){
        if(commands.isEmpty()){done.accept(null);return;}
        if(!adbReady()){done.accept("Sambung ADB Tools dahulu (Tetapan → ADB Tools → Sambungan)");return;}
        adb().shell(commands.get(0),r->{String e=r.ok()?emptyToNull(AdbPolicy.outcome(r.output())):r.error();if(e!=null){done.accept(e);changed();return;}run(commands.subList(1,commands.size()),done);});
    }
    private static String emptyToNull(String s){return s==null||s.isEmpty()?null:s;}
    /** After ADB connects: let Shelby+ change its allow-listed settings itself from now on. Quiet. */
    void grantSelf(){
        if(!adbReady())return;List<String> grants=AdbPolicy.grants(app.getPackageName(),Build.VERSION.SDK_INT);
        for(String g:grants)adb().shell(g,r->{});
        main.postDelayed(this::changed,1500);
    }

    // ---------- Wi-Fi / display through ADB Tools ----------
    void refreshWifi(boolean scan){
        if(wifiBusy||!adbReady())return;
        if(!scan&&System.currentTimeMillis()-wifiAt<20_000)return;
        wifiBusy=true;
        adb().shell(legacyWifi?AdbPolicy.WIFI_STATUS_OLD:AdbPolicy.WIFI_STATUS,status->{
            if(status.ok()&&TvParse.knowsWifi(status.output())){wifi=TvParse.status(status.output());wifiError="";}
            else if(!legacyWifi&&status.ok()){legacyWifi=true;wifiBusy=false;refreshWifi(scan);return;} // "cmd wifi status" not on this TV
            else{wifiError=status.ok()?"TV ini tidak melaporkan status Wi-Fi":status.error();wifiAt=System.currentTimeMillis();wifiBusy=false;changed();return;}
            Runnable results=()->adb().shell(legacyWifi?AdbPolicy.WIFI_RESULTS_OLD:AdbPolicy.WIFI_RESULTS,list->{if(list.ok())networks=TvParse.scan(list.output());wifiAt=System.currentTimeMillis();wifiBusy=false;changed();});
            if(scan&&wifi.enabled()&&!legacyWifi)adb().shell(AdbPolicy.WIFI_SCAN,s->main.postDelayed(results,3500));else results.run();
        });
    }
    void wifiPower(boolean on,Consumer<String> done){run(List.of(AdbPolicy.wifi(on)),e->{done.accept(e);main.postDelayed(()->refreshWifi(true),2500);});}
    void connect(TvParse.Network n,String password,Consumer<String> done){
        String command;try{command=AdbPolicy.wifiConnect(n.ssid(),n.security(),password);}catch(IllegalArgumentException e){done.accept(e.getMessage());return;}
        run(List.of(command),e->{done.accept(e);main.postDelayed(()->refreshWifi(false),4000);main.postDelayed(()->{wifiAt=0;refreshWifi(false);},9000);});
    }
    void bluetoothPower(boolean on,Consumer<String> done){
        run(List.of(AdbPolicy.bluetooth(on,false)),e->{if(e==null){done.accept(null);changed();return;}run(List.of(AdbPolicy.bluetooth(on,true)),e2->{done.accept(e2);changed();});});
    }
    void refreshDensity(){
        if(density!=null||!adbReady())return;
        adb().shell(AdbPolicy.DENSITY,r->{if(r.ok()){int[] d=TvParse.density(r.output());if(d[0]>0){density=d;changed();}}});
    }
    /** 0 smaller, 1 normal, 2 larger. Android redraws every app when this changes. */
    void density(int choice,Consumer<String> done){
        int[] d=density;if(d==null){done.accept("Sambung ADB Tools dahulu");return;}
        String command=choice==1?AdbPolicy.DENSITY_RESET:AdbPolicy.density(Math.round(d[0]*(choice==0?0.88f:1.12f)));
        run(List.of(command),e->{if(e==null){density=null;refreshDensity();}done.accept(e);});
    }
    int densityChoice(){int[] d=density;if(d==null||d[1]==0||d[1]==d[0])return 1;return d[1]<d[0]?0:2;}
}
