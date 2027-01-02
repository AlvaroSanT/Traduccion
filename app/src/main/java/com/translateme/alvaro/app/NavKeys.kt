package com.translateme.alvaro.app

import androidx.navigation3.runtime.NavKey
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.ui.navigation.TopLevelKey
import kotlinx.serialization.Serializable

@Serializable
data object LoginKey : NavKey

@Serializable
data object PreparingAccountKey : NavKey

@Serializable
data class LanguagePickerKey(
    val isFirstTime: Boolean,
) : NavKey

/** Sin [wordId] es una palabra nueva. */
@Serializable
data class WordFormKey(
    val wordId: String? = null,
) : NavKey

/** La partida y su resumen. */
@Serializable
data class GameKey(
    val mode: GameMode,
) : NavKey

@Serializable
data object SettingsKey : NavKey

@Serializable
data object LicensesKey : NavKey

/** El formulario es un panel o un sheet sobre Vocabulario, así que no oculta la navegación. */
val NavKey.showsMainNavigation: Boolean
    get() = this is TopLevelKey || this is WordFormKey
