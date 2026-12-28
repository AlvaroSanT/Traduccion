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
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldLayout
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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

/** Raíz de la app: calcula [AppLayout] y pone la barra inferior o el rail. */
@Composable
fun AppScaffold(
    selected: TopLevelKey,
    isNavigationVisible: Boolean,
    onSelect: (TopLevelKey) -> Unit,
    content: @Composable () -> Unit,
) {
    val layout = appLayoutOf(currentWindowAdaptiveInfoV2().windowSizeClass)
    // Por defecto, Material pondría una barra inferior con poco alto (screens §2).
    val type =
        when {
            !isNavigationVisible -> NavigationSuiteType.None
            layout == AppLayout.COMPACT -> NavigationSuiteType.NavigationBar
            else -> NavigationSuiteType.NavigationRail
        }
    CompositionLocalProvider(LocalAppLayout provides layout) {
        Surface {
            // `NavigationSuiteScaffold` apila los destinos del rail arriba y no deja cambiarlo.
            NavigationSuiteScaffoldLayout(
                navigationSuite = {
                    if (type == NavigationSuiteType.NavigationRail) {
                        AppNavigationRail(selected, onSelect, railArrangement(layout))
                    } else {
                        AppNavigationBar(type, selected, onSelect)
                    }
                },
                layoutType = type,
            ) {
                Box(Modifier.consumeWindowInsets(navigationInsets(type))) { content() }
            }
        }
    }
}

/** Con [NavigationSuiteType.None] no pinta nada. */
@Composable
private fun AppNavigationBar(
    type: NavigationSuiteType,
    selected: TopLevelKey,
    onSelect: (TopLevelKey) -> Unit,
) = NavigationSuite(
    layoutType = type,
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

/** Los que ya ocupa la navegación: el contenido no los vuelve a dejar. */
@Composable
private fun navigationInsets(type: NavigationSuiteType): WindowInsets =
    when (type) {
        NavigationSuiteType.NavigationBar -> NavigationBarDefaults.windowInsets.only(WindowInsetsSides.Bottom)
        NavigationSuiteType.NavigationRail -> NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start)
        else -> WindowInsets()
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
