package com.translateme.alvaro.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.navigation.HomeKey
import com.translateme.alvaro.ui.navigation.PracticeKey
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.navigation.TopLevelKey
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.navigation.topLevelKeys
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.NavigationLabelAutoSize

/** Raíz de la app: calcula [AppLayout] y pone la barra inferior o el rail. */
@Composable
fun AppScaffold(
    selected: TopLevelKey,
    isNavigationVisible: Boolean,
    onSelect: (TopLevelKey) -> Unit,
    content: @Composable () -> Unit,
) {
    val layout = appLayoutOf(currentWindowAdaptiveInfoV2().windowSizeClass)
    CompositionLocalProvider(LocalAppLayout provides layout) {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                topLevelKeys.forEach { destination ->
                    val isSelected = destination == selected
                    item(
                        selected = isSelected,
                        onClick = { onSelect(destination) },
                        icon = { Icon(painterResource(destination.iconRes(isSelected)), contentDescription = null) },
                        label = { NavigationLabel(destination) },
                    )
                }
            },
            // Por defecto, Material pondría una barra inferior con poco alto (screens §2).
            layoutType =
                when {
                    !isNavigationVisible -> NavigationSuiteType.None
                    layout == AppLayout.COMPACT -> NavigationSuiteType.NavigationBar
                    else -> NavigationSuiteType.NavigationRail
                },
            navigationSuiteColors =
                NavigationSuiteDefaults.colors(
                    navigationBarContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    navigationRailContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            content = content,
        )
    }
}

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
private fun AppScaffoldPreview() =
    AppTheme {
        AppScaffold(selected = VocabularyKey, isNavigationVisible = true, onSelect = {}) {}
    }

@Preview(name = "Sin navegación")
@Composable
private fun AppScaffoldHiddenPreview() =
    AppTheme {
        AppScaffold(selected = ProfileKey, isNavigationVisible = false, onSelect = {}) {}
    }
