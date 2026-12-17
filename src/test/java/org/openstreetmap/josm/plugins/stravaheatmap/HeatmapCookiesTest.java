package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class HeatmapCookiesTest {

    static final String HEADER =
            "CloudFront-Key-Pair-Id=KEY;CloudFront-Policy=eyJ-_~__;CloudFront-Signature=sig~-_;_strava_idcf=a.b-c_d";

    @Test
    void testHeaderDropsSessionCookie() {
        HeatmapCookies cookies = HeatmapCookies.parse("_strava4_session=secret; " + HEADER.replace(";", "; ")
                + "; _strava_CloudFront-Expires=1700000000000").orElseThrow();
        assertEquals(HEADER, cookies.toHeader());
        assertEquals(Instant.ofEpochMilli(1700000000000L), cookies.getExpires().orElseThrow());
    }

    @Test
    void testTmsLink() {
        String link = "tms[3,15]:https://content-a.strava.com/identified/globalheat/all/hot/{zoom}/{x}/{y}.png"
                + "{header(cookie," + HEADER + ")}";
        assertEquals(HEADER, HeatmapCookies.parse(link).orElseThrow().toHeader());
    }

    @Test
    void testJson() {
        StringBuilder json = new StringBuilder("[{\"name\": \"_strava4_session\", \"value\": \"secret\"}");
        for (String cookie : HEADER.split(";")) {
            String[] parts = cookie.split("=");
            json.append(",\n{\"name\": \"").append(parts[0]).append("\", \"value\": \"").append(parts[1]).append("\"}");
        }
        assertEquals(HEADER, HeatmapCookies.parse(json.append(']').toString()).orElseThrow().toHeader());
    }

    @Test
    void testMissingCookie() {
        assertTrue(HeatmapCookies.parse(HEADER.replace("_strava_idcf", "other")).isEmpty());
        assertTrue(HeatmapCookies.parse("").isEmpty());
    }
}
