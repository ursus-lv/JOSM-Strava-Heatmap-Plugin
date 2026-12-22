// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openstreetmap.josm.data.imagery.ImageryInfo;
import org.openstreetmap.josm.data.imagery.ImageryLayerInfo;
import org.openstreetmap.josm.data.preferences.JosmBaseDirectories;
import org.openstreetmap.josm.data.preferences.JosmUrls;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Color;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Sport;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.spi.preferences.MemoryPreferences;
import org.openstreetmap.josm.tools.Http1Client;
import org.openstreetmap.josm.tools.HttpClient;

import com.sun.net.httpserver.HttpServer;

class HeatmapAuthTest {

    private static final String OTHER_HEADER = HeatmapCookiesTest.HEADER.replace("=KEY", "=OTHER");

    /** Only once: the preference properties keep the instance they were created with */
    @BeforeAll
    static void setUpPreferences() {
        Config.setPreferencesInstance(new MemoryPreferences());
        Config.setBaseDirectoriesProvider(JosmBaseDirectories.getInstance());
        Config.setUrlsProvider(JosmUrls.getInstance());
        HttpClient.setFactory(Http1Client::new);
    }

    @BeforeEach
    void setUp() {
        Config.getPref().put("stravaheatmap.cookies", null);
        Config.getPref().put("stravaheatmap.expires", null);
        ImageryLayerInfo.instance.clear();
    }

    private static HeatmapCookies cookies(String text) {
        return HeatmapCookies.parse(text).orElseThrow();
    }

    @Test
    void testStoreAndLoad() {
        assertTrue(HeatmapAuth.load().isEmpty());
        HeatmapAuth.store(cookies(HeatmapCookiesTest.HEADER + ";_strava_CloudFront-Expires=1700000000000"));
        HeatmapCookies loaded = HeatmapAuth.load().orElseThrow();
        assertEquals(HeatmapCookiesTest.HEADER, loaded.toHeader());
        assertEquals(Instant.ofEpochMilli(1700000000000L), loaded.getExpires().orElseThrow());
        assertEquals(1700000000000L, HeatmapAuth.EXPIRES.get());

        HeatmapAuth.store(cookies(OTHER_HEADER));
        assertEquals(OTHER_HEADER, HeatmapAuth.load().orElseThrow().toHeader());
        assertEquals(0, HeatmapAuth.EXPIRES.get());
    }

    @Test
    void testIsValidByTime() {
        String expires = ";_strava_CloudFront-Expires=";
        long now = System.currentTimeMillis();
        assertEquals(Optional.of(true), HeatmapAuth.isValidByTime(cookies(HeatmapCookiesTest.HEADER + expires + (now + 3_600_000))));
        // Renewed a few minutes early
        assertEquals(Optional.of(false), HeatmapAuth.isValidByTime(cookies(HeatmapCookiesTest.HEADER + expires + (now + 60_000))));
        assertEquals(Optional.of(false), HeatmapAuth.isValidByTime(cookies(HeatmapCookiesTest.HEADER + expires + (now - 60_000))));
        assertEquals(Optional.empty(), HeatmapAuth.isValidByTime(cookies(HeatmapCookiesTest.HEADER)));
    }

    @Test
    void testLoadFromImageryEntry() {
        ImageryLayerInfo.instance.add(new ImageryInfo("osm", "tms:https://tile.openstreetmap.org/{zoom}/{x}/{y}.png"));
        assertTrue(HeatmapAuth.load().isEmpty());
        ImageryLayerInfo.instance.add(new ImageryInfo("heatmap",
                HeatmapLink.build(Sport.ALL, Color.HOT, cookies(OTHER_HEADER))));
        assertEquals(OTHER_HEADER, HeatmapAuth.load().orElseThrow().toHeader());

        // The stored login is newer than the one of the entry
        HeatmapAuth.store(cookies(HeatmapCookiesTest.HEADER));
        assertEquals(HeatmapCookiesTest.HEADER, HeatmapAuth.load().orElseThrow().toHeader());
    }

    @Test
    void testIsAccepted() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            boolean valid = HeatmapCookiesTest.HEADER.equals(exchange.getRequestHeaders().getFirst("Cookie"));
            boolean exists = "/tile.png".equals(exchange.getRequestURI().getPath());
            exchange.sendResponseHeaders(!valid ? 403 : exists ? 200 : 404, -1);
            exchange.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        try {
            assertTrue(HeatmapAuth.isAccepted(cookies(HeatmapCookiesTest.HEADER), base + "/tile.png"));
            assertFalse(HeatmapAuth.isAccepted(cookies(OTHER_HEADER), base + "/tile.png"));
            assertFalse(HeatmapAuth.isAccepted(cookies(HeatmapCookiesTest.HEADER), base + "/missing.png"));
        } finally {
            server.stop(0);
        }
        // Without connection, the answer is unknown
        assertThrows(IOException.class, () -> HeatmapAuth.isAccepted(cookies(HeatmapCookiesTest.HEADER), base + "/tile.png"));
    }
}
