package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.common.DeviceLocale
import javax.inject.Inject

class GetAvailableLanguages
    @Inject
    constructor(
        private val deviceLocale: DeviceLocale,
    ) {
        /** Los códigos de los idiomas que se pueden estudiar: todos menos el de traducción. */
        operator fun invoke(): List<String> = mlKitLanguages - translationLanguage(deviceLocale.get())
    }
