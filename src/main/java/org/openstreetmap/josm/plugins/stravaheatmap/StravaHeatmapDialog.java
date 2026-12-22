// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.GridBagLayout;
import java.time.Instant;
import java.time.format.FormatStyle;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

import org.openstreetmap.josm.data.preferences.BooleanProperty;
import org.openstreetmap.josm.data.preferences.EnumProperty;
import org.openstreetmap.josm.gui.ExtendedDialog;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.widgets.JosmComboBox;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Color;
import org.openstreetmap.josm.plugins.stravaheatmap.HeatmapLink.Sport;
import org.openstreetmap.josm.tools.GBC;
import org.openstreetmap.josm.tools.date.DateUtils;

/**
 * Lets the user select the heatmap.
 */
class StravaHeatmapDialog extends ExtendedDialog {

    /** Button number, see {@link #getValue()} */
    static final int ADD = 1;

    static final EnumProperty<Sport> SPORT = new EnumProperty<>("stravaheatmap.sport", Sport.class, Sport.ALL);
    static final EnumProperty<Color> COLOR = new EnumProperty<>("stravaheatmap.color", Color.class, Color.HOT);

    private final JosmComboBox<Sport> sport = new JosmComboBox<>(Sport.values());
    /** If heatmap layers hide tile errors, see {@link HeatmapLayers#applyErrorSetting} */
    static final BooleanProperty HIDE_ERRORS = new BooleanProperty("stravaheatmap.hide-errors", true);

    private final JosmComboBox<Color> color = new JosmComboBox<>(Color.values());
    private final JCheckBox hideErrors = new JCheckBox(tr("Hide \"no tile\" errors"), HIDE_ERRORS.get());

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
        hideErrors.setToolTipText(tr("<html>Strava has no tiles where nobody was active, e.g. on land for water sports.<br>"
                + "Hides the errors of these tiles, but also other errors, e.g. when the login expired.</html>"));
        panel.add(hideErrors, GBC.eol().insets(0, 5, 0, 0));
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
        String time = DateUtils.getDateTimeFormatter(FormatStyle.MEDIUM, FormatStyle.SHORT).format(expires);
        return expires.isBefore(Instant.now()) ? tr("The current login expired: {0}", time)
                : tr("The current login is valid until: {0}", time);
    }

    void saveSelection() {
        SPORT.put((Sport) sport.getSelectedItem());
        COLOR.put((Color) color.getSelectedItem());
        HIDE_ERRORS.put(hideErrors.isSelected());
    }
}
