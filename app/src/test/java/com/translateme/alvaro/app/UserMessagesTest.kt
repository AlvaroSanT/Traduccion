package com.translateme.alvaro.app

import org.junit.Assert.assertEquals
import org.junit.Test

class UserMessagesTest {
    private val messages = UserMessages()

    @Test
    fun `un aviso sigue pendiente hasta que se confirma`() {
        messages.send(UserMessage.GameInterrupted)

        assertEquals(listOf(UserMessage.GameInterrupted), messages.pending.value)

        messages.consumeFirst()

        assertEquals(emptyList<UserMessage>(), messages.pending.value)
    }

    @Test
    fun `dos avisos iguales se confirman por separado`() {
        messages.send(UserMessage.GameInterrupted)
        messages.send(UserMessage.GameInterrupted)

        messages.consumeFirst()

        assertEquals(listOf(UserMessage.GameInterrupted), messages.pending.value)
    }

    @Test
    fun `confirmar sin avisos no hace nada`() {
        messages.consumeFirst()

        assertEquals(emptyList<UserMessage>(), messages.pending.value)
    }
}
