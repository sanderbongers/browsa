# TV browser

A web browser for Android TV. The remote’s directional pad moves a cursor around the page.
The address bar and browsing controls stay out of view until you hold Select.

![Start screen with a Continue tile for Moon and bookmarks for Google, YouTube and Wikipedia](docs/screenshots/start.png)

## Features

- Search the web or enter an address. Matching bookmarks and pages from your history appear as you type.
- Keep bookmarks on the start screen in the order you want. The Continue tile reopens your last page.
- Zoom in up to 175% to make a page easier to read from the couch.
- Revisit pages from your browsing history, grouped by day.

![Bookmark button focused above the Moon photograph on Wikipedia](docs/screenshots/browsing.png)

## Build and install

Use JDK 25 and the Android SDK (Platform 37.2, Build Tools 36.0.0 and Platform Tools).
Connect an Android TV device or emulator running Android 14 or newer via [ADB](https://developer.android.com/tools/adb).
From the repository root, run

```sh
./gradlew installDebug
```

Open **TV browser** from the TV launcher.

## Development

Run the same checks and release build as CI with `./gradlew check assembleRelease`.
The [project specification](SPEC.md) covers the remote controls, screens and planned features.

## Licences

TV browser uses the [MIT licence](LICENSE). The bundled [Inter](https://github.com/rsms/inter/tree/v4.1) font
is a subset distributed under the [SIL Open Font License 1.1](app/src/main/assets/licenses/inter.txt).
[Material Symbols Rounded][symbols] uses the [Apache License 2.0](app/src/main/assets/licenses/material-symbols.txt).
The Gradle wrapper also uses the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

The browsing screenshot includes [text by Wikipedia contributors][moon] ([CC BY-SA 4.0][text-licence]) and a
[photograph by Gregory H. Revera][photo] ([CC BY-SA 3.0][photo-licence]).

[moon]: https://en.wikipedia.org/wiki/Special:PermanentLink/1392345227
[text-licence]: https://creativecommons.org/licenses/by-sa/4.0/
[photo]: https://commons.wikimedia.org/wiki/File:FullMoon2010.jpg
[photo-licence]: https://creativecommons.org/licenses/by-sa/3.0/
[symbols]: https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7
