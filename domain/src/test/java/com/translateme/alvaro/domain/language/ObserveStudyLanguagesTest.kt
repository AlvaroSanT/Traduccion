package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObserveStudyLanguagesTest {
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val reporter = FakeErrorReporter()

    @Test
    fun `son los del usuario de la sesion, y sin sesion ninguno`() =
        runTest {
            val languages = FakeLanguageRepository()
            languages.wordCounts.value = mapOf("guest" to mapOf("de" to 2, "fr" to 0), "otro" to mapOf("it" to 5))
            languages.active.value = mapOf("guest" to "fr")
            val observeStudyLanguages = ObserveStudyLanguages(accounts, languages, reporter)

            val expected = listOf(StudyLanguage("de", 2, isActive = false), StudyLanguage("fr", 0, isActive = true))
            assertEquals(expected, observeStudyLanguages().first())

            accounts.session.value = null
            assertEquals(emptyList<StudyLanguage>(), observeStudyLanguages().first())
        }

    @Test
    fun `si falla se informa y se relanza`() =
        runTest {
            val failing =
                object : LanguageRepository by FakeLanguageRepository() {
                    override fun observeStudyLanguages(userId: String): Flow<List<StudyLanguage>> = flow { throw IllegalStateException() }
                }

            val failure = runCatching { ObserveStudyLanguages(accounts, failing, reporter)().toList() }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertTrue(reporter.reported.single() is IllegalStateException)
        }
}
