package org.openstreetmap.josm.plugins.stravaheatmap;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.Optional;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import org.openstreetmap.josm.actions.JosmAction;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.widgets.JosmTextArea;
import org.openstreetmap.josm.spi.preferences.Config;

/**
 * Adds the heatmap, or renews its login.
 */
public class StravaHeatmapAction extends JosmAction {

    /** Constructs a new {@code StravaHeatmapAction}. */
    public StravaHeatmapAction() {
        super(tr("Strava Heatmap..."), "stravaheatmap",
                tr("Sign in to Strava and add the Global Heatmap, or renew an expired login"), null, true,
                "stravaheatmap/open", true);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        StravaHeatmapDialog dialog = new StravaHeatmapDialog();
        dialog.showDialog();
        switch (dialog.getValue()) {
        case StravaHeatmapDialog.SIGN_IN:
            dialog.saveSelection();
            signIn();
            break;
        case StravaHeatmapDialog.PASTE:
            dialog.saveSelection();
            paste();
            break;
        default:
            // Cancelled
        }
    }

    private static void signIn() {
        Optional<Path> browser = BrowserLocator.find();
        if (browser.isEmpty()) {
            showError(tr("No supported browser found (Chrome, Edge, Brave, Vivaldi or Chromium).\n"
                    + "Use \"Paste cookies\", or set the path of the browser in the advanced preference {0}.",
                    BrowserLocator.PREF_PATH));
            return;
        }
        Path profile = Config.getDirs().getUserDataDirectory(true).toPath().resolve("stravaheatmap").resolve("browser-profile");
        MainApplication.worker.submit(new HeatmapTask(new BrowserLogin(browser.get(), profile)));
    }

    private static void paste() {
        JosmTextArea text = new JosmTextArea(8, 60);
        text.setLineWrap(true);
        JPanel panel = new JPanel(new BorderLayout(0, 5));
        panel.add(new JLabel("<html>" + tr("Paste a Cookie header, a TMS link or a JSON cookie export. Needed cookies:")
                + "<br>" + String.join(", ", HeatmapCookies.REQUIRED) + "</html>"), BorderLayout.NORTH);
        panel.add(new JScrollPane(text), BorderLayout.CENTER);
        int answer = JOptionPane.showConfirmDialog(MainApplication.getMainFrame(), panel, tr("Strava Heatmap"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        Optional<HeatmapCookies> cookies = HeatmapCookies.parse(text.getText());
        if (cookies.isPresent()) {
            MainApplication.worker.submit(new HeatmapTask(cookies.get()));
        } else {
            showError(tr("The text does not contain all needed cookies:\n{0}", String.join("\n", HeatmapCookies.REQUIRED)));
        }
    }

    static void showError(String message) {
        JOptionPane.showMessageDialog(MainApplication.getMainFrame(), message, tr("Strava Heatmap"), JOptionPane.ERROR_MESSAGE);
    }
}
