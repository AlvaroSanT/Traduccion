package com.translateme.alvaro.domain.common

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlin.coroutines.cancellation.CancellationException

/** Ejecuta un caso de uso. Si falla con algo inesperado, informa y devuelve [onUnexpected]. */
suspend fun <T> ErrorReporter.catchUnexpected(
    onUnexpected: () -> T,
    block: suspend () -> T,
): T =
    try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        report(error)
        onUnexpected()
    }

/** Informa del error y lo relanza: el ViewModel decide qué se ve. */
fun <T> Flow<T>.reportUnexpected(reporter: ErrorReporter): Flow<T> =
    catch { error ->
        if (error !is CancellationException) reporter.report(error)
        throw error
    }
