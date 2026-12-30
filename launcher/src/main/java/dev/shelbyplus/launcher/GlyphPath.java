package dev.shelbyplus.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tiny, dependency-free reader for the line glyphs on Shelby+ icons (24x24 grid).
 * A spec is shapes separated by "|": SVG path data (M L H V C S Q Z, absolute or relative),
 * "O cx cy r" (circle outline), "o cx cy r" (filled dot) or "R x y w h r" (rounded rectangle).
 * Everything is reduced to absolute move/line/cubic/close so drawing code stays trivial.
 */
final class GlyphPath {
    static final char MOVE='M',LINE='L',CUBIC='C',CLOSE='Z',CIRCLE='O',DOT='o',RECT='R';
    /** One drawing step; {@code v} holds the absolute coordinates for the step's kind. */
    record Op(char kind,float[] v) {}
    private static final Pattern TOKEN=Pattern.compile("[MmLlHhVvCcSsQqZzORo]|-?(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)(?:[eE]-?[0-9]+)?");

    /** A system icon: tile gradient (top, bottom) and its white line glyph on a 24 grid. */
    record Glyph(int top,int bottom,String spec) {}
    static final java.util.Map<String,Glyph> GLYPHS=new java.util.LinkedHashMap<>();
    private static void g(String name,int top,int bottom,String spec){GLYPHS.put(name,new Glyph(top,bottom,spec));}
    static {
        g("azan",0xFF34C759,0xFF1F9D48,"M12 4c-2.5 2.2-5 4.2-5 7.5V19h10v-7.5C17 8.2 14.5 6.2 12 4z|M10 19v-3c0-1.1.9-2 2-2s2 .9 2 2v3|M12 2v2");
        g("bola",0xFFFF9F0A,0xFFE07800,"O 12 12 7.5|M12 8.2l3 2.2-1.1 3.6h-3.8L9 10.4z|M12 4.5v3.7M19.3 10l-4.3.4M16.5 18l-2.6-4M7.5 18l2.6-4M4.7 10l4.3.4");
        g("paparan",0xFFBF5AF2,0xFF8E3FD1,"R 4 5 16 11 2|M9 20h6M12 16v4|M7 13l3-3 2.5 2.5L15 10l2 3");
        g("remote",0xFF8E8E93,0xFF636366,"R 8 3 8 18 2.5|O 12 8.5 1.6|M11 13h2M11 16h2");
        g("kemas",0xFF0A84FF,0xFF0060DF,"M12 4v11|M7.5 10.5L12 15l4.5-4.5|M5 19h14");
        g("tentang",0xFF5E5CE6,0xFF3F3DB8,"O 12 12 8|M12 11v5|o 12 8 1");
        g("tv",0xFF30B0C7,0xFF1C8AA0,"R 3.5 5 17 11 2|M9 20h6");
        g("input",0xFF30B0C7,0xFF1C8AA0,"R 3 5 18 12 2|M8 20.5h8|M8 11h7M12.5 8.5L15 11l-2.5 2.5");
        g("bunyi",0xFFFF375F,0xFFD91E45,"M5 10h3l4-3.5v11L8 14H5z|M15.5 9.5c1.3 1.4 1.3 3.6 0 5|M17.8 7.5c2.6 2.6 2.6 6.4 0 9");
        g("zon",0xFF34C759,0xFF1F9D48,"M12 20.5C8 16 6 13 6 10.5 6 7.2 8.7 4.5 12 4.5s6 2.7 6 6c0 2.5-2 5.5-6 10z|O 12 10.5 2.2");
        g("jam",0xFFFF9F0A,0xFFE07800,"O 12 12 8|M12 7.5V12l3 2");
        g("loceng",0xFFFF375F,0xFFD91E45,"M6.5 16.5h11c-1.2-1.3-1.8-2.6-1.8-4.5V10c0-2-1.7-3.7-3.7-3.7S8.3 8 8.3 10v2c0 1.9-.6 3.2-1.8 4.5z|M10.5 19h3");
        g("main",0xFF34C759,0xFF1F9D48,"M8.5 5.5v13l10-6.5z");
        g("wifi",0xFF0A84FF,0xFF0060DF,"M4 9.5c4.5-4 11.5-4 16 0|M7 12.6c2.9-2.5 7.1-2.5 10 0|M10 15.6c1.2-1 2.8-1 4 0|o 12 18.6 1");
        g("bluetooth",0xFF0A84FF,0xFF0060DF,"M7.5 8l9 8-4.5 4V4l4.5 4-9 8");
        g("folder",0xFF64B5F6,0xFF1E88E5,"R 3 7 18 12 2|M3 9.5v-3.5h6.5l1.8 1.6");
        g("storan",0xFF8E8E93,0xFF636366,"R 4 6 16 12 2.5|M4 13.5h16|o 16.5 16 .9");
        g("apps",0xFF8E8E93,0xFF636366,"R 4.5 4.5 6 6 1.5|R 13.5 4.5 6 6 1.5|R 4.5 13.5 6 6 1.5|R 13.5 13.5 6 6 1.5");
        g("tetapan",0xFF8E8E93,0xFF636366,"O 12 12 3|O 12 12 7|M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6L7 7M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4");
        g("kalendar",0xFFFF375F,0xFFD91E45,"R 4 5.5 16 14 2|M4 10h16M8.5 3.5v4M15.5 3.5v4");
        g("dev",0xFF5E5CE6,0xFF3F3DB8,"M9 8l-4 4 4 4M15 8l4 4-4 4M13.2 6.5l-2.4 11");
        g("bulan",0xFF5E5CE6,0xFF3F3DB8,"M18.5 14.2c-4.3 1.6-9-1.9-8.7-6.6.1-.9.3-1.7.7-2.5C6.8 6.2 4.6 10.2 5.6 14c1 3.9 5 6.2 8.9 5.2 1.8-.5 3.2-1.5 4-5z");
        g("gerak",0xFFBF5AF2,0xFF8E3FD1,"M12 4l1.8 4.9L19 11l-5.2 2.1L12 18l-1.8-4.9L5 11l5.2-2.1z");
        g("bingkai",0xFFBF5AF2,0xFF8E3FD1,"R 3.5 4.5 17 15 2|R 7 8 10 8 1");
        g("gambar",0xFFBF5AF2,0xFF8E3FD1,"R 4 5 16 14 2|O 9 10 1.6|M5 17l4.5-4.5 3 3L15 13l4 4");
        g("piala",0xFFFF9F0A,0xFFE07800,"M8 4.5h8V9c0 2.2-1.8 4-4 4s-4-1.8-4-4z|M8 6.5H5.5c0 2.2 1 3.5 2.8 3.8M16 6.5h2.5c0 2.2-1 3.5-2.8 3.8|M12 13v3.5|M9 19.5h6|M10 16.5h4v3h-4z");
        g("segar",0xFF0A84FF,0xFF0060DF,"M19 8.5C17.8 6 15.1 4.5 12 4.5c-4.1 0-7.5 3.4-7.5 7.5s3.4 7.5 7.5 7.5c3.3 0 6.1-2.1 7.1-5|M19.5 4.5v4h-4");
        g("telefon",0xFF8E8E93,0xFF636366,"R 7.5 3 9 18 2.5|M11 17.5h2");
        g("perisai",0xFF34C759,0xFF1F9D48,"M12 3.5l7 2.8v5.2c0 4.3-3 7.6-7 9-4-1.4-7-4.7-7-9V6.3z|M9 12l2.2 2.2L15.5 10");
        g("papan",0xFF8E8E93,0xFF636366,"R 3 7 18 11 2|M6.5 10.5h1M9.5 10.5h1M12.5 10.5h1M15.5 10.5h1M6.5 14.5h11");
        g("kunci",0xFF8E8E93,0xFF636366,"R 5.5 11 13 9 2|M8.5 11V8.5c0-1.9 1.6-3.5 3.5-3.5s3.5 1.6 3.5 3.5V11");
    }

    static List<Op> parse(String spec){
        List<Op> out=new ArrayList<>();
        for(String shape:spec.split("\\|")){String s=shape.trim();if(!s.isEmpty())parseShape(s,out);}
        return out;
    }
    private static void parseShape(String s,List<Op> out){
        List<String> t=new ArrayList<>();Matcher m=TOKEN.matcher(s);while(m.find())t.add(m.group());
        if(t.isEmpty())return;
        char first=t.get(0).charAt(0);
        if(first==CIRCLE||first==DOT||first==RECT){
            int n=first==RECT?5:3;if(t.size()!=n+1)throw new IllegalArgumentException("Bad shape: "+s);
            float[] v=new float[n];for(int i=0;i<n;i++)v[i]=Float.parseFloat(t.get(i+1));out.add(new Op(first,v));return;
        }
        float x=0,y=0,startX=0,startY=0,lastCx=0,lastCy=0;char command=0,previous=0;int i=0;
        while(i<t.size()){
            String token=t.get(i);
            if(Character.isLetter(token.charAt(0))){command=token.charAt(0);i++;if(command=='Z'||command=='z'){out.add(new Op(CLOSE,new float[0]));x=startX;y=startY;previous='Z';continue;}}
            else if(command==0)throw new IllegalArgumentException("Path must start with a command: "+s);
            boolean rel=Character.isLowerCase(command);float ox=rel?x:0,oy=rel?y:0;
            switch(Character.toUpperCase(command)){
                case 'M':{x=ox+num(t,i++);y=oy+num(t,i++);startX=x;startY=y;out.add(new Op(MOVE,new float[]{x,y}));command=rel?'l':'L';break;}
                case 'L':{x=ox+num(t,i++);y=oy+num(t,i++);out.add(new Op(LINE,new float[]{x,y}));break;}
                case 'H':{x=ox+num(t,i++);out.add(new Op(LINE,new float[]{x,y}));break;}
                case 'V':{y=(rel?y:0)+num(t,i++);out.add(new Op(LINE,new float[]{x,y}));break;}
                case 'C':{float x1=ox+num(t,i++),y1=oy+num(t,i++),x2=ox+num(t,i++),y2=oy+num(t,i++);x=ox+num(t,i++);y=oy+num(t,i++);out.add(new Op(CUBIC,new float[]{x1,y1,x2,y2,x,y}));lastCx=x2;lastCy=y2;break;}
                case 'S':{boolean smooth=Character.toUpperCase(previous)=='C'||Character.toUpperCase(previous)=='S';float x1=smooth?2*x-lastCx:x,y1=smooth?2*y-lastCy:y;
                    float x2=ox+num(t,i++),y2=oy+num(t,i++);x=ox+num(t,i++);y=oy+num(t,i++);out.add(new Op(CUBIC,new float[]{x1,y1,x2,y2,x,y}));lastCx=x2;lastCy=y2;break;}
                case 'Q':{float qx=ox+num(t,i++),qy=oy+num(t,i++),ex=ox+num(t,i++),ey=oy+num(t,i++);
                    out.add(new Op(CUBIC,new float[]{x+2f/3*(qx-x),y+2f/3*(qy-y),ex+2f/3*(qx-ex),ey+2f/3*(qy-ey),ex,ey}));x=ex;y=ey;lastCx=x;lastCy=y;break;}
                default:throw new IllegalArgumentException("Unsupported command "+command);
            }
            previous=command;
        }
    }
    private static float num(List<String> t,int i){
        if(i>=t.size()||Character.isLetter(t.get(i).charAt(0)))throw new IllegalArgumentException("Missing number");
        return Float.parseFloat(t.get(i));
    }
}
