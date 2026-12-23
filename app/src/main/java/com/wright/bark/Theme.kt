package com.wright.bark

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

data class BarkColors(
    val background: Color, val card: Color, val blue: Color, val blueDarken1: Color,
    val text: Color, val secondary: Color, val greyBase: Color, val dividerLight: Color,
    val codePanel: Color, val button: Color, val border: Color, val divider: Color,
    val accentBlue: Color, val accentTeal: Color, val accentOrange: Color,
    val command: Color, val flag: Color, val string: Color, val tabSelectedBg: Color,
    val greenBg: Color, val green: Color, val orangeBg: Color, val orange: Color
)

private fun light() = BarkColors(
    Color(0xFFF5F5F5), Color(0xFFFFFFFF), Color(0xFF2196F3), Color(0xFF1E88E5),
    Color(0xFF212121), Color(0xFF757575), Color(0xFF9E9E9E), Color(0xFFEEEEEE),
    Color(0xFFF1F3F6), Color(0xFFF7F8FA), Color(0xFFD6DAE1), Color(0xFFD9DDE3),
    Color(0xFFD6EAFF), Color(0xFFDEF2F6), Color(0xFFFFEED6),
    Color(0xFF8250DF), Color(0xFFCF222E), Color(0xFF0A3069), Color(0xFFE8E8E8),
    Color(0xFFE1F3E4), Color(0xFF2E9E4F), Color(0xFFFFEED6), Color(0xFFEF7D1A)
)
private fun dark() = BarkColors(
    Color(0xFF000000), Color(0xFF161616), Color(0xFF2196F3), Color(0xFF42A5F5),
    Color(0xFFF5F5F5), Color(0xFFBDBDBD), Color(0xFF616161), Color(0xFF424242),
    Color(0xFF202226), Color(0xFF1C1F24), Color(0xFF35383E), Color(0xFF30333A),
    Color(0xFF0F345C), Color(0xFF1E444B), Color(0xFF5C3C0F),
    Color(0xFFD2A8FF), Color(0xFFFF7B72), Color(0xFFA5D6FF), Color(0xFF2C2C2C),
    Color(0xFF17351F), Color(0xFF4CC96F), Color(0xFF5C3C0F), Color(0xFFFFA040)
)

val LocalBark = staticCompositionLocalOf<BarkColors> { light() }

@Composable
fun BarkTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val c = if (darkTheme) dark() else light()
    // Fixed fontScale=1: prevents system font enlargement inflating the replica UI (v2 feedback).
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalBark provides c,
        LocalDensity provides Density(density.density, fontScale = 1f)
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) darkColorScheme(
                primary = c.blue, background = c.background, surface = c.card,
                onBackground = c.text, onSurface = c.text, surfaceVariant = c.card
            ) else lightColorScheme(
                primary = c.blue, background = c.background, surface = c.card,
                onBackground = c.text, onSurface = c.text, surfaceVariant = c.card
            ),
            typography = Typography(
                bodyLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal),
                bodyMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
                bodySmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal)
            ),
            content = content
        )
    }
}
