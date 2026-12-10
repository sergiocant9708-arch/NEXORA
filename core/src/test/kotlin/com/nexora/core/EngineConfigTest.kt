package com.nexora.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EngineConfigTest {
    @Test
    fun defaultsAreValidAndStable() {
        val config = EngineConfig()
        assertEquals(30, config.targetFramesPerSecond)
        assertEquals(15, config.lowPowerFramesPerSecond)
        assertEquals(1.0f, config.renderScale)
        assertEquals(true, config.pauseWhenNotVisible)
        assertEquals(true, config.releaseGraphicsWhenSurfaceDestroyed)
    }

    @Test
    fun acceptsSupportedFrameRateBoundaries() {
        EngineConfig(targetFramesPerSecond = 1, lowPowerFramesPerSecond = 1)
        EngineConfig(targetFramesPerSecond = 120, lowPowerFramesPerSecond = 120)
    }

    @Test
    fun rejectsFrameRatesOutsideSupportedRange() {
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig(targetFramesPerSecond = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig(targetFramesPerSecond = 121)
        }
    }

    @Test
    fun rejectsLowPowerRateAboveTargetOrBelowOne() {
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig(targetFramesPerSecond = 30, lowPowerFramesPerSecond = 31)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig(lowPowerFramesPerSecond = 0)
        }
    }

    @Test
    fun rejectsRenderScaleOutsideSupportedRangeAndNan() {
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig(renderScale = 0.24f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig(renderScale = 1.01f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig(renderScale = Float.NaN)
        }
    }
}
