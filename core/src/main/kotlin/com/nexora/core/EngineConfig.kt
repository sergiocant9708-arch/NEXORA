package com.nexora.core

/** Platform-independent performance and lifecycle policy for NEXORA renderers. */
data class EngineConfig(
    val targetFramesPerSecond: Int = 30,
    val renderScale: Float = 1.0f,
    val pauseWhenNotVisible: Boolean = true,
    val releaseGraphicsWhenSurfaceDestroyed: Boolean = true,
    val enableTouchInteraction: Boolean = true,
    val lowPowerFramesPerSecond: Int = 15
) {
    init {
        require(targetFramesPerSecond in 1..120) { "targetFramesPerSecond must be between 1 and 120" }
        require(lowPowerFramesPerSecond in 1..targetFramesPerSecond) {
            "lowPowerFramesPerSecond must be between 1 and targetFramesPerSecond"
        }
        require(renderScale in 0.25f..1.0f) { "renderScale must be between 0.25 and 1.0" }
    }
}