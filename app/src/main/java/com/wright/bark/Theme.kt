package com.wright.bark

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// MIT License — Copyright (c) 2018 Feng (Finb/Bark). UI ported from the iOS original.
//
// Font: Inter is the intended Latin/digit face. No font binary is bundled (no
// unverified downloads); BarkFontFamily falls back to the system sans-serif,
// and CJK always falls back to the system default. To enable real Inter later,
// drop inter_regular/medium/bold into res/font and build a FontFamily from them
// here — every Text in the app already goes through the theme typography /
// explicit sizes, so no call-site changes would be needed.
val BarkFontFamily: FontFamily = FontFamily.SansSerif

data class BarkColors(
    val background: Color, val card: Color, val blue: Color, val blueDarken1: Color,
    val text: Color, val secondary: Color, val greyBase: Color, val dividerLight: Color,
    val codePanel: Color, val button: Color, val border: Color, val divider: Color,
    val accentBlue: Color, val accentTeal: Color, val accentOrange: Color,
    val command: Color, val flag: Color, val string: Color, val tabSelectedBg: Color,
    val greenBg: Color, val green: Color, val orangeBg: Color, val orange: Color,
    val greyDarken2: Color, val greyDarken3: Color, val greyLighten5: Color,
    val switchGreen: Color,
    // UIKit system colors used by the iOS-behaviour components (Ios.kt).
    val highlight: Color, val alertBg: Color, val alertSeparator: Color,
    val systemRed: Color, val systemBlue: Color,
    /** UITabBar unselected item (systemGray). */
    val tabUnselected: Color
)

// Exact values from Finb/Bark Bark/Assets.xcassets/Colors (v3 spec table).
private fun light() = BarkColors(
    Color(0xFFF5F5F5), Color(0xFFFFFFFF), Color(0xFF2196F3), Color(0xFF1E88E5),
    Color(0xFF212121), Color(0xFF757575), Color(0xFF9E9E9E), Color(0xFFEEEEEE),
    Color(0xFFF1F3F6), Color(0xFFF7F8FA), Color(0xFFD6DAE1), Color(0xFFD9DDE3),
    Color(0xFFD6EAFF), Color(0xFFDEF2F6), Color(0xFFFFEED6),
    Color(0xFF8250DF), Color(0xFFCF222E), Color(0xFF0A3069), Color(0xFFE8EAEE),
    Color(0xFF34C759).copy(alpha = 0.12f), Color(0xFF34C759), Color(0xFFFFEED6), Color(0xFFEF7D1A),
    Color(0xFF616161), Color(0xFF424242), Color(0xFFFAFAFA),
    Color(0xFF34C759),
    Color(0xFFD1D1D6), Color(0xFFF2F2F2), Color(0x4A3C3C43), Color(0xFFFF3B30), Color(0xFF007AFF),
    Color(0xFF8E8E93)
)
private fun dark() = BarkColors(
    Color(0xFF000000), Color(0xFF161616), Color(0xFF2196F3), Color(0xFF42A5F5),
    Color(0xFFF5F5F5), Color(0xFFBDBDBD), Color(0xFF616161), Color(0xFF424242),
    Color(0xFF202226), Color(0xFF1C1F24), Color(0xFF35383E), Color(0xFF30333A),
    Color(0xFF0F345C), Color(0xFF1E444B), Color(0xFF5C3C0F),
    Color(0xFFD2A8FF), Color(0xFFFF7B72), Color(0xFFA5D6FF), Color(0xFF2C2C2E),
    Color(0xFF34C759).copy(alpha = 0.12f), Color(0xFF34C759), Color(0xFF5C3C0F), Color(0xFFFFA040),
    Color(0xFFE0E0E0), Color(0xFFEEEEEE), Color(0xFF1C1C1C),
    Color(0xFF30D158),
    Color(0xFF3A3A3C), Color(0xFF2C2C2E), Color(0x99545458), Color(0xFFFF453A), Color(0xFF0A84FF),
    Color(0xFF8E8E93)
)

val LocalBark = staticCompositionLocalOf<BarkColors> { light() }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BarkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val c = if (darkTheme) dark() else light()
    // Font scale follows the system setting.
    CompositionLocalProvider(
        LocalBark provides c,
        // No Android stretch overscroll glow (iOS-like scrolling feel).
        LocalOverscrollConfiguration provides null
    ) {
        // dynamicColor off, tonal elevation off (surfaceTint transparent):
        // colors must match the spec table exactly.
        MaterialTheme(
            colorScheme = if (darkTheme) darkColorScheme(
                primary = c.blue, background = c.background, surface = c.card,
                onBackground = c.text, onSurface = c.text, surfaceVariant = c.card,
                surfaceTint = Color.Transparent
            ) else lightColorScheme(
                primary = c.blue, background = c.background, surface = c.card,
                onBackground = c.text, onSurface = c.text, surfaceVariant = c.card,
                surfaceTint = Color.Transparent
            ),
            typography = Typography(
                bodyLarge = TextStyle(fontFamily = BarkFontFamily, fontSize = 17.sp, fontWeight = FontWeight.Normal),
                bodyMedium = TextStyle(fontFamily = BarkFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Normal),
                bodySmall = TextStyle(fontFamily = BarkFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Normal)
            ),
            content = content
        )
    }
}
