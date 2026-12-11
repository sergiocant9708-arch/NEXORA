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

## Milestone 0.3 — Release and update foundation
- [x] Keep applicationId stable.
- [x] Configure release signing from external CI secrets.
- [ ] Configure the owner's permanent signing secrets and verify a signed install/update.
- [ ] Verify data migration across an in-place app update.

## Milestone 0.4 — Local image library
- [x] Import image documents through Android Storage Access Framework.
- [x] Persist read access to selected document URIs where the provider supports it.
- [x] Store image URI, display name and MIME type in a local catalog.
- [x] List imported images and remove entries from the catalog.
- [ ] Generate thumbnails and image dimensions.
- [ ] Connect selected library images to the live wallpaper renderer.
- [x] Add a dedicated animated-GIF import action and OpenGL frame playback.\n- [ ] Verify GIF looping, frame pacing and battery use on physical devices.

## Milestone 0.5 — Video and interactive scenes
- [x] Add looping video playback through Android MediaPlayer and OpenGL external textures (physical-device validation pending).
- [ ] Battery-aware playback and frame pacing.
- [ ] Touch input and configurable interaction zones.
- [ ] Sensor-driven effects with user-controlled permissions.
- [ ] Shader pipeline with device capability checks.

## Milestone 0.6 — Web, 3D and editor
- [ ] Sandboxed HTML5/WebGL scene support.
- [ ] libGDX scene integration for suitable 2D/3D content.
- [ ] Scene package format and validation.
- [ ] Visual editor and live preview.
- [ ] Export/import scene packages.
- [ ] Performance profiling, accessibility and compatibility matrix.
