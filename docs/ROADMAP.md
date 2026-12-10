# NEXORA — Development roadmap

## Foundation 0.1.0
- [x] Establish Android application and shared core modules.
- [x] Register the Android live-wallpaper service entry point.
- [x] Document module boundaries and rendering strategy.
- [ ] Generate and commit the Gradle wrapper from Android Studio.
- [ ] Run the first Android build and resolve environment-specific issues.

## Milestone 0.2 — Wallpaper lifecycle
- [ ] Implement dedicated rendering thread/surface lifecycle.
- [ ] Handle visibility, surface changes, offsets and teardown.
- [ ] Add a static scene and a basic animated scene.
- [ ] Test home-screen and lock-screen behavior where supported.

## Milestone 0.3 — Media foundation
- [ ] Import local images, GIF and supported video formats.
- [ ] Build asset metadata, thumbnails and library persistence.
- [ ] Add playback controls and battery-aware frame pacing.

## Milestone 0.4 — Interactive scenes
- [ ] Touch input and configurable interaction zones.
- [ ] Sensor-driven effects with user-controlled permissions.
- [ ] Shader pipeline with device capability checks.

## Milestone 0.5 — Web and 3D
- [ ] Sandboxed HTML5/WebGL scene support.
- [ ] libGDX scene integration for suitable 2D/3D content.
- [ ] Scene package format and validation.

## Milestone 0.6 — Editor and release
- [ ] Visual editor and live preview.
- [ ] Export/import scene packages.
- [ ] Performance profiling, accessibility and compatibility matrix.
- [ ] Signed release APK/AAB and reproducible build documentation.
