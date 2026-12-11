package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.data.BUILT_IN_THEME_PRESETS
import com.example.data.CustomThemePreset
import java.util.Calendar

enum class CircadianPhase(
    val label: String,
    val description: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long,
    val forceOledDark: Boolean = false
) {
    MORNING(
        label = "Morning Energize",
        description = "05:00 – 12:00 • Cool energizing sky & cyan tones",
        primaryHex = 0xFF38BDF8L,
        secondaryHex = 0xFF22D3EEL,
        tertiaryHex = 0xFF34D399L
    ),
    AFTERNOON(
        label = "Afternoon Focus",
        description = "12:00 – 18:00 • Crisp balanced neutral focus tones",
        primaryHex = 0xFF2DD4BFL,
        secondaryHex = 0xFF60A5FAL,
        tertiaryHex = 0xFF34D399L
    ),
    EVENING_WARM(
        label = "Evening Low-Blue Amber",
        description = "18:00 – 22:00 • Warm amber tones after 6 PM No-Screen Hour",
        primaryHex = 0xFFF59E0BL,
        secondaryHex = 0xFFFB923CL,
        tertiaryHex = 0xFFFBBF24L
    ),
    NIGHT_OLED(
        label = "Night OLED Wind-Down",
        description = "22:00 – 05:00 • Ultra-dim OLED night palette before 11 PM Bedtime",
        primaryHex = 0xFF818CF8L,
        secondaryHex = 0xFFF59E0BL,
        tertiaryHex = 0xFF6366F1L,
        forceOledDark = true
    )
}

fun resolveCircadianPhase(nowMillis: Long = System.currentTimeMillis()): CircadianPhase {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    return when {
        hour in 5..11 -> CircadianPhase.MORNING
        hour in 12..17 -> CircadianPhase.AFTERNOON
        hour in 18..21 -> CircadianPhase.EVENING_WARM
        else -> CircadianPhase.NIGHT_OLED
    }
}

@Immutable
data class AspectExtraColors(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassBorder: Color,
    val activeGlowBorder: Color,
    val activeGlowFill: Color,
    val mutedText: Color,
    val cyanAccent: Color,
    val amberAccent: Color,
    val emeraldAccent: Color,
    val roseAccent: Color,
    val barSurface: Color,
    val barBorder: Color,
    val inputSurface: Color
)

private val DefaultDarkExtraColors = AspectExtraColors(
    isDark = true,
    glassSurface = Slate900.copy(alpha = 0.78f),
    glassBorder = Color(0xFF38BDF8).copy(alpha = 0.22f),
    activeGlowBorder = Cyan400.copy(alpha = 0.85f),
    activeGlowFill = Cyan500.copy(alpha = 0.12f),
    mutedText = Slate400,
    cyanAccent = Cyan400,
    amberAccent = Amber400,
    emeraldAccent = Emerald400,
    roseAccent = Rose400,
    barSurface = Slate950.copy(alpha = 0.88f),
    barBorder = Slate800.copy(alpha = 0.85f),
    inputSurface = Slate950.copy(alpha = 0.65f)
)

val LocalAspectColors = staticCompositionLocalOf { DefaultDarkExtraColors }

private fun darkenForLightMode(color: Color): Color =
    lerp(color, Slate950, 0.28f)

private fun buildDarkExtras(preset: CustomThemePreset, ultraOled: Boolean = false): AspectExtraColors {
    val primary = Color(preset.primaryHex)
    val secondary = Color(preset.secondaryHex)
    val tertiary = Color(preset.tertiaryHex)
    val alpha = preset.cardAlpha.coerceIn(0.50f, 0.94f)
    val baseGlass = if (ultraOled) Color(0xFF05070D) else Slate900
    val baseBar = if (ultraOled) Color(0xFF020408) else Slate950
    return AspectExtraColors(
        isDark = true,
        glassSurface = lerp(baseGlass, primary, if (ultraOled) 0.03f else 0.05f).copy(alpha = if (ultraOled) 0.92f else alpha),
        glassBorder = primary.copy(alpha = if (ultraOled) 0.22f else 0.28f),
        activeGlowBorder = primary.copy(alpha = 0.88f),
        activeGlowFill = primary.copy(alpha = 0.14f),
        mutedText = Slate400,
        cyanAccent = primary,
        amberAccent = secondary,
        emeraldAccent = tertiary,
        roseAccent = Rose400,
        barSurface = baseBar.copy(alpha = (alpha + 0.10f).coerceAtMost(0.96f)),
        barBorder = primary.copy(alpha = 0.22f),
        inputSurface = baseBar.copy(alpha = (alpha - 0.10f).coerceAtLeast(0.45f))
    )
}

private fun buildLightExtras(preset: CustomThemePreset): AspectExtraColors {
    val primary = darkenForLightMode(Color(preset.primaryHex))
    val secondary = darkenForLightMode(Color(preset.secondaryHex))
    val tertiary = darkenForLightMode(Color(preset.tertiaryHex))
    val alpha = (preset.cardAlpha + 0.12f).coerceIn(0.76f, 0.96f)
    return AspectExtraColors(
        isDark = false,
        glassSurface = PureWhite.copy(alpha = alpha),
        glassBorder = primary.copy(alpha = 0.24f),
        activeGlowBorder = primary,
        activeGlowFill = lerp(PureWhite, primary, 0.08f).copy(alpha = 0.94f),
        mutedText = Color(0xFF475569),
        cyanAccent = primary,
        amberAccent = secondary,
        emeraldAccent = tertiary,
        roseAccent = Color(0xFFE11D48),
        barSurface = PureWhite.copy(alpha = 0.94f),
        barBorder = primary.copy(alpha = 0.18f),
        inputSurface = Color(0xFFF8FAFC)
    )
}

private fun buildDarkColorScheme(preset: CustomThemePreset, ultraOled: Boolean = false) = darkColorScheme(
    primary = Color(preset.primaryHex),
    onPrimary = Slate950,
    primaryContainer = Color(preset.primaryHex).copy(alpha = 0.22f),
    onPrimaryContainer = lerp(Color(preset.primaryHex), PureWhite, 0.35f),
    secondary = Color(preset.secondaryHex),
    onSecondary = Slate950,
    secondaryContainer = Color(preset.secondaryHex).copy(alpha = 0.20f),
    onSecondaryContainer = lerp(Color(preset.secondaryHex), PureWhite, 0.35f),
    tertiary = Color(preset.tertiaryHex),
    onTertiary = Slate950,
    background = if (ultraOled) Color(0xFF000000) else Slate950,
    onBackground = Slate100,
    surface = if (ultraOled) Color(0xFF06080F) else Slate900,
    onSurface = Slate100,
    surfaceVariant = if (ultraOled) Color(0xFF0F172A) else Slate800,
    onSurfaceVariant = Slate300,
    outline = Slate700,
    error = Rose400,
    onError = Slate950
)

private fun buildLightColorScheme(preset: CustomThemePreset) = lightColorScheme(
    primary = darkenForLightMode(Color(preset.primaryHex)),
    onPrimary = PureWhite,
    primaryContainer = lerp(PureWhite, Color(preset.primaryHex), 0.15f),
    onPrimaryContainer = darkenForLightMode(Color(preset.primaryHex)),
    secondary = darkenForLightMode(Color(preset.secondaryHex)),
    onSecondary = PureWhite,
    secondaryContainer = lerp(PureWhite, Color(preset.secondaryHex), 0.18f),
    onSecondaryContainer = darkenForLightMode(Color(preset.secondaryHex)),
    tertiary = darkenForLightMode(Color(preset.tertiaryHex)),
    onTertiary = PureWhite,
    background = Slate100,
    onBackground = Slate900,
    surface = PureWhite,
    onSurface = Slate900,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF334155),
    outline = Slate300,
    error = Color(0xFFE11D48),
    onError = PureWhite
)

@Composable
fun AspectTrackerTheme(
    darkTheme: Boolean = true,
    themePreset: CustomThemePreset = BUILT_IN_THEME_PRESETS.first(),
    circadianAutoTheme: Boolean = false,
    clockMillis: Long = System.currentTimeMillis(),
    content: @Composable () -> Unit
) {
    val phase = if (circadianAutoTheme) resolveCircadianPhase(clockMillis) else null
    val effectivePreset = if (phase != null) {
        themePreset.copy(
            primaryHex = phase.primaryHex,
            secondaryHex = phase.secondaryHex,
            tertiaryHex = phase.tertiaryHex
        )
    } else {
        themePreset
    }
    val effectiveDark = if (phase?.forceOledDark == true) true else darkTheme
    val ultraOled = phase?.forceOledDark == true

    val colorScheme = if (effectiveDark) {
        buildDarkColorScheme(effectivePreset, ultraOled = ultraOled)
    } else {
        buildLightColorScheme(effectivePreset)
    }
    val extras = if (effectiveDark) {
        buildDarkExtras(effectivePreset, ultraOled = ultraOled)
    } else {
        buildLightExtras(effectivePreset)
    }

    CompositionLocalProvider(LocalAspectColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AspectTypography,
            content = content
        )
    }
}
