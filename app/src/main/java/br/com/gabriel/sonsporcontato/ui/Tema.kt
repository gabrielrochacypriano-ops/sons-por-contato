package br.com.gabriel.sonsporcontato.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Paleta Clave: prata, preto e grafite
val Prata = Color(0xFFC9CED6)
val PrataClara = Color(0xFFE6E9ED)
val Grafite = Color(0xFF2B2E34)
val Preto = Color(0xFF121316)
val Chumbo = Color(0xFF6E747D)
val Verde = Color(0xFF2E9E6A)
val Laranja = Color(0xFFD9822B)

private val claro = lightColorScheme(
    primary = Grafite,
    onPrimary = PrataClara,
    primaryContainer = Color(0xFFE3E6EA),
    onPrimaryContainer = Preto,
    secondary = Chumbo,
    secondaryContainer = Color(0xFFEDEFF2),
    background = Color(0xFFF4F5F7),
    surface = Color(0xFFF4F5F7),
    surfaceVariant = Color(0xFFE7E9EC),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    outlineVariant = Color(0xFFDADDE1),
)

private val escuro = darkColorScheme(
    primary = Prata,
    onPrimary = Preto,
    primaryContainer = Color(0xFF3A3D44),
    onPrimaryContainer = PrataClara,
    secondary = Color(0xFF9AA0A8),
    background = Color(0xFF0E0F11),
    surface = Color(0xFF0E0F11),
    surfaceVariant = Color(0xFF2B2E34),
    surfaceContainerLow = Color(0xFF1A1C20),
    surfaceContainer = Color(0xFF1A1C20),
    surfaceContainerHigh = Color(0xFF23262B),
    outlineVariant = Color(0xFF34373D),
)

@Composable
fun Tema(conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) escuro else claro,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = conteudo,
    )
}
