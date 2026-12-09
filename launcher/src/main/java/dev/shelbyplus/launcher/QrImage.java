package dev.shelbyplus.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

/** Renders a {@link QrCode} to a crisp black-on-white Bitmap with a quiet border, ready for an ImageView. */
final class QrImage {
    private QrImage(){}
    /** {@code sidePx} is the finished square's width; returns null if the text will not fit a QR. */
    static Bitmap of(String text,int sidePx){
        QrCode qr=QrCode.of(text,QrCode.Ecc.MEDIUM);
        if(qr==null)return null;
        int quiet=4,count=qr.size+quiet*2;
        int scale=Math.max(1,sidePx/count),dim=scale*count;
        Bitmap bmp=Bitmap.createBitmap(dim,dim,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);c.drawColor(Color.WHITE);
        Paint p=new Paint();p.setColor(0xFF0B0E10);
        for(int y=0;y<qr.size;y++)for(int x=0;x<qr.size;x++)if(qr.module(x,y)){
            float px=(x+quiet)*scale,py=(y+quiet)*scale;c.drawRect(px,py,px+scale,py+scale,p);
        }
        return bmp;
    }
}
