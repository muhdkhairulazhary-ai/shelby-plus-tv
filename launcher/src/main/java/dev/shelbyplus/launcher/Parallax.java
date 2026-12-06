package dev.shelbyplus.launcher;

import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * tvOS-style focus tilt: the newly focused card leans the way the remote moved, then settles at a gentle angle;
 * leaving focus straightens it. Runs on Motion's own clock, so it plays even with system animations off.
 */
final class Parallax {
    private Parallax(){}
    /** Last D-pad direction: -1/0/1 on each axis. */
    static int dx,dy;
    static void key(KeyEvent e){
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return;
        switch(e.getKeyCode()){
            case KeyEvent.KEYCODE_DPAD_LEFT:dx=-1;dy=0;break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:dx=1;dy=0;break;
            case KeyEvent.KEYCODE_DPAD_UP:dx=0;dy=-1;break;
            case KeyEvent.KEYCODE_DPAD_DOWN:dx=0;dy=1;break;
            default:break;
        }
    }
    /** Peak and resting tilt, in degrees, for a card of this size (big cards tilt less). */
    static float peak(float widthPx,float unit){return widthPx>320*unit?5f:8f;}

    static void focus(View v,boolean focused,boolean reduced,float unit){
        if(reduced){v.setRotationX(0);v.setRotationY(0);return;}
        v.setCameraDistance(v.getResources().getDisplayMetrics().density*7000);
        float startY=v.getRotationY(),startX=v.getRotationX();
        if(!focused){Motion.run(v,0,200,new DecelerateInterpolator(),t->{v.setRotationY(startY*(1-t));v.setRotationX(startX*(1-t));},null);return;}
        float p=peak(v.getWidth(),unit),ry=dx*p,rx=-dy*p*.7f;
        // 0 → peak (fast) → 35 % of peak (slow): a lean, then a resting tilt while focused.
        DecelerateInterpolator ease=new DecelerateInterpolator(1.6f);
        Motion.run(v,0,620,null,t->{float k=t<.3f?ease.getInterpolation(t/.3f):1f-.65f*ease.getInterpolation((t-.3f)/.7f);v.setRotationY(ry*k);v.setRotationX(rx*k);},null);
    }
    /** Where the glare sits across the card (0..1), following the lean. */
    static float glareX(){return .5f+dx*.32f;}
}
