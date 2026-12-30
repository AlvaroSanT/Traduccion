package com.translateme.alvaro.app

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.translateme.alvaro.MainDispatcherRule
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ForegroundTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val app =
        object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
    private val events = mutableListOf<String>()

    @Test
    fun `se ejecuta solo en primer plano, y otra vez al volver`() {
        app.launchInForeground {
            events += "empieza"
            try {
                awaitCancellation()
            } finally {
                events += "termina"
            }
        }
        app.lifecycle.currentState = Lifecycle.State.CREATED
        assertEquals(emptyList<String>(), events)

        app.lifecycle.currentState = Lifecycle.State.RESUMED
        assertEquals(listOf("empieza"), events)

        app.lifecycle.currentState = Lifecycle.State.CREATED
        assertEquals(listOf("empieza", "termina"), events)

        app.lifecycle.currentState = Lifecycle.State.RESUMED
        assertEquals(listOf("empieza", "termina", "empieza"), events)
    }
}
