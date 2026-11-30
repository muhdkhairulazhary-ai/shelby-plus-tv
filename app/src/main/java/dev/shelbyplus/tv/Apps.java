package dev.shelbyplus.tv;

import android.content.*;
import android.content.pm.*;
import org.json.*;
import java.util.*;

final class Apps {
    record App(String pkg,String name) {}
    static List<App> list(Context c) {
        List<App> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for(ResolveInfo r:c.getPackageManager().queryIntentActivities(query,0)) {
            String p=r.activityInfo.packageName;
            if(java.util.Arrays.asList("android","com.android.settings","com.android.tv.settings","com.google.android.tv.settings","com.google.android.apps.tv.launcherx","com.google.android.tvlauncher").contains(p)||p.contains("permissioncontroller"))continue;
            if(p.equals(c.getPackageName())||!seen.add(p))continue;
            out.add(new App(p,r.loadLabel(c.getPackageManager()).toString()));
        }
        out.sort(Comparator.comparing(App::name,String.CASE_INSENSITIVE_ORDER));return out;
    }
    static boolean contains(Context c,String pkg){return list(c).stream().anyMatch(a->a.pkg.equals(pkg));}
    static boolean launch(Context c,String pkg){
        if(!contains(c,pkg))return false;
        Intent i=c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if(i==null)return false;
        try{c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true;}catch(RuntimeException e){return false;}
    }
    static JSONArray json(Context c,Store s) {
        JSONArray out=new JSONArray();for(App a:list(c))out.put(Store.object("package",a.pkg,"name",a.name,"rule",s.rule(a.pkg)));return out;
    }
}
