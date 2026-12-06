package dev.shelbyplus.launcher;

import android.content.ComponentName;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Notification-listener access is the only way Android lets a launcher see other apps' media sessions. We read
 * nothing from notifications themselves: only what each player reports as playing (title, artwork, position),
 * so Teruskan menonton works for apps whose Watch Next only Google's own launcher can read.
 */
public final class MediaWatcher extends NotificationListenerService {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<MediaSession.Token,MediaController.Callback> tracked=new HashMap<>();
    private MediaSessionManager manager;
    private final MediaSessionManager.OnActiveSessionsChangedListener changed=this::track;

    @Override public void onListenerConnected(){
        manager=getSystemService(MediaSessionManager.class);if(manager==null)return;
        ComponentName me=new ComponentName(this,MediaWatcher.class);
        try{manager.addOnActiveSessionsChangedListener(changed,me,main);track(manager.getActiveSessions(me));}catch(SecurityException ignored){}
    }
    @Override public void onListenerDisconnected(){
        if(manager!=null)try{manager.removeOnActiveSessionsChangedListener(changed);}catch(RuntimeException ignored){}
        tracked.clear();
    }
    private void track(List<MediaController> controllers){
        if(controllers==null)return;
        for(MediaController c:controllers){
            if(c==null||getPackageName().equals(c.getPackageName())||tracked.containsKey(c.getSessionToken()))continue;
            MediaController.Callback cb=new MediaController.Callback(){
                @Override public void onMetadataChanged(MediaMetadata m){MediaHistory.record(MediaWatcher.this,c);}
                @Override public void onPlaybackStateChanged(PlaybackState s){MediaHistory.record(MediaWatcher.this,c);}
                @Override public void onSessionDestroyed(){MediaHistory.record(MediaWatcher.this,c);tracked.remove(c.getSessionToken());}
            };
            tracked.put(c.getSessionToken(),cb);
            try{c.registerCallback(cb,main);}catch(RuntimeException ignored){}
            MediaHistory.record(this,c);
        }
    }
}
