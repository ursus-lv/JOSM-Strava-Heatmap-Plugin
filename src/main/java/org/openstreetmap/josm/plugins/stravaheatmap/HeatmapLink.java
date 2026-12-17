package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.marktr;
import static org.openstreetmap.josm.tools.I18n.tr;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds and updates JOSM imagery URLs for the heatmap.
 */
public final class HeatmapLink {

    /** Kind of activities shown */
    public enum Sport {
        ALL(marktr("All")),
        RIDE(marktr("Ride")),
        RUN(marktr("Run, walk, hike")),
        WATER(marktr("Water")),
        WINTER(marktr("Winter"));

        private final String label;

        Sport(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return tr(label);
        }
    }

    /** Color scheme */
    public enum Color {
        HOT(marktr("Hot")),
        BLUE(marktr("Blue")),
        PURPLE(marktr("Purple")),
        GRAY(marktr("Gray")),
        BLUERED(marktr("Blue-red")),
        ORANGE(marktr("Orange"));

        private final String label;

        Color(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return tr(label);
        }
    }

    private static final String TILES = "https://content-a.strava.com/identified/globalheat/";
    private static final Pattern HEATMAP =
            Pattern.compile("https://content-[^/]+\\.strava\\.com/identified/globalheat/");
    private static final Pattern COOKIE_HEADER =
            Pattern.compile("\\{header\\(cookie,[^}]*\\)\\}", Pattern.CASE_INSENSITIVE);

    private HeatmapLink() {
        // Hide default constructor
    }

    /**
     * Returns the layer name. JOSM caches tiles by layer name, so it must differ for each sport and color.
     * @param sport sport
     * @param color color
     * @return the name
     */
    public static String name(Sport sport, Color color) {
        return "Strava Heatmap (" + key(sport) + ", " + key(color) + ')';
    }

    /**
     * Returns the JOSM imagery URL.
     * @param sport sport
     * @param color color
     * @param cookies cookies
     * @return the URL, with type and zoom prefix
     */
    public static String build(Sport sport, Color color, HeatmapCookies cookies) {
        return withCookies("tms[3,15]:" + TILES + key(sport) + '/' + key(color) + "/{zoom}/{x}/{y}.png", cookies);
    }

    /**
     * Returns the address of a single tile, used to check cookies.
     * @param sport sport
     * @param color color
     * @return tile address
     */
    static String sampleTile(Sport sport, Color color) {
        return TILES + key(sport) + '/' + key(color) + "/12/2200/1343.png";
    }

    /**
     * Determines if an imagery URL shows the heatmap.
     * @param url imagery URL, with or without type prefix
     * @return {@code true} for heatmap URLs
     */
    public static boolean isHeatmap(String url) {
        return url != null && HEATMAP.matcher(url).find();
    }

    /**
     * Replaces the cookies in an imagery URL, or adds them.
     * @param url imagery URL
     * @param cookies new cookies
     * @return the new URL
     */
    public static String withCookies(String url, HeatmapCookies cookies) {
        return withoutCookies(url) + "{header(cookie," + cookies.toHeader() + ")}";
    }

    /**
     * Removes the cookies from an imagery URL.
     * @param url imagery URL
     * @return the URL without cookies
     */
    public static String withoutCookies(String url) {
        return COOKIE_HEADER.matcher(url).replaceAll("");
    }

    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ENGLISH);
    }
}
