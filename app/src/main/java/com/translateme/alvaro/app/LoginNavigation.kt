package com.translateme.alvaro.app

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.translateme.alvaro.feature.login.LoginRoute
import com.translateme.alvaro.ui.components.ProvideAppLayout

/** La pila sin sesión. Atrás sale de la app. */
@Composable
fun LoginNavigation(entryProvider: (NavKey) -> NavEntry<NavKey> = ::loginEntry) =
    ProvideAppLayout {
        NavDisplay(
            backStack = rememberNavBackStack(LoginKey),
            // Con su propio ViewModel, y no el de la Activity: al cerrar sesión, el login empieza de cero.
            entryDecorators =
                listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
            entryProvider = entryProvider,
        )
    }

private fun loginEntry(key: NavKey): NavEntry<NavKey> = NavEntry(key) { LoginRoute(hiltViewModel()) }
