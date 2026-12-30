package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class DownloadMissingModels
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val models: ModelRepository,
        private val deviceLocale: DeviceLocale,
        private val errorReporter: ErrorReporter,
    ) {
        /** Pide los que le falten al idioma activo, por ejemplo al cambiar el idioma del dispositivo. */
        suspend operator fun invoke() =
            errorReporter.catchUnexpected(onUnexpected = {}) {
                val userId = accounts.observeSession().first()?.userId
                val active = userId?.let { languages.observeActiveLanguage(it).first() }
                if (active != null) models.downloadMissing(active, translationLanguage(deviceLocale.get()))
            }
    }
