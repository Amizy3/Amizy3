package com.homebudget.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PrimaryGreen = Color(0xFF057A55)
val PrimaryGreenLight = Color(0xFFE6F4EA)
val DarkGreen = Color(0xFF046C4E)
val ExpenseRed = Color(0xFFE53E3E)
val IncomeGreen = Color(0xFF2F855A)
val SurfaceBackground = Color(0xFFF8FAFC)
val CardBackground = Color(0xFFFFFFFF)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = PrimaryGreenLight,
    onPrimaryContainer = DarkGreen,
    secondary = DarkGreen,
    background = SurfaceBackground,
    surface = CardBackground,
    onBackground = Color(0xFF1E293B),
    onSurface = Color(0xFF1E293B)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF31C48D),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF046C4E),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF31C48D),
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9)
)

@Composable
fun HomeBudgetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
