package com.translateme.alvaro.domain.language

import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Los idiomas de estudio. Todo se pide para un usuario: nunca devuelve los de otro. */
interface LanguageRepository {
    /** El código del idioma activo. `null` si no ha elegido ninguno o si su vocabulario aún no se ha descargado. */
    fun observeActiveLanguage(userId: String): Flow<String?>

    /** Los idiomas que ha elegido alguna vez, sin un orden concreto. */
    fun observeStudyLanguages(userId: String): Flow<List<StudyLanguage>>

    /** Pasa a ser el activo uno de sus idiomas, sin que cuente como que lo ha elegido ahora. */
    suspend fun setActiveLanguage(
        userId: String,
        languageCode: String,
    )

    /** Pasa a ser el activo. Si no era uno de sus idiomas de estudio, lo crea. */
    suspend fun selectLanguage(
        userId: String,
        languageCode: String,
        now: Instant,
    )
}
