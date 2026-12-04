package dev.shelbyplus.launcher;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbPairingRequiredException;
import io.github.muntashirakon.adb.AdbStream;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Date;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * ADB Tools: Shelby+ connects to this TV's own adbd, like AirAPK does, either through "network
 * debugging" (port 5555; the TV asks once to allow Shelby+) or Android 11+ "Wireless debugging"
 * (paired once with a 6-digit code). Only the fixed commands in {@link AdbPolicy} are ever run,
 * and only from the TV's own settings screen.
 */
final class AdbTools {
    private static AdbTools instance;
    static synchronized AdbTools get(Context c){if(instance==null)instance=new AdbTools(c.getApplicationContext());return instance;}

    private final Context app;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private Manager manager;
    private volatile String via="";
    private volatile long pairingUntil;
    private volatile String pairingResult="";

    private AdbTools(Context app){this.app=app;}

    boolean connected(){try{return manager!=null&&manager.isConnected();}catch(RuntimeException e){return false;}}
    String status(){return connected()?"Bersambung  ·  "+via:"Belum bersambung";}

    /** A short window, opened on the TV, during which the phone remote may send the pairing code. */
    void openPairing(){pairingUntil=System.currentTimeMillis()+5*60_000L;pairingResult="";}
    boolean pairingOpen(){return System.currentTimeMillis()<pairingUntil;}
    String pairingResult(){return pairingResult;}

    private synchronized Manager manager()throws Exception{
        if(manager==null){
            // Conscrypt brings TLS 1.3 (needed for Wireless debugging) on every Android version.
            try{if(Security.getProvider("Conscrypt")==null)Security.insertProviderAt((java.security.Provider)Class.forName("org.conscrypt.OpenSSLProvider").getDeclaredConstructor().newInstance(),1);}catch(Throwable ignored){}
            manager=new Manager(app);
        }
        return manager;
    }

    /** Try network debugging on this TV (127.0.0.1:5555), then Wireless debugging found by mDNS. */
    void connect(Consumer<String> done){
        io.execute(()->{String error=null;
            try{
                Manager m=manager();
                if(!m.isConnected()){
                    boolean ok=false;String legacy="",tls="";
                    try{m.setTimeout(45,TimeUnit.SECONDS);ok=m.connect("127.0.0.1",5555);if(ok)via="Network debugging (5555)";else if(!m.isConnected())legacy="sambungan ditutup oleh TV (kebenaran belum diberi?)";}
                    catch(Exception e){legacy=reason(e);}
                    if(!ok&&Build.VERSION.SDK_INT>=30){
                        try{InetAddress[] host=new InetAddress[1];int port=discover(AdbMdns.SERVICE_TYPE_TLS_CONNECT,6000,host);
                            if(port>0){m.setTimeout(20,TimeUnit.SECONDS);ok=m.connect(host[0].getHostAddress(),port);if(ok)via="Wireless debugging";}}
                        catch(AdbPairingRequiredException e){tls="Wireless debugging perlu dipasangkan dahulu";}
                        catch(Exception e){tls=reason(e);}
                    }
                    if(!ok&&!m.isConnected())error=!tls.isEmpty()?tls:"Tidak dapat bersambung. Hidupkan Network debugging / Wireless debugging dalam Pilihan pembangun, kemudian cuba lagi."+(legacy.isEmpty()?"":"\n\n(5555: "+legacy+")");
                }
            }catch(Throwable e){error=reason(e);}
            String result=error;main.post(()->done.accept(result));
        });
    }
    /** Pair with Wireless debugging using the code the TV shows (sent from the phone remote). */
    void pair(String code,Consumer<String> done){
        if(!pairingOpen()){done.accept("Buka \"Pasangkan Wireless debugging\" di TV dahulu");return;}
        if(code==null||!code.matches("[0-9]{6}")){done.accept("Kod mesti 6 digit");return;}
        io.execute(()->{String error=null;
            try{
                InetAddress[] host=new InetAddress[1];int port=discover(AdbMdns.SERVICE_TYPE_TLS_PAIRING,10000,host);
                if(port<=0)error="Skrin \"Pasangkan dengan kod\" tidak ditemui. Pastikan ia masih terbuka di TV.";
                else{manager().pair(host[0].getHostAddress(),port,code);pairingUntil=0;}
            }catch(Throwable e){error="Pasangan gagal: "+reason(e);}
            pairingResult=error==null?"Berjaya dipasangkan":error;
            String result=error;main.post(()->done.accept(result));
        });
    }
    void disconnect(){io.execute(()->{try{if(manager!=null)manager.disconnect();}catch(Exception ignored){}via="";});}

    /** Run one of AdbPolicy's fixed shell commands; delivers its output (or an error) on the main thread. */
    void shell(String command,Consumer<Result> done){
        io.execute(()->{Result r;
            try{if(!connected())throw new IllegalStateException("Belum bersambung");r=new Result(read(manager.openStream("shell:"+command),512*1024),null);}
            catch(Throwable e){r=new Result("",reason(e));}
            Result out=r;main.post(()->done.accept(out));
        });
    }
    /** Install an APK by streaming it to "cmd package install" (no file needs to be readable by the shell). */
    void install(InputStream apk,long size,Consumer<Result> done){
        io.execute(()->{Result r;
            try(InputStream in=apk){
                if(!connected())throw new IllegalStateException("Belum bersambung");
                AdbStream s=manager.openStream(AdbPolicy.install(size));
                try(OutputStream o=s.openOutputStream()){byte[] b=new byte[64*1024];long left=size;int n;while(left>0&&(n=in.read(b,0,(int)Math.min(b.length,left)))>0){o.write(b,0,n);left-=n;}o.flush();
                    if(left>0)throw new java.io.IOException("Fail APK terpotong");}
                r=new Result(read(s,64*1024),null);
            }catch(Throwable e){r=new Result("",reason(e));}
            Result out=r;main.post(()->done.accept(out));
        });
    }
    record Result(String output,String error) { boolean ok(){return error==null;} }

    private final java.util.concurrent.ScheduledExecutorService watchdog=Executors.newSingleThreadScheduledExecutor();
    /**
     * Reads a command's output until the TV closes the stream. libadb reports the end of a stream as
     * an IOException ("Stream closed.") rather than -1, so a closed stream is the normal end here.
     * A watchdog closes streams that hang, so one stuck command never blocks the others.
     */
    private String read(AdbStream s,int limit)throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();java.util.concurrent.atomic.AtomicBoolean timedOut=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.ScheduledFuture<?> guard=watchdog.schedule(()->{timedOut.set(true);try{s.close();}catch(Exception ignored){}},25,TimeUnit.SECONDS);
        try(InputStream in=s.openInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(b.size()+n>limit)break;b.write(buf,0,n);}}
        catch(java.io.IOException e){if(!s.isClosed())throw e;}
        finally{guard.cancel(false);try{s.close();}catch(Exception ignored){}}
        if(timedOut.get()&&b.size()==0)throw new java.io.IOException("Tiada jawapan daripada TV");
        return b.toString(StandardCharsets.UTF_8.name());
    }
    private int discover(String type,long timeout,InetAddress[] host)throws InterruptedException{
        AtomicInteger port=new AtomicInteger(-1);AtomicReference<InetAddress> address=new AtomicReference<>();CountDownLatch found=new CountDownLatch(1);
        AdbMdns mdns=new AdbMdns(app,type,(a,p)->{if(a!=null&&p>0){address.set(a);port.set(p);found.countDown();}});
        mdns.start();
        try{found.await(timeout,TimeUnit.MILLISECONDS);}finally{mdns.stop();}
        host[0]=address.get();return host[0]==null?-1:port.get();
    }
    private static String reason(Throwable e){
        String m=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
        if(m.contains("ECONNREFUSED")||m.contains("refused"))return "Port ADB ditutup. Hidupkan debugging dalam Pilihan pembangun.";
        if(e instanceof InterruptedException||m.contains("timed out")||m.contains("Timed out"))return "Tiada jawapan. Jika TV bertanya \"Benarkan penyahpepijatan?\", pilih Sentiasa benarkan dan cuba lagi.";
        return m.length()>140?m.substring(0,140)+"…":m;
    }

    /** Shelby+'s own ADB key: RSA-2048 with a self-signed certificate, kept in private app storage. */
    private static final class Manager extends AbsAdbConnectionManager {
        private final PrivateKey key;private final Certificate cert;
        Manager(Context c)throws Exception{
            setApi(Build.VERSION.SDK_INT);
            File dir=new File(c.getFilesDir(),"adb");File keyFile=new File(dir,"adbkey.pk8"),certFile=new File(dir,"adbkey.der");
            PrivateKey k=null;Certificate x=null;
            if(keyFile.isFile()&&certFile.isFile())try{
                k=KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(keyFile.toPath())));
                try(InputStream in=new java.io.FileInputStream(certFile)){x=CertificateFactory.getInstance("X.509").generateCertificate(in);}
            }catch(Exception e){k=null;x=null;}
            if(k==null||x==null){
                KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048,new SecureRandom());KeyPair pair=g.generateKeyPair();
                org.bouncycastle.asn1.x500.X500Name name=new org.bouncycastle.asn1.x500.X500Name("CN=Shelby Plus Launcher"); // "+" is special in X.500 names
                Date from=new Date(System.currentTimeMillis()-86_400_000L),to=new Date(System.currentTimeMillis()+30L*365*86_400_000L);
                org.bouncycastle.cert.X509v3CertificateBuilder b=new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(name,new BigInteger(64,new SecureRandom()),from,to,name,pair.getPublic());
                org.bouncycastle.operator.ContentSigner signer=new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate());
                X509Certificate made=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new java.io.ByteArrayInputStream(b.build(signer).getEncoded()));
                if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("Storan kunci tidak tersedia");
                try(FileOutputStream o=new FileOutputStream(keyFile)){o.write(pair.getPrivate().getEncoded());}
                try(FileOutputStream o=new FileOutputStream(certFile)){o.write(made.getEncoded());}
                k=pair.getPrivate();x=made;
            }
            key=k;cert=x;
        }
        @Override protected PrivateKey getPrivateKey(){return key;}
        @Override protected Certificate getCertificate(){return cert;}
        @Override protected String getDeviceName(){return "shelby-plus";}
    }
}
