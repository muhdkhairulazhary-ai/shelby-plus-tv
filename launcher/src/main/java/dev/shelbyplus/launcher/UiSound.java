package dev.shelbyplus.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;

/**
 * Soft interface sounds (Shelby+'s own, synthesised for it): a tick when focus moves, a tock on OK,
 * a lower tone on BACK and a faint whoosh while an app zooms open. Off, quiet or normal in Tetapan.
 */
final class UiSound {
    private UiSound(){}
    static final int TICK=0,SELECT=1,BACK=2,WHOOSH=3;
    private static SoundPool pool;private static final int[] ids=new int[4];private static Context app;
    private static long lastTick;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());

    static void init(Context c){
        if(pool!=null)return;app=c.getApplicationContext();
        try{
            pool=new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
            ids[TICK]=pool.load(app,R.raw.ui_tick,1);ids[SELECT]=pool.load(app,R.raw.ui_select,1);
            ids[BACK]=pool.load(app,R.raw.ui_back,1);ids[WHOOSH]=pool.load(app,R.raw.ui_whoosh,1);
        }catch(RuntimeException e){pool=null;}
    }
    /** 0 off, 1 quiet, 2 normal. */
    private static float volume(){if(app==null)return 0;int v=new LauncherPreferences(app).uiSound();return v==0?0:v==1?.45f:.9f;}
    static void play(int kind){
        if(pool==null)return;float v=volume();if(v<=0)return;
        if(kind==TICK){long now=SystemClock.uptimeMillis();if(now-lastTick<45)return;lastTick=now;}
        try{pool.play(ids[kind],v,v,1,0,1f);}catch(RuntimeException ignored){}
    }
    /** Call first thing for every key a window sees: ticks only when focus really moved. */
    static void key(Window window,KeyEvent e){
        if(window==null||e==null||pool==null)return;int k=e.getKeyCode();
        if(e.getAction()==KeyEvent.ACTION_DOWN&&(k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN||k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT)){
            View before=window.getCurrentFocus();
            MAIN.post(()->{View after=window.getCurrentFocus();if(after!=null&&after!=before)play(TICK);});
        }else if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled()&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_NUMPAD_ENTER)){
            View f=window.getCurrentFocus();if(f!=null&&(f.isClickable()||f.isLongClickable()))play(SELECT);
        }else if(e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled()&&k==KeyEvent.KEYCODE_BACK)play(BACK);
    }
}
