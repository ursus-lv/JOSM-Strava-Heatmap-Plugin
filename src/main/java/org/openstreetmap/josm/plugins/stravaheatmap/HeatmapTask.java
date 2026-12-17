package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.Optional;

import org.openstreetmap.josm.gui.PleaseWaitRunnable;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Color;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Sport;
import org.openstreetmap.josm.tools.HttpClient;
import org.openstreetmap.josm.tools.Logging;

/**
 * Gets the cookies in the background, checks them and updates the layers.
 */
class HeatmapTask extends PleaseWaitRunnable {

    private final BrowserLogin login;
    private final Sport sport = StravaHeatmapDialog.SPORT.get();
    private final Color color = StravaHeatmapDialog.COLOR.get();
    private HeatmapCookies cookies;
    private String error;
    private volatile boolean cancelled;

    HeatmapTask(BrowserLogin login) {
        super(tr("Strava Heatmap"));
        this.login = login;
    }

    HeatmapTask(HeatmapCookies cookies) {
        super(tr("Strava Heatmap"));
        this.login = null;
        this.cookies = cookies;
    }

    @Override
    protected void realRun() {
        try {
            if (login != null) {
                progressMonitor.indeterminateSubTask(tr("Please sign in to Strava in the browser window..."));
                Optional<HeatmapCookies> result = login.run();
                if (result.isEmpty()) {
                    cancelled = true;
                    return;
                }
                cookies = result.get();
            }
            progressMonitor.indeterminateSubTask(tr("Checking access to the heatmap..."));
            check();
        } catch (IOException e) {
            Logging.error(e);
            error = e.getLocalizedMessage();
        }
    }

    private void check() throws IOException {
        HttpClient client = HttpClient.create(URI.create(HeatmapLink.sampleTile(sport, color)).toURL());
        client.setHeader("Cookie", cookies.toHeader());
        int code = client.connect().getResponseCode();
        client.disconnect();
        // Other codes don't say anything about the login
        if (code == 401 || code == 403) {
            error = tr("Strava refused access to the heatmap (HTTP {0}). Please sign in again.", code);
        }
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
            StravaHeatmapDialog.EXPIRES.put(cookies.getExpires().map(Instant::toEpochMilli).orElse(0L));
            HeatmapLayers.apply(sport, color, cookies);
        }
    }
}
