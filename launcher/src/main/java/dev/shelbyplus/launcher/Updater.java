package dev.shelbyplus.launcher;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Checks this repository's latest GitHub release once a day. An update installs only after the
 * downloaded APK matches the SHA-256 published with the release AND carries the same signing
 * certificate as the installed launcher; Android still asks the user to confirm.
 */
final class Updater {
    static final String REPO="muhdkhairulazhary-ai/shelby-plus-tv";
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static volatile boolean busy;
    private Updater(){}

    private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences("updater",Context.MODE_PRIVATE);}
    static long installedCode(Context c){try{PackageInfo i=c.getPackageManager().getPackageInfo(c.getPackageName(),0);return Build.VERSION.SDK_INT>=28?i.getLongVersionCode():i.versionCode;}catch(Exception e){return 0;}}
    /** A newer release found by the last check, or null. */
    static ReleaseInfo.Release available(Context c){
        SharedPreferences p=prefs(c);long code=p.getLong("code",0);
        if(code<=installedCode(c))return null;
        return new ReleaseInfo.Release(p.getString("version",""),code,p.getString("url",""),p.getString("sha",""),p.getLong("size",0));
    }
    static long lastCheck(Context c){return prefs(c).getLong("checked",0);}

    /** Daily, quiet. {@code done} runs on the main thread with an error message or null. */
    static void check(Context c,boolean force,Consumer<String> done){
        long now=System.currentTimeMillis();
        if(busy||(!force&&now-lastCheck(c)<20*3_600_000L))return;
        busy=true;Context app=c.getApplicationContext();
        IO.execute(()->{
            String error=null;
            try{
                JSONObject json=new JSONObject(new String(get("https://api.github.com/repos/"+REPO+"/releases/latest",256*1024,"application/vnd.github+json"),StandardCharsets.UTF_8));
                ReleaseInfo.Release r=ReleaseInfo.parse(json);
                SharedPreferences.Editor e=prefs(app).edit().putLong("checked",System.currentTimeMillis());
                if(r!=null)e.putString("version",r.version()).putLong("code",r.code()).putString("url",r.url()).putString("sha",r.sha256()).putLong("size",r.size());
                e.apply();
            }catch(Exception ex){error="Tidak dapat menyemak kemas kini";prefs(app).edit().putLong("checked",System.currentTimeMillis()).apply();}
            finally{busy=false;}
            String message=error;if(done!=null)MAIN.post(()->done.accept(message));
        });
    }
    /** Download, verify, then hand the APK to Android's installer (which shows its own confirmation). */
    static void install(Context c,ReleaseInfo.Release r,Consumer<String> status){
        if(busy)return;
        if(Build.VERSION.SDK_INT>=26&&!c.getPackageManager().canRequestPackageInstalls()){
            status.accept("Benarkan Shelby+ memasang aplikasi, kemudian tekan Kemas kini sekali lagi.");
            try{c.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
            catch(RuntimeException e){status.accept("Tetapan pemasangan tidak tersedia pada TV ini.");}
            return;
        }
        busy=true;Context app=c.getApplicationContext();status.accept("Memuat turun Shelby+ "+r.version()+"…");
        IO.execute(()->{
            String result;
            try{
                File apk=new File(app.getCacheDir(),"update.apk");
                byte[] digest=download(r.url(),apk);
                if(!MessageDigest.isEqual(digest,hex(r.sha256())))throw new IOException("Fail kemas kini rosak (SHA-256 tidak sepadan)");
                verifySignature(app,apk,r.code());
                commit(app,apk);
                result=null;
            }catch(Exception e){result=e.getMessage()==null?"Kemas kini gagal":e.getMessage();}
            finally{busy=false;}
            String message=result;MAIN.post(()->status.accept(message==null?"Sahkan pemasangan pada skrin TV.":message));
        });
    }
    private static void verifySignature(Context c,File apk,long expectedCode)throws Exception{
        PackageManager pm=c.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo archive=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags),installed=pm.getPackageInfo(c.getPackageName(),flags);
        if(archive==null||!c.getPackageName().equals(archive.packageName))throw new IOException("Fail kemas kini bukan Shelby+");
        long code=Build.VERSION.SDK_INT>=28?archive.getLongVersionCode():archive.versionCode;
        if(code!=expectedCode||code<=installedCode(c))throw new IOException("Versi kemas kini tidak sah");
        if(!Arrays.equals(signatures(archive),signatures(installed)))throw new IOException("Tandatangan kemas kini tidak sepadan; dibatalkan");
    }
    @SuppressWarnings("deprecation")
    private static byte[] signatures(PackageInfo info)throws Exception{
        Signature[] sigs=Build.VERSION.SDK_INT>=28&&info.signingInfo!=null?info.signingInfo.getApkContentsSigners():info.signatures;
        if(sigs==null||sigs.length==0)throw new IOException("Tiada tandatangan");
        MessageDigest md=MessageDigest.getInstance("SHA-256");for(Signature s:sigs)md.update(s.toByteArray());return md.digest();
    }
    private static void commit(Context c,File apk)throws IOException{
        PackageInstaller installer=c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        int id=installer.createSession(params);
        try(PackageInstaller.Session session=installer.openSession(id)){
            try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("shelby.apk",0,apk.length())){byte[] b=new byte[64*1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);session.fsync(out);}
            Intent callback=new Intent(c,UpdateReceiver.class).setAction(UpdateReceiver.ACTION);
            int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
            session.commit(PendingIntent.getBroadcast(c,51,callback,flags).getIntentSender());
        }
    }
    private static byte[] download(String address,File target)throws Exception{
        String url=address;
        for(int hop=0;hop<5;hop++){
            URL u=new URL(url);String host=u.getHost();
            boolean allowed="https".equals(u.getProtocol())&&(host.equals("github.com")||host.endsWith(".githubusercontent.com"));
            if(!allowed)throw new IOException("Sumber kemas kini tidak dibenarkan");
            HttpURLConnection connection=(HttpURLConnection)u.openConnection();
            connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10_000);connection.setReadTimeout(20_000);
            connection.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.5 (updater)");
            try{
                int code=connection.getResponseCode();
                if(code>=300&&code<400){String next=connection.getHeaderField("Location");if(next==null)throw new IOException("Pautan kemas kini rosak");url=new URL(u,next).toString();continue;}
                if(code!=200)throw new IOException("Muat turun gagal ("+code+")");
                MessageDigest md=MessageDigest.getInstance("SHA-256");long total=0;
                try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(target)){byte[] b=new byte[64*1024];int n;
                    while((n=in.read(b))!=-1){total+=n;if(total>60L*1024*1024)throw new IOException("Fail terlalu besar");md.update(b,0,n);out.write(b,0,n);}}
                return md.digest();
            }finally{connection.disconnect();}
        }
        throw new IOException("Terlalu banyak lencongan");
    }
    private static byte[] get(String address,int max,String accept)throws Exception{
        HttpURLConnection connection=(HttpURLConnection)new URL(address).openConnection();
        connection.setConnectTimeout(8_000);connection.setReadTimeout(8_000);connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.5 (updater)");connection.setRequestProperty("Accept",accept);
        try{
            if(connection.getResponseCode()!=200)throw new IOException("HTTP "+connection.getResponseCode());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>max)throw new IOException("Terlalu besar");}}
            return out.toByteArray();
        }finally{connection.disconnect();}
    }
    private static byte[] hex(String s){byte[] out=new byte[s.length()/2];for(int i=0;i<out.length;i++)out[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return out;}
}
