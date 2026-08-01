package com.matteo.spese.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val VerdeScuro = Color(0xFF1B5E4A)
private val VerdeChiaro = Color(0xFFA7F2D0)

private val SchemaChiaro = lightColorScheme(
    primary = VerdeScuro,
    onPrimary = Color.White,
    primaryContainer = VerdeChiaro,
    onPrimaryContainer = Color(0xFF002014)
)

private val SchemaScuro = darkColorScheme(
    primary = VerdeChiaro,
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF00513C),
    onPrimaryContainer = VerdeChiaro
)

@Composable
fun SpeseTheme(
    scuro: Boolean = isSystemInDarkTheme(),
    // "Material You": da Android 12 in su l'app puo' prendere i colori dallo
    // sfondo scelto dall'utente. Sotto Android 12 si usa la palette qui sopra.
    coloriDinamici: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val schema = when {
        coloriDinamici && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (scuro) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        scuro -> SchemaScuro
        else -> SchemaChiaro
    }

    MaterialTheme(
        colorScheme = schema,
        content = content
    )
}
