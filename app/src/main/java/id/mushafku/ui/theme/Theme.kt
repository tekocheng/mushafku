package id.mushafku.ui.theme

import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mushafku.R
import id.mushafku.data.ThemeMode

data class ExtraColors(
    val warningContainer: Color,
    val onWarningContainer: Color,
    val divider: Color,
)

private val LightExtra = ExtraColors(
    warningContainer = Color(0xFFFBF0D9),
    onWarningContainer = Color(0xFF7A4E00),
    divider = Color(0xFFDEDAD0),
)

private val DarkExtra = ExtraColors(
    warningContainer = Color(0xFF332710),
    onWarningContainer = Color(0xFFF0C674),
    divider = Color(0xFF2C342E),
)

val LocalExtraColors = staticCompositionLocalOf { LightExtra }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF1F5E4B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2EFEA),
    onPrimaryContainer = Color(0xFF123C2F),
    secondaryContainer = Color(0xFFD6E7E0),
    onSecondaryContainer = Color(0xFF0F3529),
    background = Color(0xFFF4F2EC),
    onBackground = Color(0xFF1C1F1D),
    surface = Color(0xFFF4F2EC),
    onSurface = Color(0xFF1C1F1D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFEDE6),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE8E5DC),
    surfaceContainerHighest = Color(0xFFE0DDD3),
    surfaceVariant = Color(0xFFEAE7DF),
    onSurfaceVariant = Color(0xFF535854),
    outline = Color(0xFF737067),
    outlineVariant = Color(0xFFDEDAD0),
    error = Color(0xFF9E2A2B),
    onError = Color(0xFFFFFFFF),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF76C1A6),
    onPrimary = Color(0xFF0E2D23),
    primaryContainer = Color(0xFF1B3B30),
    onPrimaryContainer = Color(0xFFCDEBE0),
    secondaryContainer = Color(0xFF1E4034),
    onSecondaryContainer = Color(0xFFCDEBE0),
    background = Color(0xFF121513),
    onBackground = Color(0xFFECEFEA),
    surface = Color(0xFF121513),
    onSurface = Color(0xFFECEFEA),
    surfaceContainerLowest = Color(0xFF0E110F),
    surfaceContainerLow = Color(0xFF181C19),
    surfaceContainer = Color(0xFF1E2320),
    surfaceContainerHigh = Color(0xFF252B27),
    surfaceContainerHighest = Color(0xFF2D342F),
    surfaceVariant = Color(0xFF232925),
    onSurfaceVariant = Color(0xFFADB5AE),
    outline = Color(0xFF7A827C),
    outlineVariant = Color(0xFF2C342E),
    error = Color(0xFFF0908E),
    onError = Color(0xFF3D0B0C),
)

val AmiriFontFamily = FontFamily(Font(R.font.amiri_regular, FontWeight.Normal))

private val MushafkuTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

private val MushafkuShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
)

@Composable
fun MushafkuTheme(
    mode: ThemeMode,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val useMonet = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme = when {
        useMonet && dark -> dynamicDarkColorScheme(context)
        useMonet -> dynamicLightColorScheme(context)
        dark -> DarkScheme
        else -> LightScheme
    }
    val baseExtra = if (dark) DarkExtra else LightExtra
    val extra = if (useMonet) baseExtra.copy(divider = scheme.outlineVariant) else baseExtra
    SideEffect {
        val activity = context as? ComponentActivity ?: return@SideEffect
        val barStyle = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        activity.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
    }
    CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MushafkuTypography,
            shapes = MushafkuShapes,
            content = content,
        )
    }
}
