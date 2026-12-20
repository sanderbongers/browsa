# <img src=".github/images/icon.svg" width="32" height="32" alt=""> Browsa

A web browser for Android TV.

<table>
  <tr>
    <td width="50%" valign="top">
      <a href="docs/screenshots/start.png"><img src="docs/screenshots/start.png"
        alt="Start screen with bookmarks for Google, YouTube and Wikipedia"></a><br>
      Keep your bookmarks on the start screen, in your preferred order.
    </td>
    <td width="50%" valign="top">
      <a href="docs/screenshots/controls.png"><img src="docs/screenshots/controls.png"
        alt="Bookmark button focused above the Wikipedia article on example.com"></a><br>
      Hold Select on a page for bookmarks and the other controls.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <a href="docs/screenshots/address.png"><img src="docs/screenshots/address.png"
        alt="Two suggestions for “exa” above the on-screen keyboard"></a><br>
      Search the web, or pick a suggestion from your bookmarks and history.
    </td>
    <td width="50%" valign="top">
      <a href="docs/screenshots/history.png"><img src="docs/screenshots/history.png"
        alt="Visited sites under Today, Yesterday and Friday 18 December"></a><br>
      Reopen a page you visited earlier.
    </td>
  </tr>
</table>

## Features

- Move a cursor over the page with the remote’s directional pad, and scroll by moving it to the edge of the screen.
- Open the controls by holding Select, or by pressing Up at the top of a page. Press Down to close them.
- Add bookmarks to the start screen, and move, rename or remove them there.
- Pick up the last page where you left it.
- Search with DuckDuckGo, Google, Kagi or an engine of your own, with optional search suggestions.
- Get suggestions from your bookmarks and history as you type.
- Enlarge the text on a page up to 175%, remembered per site.
- See the pages you visited by day, and remove one or all of them.
- Clear your history, cookies and cache.
- Make Browsa the default browser, so links from other apps open in it.

## Requirements

- Android 12 or newer. Browsa 0.1.0 is a pre-release.
- A computer with [`adb`](https://developer.android.com/tools/adb) on the same network as the TV.
- **Wireless debugging** turned on. To show **Developer options**, select **Android TV OS build** seven times in
  **Settings > System > About**.

## Install

1. Download `browsa-0.1.0.apk` and its `.sha256` file from
   [Releases](https://github.com/sanderbongers/browsa/releases), and [verify them](#verify-the-download).
2. Pair with the TV and connect, using the address, ports and code on the TV's
   **Settings > System > Developer options > Wireless debugging** screen:

   ```sh
   adb pair <tv-ip>:<pairing-port>
   adb connect <tv-ip>:<connection-port>
   ```

3. Install Browsa, then open it from the TV's app list:

   ```sh
   adb install -r browsa-0.1.0.apk
   ```

Browsa doesn't update itself. To update, download the new version and install it over the old one in the same way.

### Verify the download

```sh
shasum -a 256 -c browsa-0.1.0.apk.sha256
apksigner verify --print-certs browsa-0.1.0.apk
```

The first should end in `OK`. The second (from the Android SDK Build-Tools) must show:

```text
Signer #1 certificate DN: CN=Browsa
Signer #1 certificate SHA-256 digest: 2077cb5c45e95a3c7a22d7b694c78d9364f0ce161f170ff45de0e59603708801
```

If either check fails, don't install it.

## Known limitations

- No tabs: links that ask for a new tab open in the same one.
- No downloads or file uploads, and no camera or microphone for websites.
- Signing in with a Google account may not work, because Google blocks it in browsers based on WebView.

## Build from source

Use JDK 25 and the Android SDK (Platform 37.2, Build Tools 36.0.0 and Platform Tools).
Connect an Android TV device or emulator running Android 12 or newer via [ADB](https://developer.android.com/tools/adb).
From the repository root, run

```sh
./gradlew installDebug
```

Open **Browsa** from the TV launcher.

## Development

Run the same checks and release build as CI with `./gradlew check assembleRelease bundleRelease`.
To check a UI change locally, run `./gradlew updateDebugScreenshotTestDefaultTestSuite` before editing,
then `./gradlew testDebugScreenshotTestDefaultTestSuite` afterward.

After changing what happens at startup, run `./gradlew generateBaselineProfile` with one emulator connected and commit
the result. Android uses this profile to start the app faster.

## License

[MIT](LICENSE). The screenshots show [example.com][article] by Wikipedia contributors ([CC BY-SA 4.0][licence]).

[article]: https://en.wikipedia.org/wiki/Special:PermanentLink/1389912848
[licence]: https://creativecommons.org/licenses/by-sa/4.0/
