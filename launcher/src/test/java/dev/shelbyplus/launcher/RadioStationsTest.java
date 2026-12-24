package dev.shelbyplus.launcher;

import org.junit.Test;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class RadioStationsTest {
    private static final String JSON="["
        +"{\"stationuuid\":\"a\",\"name\":\"IKIMfm\",\"url_resolved\":\"https://example.org/ikim\",\"tags\":\"islamic,religious\",\"state\":\"Kuala Lumpur\",\"language\":\"malay\",\"lastcheckok\":1},"
        +"{\"stationuuid\":\"b\",\"name\":\"Nasional FM\",\"url_resolved\":\"http://example.org/nfm\",\"tags\":\"rtm,news\",\"language\":\"malay\",\"lastcheckok\":1},"
        +"{\"stationuuid\":\"c\",\"name\":\"Era\",\"url_resolved\":\"https://example.org/era\",\"tags\":\"pop\",\"language\":\"malay\",\"lastcheckok\":1},"
        +"{\"stationuuid\":\"d\",\"name\":\"Johor FM\",\"url_resolved\":\"https://example.org/jfm\",\"tags\":\"rtm\",\"state\":\"Johor\",\"lastcheckok\":1},"
        +"{\"stationuuid\":\"e\",\"name\":\"Broken\",\"url_resolved\":\"https://example.org/x\",\"lastcheckok\":0},"
        +"{\"stationuuid\":\"f\",\"name\":\"IKIMfm\",\"url_resolved\":\"https://example.org/ikim2\",\"lastcheckok\":1},"
        +"{\"stationuuid\":\"g\",\"name\":\"No stream\",\"url_resolved\":\"\",\"lastcheckok\":1}"
        +"]";

    @Test public void parsesDedupesAndSkipsBroken(){
        List<RadioStations.Station> all=RadioStations.parse(JSON);
        assertEquals(4,all.size());
        assertEquals("IKIMfm",all.get(0).name());assertEquals("https://example.org/ikim",all.get(0).url());
        assertTrue(RadioStations.parse("not json").isEmpty());
    }
    @Test public void sortsIntoTabs(){
        List<RadioStations.Station> all=RadioStations.parse(JSON);
        assertEquals(3,RadioStations.tab(all,1,Collections.emptyList()).size()); // Semua: no Astro
        assertEquals("IKIMfm",RadioStations.tab(all,2,Collections.emptyList()).get(0).name());
        assertTrue(RadioStations.tab(all,4,Collections.emptyList()).stream().anyMatch(s->s.name().equals("Nasional FM")));
        assertTrue(RadioStations.tab(all,5,Collections.emptyList()).stream().anyMatch(s->s.name().equals("Johor FM")));
        assertEquals("Era",RadioStations.tab(all,6,Collections.emptyList()).get(0).name());
        assertTrue(all.get(2).astro());assertFalse(all.get(0).astro());
        assertEquals("Astro · buka SYOK",all.get(2).subtitle());
    }
    @Test public void roundTripsAndInitials(){
        RadioStations.Station s=RadioStations.parse(JSON).get(0);
        RadioStations.Station back=RadioStations.fromJson(s.json());
        assertEquals(s,back);
        assertEquals("NF",RadioStations.initials("Nasional FM"));assertEquals("IKI",RadioStations.initials("IKIMfm"));
        assertEquals("Islamic",RadioStations.firstTag("islamic,religious"));
    }
}
