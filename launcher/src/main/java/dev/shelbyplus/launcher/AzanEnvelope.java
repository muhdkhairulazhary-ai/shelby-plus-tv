package dev.shelbyplus.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/**
 * Decodes an azan recording once to a loudness curve (100 ms frames) and caches where each line
 * starts, so the azan screen can show the words being called. Runs off the main thread.
 */
final class AzanEnvelope {
    private AzanEnvelope(){}
    static final int FRAME_MS=100;

    /** Cached or freshly computed line timings for this recording; null if it does not split cleanly. */
    static long[] timing(Context c,AzanSound.Source source,boolean fajr){
        if(source==null)return null;
        String key=key(c,source,fajr);if(key==null)return null;
        SharedPreferences cache=c.getSharedPreferences("azan-timing",Context.MODE_PRIVATE);
        if(cache.contains(key))return AzanTiming.decode(cache.getString(key,""));
        long[] segments=null;
        try{float[] db=decode(c,source);segments=AzanTiming.segment(db,FRAME_MS,fajr);}catch(Exception ignored){}
        cache.edit().putString(key,AzanTiming.encode(segments)).apply();
        return segments;
    }
    /** Prepare the timing for a just-saved recording in the background. */
    static void prepare(Context c,String kind){
        Context app=c.getApplicationContext();
        new Thread(()->{try{AzanSound.Source s=new AzanSound.Source(AzanSound.file(app,kind),null);timing(app,s,AzanSound.FAJR.equals(kind));}catch(RuntimeException ignored){}},"shelby-azan-timing").start();
    }
    private static String key(Context c,AzanSound.Source s,boolean fajr){
        if(s.file()!=null){if(!s.file().isFile())return null;return "f:"+s.file().getName()+":"+s.file().length()+":"+s.file().lastModified()+":"+fajr;}
        try(AssetFileDescriptor fd=c.getAssets().openFd(s.asset())){return "a:"+s.asset()+":"+fd.getLength()+":"+fajr;}catch(Exception e){return null;}
    }

    static float[] decode(Context c,AzanSound.Source source)throws Exception{
        MediaExtractor extractor=new MediaExtractor();MediaCodec codec=null;
        try{
            if(source.file()!=null)extractor.setDataSource(source.file().getAbsolutePath());
            else try(AssetFileDescriptor fd=c.getAssets().openFd(source.asset())){extractor.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());}
            int track=-1;MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++){MediaFormat f=extractor.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/")){track=i;format=f;break;}}
            if(track<0)return null;
            extractor.selectTrack(track);
            int rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=Math.max(1,format.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));codec.configure(format,null,null,0);codec.start();
            FloatList out=new FloatList();double sum=0;long count=0;long frame=(long)rate*FRAME_MS/1000;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean inputDone=false,outputDone=false;long started=System.currentTimeMillis();
            while(!outputDone&&System.currentTimeMillis()-started<60_000&&out.size<8*60*1000/FRAME_MS){
                if(!inputDone){int in=codec.dequeueInputBuffer(10_000);
                    if(in>=0){ByteBuffer b=codec.getInputBuffer(in);int n=b==null?-1:extractor.readSampleData(b,0);
                        if(n<0){codec.queueInputBuffer(in,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}
                        else{codec.queueInputBuffer(in,0,n,extractor.getSampleTime(),0);extractor.advance();}}}
                int o=codec.dequeueOutputBuffer(info,10_000);
                if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat f=codec.getOutputFormat();channels=Math.max(1,f.getInteger(MediaFormat.KEY_CHANNEL_COUNT));rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);frame=(long)rate*FRAME_MS/1000;continue;}
                if(o<0)continue;
                ByteBuffer pcm=codec.getOutputBuffer(o);
                if(pcm!=null&&info.size>0){
                    pcm.position(info.offset);pcm.limit(info.offset+info.size);ShortBuffer s=pcm.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                    while(s.remaining()>=channels){double mono=0;for(int ch=0;ch<channels;ch++)mono+=s.get();mono/=channels;sum+=mono*mono;count++;
                        if(count>=frame){out.add((float)(20*Math.log10(Math.sqrt(sum/count)+1)));sum=0;count=0;}}
                }
                codec.releaseOutputBuffer(o,false);
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)outputDone=true;
            }
            return out.toArray();
        }finally{
            if(codec!=null)try{codec.stop();codec.release();}catch(RuntimeException ignored){}
            extractor.release();
        }
    }
    private static final class FloatList{float[] v=new float[4096];int size;void add(float f){if(size==v.length)v=java.util.Arrays.copyOf(v,size*2);v[size++]=f;}float[] toArray(){return java.util.Arrays.copyOf(v,size);}}
}
