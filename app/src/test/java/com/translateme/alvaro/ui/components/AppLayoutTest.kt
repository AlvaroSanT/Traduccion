package com.translateme.alvaro.ui.components

import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
import org.junit.Assert.assertEquals
import org.junit.Test

/** Los límites de screens §2. */
class AppLayoutTest {
    @Test
    fun `con menos de 600 dp de ancho es COMPACT aunque haya poco alto`() {
        assertEquals(AppLayout.COMPACT, layoutOf(599, 900))
        assertEquals(AppLayout.COMPACT, layoutOf(599, 300))
    }

    @Test
    fun `desde 600 dp de ancho y con menos de 480 de alto es SHORT`() {
        assertEquals(AppLayout.SHORT, layoutOf(600, 479))
        assertEquals(AppLayout.SHORT, layoutOf(1000, 479))
    }

    @Test
    fun `de 600 a 839 dp de ancho y desde 480 de alto es MEDIUM`() {
        assertEquals(AppLayout.MEDIUM, layoutOf(600, 480))
        assertEquals(AppLayout.MEDIUM, layoutOf(839, 1200))
    }

    @Test
    fun `desde 840 dp de ancho y 480 de alto es EXPANDED`() {
        assertEquals(AppLayout.EXPANDED, layoutOf(840, 480))
        assertEquals(AppLayout.EXPANDED, layoutOf(1700, 1000))
    }

    private fun layoutOf(
        widthDp: Int,
        heightDp: Int,
    ) = appLayoutOf(WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(widthDp.toFloat(), heightDp.toFloat()))
}
