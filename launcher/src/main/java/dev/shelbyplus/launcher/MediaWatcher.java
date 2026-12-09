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
    /** Apps with a live media session right now: the dock shows a small dot under them, like running apps on a Mac. */
    static final java.util.Set<String> ACTIVE=java.util.concurrent.ConcurrentHashMap.newKeySet();
    static volatile Runnable onActive;
    private static void changed(){Runnable r=onActive;if(r!=null)r.run();}

    @Override public void onListenerConnected(){
        manager=getSystemService(MediaSessionManager.class);if(manager==null)return;
        ComponentName me=new ComponentName(this,MediaWatcher.class);
        try{manager.addOnActiveSessionsChangedListener(changed,me,main);track(manager.getActiveSessions(me));}catch(SecurityException ignored){}
    }
    @Override public void onListenerDisconnected(){
        if(manager!=null)try{manager.removeOnActiveSessionsChangedListener(changed);}catch(RuntimeException ignored){}
        tracked.clear();ACTIVE.clear();changed();
    }
    private void track(List<MediaController> controllers){
        if(controllers==null)return;
        java.util.Set<String> now=new java.util.HashSet<>();
        for(MediaController c:controllers)if(c!=null&&!getPackageName().equals(c.getPackageName()))now.add(c.getPackageName());
        if(!now.equals(ACTIVE)){ACTIVE.retainAll(now);ACTIVE.addAll(now);changed();}
        for(MediaController c:controllers){
            if(c==null||getPackageName().equals(c.getPackageName())||tracked.containsKey(c.getSessionToken()))continue;
            MediaController.Callback cb=new MediaController.Callback(){
                @Override public void onMetadataChanged(MediaMetadata m){MediaHistory.record(MediaWatcher.this,c);}
                @Override public void onPlaybackStateChanged(PlaybackState s){MediaHistory.record(MediaWatcher.this,c);}
                @Override public void onSessionDestroyed(){MediaHistory.record(MediaWatcher.this,c);tracked.remove(c.getSessionToken());ACTIVE.remove(c.getPackageName());changed();}
            };
            tracked.put(c.getSessionToken(),cb);
            try{c.registerCallback(cb,main);}catch(RuntimeException ignored){}
            MediaHistory.record(this,c);
        }
    }
}
