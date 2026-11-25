package de.florian500.familyinfo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val GrafanaDark = darkColorScheme(
    primary = Accent,
    background = AppBackground,
    surface = PanelBackground,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    secondary = TextSecondary,
)

@Composable
fun FamilyInfoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GrafanaDark,
        typography = InterTypography,
        content = content,
    )
}
