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

## Build and install

Use JDK 25 and the Android SDK (Platform 37.2, Build Tools 36.0.0 and Platform Tools).
Connect an Android TV device or emulator running Android 14 or newer via [ADB](https://developer.android.com/tools/adb).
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

## Screenshot credits

[example.com][article] by Wikipedia contributors ([CC BY-SA 4.0][licence]).

[article]: https://en.wikipedia.org/wiki/Special:PermanentLink/1389912848
[licence]: https://creativecommons.org/licenses/by-sa/4.0/
