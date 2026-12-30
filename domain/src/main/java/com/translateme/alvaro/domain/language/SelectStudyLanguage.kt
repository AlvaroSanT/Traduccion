package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.Connectivity
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject

/** Lo que ocupa cada modelo de ML Kit, más o menos. */
private const val MODEL_MEGABYTES = 30

class SelectStudyLanguage
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val models: ModelRepository,
        private val connectivity: Connectivity,
        private val deviceLocale: DeviceLocale,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /**
         * Lo elige para el usuario de la sesión y pide los modelos que le falten. Lo borrado hasta entonces ya no se puede
         * deshacer. Si ya era el activo, no hace nada.
         */
        suspend operator fun invoke(languageCode: String): SelectLanguageResult =
            errorReporter.catchUnexpected(onUnexpected = { SelectLanguageResult.Unexpected }) {
                val session = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }
                if (languages.observeActiveLanguage(session.userId).first() == languageCode) {
                    SelectLanguageResult.Selected(downloadMegabytes = null)
                } else {
                    val now = clock.instant()
                    vocabulary.confirmDeletions(session.userId, now)
                    languages.selectLanguage(session.userId, languageCode, now)
                    SelectLanguageResult.Selected(downloadModels(languageCode))
                }
            }

        /** Si falla se informa, pero el idioma ya está elegido: se vuelve a pedir al abrir la app. */
        private suspend fun downloadModels(languageCode: String): Int? =
            errorReporter.catchUnexpected(onUnexpected = { null }) {
                val missing = models.downloadMissing(languageCode, translationLanguage(deviceLocale.get()))
                (missing * MODEL_MEGABYTES).takeIf { it > 0 && connectivity.isConnected() }
            }
    }
