package com.translateme.alvaro.app

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.translateme.alvaro.feature.language.LanguagePickerRoute
import com.translateme.alvaro.feature.language.LanguagePickerViewModel
import com.translateme.alvaro.feature.login.LoginRoute
import com.translateme.alvaro.feature.login.PreparingAccountRoute
import com.translateme.alvaro.ui.components.ProvideAppLayout

/** La pila sin sesión. */
@Composable
fun LoginNavigation(entryProvider: (NavKey) -> NavEntry<NavKey> = ::loginEntry) = SingleScreenNavigation(LoginKey, entryProvider)

/** La pila mientras se prepara una cuenta de Google. */
@Composable
fun PreparingAccountNavigation() = SingleScreenNavigation(PreparingAccountKey, ::preparingAccountEntry)

/** La pila con sesión y sin idioma activo. */
@Composable
fun FirstLanguageNavigation() = SingleScreenNavigation(LanguagePickerKey(isFirstTime = true), ::firstLanguageEntry)

/** Una pila que solo tiene [key]: atrás sale de la app. */
@Composable
private fun SingleScreenNavigation(
    key: NavKey,
    entryProvider: (NavKey) -> NavEntry<NavKey>,
) = ProvideAppLayout {
    NavDisplay(
        backStack = rememberNavBackStack(key),
        // Con su propio ViewModel, y no el de la Activity: la próxima vez, la pantalla empieza de cero.
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider = entryProvider,
    )
}

private fun loginEntry(key: NavKey): NavEntry<NavKey> = NavEntry(key) { LoginRoute(hiltViewModel()) }

private fun preparingAccountEntry(key: NavKey): NavEntry<NavKey> = NavEntry(key) { PreparingAccountRoute(hiltViewModel()) }

private fun firstLanguageEntry(key: NavKey): NavEntry<NavKey> =
    NavEntry(key) {
        // Sin navegar: al haber idioma activo, la raíz sustituye la pantalla.
        LanguagePickerRoute(hiltLanguagePickerViewModel(isFirstTime = true), onBackClick = {}, onFinished = {})
    }

@Composable
internal fun hiltLanguagePickerViewModel(isFirstTime: Boolean): LanguagePickerViewModel =
    hiltViewModel<LanguagePickerViewModel, LanguagePickerViewModel.Factory> { it.create(isFirstTime) }
