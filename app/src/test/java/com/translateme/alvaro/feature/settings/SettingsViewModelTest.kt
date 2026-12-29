package com.translateme.alvaro.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsViewModelTest {
    private val state = SettingsViewModel(AppVersion(name = "0.1.0", code = 7)).uiState.value

    @Test
    fun `muestra la version de la app`() {
        assertEquals("0.1.0", state.versionName)
        assertEquals(7L, state.versionCode)
    }

    @Test
    fun `hasta que haya sesion no es de invitado`() = assertFalse(state.isGuest)
}
