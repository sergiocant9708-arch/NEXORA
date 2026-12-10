# NEXORA — Development roadmap

## Foundation 0.1.0
- [x] Establish Android application and shared core modules.
- [x] Register the Android live-wallpaper service entry point.
- [x] Document module boundaries and rendering strategy.
- [ ] Generate and commit the Gradle wrapper.
- [x] Build the Android debug variant in GitHub Actions.

## Milestone 0.2 — Initial wallpaper renderer
- [x] Implement dedicated EGL/OpenGL ES rendering thread.
- [x] Handle visibility, surface-size changes and teardown.
- [x] Add a diagnostic animated shader scene.
- [x] Add EGL/GL failure checks and cleanup paths.
- [x] Add unit tests for engine configuration validation and run Android Lint in CI.
- [ ] Add automated renderer lifecycle tests and physical-device verification.
- [ ] Add seamless EGL context-loss recovery and rendering telemetry.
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
