package com.kinetix.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PureBlack = Color(0xFF0A0A0C)
val Obsidian = Color(0xFF131318)
val SurfaceDark = Color(0xFF131318)
val SurfaceHigh = Color(0xFF1C1C24)
val SurfaceHighest = Color(0xFF262631)
val SurfaceBorder = Color(0xFF282834)

val LavenderAccent = Color(0xFFD0BCFF)
val OnPrimaryDark = Color(0xFF381E72)
val PrimaryContainer = Color(0xFF4F378B)
val SecondaryContainer = Color(0xFF332D41)

val MintAccent = Color(0xFF80CBC4)
val MintButton = Color(0xFFB2DFDB)
val OnMint = Color(0xFF003733)
val TertiaryContainer = Color(0xFF004D47)

val AmberAccent = Color(0xFFF4B400)
val AmberContainer = Color(0xFF423000)

val GreenOk = Color(0xFF80CBC4)
val RedAlert = Color(0xFFE54D42)
val ErrorContainer = Color(0xFF8C1D18)

val TextPrimary = Color(0xFFE3E3E8)
val TextSecondary = Color(0xFFA1A1AA)

private val KinetixDarkScheme = darkColorScheme(
    primary = LavenderAccent,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainer,
    secondary = MintAccent,
    onSecondary = OnMint,
    secondaryContainer = SecondaryContainer,
    tertiary = AmberAccent,
    background = PureBlack,
    surface = SurfaceDark,
    surfaceVariant = SurfaceHigh,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun KinetixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KinetixDarkScheme,
        content = content
    )
}
