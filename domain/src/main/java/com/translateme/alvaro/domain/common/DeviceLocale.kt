package com.translateme.alvaro.domain.common

import java.util.Locale

/** El idioma del dispositivo. Se pide cada vez, porque puede cambiar con la app abierta. */
fun interface DeviceLocale {
    fun get(): Locale
}
