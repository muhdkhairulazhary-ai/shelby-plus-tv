package dev.shelbyplus.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Malaysian radio stations from the open Radio Browser directory (radio-browser.info), sorted into the tabs of
 * the Radio panel. Pure Java so it can be unit-tested. Astro stations are listed but never streamed here:
 * they open the SYOK app instead.
 */
final class RadioStations {
    record Station(String id,String name,String url,String favicon,String tags,String state,String language,int bitrate,String homepage) {
        boolean astro(){return RadioStations.astro(this);}
        String subtitle(){
            List<String> bits=new ArrayList<>();
            if(astro())bits.add("Astro · buka SYOK");
            else{String t=firstTag(tags);if(!t.isEmpty())bits.add(t);}
            if(!state.isEmpty())bits.add(state);
            return String.join(" · ",bits);
        }
        JSONObject json(){
            try{return new JSONObject().put("stationuuid",id).put("name",name).put("url_resolved",url).put("favicon",favicon).put("tags",tags).put("state",state).put("language",language).put("bitrate",bitrate).put("homepage",homepage);}
            catch(Exception e){return new JSONObject();}
        }
    }
    static final String[] TABS={"Kegemaran","Semua","Islamik","Bahasa Melayu","RTM","Negeri","Astro (SYOK)"};
    private static final String[] RTM={"nasional fm","radio klasik","klasik","ai fm","minnal","traxx","asyik","radio malaysia","rtm","muzik fm","bernama"};
    private static final String[] STATES={"johor","kedah","kelantan","melaka","negeri sembilan","pahang","perak","perlis","pulau pinang","penang","mutiara","sabah","sarawak","selangor","terengganu","kuala lumpur","labuan","langkawi","sandakan","sibu","miri","bintulu","limbang","keningau","tawau","kota kinabalu","kuching","manis fm","wai fm","nuri fm","kl fm","best fm","labuan fm","red fm","bernama"};
    private static final String[] ASTRO={"era","hitz","sinar","zayan","lite","mix","gegar","raaga","melody","goxuan","my fm","my","eraa","era fm","hitz fm","sinar fm","mix fm","lite fm","gegar fm","raaga fm","melody fm","zayan fm"};
    private static final String[] ISLAMIC={"islam","quran","qur'an","religious","religion","ikim","zikir","nasyid","nasheed","dakwah","tazkirah","al-quran"};
    private RadioStations(){}

    static List<Station> parse(String body){
        List<Station> out=new ArrayList<>();Map<String,Station> byName=new LinkedHashMap<>();
        try{
            JSONArray a=new JSONArray(body);
            for(int i=0;i<a.length();i++){
                JSONObject o=a.optJSONObject(i);if(o==null)continue;
                String url=o.optString("url_resolved","");if(url.isEmpty())url=o.optString("url","");
                String name=clean(o.optString("name",""));
                if(name.isEmpty()||!(url.startsWith("http://")||url.startsWith("https://")))continue;
                if(o.optInt("lastcheckok",1)==0)continue;
                Station s=new Station(o.optString("stationuuid",name),name,url,o.optString("favicon",""),o.optString("tags",""),clean(o.optString("state","")),o.optString("language",""),o.optInt("bitrate",0),o.optString("homepage",""));
                String key=name.toLowerCase(Locale.ROOT);if(!byName.containsKey(key))byName.put(key,s); // the directory lists some stations twice
            }
        }catch(Exception ignored){}
        out.addAll(byName.values());return out;
    }
    static Station fromJson(JSONObject o){
        if(o==null)return null;String url=o.optString("url_resolved","");String name=o.optString("name","");if(url.isEmpty()||name.isEmpty())return null;
        return new Station(o.optString("stationuuid",name),name,url,o.optString("favicon",""),o.optString("tags",""),o.optString("state",""),o.optString("language",""),o.optInt("bitrate",0),o.optString("homepage",""));
    }
    private static String clean(String s){return s==null?"":s.replace('\n',' ').replaceAll("\\s+"," ").trim();}
    private static String low(Station s){return (s.name()+" | "+s.tags()+" | "+s.homepage()).toLowerCase(Locale.ROOT);}
    private static boolean has(String hay,String[] words){for(String w:words)if(hay.matches("(?s).*(^|[^a-z])"+java.util.regex.Pattern.quote(w)+"([^a-z]|$).*"))return true;return false;}

    static boolean astro(Station s){
        String url=(s.url()+" "+s.homepage()).toLowerCase(Locale.ROOT);
        if(url.contains("astro")||url.contains("syok"))return true;
        String n=s.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z ]"," ").trim();
        for(String a:ASTRO)if(n.equals(a))return true;
        return false;
    }
    static boolean islamic(Station s){return has(low(s),ISLAMIC);}
    static boolean malay(Station s){String l=(s.language()+" "+s.tags()).toLowerCase(Locale.ROOT);return l.contains("malay")||l.contains("melayu")||l.contains("bahasa");}
    static boolean rtm(Station s){String h=low(s);return h.contains("rtm")||has(s.name().toLowerCase(Locale.ROOT),RTM);}
    static boolean regional(Station s){return has(s.name().toLowerCase(Locale.ROOT),STATES)||(!s.state().isEmpty()&&has(s.name().toLowerCase(Locale.ROOT),new String[]{"fm"})&&rtm(s));}

    /** Stations for a tab (0 = favourites, which the caller fills from its own list). */
    static List<Station> tab(List<Station> all,int tab,List<Station> favourites){
        if(tab==0)return favourites;
        List<Station> out=new ArrayList<>();
        for(Station s:all){
            boolean ok=switch(tab){case 1->!s.astro();case 2->islamic(s)&&!s.astro();case 3->malay(s)&&!s.astro();case 4->rtm(s);case 5->regional(s)&&!s.astro();case 6->s.astro();default->false;};
            if(ok)out.add(s);
        }
        return Collections.unmodifiableList(out);
    }
    static String firstTag(String tags){
        if(tags==null)return "";for(String t:tags.split(",")){String x=t.trim();if(!x.isEmpty()&&x.length()<22){return Character.toUpperCase(x.charAt(0))+x.substring(1);}}return "";
    }
    /** Two-letter mark for a station without a logo. */
    static String initials(String name){
        String[] w=name.trim().split("\\s+");if(w.length==0||w[0].isEmpty())return "FM";
        if(w.length==1)return w[0].substring(0,Math.min(3,w[0].length())).toUpperCase(Locale.ROOT);
        return (""+w[0].charAt(0)+w[1].charAt(0)).toUpperCase(Locale.ROOT);
    }
}
