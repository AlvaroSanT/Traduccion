package com.translateme.alvaro.app

import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import com.translateme.alvaro.ui.components.AppLayout

class TwoPaneSceneStrategy<T : Any>(
    private val layout: AppLayout,
    private val isListEmpty: () -> Boolean = { false },
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? = null

    companion object {
        private object ListKey : NavMetadataKey<Unit>

        private object DetailKey : NavMetadataKey<Unit>

        fun list(): Map<String, Any> = metadata { put(ListKey, Unit) }

        fun detail(): Map<String, Any> = metadata { put(DetailKey, Unit) }
    }
}
