package com.example.offring.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.offring.domain.Appearance
import com.example.offring.domain.FilterSettings
import com.example.offring.domain.PauseRules
import com.example.offring.domain.RoleStatus
import com.example.offring.ui.screens.HomeActions
import com.example.offring.ui.screens.HomeScreen
import com.example.offring.ui.screens.PauseScreen
import com.example.offring.ui.theme.OffRingTheme

/*
 * Vistas previas de Android Studio. Solo existen en la variante debug, usan datos de ejemplo y
 * NO son capturas de la app: las capturas reales están en docs/capturas.
 */

private const val PREVIEW_NOW = 1_797_098_400_000L // 12 dic 2026, 10:00 hora del centro de México

private val noActions = HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})

private fun previewState(settings: FilterSettings, role: RoleStatus = RoleStatus.HELD) =
    UiState(settings = settings, role = role, nowMillis = PREVIEW_NOW, history = HistoryUi.Loaded(emptyList()))

@Composable
private fun PreviewFrame(appearance: Appearance, content: @Composable () -> Unit) {
    OffRingTheme(appearance) {
        Box(Modifier.background(com.example.offring.ui.theme.OffRingTheme.colors.background)) { content() }
    }
}

@Preview(name = "Vista previa · Inicio activo · claro", widthDp = 360, heightDp = 720)
@Composable
private fun HomeActiveLight() = PreviewFrame(Appearance.LIGHT) {
    HomeScreen(previewState(FilterSettings(welcomed = true, confirmed = true, enabled = true)), noActions)
}

@Preview(name = "Vista previa · Inicio activo · oscuro", widthDp = 360, heightDp = 720, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeActiveDark() = PreviewFrame(Appearance.DARK) {
    HomeScreen(previewState(FilterSettings(welcomed = true, confirmed = true, enabled = true)), noActions)
}

@Preview(name = "Vista previa · En pausa · claro", widthDp = 360, heightDp = 720)
@Composable
private fun HomePausedLight() = PreviewFrame(Appearance.LIGHT) {
    val settings = FilterSettings(welcomed = true, confirmed = true, enabled = true, pauseUntilMillis = PauseRules.pauseEnd(PREVIEW_NOW, 30))
    HomeScreen(previewState(settings), noActions)
}

@Preview(name = "Vista previa · Falta autorización · oscuro", widthDp = 360, heightDp = 720, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeUnauthorizedDark() = PreviewFrame(Appearance.DARK) {
    HomeScreen(previewState(FilterSettings(welcomed = true, confirmed = true, enabled = true), RoleStatus.NOT_HELD), noActions)
}

@Preview(name = "Vista previa · Pausa · 320 dp y fuente 200 %", widthDp = 320, heightDp = 720, fontScale = 2f)
@Composable
private fun PauseLargeFont() = PreviewFrame(Appearance.LIGHT) {
    PauseScreen(previewState(FilterSettings(welcomed = true, confirmed = true, enabled = true)), onBack = {}, onConfirm = {})
}
