package com.translateme.alvaro.architecture

import org.junit.Assert.assertEquals
import org.junit.Test

private const val ROOT = "com/translateme/alvaro"
private const val PKG = "com.translateme.alvaro"

class ArchitectureCheckerTest {
    @Test
    fun `regla 1 una feature no importa otra`() =
        assertViolation(
            Rule.FEATURE_IMPORTS_FEATURE,
            "$ROOT/feature/vocabulary/VocabularyScreen.kt",
            "import $PKG.feature.game.GameScreen",
        )

    @Test
    fun `regla 1 permite importar la propia feature`() =
        assertAllowed("$ROOT/feature/vocabulary/VocabularyScreen.kt", "import $PKG.feature.vocabulary.WordRow")

    @Test
    fun `regla 2 app no importa data`() = assertViolation(Rule.APP_IMPORTS_DATA, "$ROOT/app/App.kt", "import $PKG.data.local.WordDao")

    @Test
    fun `regla 3 un ViewModel no importa un repositorio`() =
        assertViolation(
            Rule.VIEW_MODEL_IMPORTS_REPOSITORY,
            "$ROOT/feature/vocabulary/VocabularyViewModel.kt",
            "import $PKG.domain.vocabulary.VocabularyRepository",
        )

    @Test
    fun `regla 3 permite a un ViewModel importar un caso de uso`() =
        assertAllowed(
            "$ROOT/feature/vocabulary/VocabularyViewModel.kt",
            "import $PKG.domain.vocabulary.AddWordUseCase",
        )

    @Test
    fun `regla 4 una feature no importa app`() =
        assertViolation(
            Rule.FEATURE_OR_UI_IMPORTS_APP,
            "$ROOT/feature/home/HomeScreen.kt",
            "import $PKG.app.UserMessages",
        )

    @Test
    fun `regla 4 ui no importa app`() =
        assertViolation(
            Rule.FEATURE_OR_UI_IMPORTS_APP,
            "$ROOT/ui/components/TopBar.kt",
            "import $PKG.app.UserMessages",
        )

    @Test
    fun `regla 5 no hay colores fuera del tema`() = assertStyleViolation("val accent = Color(0xFF00695C)")

    @Test
    fun `regla 5 no hay sp fuera del tema`() = assertStyleViolation("val size = 16.sp")

    @Test
    fun `regla 5 no hay radios fuera del tema`() = assertStyleViolation("val shape = RoundedCornerShape(12.dp)")

    @Test
    fun `regla 5 permite los valores dentro del tema`() = assertAllowed("$ROOT/ui/theme/Color.kt", "val accent = Color(0xFF00695C)")

    @Test
    fun `regla 5 ignora imports y comentarios`() =
        assertAllowed(
            "$ROOT/feature/home/HomeScreen.kt",
            "import androidx.compose.ui.unit.sp",
            "// antes era 16.sp",
            "/* Color(0xFF00695C) */",
        )

    /** La línea que incumple va la tercera, para comprobar también el número. */
    private fun assertViolation(
        rule: Rule,
        path: String,
        offendingLine: String,
    ) = assertEquals(listOf(Violation(path, 3, rule)), check(path, offendingLine))

    private fun assertStyleViolation(offendingLine: String) =
        assertViolation(Rule.STYLE_VALUE_OUTSIDE_THEME, "$ROOT/feature/home/HomeScreen.kt", offendingLine)

    private fun assertAllowed(
        path: String,
        vararg lines: String,
    ) = assertEquals(emptyList<Violation>(), check(path, *lines))

    private fun check(
        path: String,
        vararg lines: String,
    ): List<Violation> {
        val content = (listOf("package prueba", "") + lines).joinToString("\n")
        return ArchitectureChecker.check(listOf(SourceFile(path, content)))
    }
}
