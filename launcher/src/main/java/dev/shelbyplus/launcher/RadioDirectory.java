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
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Loads the Malaysian station list from Radio Browser (cached on disk for a day) and station logos (in memory). */
final class RadioDirectory {
    private static final String[] SERVERS={"de1","nl1","at1","de2"};
    private static final ExecutorService IO=Executors.newFixedThreadPool(3);
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final LruCache<String,Bitmap> LOGOS=new LruCache<>(48);
    private static final Set<String> MISSING=Collections.synchronizedSet(new HashSet<>()),LOADING=Collections.synchronizedSet(new HashSet<>());
    private static volatile List<RadioStations.Station> cached;
    private RadioDirectory(){}

    static List<RadioStations.Station> cached(){return cached==null?Collections.emptyList():cached;}
    private static File file(Context c){return new File(c.getCacheDir(),"radio-my.json");}
    /** Calls back on the main thread: first with the disk copy (if any), then with fresh data when it was stale. */
    static void load(Context c,Consumer<List<RadioStations.Station>> done,Runnable failed){
        Context app=c.getApplicationContext();
        IO.execute(()->{
            File f=file(app);String body=null;
            if(f.isFile())try(InputStream in=new java.io.FileInputStream(f)){body=new String(read(in,4<<20),StandardCharsets.UTF_8);}catch(Exception ignored){}
            if(body!=null){List<RadioStations.Station> s=RadioStations.parse(body);if(!s.isEmpty()){cached=s;MAIN.post(()->done.accept(s));}}
            boolean fresh=f.isFile()&&System.currentTimeMillis()-f.lastModified()<24*3_600_000L&&cached!=null&&!cached.isEmpty();
            if(fresh)return;
            for(String server:SERVERS){
                try{
                    byte[] bytes=get("https://"+server+".api.radio-browser.info/json/stations/bycountrycodeexact/MY?hidebroken=true&order=clickcount&reverse=true&limit=400",4<<20);
                    List<RadioStations.Station> s=RadioStations.parse(new String(bytes,StandardCharsets.UTF_8));
                    if(s.isEmpty())continue;
                    try(FileOutputStream out=new FileOutputStream(f)){out.write(bytes);}catch(Exception ignored){}
                    cached=s;RadioFavourites.seed(app,s);MAIN.post(()->done.accept(s));return;
                }catch(Exception ignored){}
            }
            if(cached==null||cached.isEmpty())MAIN.post(failed);
        });
    }
    /** A station's logo if it is ready; otherwise starts loading it and calls {@code ready} when done. */
    static Bitmap logo(String url,Runnable ready){
        if(url==null||url.isEmpty()||MISSING.contains(url))return null;
        Bitmap b=LOGOS.get(url);if(b!=null)return b;
        if(LOADING.add(url))IO.execute(()->{
            Bitmap got=null;
            try{byte[] bytes=get(url,1<<20);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
                int s=1;while(o.outWidth/s>512||o.outHeight/s>512)s*=2;o=new BitmapFactory.Options();o.inSampleSize=s;got=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);}catch(Exception ignored){}
            if(got==null||got.getWidth()<16)MISSING.add(url);else LOGOS.put(url,got);
            LOADING.remove(url);if(got!=null&&ready!=null)MAIN.post(ready);
        });
        return null;
    }
    static byte[] get(String address,int max)throws Exception{
        HttpURLConnection http=(HttpURLConnection)new URL(address).openConnection();
        http.setConnectTimeout(8_000);http.setReadTimeout(12_000);http.setInstanceFollowRedirects(true);
        http.setRequestProperty("User-Agent","ShelbyPlusLauncher/0.31 (https://github.com/muhdkhairulazhary-ai/shelby-plus-tv)");
        try{if(http.getResponseCode()!=200)throw new java.io.IOException("HTTP "+http.getResponseCode());try(InputStream in=http.getInputStream()){return read(in,max);}}
        finally{http.disconnect();}
    }
    private static byte[] read(InputStream in,int max)throws java.io.IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>max)throw new java.io.IOException("Terlalu besar");}
        return out.toByteArray();
    }
}
