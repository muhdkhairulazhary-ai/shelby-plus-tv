package dev.shelbyplus.dockfixture;

import android.content.ContentValues;
import android.content.Intent;
import android.media.tv.TvContract;

/** Emulator-only. With --ez watchnext true it publishes one Watch Next row, like a video app would. */
public final class MainActivity extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle state){
        super.onCreate(state);String status="";
        if(getIntent().getBooleanExtra("watchnext",false)){
            try{
                ContentValues v=new ContentValues();
                v.put(TvContract.WatchNextPrograms.COLUMN_TYPE,TvContract.WatchNextPrograms.TYPE_TV_EPISODE);
                v.put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE,TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE);
                v.put(TvContract.WatchNextPrograms.COLUMN_TITLE,"Ujian Teruskan Menonton");
                v.put(TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER,"1");
                v.put(TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,"5");
                v.put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,"android.resource://android/drawable/ic_menu_view");
                v.put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO,TvContract.WatchNextPrograms.ASPECT_RATIO_16_9);
                v.put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI,new Intent(this,MainActivity.class).putExtra("from","watchnext").toUri(Intent.URI_INTENT_SCHEME));
                v.put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,1_200_000L);
                v.put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS,2_700_000L);
                v.put(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,System.currentTimeMillis());
                status="\nWatch Next: "+getContentResolver().insert(TvContract.WatchNextPrograms.CONTENT_URI,v);
            }catch(RuntimeException e){status="\nWatch Next gagal: "+e;}
        }
        if("watchnext".equals(getIntent().getStringExtra("from")))status="\nDibuka dari Teruskan menonton";
        android.widget.TextView text=new android.widget.TextView(this);text.setText("Ujian navigasi dock — emulator sahaja\n"+getPackageName()+status);text.setTextSize(28);text.setGravity(android.view.Gravity.CENTER);setContentView(text);
    }
}
