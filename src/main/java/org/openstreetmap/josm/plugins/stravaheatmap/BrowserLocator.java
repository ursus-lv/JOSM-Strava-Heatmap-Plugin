// License: GPL. For details, see LICENSE file.
package org.openstreetmap.josm.plugins.stravaheatmap;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.tools.Logging;
import org.openstreetmap.josm.tools.PlatformManager;
import org.openstreetmap.josm.tools.Utils;

/**
 * Finds an installed Chromium based browser.
 */
final class BrowserLocator {

    /** Preference with the path of the browser executable */
    static final String PREF_PATH = "stravaheatmap.browser.path";

    private BrowserLocator() {
        // Hide default constructor
    }

    static Optional<Path> find() {
        List<Path> candidates = new ArrayList<>();
        String configured = Config.getPref().get(PREF_PATH);
        if (Utils.isStripEmpty(configured)) {
            addInstalled(candidates);
        } else {
            add(candidates, configured, "");
        }
        return candidates.stream().filter(Files::isRegularFile).filter(Files::isExecutable).findFirst();
    }

    private static void addInstalled(List<Path> result) {
        if (PlatformManager.isPlatformWindows()) {
            for (String relative : List.of(
                    "Google\\Chrome\\Application\\chrome.exe",
                    "Microsoft\\Edge\\Application\\msedge.exe",
                    "BraveSoftware\\Brave-Browser\\Application\\brave.exe",
                    "Vivaldi\\Application\\vivaldi.exe",
                    "Chromium\\Application\\chrome.exe")) {
                for (String variable : List.of("ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA")) {
                    add(result, System.getenv(variable), relative);
                }
            }
        } else if (PlatformManager.isPlatformOsx()) {
            for (String app : List.of("Google Chrome", "Microsoft Edge", "Brave Browser", "Vivaldi", "Chromium")) {
                String relative = app + ".app/Contents/MacOS/" + app;
                add(result, "/Applications", relative);
                add(result, System.getProperty("user.home") + "/Applications", relative);
            }
        } else {
            String path = Optional.ofNullable(System.getenv("PATH")).orElse("/usr/bin");
            for (String name : List.of("google-chrome", "google-chrome-stable", "microsoft-edge", "microsoft-edge-stable",
                    "brave-browser", "vivaldi", "vivaldi-stable", "chromium", "chromium-browser")) {
                for (String directory : path.split(File.pathSeparator)) {
                    add(result, directory, name);
                }
            }
        }
    }

    private static void add(List<Path> result, String directory, String relative) {
        if (!Utils.isStripEmpty(directory)) {
            try {
                result.add(Path.of(directory, relative));
            } catch (InvalidPathException e) {
                Logging.warn(e);
            }
        }
    }
}
