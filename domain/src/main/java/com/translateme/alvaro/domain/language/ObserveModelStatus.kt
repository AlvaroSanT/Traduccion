package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class ObserveModelStatus
    @Inject
    constructor(
        private val models: ModelRepository,
        private val deviceLocale: DeviceLocale,
        private val errorReporter: ErrorReporter,
    ) {
        /** El de los modelos para traducir [languageCode]. `null` si falta alguno y nadie ha pedido su descarga. */
        operator fun invoke(languageCode: String): Flow<ModelStatus?> =
            // El idioma del dispositivo se lee cada vez que se observa, por si ha cambiado.
            flow { emitAll(models.observeStatus(languageCode, translationLanguage(deviceLocale.get()))) }
                .reportUnexpected(errorReporter)
    }
