package dev.shelbyplus.launcher;

import android.content.Context;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Keeps the last crash on the TV itself, so it can be read on screen without ADB. */
final class CrashLog {
    private CrashLog(){}
    static String describe(Context c,Throwable error){
        StringWriter out=new StringWriter();PrintWriter writer=new PrintWriter(out);
        writer.println("Shelby+ "+versionName(c)+"  ·  Android "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")  ·  "+Build.MANUFACTURER+" "+Build.MODEL);
        error.printStackTrace(writer);writer.flush();String text=out.toString();
        return text.length()>6000?text.substring(0,6000)+"\n…":text;
    }
    private static String versionName(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Throwable e){return "?";}}
    private static File file(Context c){return new File(c.getFilesDir(),"last-crash.txt");}
    static void save(Context c,Throwable error){
        try(FileOutputStream out=new FileOutputStream(file(c))){out.write(describe(c,error).getBytes(StandardCharsets.UTF_8));}catch(Throwable ignored){}
    }
    /** The crash from a previous run, once; empty when there is none. */
    static String takePrevious(Context c){
        File f=file(c);if(!f.isFile())return "";
        try{String text=new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);f.delete();return text.length()>1800?text.substring(0,1800)+"\n…":text;}catch(Throwable e){f.delete();return "";}
    }
    /** Installed once per process by {@link ShelbyApp}: record, then let Android handle the crash. */
    static void install(Context app){
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{save(app,error);if(previous!=null)previous.uncaughtException(thread,error);});
    }
}
