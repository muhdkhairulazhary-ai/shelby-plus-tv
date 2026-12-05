package dev.shelbyplus.launcher;

import android.animation.TimeInterpolator;
import android.os.SystemClock;
import android.view.View;

/**
 * Animations on Shelby+'s own clock. ValueAnimator and View.animate() follow the system "animator duration scale",
 * which many TVs set to 0 or 0.5 (and Tetapan TV can switch off): then every animation jumps straight to its end.
 * These run frame by frame from the real time instead, so they look the same on every TV. "Gerakan ringkas" still
 * turns them off (callers check it).
 */
final class Motion {
    interface Frame { void at(float t); }
    private Motion(){}

    /** Calls {@code frame} with 0..1 (interpolated) on each display frame for {@code duration} ms, then {@code end}. */
    static void run(View host,long delay,long duration,TimeInterpolator interpolator,Frame frame,Runnable end){
        long start=SystemClock.uptimeMillis()+delay;
        Runnable[] tick=new Runnable[1];int[] frames={0};
        tick[0]=()->{
            long now=SystemClock.uptimeMillis();
            if(now<start){host.postOnAnimation(tick[0]);return;}
            float raw=duration<=0?1f:Math.min(1f,(now-start)/(float)duration);
            frame.at(interpolator==null?raw:interpolator.getInterpolation(raw));frames[0]++;
            if(raw<1f)host.postOnAnimation(tick[0]);
            else{android.util.Log.i("ShelbyMotion","done "+duration+"ms in "+frames[0]+" frames");if(end!=null)end.run();}
        };
        frame.at(interpolator==null?0f:interpolator.getInterpolation(0f));
        host.postOnAnimation(tick[0]);
    }
    static float lerp(float a,float b,float t){return a+(b-a)*t;}
}
