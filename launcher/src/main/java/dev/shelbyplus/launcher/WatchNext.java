package dev.shelbyplus.launcher;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Teruskan menonton": the Watch Next rows apps publish to Android TV. A launcher holding
 * READ_TV_LISTINGS may read rows that apps mark searchable (the default). Hidden items are kept
 * locally (other apps' rows cannot be deleted by a launcher).
 */
final class WatchNext {
    static final String PERMISSION="android.permission.READ_TV_LISTINGS";
    record Item(long id,String pkg,String title,String subtitle,String image,String intent,float progress,String left,long engaged) {}
    private final Context app;private final SharedPreferences prefs;
    private final ExecutorService images=Executors.newFixedThreadPool(2);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,Bitmap> cache=new LinkedHashMap<String,Bitmap>(32,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,Bitmap> e){return size()>40;}};
    private final Set<String> loading=new HashSet<>();
    private Runnable imageLoaded;

    WatchNext(Context c){app=c.getApplicationContext();prefs=app.getSharedPreferences("watch-next",Context.MODE_PRIVATE);}
    boolean allowed(){return app.checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED;}
    void onImage(Runnable r){imageLoaded=r;}

    /** Blocking; call off the main thread. Newest first, at most 12, hidden ones left out. */
    List<Item> load(){
        if(!allowed())return Collections.emptyList();
        List<Item> out=new ArrayList<>();Set<String> hidden=prefs.getStringSet("hidden",Collections.emptySet());
        String[] cols={TvContract.WatchNextPrograms._ID,TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME,TvContract.WatchNextPrograms.COLUMN_TITLE,
            TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER,TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
            TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI,TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
            TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS,
            TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,TvContract.WatchNextPrograms.COLUMN_BROWSABLE};
        try(Cursor c=app.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI,cols,null,null,null)){
            if(c==null)return out;
            while(c.moveToNext()&&out.size()<60){
                long id=c.getLong(0);String pkg=str(c,1),title=str(c,2);
                if(title.isEmpty()||pkg.isEmpty()||hidden.contains(key(pkg,id))||(!c.isNull(12)&&c.getInt(12)==0))continue;
                if(app.getPackageManager().getLaunchIntentForPackage(pkg)==null&&app.getPackageManager().getLeanbackLaunchIntentForPackage(pkg)==null)continue; // app gone
                String episode=str(c,3),season=str(c,4),number=str(c,5);
                String sub=label(pkg)+(!number.isEmpty()?"  ·  "+(season.isEmpty()?"":"M"+season+" ")+"Ep "+number:"")+(episode.isEmpty()?"":"  ·  "+episode);
                long pos=c.isNull(9)?0:c.getLong(9),dur=c.isNull(10)?0:c.getLong(10);
                float progress=dur>0?Math.max(0,Math.min(1,pos/(float)dur)):0;
                String left=dur>0&&pos>0&&dur>pos?Math.max(1,(dur-pos)/60_000)+" min lagi":"";
                String image=str(c,6).isEmpty()?str(c,7):str(c,6);
                out.add(new Item(id,pkg,title,sub,image,str(c,8),progress,left,c.isNull(11)?0:c.getLong(11)));
            }
        }catch(RuntimeException e){return out;} // SecurityException on TVs without the provider rules we expect
        out.sort((a,b)->Long.compare(b.engaged(),a.engaged()));
        return out.size()>12?new ArrayList<>(out.subList(0,12)):out;
    }
    private static String str(Cursor c,int i){String s=c.isNull(i)?"":c.getString(i);return s==null?"":s.trim();}
    private String label(String pkg){try{return app.getPackageManager().getApplicationLabel(app.getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception e){return pkg;}}
    private static String key(String pkg,long id){return pkg+"#"+id;}
    void hide(Item item){Set<String> hidden=new HashSet<>(prefs.getStringSet("hidden",Collections.emptySet()));hidden.add(key(item.pkg(),item.id()));prefs.edit().putStringSet("hidden",hidden).apply();}

    /** Opens the program in its app (the app's own deep link), or the app itself. */
    boolean open(Context c,Item item){
        try{
            if(!item.intent().isEmpty()){
                Intent i=Intent.parseUri(item.intent(),Intent.URI_INTENT_SCHEME);
                // Only into the app that published the row; never a component of another package.
                if(i.getComponent()!=null&&!item.pkg().equals(i.getComponent().getPackageName()))throw new SecurityException("Paket lain");
                if(i.getComponent()==null)i.setPackage(item.pkg());
                i.setSelector(null);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(i);return true;
            }
        }catch(Exception ignored){}
        return AppsCatalog.launch(c,item.pkg());
    }

    /** The card image if already loaded; otherwise starts loading it and returns null. */
    Bitmap image(String uri){
        if(uri==null||uri.isEmpty())return null;
        synchronized(cache){Bitmap b=cache.get(uri);if(b!=null)return b;if(!loading.add(uri))return null;}
        images.execute(()->{Bitmap b=null;try{b=fetch(uri);}catch(Exception ignored){}
            Bitmap result=b;synchronized(cache){loading.remove(uri);if(result!=null)cache.put(uri,result);}
            if(result!=null&&imageLoaded!=null)main.post(imageLoaded);});
        return null;
    }
    private Bitmap fetch(String uri)throws Exception{
        byte[] data;Uri u=Uri.parse(uri);String scheme=u.getScheme()==null?"":u.getScheme();
        if(scheme.equals("https")||scheme.equals("http")){
            HttpURLConnection c=(HttpURLConnection)new URL(uri).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setInstanceFollowRedirects(true);
            try{if(c.getResponseCode()!=200)return null;try(InputStream in=c.getInputStream()){data=read(in);}}finally{c.disconnect();}
        }else if(scheme.equals(ContentResolver.SCHEME_CONTENT)||scheme.equals(ContentResolver.SCHEME_ANDROID_RESOURCE)){
            try(InputStream in=app.getContentResolver().openInputStream(u)){if(in==null)return null;data=read(in);}
        }else return null;
        if(data==null)return null;
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);
        int sample=1;while(o.outWidth/sample>640)sample*=2;BitmapFactory.Options d=new BitmapFactory.Options();d.inSampleSize=sample;
        return BitmapFactory.decodeByteArray(data,0,data.length,d);
    }
    private static byte[] read(InputStream in)throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1){b.write(buf,0,n);if(b.size()>4*1024*1024)return null;}return b.toByteArray();}
    void close(){images.shutdownNow();main.removeCallbacksAndMessages(null);}
}
