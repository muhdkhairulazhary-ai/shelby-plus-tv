package dev.shelbyplus.tv;

import android.content.*;
import org.json.*;
import java.time.*;
import java.util.*;

final class Store {
    // Only the process-wide application context is retained, never an Activity.
    @android.annotation.SuppressLint("StaticFieldLeak") private static Store instance;
    static synchronized Store get(Context c) { if(instance==null) instance=new Store(c.getApplicationContext()); return instance; }
    final Context context;
    private final SharedPreferences prefs;
    private JSONObject data;
    final Passes passes=new Passes();
    private int pinFailures;
    private long pinRetryAt;
    private boolean usageDirty;
    private Store(Context c) {
        context=c; prefs=c.getSharedPreferences("family",Context.MODE_PRIVATE);
        try { data=new JSONObject(prefs.getString("data","{}")); }
        catch(JSONException e) { throw new IllegalStateException("Data keluarga tidak dapat dibaca; jangan reset tanpa sandaran",e); }
        if(!data.has("profiles")) {
            JSONArray profiles=new JSONArray(); profiles.put(object("id",UUID.randomUUID().toString(),"name","Anak","age",7,"minutes",60,"usedMs",0,"bonus",0,"day",Policy.day(System.currentTimeMillis())));
            put("profiles",profiles); put("active",profiles.optJSONObject(0).optString("id")); put("rules",new JSONObject());
            put("requests",new JSONArray()); put("messages",new JSONArray()); put("zone",""); put("bedEnabled",false); put("bedStart","21:00");put("bedEnd","07:00");save();
        }
    }
    static JSONObject object(Object... kv) { JSONObject j=new JSONObject(); try { for(int i=0;i<kv.length;i+=2)j.put((String)kv[i],kv[i+1]); }catch(JSONException e){throw new IllegalArgumentException(e);} return j; }
    private void put(String k,Object v) { try{data.put(k,v);}catch(JSONException e){throw new IllegalArgumentException(e);} }
    synchronized void set(String k,Object v) { put(k,v);save(); }
    synchronized String text(String k) { return data.optString(k,""); }
    synchronized boolean flag(String k) { return data.optBoolean(k,false); }
    synchronized JSONArray array(String k) { return data.optJSONArray(k); }
    synchronized void save() { if(!prefs.edit().putString("data",data.toString()).commit()) throw new IllegalStateException("Tidak dapat simpan data"); usageDirty=false; }
    synchronized void saveUsage() { if(usageDirty)save(); }
    synchronized JSONObject profile() {
        JSONArray a=data.optJSONArray("profiles");
        for(int i=0;i<a.length();i++) { JSONObject p=a.optJSONObject(i); if(p.optString("id").equals(text("active"))) { rollDay(p);return p; } }
        JSONObject p=a.optJSONObject(0);put("active",p.optString("id")); rollDay(p);return p;
    }
    private void rollDay(JSONObject p) {
        String today=Policy.day(System.currentTimeMillis());
        if(!today.equals(p.optString("day"))) try {p.put("day",today);p.put("usedMs",0);p.put("bonus",0);save();}catch(JSONException e){throw new IllegalStateException(e);}
    }
    synchronized JSONObject rule(String pkg) {
        JSONObject all=data.optJSONObject("rules");JSONObject child=all.optJSONObject(profile().optString("id"));
        return child==null?new JSONObject():child.optJSONObject(pkg)==null?new JSONObject():child.optJSONObject(pkg);
    }
    synchronized String reason(String pkg) {
        if(!rule(pkg).optBoolean("enabled"))return "";
        JSONObject p=profile(); boolean bed=flag("bedEnabled")&&Policy.bedtime(text("bedStart"),text("bedEnd"),LocalTime.now(Policy.ZONE));
        return Policy.reason(rule(pkg).optBoolean("locked"),bed,Policy.remaining(p.optInt("minutes",60),p.optInt("bonus"),p.optLong("usedMs")));
    }
    synchronized String passKey(String pkg) { return profile().optString("id")+"|"+pkg; }
    synchronized boolean needsQuiz(String pkg) { return rule(pkg).optBoolean("enabled")&&rule(pkg).optBoolean("quiz",true)&&!passes.has(passKey(pkg),android.os.SystemClock.elapsedRealtime()); }
    synchronized void count(String pkg,long elapsedMs) {
        if(!rule(pkg).optBoolean("enabled"))return;
        JSONObject p=profile();try{p.put("usedMs",p.optLong("usedMs")+Math.max(0,Math.min(5_000,elapsedMs)));usageDirty=true;}catch(JSONException e){throw new IllegalStateException(e);}
        passes.active(passKey(pkg),android.os.SystemClock.elapsedRealtime());
    }
    synchronized void configure(JSONObject j) throws JSONException {
        String action=j.getString("action");
        switch(action) {
            case "profile": {
                String name=j.getString("name").trim();int age=j.getInt("age"), minutes=j.getInt("minutes");
                if(name.isEmpty()||name.length()>32||age<3||age>18||minutes<1||minutes>360)throw new IllegalArgumentException("Semak nama, umur 3–18 dan minit 1–360");
                JSONArray a=array("profiles");String id=j.optString("id","");JSONObject p=null;
                for(int i=0;i<a.length();i++) if(a.getJSONObject(i).getString("id").equals(id)) p=a.getJSONObject(i);
                if(p==null) {if(a.length()>=5)throw new IllegalArgumentException("Maksimum 5 profil");p=object("id",UUID.randomUUID().toString(),"usedMs",0,"bonus",0,"day",Policy.day(System.currentTimeMillis()));a.put(p);}
                p.put("name",name);p.put("age",age);p.put("minutes",minutes);break;
            }
            case "select": {
                boolean found=false;for(int i=0;i<array("profiles").length();i++) if(array("profiles").getJSONObject(i).getString("id").equals(j.getString("id")))found=true;
                if(!found)throw new IllegalArgumentException("Profil tidak ditemui");put("active",j.getString("id"));break;
            }
            case "rule": {
                String pkg=j.getString("package");if(!Apps.contains(context,pkg))throw new IllegalArgumentException("Aplikasi TV tidak ditemui");
                JSONObject all=data.getJSONObject("rules");String id=profile().getString("id");if(!all.has(id))all.put(id,new JSONObject());
                all.getJSONObject(id).put(pkg,object("enabled",j.getBoolean("enabled"),"locked",j.getBoolean("locked"),"quiz",j.getBoolean("quiz")));break;
            }
            case "bedtime":
                LocalTime.parse(j.getString("start"));LocalTime.parse(j.getString("end"));
                put("bedStart",j.getString("start"));put("bedEnd",j.getString("end"));put("bedEnabled",j.getBoolean("enabled"));break;
            case "request": {
                JSONArray a=array("requests"); boolean handled=false;
                for(int i=0;i<a.length();i++) {
                    JSONObject r=a.getJSONObject(i);
                    if(r.getString("id").equals(j.getString("id"))&&r.getString("status").equals("pending")) {
                        if(!r.getString("day").equals(Policy.day(System.currentTimeMillis())))throw new IllegalArgumentException("Permintaan sudah luput");
                        boolean approve=j.getBoolean("approve");
                        if(approve) for(int n=0;n<array("profiles").length();n++) {
                            JSONObject p=array("profiles").getJSONObject(n);if(p.getString("id").equals(r.getString("child"))) {rollDay(p);p.put("bonus",Math.min(180,p.optInt("bonus")+15));}
                        }
                        r.put("status",approve?"approved":"rejected");handled=true;
                    }
                }
                if(!handled)throw new IllegalArgumentException("Permintaan sudah diproses");break;
            }
            default: throw new IllegalArgumentException("Tindakan tidak dikenali");
        }
        passes.clear();save();
    }
    synchronized void ask() {
        JSONArray a=array("requests");JSONObject p=profile();String today=Policy.day(System.currentTimeMillis());
        for(int i=0;i<a.length();i++) {JSONObject r=a.optJSONObject(i);if(r.optString("child").equals(p.optString("id"))&&r.optString("day").equals(today)&&r.optString("status").equals("pending"))return;}
        if(a.length()>=30)a.remove(0);
        a.put(object("id",UUID.randomUUID().toString(),"child",p.optString("id"),"name",p.optString("name"),"day",today,"status","pending"));save();
    }
    synchronized String message(String text) {
        if(text.trim().isEmpty()||text.length()>300)throw new IllegalArgumentException("Mesej 1–300 aksara");
        JSONArray a=array("messages");if(a.length()>=30)a.remove(0);String id=UUID.randomUUID().toString();
        a.put(object("id",id,"text",text,"read",false,"at",System.currentTimeMillis()));save();return id;
    }
    synchronized void read(String id) {
        JSONArray a=array("messages");for(int i=0;i<a.length();i++) {JSONObject m=a.optJSONObject(i);if(m.optString("id").equals(id))try{m.put("read",true);}catch(JSONException e){throw new IllegalStateException(e);}}save();
    }
    synchronized boolean hasPin(){return !prefs.getString("pinHash","").isEmpty();}
    synchronized void setPin(String pin) {
        if(!pin.matches("[0-9]{6}"))throw new IllegalArgumentException("PIN mesti 6 digit");
        String salt=Security.salt();if(!prefs.edit().putString("pinSalt",salt).putString("pinHash",Security.pin(pin,salt)).commit())throw new IllegalStateException("PIN tidak dapat disimpan");
    }
    synchronized boolean checkPin(String pin) {
        long now=android.os.SystemClock.elapsedRealtime();if(now<pinRetryAt)return false;
        boolean ok=hasPin()&&Security.same(Security.pin(pin,prefs.getString("pinSalt","")),prefs.getString("pinHash",""));
        if(ok)pinFailures=0;else if(++pinFailures>=5){pinRetryAt=now+60_000;pinFailures=0;}return ok;
    }
    synchronized boolean token(String t) {return t.length()>=32 && System.currentTimeMillis()<prefs.getLong("tokenUntil",0) && Security.same(Security.hash(t),prefs.getString("tokenHash",""));}
    synchronized String pairToken(){String t=Security.token();if(!prefs.edit().putString("tokenHash",Security.hash(t)).putLong("tokenUntil",System.currentTimeMillis()+30L*86400000).commit())throw new IllegalStateException("Padanan tidak dapat disimpan");return t;}
    synchronized void revoke(){if(!prefs.edit().remove("tokenHash").remove("tokenUntil").commit())throw new IllegalStateException("Tidak dapat batalkan padanan");}
    synchronized JSONObject state() {
        profile();
        try {
            JSONObject j=new JSONObject(data.toString());j.put("monitor",MonitorService.current!=null);j.put("apps",Apps.json(context,this));
            j.put("prayer",Prayer.status(context));j.put("version","0.1.0");j.put("url",PanelService.address());j.put("serverError",PanelService.error);
            return j;
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
}
