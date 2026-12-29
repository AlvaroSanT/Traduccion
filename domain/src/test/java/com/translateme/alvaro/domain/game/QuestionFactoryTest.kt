package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech.NOUN
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech.VERB
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale
import kotlin.random.Random

class QuestionFactoryTest {
    private fun word(
        term: String,
        translation: String,
        partOfSpeech: PartOfSpeech? = null,
    ): Word =
        newWord(
            id = "$term-$translation",
            languageCode = "en",
            term = term,
            translation = translation,
            partOfSpeech = partOfSpeech,
            translationLocale = Locale.forLanguageTag("es"),
            now = Instant.parse("2026-01-10T12:00:00Z"),
        )

    private fun words(
        prefix: String,
        count: Int,
        partOfSpeech: PartOfSpeech? = null,
    ): List<Word> = List(count) { word("$prefix-term-$it", "$prefix-$it", partOfSpeech) }

    private fun questions(
        queue: List<Word>,
        seed: Int = 0,
    ): List<Question> {
        var lastId = 0
        return QuestionFactory(Random(seed), IdGenerator { "review-${++lastId}" }).create(queue)
    }

    /** Las reglas se tienen que cumplir con cualquier azar, no solo con una semilla. */
    private fun forEachSeed(block: (seed: Int) -> Unit) = repeat(200, block)

    private fun Question.distractors(): List<String> = options.filterIndexed { index, _ -> index != correctIndex }

    @Test
    fun `G3 con 5 verbos más, los 3 distractores de un verbo son verbos`() {
        val queue = listOf(word("run", "correr", VERB)) + words("sustantivo", 10, NOUN) + words("verbo", 5, VERB)
        forEachSeed { seed ->
            val distractors = questions(queue, seed).first().distractors()
            assertEquals(3, distractors.size)
            assertTrue("$distractors", distractors.all { it.startsWith("verbo") })
        }
    }

    @Test
    fun `G4 con un solo verbo más, 1 distractor es verbo y 2 son de cualquier tipo`() {
        val queue =
            listOf(word("run", "correr", VERB)) + words("sustantivo", 5, NOUN) + words("sin tipo", 5) + words("verbo", 1, VERB)
        val others = mutableSetOf<String>()
        forEachSeed { seed ->
            val (verbs, rest) = questions(queue, seed).first().distractors().partition { it.startsWith("verbo") }
            assertEquals(1, verbs.size)
            assertEquals(2, rest.size)
            others += rest
        }
        assertEquals(10, others.size)
    }

    @Test
    fun `una palabra sin tipo no prefiere las que tampoco lo tienen`() {
        val queue = listOf(word("run", "correr")) + words("sin tipo", 3) + words("verbo", 3, VERB)
        val seen = mutableSetOf<String>()
        forEachSeed { seed -> seen += questions(queue, seed).first().distractors() }
        assertEquals(6, seen.size)
    }

    @Test
    fun `G9 las 4 opciones son traducciones normalizadas distintas`() {
        val queue =
            listOf(
                word("fast", "rápido"),
                word("quick", "Rapido"),
                word("house", "casa"),
                word("home", "Casa"),
                word("dog", "perro"),
                word("cat", "gato"),
            )
        val normalized = queue.associate { it.translation to it.normalizedTranslation }
        forEachSeed { seed ->
            val questions = questions(queue, seed)
            assertEquals(queue, questions.map { it.word })
            questions.forEach { question ->
                assertEquals(4, question.options.size)
                assertEquals(
                    4,
                    question.options
                        .map(normalized::getValue)
                        .toSet()
                        .size,
                )
            }
        }
    }

    @Test
    fun `una traducción repetida entre palabras del mismo tipo deja sitio a otra de cualquier tipo`() {
        val queue =
            listOf(
                word("run", "correr", VERB),
                word("speak", "hablar", VERB),
                word("talk", "Hablar", VERB),
                word("eat", "comer", VERB),
                word("dog", "perro", NOUN),
            )
        forEachSeed { seed ->
            val distractors = questions(queue, seed).first().distractors().map { it.lowercase() }
            assertEquals(setOf("hablar", "comer", "perro"), distractors.toSet())
        }
    }

    @Test
    fun `G13 la otra traducción del mismo término nunca es una opción`() {
        val queue = listOf(word("bank", "banco"), word("Bank", "orilla")) + words("otra", 3)
        forEachSeed { seed ->
            val (banco, orilla) = questions(queue, seed)
            assertFalse("orilla" in banco.options)
            assertFalse("banco" in orilla.options)
        }
    }

    @Test
    fun `G13 tampoco si esa traducción es también la de otra palabra`() {
        val queue = listOf(word("bank", "banco"), word("bank", "orilla"), word("shore", "Orilla")) + words("otra", 3)
        forEachSeed { seed ->
            val options = questions(queue, seed).first().options
            assertFalse("$options", options.any { it.equals("orilla", ignoreCase = true) })
        }
    }

    @Test
    fun `G14 una palabra sin 3 distractores válidos se salta y la partida sigue`() {
        // "bank" solo tiene dos traducciones ajenas; las demás palabras tienen tres.
        val queue = listOf(word("dog", "perro"), word("bank", "banco"), word("bank", "orilla"), word("cat", "gato"))
        val questions = questions(queue)
        assertEquals(listOf("dog", "cat"), questions.map { it.word.term })
        assertEquals(listOf(1, 2), questions.map { it.number })
        assertEquals(listOf("review-1", "review-2"), questions.map { it.reviewId })
    }

    @Test
    fun `D6 con 4 palabras del mismo término no hay ninguna pregunta`() {
        val queue = listOf("banco", "orilla", "ribera", "banca").map { word("bank", it) }
        assertEquals(emptyList<Question>(), questions(queue))
    }

    @Test
    fun `las preguntas siguen el orden de la cola y la opción correcta es la traducción de su palabra`() {
        val queue = words("palabra", 6).reversed()
        val questions = questions(queue)
        assertEquals(queue, questions.map { it.word })
        assertEquals((1..6).toList(), questions.map { it.number })
        assertEquals(6, questions.map { it.reviewId }.toSet().size)
        questions.forEach { assertEquals(it.word.translation, it.options[it.correctIndex]) }
    }

    @Test
    fun `la opción correcta puede salir en las 4 posiciones`() {
        val queue = words("palabra", 4)
        val positions = mutableSetOf<Int>()
        forEachSeed { seed -> positions += questions(queue, seed).first().correctIndex }
        assertEquals(setOf(0, 1, 2, 3), positions)
    }

    @Test
    fun `el azar llega de fuera, la misma semilla da las mismas preguntas`() {
        val queue = words("palabra", 10)
        assertEquals(questions(queue, seed = 1), questions(queue, seed = 1))
        assertNotEquals(questions(queue, seed = 1), questions(queue, seed = 2))
    }
}
