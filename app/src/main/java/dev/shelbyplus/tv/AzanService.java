package dev.shelbyplus.tv;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.io.File;

public final class AzanService extends Service {
    private MediaPlayer player;private AudioFocusRequest focus;
    private final Handler handler=new Handler(Looper.getMainLooper());
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        String name=i==null?"Solat":i.getStringExtra("name");
        NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("azan","Azan Shelby+",NotificationManager.IMPORTANCE_HIGH));
        PendingIntent stop=PendingIntent.getService(this,10,new Intent(this,AzanService.class).setAction("stop"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        startForeground(2,new Notification.Builder(this,"azan").setSmallIcon(dev.shelbyplus.tv.R.drawable.icon).setContentTitle("Shelby+ TV · "+name).setContentText("Masuk waktu solat").addAction(new Notification.Action.Builder(null,"Hentikan",stop).build()).build());
        if(i!=null&&"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(player!=null){stopSelf();return START_NOT_STICKY;}
        File audio=new File(getFilesDir(),"azan.audio");
        if(!audio.isFile()){stopSelf();return START_NOT_STICKY;}
        AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        AudioManager am=(AudioManager)getSystemService(AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).setOnAudioFocusChangeListener(change->{if(change<0)stopSelf();}).build();
        if(am.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){stopSelf();return START_NOT_STICKY;}
        try{
            player=new MediaPlayer();player.setAudioAttributes(attributes);player.setDataSource(audio.getAbsolutePath());player.setOnPreparedListener(MediaPlayer::start);player.setOnCompletionListener(p->stopSelf());player.setOnErrorListener((p,w,e)->{stopSelf();return true;});player.prepareAsync();
            MonitorService.display(this,new Intent(this,PrayerActivity.class).putExtra("name",name));
            handler.postDelayed(this::stopSelf,10*60_000L);
        }catch(Exception e){stopSelf();}
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);if(player!=null){player.release();player=null;}if(focus!=null)((AudioManager)getSystemService(AUDIO_SERVICE)).abandonAudioFocusRequest(focus);super.onDestroy();}
}
