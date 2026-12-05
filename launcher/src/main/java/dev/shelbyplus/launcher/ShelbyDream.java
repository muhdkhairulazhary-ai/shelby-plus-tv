package dev.shelbyplus.launcher;

import android.service.dreams.DreamService;

/** The TV's screensaver, Shelby+ style (chosen in Tetapan → Paparan & Wallpaper). */
public final class ShelbyDream extends DreamService {
    private RestScreen screen;
    @Override public void onAttachedToWindow(){
        super.onAttachedToWindow();setInteractive(false);setFullscreen(true);setScreenBright(true);
        screen=new RestScreen(this);setContentView(screen);
    }
    @Override public void onDreamingStarted(){super.onDreamingStarted();if(screen!=null)screen.start();}
    @Override public void onDreamingStopped(){if(screen!=null)screen.stop();super.onDreamingStopped();}
}
