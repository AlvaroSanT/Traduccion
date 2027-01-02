package com.translateme.alvaro.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.navigation.HomeKey
import com.translateme.alvaro.ui.navigation.PracticeKey
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.navigation.TopLevelKey
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.navigation.topLevelKeys
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.NavigationLabelAutoSize

/** El hueco que deja Material entre los destinos del rail. */
private val RailItemSpacing = 4.dp

/** Lo que [AppScaffold] y [MainNavigationArea] se cuentan. */
@Stable
private class MainNavigationState {
    /** El de la última vez que se ha visto. */
    var size by mutableStateOf(IntSize.Zero)

    /** Cuántas [MainNavigationArea] hay en pantalla, también las que se están yendo. */
    var areas by mutableIntStateOf(0)
}

private val LocalMainNavigation = staticCompositionLocalOf<MainNavigationState> { error("Falta AppScaffold") }

/**
 * Raíz de la app: calcula [AppLayout] y pone la barra inferior o el rail.
 *
 * [content] ocupa toda la ventana, por encima de la navegación: las pantallas que la enseñan van dentro de
 * [MainNavigationArea]. Sin [isNavigationVisible], se queda debajo hasta que se va la última, y no se puede usar.
 */
@Composable
fun AppScaffold(
    selected: TopLevelKey,
    isNavigationVisible: Boolean,
    onSelect: (TopLevelKey) -> Unit,
    content: @Composable () -> Unit,
) {
    val layout = appLayoutOf(currentWindowAdaptiveInfoV2().windowSizeClass)
    val state = remember { MainNavigationState() }
    val select: (TopLevelKey) -> Unit = { if (isNavigationVisible) onSelect(it) }
    CompositionLocalProvider(LocalAppLayout provides layout, LocalMainNavigation provides state) {
        Surface {
            Layout(
                contents =
                    listOf(
                        { if (isNavigationVisible || state.areas > 0) MainNavigation(layout, selected, select) },
                        content,
                    ),
            ) { (navigationMeasurables, contentMeasurables), constraints ->
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val navigation = navigationMeasurables.map { it.measure(loose) }
                // Se mide antes que el contenido, que así ya conoce su hueco en el mismo fotograma.
                navigation.firstOrNull()?.let { state.size = IntSize(it.width, it.height) }
                val screens = contentMeasurables.map { it.measure(constraints) }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    navigation.forEach { it.placeRelative(0, constraints.maxHeight - it.height) }
                    screens.forEach { it.placeRelative(0, 0) }
                }
            }
        }
    }
}

/** Una pantalla con la navegación principal a la vista: le deja su hueco y la mantiene mientras la pantalla no se va. */
@Composable
fun MainNavigationArea(content: @Composable () -> Unit) {
    val state = LocalMainNavigation.current
    val isBar = LocalAppLayout.current == AppLayout.COMPACT
    DisposableEffect(state) {
        state.areas++
        onDispose { state.areas-- }
    }
    val gap =
        Modifier.layout { measurable, constraints ->
            val width = if (isBar) 0 else state.size.width
            val height = if (isBar) state.size.height else 0
            val placeable = measurable.measure(constraints.offset(-width, -height))
            layout(placeable.width + width, placeable.height + height) { placeable.placeRelative(width, 0) }
        }
    Box(gap.consumeWindowInsets(navigationInsets(state, isBar)), propagateMinConstraints = true) { content() }
}

/** Por defecto, Material pondría una barra inferior con poco alto (screens §2). */
@Composable
private fun MainNavigation(
    layout: AppLayout,
    selected: TopLevelKey,
    onSelect: (TopLevelKey) -> Unit,
) = if (layout == AppLayout.COMPACT) {
    AppNavigationBar(selected, onSelect)
} else {
    AppNavigationRail(selected, onSelect, railArrangement(layout))
}

@Composable
private fun AppNavigationBar(
    selected: TopLevelKey,
    onSelect: (TopLevelKey) -> Unit,
) = NavigationSuite(
    layoutType = NavigationSuiteType.NavigationBar,
    colors = NavigationSuiteDefaults.colors(navigationBarContainerColor = MaterialTheme.colorScheme.surfaceContainer),
) {
    topLevelKeys.forEach { destination ->
        item(
            selected = destination == selected,
            onClick = { onSelect(destination) },
            icon = { NavigationIcon(destination, destination == selected) },
            label = { NavigationLabel(destination) },
        )
    }
}

@Composable
private fun AppNavigationRail(
    selected: TopLevelKey,
    onSelect: (TopLevelKey) -> Unit,
    arrangement: Arrangement.Vertical,
) = NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.fillMaxHeight(), arrangement, Alignment.CenterHorizontally) {
        topLevelKeys.forEach { destination ->
            NavigationRailItem(
                selected = destination == selected,
                onClick = { onSelect(destination) },
                icon = { NavigationIcon(destination, destination == selected) },
                label = { NavigationLabel(destination) },
            )
        }
    }
}

/** En horizontal, los destinos ocupan todo el alto. En una tablet en vertical quedarían muy separados: van juntos, en el centro. */
private fun railArrangement(layout: AppLayout): Arrangement.Vertical =
    if (layout == AppLayout.MEDIUM) Arrangement.spacedBy(RailItemSpacing, Alignment.CenterVertically) else Arrangement.SpaceEvenly

/**
 * Los que ya ocupa la navegación: el contenido no los vuelve a dejar. Con la barra son todo su alto, y no solo el del
 * sistema, porque el teclado también la tapa.
 */
@Composable
private fun navigationInsets(
    state: MainNavigationState,
    isBar: Boolean,
): WindowInsets =
    if (isBar) {
        remember(state) { BarInsets(state) }
    } else {
        NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start)
    }

private class BarInsets(
    private val state: MainNavigationState,
) : WindowInsets {
    override fun getLeft(
        density: Density,
        layoutDirection: LayoutDirection,
    ) = 0

    override fun getTop(density: Density) = 0

    override fun getRight(
        density: Density,
        layoutDirection: LayoutDirection,
    ) = 0

    override fun getBottom(density: Density) = state.size.height
}

@Composable
private fun NavigationIcon(
    destination: TopLevelKey,
    isSelected: Boolean,
) = Icon(painterResource(destination.iconRes(isSelected)), contentDescription = null)

/** Una línea que encoge si no cabe: con la fuente al 200 %, "Vocabulario" es más ancho que su hueco. */
@Composable
private fun NavigationLabel(destination: TopLevelKey) =
    Text(
        text = stringResource(destination.labelRes),
        style = MaterialTheme.typography.labelSmall,
        autoSize = NavigationLabelAutoSize,
        maxLines = 1,
    )

@get:StringRes
val TopLevelKey.labelRes: Int
    get() =
        when (this) {
            HomeKey -> R.string.destination_home
            VocabularyKey -> R.string.destination_vocabulary
            PracticeKey -> R.string.destination_practice
            ProfileKey -> R.string.destination_profile
        }

@DrawableRes
private fun TopLevelKey.iconRes(isSelected: Boolean): Int =
    when (this) {
        HomeKey -> if (isSelected) R.drawable.ic_home_filled else R.drawable.ic_home
        VocabularyKey -> if (isSelected) R.drawable.ic_menu_book_filled else R.drawable.ic_menu_book
        PracticeKey -> if (isSelected) R.drawable.ic_sports_esports_filled else R.drawable.ic_sports_esports
        ProfileKey -> if (isSelected) R.drawable.ic_person_filled else R.drawable.ic_person
    }

@ScreenPreviews
@Composable
private fun AppScaffoldScreenPreview() =
    AppTheme {
        AppScaffold(selected = VocabularyKey, isNavigationVisible = true, onSelect = {}) {}
    }

@ComponentPreviews
@Composable
private fun AppScaffoldHiddenPreview() =
    AppTheme {
        AppScaffold(selected = ProfileKey, isNavigationVisible = false, onSelect = {}) {}
    }
