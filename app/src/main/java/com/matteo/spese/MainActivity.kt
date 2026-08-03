package com.matteo.spese

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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

    // Vive qui e non dentro setContent perche' serve gia' a onCreate, prima che
    // esista una composizione: e' il tema, e va saputo prima di disegnare.
    private val impostazioni: ImpostazioniViewModel by viewModels {
        ImpostazioniViewModel.Factory
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Va installato prima di setContent: da qui in avanti e' lui a decidere
        // quando la schermata d'avvio lascia il posto all'app.
        val avvio = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Il tema scelto sta su file e si legge in modo asincrono: al primo
        // fotogramma non lo conosciamo ancora. Senza questa condizione l'app
        // disegnerebbe subito con un tema qualsiasi e chi ha scelto lo scuro
        // vedrebbe un lampo bianco a ogni avvio.
        //
        // Il rischio speculare e' restare bloccati qui per sempre se il valore
        // non arrivasse mai: per questo Impostazioni.tema intercetta gli errori
        // di lettura ed emette comunque un valore predefinito.
        //
        // Misurato sull'emulatore: DataStore emette il valore dopo ~150 ms,
        // mentre Compose prova a disegnare il primo fotogramma dopo ~775 ms.
        // Quasi sempre il tema e' gia' noto quando serve, quindi questa
        // condizione non trattiene niente: non stiamo scambiando un lampo
        // sgradevole con un avvio piu' lento.
        avvio.setKeepOnScreenCondition { impostazioni.tema.value == null }

        // Fa disegnare l'app anche sotto la status bar e la barra di
        // navigazione, come si aspettano le app moderne. Scaffold gestisce poi
        // i margini.
        enableEdgeToEdge()

        setContent {
            val tema by impostazioni.tema.collectAsStateWithLifecycle()

            // Finche' e' null non disegniamo niente, e la schermata d'avvio qui
            // sopra resta a coprire la finestra vuota.
            tema?.let { scelto ->
                SpeseTheme(tema = scelto) {
                    AppSpese(tema = scelto, onTema = impostazioni::impostaTema)
                }
            }
        }
    }
}
