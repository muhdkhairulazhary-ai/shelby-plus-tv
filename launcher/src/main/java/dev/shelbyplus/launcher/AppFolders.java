package dev.shelbyplus.launcher;

import java.util.Locale;

/**
 * Which folder an app goes in on the Semua aplikasi screen: the owner's choice first, then a guess from the
 * app's name and package, then its Android category. Pure, tested.
 */
final class AppFolders {
    private AppFolders(){}
    static final String HIBURAN="Hiburan",MUZIK="Muzik",SUKAN="Sukan & TV",UTILITI="Utiliti",LAIN="Lain-lain";
    static final String[] ORDER={HIBURAN,MUZIK,SUKAN,UTILITI,LAIN};
    // ApplicationInfo.CATEGORY_* (API 26), copied so this stays pure.
    static final int GAME=0,AUDIO=1,VIDEO=2,IMAGE=3,SOCIAL=4,NEWS=5,MAPS=6,PRODUCTIVITY=7;

    private static final String[] MUSIC={"spotify","music","joox","deezer","tidal","soundcloud","radio","podcast","karaoke","shazam"};
    private static final String[] SPORT_TV={"astro","sooka","unifi","prostream","iptv","livetv","live tv","sport","espn","bein","dazn","rtm","mytv","tonton","xtream","smarters","tivimate","channel","siaran","njoi","football","bola"};
    private static final String[] VIDEO_APPS={"netflix","youtube","disney","hotstar","primevideo","prime video","amazon.avod","viu","iqiyi","wetv","hbo","smarttube","kodi","vlc","plex","mxtech","mx player","video","movie","drama","tiktok","twitch","crunchyroll","tubi","pluto","jellyfin","emby","stremio"};
    private static final String[] TOOLS={"settings","tetapan","file","fail","downloader","apk","installer","browser","chrome","firefox","com.android.vending","play store","vpn","cleaner","manager","remote","launcher","tools","speedtest","adb","keyboard","airscreen","cast","shelby"};

    static boolean valid(String folder){for(String f:ORDER)if(f.equals(folder))return true;return false;}

    static String of(String pkg,String name,int category,String override){
        if(valid(override))return override;
        String hay=((pkg==null?"":pkg)+" "+(name==null?"":name)).toLowerCase(Locale.ROOT);
        if(any(hay,MUSIC))return MUZIK;
        if(any(hay,SPORT_TV))return SUKAN;
        if(any(hay,VIDEO_APPS))return HIBURAN;
        if(any(hay,TOOLS))return UTILITI;
        if(category==AUDIO)return MUZIK;
        if(category==VIDEO||category==GAME||category==IMAGE)return HIBURAN;
        if(category==PRODUCTIVITY)return UTILITI;
        return LAIN;
    }
    private static boolean any(String hay,String[] words){for(String w:words)if(hay.contains(w))return true;return false;}
}
