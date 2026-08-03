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
import com.matteo.spese.data.TemaScelto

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

/**
 * Traduce la scelta dell'utente nella domanda che serve davvero: disegno scuro?
 *
 * E' l'UNICO punto dell'app che chiama isSystemInDarkTheme(), ed e' corretto
 * solo qui: "com'e' messo il telefono" ha senso mentre si decide il tema, non
 * dopo. Dentro le schermate si usa sfondoScuro(), che guarda la superficie
 * davvero disegnata; da qui in poi le due risposte possono divergere, ed e'
 * proprio quello che succede se l'utente forza il chiaro su un telefono scuro.
 *
 * Sta qui fuori e non dentro SpeseTheme perche' serve anche a MainActivity, che
 * deve dire al sistema di che colore fare le icone della status bar.
 */
@Composable
fun TemaScelto.vuoleScuro(): Boolean = when (this) {
    TemaScelto.SISTEMA -> isSystemInDarkTheme()
    TemaScelto.CHIARO -> false
    TemaScelto.SCURO -> true
}

@Composable
fun SpeseTheme(
    tema: TemaScelto = TemaScelto.SISTEMA,
    // "Material You": da Android 12 in su l'app puo' prendere i colori dallo
    // sfondo scelto dall'utente. Sotto Android 12 si usa la palette qui sopra.
    coloriDinamici: Boolean = true,
    content: @Composable () -> Unit
) {
    val scuro = tema.vuoleScuro()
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
