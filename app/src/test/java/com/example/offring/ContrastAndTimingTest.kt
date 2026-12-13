package com.example.offring

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.offring.domain.CallAction
import com.example.offring.domain.CallDecisionEngine
import com.example.offring.domain.CallDirection
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.IncomingCall
import com.example.offring.domain.Presentation
import com.example.offring.fakes.FakeClock
import com.example.offring.ui.theme.DarkPalette
import com.example.offring.ui.theme.LightPalette
import com.example.offring.ui.theme.OffRingColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RV-03 y RV-07: 4.5:1 para texto y 3:1 para iconos, en claro y oscuro. */
class ContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return (maxOf(la, lb) / minOf(la, lb)).toDouble()
    }

    private fun check(palette: OffRingColors) {
        val name = if (palette.isDark) "oscuro" else "claro"
        val text = listOf(
            "texto/fondo" to (palette.textPrimary to palette.background),
            "texto/tarjeta" to (palette.textPrimary to palette.card),
            "secundario/fondo" to (palette.textSecondary to palette.background),
            "secundario/tarjeta" to (palette.textSecondary to palette.card),
            "acción/fondo" to (palette.action to palette.background),
            "acción/tarjeta" to (palette.action to palette.card),
            "acción/selección" to (palette.action to palette.selection),
            "texto sobre acción" to (palette.onAction to palette.action),
            "texto/selección" to (palette.textPrimary to palette.selection),
            "pausa/fondo" to (palette.pause to palette.background),
            "pausa/tarjeta" to (palette.pause to palette.card),
            "error/fondo" to (palette.error to palette.background),
            "error/tarjeta" to (palette.error to palette.card),
        )
        text.forEach { (label, pair) ->
            val value = ratio(pair.first, pair.second)
            assertTrue("$name $label = $value", value >= 4.5)
        }
        val icons = listOf(
            "escudo" to (palette.action to palette.selection),
            "pausa" to (palette.pause to palette.pauseContainer),
            "alerta" to (palette.error to palette.errorContainer),
            "apagado" to (palette.textSecondary to palette.neutralContainer),
        )
        icons.forEach { (label, pair) ->
            val value = ratio(pair.first, pair.second)
            assertTrue("$name icono $label = $value", value >= 3.0)
        }
    }

    @Test
    fun lightPaletteMeetsContrast() = check(LightPalette)

    @Test
    fun darkPaletteMeetsContrast() = check(DarkPalette)

    @Test
    fun paletteUsesTheSpecifiedValues() {
        assertEquals(Color(0xFFF5F8FA), LightPalette.background)
        assertEquals(Color(0xFF101B24), DarkPalette.background)
        assertEquals(Color(0xFF006E68), LightPalette.action)
        assertEquals(Color(0xFF71E4CF), DarkPalette.action)
        assertEquals(Color(0xFF784500), LightPalette.pause)
        assertEquals(Color(0xFFFFD48B), DarkPalette.pause)
        assertEquals(Color(0xFFA62F32), LightPalette.error)
        assertEquals(Color(0xFFFFB4AB), DarkPalette.error)
    }
}

/**
 * Solo el motor (sin Telecom, sin disco): 100 decisiones con reloj monotónico. No sustituye la
 * medición en un teléfono; se informa por separado en docs/PRUEBAS.md.
 */
class EngineTimingTest {
    @Test
    fun hundredEngineDecisionsStayFarBelowOneSecond() {
        val engine = CallDecisionEngine(FakeClock())
        val settings = FilterSettings(welcomed = true, confirmed = true, enabled = true)
        val samples = (0 until 100).map { index ->
            val call = IncomingCall(CallDirection.INCOMING, "tel", "+5255123456" + (10 + index % 90), Presentation.ALLOWED)
            val start = System.nanoTime()
            val decision = engine.decide(call, settings)
            val elapsed = System.nanoTime() - start
            assertEquals(CallAction.REJECT, decision.action)
            elapsed
        }.sorted()
        val p95 = samples[94]
        val max = samples.last()
        println("MOTOR_100 p50_us=${samples[49] / 1000} p95_us=${p95 / 1000} max_us=${max / 1000} dentro_1s=${samples.count { it <= 1_000_000_000L }}")
        assertTrue(samples.count { it <= 1_000_000_000L } >= 95)
    }
}
