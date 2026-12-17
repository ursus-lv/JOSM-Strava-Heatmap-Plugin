// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.openstreetmap.josm.tools.Logging;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

/**
 * Opens Strava in a separate browser window, waits until the user is logged in and reads the heatmap cookies.
 * <p>
 * Unlike OpenStreetMap, Strava can't hand the heatmap access to JOSM with OAuth, and cookies of the user's normal
 * browser can't be read by other programs. So the window uses a browser profile of its own. The profile is kept:
 * as long as its Strava login is valid, new cookies are available without entering the password again.
 */
class BrowserLogin {

    /** Strava addresses, replaced in tests */
    record Site(String heatmapUrl, String loginUrl, String cookieDomain) {
        static final Site STRAVA = new Site("https://www.strava.com/maps/global-heatmap",
                "https://www.strava.com/login?redirect=%2Fmaps%2Fglobal-heatmap", "strava.com");
    }

    /** Cookie with the Strava login, only used to keep the user signed in inside the separate profile */
    private static final String SESSION_COOKIE = "_strava4_session";
    private static final Duration SESSION_LIFETIME = Duration.ofDays(365);
    private static final Duration START_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration LOGIN_TIMEOUT = Duration.ofMinutes(10);
    /** Time for the heatmap page to set the cookies, before the login page is opened */
    private static final Duration COOKIE_GRACE = Duration.ofSeconds(6);

    private final Path browser;
    private final Path profile;
    private final Site site;
    private final List<String> extraArguments;
    private final CountDownLatch cancelled = new CountDownLatch(1);

    BrowserLogin(Path browser, Path profile) {
        this(browser, profile, Site.STRAVA, List.of());
    }

    BrowserLogin(Path browser, Path profile, Site site, List<String> extraArguments) {
        this.browser = browser;
        this.profile = profile;
        this.site = site;
        this.extraArguments = extraArguments;
    }

    /** Stops waiting and closes the browser window. */
    void cancel() {
        cancelled.countDown();
    }

    /**
     * Runs the login. Blocks until it is finished.
     * @return the cookies, or empty if the user cancelled or closed the window
     * @throws IOException if the browser can't be used, or the login takes too long
     */
    Optional<HeatmapCookies> run() throws IOException {
        Files.createDirectories(profile);
        int port = findFreePort();
        Process process = start(port);
        boolean connected = false;
        try (DevTools devTools = connect(port)) {
            if (devTools == null) {
                return Optional.empty();
            }
            connected = true;
            try {
                return waitForCookies(devTools);
            } finally {
                keepLogin(devTools);
                closeBrowser(devTools);
            }
        } finally {
            if (!connected) {
                process.destroy();
            }
        }
    }

    private Process start(int port) throws IOException {
        List<String> command = new ArrayList<>(List.of(browser.toString(),
                "--user-data-dir=" + profile.toAbsolutePath(),
                // A fixed port, as browsers report themselves as automated when started with port 0
                "--remote-debugging-port=" + port,
                "--no-first-run",
                "--no-default-browser-check",
                "--disable-sync",
                "--disable-background-mode",
                "--new-window"));
        command.addAll(extraArguments);
        command.add("about:blank");
        return new ProcessBuilder(command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    /** Returns {@code null} if cancelled */
    private DevTools connect(int port) throws IOException {
        long end = System.nanoTime() + START_TIMEOUT.toNanos();
        while (!pause(300)) {
            try {
                return DevTools.connect(port);
            } catch (IOException e) {
                Logging.trace(e);
                if (System.nanoTime() > end) {
                    throw new IOException(tr("Could not connect to the browser. "
                            + "If a Strava login window is still open, close it and try again."), e);
                }
            }
        }
        return null;
    }

    private Optional<HeatmapCookies> waitForCookies(DevTools devTools) throws IOException {
        try {
            removeOldCookies(devTools);
            navigate(devTools, site.heatmapUrl());
            long start = System.nanoTime();
            boolean loginOpened = false;
            boolean wasOnDashboard = false;
            while (!pause(1000)) {
                Optional<HeatmapCookies> cookies = readCookies(devTools);
                if (cookies.isPresent()) {
                    return cookies;
                }
                Optional<JsonObject> page = findPage(devTools);
                if (page.isEmpty()) {
                    // The user closed the window, but the browser still runs
                    return Optional.empty();
                }
                long elapsed = System.nanoTime() - start;
                if (elapsed > LOGIN_TIMEOUT.toNanos()) {
                    throw new IOException(tr("No Strava heatmap login within {0} minutes.", LOGIN_TIMEOUT.toMinutes()));
                }
                boolean onDashboard = isDashboard(page.get().getString("url", ""));
                if (!loginOpened && elapsed > COOKIE_GRACE.toNanos()) {
                    loginOpened = true;
                    navigate(devTools, site.loginUrl());
                } else if (onDashboard && wasOnDashboard) {
                    // The login ended on the dashboard instead of the heatmap, and no redirect followed
                    onDashboard = false;
                    navigate(devTools, site.heatmapUrl());
                }
                wasOnDashboard = onDashboard;
            }
            return Optional.empty();
        } catch (IOException e) {
            if (devTools.isClosed()) {
                // The user closed the browser
                Logging.debug(e);
                return Optional.empty();
            }
            throw e;
        }
    }

    private boolean isDashboard(String url) {
        try {
            URI uri = URI.create(url);
            return URI.create(site.heatmapUrl()).getHost().equals(uri.getHost())
                    && uri.getPath() != null && uri.getPath().startsWith("/dashboard");
        } catch (IllegalArgumentException e) {
            Logging.trace(e);
            return false;
        }
    }

    /** Removes heatmap cookies of an earlier login, to not mistake them for new ones. The login itself is kept. */
    private void removeOldCookies(DevTools devTools) throws IOException {
        String session = attach(devTools);
        for (JsonObject cookie : allCookies(devTools)) {
            String name = cookie.getString("name");
            if (HeatmapCookies.REQUIRED.contains(name) || HeatmapCookies.EXPIRES.equals(name)) {
                devTools.call(session, "Network.deleteCookies", Json.createObjectBuilder()
                        .add("name", name)
                        .add("domain", cookie.getString("domain"))
                        .add("path", cookie.getString("path")));
            }
        }
    }

    /**
     * Strava's login cookie is deleted when the browser closes. Gives it an expiry date,
     * so that the user is still signed in when the window is opened the next time.
     */
    private void keepLogin(DevTools devTools) {
        if (devTools.isClosed()) {
            return;
        }
        try {
            List<JsonObject> cookies = allCookies(devTools);
            // Names only, the values are secret
            Logging.info("Strava Heatmap: cookies in the browser: {0}",
                    cookies.stream().map(c -> c.getString("name")).sorted().collect(Collectors.joining(", ")));
            for (JsonObject cookie : cookies) {
                if (SESSION_COOKIE.equals(cookie.getString("name")) && cookie.getBoolean("session", false)) {
                    JsonObjectBuilder copy = Json.createObjectBuilder()
                            .add("name", SESSION_COOKIE)
                            .add("value", cookie.getString("value"))
                            .add("domain", cookie.getString("domain"))
                            .add("path", cookie.getString("path"))
                            .add("secure", cookie.getBoolean("secure"))
                            .add("httpOnly", cookie.getBoolean("httpOnly"))
                            .add("expires", Instant.now().plus(SESSION_LIFETIME).getEpochSecond());
                    if (cookie.containsKey("sameSite")) {
                        copy.add("sameSite", cookie.getString("sameSite"));
                    }
                    devTools.call(null, "Storage.setCookies", Json.createObjectBuilder()
                            .add("cookies", Json.createArrayBuilder().add(copy)));
                }
            }
        } catch (IOException e) {
            // The user has to sign in again the next time
            Logging.warn(e);
        }
    }

    private Optional<HeatmapCookies> readCookies(DevTools devTools) throws IOException {
        Map<String, String> values = new HashMap<>();
        for (JsonObject cookie : allCookies(devTools)) {
            values.put(cookie.getString("name"), cookie.getString("value"));
        }
        return HeatmapCookies.from(values);
    }

    private List<JsonObject> allCookies(DevTools devTools) throws IOException {
        List<JsonObject> result = new ArrayList<>();
        for (JsonObject cookie : devTools.call(null, "Storage.getCookies", Json.createObjectBuilder())
                .getJsonArray("cookies").getValuesAs(JsonObject.class)) {
            String domain = cookie.getString("domain");
            if (domain.equals(site.cookieDomain()) || domain.endsWith('.' + site.cookieDomain())) {
                result.add(cookie);
            }
        }
        return result;
    }

    private static Optional<JsonObject> findPage(DevTools devTools) throws IOException {
        return devTools.call(null, "Target.getTargets", Json.createObjectBuilder())
                .getJsonArray("targetInfos").getValuesAs(JsonObject.class).stream()
                .filter(t -> "page".equals(t.getString("type", ""))).findFirst();
    }

    private static String attach(DevTools devTools) throws IOException {
        JsonObject page = findPage(devTools).orElseThrow(() -> new IOException("No browser tab"));
        JsonObjectBuilder params = Json.createObjectBuilder().add("targetId", page.getString("targetId")).add("flatten", true);
        return devTools.call(null, "Target.attachToTarget", params).getString("sessionId");
    }

    private static void navigate(DevTools devTools, String url) throws IOException {
        devTools.call(attach(devTools), "Page.navigate", Json.createObjectBuilder().add("url", url));
    }

    private static void closeBrowser(DevTools devTools) {
        if (!devTools.isClosed()) {
            try {
                devTools.call(null, "Browser.close", Json.createObjectBuilder());
            } catch (IOException e) {
                // The browser may be gone before it answers
                Logging.debug(e);
            }
        }
    }

    /** Waits, and returns {@code true} if the login was cancelled */
    private boolean pause(long millis) {
        try {
            return cancelled.await(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        }
    }

    private static int findFreePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }
}
