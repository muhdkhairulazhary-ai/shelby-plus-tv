package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;

/** Favourite stations, kept whole (name, stream, logo) so they play even when the directory cannot be reached. */
final class RadioFavourites {
    private RadioFavourites(){}
    private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences("radio",Context.MODE_PRIVATE);}
    static List<RadioStations.Station> load(Context c){
        List<RadioStations.Station> out=new ArrayList<>();
        try{JSONArray a=new JSONArray(prefs(c).getString("favourites","[]"));for(int i=0;i<a.length();i++){RadioStations.Station s=RadioStations.fromJson(a.optJSONObject(i));if(s!=null)out.add(s);}}catch(Exception ignored){}
        return out;
    }
    private static void save(Context c,List<RadioStations.Station> list){JSONArray a=new JSONArray();for(RadioStations.Station s:list)a.put(s.json());prefs(c).edit().putString("favourites",a.toString()).putBoolean("seeded",true).apply();}
    static boolean has(Context c,RadioStations.Station s){for(RadioStations.Station f:load(c))if(f.id().equals(s.id()))return true;return false;}
    /** Adds or removes; returns true when it is now a favourite. */
    static boolean toggle(Context c,RadioStations.Station s){
        List<RadioStations.Station> list=load(c);for(int i=0;i<list.size();i++)if(list.get(i).id().equals(s.id())){list.remove(i);save(c,list);return false;}
        list.add(s);save(c,list);return true;
    }
    /** First time the directory loads: a few well-known Malaysian stations, so Kegemaran is not empty. */
    static void seed(Context c,List<RadioStations.Station> all){
        if(prefs(c).getBoolean("seeded",false)||all.isEmpty())return;
        String[] wanted={"ikim","nasional fm","radio klasik","johor fm","traxx"};List<RadioStations.Station> picked=new ArrayList<>();
        for(String w:wanted)for(RadioStations.Station s:all)if(!s.astro()&&s.name().toLowerCase(Locale.ROOT).contains(w)){picked.add(s);break;}
        save(c,picked);
    }
    static String lastId(Context c){return prefs(c).getString("last","");}
    static void last(Context c,RadioStations.Station s){prefs(c).edit().putString("last",s.id()).apply();}
}
