package com.unverified.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object UnverifiedPalette {
    val CanvasCharcoal = Color(0xFF1C1C1E)
    val DeepCharcoal = Color(0xFF141416)
    val SurfaceElevated = Color(0xFF262629)
    val Hairline = Color(0xFF38383D)

    val Alabaster = Color(0xFFF5F3EE)
    val AlabasterMuted = Color(0xFFB5B2AA)
    val AlabasterDim = Color(0xFF777570)

    val Brass = Color(0xFFC8A252)
    val BrassBright = Color(0xFFE7C77C)
    val BrassDark = Color(0xFF7D6127)
    val AmberGlow = Color(0xFFE09F3E)
    val CyanGlow = Color(0xFF5EC2D6)
    val EmeraldGlow = Color(0xFF5DC489)
    val CrimsonAlert = Color(0xFFD65A5A)

    // Physical material palettes for the 15 handcrafted puzzle pages
    val SlateDark = Color(0xFF222831)
    val SlateTile = Color(0xFF313A46)
    val StoneCarved = Color(0xFF2B2926)
    val StoneLight = Color(0xFF47433D)
    val OceanDeep = Color(0xFF1A2B36)
    val OceanChart = Color(0xFF233A47)
    val ParchmentDark = Color(0xFF2D2720)
    val ParchmentLight = Color(0xFFE8DCC4)
    val ParchmentInk = Color(0xFF2D251C)
    val CourtyardDust = Color(0xFF3A3631)
    val CourtyardStone = Color(0xFF56514A)
    val MahoganyDark = Color(0xFF2B1B17)
    val MahoganyWood = Color(0xFF4B2B22)
    val LoomWood = Color(0xFF35281E)
    val LoomIndigo = Color(0xFF3E5C9A)
    val CedarDark = Color(0xFF2E1F18)
    val CedarSlat = Color(0xFF8C5A3B)
    val ConservatoryGlass = Color(0xFF1F2B28)
    val HedgeNight = Color(0xFF16221C)
    val HedgeWall = Color(0xFF294234)
    val CurioWalnut = Color(0xFF2A201B)
    val AstrolabeVoid = Color(0xFF151924)
}

private val UnverifiedDarkScheme = darkColorScheme(
    primary = UnverifiedPalette.Alabaster,
    onPrimary = UnverifiedPalette.CanvasCharcoal,
    secondary = UnverifiedPalette.Brass,
    onSecondary = UnverifiedPalette.DeepCharcoal,
    background = UnverifiedPalette.CanvasCharcoal,
    onBackground = UnverifiedPalette.Alabaster,
    surface = UnverifiedPalette.SurfaceElevated,
    onSurface = UnverifiedPalette.Alabaster,
    outline = UnverifiedPalette.Hairline
)

private val UnverifiedTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        letterSpacing = 0.4.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun UnverifiedTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = UnverifiedDarkScheme,
        typography = UnverifiedTypography,
        content = content
    )
}
