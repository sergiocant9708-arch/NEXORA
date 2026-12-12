# NEXORA — Architecture

## Product direction
NEXORA is an Android live-wallpaper platform inspired by desktop wallpaper engines. The goal is a modular, battery-aware runtime for video, web scenes, shaders, interactive 2D/3D content and user-authored packages.

## Modules
- `:app`: Android application, user-facing entry point and Android `WallpaperService` integration.
- `:core`: platform-independent engine configuration and shared scene/domain logic. libGDX is available for reusable math, assets and suitable 2D/3D workloads.

## Boundaries
- Android lifecycle, permissions, storage pickers and wallpaper APIs belong in `:app`.
- Reusable scene models, asset metadata and rendering contracts belong in `:core`.
- Rendering pauses when the wallpaper is not visible and releases surfaces/resources deterministically.
- Asset imports validate file type, size and source before loading.
- Imported scripts run in a constrained runtime; they never receive unrestricted device or app access.

## Rendering strategy
1. Native Android/OpenGL ES for the wallpaper surface and low-overhead effects.
2. libGDX for portable scene logic and suitable 2D/3D workloads.
3. WebView/WebGL for explicitly imported web scenes, isolated from privileged app functionality.
4. Media3 for video playback.

Do not force every content type through one renderer. Select the backend by scene type and device capability.

## Quality gates
- No blocking I/O or expensive decoding on the main thread.
- Visibility-aware rendering and configurable frame pacing.
- Graceful fallback when a GPU feature or codec is unavailable.
- Memory budgets, texture limits and cleanup tests on lower-end devices.
- Build and test before merging into `main`.
