# Lumora

> **Unofficial Fork Notice:** **Lumora** (`mohamedrihsab/lumora`) is an independent, unofficial fork maintained by [mohamedrihsab](https://github.com/mohamedrihsab), originally based on open-source CloudStream code. It is **not** affiliated with, maintained by, or endorsed by the upstream project.

**Warning: By default, Lumora does not include any video sources or media. You must add your own compatible repositories or extensions.**

## Downloads

| Platform | Release | Package |
| :--- | :--- | :--- |
| **Android (Alpha)** | [`Android-v4-alpha`](https://github.com/mohamedrihsab/lumora/releases/tag/Android-v4-alpha) | `Lumora-Android-v4-alpha.apk` (`app.lumora.stream.prerelease`) |
| **Windows (x64)** | [Releases](https://github.com/mohamedrihsab/lumora/releases) | `Lumora-*.msi`, `Lumora-*.exe`, `Lumora-windows-x64-portable.zip` |

## Highlights

### Android (`app.lumora.stream.prerelease`)
- **Liquid Glass UI:** Translucent surfaces, ambient glows, fluid motion, and **Theme Studio** (Obsidian Black, Clear Optics, Ice Frost, AMOLED Black) with optional seasonal snowflakes (Dec 20 – Jan 15).
- **TMDB-Powered For You:** Clean, adult-filtered TMDB discovery personalized on-device with title sanitization (`TitleSanitizer`) before opening Search.
- **Unified Detail & Real Downloads:** Single Detail screen with stream selection picker (quality, language, file size probing) and dedicated Downloads management.
- **Provider Pop-up Blocker:** Optional setting to suppress unsolicited redirects and toasts triggered by third-party extensions.
- **Hardened Extension Loading:** JSDelivr `refs/heads/` fix, raw-URL fallback, `PK` ZIP archive validation, and automatic rollback on failed loads.
- **In-App Updates:** Checks [`mohamedrihsab/lumora`](https://github.com/mohamedrihsab/lumora/releases/tag/Android-v4-alpha) using persistent release signing.

### Windows Desktop (`:desktopApp`)
- **Compose Multiplatform (JVM):** Packaged with a bundled Java runtime and full `libvlc` codec support (HEVC, AVC, MPEG4, DivX, AV1, AAC, AC3, DTS, FLAC, Opus, HLS, DASH).
- **Inbuilt Media Player & On-Screen Mini (PiP):** Built-in playback with subtitle/audio/quality switching and external player fallback.
- **100% On-Device Recommendations:** Local taste analysis with incognito mode and privacy controls.
- **Auto-Updater:** Checks [`mohamedrihsab/lumora`](https://github.com/mohamedrihsab/lumora/releases) for new desktop builds.

## Building from Source

### Android
```bash
./gradlew :app:testPrereleaseDebugUnitTest :app:lintPrereleaseDebug
./gradlew :app:assemblePrereleaseRelease
```

### Windows Desktop
```powershell
.\gradlew.bat :desktopApp:jvmTest
.\gradlew.bat :desktopApp:packageExe :desktopApp:packageMsi
.\gradlew.bat :desktopApp:createDistributable
```

## Legal & Disclaimer

Lumora does not host, upload, or manage any media content. It functions solely as a client interface for user-installed third-party extensions and publicly accessible links. Users are responsible for complying with local laws.

All releases and issues for Lumora are tracked on [GitHub](https://github.com/mohamedrihsab/lumora/issues).
