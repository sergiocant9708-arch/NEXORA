# NEXORA

**Advanced interactive live wallpaper engine for Android.**

NEXORA is an Android live-wallpaper project targeting a modular, battery-aware runtime for video, web scenes, shaders, interactive 2D/3D content and user-authored packages.

## Technology
- Kotlin and Android Studio
- Android `WallpaperService`
- Modular Gradle project: `:app` + `:core`
- libGDX for reusable scene logic and suitable 2D/3D workloads
- Native Android OpenGL ES rendering for the wallpaper surface
- Planned: Media3 video playback and isolated WebView/WebGL scenes

## Current implementation status
- Android application and live-wallpaper service scaffold.
- Dedicated EGL14/OpenGL ES 2.0 render thread.
- Diagnostic animated shader scene (a pulsing-color triangle).
- Visibility-aware frame pacing and surface lifecycle handling.
- EGL/OpenGL initialization checks and deterministic resource cleanup.

**This is an early engineering milestone, not a feature-complete wallpaper engine.** Video, GIF, HTML5/WebGL imports, a scene editor, touch-driven scene graph, persistent library and full 2D/3D asset pipeline are not implemented yet. Physical-device validation is still required.

## Repository structure
- `app/` — Android application, renderer and wallpaper integration
- `core/` — shared engine configuration and platform-independent logic
- `docs/ARCHITECTURE.md` — architecture and engineering rules
- `docs/ROADMAP.md` — staged development plan
- `docs/RENDER_ENGINE_0.2.0.md` — current renderer design and known limitations

## Build
Use Android Studio with JDK 17 and Android SDK 36. CI currently builds the debug variant with Gradle 8.13:
```bash
gradle --no-daemon test :app:lintDebug :app:assembleDebug
```

The repository's Gradle wrapper is not yet committed; generate it with a compatible Gradle 8.13 installation before using `./gradlew`.

## Quality status
A successful CI build proves compilation and packaging only. It does not prove correct rendering on every GPU/device. Before a public release, run physical-device tests for wallpaper selection, visibility transitions, rotation/configuration changes, surface recreation, process death, battery use and teardown.

See [Architecture](docs/ARCHITECTURE.md) and [Roadmap](docs/ROADMAP.md).

## License
Apache License 2.0. See [LICENSE](LICENSE).
