// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.MainMenu;
import org.openstreetmap.josm.plugins.Plugin;
import org.openstreetmap.josm.plugins.PluginInformation;

/**
 * Adds the Strava Global Heatmap to JOSM, using the cookies of a Strava login made in a browser window.
 */
public class StravaHeatmapPlugin extends Plugin {

    /**
     * Called by JOSM when the plugin is loaded.
     * @param info plugin information
     */
    public StravaHeatmapPlugin(PluginInformation info) {
        super(info);
        MainMenu.add(MainApplication.getMenu().imageryMenu, new StravaHeatmapAction());
        MainApplication.getLayerManager().addLayerChangeListener(new HeatmapLayerListener());
    }
}
