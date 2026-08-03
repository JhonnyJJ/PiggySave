package com.matteo.spese.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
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
        colorScheme = if (scuro) schema.aSfondoNero() else schema,
        content = content
    )
}

/**
 * Porta lo sfondo a nero pieno.
 *
 * Su uno schermo OLED un pixel nero e' un pixel SPENTO: non consuma e il nero e'
 * nero davvero, non un grigio molto scuro. Material 3 di suo usa un grigio
 * (#141218 circa) sia nella palette fissa sia nei colori dinamici, che e' la
 * scelta giusta per un LCD ma butta via il vantaggio dell'OLED.
 *
 * Vengono toccati solo `background` e `surface`, cioe' i due grandi campi
 * vuoti. Le superfici dei contenitori (schede, fogli, barre) restano quelle del
 * tema: sono loro a distinguersi dal fondo, e portarle a nero renderebbe
 * invisibile il bordo di ogni scheda.
 *
 * Nota per chi tocchera' questa funzione: `sfondoScuro()` decide guardando la
 * luminanza di `surface`, e con il nero viene 0 — quindi continua a funzionare.
 * Se un domani si scurisse anche il tema chiaro, quel controllo andrebbe rivisto.
 */
private fun ColorScheme.aSfondoNero(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black
)
