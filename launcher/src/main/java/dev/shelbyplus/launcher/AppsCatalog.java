package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class AppsCatalog {
    record App(String pkg,String name,Bitmap icon,Bitmap banner) {}
    static List<App> load(Context context){
        List<App> out=new ArrayList<>();Set<String> seen=new HashSet<>();PackageManager pm=context.getPackageManager();
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for(ResolveInfo item:pm.queryIntentActivities(query,0)){
            String pkg=item.activityInfo.packageName;
            if(pkg.equals(context.getPackageName())||!seen.add(pkg))continue;
            try{
                String name=item.loadLabel(pm).toString();
                Drawable icon=item.loadIcon(pm), banner=item.activityInfo.loadBanner(pm);
                if(banner==null)banner=pm.getApplicationBanner(pkg);
                out.add(new App(pkg,name,bitmap(icon,112,112),banner==null?null:bitmap(banner,320,180)));
            }catch(RuntimeException|PackageManager.NameNotFoundException ignored){}
        }
        out.sort(Comparator.comparing(App::name,String.CASE_INSENSITIVE_ORDER));return out;
    }
    private static Bitmap bitmap(Drawable source,int width,int height){
        if(source==null)return null;
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);
        float scale=Math.min((float)width/Math.max(1,source.getIntrinsicWidth()),(float)height/Math.max(1,source.getIntrinsicHeight()));
        int w=(int)(source.getIntrinsicWidth()*scale),h=(int)(source.getIntrinsicHeight()*scale);
        if(w<=0||h<=0){w=width;h=height;}
        source.setBounds((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2);source.draw(canvas);return bitmap;
    }
    static boolean launch(Context context,String pkg){
        Intent launch=context.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if(launch==null)return false;
        try{context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));RecentApps.record(context,pkg);return true;}catch(RuntimeException e){return false;}
    }
    /** Pinned/preferred apps lead; every other launchable TV app remains reachable. */
    static List<App> dock(List<App> apps,List<String> pins,boolean explicitlySet){
        List<App> out=new ArrayList<>();
        if(explicitlySet){for(String pin:pins)for(App app:apps)if(app.pkg.equals(pin)&&!out.contains(app))out.add(app);}
        else{
            String[] preferred={"com.google.android.youtube.tv","com.netflix.ninja","com.amazon.amazonvideo.livingroom","com.disney.disneyplus","com.google.android.videos"};
            for(String pkg:preferred)for(App app:apps)if(app.pkg.equals(pkg)&&!out.contains(app))out.add(app);
        }
        for(App app:apps)if(!out.contains(app))out.add(app);return out;
    }
}
