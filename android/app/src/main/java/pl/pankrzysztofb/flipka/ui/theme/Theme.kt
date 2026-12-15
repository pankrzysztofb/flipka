package pl.pankrzysztofb.flipka.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object FlipkaColors {
    val BgBase = Color(0xFF0B1120)
    val BgElevated = Color(0xFF131C31)
    val BgCard = Color(0xFF172239)
    val BgCardHighlight = Color(0xFF1D2B47)
    val BgInput = Color(0xFF0E1628)
    val Border = Color(0x2994A3B8)
    val BorderStrong = Color(0x4794A3B8)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val Muted = Color(0xFF94A3B8)
    val MutedDim = Color(0xFF64748B)

    val Accent = Color(0xFFEAB308)
    val AccentBright = Color(0xFFFACC15)
    val AccentSoft = Color(0xFFFEF08A)
    val AccentBg = Color(0x24EAB308)
    val AccentBorder = Color(0x57FACC15)

    val Emerald = Color(0xFF10B981)
    val EmeraldSoft = Color(0xFF6EE7B7)
    val EmeraldBg = Color(0x2610B981)
    val EmeraldBorder = Color(0x5734D399)

    val SkySoft = Color(0xFFBAE6FD)
    val SkyBg = Color(0x2438BDF8)
    val SkyBorder = Color(0x5238BDF8)

    val Rose = Color(0xFFE11D48)
    val RoseSoft = Color(0xFFFDA4AF)
    val RoseBg = Color(0x24F43F5E)
    val RoseBorder = Color(0x57FB7185)
}

private val FlipkaDarkColorScheme = darkColorScheme(
    primary = FlipkaColors.Accent,
    onPrimary = Color(0xFF1A1400),
    primaryContainer = Color(0xFF3A2E07),
    onPrimaryContainer = FlipkaColors.AccentSoft,
    secondary = FlipkaColors.Emerald,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = Color(0xFF0A3327),
    onSecondaryContainer = FlipkaColors.EmeraldSoft,
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF082F49),
    tertiaryContainer = Color(0xFF0C3147),
    onTertiaryContainer = FlipkaColors.SkySoft,
    error = FlipkaColors.Rose,
    onError = Color.White,
    errorContainer = Color(0xFF421020),
    onErrorContainer = FlipkaColors.RoseSoft,
    background = FlipkaColors.BgBase,
    onBackground = FlipkaColors.TextPrimary,
    surface = FlipkaColors.BgElevated,
    onSurface = FlipkaColors.TextPrimary,
    surfaceVariant = FlipkaColors.BgCard,
    onSurfaceVariant = FlipkaColors.TextSecondary,
    outline = FlipkaColors.BorderStrong,
    outlineVariant = FlipkaColors.Border
)

private val FlipkaTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun FlipkaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FlipkaDarkColorScheme,
        typography = FlipkaTypography,
        content = content
    )
}
