# Bookmark Pocket 0.3.0

[日本語の説明](README.ja.md)

An unofficial Android 10+ app for saving original illustrations and manga pages from your own pixiv bookmarks. It adapts [PixivUtil2 bookmark mode 6](https://github.com/Nandaka/PixivUtil2/tree/46bb910cd60c213c9199d939859670a044450239) to Android in Java. This project is independent of pixiv and the PixivUtil2 maintainers.

## First download

1. Install the signed APK. To update an existing installation, wait for downloads to finish and install a newer APK with the same signing certificate over it. Removing the app clears its preferences and login state.
2. Tap **English** or **日本語** in the header to switch languages. English is selected initially on English-language devices.
3. Tap **Sign in**, check the domain, and use the pixiv website. External identity providers are unsupported. Open your profile and tap **Back**. Check your numeric ID against the digits after `/users/` in your profile URL.
4. Choose a dedicated folder on internal storage, for example under Documents. The provider must support temporary files and renaming.
5. Choose public, private or both. Optionally enter your own bookmark tag. Use **Check bookmark count** to preview. Keep the app open during previews.
6. Start at 1 and try 3 works with **Save originals**. Each list starts with the newest work. **Both** applies the range to each list independently. Zero means all remaining works. Skipped works count toward the requested range.

## Options

| Setting | Default | Behavior |
| --- | --- | --- |
| Download two works at a time | Off | Up to two works in flight. Pages within one work stay in order. This can overlap metadata and image transfers. Speed varies. |
| Create a folder for each artist | Off | Uses the selected folder and creates a subfolder such as `Artist (12345)`. An existing folder for the same artist ID is reused if the display name changes. |
| Include the title in filenames | On | Uses `67890_p0 - Spring sky.jpg`. Turn off to use `67890_p0.jpg`. Unsafe characters are replaced and long names shortened. |
| Save one TXT file per work | On | Includes artist, title, tags, caption and work URL. Captions may contain HTML. |
| Download in background | Off | Grant notification access, then start a download. Stop from the app or the notification. |

Both path options together follow the default PixivUtil2 artist and title layout. Existing files are never reorganized. The selected folder and its immediate artist subfolders are scanned for old and new names. Images are skipped by work ID and page index, and TXT files by work ID. No content or integrity checks are performed on previously saved files. Move damaged copies elsewhere before retrying. The app does not sync a PC database. Animations, novels and inaccessible works are excluded.

## Operation and privacy

- Single mode spaces request starts by at least 1.5 seconds. Dual mode keeps that interval per host. HTTP 429 stops the run. Wait before retrying. Do not overload the service.
- Foreground-only downloads stop when the screen is left. Background downloads use an Android data-sync foreground service with a notification and a time-limited partial wake lock. Data and battery charges may apply. The app stops after six hours or earlier if Android intervenes. No automatic restarts. Rerun the range in the same folder to skip completed pages. An interrupted process can leave temporary BP-*.part files. Remove these only when no download is active.
- Android WebView manages login cookies. The app sends session cookies to www.pixiv.net for metadata and downloads images from i.pximg.net. The sign-in site may load external resources. No developer backend or analytics. Never send credentials or cookies to anyone.
- Saved files are unencrypted, including private bookmarks. Gallery, sync or backup apps may see them. Respect site terms and artists’ rights. Only download content you are allowed to save. Unofficial endpoints may change.

## Build and tests

Use JDK 17, Android SDK 35 and Gradle 8.9. Run `gradle assembleDebug` at the project root. For the SDK-only build on Linux, install Android Build Tools 35.0.0 and zip. Set ANDROID_HOME, KEYSTORE (absolute path to your own key) and KS_PASS (in your local environment), then run `bash build.sh`. Do not commit keys or passwords. A newly generated key cannot update an installation signed with another key.

Run these offline logic tests from Bash with org.json on the classpath. The fixtures come from the linked PixivUtil2 revision.

```sh
javac -encoding UTF-8 -cp json.jar -d out src/dev/eric/bookmarks/{Engine,Lang,Names}.java tests/{EngineTest,ParallelTest}.java
java -cp out:json.jar dev.eric.bookmarks.ParallelTest
java -cp out:json.jar dev.eric.bookmarks.EngineTest /path/to/PixivUtil2/test_data
```

The standalone tests in tests/ also include JUnit 4 and Robolectric API 35 scenarios for language selection, background state and the Android storage provider. They are excluded from the APK. Use a local test runner with access to java.io for Robolectric. No tests require a real account.

## Attribution

The upstream PixivUtil2 copyright and BSD 2-Clause terms are preserved in [assets/PixivUtil2-LICENSE.txt](assets/PixivUtil2-LICENSE.txt) and the app’s Help screen.
