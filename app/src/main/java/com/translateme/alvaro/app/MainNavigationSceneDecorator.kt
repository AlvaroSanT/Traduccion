package com.translateme.alvaro.app

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneDecoratorStrategy
import androidx.navigation3.scene.SceneDecoratorStrategyScope
import com.translateme.alvaro.ui.components.MainNavigationArea

/**
 * Las escenas marcadas con [mainNavigation] dejan el hueco de la navegación; las demás la tapan. El hueco es de cada
 * escena para que no cambie durante la transición a otra.
 */
class MainNavigationSceneDecorator<T : Any> : SceneDecoratorStrategy<T> {
    override fun SceneDecoratorStrategyScope<T>.decorateScene(scene: Scene<T>): Scene<T> =
        if (MainNavigationKey in scene.entries.last().metadata) MainNavigationScene(scene) else scene

    companion object {
        private object MainNavigationKey : NavMetadataKey<Unit>

        fun mainNavigation(): Map<String, Any> = metadata { put(MainNavigationKey, Unit) }
    }
}

private class MainNavigationScene<T : Any>(
    private val scene: Scene<T>,
) : Scene<T> by scene {
    /** Con la clase: `NavDisplay` distingue así los dos paneles de uno solo. */
    override val key: Any = scene::class to scene.key

    override val content: @Composable () -> Unit = { MainNavigationArea { scene.content() } }

    override fun equals(other: Any?): Boolean = other is MainNavigationScene<*> && scene == other.scene

    override fun hashCode(): Int = scene.hashCode()
}
