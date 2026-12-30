package com.translateme.alvaro.domain.translation

/** Responde lo que diga [answer] y apunta lo que se le pide. */
class FakeTranslator(
    var answer: suspend () -> TranslationResult = { TranslationResult.Failure(FailureReason.UNAVAILABLE) },
) : Translator {
    private val _requests = mutableListOf<Request>()
    val requests: List<Request> get() = _requests

    data class Request(
        val text: String,
        val from: String,
        val to: String,
    )

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
    ): TranslationResult {
        _requests += Request(text, from, to)
        return answer()
    }
}
