package org.openstreetmap.josm.plugins.stravaheatmap;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The cookies which the Strava tile server needs. The Strava session cookie is deliberately not one of them:
 * it gives access to the whole account and must not end up in an imagery URL.
 */
public final class HeatmapCookies {

    /** Cookies sent to the tile server */
    static final List<String> REQUIRED = List.of(
            "CloudFront-Key-Pair-Id", "CloudFront-Policy", "CloudFront-Signature", "_strava_idcf");
    /** Holds the expiry time in milliseconds, not sent to the tile server */
    static final String EXPIRES = "_strava_CloudFront-Expires";

    /** Excludes characters which would break the {header(...)} part of the URL or the header itself */
    private static final String VALUE = "[^\\s;,(){}\"]+";

    private final Map<String, String> values;
    private final Instant expires;

    private HeatmapCookies(Map<String, String> values, Instant expires) {
        this.values = values;
        this.expires = expires;
    }

    /**
     * Selects the heatmap cookies.
     * @param all cookie values by name, may contain other cookies
     * @return the heatmap cookies, or empty if one is missing or can't be used in a JOSM URL
     */
    public static Optional<HeatmapCookies> from(Map<String, String> all) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String name : REQUIRED) {
            String value = all.get(name);
            if (value == null || !value.matches(VALUE)) {
                return Optional.empty();
            }
            values.put(name, value);
        }
        return Optional.of(new HeatmapCookies(values, parseExpires(all.get(EXPIRES))));
    }

    /**
     * Finds the heatmap cookies in text: a Cookie header, a TMS link or a JSON export of a browser extension.
     * @param text the text
     * @return the heatmap cookies, or empty if one is missing
     */
    public static Optional<HeatmapCookies> parse(String text) {
        Map<String, String> found = new LinkedHashMap<>();
        List<String> names = new ArrayList<>(REQUIRED);
        names.add(EXPIRES);
        for (String name : names) {
            String quoted = Pattern.quote(name);
            Matcher header = Pattern.compile("(?<![\\w-])" + quoted + "=(" + VALUE + ")").matcher(text);
            Matcher json = Pattern.compile("\\{[^{}]*\"name\"\\s*:\\s*\"" + quoted + "\"[^{}]*\\}").matcher(text);
            if (header.find()) {
                found.put(name, header.group(1));
            } else if (json.find()) {
                Matcher value = Pattern.compile("\"value\"\\s*:\\s*\"([^\"]+)\"").matcher(json.group());
                if (value.find()) {
                    found.put(name, value.group(1));
                }
            }
        }
        return from(found);
    }

    private static Instant parseExpires(String millis) {
        try {
            return millis == null ? null : Instant.ofEpochMilli(Long.parseLong(millis));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Returns the value of the HTTP Cookie header.
     * @return the header value
     */
    public String toHeader() {
        return values.entrySet().stream().map(e -> e.getKey() + '=' + e.getValue()).collect(Collectors.joining(";"));
    }

    /**
     * Returns when the cookies stop working.
     * @return the time, if known
     */
    public Optional<Instant> getExpires() {
        return Optional.ofNullable(expires);
    }
}
