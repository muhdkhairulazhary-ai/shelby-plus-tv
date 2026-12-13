package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Phone remote over home Wi-Fi. Off by default. Only private-network clients, only IP-literal
 * Host headers (no DNS rebinding), a 6-digit code shown on the TV for pairing, then a random
 * HttpOnly SameSite=Strict token; every change also needs an X-Shelby header (no cross-site forms).
 */
final class RemoteServer {
    static final int PORT=8642;
    private static RemoteServer instance;
    private final Context app;
    private final LauncherPreferences preferences;
    private final RemoteHttp.Pairing pairing;
    private final ExecutorService workers=Executors.newFixedThreadPool(4);
    private ServerSocket socket;
    private volatile boolean running;
    private volatile String error="";
    private List<AppsCatalog.App> apps=new ArrayList<>();
    private long appsLoaded;
    private final Map<String,byte[]> icons=new HashMap<>();
    private long lastConsent;

    private RemoteServer(Context context){
        app=context.getApplicationContext();preferences=new LauncherPreferences(app);
        pairing=new RemoteHttp.Pairing(new SecureRandom(),preferences.remoteTokens());
    }
    static synchronized RemoteServer get(Context context){if(instance==null)instance=new RemoteServer(context);return instance;}
    /** Start or stop to match the setting. Safe to call often. */
    static void sync(Context context){RemoteServer server=get(context);if(server.preferences.remote())server.start();else server.stop();}

    synchronized void start(){
        if(running)return;
        try{ServerSocket s=new ServerSocket();s.setReuseAddress(true);s.bind(new java.net.InetSocketAddress(PORT),16);socket=s;running=true;error="";}
        catch(IOException e){error="Port "+PORT+" sedang digunakan";return;}
        Thread accept=new Thread(this::acceptLoop,"shelby-remote");accept.setDaemon(true);accept.start();
    }
    synchronized void stop(){running=false;try{if(socket!=null)socket.close();}catch(IOException ignored){}socket=null;}
    boolean running(){return running;}
    String error(){return error;}
    String newCode(){return pairing.newCode(System.currentTimeMillis());}
    int devices(){return pairing.devices();}
    void forgetAll(){pairing.forgetAll();preferences.remoteTokens(pairing.hashes());}

    /** The TV's address on the home network, e.g. http://192.168.1.23:8642, or "" when offline. */
    static String address(Context c){
        try{
            ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);if(cm==null)return "";
            LinkProperties link=cm.getLinkProperties(cm.getActiveNetwork());if(link==null)return "";
            for(LinkAddress a:link.getLinkAddresses()){InetAddress ip=a.getAddress();if(ip instanceof Inet4Address&&!ip.isLoopbackAddress())return "http://"+ip.getHostAddress()+":"+PORT;}
        }catch(RuntimeException ignored){}
        return "";
    }

    private void acceptLoop(){
        while(running){
            try{Socket client=socket.accept();workers.execute(()->handle(client));}
            catch(IOException e){if(!running)return;}
            catch(RuntimeException e){/* pool full or shutting down: drop this connection */}
        }
    }
    private void handle(Socket client){
        try(Socket s=client;InputStream in=s.getInputStream();OutputStream out=s.getOutputStream()){
            s.setSoTimeout(20_000);
            if(!RemoteHttp.lan(s.getInetAddress())){RemoteHttp.respond(out,403,"text/plain",bytes("Hanya rangkaian rumah"),null);return;}
            RemoteHttp.Request r;
            try{r=RemoteHttp.read(in);}catch(IOException e){RemoteHttp.respond(out,400,"text/plain",bytes("Permintaan tidak sah"),null);return;}
            if(!ipHost(r.header("host"))){RemoteHttp.respond(out,403,"text/plain",bytes("Buka menggunakan alamat IP TV"),null);return;}
            if(r.path().endsWith("/upload"))s.setSoTimeout(120_000);
            route(r,out);
        }catch(Exception ignored){}
    }
    /** Host must be an IPv4 literal (optionally :port), which defeats DNS-rebinding pages. */
    static boolean ipHost(String host){return host.matches("(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}(:\\d{1,5})?")||host.matches("localhost(:\\d{1,5})?");}

    private void route(RemoteHttp.Request r,OutputStream out)throws Exception{
        String path=r.path();
        if(r.method().equals("GET")&&(path.equals("/")||path.equals("/index.html"))){page(out);return;}
        // Home-screen app (PWA): manifest and icons, public like the page itself.
        if(r.method().equals("GET")&&(path.equals("/manifest.webmanifest")||path.equals("/icon-180.png")||path.equals("/icon-512.png"))){asset(path.substring(1),out);return;}
        if(r.method().equals("POST")&&path.equals("/api/pair")){pair(r,out);return;}
        boolean authed=pairing.valid(r.cookie("shelby"));
        if(r.method().equals("GET")&&path.equals("/api/state")){json(out,authed?200:401,authed?state():new JSONObject().put("paired",false).put("locked",pairing.locked(System.currentTimeMillis())));return;}
        if(!authed){json(out,401,new JSONObject().put("error","Belum disambung"));return;}
        if(r.method().equals("GET")&&path.equals("/api/icon")){icon(r.param("pkg"),out);return;}
        if(r.method().equals("GET")&&path.equals("/api/screenshot")){String[] st=Screenshots.state();json(out,200,new JSONObject().put("status",st[0]).put("message",st[1]).put("id",st[2]));return;}
        if(r.method().equals("GET")&&path.equals("/api/screenshot/image")){
            java.io.File f=Screenshots.file(app,r.param("id"));if(f==null){json(out,404,new JSONObject().put("error","Tiada gambar"));return;}
            byte[] png;try(InputStream in=new java.io.FileInputStream(f)){png=readAll(in);}
            RemoteHttp.respond(out,200,"image/png",png,List.of("Content-Disposition: inline; filename=\""+f.getName()+"\""));return;}
        if(!r.method().equals("POST")){json(out,405,new JSONObject().put("error","Kaedah tidak dibenarkan"));return;}
        if(!"1".equals(r.header("x-shelby"))){json(out,403,new JSONObject().put("error","Permintaan ditolak"));return;}
        String origin=r.header("origin");if(!origin.isEmpty()&&!origin.equals("http://"+r.header("host"))){json(out,403,new JSONObject().put("error","Asal tidak sah"));return;}
        switch(path){
            case "/api/key":key(new JSONObject(new String(r.bodyBytes(4096),StandardCharsets.UTF_8)).optString("key"),out);return;
            case "/api/launch":{String pkg=new JSONObject(new String(r.bodyBytes(4096),StandardCharsets.UTF_8)).optString("pkg");boolean ok=pkg.matches("[A-Za-z0-9_.]{1,200}")&&AppsCatalog.launch(app,pkg);json(out,ok?200:400,new JSONObject().put("ok",ok));return;}
            case "/api/screenshot":Screenshots.request(app);{String[] st=Screenshots.state();json(out,200,new JSONObject().put("status",st[0]).put("message",st[1]).put("id",st[2]));}return;
            case "/api/azan/test":AzanScheduler.testSoon(app);json(out,200,new JSONObject().put("ok",true));return;
            case "/api/azan/stop":AzanService.stop(app);json(out,200,new JSONObject().put("ok",true));return;
            case "/api/azan/settings":settings(new JSONObject(new String(r.bodyBytes(8192),StandardCharsets.UTF_8)),out);return;
            case "/api/azan/upload":upload(r,out);return;
            case "/api/azan/clear":{String kind=kind(r.param("kind"));if(kind==null){json(out,400,new JSONObject().put("error","Jenis tidak sah"));return;}AzanSound.clear(app,kind);preferences.azanSoundName(kind,"");json(out,200,state());return;}
            case "/api/wallpaper":{String mode=new JSONObject(new String(r.bodyBytes(1024),StandardCharsets.UTF_8)).optString("mode");
                if(!(mode.equals(Wallpapers.AUTO)||mode.equals(Wallpapers.AUTO_MY)||HomeScene.builtIn(mode)||mode.equals(Wallpapers.CUSTOM)||mode.equals(Wallpapers.NONE))||(mode.equals("custom")&&!Wallpapers.customFile(app).isFile()&&preferences.wallpaperUri().isEmpty())){json(out,400,new JSONObject().put("error","Pilihan tidak sah"));return;}
                preferences.wallpaperMode(mode);Wallpapers.version++;json(out,200,state());return;}
            case "/api/wallpaper/upload":{
                if(r.length()<=0||r.length()>15L*1024*1024){json(out,413,new JSONObject().put("error","Gambar mesti di bawah 15 MB"));return;}
                try{Wallpapers.saveCustom(app,r.body(),15L*1024*1024);}catch(IOException e){json(out,400,new JSONObject().put("error",e.getMessage()==null?"Gambar tidak dapat disimpan":e.getMessage()));return;}
                json(out,200,state());return;}
            case "/api/input/request":{ // Ask on the TV (once, answered with the real remote) to allow arrows, OK and typing.
                if(preferences.phoneKeyboard()){json(out,200,new JSONObject().put("ok",true).put("keyboard",true));return;}
                long now=System.currentTimeMillis();if(now-lastConsent<15_000){json(out,200,new JSONObject().put("ok",true).put("asked",true));return;}lastConsent=now;
                try{app.startActivity(new android.content.Intent(app,RemoteConsentActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException e){json(out,500,new JSONObject().put("error","TV tidak dapat bertanya. Hidupkan di Tetapan → Remote telefon."));return;}
                json(out,200,new JSONObject().put("ok",true).put("asked",true));return;}
            case "/api/input":{ // Phone keyboard & D-pad: text or one named key, only when allowed on the TV.
                if(!preferences.phoneKeyboard()){json(out,403,new JSONObject().put("error","Hidupkan \"Papan kekunci & D-pad telefon\" di TV (Tetapan → Remote telefon)"));return;}
                JSONObject body=new JSONObject(new String(r.bodyBytes(2048),StandardCharsets.UTF_8));String command;
                try{command=body.has("text")?AdbPolicy.inputText(body.optString("text")):AdbPolicy.inputKey(body.optString("key"));}
                catch(IllegalArgumentException e){json(out,400,new JSONObject().put("error",e.getMessage()));return;}
                AdbTools tools=AdbTools.get(app);
                if(!tools.connected()){java.util.concurrent.CountDownLatch c=new java.util.concurrent.CountDownLatch(1);tools.connect(err->c.countDown());c.await(30,java.util.concurrent.TimeUnit.SECONDS);
                    if(!tools.connected()){json(out,503,new JSONObject().put("error","ADB TV belum bersambung. Buka Tetapan → ADB Tools di TV."));return;}}
                java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);String[] error=new String[1];
                tools.shell(command,res->{error[0]=res.ok()?AdbPolicy.outcome(res.output()):res.error();done.countDown();});
                if(!done.await(15,java.util.concurrent.TimeUnit.SECONDS)){json(out,504,new JSONObject().put("error","TV lambat menjawab"));return;}
                if(error[0]!=null&&!error[0].isEmpty()){json(out,400,new JSONObject().put("error",error[0]));return;}
                json(out,200,new JSONObject().put("ok",true));return;}
            case "/api/adb/pair":{ // Only while the TV itself has opened a pairing window (ADB Tools stay TV-only).
                AdbTools tools=AdbTools.get(app);if(!tools.pairingOpen()){json(out,403,new JSONObject().put("error","Buka \"Pasangkan Wireless debugging\" di TV dahulu"));return;}
                String code=new JSONObject(new String(r.bodyBytes(256),StandardCharsets.UTF_8)).optString("code").trim();
                java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);String[] result=new String[1];
                tools.pair(code,error->{result[0]=error;done.countDown();});done.await(25,java.util.concurrent.TimeUnit.SECONDS);
                if(done.getCount()>0){json(out,504,new JSONObject().put("error","Masa tamat. Cuba lagi."));return;}
                if(result[0]!=null){json(out,400,new JSONObject().put("error",result[0]));return;}
                json(out,200,state().put("adbMessage","TV dipasangkan. Kembali ke TV dan tekan Sambung."));return;}
                        case "/api/zone":{String code=new JSONObject(new String(r.bodyBytes(1024),StandardCharsets.UTF_8)).optString("code").trim().toUpperCase(java.util.Locale.ROOT);
                if(!code.matches("[A-Z]{3}[0-9]{2}")){json(out,400,new JSONObject().put("error","Kod zon tidak sah"));return;}
                Prayers.setZone(app,code,()->AzanScheduler.schedule(app));json(out,200,new JSONObject().put("ok",true));return;}
            default:json(out,404,new JSONObject().put("error","Tiada"));
        }
    }
    private void pair(RemoteHttp.Request r,OutputStream out)throws Exception{
        String code=new JSONObject(new String(r.bodyBytes(512),StandardCharsets.UTF_8)).optString("code");
        String token=pairing.pair(code,System.currentTimeMillis());
        if(token==null){json(out,pairing.locked(System.currentTimeMillis())?429:401,new JSONObject().put("error",pairing.locked(System.currentTimeMillis())?"Terlalu banyak cubaan. Tunggu 5 minit, kemudian buka semula kod di TV.":"Kod salah atau tamat. Lihat kod terkini di TV."));return;}
        preferences.remoteTokens(pairing.hashes());
        byte[] body=new JSONObject().put("ok",true).toString().getBytes(StandardCharsets.UTF_8);
        RemoteHttp.respond(out,200,"application/json; charset=utf-8",body,List.of("Set-Cookie: shelby="+token+"; Path=/; Max-Age=31536000; HttpOnly; SameSite=Strict"));
    }
    private void key(String key,OutputStream out)throws Exception{
        AudioManager audio=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);boolean ok=true;
        switch(key){
            case "home":try{app.startActivity(new Intent(app,MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));}catch(RuntimeException e){ok=false;}break;
            case "vol_up":if(audio!=null)audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_RAISE,AudioManager.FLAG_SHOW_UI);break;
            case "vol_down":if(audio!=null)audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);break;
            case "mute":if(audio!=null)audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_TOGGLE_MUTE,AudioManager.FLAG_SHOW_UI);break;
            default:ok=false;
        }
        json(out,ok?200:400,new JSONObject().put("ok",ok));
    }
    private void settings(JSONObject body,OutputStream out)throws Exception{
        if(body.has("enabled")){preferences.azan(body.getBoolean("enabled"));if(!preferences.azan())AzanService.stop(app);}
        if(body.has("volume")){int v=body.getInt("volume");if(v==40||v==60||v==80||v==100)preferences.azanVolume(v);}
        if(body.has("reminder")){int m=body.getInt("reminder");if(m==0||m==5||m==10||m==15)preferences.reminderMinutes(m);}
                if(body.has("prayers")){JSONArray a=body.getJSONArray("prayers");Set<String> keys=new LinkedHashSet<>();List<String> valid=Arrays.asList(PrayerTimes.KEYS);for(int i=0;i<a.length();i++)if(valid.contains(a.getString(i)))keys.add(a.getString(i));preferences.azanPrayers(keys);}
        AzanScheduler.schedule(app);json(out,200,state());
    }
    private void upload(RemoteHttp.Request r,OutputStream out)throws Exception{
        String kind=kind(r.param("kind"));
        if(kind==null){json(out,400,new JSONObject().put("error","Jenis tidak sah"));return;}
        if(r.length()<=0||r.length()>AzanSound.MAX_UPLOAD){json(out,413,new JSONObject().put("error","Fail mesti di bawah 40 MB"));return;}
        try{AzanSound.copy(app,r.body(),kind);AzanEnvelope.prepare(app,kind);}catch(IOException e){json(out,400,new JSONObject().put("error",e.getMessage()==null?"Fail tidak dapat disimpan":e.getMessage()));return;}
        String name=r.param("name").replaceAll("[\\p{Cntrl}]","").replaceAll("\\.[A-Za-z0-9]{2,4}$","");
        preferences.azanSoundName(kind,name.substring(0,Math.min(80,name.length())));
        json(out,200,state());
    }
    private static String kind(String value){return AzanSound.FAJR.equals(value)?AzanSound.FAJR:AzanSound.DEFAULT.equals(value)?AzanSound.DEFAULT:null;}

    private JSONObject state()throws Exception{
        Prayers.Snapshot s=Prayers.snapshot(app);AzanService.Playing playing=AzanService.current();
        JSONObject azan=new JSONObject().put("enabled",preferences.azan()).put("volume",preferences.azanVolume()).put("prayers",new JSONArray(preferences.azanPrayers()))
            .put("sound",sound(AzanSound.DEFAULT,AzanSound.ASSET_DEFAULT)).put("fajr",sound(AzanSound.FAJR,AzanSound.ASSET_FAJR))
            .put("playing",playing==null?JSONObject.NULL:playing.label());
        JSONArray prayers=new JSONArray();if(s.times()!=null)for(Prayers.Time t:s.times())prayers.put(new JSONObject().put("key",t.key()).put("label",t.label()).put("time",t.display()).put("at",t.epochMillis()));
        JSONArray appList=new JSONArray();for(AppsCatalog.App a:apps())appList.put(new JSONObject().put("pkg",a.pkg()).put("name",a.name()));
        JSONArray states=new JSONArray();
        for(MalaysiaZones.State st:MalaysiaZones.STATES){JSONArray zones=new JSONArray();for(MalaysiaZones.Zone z:st.zones())zones.put(new JSONObject().put("code",z.code()).put("areas",z.areas()));states.put(new JSONObject().put("name",st.name()).put("zones",zones));}
        return new JSONObject().put("paired",true).put("now",System.currentTimeMillis()).put("zone",s.zone()).put("error",s.error())
            .put("next",new JSONObject().put("label",s.nextLabel()).put("at",s.nextEpochMillis())).put("prayers",prayers).put("hijri",s.hijriLabel())
            .put("azan",azan).put("apps",appList).put("states",states)
            .put("wallpaper",new JSONObject().put("mode",preferences.wallpaperMode()).put("custom",Wallpapers.customFile(app).isFile()||!preferences.wallpaperUri().isEmpty()))
            .put("reminder",preferences.reminderMinutes()).put("adbPairing",AdbTools.get(app).pairingOpen()).put("keyboard",preferences.phoneKeyboard());
    }
    private JSONObject sound(String kind,String asset)throws Exception{
        boolean picked=AzanSound.has(app,kind);
        return new JSONObject().put("custom",picked).put("name",picked?preferences.azanSoundName(kind):"").put("bundled",AzanSound.hasAsset(app,asset))
            .put("seconds",picked?AzanSound.durationMs(AzanSound.file(app,kind))/1000:0);
    }
    private synchronized List<AppsCatalog.App> apps(){
        long now=System.currentTimeMillis();
        if(now-appsLoaded>60_000||apps.isEmpty()){List<AppsCatalog.App> all=AppsCatalog.load(app);apps=AppsCatalog.dock(all,preferences.pins(),preferences.hasPins());appsLoaded=now;icons.clear();}
        return apps;
    }
    private void icon(String pkg,OutputStream out)throws IOException{
        byte[] png;
        synchronized(this){
            png=icons.get(pkg);
            if(png==null)for(AppsCatalog.App a:apps())if(a.pkg().equals(pkg)&&a.icon()!=null){ByteArrayOutputStream b=new ByteArrayOutputStream();a.icon().compress(Bitmap.CompressFormat.PNG,100,b);png=b.toByteArray();icons.put(pkg,png);}
        }
        if(png==null){RemoteHttp.respond(out,404,"text/plain",bytes(""),null);return;}
        RemoteHttp.respond(out,200,"image/png",png,null);
    }
    private void asset(String name,OutputStream out)throws IOException{
        byte[] data;try(InputStream in=app.getAssets().open("remote/"+name)){data=readAll(in);}
        RemoteHttp.respond(out,200,name.endsWith(".png")?"image/png":"application/manifest+json",data,List.of("Cache-Control: max-age=86400"));
    }
    private void page(OutputStream out)throws IOException{
        byte[] html;try(InputStream in=app.getAssets().open("remote/index.html")){html=readAll(in);}
        RemoteHttp.respond(out,200,"text/html; charset=utf-8",html,List.of("Content-Security-Policy: default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src 'self' data: blob:; connect-src 'self'; manifest-src 'self'; form-action 'none'; frame-ancestors 'none'"));
    }
    private static void json(OutputStream out,int status,JSONObject body)throws IOException{RemoteHttp.respond(out,status,"application/json; charset=utf-8",body.toString().getBytes(StandardCharsets.UTF_8),null);}
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static byte[] readAll(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);return b.toByteArray();}
}
