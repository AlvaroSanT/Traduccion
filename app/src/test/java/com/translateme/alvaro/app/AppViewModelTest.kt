package com.translateme.alvaro.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppViewModelTest {
    @Test
    fun `arranca con sesion iniciada e idioma activo`() {
        assertEquals(AppUiState.Ready, AppViewModel().uiState.value)
    }
}
