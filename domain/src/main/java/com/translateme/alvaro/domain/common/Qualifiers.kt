package com.translateme.alvaro.domain.common

import javax.inject.Qualifier

/** El `CoroutineDispatcher` para cálculos largos. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/** El `CoroutineScope` de lo que no se puede cancelar al cerrar una pantalla. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
