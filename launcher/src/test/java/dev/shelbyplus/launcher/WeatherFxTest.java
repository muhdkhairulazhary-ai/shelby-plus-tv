package dev.shelbyplus.launcher;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class WeatherFxTest {
    @Test public void modeFollowsWeatherAndTime(){
        assertEquals(WeatherFx.Mode.RAIN,WeatherFx.mode(61,true));
        assertEquals(WeatherFx.Mode.RAIN,WeatherFx.mode(80,false));
        assertEquals(WeatherFx.Mode.STORM,WeatherFx.mode(95,true));
        assertEquals(WeatherFx.Mode.STARS,WeatherFx.mode(0,false));
        assertEquals(WeatherFx.Mode.STARS,WeatherFx.mode(2,false));
        assertEquals(WeatherFx.Mode.NONE,WeatherFx.mode(0,true));
        assertEquals(WeatherFx.Mode.NONE,WeatherFx.mode(3,false));
    }
}
