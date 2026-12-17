// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import java.util.ArrayList;
import java.util.List;

import org.openstreetmap.josm.data.imagery.ImageryInfo;
import org.openstreetmap.josm.data.imagery.ImageryLayerInfo;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.layer.AbstractTileSourceLayer;
import org.openstreetmap.josm.gui.layer.ImageryLayer;
import org.openstreetmap.josm.gui.layer.MainLayerManager;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Color;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Sport;

/**
 * Keeps the heatmap entries of the imagery preferences and the open heatmap layers up to date.
 */
final class HeatmapLayers {

    /** {@code true} while this class adds layers, only used in the event dispatch thread */
    private static boolean updating;

    private HeatmapLayers() {
        // Hide default constructor
    }

    static boolean isUpdating() {
        return updating;
    }

    /**
     * Shows a heatmap, and puts the cookies in all heatmap entries and open layers.
     * Must be called in the event dispatch thread.
     * @param sport sport to show
     * @param color color to show
     * @param cookies working cookies
     */
    static void show(Sport sport, Color color, HeatmapCookies cookies) {
        updating = true;
        try {
            ImageryInfo entry = updateEntries(sport, color, cookies);
            MainApplication.getMenu().imageryMenu.refreshImageryMenu();
            updateOpenLayers(cookies);
            if (MainApplication.getLayerManager().getLayersOfType(ImageryLayer.class).stream()
                    .noneMatch(l -> isSameTiles(l.getInfo(), entry))) {
                MainApplication.getLayerManager().addLayer(ImageryLayer.create(entry));
            }
        } finally {
            updating = false;
        }
    }

    /**
     * Puts new cookies in all heatmap entries and open layers.
     * Must be called in the event dispatch thread.
     * @param cookies working cookies
     */
    static void renew(HeatmapCookies cookies) {
        updating = true;
        try {
            updateCookies(cookies);
            ImageryLayerInfo.instance.save();
            MainApplication.getMenu().imageryMenu.refreshImageryMenu();
            updateOpenLayers(cookies);
        } finally {
            updating = false;
        }
    }

    private static void updateCookies(HeatmapCookies cookies) {
        for (ImageryInfo info : ImageryLayerInfo.instance.getLayers()) {
            if (HeatmapLink.isHeatmap(info.getExtendedUrl())) {
                info.setExtendedUrl(HeatmapLink.withCookies(info.getExtendedUrl(), cookies));
            }
        }
    }

    /**
     * Updates the imagery preferences.
     * @param sport sport to show
     * @param color color to show
     * @param cookies new cookies
     * @return the entry for the sport and color, added if needed
     */
    static ImageryInfo updateEntries(Sport sport, Color color, HeatmapCookies cookies) {
        ImageryInfo wanted = new ImageryInfo(HeatmapLink.name(sport, color), HeatmapLink.build(sport, color, cookies));
        updateCookies(cookies);
        ImageryInfo result = ImageryLayerInfo.instance.getLayers().stream()
                .filter(info -> isSameTiles(info, wanted)).findFirst().orElse(wanted);
        if (result == wanted) {
            ImageryLayerInfo.instance.add(result);
        }
        ImageryLayerInfo.instance.save();
        return result;
    }

    /** Compares the address only, the user may have changed name and zoom limits */
    private static boolean isSameTiles(ImageryInfo a, ImageryInfo b) {
        return HeatmapLink.withoutCookies(a.getUrl()).equals(HeatmapLink.withoutCookies(b.getUrl()));
    }

    /** A layer reads its URL only when it is created, so open layers with other cookies are replaced. */
    private static void updateOpenLayers(HeatmapCookies cookies) {
        MainLayerManager manager = MainApplication.getLayerManager();
        List<ImageryLayer> layers = new ArrayList<>(manager.getLayersOfType(ImageryLayer.class));
        for (ImageryLayer old : layers) {
            ImageryInfo info = new ImageryInfo(old.getInfo());
            String url = info.getExtendedUrl();
            if (!HeatmapLink.isHeatmap(url) || HeatmapLink.withCookies(url, cookies).equals(url)) {
                continue;
            }
            info.setExtendedUrl(HeatmapLink.withCookies(url, cookies));
            ImageryLayer replacement = ImageryLayer.create(info);
            manager.addLayer(replacement, false);
            replacement.setName(old.getName());
            replacement.setOpacity(old.getOpacity());
            replacement.setVisible(old.isVisible());
            if (old instanceof AbstractTileSourceLayer<?> from && replacement instanceof AbstractTileSourceLayer<?> to) {
                to.getDisplaySettings().applyFromPropertiesMap(from.getDisplaySettings().toPropertiesMap());
            }
            manager.moveLayer(replacement, manager.getLayers().indexOf(old));
            manager.removeLayer(old);
        }
    }
}
