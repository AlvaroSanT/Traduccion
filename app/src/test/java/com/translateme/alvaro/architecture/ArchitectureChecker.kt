package com.translateme.alvaro.architecture

private const val BASE_PACKAGE = "com.translateme.alvaro"
private const val BASE_PATH = "com/translateme/alvaro/"

/** Comentarios y literales: se vacían para que su texto no cuente como código. */
private val COMMENTS_AND_LITERALS =
    Regex("\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\n])*\"|'(?:\\\\.|[^'\\\\\n])+'|//[^\n]*|/\\*[\\s\\S]*?\\*/")
private val IMPORT = Regex("^\\s*import\\s+([\\w.`*]+)")
private val VIEW_MODEL_CLASS = Regex("\\bclass\\s+\\w*ViewModel\\b")
private val STYLE_VALUE =
    Regex("\\bColor\\s*\\(\\s*0[xX]|\\.sp\\b|\\b(?:Absolute)?(?:RoundedCornerShape|CutCornerShape)\\s*\\(|\\bCornerRadius\\s*\\(")

/** Fichero Kotlin de `:app`. [path] es relativo a la raíz de fuentes y usa `/`. */
data class SourceFile(
    val path: String,
    val content: String,
)

/** Las reglas de overview §2.2, en el mismo orden. */
enum class Rule {
    FEATURE_IMPORTS_FEATURE,
    APP_IMPORTS_DATA,
    VIEW_MODEL_IMPORTS_REPOSITORY,
    FEATURE_OR_UI_IMPORTS_APP,
    STYLE_VALUE_OUTSIDE_THEME,
}

data class Violation(
    val path: String,
    val line: Int,
    val rule: Rule,
)

object ArchitectureChecker {
    fun check(files: List<SourceFile>): List<Violation> = files.flatMap(::check)

    private fun check(file: SourceFile): List<Violation> {
        val folders = file.path.removePrefix(BASE_PATH).split('/')
        val area = folders.first()
        val feature = folders.getOrNull(1).takeIf { area == "feature" }
        val inTheme = area == "ui" && folders.getOrNull(1) == "theme"
        val code = withoutCommentsAndLiterals(file.content)
        val isViewModel = file.path.endsWith("ViewModel.kt") || VIEW_MODEL_CLASS.containsMatchIn(code)

        return code.lines().flatMapIndexed { index, line ->
            val imported =
                IMPORT
                    .find(line)
                    ?.groupValues
                    ?.get(1)
                    ?.replace("`", "")
            val rules =
                if (imported == null) {
                    listOfNotNull(Rule.STYLE_VALUE_OUTSIDE_THEME.takeIf { !inTheme && STYLE_VALUE.containsMatchIn(line) })
                } else {
                    importRules(imported, area, feature, isViewModel)
                }
            rules.map { Violation(file.path, index + 1, it) }
        }
    }

    private fun importRules(
        imported: String,
        area: String,
        feature: String?,
        isViewModel: Boolean,
    ): List<Rule> =
        buildList {
            val otherFeature = imported.startsWith("$BASE_PACKAGE.feature.") && !imported.startsWith("$BASE_PACKAGE.feature.$feature.")
            if (feature != null && otherFeature) add(Rule.FEATURE_IMPORTS_FEATURE)
            if (imported.startsWith("$BASE_PACKAGE.data.")) add(Rule.APP_IMPORTS_DATA)
            val repository =
                imported.startsWith("$BASE_PACKAGE.domain.") && imported.split('.').any { it.endsWith("Repository") }
            if (isViewModel && repository) add(Rule.VIEW_MODEL_IMPORTS_REPOSITORY)
            if ((area == "feature" || area == "ui") && imported.startsWith("$BASE_PACKAGE.app.")) {
                add(Rule.FEATURE_OR_UI_IMPORTS_APP)
            }
        }

    /** Conserva los saltos de línea para que los números de línea no cambien. */
    private fun withoutCommentsAndLiterals(content: String): String =
        COMMENTS_AND_LITERALS.replace(content) { match -> "\n".repeat(match.value.count { it == '\n' }) }
}
