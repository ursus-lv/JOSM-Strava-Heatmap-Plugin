// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.layer.ImageryLayer;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerAddEvent;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerChangeListener;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerOrderChangeEvent;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerRemoveEvent;
import org.openstreetmap.josm.tools.Logging;

/**
 * Checks heatmap layers which are added without the plugin's dialog, e.g. from the imagery menu,
 * and renews the login if Strava refuses it.
 */
class HeatmapLayerListener implements LayerChangeListener {

    /** Several layers may be added at once, but one login is enough */
    private final AtomicBoolean busy = new AtomicBoolean();

    @Override
    public void layerAdded(LayerAddEvent e) {
        if (HeatmapLayers.isUpdating() || !(e.getAddedLayer() instanceof ImageryLayer)) {
            return;
        }
        String url = ((ImageryLayer) e.getAddedLayer()).getInfo().getExtendedUrl();
        if (HeatmapLink.isHeatmap(url) && busy.compareAndSet(false, true)) {
            MainApplication.worker.submit(() -> check(url));
        }
    }

    private void check(String url) {
        try {
            Optional<HeatmapCookies> cookies = HeatmapCookies.parse(url);
            if (cookies.isEmpty() || !HeatmapAuth.isAccepted(cookies.get())) {
                new HeatmapTask(null, null).run();
            }
        } catch (IOException e) {
            // No connection: a new login would not help
            Logging.warn(e);
        } finally {
            busy.set(false);
        }
    }

    @Override
    public void layerRemoving(LayerRemoveEvent e) {
        // Nothing to do
    }

    @Override
    public void layerOrderChanged(LayerOrderChangeEvent e) {
        // Nothing to do
    }
}
