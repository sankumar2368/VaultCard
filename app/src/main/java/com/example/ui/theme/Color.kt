package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Brand & Security Accents (Dark surface defaults)
val GoldAccent = Color(0xFFE6C260)
val GoldAccentDeep = Color(0xFF7C4D0B)
val EmeraldAccent = Color(0xFF34D399)
val EmeraldDeep = Color(0xFF065F46)
val CrimsonDanger = Color(0xFFFF6B6B)
val CrimsonDangerDeep = Color(0xFF991B1B)
val AmberWarn = Color(0xFFFBBF24)
val AmberWarnDeep = Color(0xFF9A3412)

// Dark Obsidian Palette (High-contrast text & surfaces)
val DarkBackground = Color(0xFF090D14)
val DarkSurface = Color(0xFF101724)
val DarkSurfaceVariant = Color(0xFF1A2438)
val DarkSurfaceHigh = Color(0xFF222F48)
val DarkOnSurface = Color(0xFFF8FAFC)
val DarkOnSurfaceMuted = Color(0xFFD6E0EE)
val DarkOutline = Color(0xFF3B4D6B)

// Light Alabaster Palette (High-contrast ink text & crisp surfaces)
val LightBackground = Color(0xFFF4F6FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE6ECF5)
val LightSurfaceHigh = Color(0xFFDCE5F2)
val LightOnSurface = Color(0xFF0A101D)
val LightOnSurfaceMuted = Color(0xFF1E293B)
val LightOutline = Color(0xFF94A3B8)
val NavyPrimary = Color(0xFF0D254C)

/**
 * True when the active theme's surface is dark (luminance < 0.5).
 * Used to guarantee high-contrast semantic text & badge colors on both Dark and Light themes.
 */
@Composable
@ReadOnlyComposable
fun isVaultDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
@ReadOnlyComposable
fun themeGoldTextColor(): Color = if (isVaultDarkSurface()) Color(0xFFF5D06F) else Color(0xFF7C4D0B)

@Composable
@ReadOnlyComposable
fun themeEmeraldTextColor(): Color = if (isVaultDarkSurface()) Color(0xFF34D399) else Color(0xFF065F46)

@Composable
@ReadOnlyComposable
fun themeAmberTextColor(): Color = if (isVaultDarkSurface()) Color(0xFFFBBF24) else Color(0xFF9A3412)

@Composable
@ReadOnlyComposable
fun themeCrimsonTextColor(): Color = if (isVaultDarkSurface()) Color(0xFFFF6B6B) else Color(0xFF991B1B)

@Composable
@ReadOnlyComposable
fun themeBlueTextColor(): Color = if (isVaultDarkSurface()) Color(0xFF60A5FA) else Color(0xFF1E40AF)

@Composable
@ReadOnlyComposable
fun themePurpleTextColor(): Color = if (isVaultDarkSurface()) Color(0xFFC084FC) else Color(0xFF5B21B6)

@Composable
@ReadOnlyComposable
fun themeCyanTextColor(): Color = if (isVaultDarkSurface()) Color(0xFF38BDF8) else Color(0xFF0369A1)
