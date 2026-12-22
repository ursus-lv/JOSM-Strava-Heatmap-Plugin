// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.SwingUtilities;

import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.layer.ImageryLayer;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerAddEvent;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerChangeListener;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerOrderChangeEvent;
import org.openstreetmap.josm.gui.layer.LayerManager.LayerRemoveEvent;

/**
 * Applies the error setting to heatmap layers. Checks heatmap layers which are added without the plugin's dialog,
 * e.g. from the imagery menu, and renews the login if it expired.
 */
class HeatmapLayerListener implements LayerChangeListener {

    /** Several layers may be added at once, but one login is enough */
    private final AtomicBoolean busy = new AtomicBoolean();

    @Override
    public void layerAdded(LayerAddEvent e) {
        if (!(e.getAddedLayer() instanceof ImageryLayer)) {
            return;
        }
        ImageryLayer layer = (ImageryLayer) e.getAddedLayer();
        String url = layer.getInfo().getExtendedUrl();
        if (!HeatmapLink.isHeatmap(url)) {
            return;
        }
        HeatmapLayers.applyErrorSetting(layer);
        if (HeatmapLayers.isUpdating()) {
            return;
        }
        Optional<HeatmapCookies> stored = HeatmapAuth.load();
        if (stored.isPresent() && HeatmapAuth.isValidByTime(stored.get()).orElse(false)) {
            // No network access needed. The layer may still have older cookies, e.g. from the imagery menu.
            if (!HeatmapCookies.parse(url).map(HeatmapCookies::toHeader).equals(Optional.of(stored.get().toHeader()))) {
                // Not while JOSM is still adding the layer
                SwingUtilities.invokeLater(() -> HeatmapLayers.renew(stored.get()));
            }
        } else if (busy.compareAndSet(false, true)) {
            MainApplication.worker.submit(() -> {
                try {
                    new HeatmapTask(null, null).run();
                } finally {
                    busy.set(false);
                }
            });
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
