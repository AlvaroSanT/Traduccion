package com.translateme.alvaro.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private const val LIST_WEIGHT = 0.4f

/**
 * En `EXPANDED`, la lista y su detalle juntos. Las entradas se marcan con [list] y [detail].
 *
 * Con [isListEmpty] y sin detalle, la lista ocupa toda la ventana.
 */
class TwoPaneSceneStrategy<T : Any>(
    private val layout: AppLayout,
    private val isListEmpty: () -> Boolean = { false },
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        if (layout != AppLayout.EXPANDED) return null
        val detail = entries.last().takeIf { DetailKey in it.metadata }
        val list = if (detail == null) entries.last() else entries.getOrNull(entries.lastIndex - 1)
        if (list == null || ListKey !in list.metadata) return null
        return TwoPaneScene(list, detail, entries.dropLast(1), isListEmpty)
    }

    companion object {
        private object ListKey : NavMetadataKey<Unit>

        private object DetailKey : NavMetadataKey<Unit>

        fun list(): Map<String, Any> = metadata { put(ListKey, Unit) }

        fun detail(): Map<String, Any> = metadata { put(DetailKey, Unit) }
    }
}

private class TwoPaneScene<T : Any>(
    private val list: NavEntry<T>,
    private val detail: NavEntry<T>?,
    override val previousEntries: List<NavEntry<T>>,
    private val isListEmpty: () -> Boolean,
) : Scene<T> {
    /** La de la lista: al cambiar de palabra solo cambia el detalle. */
    override val key: Any = list.contentKey

    override val entries: List<NavEntry<T>> = listOfNotNull(list, detail)

    override val content: @Composable () -> Unit = {
        val hasDetailPane = detail != null || !isListEmpty()
        Row(Modifier.fillMaxSize()) {
            // Los márgenes de la ventana del lado donde se tocan los paneles no son suyos.
            val innerInsets = if (hasDetailPane) sideInsets(WindowInsetsSides.End) else WindowInsets()
            Pane(Modifier.weight(LIST_WEIGHT).consumeWindowInsets(innerInsets)) { list.Content() }
            if (hasDetailPane) {
                Pane(Modifier.weight(1 - LIST_WEIGHT).consumeWindowInsets(sideInsets(WindowInsetsSides.Start))) {
                    DetailPane { if (detail == null) EmptyDetail() else detail.Content() }
                }
            }
        }
    }

    override fun equals(other: Any?): Boolean =
        other is TwoPaneScene<*> && entries == other.entries && previousEntries == other.previousEntries

    override fun hashCode(): Int = 31 * entries.hashCode() + previousEntries.hashCode()
}

@Composable
private fun sideInsets(side: WindowInsetsSides) = WindowInsets.safeDrawing.only(side)

/** TalkBack lee un panel entero antes de pasar al otro. */
@Composable
private fun Pane(
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Box(modifier.fillMaxHeight().semantics { isTraversalGroup = true }) { content() }

/** Queda dentro de los márgenes de la ventana, así que el contenido ya no los deja. */
@Composable
private fun DetailPane(content: @Composable () -> Unit) =
    Surface(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(LocalAppSpacing.current.l),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) { content() }

@Composable
private fun EmptyDetail() =
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.detail_empty),
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(LocalAppSpacing.current.l),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
