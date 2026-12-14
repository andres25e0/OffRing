package com.example.offring

import com.example.offring.domain.RepostGuard
import com.example.offring.domain.SettingsMutations
import com.example.offring.domain.FilterSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-45: aviso fijo. */
class NoticePolicyTest {
    @Test
    fun repostsAreLimitedPerWindowToAvoidLoops() {
        val guard = RepostGuard(limit = 3, windowMillis = 1_000)
        assertTrue(guard.allow(0))
        assertTrue(guard.allow(10))
        assertTrue(guard.allow(20))
        assertFalse("Un sistema que lo retira sin parar no provoca un ciclo", guard.allow(30))
        assertTrue("Pasada la ventana vuelve a publicarse", guard.allow(1_000))
    }

    @Test
    fun onlyTheSettingTurnsTheNoticeOff() {
        val on = SettingsMutations.notices(FilterSettings(), true)
        assertTrue(on.noticesEnabled)
        assertFalse(SettingsMutations.notices(on, false).noticesEnabled)
    }
}
