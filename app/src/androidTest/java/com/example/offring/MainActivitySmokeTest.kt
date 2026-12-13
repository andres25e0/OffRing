package com.example.offring

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Arranque real de MainActivity con el contenedor de producción (DataStore, Room y RoleManager
 * reales, sin dobles). Comprueba que la primera pantalla aparece, que sobrevive a la recreación
 * de la actividad y que nunca muestra «Protección activa» sin rol verificado.
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun visible(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun firstScreenIsShown(): Boolean {
        val activity = compose.activity
        return visible(activity.getString(R.string.welcome_title)) || visible(activity.getString(R.string.nav_home))
    }

    @Test
    fun launchesAndSurvivesRecreation() {
        compose.waitUntil(10_000) { firstScreenIsShown() }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { firstScreenIsShown() }
    }

    @Test
    fun neverClaimsActiveProtectionWithoutTheRole() {
        compose.waitUntil(10_000) { firstScreenIsShown() }
        val roleHeld = compose.activity.getSystemService(android.app.role.RoleManager::class.java)
            .isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
        if (!roleHeld) assertTrue(!visible(compose.activity.getString(R.string.state_active)))
    }
}
