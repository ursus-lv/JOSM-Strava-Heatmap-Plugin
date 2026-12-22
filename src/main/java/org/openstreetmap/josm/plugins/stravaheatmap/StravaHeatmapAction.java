// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.event.ActionEvent;

import javax.swing.JOptionPane;

import org.openstreetmap.josm.actions.JosmAction;
import org.openstreetmap.josm.gui.MainApplication;

/**
 * Adds the heatmap.
 */
public class StravaHeatmapAction extends JosmAction {

    /** Constructs a new {@code StravaHeatmapAction}. */
    public StravaHeatmapAction() {
        super(tr("Strava Heatmap..."), "stravaheatmap",
                tr("Add the Strava Global Heatmap. Opens a browser window if a login is needed."), null, true,
                "stravaheatmap/open", true);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        StravaHeatmapDialog dialog = new StravaHeatmapDialog();
        dialog.showDialog();
        if (dialog.getValue() == StravaHeatmapDialog.ADD) {
            dialog.saveSelection();
            HeatmapLayers.applyErrorSetting();
            MainApplication.worker.submit(new HeatmapTask(StravaHeatmapDialog.SPORT.get(), StravaHeatmapDialog.COLOR.get()));
        }
    }

    static void showError(String message) {
        JOptionPane.showMessageDialog(MainApplication.getMainFrame(), message, tr("Strava Heatmap"), JOptionPane.ERROR_MESSAGE);
    }
}
