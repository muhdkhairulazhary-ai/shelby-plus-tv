package dev.shelbyplus.tv;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

public final class PanelService extends Service {
    static final int PORT=8765;
    private static volatile PanelService current;
    static volatile String error="";
    private ServerSocket server;
    private ThreadPoolExecutor workers;
    private static final Pairing pairing=new Pairing();
    static boolean running(){return current!=null&&current.server!=null&&!current.server.isClosed();}
    static void start(Context c){c.startForegroundService(new Intent(c,PanelService.class));}
    static synchronized String newCode(){return pairing.issue(SystemClock.elapsedRealtime());}
    static synchronized void revokeCode(){pairing.revoke();}
    private static synchronized String pair(Store store,String supplied){
        if(!store.hasPin()||!pairing.accept(supplied,SystemClock.elapsedRealtime()))throw new IllegalArgumentException("Kod salah / luput, atau terlalu banyak cubaan. Tunggu 60 saat dan semak TV.");
        return store.pairToken();
    }
    static String address(){
        try{
            List<NetworkInterface> interfaces=Collections.list(NetworkInterface.getNetworkInterfaces());
            interfaces.sort(Comparator.comparing(n->n.getName().startsWith("wlan")?"0":n.getName().startsWith("eth")?"1":"2"));
            for(NetworkInterface n:interfaces)if(n.isUp()&&!n.isLoopback()&&!n.getName().startsWith("tun"))for(InetAddress a:Collections.list(n.getInetAddresses()))if(a instanceof Inet4Address&&a.isSiteLocalAddress())return "http://"+a.getHostAddress()+":"+PORT;
        }catch(Exception ignored){}return "IP Wi-Fi belum tersedia";
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();current=this;
        NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("panel","Panel ibu bapa",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        startForeground(1,new Notification.Builder(this,"panel").setSmallIcon(R.drawable.icon).setContentTitle("Panel Wi-Fi Shelby+ TV aktif").setContentText("Hentikan dari skrin Ibu bapa pada TV").setContentIntent(open).setOngoing(true).build());
        workers=new ThreadPoolExecutor(2,4,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(12));
        new Thread(()->{
            try{
                server=new ServerSocket();server.setReuseAddress(true);server.bind(new InetSocketAddress("0.0.0.0",PORT));error="";
                while(!server.isClosed()){
                    Socket socket=server.accept();
                    try{workers.execute(()->handle(socket));}catch(RejectedExecutionException e){socket.close();}
                }
            }catch(IOException e){if(current==this){error="Panel tidak dapat dimulakan: "+e.getMessage();stopSelf();}}
        },"shelby-http").start();
    }
    @Override public int onStartCommand(Intent i,int flags,int id){if(!Store.get(this).flag("panelEnabled")){stopSelf();return START_NOT_STICKY;}return START_STICKY;}
    private void json(OutputStream out,int status,JSONObject json)throws IOException{Http.write(out,status,"application/json; charset=utf-8",json.toString().getBytes(StandardCharsets.UTF_8));}
    private void handle(Socket socket){
        try(socket){
            socket.setSoTimeout(15000);InetAddress remote=socket.getInetAddress();if(!remote.isLoopbackAddress()&&!remote.isSiteLocalAddress())return;
            InputStream in=socket.getInputStream();OutputStream out=socket.getOutputStream();
            try{
                Http.Request r=Http.read(in);String host=socket.getLocalAddress().getHostAddress()+":"+PORT;
                if(!Http.origin(r,host)){json(out,403,Store.object("error","Origin tidak dibenarkan"));return;}
                if(r.method().equals("GET")&&Arrays.asList("/","/app.js","/style.css").contains(r.path())){
                    String file=r.path().equals("/")?"index.html":r.path().substring(1);try(InputStream asset=getAssets().open(file)){
                        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] chunk=new byte[4096];int count;while((count=asset.read(chunk))!=-1)bytes.write(chunk,0,count);
                        Http.write(out,200,file.endsWith("js")?"application/javascript; charset=utf-8":file.endsWith("css")?"text/css; charset=utf-8":"text/html; charset=utf-8",bytes.toByteArray());
                    }return;
                }
                Store store=Store.get(this);
                if(r.path().equals("/api/pair")&&r.method().equals("POST")){
                    if(r.body().length>1024)throw new IllegalArgumentException("Permintaan terlalu besar");
                    JSONObject j=new JSONObject(new String(r.body(),StandardCharsets.UTF_8));json(out,200,Store.object("token",pair(store,j.optString("code"))));return;
                }
                String auth=r.headers().getOrDefault("authorization","");
                if(!auth.startsWith("Bearer ")||!store.token(auth.substring(7))){json(out,401,Store.object("error","Padankan iPhone melalui kod pada TV"));return;}
                if(r.method().equals("GET")&&r.path().equals("/api/state")){json(out,200,store.state());return;}
                if(!r.method().equals("POST")){json(out,404,Store.object("error","Tidak ditemui"));return;}
                if(r.path().equals("/api/audio")){audio(r.body());json(out,200,Store.object("ok",true));return;}
                if(r.body().length>16384)throw new IllegalArgumentException("Permintaan terlalu besar");
                JSONObject j=new JSONObject(new String(r.body(),StandardCharsets.UTF_8));
                switch(r.path()){
                    case "/api/config":store.configure(j);break;
                    case "/api/prayer":
                        if(j.has("zone"))Prayer.refresh(this,j.getString("zone").trim().toUpperCase(Locale.ROOT));
                        if(j.has("enabled")){if(j.getBoolean("enabled")&&!new File(getFilesDir(),"azan.audio").isFile())throw new IllegalArgumentException("Muat naik audio azan dahulu");store.set("azanEnabled",j.getBoolean("enabled"));Prayer.schedule(this);}break;
                    case "/api/azan-test":if(!new File(getFilesDir(),"azan.audio").isFile())throw new IllegalArgumentException("Muat naik audio azan dahulu");startForegroundService(new Intent(this,AzanService.class).putExtra("name","Ujian audio azan"));break;
                    case "/api/azan-stop":stopService(new Intent(this,AzanService.class));break;
                    case "/api/message":{
                        if(MonitorService.current==null)throw new IllegalArgumentException("Hidupkan Accessibility di TV untuk memaparkan mesej");
                        String text=j.getString("text");String id=store.message(text);
                        MonitorService.display(this,new Intent(this,MessageActivity.class).putExtra("text",text).putExtra("id",id));break;
                    }
                    case "/api/remote":remote(j);break;
                    default:json(out,404,Store.object("error","Tidak ditemui"));return;
                }
                json(out,200,Store.object("ok",true));
            }catch(Exception e){json(out,400,Store.object("error",e.getMessage()==null?"Permintaan gagal":e.getMessage()));}
        }catch(IOException ignored){}
    }
    private synchronized void audio(byte[] data)throws Exception{
        if(data.length<100||data.length>Http.MAX_BODY)throw new IllegalArgumentException("Audio mestilah kurang 5 MB");
        File pending=new File(getCacheDir(),"upload-audio");Files.write(pending.toPath(),data);
        MediaMetadataRetriever metadata=new MediaMetadataRetriever();
        try{
            metadata.setDataSource(pending.getAbsolutePath());long duration=Long.parseLong(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if(!"yes".equals(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))||duration<1000||duration>600000)throw new IllegalArgumentException("Pilih audio sah berdurasi 1 saat hingga 10 minit");
            Files.move(pending.toPath(),new File(getFilesDir(),"azan.audio").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }finally{metadata.release();pending.delete();}
    }
    private void remote(JSONObject j)throws Exception{
        String action=j.getString("action");AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        if(action.equals("volumeUp")||action.equals("volumeDown")){audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,action.equals("volumeUp")?AudioManager.ADJUST_RAISE:AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);return;}
        MonitorService monitor=MonitorService.current;if(monitor==null)throw new IllegalArgumentException("Accessibility belum aktif di TV");
        switch(action){
            case "home":MonitorService.display(this,new Intent(this,MainActivity.class));break;
            case "back":if(!monitor.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK))throw new IllegalArgumentException("Back tidak disokong firmware");break;
            case "sleep":if(!monitor.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN))throw new IllegalArgumentException("Sleep tidak disokong firmware");break;
            case "launch":String pkg=j.getString("package");if(!Apps.contains(this,pkg))throw new IllegalArgumentException("Aplikasi tidak ditemui");MonitorService.display(this,new Intent(this,GateActivity.class).putExtra("package",pkg));break;
            default:throw new IllegalArgumentException("Kawalan tidak disokong");
        }
    }
    @Override public void onDestroy(){if(current==this)current=null;revokeCode();try{if(server!=null)server.close();}catch(IOException ignored){}if(workers!=null)workers.shutdownNow();super.onDestroy();}
}
