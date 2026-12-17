package com.ahmad.esp32alarm.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * MITHAQ ULTRA-SOFT LIQUID GLASS DESIGN SYSTEM (SOOTHING & EYES-FRIENDLY)
 */
object MithaqTokens {

    // ---------------- SOFT ATMOSPHERIC BACKGROUND ----------------
    val BaseBackground = Color(0xFFF4F7FC)
    val SecondaryBackground = Color(0xFFE8EEF8)

    val AmbientBlue = Color(0xFF3B82F6)
    val AmbientIndigo = Color(0xFF6366F1)
    val AmbientPurple = Color(0xFF8B5CF6)
    val AmbientCyan = Color(0xFF06B6D4)
    val AmbientRose = Color(0xFFF43F5E)

    val PrimaryText = Color(0xFF1E293B)
    val SecondaryText = Color(0xFF64748B)
    val MutedText = Color(0xFF94A3B8)

    val Success = Color(0xFF059669)
    val Warning = Color(0xFFD97706)
    val Error = Color(0xFFDC2626)

    val White = Color(0xFFFFFFFF)

    // Glass Material Opacities & Highlights
    val GlassSurfaceHigh = White.copy(alpha = 0.82f)
    val GlassSurfaceMedium = White.copy(alpha = 0.65f)
    val GlassSurfaceLow = White.copy(alpha = 0.45f)

    val SpecularBorderTop = White.copy(alpha = 0.95f)
    val SpecularBorderBottom = Color(0xFFCBD5E1).copy(alpha = 0.30f)

    val PrimaryBlue = Color(0xFF2563EB)
    val SecondaryBlue = Color(0xFF60A5FA)
    val AccentPurple = Color(0xFF8B5CF6)

    val GlassShadowSoft = Color(0xFF0F172A).copy(alpha = 0.04f)
    val GlassShadowMedium = Color(0xFF0F172A).copy(alpha = 0.08f)

    // ---------------- DIMENSIONS ----------------
    val CornerRadiusSmall: Dp = 14.dp
    val CornerRadiusMedium: Dp = 18.dp
    val CornerRadiusLarge: Dp = 24.dp
    val CornerRadiusPill: Dp = 50.dp

    val BorderWidthThin: Dp = 1.2.dp

    val SpacingXS: Dp = 4.dp
    val SpacingS: Dp = 8.dp
    val SpacingM: Dp = 14.dp
    val SpacingL: Dp = 18.dp
    val SpacingXL: Dp = 28.dp

    val ElevationLow: Dp = 2.dp
    val ElevationMedium: Dp = 6.dp

    // ---------------- ANIMATION DURATIONS ----------------
    const val AnimDurationFast = 150
    const val AnimDurationNormal = 250
    const val AnimDurationSlow = 350
}
