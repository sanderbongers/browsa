# TV browser

A web browser for Android TV that you can use with a D-pad remote. Type a web address or search from the start screen,
save pages as bookmarks, or choose Continue to return to the last page.

On a page, move the cursor with the D-pad and press Select to click. Hold Select to open the browsing controls,
where you can change the address, bookmark the page or adjust the zoom. Press Back to go back one page. On the first
page, Back returns to the start screen. Hold Select on a bookmark there to rename, move or remove it.

The browser is in development. Browsing, bookmarks and history work. Voice input, Settings, opening links from other
apps, full-screen video controls and content blocking are still in development.

On Google TV with Android System WebView 113, History can miss visits when a site changes the address without loading
a new page. The Back history can also be lost when Android recreates the app.

## Build and install

1. Install JDK 25 and the Android SDK with SDK Platform 37.2, Build Tools 36.0.0 and Platform Tools.
   Set `JAVA_HOME` to the JDK directory and `ANDROID_HOME` to the SDK directory. Add the SDK’s `platform-tools`
   directory to your path so you can run `adb`.
2. From the repository root, build the debug APK with the included Gradle wrapper.

   ```sh
   ./gradlew assembleDebug
   ```

3. Connect an Android TV device running Android 14 or newer with debugging enabled, or start a Google TV emulator
   running API 34 or newer. Check that the device appears as `device`. See the
   [Android Debug Bridge guide](https://developer.android.com/tools/adb) for connection instructions.

   ```sh
   adb devices
   ```

4. With one device connected, install the APK and open **TV browser** from the TV launcher.

   ```sh
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## Run the checks

Run the unit tests, Android lint, formatting checks and release build with the same command as CI.

```sh
./gradlew check assembleRelease
```

Compare the screen layouts with the checked-in screenshot references.

```sh
./gradlew testDebugScreenshotTestDefaultTestSuite
```

Run the device tests on a dedicated Google TV emulator (API 34). They exercise bookmarks, history and other app data.

```sh
./gradlew connectedDebugAndroidTest
```

Report problems in [GitHub Issues](https://github.com/sanderbongers/tv-browser/issues). For a problem on a particular
site, include the page address and the remote buttons that reproduce it.

## Licences

TV browser uses the [MIT licence](LICENSE). The bundled [Inter](https://github.com/rsms/inter/tree/v4.1) font
is a subset distributed under the [SIL Open Font License 1.1](app/src/main/assets/licenses/inter.txt).
[Material Symbols Rounded][symbols] uses the [Apache License 2.0](app/src/main/assets/licenses/material-symbols.txt).
The Gradle wrapper also uses the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

[symbols]: https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7
