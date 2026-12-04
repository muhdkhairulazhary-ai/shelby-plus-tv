package dev.shelbyplus.launcher;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

/** Invisible: asks Android for one screen capture, then hands the grant to the capture service. */
public final class ScreenshotActivity extends Activity {
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        Intent consent=manager==null?null:manager.createScreenCaptureIntent();
        if(consent==null||consent.resolveActivity(getPackageManager())==null){Screenshots.fail("TV ini tidak menyokong tangkapan skrin oleh aplikasi");finish();return;}
        try{startActivityForResult(consent,1);}catch(RuntimeException e){Screenshots.fail("TV ini tidak menyokong tangkapan skrin oleh aplikasi");finish();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result==RESULT_OK&&data!=null){
            try{startForegroundService(new Intent(this,ScreenCaptureService.class).putExtra("code",result).putExtra("data",data));}
            catch(RuntimeException e){Screenshots.fail("Tangkapan skrin tidak dapat dimulakan");}
        }else Screenshots.fail("Dibatalkan di TV");
        finish();overridePendingTransition(0,0);
    }
}
