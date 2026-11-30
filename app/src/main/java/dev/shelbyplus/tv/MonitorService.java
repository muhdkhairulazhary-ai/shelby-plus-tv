package dev.shelbyplus.tv;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.os.*;
import android.view.accessibility.AccessibilityEvent;

public final class MonitorService extends AccessibilityService {
    static volatile MonitorService current;
    private String foreground="";private long last,saved;private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){account();enforce();handler.postDelayed(this,1000);}};
    @Override protected void onServiceConnected(){current=this;last=SystemClock.elapsedRealtime();handler.post(tick);}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(e.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||e.getPackageName()==null)return;
        account();foreground=e.getPackageName().toString();enforce();
    }
    private void account(){
        long now=SystemClock.elapsedRealtime();Store s=Store.get(this);
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        if(last>0&&power.isInteractive()&&!foreground.equals(getPackageName()))s.count(foreground,now-last);
        last=now;if(now-saved>=5000){s.saveUsage();saved=now;}
    }
    private void enforce(){
        if(foreground.isEmpty()||foreground.equals(getPackageName()))return;
        Store s=Store.get(this);
        if(!s.reason(foreground).isEmpty()||s.needsQuiz(foreground))try{GateActivity.open(this,foreground);}catch(RuntimeException ignored){}
    }
    static boolean display(Context context,Intent i){
        MonitorService service=current;
        if(service==null)return false;
        service.handler.post(()->{try{service.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException e){android.util.Log.w("Shelby","Paparan tidak dibenarkan",e);}});return true;
    }
    @Override public void onInterrupt(){}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);Store.get(this).saveUsage();if(current==this)current=null;super.onDestroy();}
}
