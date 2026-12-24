package dev.shelbyplus.launcher;

import android.content.Context;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Azan audio files chosen by the user are copied into private storage, so playback never depends
 * on a USB stick or a revoked picker permission. Out of the box, a freely licensed recording from
 * Wikimedia Commons is downloaded once onto the TV (nothing is bundled in the APK or the repo);
 * until then, or if the user prefers, a gentle generated chime is used.
 */
final class AzanSound {
    static final String DEFAULT="default",FAJR="fajr";
    private static final long MAX_BYTES=40L*1024*1024;
    private AzanSound(){}

    static File file(Context c,String kind){return new File(c.getFilesDir(),"azan-"+kind+".audio");}
    static boolean has(Context c,String kind){File f=file(c,kind);return f.isFile()&&f.length()>0;}
    static final String ASSET_DEFAULT="azan.mp3",ASSET_FAJR="azan-subuh.mp3";
    /** A file in private storage or an asset bundled from launcher/local-azan at build time. */
    record Source(File file,String asset) {}
    /**
     * Subuh: picked Subuh file, bundled Subuh, then the general sound. Others: picked file,
     * bundled azan. Null means the generated chime.
     */
    static Source forPrayer(Context c,String key){
        if(PrayerTimes.KEYS[0].equals(key)){
            if(has(c,FAJR))return new Source(file(c,FAJR),null);
            if(hasAsset(c,ASSET_FAJR))return new Source(null,ASSET_FAJR);
        }
        if(has(c,DEFAULT))return new Source(file(c,DEFAULT),null);
        if(hasAsset(c,ASSET_DEFAULT))return new Source(null,ASSET_DEFAULT);
        return null;
    }
    static boolean hasAsset(Context c,String name){
        try(android.content.res.AssetFileDescriptor fd=c.getAssets().openFd(name)){return fd.getLength()>0;}catch(IOException|RuntimeException e){return false;}
    }
    static void copy(Context c,Uri source,String kind)throws IOException{
        try(InputStream in=c.getContentResolver().openInputStream(source)){
            if(in==null)throw new IOException("Fail tidak dapat dibuka");
            copy(c,in,kind);
        }
    }
    static final long MAX_UPLOAD=MAX_BYTES;
    /** Saves an audio stream (picker or phone upload) only if it really is audio. */
    static void copy(Context c,InputStream in,String kind)throws IOException{
        File target=file(c,kind),temp=new File(c.getFilesDir(),"azan-"+kind+".tmp");long total=0;
        try(OutputStream out=new FileOutputStream(temp)){
            byte[] buffer=new byte[64*1024];int count;
            while((count=in.read(buffer))!=-1){total+=count;if(total>MAX_BYTES)throw new IOException("Fail terlalu besar (had 40 MB)");out.write(buffer,0,count);}
        }catch(IOException|RuntimeException e){temp.delete();throw e instanceof IOException?(IOException)e:new IOException("Fail tidak dapat dibaca",e);}
        if(total==0){temp.delete();throw new IOException("Fail kosong");}
        if(!playable(temp)){temp.delete();throw new IOException("Bukan fail audio yang boleh dimainkan (cuba MP3 atau M4A)");}
        if(!temp.renameTo(target)){temp.delete();throw new IOException("Fail tidak dapat disimpan");}
    }
    /** Rejects e.g. an HTML page saved as .mp3 by a download site. */
    static boolean playable(File f){
        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
        try{r.setDataSource(f.getAbsolutePath());String audio=r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO);String ms=r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            return "yes".equals(audio)||(ms!=null&&Long.parseLong(ms)>0);}
        catch(RuntimeException e){return false;}
        finally{try{r.release();}catch(Exception ignored){}}
    }
    static long durationMs(File f){
        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
        try{r.setDataSource(f.getAbsolutePath());String ms=r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);return ms==null?0:Long.parseLong(ms);}
        catch(RuntimeException e){return 0;}
        finally{try{r.release();}catch(Exception ignored){}}
    }
    static void clear(Context c,String kind){file(c,kind).delete();}

    /** A freely licensed azan on Wikimedia Commons; credit is shown wherever it can be picked. */
    record Voice(String id,String name,String credit,String url) {}
    static final Voice[] VOICES={
        new Voice("beautiful","Beautiful adhan","Adam-synagda · Wikimedia Commons · CC0","https://upload.wikimedia.org/wikipedia/commons/b/b0/Beautiful_adhan.ogg"),
        new Voice("azeez","Aaqib Azeez","Atcovi · Wikimedia Commons · CC BY-SA 4.0","https://upload.wikimedia.org/wikipedia/commons/7/7d/The_Adhan_-_Muslim_Call_to_Prayer_-_Aaqib_Azeez.mp3"),
        new Voice("calling","Muslim calling to prayer","Wikimedia Commons · CC0","https://upload.wikimedia.org/wikipedia/commons/a/a9/Muslim_calling_to_prayer.ogg"),
    };
    /** Subuh, with "as-solatu khairum minan naum": a public-domain recording from Doha (Internet Archive). */
    static final Voice FAJR_VOICE=new Voice("doha-fajr","Subuh · Doha, Qatar","Internet Archive · domain awam","https://archive.org/download/adhan.recordings.from.doha.qatar/Adhan_Doha_Qatar_01_Fajr_Adhan.ogg");
    static Voice voice(String id){for(Voice v:VOICES)if(v.id().equals(id))return v;return null;}
    /** Downloads a voice into private storage (same checks as a picked file). Run off the main thread. */
    static void download(Context c,Voice v,String kind)throws IOException{
        javax.net.ssl.HttpsURLConnection http=(javax.net.ssl.HttpsURLConnection)new java.net.URL(v.url()).openConnection();
        http.setConnectTimeout(10_000);http.setReadTimeout(20_000);http.setInstanceFollowRedirects(true);
        http.setRequestProperty("User-Agent","ShelbyPlusLauncher (https://github.com/muhdkhairulazhary-ai/shelby-plus-tv) azan download");
        try{
            if(http.getResponseCode()!=200)throw new IOException("Muat turun gagal ("+http.getResponseCode()+")");
            String type=http.getContentType();if(type!=null&&!type.startsWith("audio/")&&!type.startsWith("application/ogg")&&!type.startsWith("video/ogg"))throw new IOException("Bukan fail audio");
            try(InputStream in=http.getInputStream()){copy(c,in,kind);}
        }finally{http.disconnect();}
    }

    /** A soft three-note bell, written once as a small WAV in private storage. */
    static File chime(Context c)throws IOException{
        File f=new File(c.getFilesDir(),"azan-chime-v1.wav");if(f.isFile()&&f.length()>44)return f;
        int rate=22050;double[] notes={783.99,659.25,523.25};double gap=.85,tail=2.6,repeatAt=4.2;
        int samples=(int)(rate*(repeatAt+gap*2+tail));float[] mix=new float[samples];
        for(int round=0;round<2;round++)for(int n=0;n<notes.length;n++){
            int start=(int)(rate*(round*repeatAt+n*gap));
            for(int i=0;start+i<samples&&i<rate*tail;i++){
                double t=(double)i/rate,env=Math.min(1,t/.006)*Math.exp(-t/.75),f0=notes[n];
                double v=Math.sin(2*Math.PI*f0*t)+.35*Math.sin(2*Math.PI*f0*2.0*t)*Math.exp(-t/.35)+.12*Math.sin(2*Math.PI*f0*2.76*t)*Math.exp(-t/.2);
                mix[start+i]+=(float)(v*env);
            }
        }
        float peak=1e-6f;for(float v:mix)peak=Math.max(peak,Math.abs(v));
        ByteArrayOutputStream pcm=new ByteArrayOutputStream(samples*2);
        for(float v:mix){int s=Math.round(v/peak*.55f*32767);pcm.write(s&0xff);pcm.write((s>>8)&0xff);}
        byte[] data=pcm.toByteArray();File temp=new File(c.getFilesDir(),"azan-chime.tmp");
        try(OutputStream out=new FileOutputStream(temp)){
            out.write(new byte[]{'R','I','F','F'});le32(out,36+data.length);out.write(new byte[]{'W','A','V','E','f','m','t',' '});
            le32(out,16);le16(out,1);le16(out,1);le32(out,rate);le32(out,rate*2);le16(out,2);le16(out,16);
            out.write(new byte[]{'d','a','t','a'});le32(out,data.length);out.write(data);
        }
        if(!temp.renameTo(f))throw new IOException("Bunyi asas tidak dapat disimpan");return f;
    }
    private static void le32(OutputStream out,int v)throws IOException{out.write(v&0xff);out.write((v>>8)&0xff);out.write((v>>16)&0xff);out.write((v>>24)&0xff);}
    private static void le16(OutputStream out,int v)throws IOException{out.write(v&0xff);out.write((v>>8)&0xff);}
}
