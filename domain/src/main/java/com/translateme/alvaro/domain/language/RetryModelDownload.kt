package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import javax.inject.Inject

class RetryModelDownload
    @Inject
    constructor(
        private val models: ModelRepository,
        private val deviceLocale: DeviceLocale,
        private val errorReporter: ErrorReporter,
    ) {
        suspend operator fun invoke(languageCode: String) =
            errorReporter.catchUnexpected(onUnexpected = {}) {
                models.retryDownload(languageCode, translationLanguage(deviceLocale.get()))
            }
    }
