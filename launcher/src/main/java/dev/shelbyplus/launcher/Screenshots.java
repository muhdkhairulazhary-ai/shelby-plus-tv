package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * TV screenshots requested from the phone remote. Home alone is captured instantly from
 * Shelby+'s own window; anything else uses Android's screen-capture consent, which the user
 * confirms on the TV each time. Only the last few pictures are kept, in private cache.
 */
final class Screenshots {
    enum Status {IDLE,WAITING,READY,ERROR}
    private static Status status=Status.IDLE;
    private static String message="",id="";
    private static long requestedAt;
    /** Set by MainActivity while Home is in front with no dialog: captures its own window. */
    interface HomeCapture {boolean capture();}
    static volatile HomeCapture home;
    private Screenshots(){}

    static synchronized String[] state(){return new String[]{status.name().toLowerCase(java.util.Locale.ROOT),message,id};}
    static synchronized boolean busy(){return status==Status.WAITING&&System.currentTimeMillis()-requestedAt<45_000;}
    static void request(Context c){
        synchronized(Screenshots.class){if(busy())return;status=Status.WAITING;message="Mengambil gambar skrin…";requestedAt=System.currentTimeMillis();}
        HomeCapture h=home;
        if(h!=null&&h.capture())return;
        synchronized(Screenshots.class){message="Tekan “Mula” / OK pada skrin TV untuk benarkan tangkapan";}
        try{c.startActivity(new Intent(c,ScreenshotActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));}
        catch(RuntimeException e){fail("Android tidak membenarkan tangkapan skrin dari latar belakang");}
    }
    static synchronized void fail(String why){status=Status.ERROR;message=why;}
    static void save(Context c,Bitmap bitmap){
        try{
            File dir=new File(c.getCacheDir(),"screenshots");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Storan penuh");
            String name="shelby-tv-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.ROOT).format(new java.util.Date());
            File out=new File(dir,name+".png");
            try(FileOutputStream f=new FileOutputStream(out)){bitmap.compress(Bitmap.CompressFormat.PNG,100,f);}
            File[] all=dir.listFiles((d,n)->n.endsWith(".png"));
            if(all!=null&&all.length>5){Arrays.sort(all,(a,b)->Long.compare(a.lastModified(),b.lastModified()));for(int i=0;i<all.length-5;i++)all[i].delete();}
            synchronized(Screenshots.class){status=Status.READY;message="Siap";id=name;}
        }catch(Exception e){fail("Gambar tidak dapat disimpan");}
        finally{bitmap.recycle();}
    }
    /** The PNG for a ready id, or null. Ids are generated here, so no path tricks are possible. */
    static File file(Context c,String id){
        if(id==null||!id.matches("shelby-tv-[0-9]{8}-[0-9]{6}"))return null;
        File f=new File(new File(c.getCacheDir(),"screenshots"),id+".png");return f.isFile()?f:null;
    }
}
