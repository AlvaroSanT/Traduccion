package com.translateme.alvaro.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Los destinos principales. Cada uno tiene su propia pila. */
@Serializable
sealed interface TopLevelKey : NavKey

@Serializable
data object HomeKey : TopLevelKey

@Serializable
data object VocabularyKey : TopLevelKey

@Serializable
data object PracticeKey : TopLevelKey

@Serializable
data object ProfileKey : TopLevelKey

/** En el orden en que se ven. */
val topLevelKeys: List<TopLevelKey> = listOf(HomeKey, VocabularyKey, PracticeKey, ProfileKey)
