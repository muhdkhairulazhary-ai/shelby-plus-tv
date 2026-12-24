package dev.shelbyplus.launcher;

import java.util.HashMap;
import java.util.Map;

/** Pure weather helpers: a representative town per JAKIM zone (no location permission) and WMO codes in Malay. */
final class WeatherInfo {
    record Place(String name,double lat,double lon) {}
    private static final Map<String,Place> PLACES=new HashMap<>();
    private static void p(String zone,String name,double lat,double lon){PLACES.put(zone,new Place(name,lat,lon));}
    static {
        p("JHR01","Mersing",2.43,103.84);p("JHR02","Johor Bahru",1.49,103.74);p("JHR03","Kluang",2.03,103.32);p("JHR04","Batu Pahat",1.85,102.93);
        p("KDH01","Alor Setar",6.12,100.37);p("KDH02","Sungai Petani",5.65,100.49);p("KDH03","Sik",5.81,100.73);p("KDH04","Baling",5.68,100.92);p("KDH05","Kulim",5.37,100.56);p("KDH06","Langkawi",6.33,99.84);p("KDH07","Gunung Jerai",5.79,100.43);
        p("KTN01","Kota Bharu",6.13,102.24);p("KTN02","Gua Musang",4.88,101.97);
        p("MLK01","Melaka",2.19,102.25);
        p("NGS01","Tampin",2.47,102.23);p("NGS02","Kuala Pilah",2.74,102.25);p("NGS03","Seremban",2.73,101.94);
        p("PHG01","Pulau Tioman",2.79,104.16);p("PHG02","Kuantan",3.81,103.33);p("PHG03","Temerloh",3.45,102.42);p("PHG04","Bentong",3.52,101.91);p("PHG05","Janda Baik",3.33,101.86);p("PHG06","Cameron Highlands",4.47,101.38);p("PHG07","Rompin",2.80,103.49);
        p("PLS01","Kangar",6.44,100.20);p("PNG01","George Town",5.41,100.33);
        p("PRK01","Tapah",4.20,101.26);p("PRK02","Ipoh",4.60,101.08);p("PRK03","Gerik",5.43,101.13);p("PRK04","Belum",5.55,101.40);p("PRK05","Teluk Intan",4.02,101.02);p("PRK06","Taiping",4.85,100.74);p("PRK07","Bukit Larut",4.86,100.79);
        p("SBH01","Sandakan",5.84,118.12);p("SBH02","Beluran",5.89,117.56);p("SBH03","Lahad Datu",5.03,118.33);p("SBH04","Tawau",4.24,117.89);p("SBH05","Kudat",6.88,116.84);p("SBH06","Kinabalu",6.08,116.56);p("SBH07","Kota Kinabalu",5.98,116.07);p("SBH08","Keningau",5.34,116.16);p("SBH09","Beaufort",5.35,115.75);
        p("SWK01","Limbang",4.75,115.01);p("SWK02","Miri",4.40,113.99);p("SWK03","Bintulu",3.17,113.03);p("SWK04","Sibu",2.29,111.83);p("SWK05","Sarikei",2.13,111.52);p("SWK06","Sri Aman",1.24,111.46);p("SWK07","Serian",1.17,110.57);p("SWK08","Kuching",1.55,110.36);p("SWK09","Lundu",1.67,109.85);
        p("SGR01","Shah Alam",3.07,101.52);p("SGR02","Kuala Selangor",3.34,101.25);p("SGR03","Klang",3.04,101.45);
        p("TRG01","Kuala Terengganu",5.33,103.14);p("TRG02","Jerteh",5.74,102.49);p("TRG03","Kuala Berang",5.07,103.01);p("TRG04","Kemaman",4.23,103.42);
        p("WLY01","Kuala Lumpur",3.14,101.69);p("WLY02","Labuan",5.28,115.24);
    }
    private WeatherInfo(){}
    static Place place(String zone){return zone==null?null:PLACES.get(zone);}
    /** The town picked in Tetapan (same JAKIM zone), else the zone's own town. */
    static Place place(android.content.Context c,String zone){
        if(zone==null)return null;android.content.SharedPreferences p=c.getApplicationContext().getSharedPreferences("weather_town",android.content.Context.MODE_PRIVATE);
        if(zone.equals(p.getString("zone",""))&&!p.getString("name","").isEmpty())return new Place(p.getString("name",""),Double.longBitsToDouble(p.getLong("lat",0)),Double.longBitsToDouble(p.getLong("lon",0)));
        return PLACES.get(zone);
    }
    /** Towns named in a JAKIM zone (e.g. JHR02: Johor Bahru, Kota Tinggi, Mersing, Kulai). */
    static java.util.List<String> towns(String zone){
        java.util.List<String> out=new java.util.ArrayList<>();
        for(MalaysiaZones.State st:MalaysiaZones.STATES)for(MalaysiaZones.Zone z:st.zones())if(z.code().equals(zone))for(String t:z.areas().split(",")){String n=t.trim();if(!n.isEmpty()&&n.length()<40)out.add(n);}
        return out;
    }
    static int places(){return PLACES.size();}
    /** WMO weather interpretation code in plain Malay. */
    static String describe(int code){
        if(code==0)return "Cerah";
        if(code==1)return "Cerah berawan";
        if(code==2)return "Separa berawan";
        if(code==3)return "Mendung";
        if(code==45||code==48)return "Berkabus";
        if(code>=51&&code<=57)return "Hujan renyai";
        if(code>=61&&code<=67)return "Hujan";
        if(code>=80&&code<=82)return "Hujan lebat";
        if(code>=95)return "Ribut petir";
        return "Berawan";
    }
    /** Icon family: sun, partly, cloud, rain, storm, fog. */
    static String icon(int code){
        if(code==0)return "sun";if(code==1||code==2)return "partly";if(code==3)return "cloud";if(code==45||code==48)return "fog";
        if(code>=95)return "storm";if(code>=51)return "rain";return "cloud";
    }
}
