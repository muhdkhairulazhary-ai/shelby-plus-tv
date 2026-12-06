package dev.shelbyplus.launcher;

import static org.junit.Assert.*;
import java.io.File;
import org.junit.Test;

public class FontsTest {
    @Test public void familiesMapToBundledInter(){
        assertEquals("Inter-ExtraLight.otf",Fonts.file("sans-serif-thin",0));
        assertEquals("Inter-Light.otf",Fonts.file("sans-serif-light",0));
        assertEquals("Inter-Regular.otf",Fonts.file(null,0));
        assertEquals("Inter-Medium.otf",Fonts.file("sans-serif-medium",0));
        assertEquals("Inter-SemiBold.otf",Fonts.file("sans-serif-medium",1));
        assertNull(Fonts.file("monospace",0));
        for(String f:new String[]{"sans-serif-thin","sans-serif-light","sans-serif","sans-serif-medium"})for(int s:new int[]{0,1}){
            File file=new File("src/main/assets/fonts/"+Fonts.file(f,s));assertTrue(file.getPath(),file.isFile()&&file.length()>20_000);}
        assertTrue(new File("src/main/assets/fonts/OFL.txt").isFile());
    }
}
