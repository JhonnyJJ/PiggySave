package com.matteo.spese

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matteo.spese.ui.AppSpese
import com.matteo.spese.ui.AvvioViewModel
import com.matteo.spese.ui.ImpostazioniViewModel
import com.matteo.spese.ui.theme.SpeseTheme
import com.matteo.spese.ui.theme.vuoleScuro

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

    private val avvioApp: AvvioViewModel by viewModels { AvvioViewModel.Factory }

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

        // Le ricorrenze scadute diventano operazioni vere qui, all'apertura, e
        // il saldo iniziale delle versioni vecchie passa al conto principale.
        // Non trattiene la schermata d'avvio: se una scadenza compare mezzo
        // secondo dopo, la lista si aggiorna da sola perche' viene da Room.
        avvioApp.lavoraAllAvvio()

        setContent {
            val tema by impostazioni.tema.collectAsStateWithLifecycle()
            val saldoIniziale by impostazioni.saldoIniziale.collectAsStateWithLifecycle()

            // Finche' e' null non disegniamo niente, e la schermata d'avvio qui
            // sopra resta a coprire la finestra vuota.
            tema?.let { scelto ->
                val scuro = scelto.vuoleScuro()

                // Le icone della status bar (orologio, batteria, wi-fi) non le
                // disegna Compose: le disegna il sistema, sopra la nostra app.
                // enableEdgeToEdge() senza argomenti sceglie se farle chiare o
                // scure guardando la modalita' notte DEL TELEFONO, che fino a
                // ieri coincideva sempre col tema dell'app. Da quando l'utente
                // puo' forzare chiaro o scuro le due cose divergono, e il
                // risultato e' un orologio bianco su fondo bianco: visto
                // davvero, e invisibile in ogni test automatico.
                //
                // Il lambda finale di SystemBarStyle.auto e' proprio il gancio
                // per rispondere "scuro?" a modo nostro.
                LaunchedEffect(scuro) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT
                        ) { scuro },
                        navigationBarStyle = SystemBarStyle.auto(
                            SCRIM_CHIARO,
                            SCRIM_SCURO
                        ) { scuro }
                    )
                }

                SpeseTheme(tema = scelto) {
                    AppSpese(
                        tema = scelto,
                        onTema = impostazioni::impostaTema,
                        saldoIniziale = saldoIniziale,
                        onSaldoIniziale = impostazioni::impostaSaldoIniziale
                    )
                }
            }
        }
    }
}

/**
 * Le veline dietro la barra di navigazione a tre tasti.
 *
 * Sono gli unici colori scritti a mano fuori dal tema, e sono i valori che usa
 * enableEdgeToEdge() di suo: servono su Android 8-9, dove i tasti di sistema non
 * possono diventare scuri e senza un fondo semitrasparente sparirebbero sopra il
 * contenuto. Non sono colori dell'app, sono colori di una superficie che
 * disegna il sistema: MaterialTheme.colorScheme non c'entra e non arriva li'.
 */
private val SCRIM_CHIARO = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val SCRIM_SCURO = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
