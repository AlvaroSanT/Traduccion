package com.translateme.alvaro.domain.common

import javax.inject.Qualifier

/** El `CoroutineScope` de lo que no puede cancelarse al cerrar una pantalla. Dura lo que el proceso. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
