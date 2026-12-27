package cloud.gettothe.djfx.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal enum class AppThemeMode {
    DARK,
    LIGHT,
    ;

    fun toggled() = if (this == DARK) LIGHT else DARK

    companion object {
        fun fromStored(value: String?): AppThemeMode = entries.firstOrNull { it.name == value } ?: DARK
    }
}

@Composable
internal fun BeatFluxTheme(
    mode: AppThemeMode,
    content: @Composable () -> Unit,
) {
    val colors = when (mode) {
        AppThemeMode.DARK -> BeatFluxDarkColors
        AppThemeMode.LIGHT -> BeatFluxLightColors
    }
    MaterialTheme(colorScheme = colors, typography = BeatFluxTypography, content = content)
}

@Preview(name = "BeatFlux dark", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun DarkThemePreview() = BeatFluxTheme(AppThemeMode.DARK) {
    ThemePreviewContent()
}

@Preview(name = "BeatFlux light", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun LightThemePreview() = BeatFluxTheme(AppThemeMode.LIGHT) {
    ThemePreviewContent()
}

@Composable
private fun ThemePreviewContent() {
    Surface(color = MaterialTheme.colorScheme.background) {
        Text(
            "BEATFLUX · PERFORMANCE FX",
            modifier = Modifier.padding(24.dp),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}
