package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.util.ArrayList;
import java.util.List;

/**
 * "Jadikan Home" in one press (Mockup E): through the TV's own ADB, make Shelby+ the Home app,
 * switch off the Google TV launcher so it cannot take Home back, and on Google TV also its
 * recovery screen (which otherwise appears when that launcher is off). Everything switched off is
 * remembered so {@link #restore} can switch it back on before a system update or factory reset.
 */
final class HomeSetup {
    private HomeSetup(){}
    /** Launchers that take the Home button back if left on. */
    static final String[] LAUNCHERS={"com.google.android.apps.tv.launcherx","com.google.android.tvlauncher"};
    /** Google TV shows this "recovery" screen on Home when its launcher is off. */
    static final String RECOVERY="com.google.android.tungsten.setupwraith";
    static final int CONNECT=0,SET_HOME=1,LAUNCHER=2,RECOVERY_STEP=3,TEST=4;
    static final int WAITING=0,RUNNING=1,DONE=2,FAILED=3,SKIPPED=4;

    interface Progress { void step(int step,int state,String note); void finished(String problem); }

    static boolean isHome(Context c){
        try{ResolveInfo r=c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
            return r!=null&&r.activityInfo!=null&&c.getPackageName().equals(r.activityInfo.packageName);}catch(RuntimeException e){return false;}
    }
    static boolean installed(Context c,String pkg){
        try{return c.getPackageManager().getApplicationInfo(pkg,0).enabled;}catch(PackageManager.NameNotFoundException|RuntimeException e){return false;}
    }
    /** Launchers on this TV that are still switched on. */
    static List<String> activeLaunchers(Context c){List<String> out=new ArrayList<>();for(String p:LAUNCHERS)if(installed(c,p))out.add(p);return out;}

    static void run(Context context,Progress progress){
        Context c=context.getApplicationContext();AdbTools adb=AdbTools.get(c);
        progress.step(CONNECT,RUNNING,"Jika TV bertanya, pilih Benarkan");
        Runnable afterConnect=()->{
            progress.step(CONNECT,DONE,"bersambung");progress.step(SET_HOME,RUNNING,"set-home-activity");
            adb.shell(AdbPolicy.setHome(c.getPackageName()+"/.MainActivity"),r->{
                String problem=r.ok()?AdbPolicy.outcome(r.output()):r.error();
                if(!problem.isEmpty()){progress.step(SET_HOME,FAILED,problem);progress.finished(problem);return;}
                progress.step(SET_HOME,DONE,"Shelby+ kini Home");
                disableNext(c,adb,activeLaunchers(c),0,progress);
            });
        };
        if(adb.connected())afterConnect.run();
        else adb.connect(error->{if(error!=null){progress.step(CONNECT,FAILED,"belum dibenarkan");progress.finished(error);}else afterConnect.run();});
    }
    private static void disableNext(Context c,AdbTools adb,List<String> launchers,int at,Progress progress){
        if(at>=launchers.size()){
            if(launchers.isEmpty())progress.step(LAUNCHER,SKIPPED,"tiada launcher lain");else progress.step(LAUNCHER,DONE,"dimatikan");
            // Only Google TV has the recovery screen, and only once its launcher is off.
            boolean googleTv=launchers.contains(LAUNCHERS[0]);
            if(!googleTv||!installed(c,RECOVERY)){progress.step(RECOVERY_STEP,SKIPPED,googleTv?"tiada":"bukan Google TV");progress.step(TEST,RUNNING,"tekan Home pada remote");progress.finished(null);return;}
            progress.step(RECOVERY_STEP,RUNNING,"setupwraith");
            adb.shell(AdbPolicy.disable(RECOVERY),r->{String problem=r.ok()?AdbPolicy.outcome(r.output()):r.error();
                if(problem.isEmpty()){remember(c,RECOVERY);progress.step(RECOVERY_STEP,DONE,"dimatikan");progress.step(TEST,RUNNING,"tekan Home pada remote");progress.finished(null);return;}
                // The TV refused: with its launcher off, Home would land on the recovery screen. Put the launcher back.
                progress.step(RECOVERY_STEP,FAILED,"TV tidak benarkan");
                adb.shell(AdbPolicy.enable(LAUNCHERS[0]),back->{forget(c,LAUNCHERS[0]);progress.step(LAUNCHER,SKIPPED,"dihidupkan semula");
                    progress.step(TEST,RUNNING,"tekan Home pada remote");progress.finished(null);});});
            return;
        }
        String pkg=launchers.get(at);progress.step(LAUNCHER,RUNNING,pkg.substring(pkg.lastIndexOf('.')+1));
        adb.shell(AdbPolicy.disable(pkg),r->{String problem=r.ok()?AdbPolicy.outcome(r.output()):r.error();
            if(!problem.isEmpty()){progress.step(LAUNCHER,FAILED,problem);progress.step(RECOVERY_STEP,SKIPPED,"");progress.step(TEST,RUNNING,"tekan Home pada remote");progress.finished(null);return;}
            remember(c,pkg);disableNext(c,adb,launchers,at+1,progress);});
    }
    private static void forget(Context c,String pkg){
        LauncherPreferences p=new LauncherPreferences(c);List<String> list=new ArrayList<>(p.homeDisabled());list.remove(pkg);p.homeDisabled(list);
    }
    private static void remember(Context c,String pkg){
        LauncherPreferences p=new LauncherPreferences(c);List<String> list=new ArrayList<>(p.homeDisabled());if(!list.contains(pkg))list.add(pkg);p.homeDisabled(list);
    }
    /** Switch the original launcher (and recovery screen) back on. */
    static void restore(Context context,java.util.function.Consumer<String> done){
        Context c=context.getApplicationContext();AdbTools adb=AdbTools.get(c);LauncherPreferences p=new LauncherPreferences(c);
        List<String> list=new ArrayList<>(p.homeDisabled());
        // Even with nothing remembered (set up by hand), switch the usual ones back on.
        if(list.isEmpty()){for(String l:LAUNCHERS)list.add(l);list.add(RECOVERY);}
        Runnable go=()->enableNext(adb,list,0,p,done);
        if(adb.connected())go.run();else adb.connect(error->{if(error!=null)done.accept(error);else go.run();});
    }
    private static void enableNext(AdbTools adb,List<String> list,int at,LauncherPreferences p,java.util.function.Consumer<String> done){
        if(at>=list.size()){p.homeDisabled(new ArrayList<>());done.accept(null);return;}
        adb.shell(AdbPolicy.enable(list.get(at)),r->enableNext(adb,list,at+1,p,done));
    }
}
