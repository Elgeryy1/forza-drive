package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

val RajdhaniFamily: FontFamily = runCatching {
    FontFamily(
        Font(R.font.rajdhani_bold, FontWeight.Bold),
        Font(R.font.rajdhani_medium, FontWeight.Medium),
    )
}.getOrDefault(FontFamily.Monospace)

val InterFamily: FontFamily = runCatching {
    FontFamily(
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_regular, FontWeight.Normal),
    )
}.getOrDefault(FontFamily.Default)

object ForzaColors {
    val Background = Color(0xFF060B14)
    val Surface = Color(0xFF0D1626)
    val Surface2 = Color(0xFF131F35)
    val SurfaceGlass = Color(0xCC0A0F1E)
    val SurfaceGlassBorder = Color(0x5000E5FF)
    val Primary = Color(0xFF00E5FF)
    val PrimaryDim = Color(0x8000E5FF)
    val PrimaryGlow = Color(0x3000E5FF)
    val NavBlue = Color(0xFF0B84FF)
    val RpmCool = Color(0xFF00E5FF)
    val RpmWarn = Color(0xFFFFD23F)
    val RpmDanger = Color(0xFFFF3B30)
    val Success = Color(0xFF34C759)
    val Error = Color(0xFFFF3B30)
    val Warning = Color(0xFFFFD23F)
    val OnSurface = Color(0xFFFFFFFF)
    val OnSurfaceMuted = Color(0xFFA8B3C2)
    val OnSurfaceDim = Color(0xFF5C6B82)
    val PedalAccel = Color(0xFF34C759)
    val PedalBrake = Color(0xFFFF3B30)
    val SpeedLimitRing = Color(0xFFFF3B30)
    val SpeedLimitBg = Color(0xFFFFFFFF)
    val SpeedLimitText = Color(0xFF060B14)
    val Vignette = Color(0xA0060B14)
}

object ForzaType {
    val SpeedLarge = TextStyle(
        fontFamily = RajdhaniFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 72.sp,
        letterSpacing = (-0.02f).sp,
    )
    val SpeedUnit = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        letterSpacing = 1.5.sp,
        color = ForzaColors.OnSurfaceMuted,
    )
    val NavInstruction = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = ForzaColors.OnSurface,
    )
    val NavDistance = TextStyle(
        fontFamily = RajdhaniFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        letterSpacing = (-0.01f).sp,
        color = ForzaColors.Primary,
    )
    val GearDigit = TextStyle(
        fontFamily = RajdhaniFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        color = ForzaColors.Primary,
    )
    val PedalLabel = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 9.sp,
        letterSpacing = 1.sp,
        color = ForzaColors.OnSurfaceDim,
    )
    val SpeedLimitDigit = TextStyle(
        fontFamily = RajdhaniFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        letterSpacing = (-0.01f).sp,
        color = ForzaColors.SpeedLimitText,
    )
    val StatusLabel = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 0.5.sp,
    )
}

object ForzaShapes {
    val CardRadius = 16.dp
    val PillRadius = 50.dp
    val ChipRadius = 8.dp
    val PanelRadius = 20.dp
}
