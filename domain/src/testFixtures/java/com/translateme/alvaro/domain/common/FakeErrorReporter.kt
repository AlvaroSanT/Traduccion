package com.translateme.alvaro.domain.common

/** Apunta los errores que recibe. */
class FakeErrorReporter : ErrorReporter {
    private val _reported = mutableListOf<Throwable>()
    val reported: List<Throwable> get() = _reported

    override fun report(error: Throwable) {
        _reported += error
    }
}
