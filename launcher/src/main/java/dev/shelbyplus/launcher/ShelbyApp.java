package dev.shelbyplus.launcher;

import android.app.Application;

public final class ShelbyApp extends Application {
    @Override public void onCreate(){super.onCreate();CrashLog.install(this);Fonts.init(this);try{RemoteServer.sync(this);}catch(RuntimeException ignored){}}
}
