# Velvet

**Velvet** is an open-source, streamlined cinema & series client built with **Kotlin Multiplatform / Compose Multiplatform**, connected to your **Stremio** account and tuned for direct **Debrid** (HTTP/HTTPS) streams.

One shared codebase (`composeApp`) targeting:
- **Google TV / Android TV** (D-pad remote navigation + Leanback launcher banner)
- **Android Mobile & Tablet** (adaptive touch UI with bottom navigation bar)
- **Desktop (macOS / Windows / Linux)** (Compose Desktop control deck + `mpv` / `IINA` / `VLC` / `ffplay`)

---

## Features

- **1-Click Debrid Playback**: Automatically picks the best cached HTTP/HTTPS stream based on your profile preferences (default **4K + VOSTFR** with automatic French subtitles, or **VF** / **1080p**). Direct P2P torrent streams (`infoHash` without Debrid HTTP URL) are skipped.
- **Automatic French Original Detection**: Titles whose original language is French automatically play in French audio without forced subtitles, even in VOSTFR profiles.
- **Customizable Multi-Profiles & Kids Mode**: Create, rename, color-code, or remove profiles (`Principal` synced with your Stremio cloud library, secondary local profiles, and PIN-locked `Kids` profiles with family filtering).
- **Discover & Personalized Recommendations**: Home hero banner, *Continue Watching*, *My List*, Top 10 Movies & Series, recent releases, genre filters, and recommendations based on your watch history.
- **Autoplay Trailers (Android TV & Mobile)**: Netflix-style muted/unmuted backdrop trailer previews on series/movie details and the Home hero, automatically stopping and releasing WebView/ExoPlayer whenever you leave the screen or app.
- **Series Controls & Pause X-Ray Cast**: Quick Previous / Next episode switching, full season/episode picker, and actor portraits & roles (via TVMaze / Wikipedia) on pause.
- **Multi-Addon Compatibility**: Works seamlessly with **AIOStreams**, **AIOMetadata**, **Torrentio**, **Comet**, **MediaFusion**, and automatic `tmdb:` to IMDb `tt...` resolution.

> **Disclaimer:** Velvet is strictly an open-source media interface client for user-configured Stremio accounts and addons. It does not host, index, provide, or distribute any media content or third-party addons. Users are solely responsible for the addons they install and comply with local laws.

---

## Build & Run

Prerequisites: **JDK 17** and **Android SDK (API 35)** for Android targets.

### Desktop (macOS / Windows / Linux)

Run directly from Gradle:
```bash
./gradlew :composeApp:run
```

Build native macOS `.app` bundle (or `.dmg` via `packageDmg`):
```bash
./gradlew :composeApp:createDistributable
# Output: composeApp/build/compose/binaries/main/app/Velvet.app
```

> **macOS quick install:** `cp -R composeApp/build/compose/binaries/main/app/Velvet.app /Applications/`  
> **Recommended Desktop player:** install [`mpv`](https://mpv.io/) (`brew install mpv` on macOS) for live Play/Pause/Seek IPC control and Stremio progress sync. `IINA`, `VLC`, and `ffplay` are also supported out of the box.

### Android (Google TV, Phone & Tablet)

Build optimized release APK (R8 minified; falls back to debug keystore locally unless release signing env vars are set):
```bash
./gradlew :composeApp:assembleRelease
# Output: composeApp/build/outputs/apk/release/composeApp-release.apk
```

Optional release signing environment variables (used in CI):
- `VELVET_KEYSTORE_PATH`
- `VELVET_KEYSTORE_PASSWORD`
- `VELVET_KEY_ALIAS`
- `VELVET_KEY_PASSWORD`

Install via ADB:
```bash
adb install -r composeApp/build/outputs/apk/release/composeApp-release.apk
```

### Tests

```bash
./gradlew :composeApp:desktopTest :composeApp:testDebugUnitTest
```

---

## License

[MIT](LICENSE)
