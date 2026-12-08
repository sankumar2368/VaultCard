package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.domain.ThemeMode

// 1. Obsidian Gold (Signature Dark — Maximum High-Contrast White/Gold Typography)
private val ObsidianGoldScheme = darkColorScheme(
    primary = Color(0xFFF0CB69),
    onPrimary = Color(0xFF0A0F18),
    primaryContainer = Color(0xFF332912),
    onPrimaryContainer = Color(0xFFFFF0C2),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF031E17),
    secondaryContainer = Color(0xFF0F352E),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFF93C5FD),
    onTertiary = Color(0xFF061A36),
    tertiaryContainer = Color(0xFF152E52),
    onTertiaryContainer = Color(0xFFDBEAFE),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceTint = Color(0xFFF0CB69),
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = Color(0xFF0F172A),
    surfaceDim = Color(0xFF090D14),
    surfaceBright = Color(0xFF283652),
    surfaceContainerLowest = Color(0xFF06090F),
    surfaceContainerLow = Color(0xFF0D131F),
    surfaceContainer = Color(0xFF131B2B),
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2A3956),
    outline = DarkOutline,
    outlineVariant = Color(0xFF26344D),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1F0303),
    errorContainer = Color(0xFF4A1215),
    onErrorContainer = Color(0xFFFFE4E6)
)

// 2. Emerald Reserve (Private-Bank Dark Green & Crisp Mint/Ivory Typography)
private val EmeraldReserveScheme = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF032012),
    primaryContainer = Color(0xFF0D3B2A),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFFF3D078),
    onSecondary = Color(0xFF1F1604),
    secondaryContainer = Color(0xFF3B2E12),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFF67E8F9),
    onTertiary = Color(0xFF042229),
    tertiaryContainer = Color(0xFF0E3944),
    onTertiaryContainer = Color(0xFFCFFAFE),
    background = Color(0xFF05120F),
    onBackground = Color(0xFFF2FDF9),
    surface = Color(0xFF0A1D18),
    onSurface = Color(0xFFF2FDF9),
    surfaceVariant = Color(0xFF13332B),
    onSurfaceVariant = Color(0xFFCBE8DF),
    surfaceTint = Color(0xFF4ADE80),
    inverseSurface = Color(0xFFECFDF5),
    inverseOnSurface = Color(0xFF06241C),
    surfaceDim = Color(0xFF05120F),
    surfaceBright = Color(0xFF1E4A3E),
    surfaceContainerLowest = Color(0xFF030C0A),
    surfaceContainerLow = Color(0xFF081713),
    surfaceContainer = Color(0xFF0E241E),
    surfaceContainerHigh = Color(0xFF16382F),
    surfaceContainerHighest = Color(0xFF1F4B3F),
    outline = Color(0xFF2E6B5B),
    outlineVariant = Color(0xFF1B4237),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1F0303),
    errorContainer = Color(0xFF4A1215),
    onErrorContainer = Color(0xFFFFE4E6)
)

// 3. Royal Amethyst (Velvet Plum & High-Contrast Lavender/Gold Typography)
private val RoyalAmethystScheme = darkColorScheme(
    primary = Color(0xFFD8B4FE),
    onPrimary = Color(0xFF1E0738),
    primaryContainer = Color(0xFF3B1863),
    onPrimaryContainer = Color(0xFFF5EBFF),
    secondary = Color(0xFFF3D078),
    onSecondary = Color(0xFF1E1504),
    secondaryContainer = Color(0xFF3B2C12),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFFF472B6),
    onTertiary = Color(0xFF2B0619),
    tertiaryContainer = Color(0xFF4D1231),
    onTertiaryContainer = Color(0xFFFCE7F3),
    background = Color(0xFF0D0716),
    onBackground = Color(0xFFFAF6FF),
    surface = Color(0xFF160D26),
    onSurface = Color(0xFFFAF6FF),
    surfaceVariant = Color(0xFF26183F),
    onSurfaceVariant = Color(0xFFE0D2F5),
    surfaceTint = Color(0xFFD8B4FE),
    inverseSurface = Color(0xFFF8F4FF),
    inverseOnSurface = Color(0xFF1B0E2E),
    surfaceDim = Color(0xFF0D0716),
    surfaceBright = Color(0xFF38235C),
    surfaceContainerLowest = Color(0xFF08040E),
    surfaceContainerLow = Color(0xFF120A1F),
    surfaceContainer = Color(0xFF1B102E),
    surfaceContainerHigh = Color(0xFF281944),
    surfaceContainerHighest = Color(0xFF352259),
    outline = Color(0xFF5A3E85),
    outlineVariant = Color(0xFF33214F),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1F0303),
    errorContainer = Color(0xFF4A1215),
    onErrorContainer = Color(0xFFFFE4E6)
)

// 4. Midnight Sapphire (Deep Navy Vault & Crisp Ice-White Typography)
private val MidnightSapphireScheme = darkColorScheme(
    primary = Color(0xFF7DD3FC),
    onPrimary = Color(0xFF04192E),
    primaryContainer = Color(0xFF10315C),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFFF3D078),
    onSecondary = Color(0xFF1E1504),
    secondaryContainer = Color(0xFF382A10),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF032016),
    tertiaryContainer = Color(0xFF0B3B2B),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = Color(0xFF050C1A),
    onBackground = Color(0xFFF5F9FF),
    surface = Color(0xFF0B172E),
    onSurface = Color(0xFFF5F9FF),
    surfaceVariant = Color(0xFF16294D),
    onSurfaceVariant = Color(0xFFD0E0F7),
    surfaceTint = Color(0xFF7DD3FC),
    inverseSurface = Color(0xFFF0F6FF),
    inverseOnSurface = Color(0xFF0A172E),
    surfaceDim = Color(0xFF050C1A),
    surfaceBright = Color(0xFF223E70),
    surfaceContainerLowest = Color(0xFF030812),
    surfaceContainerLow = Color(0xFF081224),
    surfaceContainer = Color(0xFF0F1E3B),
    surfaceContainerHigh = Color(0xFF182D54),
    surfaceContainerHighest = Color(0xFF223D6E),
    outline = Color(0xFF385A94),
    outlineVariant = Color(0xFF1F365E),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1F0303),
    errorContainer = Color(0xFF4A1215),
    onErrorContainer = Color(0xFFFFE4E6)
)

// 5. Crimson Sovereign (Burgundy Treasury & Rose-Champagne High-Contrast Typography)
private val CrimsonSovereignScheme = darkColorScheme(
    primary = Color(0xFFFDA4AF),
    onPrimary = Color(0xFF2B050C),
    primaryContainer = Color(0xFF541321),
    onPrimaryContainer = Color(0xFFFFE4E6),
    secondary = Color(0xFFF3D078),
    onSecondary = Color(0xFF1E1504),
    secondaryContainer = Color(0xFF3B2B10),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF241602),
    tertiaryContainer = Color(0xFF452C07),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF120509),
    onBackground = Color(0xFFFFF5F6),
    surface = Color(0xFF1F0A11),
    onSurface = Color(0xFFFFF5F6),
    surfaceVariant = Color(0xFF36131F),
    onSurfaceVariant = Color(0xFFF5D0D8),
    surfaceTint = Color(0xFFFDA4AF),
    inverseSurface = Color(0xFFFFF1F2),
    inverseOnSurface = Color(0xFF260A11),
    surfaceDim = Color(0xFF120509),
    surfaceBright = Color(0xFF521D2E),
    surfaceContainerLowest = Color(0xFF0B0305),
    surfaceContainerLow = Color(0xFF17070C),
    surfaceContainer = Color(0xFF260D16),
    surfaceContainerHigh = Color(0xFF381421),
    surfaceContainerHighest = Color(0xFF4A1B2C),
    outline = Color(0xFF783046),
    outlineVariant = Color(0xFF451927),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF2B060D),
    errorContainer = Color(0xFF5C141B),
    onErrorContainer = Color(0xFFFFE4E6)
)

// 6. Ivory Bond Paper (Warm Notary Parchment & Deep Archival Espresso Ink Typography)
private val IvoryBondPaperScheme = lightColorScheme(
    primary = Color(0xFF6B3E07),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF3DFB8),
    onPrimaryContainer = Color(0xFF241400),
    secondary = Color(0xFF0A5C52),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC8EFEA),
    onSecondaryContainer = Color(0xFF022622),
    tertiary = Color(0xFF7D1524),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFAD8DC),
    onTertiaryContainer = Color(0xFF2E040A),
    background = Color(0xFFFBF7EE),
    onBackground = Color(0xFF14100A),
    surface = Color(0xFFFFFDF8),
    onSurface = Color(0xFF14100A),
    surfaceVariant = Color(0xFFEDE2CC),
    onSurfaceVariant = Color(0xFF2E2416),
    surfaceTint = Color(0xFF6B3E07),
    inverseSurface = Color(0xFF261F15),
    inverseOnSurface = Color(0xFFFBF7EE),
    surfaceDim = Color(0xFFE6D9C0),
    surfaceBright = Color(0xFFFFFDF8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F1E3),
    surfaceContainer = Color(0xFFF2E9D6),
    surfaceContainerHigh = Color(0xFFEADEC6),
    surfaceContainerHighest = Color(0xFFE2D3B5),
    outline = Color(0xFF8C7A5B),
    outlineVariant = Color(0xFFCBBBA0),
    error = Color(0xFFA61414),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCDAD7),
    onErrorContainer = Color(0xFF3B0404)
)

// 7. Alabaster Platinum (Crisp Light & Deep Sovereign Navy Ink Typography)
private val AlabasterPlatinumScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF061530),
    secondary = Color(0xFF065F46),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF022C22),
    tertiary = Color(0xFF7C4D0B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF291802),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceTint = NavyPrimary,
    inverseSurface = Color(0xFF0F172A),
    inverseOnSurface = Color(0xFFF8FAFC),
    surfaceDim = Color(0xFFDADEE8),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5FB),
    surfaceContainer = Color(0xFFEAEFF8),
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD2DCEC),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFB91C1C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF450A0A)
)

@Composable
fun VaultCardTheme(
    themeMode: ThemeMode = ThemeMode.OBSIDIAN_GOLD,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val colorScheme: ColorScheme = when (themeMode) {
        ThemeMode.OBSIDIAN_GOLD -> ObsidianGoldScheme
        ThemeMode.EMERALD_RESERVE -> EmeraldReserveScheme
        ThemeMode.ROYAL_AMETHYST -> RoyalAmethystScheme
        ThemeMode.MIDNIGHT_SAPPHIRE -> MidnightSapphireScheme
        ThemeMode.CRIMSON_SOVEREIGN -> CrimsonSovereignScheme
        ThemeMode.IVORY_BOND_PAPER -> IvoryBondPaperScheme
        ThemeMode.ALABASTER_PLATINUM -> AlabasterPlatinumScheme
        ThemeMode.SYSTEM -> if (systemDark) ObsidianGoldScheme else IvoryBondPaperScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VaultTypography,
        content = content
    )
}
