package br.com.gabriel.sonsporcontato.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Roxo = Color(0xFF6C4BF4)
val RoxoClaro = Color(0xFFEDE8FF)
val Verde = Color(0xFF22A06B)
val Laranja = Color(0xFFE8833A)

private val claro = lightColorScheme(
    primary = Roxo,
    onPrimary = Color.White,
    primaryContainer = RoxoClaro,
    onPrimaryContainer = Color(0xFF2A1773),
    secondary = Color(0xFF8E7CC3),
    secondaryContainer = Color(0xFFF1EDFB),
    background = Color(0xFFF7F5FF),
    surface = Color(0xFFF7F5FF),
    surfaceVariant = Color(0xFFEEEAF7),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    outlineVariant = Color(0xFFE2DDF0),
)

private val escuro = darkColorScheme(
    primary = Color(0xFFB7A6FF),
    onPrimary = Color(0xFF24126B),
    primaryContainer = Color(0xFF3B2A8F),
    onPrimaryContainer = Color(0xFFE8E0FF),
    background = Color(0xFF14121B),
    surface = Color(0xFF14121B),
    surfaceContainerLow = Color(0xFF1E1B27),
    surfaceContainer = Color(0xFF1E1B27),
    surfaceContainerHigh = Color(0xFF26222F),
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
