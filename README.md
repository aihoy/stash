# Stash

Stash is a personal save-and-organize app for Android. Share links, images, or text into Stash, and it fetches the content, analyzes it with AI, organizes saves into collections, and looks up official covers and information for the things you save.

## Download

APK builds are published under [Releases](https://github.com/aihoy/stash/releases).

1. Open the latest release.
2. Download the `Stash-*.apk` file.
3. Open it on your Android phone and allow installs from your browser or file manager if prompted.

Requires Android 8.0 (API 26) or newer. The APK is self-signed, so Android will warn about installing an app from outside the Play Store.

## Features

- Full-screen share sheet with a preview card, direct one-tap collection saving, and support for links, text, and one or many images
- Content fetching for Instagram, TikTok, YouTube, and web pages
- Gemini-powered analysis with configurable model, fallback model, multiple API keys with rotation, and prompt detail level
- Recipe extraction with full ingredients, step-by-step instructions, and unlocked per-serving nutrition on recipe entity pages, using captions, descriptions, comments, and website recipe data
- Official covers and metadata for anime/manga (AniList), films/series (TMDB), games (RAWG), and software/products
- Collections with pins, favourites, custom covers, and recent/favourite ordering
- Search, favourites, source filters with monochrome platform icons (Instagram, YouTube, TikTok, Web, Photos, Notes), type filters, sorting, and Grid 2 / Grid 3 / List layouts
- Save detail actions for reanalyze, favourite, copy title/link, tags, collections, and sharing
- Manual entity correction, duplicate merging, and external links on entity pages
- Custom type tags that are suggested to the AI for future analyses
- Archive and Trash with restore, permanent delete, bulk Delete all, and automatic cleanup
- Storage breakdown, unused-file cleanup, Wi-Fi-only video downloads, and auto-delete for old videos
- Notification controls, grouped analysis notifications, and failed-job retries
- Queue center for pending and failed background jobs
- Backup export/import as a zip, plus Albo export import
- Light, Dark, and OLED themes; accent presets or custom hex accent; adjustable font size

## Setup

API keys are entered in **Settings** inside the app:

- **Gemini API key** — required for AI analysis and software/product lookup. Extra keys can be added for quota rotation.
- **TMDB API key** — optional, for film and series metadata.
- **RAWG API key** — optional, for game metadata.
- AniList (anime/manga) works without a key.

Keys are encrypted with Android Keystore on the device and are never included in this repository. Saves, collections, images, videos, and settings stay on the device. The app has no analytics or telemetry; network requests are only made to fetch shared content, look up metadata, and analyze saves with your configured provider.

## Build from source

Requirements:

- Android Studio with Android SDK 37 (compileSdk 37, targetSdk 36)
- JDK 17

```bash
./gradlew assembleDebug
```

On Windows:

```powershell
.\gradlew.bat assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

To build a release APK locally:

```bash
./gradlew assembleRelease
```

The output is `app/build/outputs/apk/release/app-release.apk`.
