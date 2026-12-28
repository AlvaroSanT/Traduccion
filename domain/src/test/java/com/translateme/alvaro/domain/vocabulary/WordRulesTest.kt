package com.translateme.alvaro.domain.vocabulary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordRulesTest {
    @Test
    fun `un texto vacío o solo con espacios está vacío`() {
        assertEquals(FieldProblem.EMPTY, WordRules.validate(""))
        assertEquals(FieldProblem.EMPTY, WordRules.validate("   "))
        assertEquals(FieldProblem.EMPTY, WordRules.validate("\t\n\u00A0"))
    }

    @Test
    fun `de 1 a 30 caracteres es válido`() {
        assertNull(WordRules.validate("a"))
        assertNull(WordRules.validate("a".repeat(30)))
    }

    @Test
    fun `más de 30 caracteres es demasiado largo`() {
        assertEquals(FieldProblem.TOO_LONG, WordRules.validate("a".repeat(31)))
    }

    @Test
    fun `los espacios de los extremos no cuentan y los interiores sí`() {
        assertNull(WordRules.validate("  " + "a".repeat(30) + "  "))
        assertEquals(FieldProblem.TOO_LONG, WordRules.validate("a".repeat(15) + " " + "a".repeat(15)))
    }

    @Test
    fun `D8 30 caracteres con emojis o letras fuera del plano básico es válido`() {
        assertNull(WordRules.validate("😀".repeat(30)))
        assertNull(WordRules.validate("𠮷".repeat(30)))
        assertEquals(FieldProblem.TOO_LONG, WordRules.validate("😀".repeat(31)))
    }
}
