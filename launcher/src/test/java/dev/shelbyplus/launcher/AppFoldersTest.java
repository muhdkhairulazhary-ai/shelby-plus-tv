package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class AppFoldersTest {
    @Test public void guessesFromNameAndPackage(){
        assertEquals(AppFolders.MUZIK,AppFolders.of("com.spotify.tv.android","Spotify",-1,""));
        assertEquals(AppFolders.MUZIK,AppFolders.of("com.google.android.apps.youtube.music","YouTube Music",-1,""));
        assertEquals(AppFolders.HIBURAN,AppFolders.of("com.google.android.youtube.tv","YouTube",-1,""));
        assertEquals(AppFolders.HIBURAN,AppFolders.of("com.netflix.ninja","Netflix",-1,""));
        assertEquals(AppFolders.HIBURAN,AppFolders.of("com.teamsmart.videomanager.tv","SmartTube",-1,""));
        assertEquals(AppFolders.SUKAN,AppFolders.of("my.prostream.tv","ProStream+",-1,""));
        assertEquals(AppFolders.SUKAN,AppFolders.of("com.astro.sooka","sooka",-1,""));
        assertEquals(AppFolders.UTILITI,AppFolders.of("com.esaba.downloader","Downloader",-1,""));
        assertEquals(AppFolders.UTILITI,AppFolders.of("com.android.vending","Google Play Store",-1,""));
        assertEquals(AppFolders.LAIN,AppFolders.of("com.example.kunci","Kunci",-1,""));
    }
    @Test public void categoryAndOverride(){
        assertEquals(AppFolders.HIBURAN,AppFolders.of("com.example.game","Lumba",AppFolders.GAME,""));
        assertEquals(AppFolders.MUZIK,AppFolders.of("com.example.a","Abc",AppFolders.AUDIO,""));
        assertEquals(AppFolders.UTILITI,AppFolders.of("com.example.b","Abc",AppFolders.PRODUCTIVITY,""));
        assertEquals(AppFolders.SUKAN,AppFolders.of("com.netflix.ninja","Netflix",-1,AppFolders.SUKAN)); // owner's choice wins
        assertEquals(AppFolders.HIBURAN,AppFolders.of("com.netflix.ninja","Netflix",-1,"Bukan folder"));  // unknown override ignored
    }
}
