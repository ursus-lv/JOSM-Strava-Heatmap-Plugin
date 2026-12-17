// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.spi.preferences.MemoryPreferences;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Runs a real browser without window against a local imitation of the Strava login. Skipped if there is no browser.
 */
@Timeout(value = 90, unit = TimeUnit.SECONDS)
class BrowserLoginTest {

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private Path browser;
    private Path profile;
    private BrowserLogin.Site site;

    @BeforeEach
    void setUp() throws IOException {
        Config.setPreferencesInstance(new MemoryPreferences());
        Optional<Path> found = BrowserLocator.find();
        assumeTrue(found.isPresent(), "No browser installed");
        browser = found.get();
        // Not a @TempDir: the browser may still hold files when the test ends
        profile = Files.createTempDirectory("stravaheatmap-test");
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        site = new BrowserLogin.Site(base + "/maps", base + "/login", "127.0.0.1");
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String cookie = Optional.ofNullable(exchange.getRequestHeaders().getFirst("Cookie")).orElse("");
        String body = "<html><body>" + path + "</body></html>";
        if (!path.startsWith("/favicon")) {
            requests.add(path);
        }
        if ("/login".equals(path)) {
            // Sign in at once with a cookie that ends with the browser session, and go to the dashboard like Strava may do
            exchange.getResponseHeaders().add("Set-Cookie", "_strava4_session=1; Path=/; HttpOnly");
            body = "<html><script>location.href = '/dashboard'</script></html>";
        } else if ("/maps".equals(path) && cookie.contains("_strava4_session=1")) {
            for (String value : HeatmapCookiesTest.HEADER.split(";")) {
                exchange.getResponseHeaders().add("Set-Cookie", value + "; Path=/; HttpOnly; Max-Age=3600");
            }
        }
        exchange.getResponseHeaders().add("Content-Type", "text/html");
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private BrowserLogin login() {
        return new BrowserLogin(browser, profile, site, List.of("--headless=new"));
    }

    @Test
    void testLoginAndRenewal() throws Exception {
        assertEquals(HeatmapCookiesTest.HEADER, login().run().orElseThrow().toHeader());
        assertEquals(List.of("/maps", "/login", "/dashboard", "/maps"), requests);

        // The profile is still logged in: new cookies without login page
        Thread.sleep(3000);
        requests.clear();
        assertEquals(HeatmapCookiesTest.HEADER, login().run().orElseThrow().toHeader());
        assertEquals(List.of("/maps"), requests);
    }

    @Test
    void testCancel() throws Exception {
        BrowserLogin login = login();
        login.cancel();
        assertTrue(login.run().isEmpty());
    }
}
