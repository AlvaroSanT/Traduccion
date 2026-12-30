package com.translateme.alvaro.ui.theme

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.translateme.alvaro.R

/** Un solo fichero variable: cada peso fija su eje `wght`. */
internal val Onest =
    FontFamily(
        onest(FontWeight.Normal),
        onest(FontWeight.Medium),
        onest(FontWeight.SemiBold),
        onest(FontWeight.Bold),
    )

private fun onest(weight: FontWeight) =
    Font(
        resId = R.font.onest,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
    )

internal val AppTypography =
    Typography(
        displayLarge = style(72, 80, FontWeight.Bold),
        displayMedium = style(48, 56, FontWeight.Bold),
        displaySmall = style(44, 52, FontWeight.Bold),
        // Sin uso en el diseño: tamaño de Material con la fuente y el peso de los demás titulares.
        headlineLarge = style(32, 40, FontWeight.Bold),
        headlineMedium = style(28, 36, FontWeight.Bold),
        headlineSmall = style(24, 32, FontWeight.Bold),
        titleLarge = style(22, 28, FontWeight.Bold),
        titleMedium = style(18, 24, FontWeight.SemiBold),
        titleSmall = style(16, 22, FontWeight.Bold),
        bodyLarge = style(17, 24, FontWeight.Normal),
        bodyMedium = style(15, 20, FontWeight.Normal),
        bodySmall = style(14, 20, FontWeight.Normal),
        labelLarge = style(16, 20, FontWeight.SemiBold),
        labelMedium = style(14, 18, FontWeight.Medium),
        labelSmall = style(13, 16, FontWeight.SemiBold),
    )

/** De la etiqueta de navegación, `labelSmall`, hasta la mitad: al 200 % queda como mínimo en su tamaño normal. */
internal val NavigationLabelAutoSize = TextAutoSize.StepBased(minFontSize = 6.5.sp, maxFontSize = 13.sp, stepSize = 0.5.sp)

/** La altura de línea de los estilos `display`, para que se ajuste con el tamaño. */
private val GameTermLineHeight = 1.17.em
private val GameTermMinSize = 28.sp

/** El término en la partida: [style] es su tamaño máximo. En el idioma [languageCode], para partir bien las palabras largas. */
internal fun gameTermStyle(
    style: TextStyle,
    languageCode: String,
): TextStyle = style.copy(lineHeight = GameTermLineHeight, hyphens = Hyphens.Auto, localeList = LocaleList(languageCode))

internal fun gameTermAutoSize(style: TextStyle) =
    TextAutoSize.StepBased(minFontSize = GameTermMinSize, maxFontSize = style.fontSize, stepSize = 1.sp)

/** Lo que ocupa el término en dos líneas con su tamaño mínimo. */
internal val GameTermMinHeight = GameTermMinSize * 1.17f * 2

/** Con cifras del mismo ancho, para que los segundos no bailen. */
internal val TextStyle.tabularNumbers get() = copy(fontFeatureSettings = "tnum")

/** Parte de un estilo de Material para conservar cómo reparte el alto de línea. */
private fun style(
    size: Int,
    line: Int,
    weight: FontWeight,
): TextStyle =
    Typography().bodyLarge.copy(
        fontFamily = Onest,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = 0.sp,
    )
