package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Typeface;
import java.util.HashMap;
import java.util.Map;

/**
 * Inter everywhere (bundled, OFL; subset to Latin), instead of each TV's own Roboto build: the same clean,
 * Apple-like letters and tabular figures on every set. Family names stay the Android ones the code already uses.
 */
final class Fonts {
    private Fonts(){}
    private static AssetManager assets;
    private static final Map<String,Typeface> CACHE=new HashMap<>();
    static void init(Context c){if(assets==null)assets=c.getApplicationContext().getAssets();}

    static Typeface of(String family,int style){
        String file=file(family,style);
        if(assets==null||file==null)return Typeface.create(family,style);
        synchronized(CACHE){
            Typeface t=CACHE.get(file);
            if(t==null){try{t=Typeface.createFromAsset(assets,"fonts/"+file);}catch(RuntimeException e){t=Typeface.create(family,style);}CACHE.put(file,t);}
            return t;
        }
    }
    /** Android family + style → Inter weight file. Thin is drawn as ExtraLight: Inter's Thin is too faint on a TV. */
    static String file(String family,int style){
        boolean bold=(style&Typeface.BOLD)!=0;String f=family==null?"sans-serif":family;
        switch(f){
            case "sans-serif-thin": return bold?"Inter-Light.otf":"Inter-ExtraLight.otf";
            case "sans-serif-light": return bold?"Inter-Medium.otf":"Inter-Light.otf";
            case "sans-serif-medium": return bold?"Inter-SemiBold.otf":"Inter-Medium.otf";
            case "sans-serif": case "sans-serif-condensed": return bold?"Inter-SemiBold.otf":"Inter-Regular.otf";
            default: return null; // monospace, serif…: leave to the system
        }
    }
}
