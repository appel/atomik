package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Immutable
data class SwissClockColors(
    val bezelTop: Color,
    val bezelBottom: Color,
    val bezelInnerRim: Color,
    val dialFace: Color,
    val indexAndHands: Color,
    val secondHandRed: Color,
    val centerPin: Color,
    val handShadow: Color
)

private val DarkSwissClockColors = SwissClockColors(
    bezelTop = SwissBezelTopDark,
    bezelBottom = SwissBezelBottomDark,
    bezelInnerRim = SwissBezelRimDark,
    dialFace = SwissDialFaceDark,
    indexAndHands = SwissDialIndexDark,
    secondHandRed = SwissSecondRedDark,
    centerPin = SwissCenterPinDark,
    handShadow = SwissHandShadowDark
)

private val LightSwissClockColors = SwissClockColors(
    bezelTop = SwissBezelTopLight,
    bezelBottom = SwissBezelBottomLight,
    bezelInnerRim = SwissBezelRimLight,
    dialFace = SwissDialFaceLight,
    indexAndHands = SwissDialIndexLight,
    secondHandRed = SwissSecondRedLight,
    centerPin = SwissCenterPinLight,
    handShadow = SwissHandShadowLight
)

val LocalSwissClockColors = staticCompositionLocalOf { DarkSwissClockColors }

private val DarkObservatoryScheme = darkColorScheme(
    primary = CesiumAmber,
    onPrimary = CesiumAmberDarkInk,
    primaryContainer = CesiumAmberContainer,
    onPrimaryContainer = CesiumAmberOnContainer,
    secondary = TelemetryEmerald,
    onSecondary = TelemetryEmeraldDarkInk,
    secondaryContainer = TelemetryEmeraldContainer,
    onSecondaryContainer = TelemetryEmeraldOnContainer,
    tertiary = ReferenceCyan,
    onTertiary = ReferenceCyanDarkInk,
    background = ObsidianBackground,
    onBackground = LuminousWhite,
    surface = ObsidianSurface,
    onSurface = InstrumentInkLight,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = SilverMuted,
    surfaceContainer = ObsidianSurfaceContainer,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = SignalCoral,
    onError = SignalCoralDarkInk
)

private val LightLaboratoryScheme = lightColorScheme(
    primary = CesiumAmberLight,
    onPrimary = LabPaperSurface,
    primaryContainer = CesiumAmberLightContainer,
    onPrimaryContainer = CesiumAmberLightOnContainer,
    secondary = TelemetryEmeraldLight,
    onSecondary = LabPaperSurface,
    secondaryContainer = TelemetryEmeraldLightContainer,
    onSecondaryContainer = TelemetryEmeraldLightOnContainer,
    tertiary = ReferenceCyanLight,
    onTertiary = LabPaperSurface,
    background = LabPaperBackground,
    onBackground = GraphiteInk,
    surface = LabPaperSurface,
    onSurface = GraphiteInk,
    surfaceVariant = LabPaperSurfaceVariant,
    onSurfaceVariant = GraphiteMuted,
    surfaceContainer = LabPaperSurfaceContainer,
    outline = LabPaperOutline,
    outlineVariant = LabPaperOutlineVariant,
    error = SignalCoralLight,
    onError = LabPaperSurface
)

private fun buildSwissClockColors(
    colorScheme: ColorScheme,
    darkTheme: Boolean,
    dynamicColor: Boolean
): SwissClockColors {
    if (!dynamicColor) {
        return if (darkTheme) DarkSwissClockColors else LightSwissClockColors
    }
    return if (darkTheme) {
        SwissClockColors(
            bezelTop = colorScheme.surfaceVariant,
            bezelBottom = colorScheme.outlineVariant,
            bezelInnerRim = colorScheme.background,
            dialFace = colorScheme.surfaceContainer,
            indexAndHands = colorScheme.onSurface,
            secondHandRed = SwissSecondRedDark,
            centerPin = SwissCenterPinDark,
            handShadow = SwissHandShadowDark
        )
    } else {
        SwissClockColors(
            bezelTop = colorScheme.surfaceVariant,
            bezelBottom = colorScheme.outlineVariant,
            bezelInnerRim = colorScheme.outline,
            dialFace = colorScheme.surface,
            indexAndHands = colorScheme.onSurface,
            secondHandRed = SwissSecondRedLight,
            centerPin = SwissCenterPinLight,
            handShadow = SwissHandShadowLight
        )
    }
}

@Composable
fun AtomicClockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic && darkTheme -> dynamicDarkColorScheme(context)
        useDynamic && !darkTheme -> dynamicLightColorScheme(context)
        darkTheme -> DarkObservatoryScheme
        else -> LightLaboratoryScheme
    }
    val swissColors = buildSwissClockColors(
        colorScheme = colorScheme,
        darkTheme = darkTheme,
        dynamicColor = useDynamic
    )

    CompositionLocalProvider(LocalSwissClockColors provides swissColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AtomicClockTypography,
            content = content
        )
    }
}
