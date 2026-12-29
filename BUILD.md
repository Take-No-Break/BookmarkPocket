# Build Bookmark Pocket

**Android** · Use Android SDK 35, JDK 17 and Gradle 8.9. Run `gradle assembleDebug` at the root. For a signed Linux build, set ANDROID_HOME, KEYSTORE and KS_PASS locally, then run `bash build.sh` with Android Build Tools 35.0.0 and zip available. Keep signing keys private. A different key cannot update an existing installation.

**Windows x64** · Use the .NET SDK and .NET Framework 4.8 developer pack on Windows. Run `dotnet build windows/BookmarkPocket.csproj -c Release`. Keep the output DLLs and license notices with the EXE. The portable release was compiled with Roslyn 4.12 against .NET Framework 4.8 and WebView2 SDK 1.0.3405.78, using the x64 WebView2Loader DLL.

**Tests** · Android logic and Robolectric tests are in `tests/`. For the offline Windows transfer test, compile `windows/SmokeTest.cs` with `windows/Downloads.cs` as a separate console program. It uses simulated responses and a temporary folder.

**Credits** · The Android downloader adapts the [PixivUtil2 bookmark handler](https://github.com/Nandaka/PixivUtil2/tree/46bb910cd60c213c9199d939859670a044450239) by Nandaka. See the [BSD 2-Clause notice](assets/PixivUtil2-LICENSE.txt). The Windows app uses [Microsoft WebView2](https://www.nuget.org/packages/Microsoft.Web.WebView2/1.0.3405.78). Bookmark Pocket is independent of pixiv.
