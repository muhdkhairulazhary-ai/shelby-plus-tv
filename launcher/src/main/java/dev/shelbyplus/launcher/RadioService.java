package dev.shelbyplus.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONObject;

/**
 * Plays one live radio stream in the foreground, with a MediaSession so the Home mini player, the TV and the phone
 * remote can control it. Azan takes transient audio focus: the radio pauses and resumes by itself afterwards.
 */
public final class RadioService extends Service {
    private static final String CHANNEL="radio",ACTION_PLAY="play",ACTION_TOGGLE="toggle",ACTION_STOP="stop",ACTION_NEXT="next",ACTION_PREV="prev";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    interface Listener { void changed(); }
    private static final List<Listener> LISTENERS=new CopyOnWriteArrayList<>();
    private static volatile RadioStations.Station current;
    private static volatile boolean playing,buffering,pausedForAzan;
    private static volatile String error="";
    private static volatile MediaSession.Token token;
    private static volatile Bitmap art;

    static RadioStations.Station current(){return current;}
    static boolean playing(){return playing;}
    static boolean buffering(){return buffering;}
    static boolean pausedForAzan(){return pausedForAzan;}
    static String error(){return error;}
    static boolean active(){return current!=null;}
    static void listen(Listener l){LISTENERS.add(l);}
    static void unlisten(Listener l){LISTENERS.remove(l);}
    private static void notifyChanged(){MAIN.post(()->{for(Listener l:LISTENERS)l.changed();});}
    /** Our own session, for the Home mini player (works without notification-listener access). */
    static MediaController controller(Context c){MediaSession.Token t=token;if(t==null||current==null)return null;try{return new MediaController(c,t);}catch(RuntimeException e){return null;}}
    static void artwork(Bitmap b){art=b;}

    static void play(Context c,RadioStations.Station s){current=s;buffering=true;playing=false;error="";notifyChanged(); // Now Playing opens before the service starts
        send(c,new Intent(c,RadioService.class).setAction(ACTION_PLAY).putExtra("station",s.json().toString()));}
    static void toggle(Context c){if(current!=null)send(c,new Intent(c,RadioService.class).setAction(ACTION_TOGGLE));}
    static void stop(Context c){if(current!=null)send(c,new Intent(c,RadioService.class).setAction(ACTION_STOP));}
    static void next(Context c,int dir){if(current!=null)send(c,new Intent(c,RadioService.class).setAction(dir>0?ACTION_NEXT:ACTION_PREV));}
    private static void send(Context c,Intent i){try{c.startForegroundService(i);}catch(RuntimeException ignored){}}

    private MediaPlayer player;private MediaSession session;private AudioManager audio;private AudioFocusRequest focus;
    private boolean resumeOnGain;private int attempt;

    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();audio=getSystemService(AudioManager.class);
        session=new MediaSession(this,"ShelbyRadio");
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resume();}
            @Override public void onPause(){pause(false);}
            @Override public void onStop(){shutdown();}
            @Override public void onSkipToNext(){step(1);}
            @Override public void onSkipToPrevious(){step(-1);}
        });
        Intent open=new Intent(this,MainActivity.class).putExtra("radio_now",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        session.setSessionActivity(PendingIntent.getActivity(this,41,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        session.setActive(true);token=session.getSessionToken();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        foreground();
        String action=intent==null?null:intent.getAction();
        if(ACTION_PLAY.equals(action)){
            RadioStations.Station s=null;try{s=RadioStations.fromJson(new JSONObject(intent.getStringExtra("station")));}catch(Exception ignored){}
            if(s!=null)start(s);
        }else if(ACTION_TOGGLE.equals(action)){if(playing||buffering)pause(false);else resume();}
        else if(ACTION_STOP.equals(action))shutdown();
        else if(ACTION_NEXT.equals(action))step(1);
        else if(ACTION_PREV.equals(action))step(-1);
        else if(current==null)shutdown();
        return START_NOT_STICKY;
    }
    private void start(RadioStations.Station s){
        release();current=s;error="";pausedForAzan=false;attempt=0;art=null;publish();
        if(!requestFocus()){error="Bunyi sedang digunakan";publish();return;}
        open(s);
    }
    private void open(RadioStations.Station s){
        buffering=true;playing=false;publish();
        MediaPlayer p=new MediaPlayer();player=p;
        p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        p.setOnPreparedListener(mp->{if(player!=mp)return;buffering=false;playing=true;mp.start();publish();});
        p.setOnErrorListener((mp,what,extra)->{if(player!=mp)return true;
            if(attempt++<2){MAIN.postDelayed(()->{if(player==mp&&current==s){release();open(s);}},1500);return true;}
            buffering=false;playing=false;error="Stesen tidak dapat dimainkan sekarang";publish();return true;});
        p.setOnCompletionListener(mp->{if(player==mp&&current==s&&attempt++<3){release();open(s);}}); // a live stream that ends has dropped
        try{p.setDataSource(this,android.net.Uri.parse(s.url()),java.util.Collections.singletonMap("User-Agent","ShelbyPlusLauncher (Android TV radio)"));p.prepareAsync();}
        catch(Exception e){buffering=false;error="Alamat stesen tidak sah";publish();}
    }
    private void pause(boolean forAzan){
        pausedForAzan=forAzan;
        // A live stream cannot be paused in place: stop it and reconnect on resume (always "live").
        release();playing=false;buffering=false;publish();
    }
    private void resume(){
        RadioStations.Station s=current;if(s==null)return;pausedForAzan=false;
        if(!requestFocus()){error="Bunyi sedang digunakan";publish();return;}
        error="";attempt=0;open(s);
    }
    private void step(int dir){
        List<RadioStations.Station> list=RadioFavourites.load(this);if(list.isEmpty()||current==null)return;
        int at=-1;for(int i=0;i<list.size();i++)if(list.get(i).id().equals(current.id()))at=i;
        int n=list.size();RadioStations.Station s=list.get(((at<0?(dir>0?-1:0):at)+dir+n)%n);start(s);
    }
    private boolean requestFocus(){
        if(audio==null)return true;
        if(focus==null)focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setWillPauseWhenDucked(false).setOnAudioFocusChangeListener(this::focusChanged,MAIN).build();
        return audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }
    private void focusChanged(int change){
        if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){
            // Azan (or another short sound) took over: pause and come back when it is done.
            if(playing||buffering){resumeOnGain=true;pause(AzanService.isRunning());}
        }else if(change==AudioManager.AUDIOFOCUS_GAIN){
            if(resumeOnGain){resumeOnGain=false;resume();}
        }else if(change==AudioManager.AUDIOFOCUS_LOSS){
            resumeOnGain=false;pause(false); // another app started playing for good
        }
    }
    private void release(){MediaPlayer p=player;player=null;if(p!=null){try{p.reset();p.release();}catch(RuntimeException ignored){}}}
    private void shutdown(){
        release();if(audio!=null&&focus!=null)audio.abandonAudioFocusRequest(focus);
        current=null;playing=false;buffering=false;pausedForAzan=false;error="";publish();
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    private void publish(){
        RadioStations.Station s=current;
        if(session!=null){
            if(s!=null){MediaMetadata.Builder m=new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,s.name()).putString(MediaMetadata.METADATA_KEY_ARTIST,pausedForAzan?"Dijeda untuk azan":"Radio · siaran langsung");
                if(art!=null)m.putBitmap(MediaMetadata.METADATA_KEY_ART,art);session.setMetadata(m.build());}
            int state=s==null?PlaybackState.STATE_STOPPED:buffering?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED;
            session.setPlaybackState(new PlaybackState.Builder().setState(state,PlaybackState.PLAYBACK_POSITION_UNKNOWN,1f)
                .setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS).build());
        }
        if(s!=null)foreground();
        notifyChanged();
    }
    private void foreground(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(manager!=null)manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Radio",NotificationManager.IMPORTANCE_LOW));
        RadioStations.Station s=current;
        PendingIntent stop=PendingIntent.getService(this,42,new Intent(this,RadioService.class).setAction(ACTION_STOP),PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.launcher_icon).setContentTitle(s==null?"Radio":s.name())
            .setContentText(pausedForAzan?"Dijeda untuk azan":"Radio · Shelby+").setOngoing(true).setCategory(Notification.CATEGORY_TRANSPORT)
            .setStyle(new Notification.MediaStyle().setMediaSession(session==null?null:session.getSessionToken()))
            .addAction(new Notification.Action.Builder(null,"Berhenti",stop).build()).build();
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q)startForeground(8,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);else startForeground(8,n);
    }
    @Override public void onDestroy(){release();if(session!=null){session.setActive(false);session.release();}token=null;current=null;playing=false;buffering=false;notifyChanged();super.onDestroy();}
}
