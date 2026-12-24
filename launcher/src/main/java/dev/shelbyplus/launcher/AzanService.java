package dev.shelbyplus.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;
import java.io.File;

/**
 * Plays azan once, in the foreground, while pausing other media through transient audio focus.
 * Stops on completion, BACK/OK on Home, the notification action, when another app takes audio
 * focus for good, or after seven minutes at most.
 */
public final class AzanService extends Service {
    record Playing(String key,String label,long at,String zone) {}
    private static final String EXTRA_KEY="key",EXTRA_LABEL="label",EXTRA_AT="at",EXTRA_ZONE="zone";
    private static final String CHANNEL="azan";
    private static final long MAX_MS=7*60_000L;
    private static volatile Playing current;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private AudioFocusRequest focus;
    private float volume=1f;

    static Playing current(){return current;}
    // For the azan screen: where playback is, which words are being called, and how it ended.
    private static volatile long positionMs,durationMs;private static volatile long[] segments;
    private static volatile boolean fajr,completed,mediaWasPlaying;
    static long position(){return positionMs;}
    static long duration(){return durationMs;}
    static long[] segments(){return segments;}
    static boolean fajr(){return fajr;}
    /** True after the last azan finished on its own (not stopped). */
    static boolean completed(){return completed;}
    /** Something else (a video) was playing when the azan began; it is paused by audio focus. */
    static boolean mediaWasPlaying(){return mediaWasPlaying;}
    static void start(Context c,String key,String label,long at,String zone){
        Intent intent=new Intent(c,AzanService.class).putExtra(EXTRA_KEY,key).putExtra(EXTRA_LABEL,label).putExtra(EXTRA_AT,at).putExtra(EXTRA_ZONE,zone);
        try{c.startForegroundService(intent);}catch(RuntimeException ignored){}
    }
    static void stop(Context c){try{c.stopService(new Intent(c,AzanService.class));}catch(RuntimeException ignored){}}

    @Override public IBinder onBind(Intent intent){return null;}
    private static volatile boolean running;
    /** True while an azan is playing (the radio uses it to say why it paused). */
    static boolean isRunning(){return running;}
    @Override public int onStartCommand(Intent intent,int flags,int id){running=true;
        String key=intent==null?null:intent.getStringExtra(EXTRA_KEY),label=intent==null?null:intent.getStringExtra(EXTRA_LABEL);
        if(label==null)label="Solat";
        String zone=intent==null||intent.getStringExtra(EXTRA_ZONE)==null?"":intent.getStringExtra(EXTRA_ZONE);
        goForeground(label,zone); // Always first: Android requires it within seconds of startForegroundService.
        if(intent==null||key==null){stopSelf();return START_NOT_STICKY;}
        if(player!=null)return START_NOT_STICKY; // Already playing; never overlap two azans.
        AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        mediaWasPlaying=audio!=null&&audio.isMusicActive();completed=false;positionMs=0;durationMs=0;segments=null;
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(change->{if(change==AudioManager.AUDIOFOCUS_LOSS)stopSelf();},handler).build();
        if(audio==null||audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){focus=null;stopSelf();return START_NOT_STICKY;}
        current=new Playing(key,label,intent.getLongExtra(EXTRA_AT,System.currentTimeMillis()),zone);
        AzanSound.Source chosen=AzanSound.forPrayer(this,key);
        fajr=chosen!=null&&((chosen.file()!=null&&chosen.file().equals(AzanSound.file(this,AzanSound.FAJR)))||AzanSound.ASSET_FAJR.equals(chosen.asset()));
        if(chosen!=null){boolean f=fajr;android.content.Context app=getApplicationContext();new Thread(()->{long[] t=AzanEnvelope.timing(app,chosen,f);if(current!=null)segments=t;},"shelby-azan-timing").start();}
        handler.post(this::tick);
        showScreen();
        volume=new LauncherPreferences(this).azanVolume()/100f;
        if(chosen==null||!play(chosen,attributes))playChime(attributes);
        handler.postDelayed(this::stopSelf,MAX_MS);
        if(!"test".equals(key))Toast.makeText(this,"Masuk waktu "+label,Toast.LENGTH_LONG).show();
        return START_NOT_STICKY;
    }
    private boolean play(AzanSound.Source source,AudioAttributes attributes){
        release();
        try{
            MediaPlayer next=new MediaPlayer();player=next;next.setAudioAttributes(attributes);
            if(source.asset()!=null){try(android.content.res.AssetFileDescriptor fd=getAssets().openFd(source.asset())){next.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());}}
            else next.setDataSource(source.file().getAbsolutePath());
            next.setOnPreparedListener(p->{p.setVolume(0,0);p.start();fadeIn(p,0);});next.setOnCompletionListener(p->{completed=true;stopSelf();});
            boolean custom=source.file()==null||!source.file().getName().startsWith("azan-chime");
            next.setOnErrorListener((p,what,extra)->{if(custom)handler.post(()->playChime(attributes));else stopSelf();return true;});
            next.prepareAsync();return true;
        }catch(Exception e){release();return false;}
    }
    private void tick(){
        MediaPlayer p=player;
        if(p!=null)try{if(p.isPlaying()){positionMs=p.getCurrentPosition();durationMs=p.getDuration();}}catch(RuntimeException ignored){}
        if(current!=null)handler.postDelayed(this::tick,250);
    }
    /** The azan screen over whatever is showing (Shelby+ is the Home app, which Android lets do this). */
    private void showScreen(){
        android.os.PowerManager power=(android.os.PowerManager)getSystemService(POWER_SERVICE);
        if(power!=null&&!power.isInteractive())return;
        try{startActivity(new Intent(this,AzanActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION));}catch(RuntimeException ignored){}
    }
    private void playChime(AudioAttributes attributes){
        try{if(play(new AzanSound.Source(AzanSound.chime(this),null),attributes))return;}catch(Exception ignored){}
        stopSelf();
    }
    /** Rise to the chosen level over about three seconds, never a sudden blast. */
    private void fadeIn(MediaPlayer target,int step){
        if(target!=player)return;float level=volume*Math.min(1f,(step+1)/15f);
        try{target.setVolume(level,level);}catch(RuntimeException e){return;}
        if(step<14)handler.postDelayed(()->fadeIn(target,step+1),200);
    }
    private void release(){if(player!=null){try{player.release();}catch(RuntimeException ignored){}player=null;}}
    private void goForeground(String label,String zone){
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(manager!=null)manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Azan",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getBroadcast(this,42,new Intent(this,AzanAlarmReceiver.class).setAction(AzanScheduler.ACTION_STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.launcher_icon).setContentTitle("Masuk waktu "+label)
            .setContentText(zone.isEmpty()?"Shelby+":"Shelby+  ·  "+zone).setOngoing(true).setCategory(Notification.CATEGORY_ALARM)
            .addAction(new Notification.Action.Builder(null,"Hentikan",stop).build()).build();
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q)startForeground(7,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(7,notification);
    }
    @Override public void onDestroy(){running=false;
        current=null;handler.removeCallbacksAndMessages(null);release();
        if(focus!=null){AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);if(audio!=null)audio.abandonAudioFocusRequest(focus);focus=null;}
        super.onDestroy();
    }
}
