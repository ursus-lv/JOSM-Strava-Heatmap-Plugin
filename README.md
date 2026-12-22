# Strava Heatmap — JOSM Plugin

Adds the [Strava Global Heatmap](https://www.strava.com/maps/global-heatmap) to JOSM as an imagery layer.
You sign in to Strava in a browser window, and the plugin creates the TMS link with the needed cookies.

It replaces the manual steps of the
[Tampermonkey script](https://greasyfork.org/en/scripts/425091-strava-global-heatmap-tms-server-link-generator-for-josm).

## Usage

1. Open **Imagery → Strava Heatmap...** and select activities and color.
2. Press **Add layer**. If the stored login hasn't expired yet, the layer is added at once. Strava's cookies contain
   their expiry time, so no request is needed for this.
3. Otherwise a browser window opens with the Strava login. It has its own storage, separate from your normal browser, so
   the first time you have to sign in here, also to Google if you use it for Strava. When you are signed in, the window
   closes by itself and the layer is added.

Strava's heatmap cookies expire after about a day. To renew them, just add a heatmap layer again: either with the steps
above, or with its entry in the **Imagery** menu. While the browser window is still signed in, it closes after a few
seconds without asking for a password. All heatmap entries in the imagery preferences and all open heatmap layers are
updated, also those made with the script.

Strava has no tiles where nobody was active, for example on land for water sports. JOSM would show an error for each
of these tiles. **Hide "no tile" errors** in the dialog, selected by default, prevents that. It also hides other errors,
e.g. when the login expired. Unselect it, or select **Show errors** in the layer's context menu, to see them.

### Browsers

Chrome, Edge, Brave, Vivaldi and Chromium are found automatically. For another location, set the path of the program in
the advanced preference `stravaheatmap.browser.path`.

Firefox and Safari are not supported.

## How it works

JOSM's OpenStreetMap login uses OAuth: the website sends the browser back to JOSM with an access code. Strava doesn't
offer this for the heatmap, and other programs can't read the cookies of your normal browser. So the plugin:

1. starts the browser with a separate profile and a debugging port that is only reachable from your computer,
2. waits for the heatmap cookies (Chrome DevTools protocol) and closes the browser,
3. checks them with one tile and writes them into the link:

```
tms[3,15]:https://content-a.strava.com/identified/globalheat/all/hot/{zoom}/{x}/{y}.png{header(cookie,...)}
```

## Privacy

- The link contains only the four cookies for heatmap tiles, not your Strava session cookie. Still, don't share it. The
  same cookies are stored in the JOSM preference `stravaheatmap.cookies`.
- The plugin never sees your password.
- The separate browser profile keeps your logins (Strava, and Google if used). It is in the folder `stravaheatmap/browser-profile` of the JOSM
  user data directory. Delete the folder to sign out.

## Development

Needs JDK 21. The version number comes from git tags.

```
./gradlew build      # compile, test, create build/dist/JOSM.Strava.Heatmap.jar
./gradlew runJosm    # start a separate JOSM with the plugin
./gradlew debugJosm  # the same, with debugger port 3627
```

`BrowserLoginTest` runs an installed browser without window against a local imitation of the Strava login. It is skipped
if no browser is found.

`runJosm` keeps its data, including the browser profile, in `build/.josm`. `./gradlew clean` deletes it, so you have to
sign in again after that.

GitHub Actions builds and tests every push. The jar of each run is available as artifact on its page under **Actions**.

To release a version, push an annotated tag. The workflow then creates a GitHub release with the jar:

```
git tag -a v1.0.0 -m "First release"
git push origin v1.0.0
```

To install a local build, copy `build/dist/JOSM.Strava.Heatmap.jar` to the `plugins` folder of the JOSM user data directory and
enable **JOSM.Strava.Heatmap** in the plugin preferences.

## License

GPL v2 or later, see [LICENSE](LICENSE).

This plugin is not affiliated with Strava.
