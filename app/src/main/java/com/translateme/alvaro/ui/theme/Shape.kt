package com.translateme.alvaro.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

internal val AppShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

private val Game = RoundedCornerShape(36.dp)

/** Esquinas interiores del bloque de la partida. */
val Shapes.game: CornerBasedShape get() = Game

/** Botón de idioma, búsqueda y botones de icono. */
val Shapes.full: CornerBasedShape get() = CircleShape
