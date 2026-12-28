package com.translateme.alvaro.architecture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Aplica las reglas al código real de `:app`. Gradle ejecuta los tests desde la carpeta del módulo. */
class ArchitectureTest {
    @Test
    fun `el codigo de app cumple las reglas de arquitectura`() {
        val files = sources()
        assertTrue("No se ha encontrado ningún fichero en src/", files.isNotEmpty())

        val report = ArchitectureChecker.check(files).joinToString("\n") { "${it.path}:${it.line} ${it.rule}" }

        assertEquals("", report)
    }

    private fun sources(): List<SourceFile> =
        listOf("main", "debug", "release")
            .flatMap { sourceSet -> listOf("java", "kotlin").map { File("src/$sourceSet/$it") } }
            .flatMap { root ->
                root
                    .walk()
                    .filter { it.extension == "kt" }
                    .map { SourceFile(it.relativeTo(root).invariantSeparatorsPath, it.readText()) }
                    .toList()
            }
}
