// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import org.openstreetmap.josm.gui.PleaseWaitRunnable;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Color;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Sport;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.tools.Logging;

/**
 * Gets working cookies in the background and updates the layers.
 * The browser is only opened if Strava doesn't accept the stored cookies.
 */
class HeatmapTask extends PleaseWaitRunnable {

    private final Sport sport;
    private final Color color;
    private HeatmapCookies cookies;
    private String error;
    private volatile BrowserLogin login;
    private volatile boolean cancelled;

    /**
     * Constructs a new {@code HeatmapTask}.
     * @param sport sport to show, or {@code null} to only renew existing layers
     * @param color color to show, or {@code null} to only renew existing layers
     */
    HeatmapTask(Sport sport, Color color) {
        super(tr("Strava Heatmap"));
        this.sport = sport;
        this.color = color;
    }

    @Override
    protected void realRun() {
        try {
            Optional<HeatmapCookies> stored = HeatmapAuth.load();
            if (stored.isPresent() && isWorking(stored.get())) {
                Logging.info("Strava Heatmap: the stored login still works");
                cookies = stored.get();
                return;
            }
            Logging.info("Strava Heatmap: new login needed");
            login = createLogin();
            if (cancelled) {
                return;
            }
            progressMonitor.indeterminateSubTask(tr("Please sign in to Strava in the browser window..."));
            Optional<HeatmapCookies> fresh = login.run();
            if (fresh.isEmpty()) {
                cancelled = true;
                return;
            }
            progressMonitor.indeterminateSubTask(tr("Checking access to the heatmap..."));
            if (HeatmapAuth.isAccepted(fresh.get())) {
                cookies = fresh.get();
                HeatmapAuth.store(cookies);
            } else {
                error = tr("Strava refused access to the heatmap. Please try again.");
            }
        } catch (IOException e) {
            Logging.error(e);
            error = e.getLocalizedMessage();
        }
    }

    /** Requests a tile only if the expiry time is unknown, e.g. for cookies from a link made with the userscript */
    private boolean isWorking(HeatmapCookies stored) throws IOException {
        Optional<Boolean> byTime = HeatmapAuth.isValidByTime(stored);
        if (byTime.isPresent()) {
            return byTime.get();
        }
        progressMonitor.indeterminateSubTask(tr("Checking access to the heatmap..."));
        return HeatmapAuth.isAccepted(stored);
    }

    private static BrowserLogin createLogin() throws IOException {
        Path browser = BrowserLocator.find().orElseThrow(() -> new IOException(
                tr("No supported browser found (Chrome, Edge, Brave, Vivaldi or Chromium).\n"
                        + "Install one of them, or set the path of the browser in the advanced preference {0}.",
                        BrowserLocator.PREF_PATH)));
        Path profile = Config.getDirs().getUserDataDirectory(true).toPath().resolve("stravaheatmap").resolve("browser-profile");
        return new BrowserLogin(browser, profile);
    }

    @Override
    protected void cancel() {
        cancelled = true;
        if (login != null) {
            login.cancel();
        }
    }

    @Override
    protected void finish() {
        if (cancelled) {
            return;
        }
        if (error != null) {
            StravaHeatmapAction.showError(error);
        } else if (cookies != null) {
            if (sport != null) {
                HeatmapLayers.show(sport, color, cookies);
            } else {
                HeatmapLayers.renew(cookies);
            }
        }
    }
}
