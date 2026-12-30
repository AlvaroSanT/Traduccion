package com.translateme.alvaro.data.translation

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.translateme.alvaro.data.account.FakeAuthClient
import com.translateme.alvaro.data.di.translationApi
import com.translateme.alvaro.domain.translation.FailureReason
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationResult.Failure
import com.translateme.alvaro.domain.translation.TranslationResult.NotFound
import com.translateme.alvaro.domain.translation.TranslationResult.Success
import com.translateme.alvaro.domain.translation.TranslationSource
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.HttpException
import retrofit2.Response
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Las respuestas, contra un servidor de verdad. El tiempo máximo, con el reloj virtual. */
@RunWith(RobolectricTestRunner::class)
class RemoteTranslatorTest {
    private val server = MockWebServer()
    private val auth = FakeAuthClient()
    private val canceled = CountDownLatch(1)
    private val client =
        OkHttpClient
            .Builder()
            .eventListener(
                object : EventListener() {
                    override fun canceled(call: Call) = canceled.countDown()
                },
            ).build()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    @Test
    fun `envia el termino, los idiomas y el token`() {
        respond(200, """{"provider":"azure","candidates":[{"translation":"casa","partOfSpeech":"NOUN","confidence":0.81}]}""")

        assertEquals(success(TranslationCandidate("Casa", PartOfSpeech.NOUN)), translate())

        val request = server.takeRequest()
        assertEquals("POST /v1/translate", "${request.method} ${request.url.encodedPath}")
        assertEquals("Bearer actual", request.headers["Authorization"])
        assertEquals("""{"text":"Haus","from":"de","to":"es"}""", request.body?.utf8())
    }

    @Test
    fun `T5 con un 401 renueva el token y usa la respuesta del reintento`() {
        respond(401)
        respond(200, """{"provider":"azure","candidates":[{"translation":"casa"}]}""")

        assertEquals(success(TranslationCandidate("Casa", null)), translate())
        assertEquals(listOf("Bearer actual", "Bearer renovado"), sentTokens())
    }

    @Test
    fun `si el reintento tambien da 401 no lo intenta mas`() {
        repeat(3) { respond(401) }

        assertEquals(unavailable, translate())
        assertEquals(listOf("Bearer actual", "Bearer renovado"), sentTokens())
    }

    @Test
    fun `C1 un proveedor, un tipo y un campo desconocidos no impiden traducir`() {
        respond(200, """{"provider":"nuevo","extra":{"a":1},"candidates":[{"translation":"casa","partOfSpeech":"PRONOUN","b":[]}]}""")

        assertEquals(success(TranslationCandidate("Casa", PartOfSpeech.OTHER)), translate())
    }

    @Test
    fun `todas las traducciones llegan con mayuscula inicial y el resto no cambia`() {
        respond(200, candidates("casa", "hogar dulce hogar", "ADN", "¡hola!", "élan", "3d", "家"))

        assertEquals(listOf("Casa", "Hogar dulce hogar", "ADN", "¡Hola!", "Élan", "3d", "家"), translations(translate()))
    }

    @Test
    fun `la mayuscula es la del idioma de la traduccion`() {
        respond(200, candidates("ilk"))

        assertEquals(listOf("İlk"), translations(translate(to = "tr")))
    }

    @Test
    fun `dos candidatas que solo cambian en la mayuscula inicial son una, la primera`() {
        respond(
            200,
            """{"candidates":[{"translation":"polaco","partOfSpeech":"ADJECTIVE"},{"translation":"Polaco","partOfSpeech":"NOUN"}]}""",
        )

        assertEquals(success(TranslationCandidate("Polaco", PartOfSpeech.ADJECTIVE)), translate())
    }

    @Test
    fun `sin candidatas no hay traduccion`() {
        respond(200, """{"provider":"azure","candidates":[]}""")

        assertEquals(NotFound, translate())
    }

    @Test
    fun `un 400 es una entrada no valida`() {
        respond(400)

        assertEquals(Failure(FailureReason.INVALID_INPUT), translate())
    }

    @Test
    fun `con un 429, un 5xx o sin llegar al Worker no esta disponible y no se reintenta`() {
        for (code in listOf(429, 500, 502, 503)) {
            respond(code)
            assertEquals(unavailable, translate())
        }
        assertEquals(4, server.requestCount)

        server.close()
        assertEquals(unavailable, translate())
    }

    @Test
    fun `si no se puede conseguir el token no se llama al Worker`() {
        for (error in listOf(FirebaseNetworkException("sin red"), FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "desactivada"))) {
            auth.token = { throw error }
            assertEquals(unavailable, translate())
        }

        assertEquals(0, server.requestCount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `los 5 segundos son para todo, tambien el token y el reintento`() =
        runTest {
            auth.token = {
                delay(1_000)
                "token"
            }
            var calls = 0
            val api =
                object : TranslationApi {
                    override suspend fun translate(
                        authorization: String,
                        request: TranslationRequest,
                    ): TranslationResponse {
                        calls++
                        delay(2_000)
                        throw HttpException(Response.error<Unit>(401, "".toResponseBody()))
                    }
                }

            assertEquals(unavailable, RemoteTranslator(api, auth, TranslationConfig()).translate("Haus", "de", "es"))
            assertEquals(5_000, currentTime)
            assertEquals(2, calls)
        }

    @Test
    fun `C3 al cancelar se cancela la peticion HTTP`() =
        runBlocking {
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val translation = launch(Dispatchers.IO) { translator().translate("Haus", "de", "es") }
            assertTrue("No ha llegado la petición", server.takeRequest(10, TimeUnit.SECONDS) != null)

            translation.cancelAndJoin()

            assertTrue("No se ha cancelado", canceled.await(10, TimeUnit.SECONDS))
        }

    private val unavailable = Failure(FailureReason.UNAVAILABLE)

    private fun success(candidate: TranslationCandidate) = Success(TranslationSource.ONLINE, listOf(candidate))

    private fun translator() = RemoteTranslator(translationApi(server.url("/"), client), auth, TranslationConfig())

    private fun translate(to: String = "es"): TranslationResult = runBlocking { translator().translate("Haus", "de", to) }

    private fun translations(result: TranslationResult) = (result as Success).candidates.map { it.translation }

    private fun candidates(vararg translations: String) =
        translations.joinToString(",", """{"candidates":[""", "]}") { """{"translation":"$it"}""" }

    private fun respond(
        code: Int,
        body: String = """{"error":"codigo"}""",
    ) = server.enqueue(
        MockResponse
            .Builder()
            .code(code)
            .addHeader("Content-Type", "application/json")
            .body(body)
            .build(),
    )

    private fun sentTokens() = List(server.requestCount) { server.takeRequest().headers["Authorization"] }
}
