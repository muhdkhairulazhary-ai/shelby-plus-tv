package dev.shelbyplus.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import java.nio.ByteBuffer;

/** Captures exactly one frame after the user's consent, then stops and releases everything. */
public final class ScreenCaptureService extends Service {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaProjection projection;private VirtualDisplay display;private ImageReader reader;private boolean done;
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        NotificationManager nm=getSystemService(NotificationManager.class);
        if(nm!=null)nm.createNotificationChannel(new NotificationChannel("capture","Tangkapan skrin",NotificationManager.IMPORTANCE_LOW));
        Notification n=new Notification.Builder(this,"capture").setSmallIcon(R.drawable.launcher_icon).setContentTitle("Mengambil gambar skrin").build();
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q)startForeground(9,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);else startForeground(9,n);
        Intent data=intent==null?null:intent.getParcelableExtra("data");
        MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        try{projection=manager==null||data==null?null:manager.getMediaProjection(intent.getIntExtra("code",0),data);}catch(RuntimeException e){projection=null;}
        if(projection==null){finish("Kebenaran tangkapan skrin tidak diterima");return START_NOT_STICKY;}
        projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){finish(null);}},handler);
        handler.postDelayed(this::capture,700); // Let the consent dialog fade away first.
        handler.postDelayed(()->finish("Tangkapan skrin tamat masa"),10_000);
        return START_NOT_STICKY;
    }
    private void capture(){
        if(done)return;
        DisplayMetrics m=getResources().getDisplayMetrics();
        android.view.Display d=getSystemService(DisplayManager.class).getDisplay(android.view.Display.DEFAULT_DISPLAY);
        android.graphics.Point size=new android.graphics.Point(m.widthPixels,m.heightPixels);if(d!=null)d.getRealSize(size);
        final int w=size.x,h=size.y;
        reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
        reader.setOnImageAvailableListener(r->{
            if(done)return;Image image=null;
            try{image=r.acquireLatestImage();if(image==null)return;
                Image.Plane plane=image.getPlanes()[0];ByteBuffer buffer=plane.getBuffer();int pixelStride=plane.getPixelStride(),rowStride=plane.getRowStride();
                Bitmap padded=Bitmap.createBitmap(rowStride/pixelStride,h,Bitmap.Config.ARGB_8888);padded.copyPixelsFromBuffer(buffer);
                Bitmap exact=Bitmap.createBitmap(padded,0,0,w,h);if(exact!=padded)padded.recycle();
                Screenshots.save(this,exact);finish(null);
            }catch(RuntimeException e){finish("Gambar skrin gagal diproses");}
            finally{if(image!=null)image.close();}
        },handler);
        try{display=projection.createVirtualDisplay("shelby-screenshot",w,h,m.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);}
        catch(RuntimeException e){finish("Tangkapan skrin tidak dibenarkan oleh TV");}
    }
    private void finish(String error){
        if(done)return;done=true;if(error!=null)Screenshots.fail(error);
        handler.removeCallbacksAndMessages(null);
        try{if(display!=null)display.release();}catch(RuntimeException ignored){}
        try{if(reader!=null)reader.close();}catch(RuntimeException ignored){}
        try{if(projection!=null)projection.stop();}catch(RuntimeException ignored){}
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
}
