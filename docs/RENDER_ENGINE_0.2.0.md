# NEXORA Render Engine 0.2.0

## Runtime architecture
- WallpaperService.Engine owns Android surface and visibility events.
- NexoraGlRenderer owns EGL14 and OpenGL ES 2.0 on one dedicated thread.
- EGL/GLES calls are thread-confined.
- EGL display, context and window surface are released deterministically.
- Frame pacing uses a monotonic clock; current wallpaper adapter target is 30 FPS.
- Rendering sleeps while the wallpaper is invisible.
- The draw loop reuses its vertex buffer and avoids intentional per-frame object allocation.

## First rendering milestone
A diagnostic scene clears the surface and draws a shader-driven triangle with an animated color pulse. This exercises context creation, shader compile/link, draw submission and buffer presentation. It is not the final scene graph.

## Follow-up work
- Connect FPS to persisted EngineConfig and display refresh-rate policy.
- Cache surface dimensions from lifecycle events.
- Recover and recreate EGL after context loss.
- Add frame-time metrics, thermal/battery policy and a GPU resource registry.
- Add device tests for surface recreation, visibility and teardown.
- Keep OpenGL ES 2.0 as baseline and capability-gate future ES 3.x effects.