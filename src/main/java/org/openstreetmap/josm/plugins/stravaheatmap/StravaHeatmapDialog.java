// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.GridBagLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

import javax.swing.JLabel;
import javax.swing.JPanel;

import org.openstreetmap.josm.data.preferences.EnumProperty;
import org.openstreetmap.josm.gui.ExtendedDialog;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.widgets.JosmComboBox;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Color;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Sport;
import org.openstreetmap.josm.tools.GBC;

/**
 * Lets the user select the heatmap.
 */
class StravaHeatmapDialog extends ExtendedDialog {

    /** Button number, see {@link #getValue()} */
    static final int ADD = 1;

    static final EnumProperty<Sport> SPORT = new EnumProperty<>("stravaheatmap.sport", Sport.class, Sport.ALL);
    static final EnumProperty<Color> COLOR = new EnumProperty<>("stravaheatmap.color", Color.class, Color.HOT);

    private final JosmComboBox<Sport> sport = new JosmComboBox<>(Sport.values());
    private final JosmComboBox<Color> color = new JosmComboBox<>(Color.values());

    StravaHeatmapDialog() {
        super(MainApplication.getMainFrame(), tr("Strava Heatmap"),
                tr("Add layer"), tr("Cancel"));
        setButtonIcons("stravaheatmap", "cancel");
        setToolTipTexts(
                tr("Opens a browser window if a Strava login is needed. The window closes when you are signed in."),
                null);
        sport.setSelectedItem(SPORT.get());
        color.setSelectedItem(COLOR.get());

        JPanel panel = new JPanel(new GridBagLayout());
        panel.add(new JLabel(tr("Activities:")), GBC.std().insets(0, 0, 10, 5));
        panel.add(sport, GBC.eol().fill(GBC.HORIZONTAL).insets(0, 0, 0, 5));
        panel.add(new JLabel(tr("Color:")), GBC.std().insets(0, 0, 10, 5));
        panel.add(color, GBC.eol().fill(GBC.HORIZONTAL).insets(0, 0, 0, 5));
        panel.add(new JLabel(expiryText()), GBC.eol().insets(0, 5, 0, 0));
        setContent(panel);
        setDefaultButton(ADD);
        setCancelButton(2);
    }

    private static String expiryText() {
        long millis = HeatmapAuth.EXPIRES.get();
        if (millis == 0) {
            return "";
        }
        Instant expires = Instant.ofEpochMilli(millis);
        String time = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(expires);
        return expires.isBefore(Instant.now()) ? tr("The current login expired: {0}", time)
                : tr("The current login is valid until: {0}", time);
    }

    void saveSelection() {
        SPORT.put((Sport) sport.getSelectedItem());
        COLOR.put((Color) color.getSelectedItem());
    }
}
