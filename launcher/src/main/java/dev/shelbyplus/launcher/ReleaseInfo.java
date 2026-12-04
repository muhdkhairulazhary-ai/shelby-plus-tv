package dev.shelbyplus.launcher;

import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Reads a GitHub release made by the "Launcher signed release" workflow. Pure, unit-tested. */
final class ReleaseInfo {
    record Release(String version,long code,String url,String sha256,long size) {}
    private ReleaseInfo(){}
    /** Body lines "versionCode: N" and "sha256: <hex>"; asset "shelby-plus-launcher-X.apk". Null if anything is missing. */
    static Release parse(JSONObject json)throws Exception{
        if(json.optBoolean("draft")||json.optBoolean("prerelease"))return null;
        String body=json.optString("body","");long code=0;String sha="";
        for(String line:body.split("\\r?\\n")){String l=line.trim();
            if(l.startsWith("versionCode:"))try{code=Long.parseLong(l.substring(12).trim());}catch(NumberFormatException ignored){}
            if(l.startsWith("sha256:"))sha=l.substring(7).trim().toLowerCase(Locale.ROOT);}
        if(code<=0||!sha.matches("[0-9a-f]{64}"))return null;
        JSONArray assets=json.optJSONArray("assets");if(assets==null)return null;
        for(int i=0;i<assets.length();i++){JSONObject a=assets.getJSONObject(i);String name=a.optString("name");
            String url=a.optString("browser_download_url");
            if(name.matches("shelby-plus-launcher-[0-9][0-9A-Za-z.\\-]{0,30}\\.apk")&&url.startsWith("https://github.com/"+Updater.REPO+"/releases/download/"))
                return new Release(name.substring(21,name.length()-4),code,url,sha,a.optLong("size",0));}
        return null;
    }
}
