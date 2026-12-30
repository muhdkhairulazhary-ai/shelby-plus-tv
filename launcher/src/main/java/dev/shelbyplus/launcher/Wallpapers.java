package dev.shelbyplus.launcher;

import android.content.Context;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Built-in scenes plus one custom picture (from USB picker or the phone remote). */
final class Wallpapers {
    static final String AUTO="auto",AUTO_MY="auto-my",CUSTOM="custom",NONE="none";
    /** Bumped when the custom picture or the mode changes, so Home reloads. */
    static volatile int version;
    private Wallpapers(){}
    static File customFile(Context c){return new File(c.getFilesDir(),"wallpaper-custom.img");}
    static String asset(String scene){return "wall-"+scene+".webp";}
    /** Saves an uploaded picture only if Android can decode it as an image. */
    static void saveCustom(Context c,InputStream in,long max)throws IOException{
        File target=customFile(c),temp=new File(c.getFilesDir(),"wallpaper-custom.tmp");long total=0;
        try(OutputStream out=new FileOutputStream(temp)){byte[] b=new byte[64*1024];int n;while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("Gambar terlalu besar");out.write(b,0,n);}}
        catch(IOException e){temp.delete();throw e;}
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(temp.getAbsolutePath(),o);
        if(o.outWidth<64||o.outHeight<64){temp.delete();throw new IOException("Bukan gambar yang sah (cuba JPG atau PNG)");}
        if(!temp.renameTo(target)){temp.delete();throw new IOException("Gambar tidak dapat disimpan");}
        new LauncherPreferences(c).wallpaperMode(CUSTOM);version++;
    }
}
