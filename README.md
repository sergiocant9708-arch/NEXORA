# NEXORA

**Advanced interactive live wallpaper engine for Android.**

NEXORA aims to bring desktop-class creative freedom to Android live wallpapers: video, interactive scenes, shaders, web-based experiences and 2D/3D content through a modular, battery-aware engine.

## Technology
- Kotlin and Android Studio
- Android `WallpaperService`
- Modular Gradle project: `:app` + `:core`
- libGDX for reusable scene logic and suitable 2D/3D workloads
- Native Android rendering and Media3/WebView integrations as dedicated milestones

## Repository structure
- `app/` — Android application and wallpaper integration
- `core/` — shared engine configuration and platform-independent logic
- `docs/ARCHITECTURE.md` — architecture and engineering rules
- `docs/ROADMAP.md` — staged development plan

## Current status
Foundation **0.1.0**. The Android app and wallpaper service entry point are scaffolded; the actual renderer, media pipeline and editor are planned milestones, not yet implemented.

## Build
Open the repository in a recent Android Studio version, allow Gradle sync, and generate the Gradle wrapper if needed:
```bash
gradle wrapper
./gradlew :app:assembleDebug
```

See [Architecture](docs/ARCHITECTURE.md) and [Roadmap](docs/ROADMAP.md).

## License
Apache License 2.0. See [LICENSE](LICENSE).
