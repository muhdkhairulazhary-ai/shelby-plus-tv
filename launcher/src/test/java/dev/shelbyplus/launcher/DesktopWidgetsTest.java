package dev.shelbyplus.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.List;
import org.junit.Test;

public class DesktopWidgetsTest {
    @Test public void defaultLayoutMatchesTheDesktop(){
        List<DesktopWidgets.Item> items=DesktopWidgets.parse(DesktopWidgets.DEFAULT);
        assertEquals(6,items.size());
        assertEquals("[[solat], [cuaca, bola], [main]]",DesktopWidgets.rows(items).toString());
        assertEquals(DesktopWidgets.DEFAULT,DesktopWidgets.format(DesktopWidgets.parse(DesktopWidgets.OLD_DEFAULT)));
        assertEquals(DesktopWidgets.DEFAULT,DesktopWidgets.format(items));
    }
    @Test public void hiddenUnknownAndMissingWidgets(){
        List<DesktopWidgets.Item> items=DesktopWidgets.parse("solat,-jam,foo,solat,bola");
        assertEquals("solat,-jam,bola,kalendar,cuaca,main",DesktopWidgets.format(items));
        assertFalse(items.get(1).on());
        assertEquals("[[solat], [bola, kalendar], [cuaca], [main]]",DesktopWidgets.rows(items).toString());
        assertEquals(DesktopWidgets.DEFAULT,DesktopWidgets.format(DesktopWidgets.parse(null)));
    }
    @Test public void moveStaysInsideTheList(){
        List<DesktopWidgets.Item> items=DesktopWidgets.parse(DesktopWidgets.DEFAULT);
        assertEquals(0,DesktopWidgets.move(items,0,-1));
        assertEquals(1,DesktopWidgets.move(items,2,-1));
        assertEquals("solat,bola,cuaca,main,-kalendar,-jam",DesktopWidgets.format(items));
        assertEquals(5,DesktopWidgets.move(items,5,1));
    }
}
