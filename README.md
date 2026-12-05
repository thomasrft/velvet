# Velvet

**Velvet** is an open-source, streamlined cinema & series client built with **Kotlin Multiplatform / Compose Multiplatform**, connected to your **Stremio** account and tuned for direct HTTP/HTTPS streams.

One shared codebase (`composeApp`) targeting:
- **Google TV / Android TV** (D-pad remote navigation + Leanback launcher banner)
- **Android Mobile & Tablet** (adaptive touch UI with bottom navigation bar)
- **Desktop (macOS / Windows / Linux)** (Compose Desktop control deck + `mpv` / `IINA` / `VLC` / `ffplay`)

---

## Download

Prebuilt installers are published on the [**Releases page**](https://github.com/thomasrft/velvet/releases/latest):

- **Android / Google TV** (`.apk`): sideload via Downloader, Send Files to TV, or `adb install -r Velvet-*-android.apk`
- **macOS** (`.dmg`): Apple Silicon — open the `.dmg` and drag `Velvet.app` into `Applications` (recommended: `brew install mpv`)
- **Windows** (`.msi`): run the MSI installer
- **Linux** (`.deb`): install with `sudo apt install ./velvet_*.deb`

---

## Why Velvet?

Stremio is extremely flexible, but its default interface often fails the **“living-room couch test”** for non-technical family members:

- **1-Click Playback Instead of File Guessing**: Picking between 20 cryptic release strings (`2160p.HDR.DV.MULTI.x265`) before every episode adds friction. Velvet reads your existing Stremio addons and automatically selects the best direct HTTP/HTTPS stream matching your profile preferences (4K/1080p, VOSTFR/VF, or original French audio without forced subtitles).
- **Real Family Profiles & PIN-Protected Kids Space**: Standard Stremio shares one global library and watch history. Velvet adds customizable household profiles with separate *My List*, *Continue Watching*, audio/quality preferences, and a 4-digit PIN lock for **Kids** profiles.
- **Turnkey Living-Room Experience**: Built to feel like a native streaming TV app out of the box—autoplay backdrop trailers on Android TV/Mobile, pause X-Ray cast overlay, Previous/Next episode controls, and full cross-platform parity.

| Feature | Standard Stremio | Velvet |
| :--- | :--- | :--- |
| Stream selection | Manual list of releases every time | **1-click auto-pick** (4K/1080p, audio/sub rules) + optional *Sources* picker |
| Household profiles | Single shared account/list | **Up to 6 customizable profiles** (Cloud-synced primary + local secondary) |
| Kids safety | None natively | **Kids profile** with family filtering + **4-digit PIN exit lock** |
| Original-language audio rule | Manual track switching | **Auto French audio (no forced subs)** when original language is French |
| Trailer previews | Manual / external | **Netflix-style autoplay trailers** on Android TV/Mobile (lifecycle-safe) |
| Pause cast info | Not included | **Pause X-Ray cast & director overlay** |

---

## Features

- **1-Click Direct HTTP/HTTPS Playback**: Automatically ranks and starts the best cached HTTP/HTTPS stream based on your profile preferences (**4K / 1080p**, **Preferred Language** (`FR / EN / ES / DE / IT / PT`), and **Audio Mode** (`VO + Subtitles`, `Dubbed / Preferred Language`, or `Original Audio Only`)). Uncached P2P torrent streams (`infoHash` without an HTTP URL) are skipped so playback starts reliably without P2P swarming.
- **Automatic Native-Language Detection**: Titles whose original language matches your profile's preferred language automatically play in native audio without forced subtitles.
- **Customizable Multi-Profiles & Kids Mode**: Create, rename, color-code, or remove profiles (`Principal` synced with your Stremio cloud library, secondary local profiles, and PIN-locked `Kids` profiles).
- **Discover & Personalized Recommendations**: Home hero banner, *Continue Watching*, *My List*, Top 10 Movies & Series, recent releases, genre filters, and recommendations based on your watch history.
- **Autoplay Trailers (Android TV & Mobile)**: Configurable backdrop trailer previews (**With sound** / **Muted** / **Off**) on series/movie details and the Home hero, automatically stopping and releasing WebView/ExoPlayer whenever you leave the screen or app.
- **Series Controls & Pause X-Ray Cast**: Quick Previous / Next episode switching, full season/episode picker, and actor portraits & roles (via TVMaze / Wikipedia) on pause.
- **Flexible Addon Compatibility**: Compatible with any HTTP/HTTPS stream and metadata addons configured on your Stremio account, including multi-resource manifests and TMDB-backed catalogs with automatic `tmdb:` to IMDb `tt...` resolution.

> **Disclaimer:** Velvet is an independent, unofficial open-source interface client and is not affiliated with Stremio. Velvet does not host, index, provide, scrape, or distribute any media content, and comes with **no preinstalled scrapers or third-party addons**. The app only communicates with the official Stremio account API and the user's own configured addons. Users are solely responsible for the addons they attach to their account and for complying with applicable laws in their jurisdiction.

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
