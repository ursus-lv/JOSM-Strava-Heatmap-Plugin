# Strava Heatmap — JOSM Plugin

Adds the [Strava Global Heatmap](https://www.strava.com/maps/global-heatmap) to JOSM as an imagery layer.
You sign in to Strava in a browser window, and the plugin creates the TMS link with the needed cookies.

It replaces the manual steps of the
[Tampermonkey script](https://greasyfork.org/en/scripts/425091-strava-global-heatmap-tms-server-link-generator-for-josm).

## Usage

1. Open **Imagery → Strava Heatmap...** and select activities and color.
2. Press **Sign in with browser**. A browser window opens with the Strava login.
   Select "remember me", if Strava offers it, to stay signed in for the next time.
3. Sign in. The window closes by itself and the heatmap layer is added.

Strava's heatmap cookies expire, often after about a day. When tiles stop loading, repeat the steps.
While the Strava login is still valid, no password is needed and the window closes after a few seconds.
All heatmap entries in the imagery preferences and all open heatmap layers are updated, also those made with the script.

### Browsers

Chrome, Edge, Brave, Vivaldi and Chromium are found automatically. For another location, set the path of the program in
the advanced preference `stravaheatmap.browser.path`.

With Firefox or Safari, use **Paste cookies**. It accepts a `Cookie` header, a TMS link made by the script, or a JSON
export of a cookie extension.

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

- The link contains only the four cookies for heatmap tiles, not your Strava session cookie. Still, don't share it.
- The plugin never sees your password.
- The separate browser profile keeps your Strava login. It is in the folder `stravaheatmap/browser-profile` of the JOSM
  user data directory. Delete the folder to sign out.

## Development

Needs JDK 21. The version number comes from git tags.

```
./gradlew build      # compile, test, create build/dist/stravaheatmap.jar
./gradlew runJosm    # start a separate JOSM with the plugin
./gradlew debugJosm  # the same, with debugger port 3627
```

`BrowserLoginTest` runs an installed browser without window against a local imitation of the Strava login. It is skipped
if no browser is found.

To install a local build, copy `build/dist/stravaheatmap.jar` to the `plugins` folder of the JOSM user data directory and
enable **stravaheatmap** in the plugin preferences.
