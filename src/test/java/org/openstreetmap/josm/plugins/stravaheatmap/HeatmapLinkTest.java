// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.openstreetmap.gui.jmapviewer.tilesources.TemplatedTMSTileSource;
import org.openstreetmap.josm.data.imagery.ImageryInfo;
import org.openstreetmap.josm.data.imagery.ImageryLayerInfo;
import org.openstreetmap.josm.data.preferences.JosmBaseDirectories;
import org.openstreetmap.josm.data.preferences.JosmUrls;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Color;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Sport;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.spi.preferences.MemoryPreferences;

class HeatmapLinkTest {

    private static final HeatmapCookies COOKIES = HeatmapCookies.parse(HeatmapCookiesTest.HEADER).orElseThrow();

    @BeforeAll
    static void setUp() {
        Config.setPreferencesInstance(new MemoryPreferences());
        Config.setBaseDirectoriesProvider(JosmBaseDirectories.getInstance());
        Config.setUrlsProvider(JosmUrls.getInstance());
    }

    /** Uses JOSM's own code to turn the link into a tile request */
    @Test
    void testJosmUnderstandsLink() throws Exception {
        ImageryInfo info = new ImageryInfo("test", HeatmapLink.build(Sport.RIDE, Color.BLUERED, COOKIES));
        assertEquals(ImageryInfo.ImageryType.TMS, info.getImageryType());
        assertEquals(3, info.getMinZoom());
        assertEquals(15, info.getMaxZoom());
        TemplatedTMSTileSource source = new TemplatedTMSTileSource(info);
        assertEquals("https://content-a.strava.com/identified/globalheat/ride/bluered/12/2200/1343.png",
                source.getTileUrl(12, 2200, 1343));
        assertEquals(HeatmapCookiesTest.HEADER, source.getHeaders().get("cookie"));
    }

    @Test
    void testReplaceCookies() {
        String base = "tms[3,15]:https://content-a.strava.com/identified/globalheat/all/hot/{zoom}/{x}/{y}.png";
        String expected = base + "{header(cookie," + HeatmapCookiesTest.HEADER + ")}";
        assertEquals(expected, HeatmapLink.withCookies(base, COOKIES));
        assertEquals(expected, HeatmapLink.withCookies(base + "{header(cookie,old=1;_strava4_session=2;)}", COOKIES));
    }

    @Test
    void testIsHeatmap() {
        assertTrue(HeatmapLink.isHeatmap(HeatmapLink.build(Sport.ALL, Color.HOT, COOKIES)));
        assertFalse(HeatmapLink.isHeatmap("tms:https://tile.openstreetmap.org/{zoom}/{x}/{y}.png"));
        assertFalse(HeatmapLink.isHeatmap(null));
    }

    @Test
    void testUpdateEntries() {
        ImageryLayerInfo.instance.clear();
        ImageryInfo osm = new ImageryInfo("osm", "tms:https://tile.openstreetmap.org/{zoom}/{x}/{y}.png");
        ImageryInfo old = new ImageryInfo("my heatmap",
                "tms[3,14]:https://content-a.strava.com/identified/globalheat/run/blue/{zoom}/{x}/{y}.png{header(cookie,old=1;)}");
        ImageryLayerInfo.instance.add(osm);
        ImageryLayerInfo.instance.add(old);

        // The existing entry is updated and used, with the zoom limit of the user
        assertSame(old, HeatmapLayers.updateEntries(Sport.RUN, Color.BLUE, COOKIES));
        assertEquals(2, ImageryLayerInfo.instance.getLayers().size());
        assertTrue(old.getExtendedUrl().endsWith("{header(cookie," + HeatmapCookiesTest.HEADER + ")}"));
        assertEquals(14, old.getMaxZoom());
        assertTrue(old.getIcon().startsWith("data:image/svg+xml;base64,"));
        assertNull(osm.getIcon());
        assertEquals("tms:https://tile.openstreetmap.org/{zoom}/{x}/{y}.png", osm.getExtendedUrl());

        // Another heatmap gets an entry of its own, only once
        HeatmapLayers.updateEntries(Sport.ALL, Color.HOT, COOKIES);
        HeatmapLayers.updateEntries(Sport.ALL, Color.HOT, COOKIES);
        assertEquals(3, ImageryLayerInfo.instance.getLayers().size());
    }
}
