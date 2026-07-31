package com.example.footworkai.feature.splitstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionCueConfigTest {
    @Test
    fun defaultsAreSafeForVisibleFullScreenCue() {
        val config = ReactionCueConfig()
        assertTrue(config.minimumRandomDelayMs >= 0)
        assertTrue(config.maximumRandomDelayMs > config.minimumRandomDelayMs)
        assertTrue(config.noReactionTimeoutMs > 0)
        assertTrue(config.waitingOverlayAlpha in 0f..1f)
        assertTrue(config.cueOverlayAlpha in 0f..1f)
        assertTrue(config.soundEnabled && !config.vibrationEnabled)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidDelayRange() {
        ReactionCueConfig(minimumRandomDelayMs = 2_000L, maximumRandomDelayMs = 2_000L)
    }

    @Test
    fun mapsSplitPhasesToOneVisualCueSystem() {
        assertEquals(SplitVisualCueState.WAITING_RED, SplitStepState(phase = SplitStepPhase.ARMED).visualCueState())
        assertEquals(SplitVisualCueState.CUE_GREEN, SplitStepState(phase = SplitStepPhase.CUE_GIVEN).visualCueState())
        assertEquals(SplitVisualCueState.MOVEMENT_DETECTED, SplitStepState(phase = SplitStepPhase.SPLIT_INITIATION).visualCueState())
        assertEquals(SplitVisualCueState.INVALID, SplitStepState(phase = SplitStepPhase.INVALID).visualCueState())
        assertEquals(SplitVisualCueState.PREPARING, SplitStepState().visualCueState())
    }
}
