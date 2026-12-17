// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.Optional;

import org.openstreetmap.josm.data.imagery.ImageryInfo;
import org.openstreetmap.josm.data.imagery.ImageryLayerInfo;
import org.openstreetmap.josm.data.preferences.LongProperty;
import org.openstreetmap.josm.data.preferences.StringProperty;
import org.openstreetmap.josm.tools.HttpClient;

/**
 * Stores the heatmap cookies between logins, and checks if Strava still accepts them.
 */
final class HeatmapAuth {

    /** Expiry of the stored cookies in milliseconds, 0 if unknown */
    static final LongProperty EXPIRES = new LongProperty("stravaheatmap.expires", 0L);
    private static final StringProperty COOKIES = new StringProperty("stravaheatmap.cookies", "");

    private static final int HTTP_OK = 200;

    private HeatmapAuth() {
        // Hide default constructor
    }

    static void store(HeatmapCookies cookies) {
        COOKIES.put(cookies.toHeader());
        EXPIRES.put(cookies.getExpires().map(Instant::toEpochMilli).orElse(0L));
    }

    /**
     * Returns the cookies of the last login.
     * @return the stored cookies, or else those of an existing imagery entry. They may be expired.
     */
    static Optional<HeatmapCookies> load() {
        Optional<HeatmapCookies> stored = HeatmapCookies.parse(COOKIES.get());
        if (stored.isPresent()) {
            return stored;
        }
        return ImageryLayerInfo.instance.getLayers().stream().map(ImageryInfo::getExtendedUrl)
                .filter(HeatmapLink::isHeatmap).map(HeatmapCookies::parse).flatMap(Optional::stream).findFirst();
    }

    /**
     * Requests a tile.
     * @param cookies cookies to check
     * @return {@code true} if Strava answers with HTTP 200
     * @throws IOException if there is no answer, e.g. without internet connection
     */
    static boolean isAccepted(HeatmapCookies cookies) throws IOException {
        return isAccepted(cookies, HeatmapLink.SAMPLE_TILE);
    }

    static boolean isAccepted(HeatmapCookies cookies, String tile) throws IOException {
        HttpClient client = HttpClient.create(URI.create(tile).toURL());
        client.useCache(false);
        client.setHeader("Cookie", cookies.toHeader());
        try {
            return client.connect().getResponseCode() == HTTP_OK;
        } finally {
            client.disconnect();
        }
    }
}
