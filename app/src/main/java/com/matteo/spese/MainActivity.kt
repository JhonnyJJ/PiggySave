package com.matteo.spese

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matteo.spese.ui.AppSpese
import com.matteo.spese.ui.ImpostazioniViewModel
import com.matteo.spese.ui.theme.SpeseTheme

/**
 * L'unica Activity dell'app. In Compose non serve una Activity per schermata:
 * le schermate sono funzioni @Composable e la navigazione avviene dentro Compose
 * (vedi AppSpese).
 */
class MainActivity : ComponentActivity() {

    // Vive qui e non dentro setContent perche' il tema serve prima di sapere
    // quale schermata verra' disegnata.
    private val impostazioni: ImpostazioniViewModel by viewModels {
        ImpostazioniViewModel.Factory
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Fa disegnare l'app anche sotto la status bar e la barra di
        // navigazione, come si aspettano le app moderne. Scaffold gestisce poi
        // i margini.
        enableEdgeToEdge()

        setContent {
            val tema by impostazioni.tema.collectAsStateWithLifecycle()

            // Finche' e' null il tema non e' ancora stato letto dal disco: non
            // disegniamo, invece di indovinarne uno a caso.
            tema?.let { scelto ->
                SpeseTheme(tema = scelto) {
                    AppSpese(tema = scelto, onTema = impostazioni::impostaTema)
                }
            }
        }
    }
}
