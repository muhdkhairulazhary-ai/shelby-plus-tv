package dev.shelbyplus.launcher;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.provider.Settings;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** What other apps last played, from their media sessions: one entry per app, newest first. */
final class MediaHistory {
    private MediaHistory(){}
    record Entry(String pkg,String title,String subtitle,long position,long duration,long at,boolean art,boolean resume) {}
    private static final int KEEP=8;
    private static final Map<String,PendingIntent> RESUME=new HashMap<>(); // session activity, while this process lives
    private static final Map<String,Long> SAVED=new HashMap<>();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("media-history",Context.MODE_PRIVATE);}
    private static File art(Context c,String pkg){File d=new File(c.getFilesDir(),"media-art");d.mkdirs();return new File(d,pkg.replaceAll("[^A-Za-z0-9._]","_")+".jpg");}

    static boolean allowed(Context c){
        String on=Settings.Secure.getString(c.getContentResolver(),"enabled_notification_listeners");
        return on!=null&&on.contains(new ComponentName(c,MediaWatcher.class).flattenToString());
    }

    static synchronized void record(Context context,MediaController c){
        Context app=context.getApplicationContext();String pkg=c.getPackageName();
        MediaMetadata m=null;PlaybackState s=null;try{m=c.getMetadata();s=c.getPlaybackState();}catch(RuntimeException ignored){}
        String title=m==null?"":first(m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),m.getString(MediaMetadata.METADATA_KEY_TITLE));
        String sub=m==null?"":first(m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),m.getString(MediaMetadata.METADATA_KEY_ARTIST),m.getString(MediaMetadata.METADATA_KEY_ALBUM));
        long duration=m==null?0:Math.max(0,m.getLong(MediaMetadata.METADATA_KEY_DURATION));
        long position=s==null?0:Math.max(0,s.getPosition());
        PendingIntent resume=null;try{resume=c.getSessionActivity();}catch(RuntimeException ignored){}
        if(resume!=null)RESUME.put(pkg,resume);
        Bitmap bitmap=m==null?null:firstBitmap(m.getBitmap(MediaMetadata.METADATA_KEY_ART),m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART),m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON));
        // Diagnostics: what each app reports, even without a title.
        try{JSONObject seen=new JSONObject(prefs(app).getString("seen","{}"));
            seen.put(pkg,new JSONObject().put("title",!title.isEmpty()).put("art",bitmap!=null).put("resume",resume!=null).put("at",System.currentTimeMillis()));
            prefs(app).edit().putString("seen",seen.toString()).apply();}catch(Exception ignored){}
        if(title.isEmpty())return;
        // Removed by the owner: stays away until the app plays something else.
        if(title.equals(prefs(app).getString("hidden."+pkg,null)))return;
        prefs(app).edit().remove("hidden."+pkg).apply();
        boolean playing=s!=null&&(s.getState()==PlaybackState.STATE_PLAYING||s.getState()==PlaybackState.STATE_PAUSED||s.getState()==PlaybackState.STATE_BUFFERING);
        if(!playing&&s!=null&&s.getState()!=PlaybackState.STATE_STOPPED)return;
        // Save at most every 15 s per app unless the title changed.
        List<Entry> list=load(app);Entry old=null;for(Entry e:list)if(e.pkg().equals(pkg))old=e;
        long now=System.currentTimeMillis();Long last=SAVED.get(pkg);
        if(old!=null&&old.title().equals(title)&&last!=null&&now-last<15_000)return;
        SAVED.put(pkg,now);
        boolean hasArt=old!=null&&old.title().equals(title)&&old.art();
        if(bitmap!=null&&(old==null||!old.title().equals(title)||!old.art())){try(FileOutputStream out=new FileOutputStream(art(app,pkg))){scaled(bitmap).compress(Bitmap.CompressFormat.JPEG,85,out);hasArt=true;}catch(Exception ignored){}}
        else if(bitmap==null&&(old==null||!old.title().equals(title))){art(app,pkg).delete();hasArt=false;}
        list.removeIf(e->e.pkg().equals(pkg));list.add(0,new Entry(pkg,title,sub,position,duration,now,hasArt,resume!=null));
        while(list.size()>KEEP)list.remove(list.size()-1);
        save(app,list);
    }
    static List<Entry> load(Context c){
        List<Entry> out=new ArrayList<>();
        try{JSONArray a=new JSONArray(prefs(c).getString("list","[]"));
            for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);out.add(new Entry(o.getString("pkg"),o.optString("title"),o.optString("sub"),o.optLong("pos"),o.optLong("dur"),o.optLong("at"),o.optBoolean("art"),o.optBoolean("resume")));}}catch(Exception ignored){}
        return out;
    }
    private static void save(Context c,List<Entry> list){
        JSONArray a=new JSONArray();
        try{for(Entry e:list)a.put(new JSONObject().put("pkg",e.pkg()).put("title",e.title()).put("sub",e.subtitle()).put("pos",e.position()).put("dur",e.duration()).put("at",e.at()).put("art",e.art()).put("resume",e.resume()));}catch(Exception ignored){}
        prefs(c).edit().putString("list",a.toString()).apply();
    }
    static synchronized void hide(Context c,String pkg){
        List<Entry> l=load(c);String title=null;for(Entry e:l)if(e.pkg().equals(pkg))title=e.title();
        if(title!=null)prefs(c).edit().putString("hidden."+pkg,title).apply();
        l.removeIf(e->e.pkg().equals(pkg));save(c,l);art(c,pkg).delete();
    }
    static Bitmap image(Context c,String pkg){File f=art(c,pkg);return f.exists()?BitmapFactory.decodeFile(f.getPath()):null;}
    /** Back into the app: its own "now playing" screen when the session offered one, else the app's start page. */
    static boolean open(Context c,String pkg){
        PendingIntent p=RESUME.get(pkg);
        if(p!=null)try{p.send();return true;}catch(PendingIntent.CanceledException ignored){RESUME.remove(pkg);}
        return AppsCatalog.launch(c,pkg);
    }
    /** {package: "tajuk ✓ · gambar ✗ · sambung ✓"} for the diagnostics dialog. */
    static Map<String,String> seen(Context c){
        Map<String,String> out=new java.util.LinkedHashMap<>();
        try{JSONObject o=new JSONObject(prefs(c).getString("seen","{}"));java.util.Iterator<String> k=o.keys();
            while(k.hasNext()){String pkg=k.next();JSONObject v=o.getJSONObject(pkg);
                out.put(pkg,"tajuk "+(v.optBoolean("title")?"✓":"✗")+"  ·  gambar "+(v.optBoolean("art")?"✓":"✗")+"  ·  sambung "+(v.optBoolean("resume")?"✓":"✗"));}}catch(Exception ignored){}
        return out;
    }
    private static String first(String... values){for(String v:values)if(v!=null&&!v.trim().isEmpty())return v.trim();return "";}
    private static Bitmap firstBitmap(Bitmap... values){for(Bitmap b:values)if(b!=null&&b.getWidth()>0)return b;return null;}
    private static Bitmap scaled(Bitmap b){int w=b.getWidth();if(w<=480)return b;int h=Math.max(1,Math.round(b.getHeight()*480f/w));return Bitmap.createScaledBitmap(b,480,h,true);}
}
