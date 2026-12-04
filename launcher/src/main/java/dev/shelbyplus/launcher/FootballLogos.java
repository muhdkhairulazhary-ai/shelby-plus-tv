package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/**
 * Team crests from the score providers' CDNs, downscaled and cached on disk so the TV fetches
 * each crest once. A missing or failed crest simply stays a monogram.
 */
final class FootballLogos {
    private static final int MAX_BYTES=768*1024;
    private final File dir;
    private final LruCache<String,Bitmap> memory=new LruCache<>(48);
    private final Set<String> pending=new HashSet<>(),failed=new HashSet<>();
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final int size;
    private Runnable changed;
    private boolean closed;

    FootballLogos(Context context,int sizePx){dir=new File(context.getCacheDir(),"football-logos");size=Math.max(48,sizePx);}
    void onChanged(Runnable callback){changed=callback;}

    /** Cached bitmap now, or null while it loads (then {@link #onChanged} fires). Main thread only. */
    Bitmap get(String url){
        if(url==null||url.isEmpty()||closed)return null;
        Bitmap hit=memory.get(url);if(hit!=null||failed.contains(url)||!pending.add(url))return hit;
        io.execute(()->{
            Bitmap loaded=null;
            try{loaded=load(url);}catch(Exception ignored){}
            Bitmap result=loaded;
            main.post(()->{if(closed)return;pending.remove(url);if(result==null)failed.add(url);else{memory.put(url,result);if(changed!=null)changed.run();}});
        });
        return null;
    }
    private Bitmap load(String url)throws Exception{
        File file=new File(dir,hash(url)+"-v2.png");
        if(file.isFile()){Bitmap cached=BitmapFactory.decodeFile(file.getAbsolutePath());if(cached!=null)return cached;}
        byte[] bytes=download(url);
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>4096||bounds.outHeight>4096)throw new IOException("Bukan gambar");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;
        while(Math.min(bounds.outWidth,bounds.outHeight)/(options.inSampleSize*2)>=size)options.inSampleSize*=2;
        Bitmap decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(decoded==null)throw new IOException("Bukan gambar");
        float scale=(float)size/Math.max(decoded.getWidth(),decoded.getHeight());
        Bitmap scaled=scale<1?Bitmap.createScaledBitmap(decoded,Math.max(1,Math.round(decoded.getWidth()*scale)),Math.max(1,Math.round(decoded.getHeight()*scale)),true):decoded;
        scaled=onLightDiscIfDark(scaled);
        if(dir.isDirectory()||dir.mkdirs()){
            File temp=new File(dir,file.getName()+".tmp");
            try(OutputStream out=new FileOutputStream(temp)){scaled.compress(Bitmap.CompressFormat.PNG,100,out);}
            if(!temp.renameTo(file))temp.delete();
        }
        return scaled;
    }
    /** Navy or black crests vanish on the dark Home; give those alone a soft light disc. */
    private static Bitmap onLightDiscIfDark(Bitmap logo){
        int w=logo.getWidth(),h=logo.getHeight();long sum=0,count=0;
        for(int y=0;y<h;y+=2)for(int x=0;x<w;x+=2){int c=logo.getPixel(x,y);if(android.graphics.Color.alpha(c)<128)continue;
            sum+=(299L*android.graphics.Color.red(c)+587L*android.graphics.Color.green(c)+114L*android.graphics.Color.blue(c))/1000;count++;}
        if(count==0||sum/count>=70)return logo;
        int side=Math.round(Math.max(w,h)*1.36f);Bitmap disc=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);android.graphics.Canvas canvas=new android.graphics.Canvas(disc);
        android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG|android.graphics.Paint.FILTER_BITMAP_FLAG);paint.setColor(0xF2F2F4F3);
        canvas.drawCircle(side/2f,side/2f,side/2f,paint);canvas.drawBitmap(logo,(side-w)/2f,(side-h)/2f,paint);return disc;
    }
    private static byte[] download(String address)throws Exception{
        if(FootballData.logoUrl(address).isEmpty())throw new IOException("Sumber logo tidak dibenarkan");
        HttpsURLConnection connection=(HttpsURLConnection)new URL(address).openConnection();
        connection.setConnectTimeout(8_000);connection.setReadTimeout(8_000);connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.4 (team crests)");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Logo tidak tersedia");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){bytes.write(buffer,0,n);if(bytes.size()>MAX_BYTES)throw new IOException("Logo terlalu besar");}}
            return bytes.toByteArray();
        }finally{connection.disconnect();}
    }
    private static String hash(String value)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();
        for(int i=0;i<12;i++)out.append(String.format(java.util.Locale.ROOT,"%02x",digest[i]));return out.toString();
    }
    void close(){closed=true;main.removeCallbacksAndMessages(null);io.shutdownNow();}
}
