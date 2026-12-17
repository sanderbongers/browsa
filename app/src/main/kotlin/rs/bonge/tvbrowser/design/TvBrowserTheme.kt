package rs.bonge.tvbrowser.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.ShapeDefaults
import androidx.tv.material3.Shapes
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import rs.bonge.tvbrowser.data.IconStore
import rs.bonge.tvbrowser.sites.LocalIcons

// tv-material's components read these slots: a focused button fills with onSurface and writes in inverseOnSurface.
private val Colors =
    darkColorScheme(
        primary = Palette.Accent,
        onPrimary = Palette.OnFocusFill,
        background = Palette.Background,
        onBackground = Palette.TextPrimary,
        surface = Palette.Surface,
        onSurface = Palette.FocusFill,
        surfaceVariant = Palette.SurfaceRaised,
        onSurfaceVariant = Palette.TextSecondary,
        inverseSurface = Palette.FocusFill,
        inverseOnSurface = Palette.OnFocusFill,
        error = Palette.Danger,
        onError = Palette.OnFocusFill,
        border = Palette.Accent,
    )

// Slots the app does not use keep tv-material's sizes but get Inter, so no component falls back to the system font.
private val Typescale =
    Typography().run {
        Typography(
            displayLarge = displayLarge.copy(fontFamily = Inter),
            displayMedium = displayMedium.copy(fontFamily = Inter),
            headlineLarge = headlineLarge.copy(fontFamily = Inter),
            headlineMedium = headlineMedium.copy(fontFamily = Inter),
            titleSmall = titleSmall.copy(fontFamily = Inter),
            displaySmall = Type.Display,
            titleLarge = Type.Title,
            titleMedium = Type.Headline,
            headlineSmall = Type.Headline,
            bodyLarge = Type.Body,
            bodyMedium = Type.Body,
            bodySmall = Type.Caption,
            labelLarge = Type.Callout,
            labelMedium = Type.Callout,
            labelSmall = Type.Caption,
        )
    }

private val Corners =
    Shapes(
        extraSmall = ShapeDefaults.ExtraSmall,
        small = Radius.Tile,
        medium = Radius.Tile,
        large = Radius.Panel,
        extraLarge = CircleShape,
    )

/** The design system of SPEC section 6 on tv-material's theme. The app's own tokens are in this package. */
@Composable
fun TvBrowserTheme(
    icons: IconStore? = null,
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = Colors, typography = Typescale, shapes = Corners) {
        // Text outside a tv-material Surface would otherwise default to black on the dark background.
        CompositionLocalProvider(
            LocalIcons provides icons,
            LocalContentColor provides Palette.TextPrimary,
            LocalTextStyle provides Type.Body,
            content = content,
        )
    }
}
