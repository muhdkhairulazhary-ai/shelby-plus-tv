package dev.shelbyplus.launcher;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;

/** Preview of the rest screen from Settings; any key closes it, like the real screensaver. */
public final class RestPreviewActivity extends Activity {
    private RestScreen screen;
    @Override protected void onCreate(Bundle saved){super.onCreate(saved);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);screen=new RestScreen(this);setContentView(screen);}
    @Override protected void onResume(){super.onResume();screen.start();}
    @Override protected void onPause(){screen.stop();super.onPause();}
    @Override public boolean dispatchKeyEvent(KeyEvent e){int k=e.getKeyCode();if(k==KeyEvent.KEYCODE_VOLUME_UP||k==KeyEvent.KEYCODE_VOLUME_DOWN||k==KeyEvent.KEYCODE_VOLUME_MUTE)return super.dispatchKeyEvent(e);if(e.getAction()==KeyEvent.ACTION_UP)finish();return true;}
}
