# Browsa

A web browser for Android TV.

<p>
  <a href="docs/screenshots/start.png"><img src="docs/screenshots/start.png" width="49%"
    alt="Start screen with bookmarks for Google, YouTube and Wikipedia"></a>
  <a href="docs/screenshots/browsing.png"><img src="docs/screenshots/browsing.png" width="49%"
    alt="Bookmark button focused above the Wikipedia article on example.com"></a>
</p>

## Features

- A cursor controlled by the TV remote’s directional pad.
- Web search and address suggestions from bookmarks and browsing history.
- Start-screen bookmarks in your preferred order.
- Text size up to 175%, remembered per site.
- Browsing history grouped by day.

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

## Screenshot credits

[example.com][article] by Wikipedia contributors ([CC BY-SA 4.0][licence]).

[article]: https://en.wikipedia.org/wiki/Special:PermanentLink/1389912848
[licence]: https://creativecommons.org/licenses/by-sa/4.0/
