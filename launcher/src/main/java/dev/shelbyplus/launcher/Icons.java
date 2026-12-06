package dev.shelbyplus.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shelby+'s own squircle icons: a soft two-tone tile with a white line glyph (drawn here, no image
 * assets), and the same squircle shape applied to installed apps so the dock and grid look uniform.
 */
final class Icons {
    private Icons(){}
    static boolean has(String name){return GlyphPath.GLYPHS.containsKey(name);}

    /** Continuous-corner squircle (superellipse, n=5) filling the box. */
    static Path squircle(float left,float top,float size){
        Path p=new Path();float r=size/2,cx=left+r,cy=top+r;int steps=72;
        for(int i=0;i<=steps;i++){
            double a=2*Math.PI*i/steps,c=Math.cos(a),s=Math.sin(a);
            float x=(float)(cx+r*Math.signum(c)*Math.pow(Math.abs(c),2.0/5)),y=(float)(cy+r*Math.signum(s)*Math.pow(Math.abs(s),2.0/5));
            if(i==0)p.moveTo(x,y);else p.lineTo(x,y);
        }
        p.close();return p;
    }

    private static final Map<String,Bitmap> CACHE=new LinkedHashMap<String,Bitmap>(64,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,Bitmap> e){return size()>96;}};

    /** A Shelby+ system icon (tile + glyph) of {@code size} pixels. */
    static synchronized Bitmap glyph(String name,int size){
        String key="g:"+name+":"+size;Bitmap cached=CACHE.get(key);if(cached!=null)return cached;
        GlyphPath.Glyph g=GlyphPath.GLYPHS.getOrDefault(name,GlyphPath.GLYPHS.get("apps"));
        Bitmap b=Bitmap.createBitmap(Math.max(8,size),Math.max(8,size),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);float s=b.getWidth();
        Path tile=squircle(0,0,s);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0,0,0,s,g.top(),g.bottom(),Shader.TileMode.CLAMP));c.drawPath(tile,paint);paint.setShader(null);
        sheen(c,tile,s,paint);
        // Glyph: 24-unit grid inside a 34-unit tile (5 units of margin), like the mockups.
        c.save();float scale=s/34f;c.translate(5*scale,5*scale);c.scale(scale,scale);
        drawGlyph(c,g.spec(),Color.WHITE,1.7f);c.restore();
        CACHE.put(key,b);return b;
    }
    /** iOS 26 settings style: the glyph in its colour on a dark rounded tile. */
    static synchronized Bitmap darkGlyph(String name,int size){
        String key="d:"+name+":"+size;Bitmap cached=CACHE.get(key);if(cached!=null)return cached;
        GlyphPath.Glyph g=GlyphPath.GLYPHS.getOrDefault(name,GlyphPath.GLYPHS.get("apps"));
        Bitmap b=Bitmap.createBitmap(Math.max(8,size),Math.max(8,size),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);float s=b.getWidth();
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(0xFF2C2C2E);c.drawRoundRect(0,0,s,s,s*.27f,s*.27f,paint);
        int tint=g.top();if(Color.red(tint)<60&&Color.green(tint)<60&&Color.blue(tint)<60)tint=0xFFAEAEB2; // dark tiles: grey glyph
        c.save();float scale=s/34f;c.translate(5*scale,5*scale);c.scale(scale,scale);drawGlyph(c,g.spec(),tint,1.9f);c.restore();
        CACHE.put(key,b);return b;
    }
    /** Draw a line glyph spec on a 24x24 canvas region. */
    static void drawGlyph(Canvas c,String spec,int color,float stroke){
        Paint line=new Paint(Paint.ANTI_ALIAS_FLAG);line.setStyle(Paint.Style.STROKE);line.setStrokeWidth(stroke);line.setStrokeCap(Paint.Cap.ROUND);line.setStrokeJoin(Paint.Join.ROUND);line.setColor(color);
        Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG);fill.setColor(color);
        Path path=new Path();
        for(GlyphPath.Op op:GlyphPath.parse(spec)){
            float[] v=op.v();
            switch(op.kind()){
                case GlyphPath.MOVE:path.moveTo(v[0],v[1]);break;
                case GlyphPath.LINE:path.lineTo(v[0],v[1]);break;
                case GlyphPath.CUBIC:path.cubicTo(v[0],v[1],v[2],v[3],v[4],v[5]);break;
                case GlyphPath.CLOSE:path.close();break;
                case GlyphPath.CIRCLE:c.drawCircle(v[0],v[1],v[2],line);break;
                case GlyphPath.DOT:c.drawCircle(v[0],v[1],v[2],fill);break;
                case GlyphPath.RECT:c.drawRoundRect(v[0],v[1],v[0]+v[2],v[1]+v[3],v[4],v[4],line);break;
                default:break;
            }
        }
        c.drawPath(path,line);
    }
    private static void sheen(Canvas c,Path tile,float s,Paint paint){
        c.save();c.clipPath(tile);paint.setShader(new LinearGradient(0,0,0,s*.55f,0x26FFFFFF,0x00FFFFFF,Shader.TileMode.CLAMP));c.drawRect(0,0,s,s*.55f,paint);paint.setShader(null);c.restore();
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,s/60f));paint.setColor(0x24FFFFFF);c.drawPath(tile,paint);paint.setStyle(Paint.Style.FILL);
    }

    /**
     * An installed app's icon in the same squircle. Full-bleed icons (opaque corners) fill the
     * tile; transparent/round icons sit on a tile tinted from their own colours.
     */
    static synchronized Bitmap app(String pkg,Bitmap icon,int size){
        String key="a:"+pkg+":"+size+":"+(icon==null?0:icon.getGenerationId());Bitmap cached=CACHE.get(key);if(cached!=null)return cached;
        if(icon==null)return glyph("apps",size);
        Bitmap b=Bitmap.createBitmap(Math.max(8,size),Math.max(8,size),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);float s=b.getWidth();
        Path tile=squircle(0,0,s);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        int w=icon.getWidth(),h=icon.getHeight();int inset=Math.max(1,w/14);
        boolean fullBleed=alpha(icon,inset,inset)>200&&alpha(icon,w-1-inset,inset)>200&&alpha(icon,inset,h-1-inset)>200&&alpha(icon,w-1-inset,h-1-inset)>200;
        c.save();c.clipPath(tile);
        if(fullBleed){c.drawBitmap(icon,null,new RectF(-s*.04f,-s*.04f,s*1.04f,s*1.04f),paint);}
        else{
            int[] tint=tint(icon);
            paint.setShader(new LinearGradient(0,0,0,s,tint[0],tint[1],Shader.TileMode.CLAMP));c.drawRect(0,0,s,s,paint);paint.setShader(null);
            float box=s*.74f;c.drawBitmap(icon,null,new RectF((s-box)/2,(s-box)/2,(s+box)/2,(s+box)/2),paint);
        }
        c.restore();sheen(c,tile,s,paint);
        CACHE.put(key,b);return b;
    }
    private static int alpha(Bitmap b,int x,int y){return Color.alpha(b.getPixel(Math.max(0,Math.min(b.getWidth()-1,x)),Math.max(0,Math.min(b.getHeight()-1,y))));}
    /** Background for a transparent icon: its average colour, deepened so the icon stays legible. */
    private static int[] tint(Bitmap icon){
        long r=0,g=0,b=0,n=0;float satSum=0;float[] px=new float[3];int step=Math.max(1,icon.getWidth()/24);
        for(int y=0;y<icon.getHeight();y+=step)for(int x=0;x<icon.getWidth();x+=step){int p=icon.getPixel(x,y);if(Color.alpha(p)<160)continue;r+=Color.red(p);g+=Color.green(p);b+=Color.blue(p);n++;Color.colorToHSV(p,px);satSum+=px[1];}
        if(n==0)return new int[]{0xFF3A4246,0xFF262C30};
        float[] hsv=new float[3];Color.RGBToHSV((int)(r/n),(int)(g/n),(int)(b/n),hsv);
        float sat=Math.min(.75f,hsv[1]);
        if(satSum/n>.5f&&hsv[1]<.4f) // Many bright colours that average to mud: a light tile.
            return new int[]{0xFFFAFAFA,0xFFE4E7E8};
        if(hsv[2]>.8f&&hsv[1]<.15f) // Mostly white icon: a calm dark tile.
            return new int[]{0xFF3A4246,0xFF22282C};
        if(hsv[2]<.25f) // Mostly dark icon: a light tile, like most iOS app icons.
            return new int[]{0xFFFAFAFA,0xFFE4E7E8};
        return new int[]{Color.HSVToColor(new float[]{hsv[0],sat*.85f,.42f}),Color.HSVToColor(new float[]{hsv[0],sat,.26f})};
    }
}
