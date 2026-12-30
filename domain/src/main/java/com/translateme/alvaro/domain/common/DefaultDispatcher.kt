package com.translateme.alvaro.domain.common

import javax.inject.Qualifier

/** El `CoroutineDispatcher` para cálculos largos. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
