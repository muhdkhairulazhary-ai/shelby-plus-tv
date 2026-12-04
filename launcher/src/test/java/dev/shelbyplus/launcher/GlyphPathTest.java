package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class GlyphPathTest {
    @Test public void everyBuiltInGlyphParses(){
        for(var e:GlyphPath.GLYPHS.entrySet()){
            List<GlyphPath.Op> ops=GlyphPath.parse(e.getValue().spec());
            assertFalse(e.getKey(),ops.isEmpty());
            for(GlyphPath.Op op:ops)for(float v:op.v())assertTrue(e.getKey()+" stays on the 24 grid: "+v,v>=-1&&v<=25);
        }
        for(String needed:new String[]{"azan","bola","paparan","remote","kemas","tentang","tv","input","apps","wifi","storan"})assertTrue(needed,GlyphPath.GLYPHS.containsKey(needed));
    }
    @Test public void relativeAndShorthandCommandsBecomeAbsolute(){
        List<GlyphPath.Op> ops=GlyphPath.parse("M10 19v-3c0-1.1.9-2 2-2s2 .9 2 2v3");
        assertEquals(GlyphPath.MOVE,ops.get(0).kind());
        assertArrayEquals(new float[]{10,16},ops.get(1).v(),1e-4f);
        assertArrayEquals(new float[]{10,14.9f,10.9f,14,12,14},ops.get(2).v(),1e-4f);
        // "s" mirrors the previous control point (10.9,14) around (12,14).
        assertArrayEquals(new float[]{13.1f,14,14,14.9f,14,16},ops.get(3).v(),1e-4f);
        assertArrayEquals(new float[]{14,19},ops.get(4).v(),1e-4f);
    }
    @Test public void implicitLinesAfterMoveAndShapes(){
        List<GlyphPath.Op> ops=GlyphPath.parse("M12 8.2l3 2.2-1.1 3.6z|O 12 12 3|R 1 2 3 4 1|o 5 5 .9");
        assertEquals(GlyphPath.LINE,ops.get(1).kind());assertArrayEquals(new float[]{15,10.4f},ops.get(1).v(),1e-4f);
        assertArrayEquals(new float[]{13.9f,14},ops.get(2).v(),1e-4f);
        assertEquals(GlyphPath.CLOSE,ops.get(3).kind());
        assertEquals(GlyphPath.CIRCLE,ops.get(4).kind());assertEquals(GlyphPath.RECT,ops.get(5).kind());assertEquals(GlyphPath.DOT,ops.get(6).kind());
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsBrokenShapes(){GlyphPath.parse("R 1 2 3");}
}
