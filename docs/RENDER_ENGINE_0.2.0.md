# NEXORA Render Engine 0.2.0 — hardening update

## Runtime architecture
- WallpaperService.Engine owns Android surface and visibility events.
- NexoraGlRenderer owns EGL14 and OpenGL ES 2.0 on one dedicated thread.
- EGL/GLES calls and GL resource destruction are confined to that worker thread.
- The service stops and joins the renderer before returning from surface destruction.
- The renderer caches surface dimensions supplied by lifecycle callbacks; it does not query EGL dimensions every frame.
- Frame pacing uses a monotonic clock and the shared EngineConfig target (30 FPS by default).
- Rendering sleeps while the wallpaper is invisible and responds to visibility/stop interrupts.
- EGL initialization, config selection, context creation, window surface creation, shader compilation and program linking are checked.
- Shader compilation/link failures include driver logs; partially created shader resources are cleaned up.
- Swap failures stop the worker with a logged diagnostic rather than silently spinning.
- EGL surface, context, display and thread-local EGL state are released in a finally block.

## First rendering milestone
A diagnostic scene clears the surface and draws a shader-driven triangle with an animated color pulse. This exercises context creation, shader compile/link, draw submission and buffer presentation. It is not the final scene graph.

## Known limitations (not claims of completion)
- Context loss terminates the current renderer. While the wallpaper remains visible, the service schedules up to three bounded restart attempts with backoff. If all attempts fail, it waits for the next visibility or surface lifecycle event; seamless in-thread EGL recovery is not implemented.
- The editor, video/GIF playback, HTML5/WebGL pipeline, touch-driven scene graph, 2D/3D asset pipeline and persistent user settings are not implemented.
- Device-specific GPU behavior and thermal/battery performance still require physical-device testing.
