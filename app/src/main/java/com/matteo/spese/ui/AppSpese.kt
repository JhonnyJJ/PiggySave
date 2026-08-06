package com.matteo.spese.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.matteo.spese.R
import com.matteo.spese.data.TemaScelto

/**
 * I nomi delle schermate dentro il pannello.
 *
 * Sono stringhe e non oggetti serializzabili (la navigazione "type-safe" che
 * Navigation offre da qualche versione) perche' qui non si passa nessun
 * argomento fra una schermata e l'altra: il valore di quel meccanismo e'
 * proprio controllare i tipi degli argomenti, e senza argomenti resterebbe solo
 * il suo costo, cioe' il plugin di serializzazione. Il giorno in cui servira'
 * aprire "la categoria numero 3" si cambia.
 */
private const val ROTTA_IMPOSTAZIONI = "impostazioni"
private const val ROTTA_CATEGORIE = "categorie"
private const val ROTTA_RICORRENZE = "ricorrenze"

/** Quanta larghezza prende il pannello. Il resto e' schermata principale scurita. */
private const val LARGHEZZA_PANNELLO = 0.9f

/** Durata dello scorrimento. Abbastanza da vedersi, poco da non farsi aspettare. */
private const val DURATA = 260

/**
 * L'app vera e propria.
 *
 * La schermata principale non se ne va mai: tutto il resto — impostazioni,
 * categorie, ricorrenze — scorre da destra come un pannello che ci si appoggia
 * sopra, e quello che resta scoperto viene scurito.
 *
 * Non e' solo una questione di gusto. Con le schermate impilate una sull'altra
 * si perde di vista da dove si e' partiti; con il pannello la schermata
 * principale resta li' sotto, visibile, e si capisce a colpo d'occhio che quella
 * aperta e' una parentesi da chiudere. Toccare la parte scoperta la chiude,
 * come il gesto indietro.
 *
 * Il tema arriva da fuori invece di essere letto qui perche' MainActivity lo
 * conosce gia': lo ha dovuto leggere prima di disegnare qualunque cosa.
 */
@Composable
fun AppSpese(
    tema: TemaScelto,
    onTema: (TemaScelto) -> Unit,
    // Stessa strada del tema: li tiene ImpostazioniViewModel, che vive in
    // MainActivity perche' il tema si deve conoscere prima di disegnare.
    saldoIniziale: Long,
    onSaldoIniziale: (Long) -> Unit
) {
    var pannelloAperto by rememberSaveable { mutableStateOf(false) }
    val navController = rememberNavController()

    // Vive qui, sopra sia la schermata principale sia il pannello, perche' lo
    // stesso stato serve a tutti e due: il pallino sull'icona delle
    // impostazioni e la scheda dentro le impostazioni devono raccontare la
    // stessa cosa. Creato dentro il NavHost sarebbe legato alla schermata e
    // ricomincerebbe da capo a ogni apertura del pannello.
    val aggiornamenti: AggiornamentiViewModel = viewModel(factory = AggiornamentiViewModel.Factory)
    val statoAggiornamenti by aggiornamenti.stato.collectAsStateWithLifecycle()

    // Una volta per avvio, e il ViewModel decide se sono passate 24 ore
    // dall'ultima volta. LaunchedEffect(Unit) e non una chiamata nel corpo:
    // il corpo di un composable rigira decine di volte, e ognuna sarebbe una
    // richiesta di rete (regola 4).
    LaunchedEffect(Unit) {
        aggiornamenti.controlloAutomatico(System.currentTimeMillis())
    }

    val apri = {
        // Riporta il pannello alla sua prima schermata PRIMA di mostrarlo: se lo
        // si facesse alla chiusura, si vedrebbe cambiare schermata mentre esce.
        // Qui invece succede mentre e' ancora fuori campo.
        navController.popBackStack(ROTTA_IMPOSTAZIONI, inclusive = false)
        pannelloAperto = true
    }

    // Indietro dal pannello: prima si torna alla schermata precedente dentro il
    // pannello, e solo quando non ce n'e' piu' nessuna si chiude tutto.
    //
    // Si guarda PRIMA se c'e' dove tornare, invece di provare a tornarci e
    // vedere com'e' andata. Chiamare popBackStack() sulla prima schermata del
    // pannello toglie dal back stack anche quella, e restituisce false perche'
    // non e' arrivato da nessuna parte: il pannello si chiudeva, quindi
    // sembrava funzionare, ma il NavHost restava senza destinazioni e alla
    // riapertura si vedeva un pannello **vuoto**. Succedeva solo chiudendo con
    // la freccia o col gesto di sistema, non toccando la velina, perche'
    // quella non passa di qui.
    val indietro = {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        } else {
            pannelloAperto = false
        }
        Unit
    }

    Box(Modifier.fillMaxSize()) {

        SpeseScreen(
            onImpostazioni = apri,
            // Il pallino compare solo quando c'e' davvero qualcosa da
            // scaricare: durante il controllo, o dopo un errore, non si segnala
            // niente. Un avviso che appare all'avvio e non porta da nessuna
            // parte si impara a ignorare, e con lui tutti gli altri.
            aggiornamentoDisponibile = statoAggiornamenti is StatoAggiornamenti.Disponibile
        )

        // La velina che scurisce. Compare in dissolvenza mentre il pannello
        // scorre: e' cio' che sposta l'attenzione, piu' del movimento stesso.
        AnimatedVisibility(
            visible = pannelloAperto,
            enter = fadeIn(tween(DURATA)),
            exit = fadeOut(tween(DURATA))
        ) {
            val descrizioneVelina = stringResource(R.string.azione_chiudi_pannello)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                    // Niente alone al tocco: la velina non e' un pulsante da
                    // guardare, e un cerchietto che si allarga su mezzo schermo
                    // sarebbe solo rumore.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = descrizioneVelina,
                        onClick = { pannelloAperto = false }
                    )
            )
        }

        AnimatedVisibility(
            visible = pannelloAperto,
            // Entra ed esce dal bordo destro: initialOffsetX = larghezza intera
            // del pannello, cioe' "parti da appena fuori".
            enter = slideInHorizontally(tween(DURATA)) { it },
            exit = slideOutHorizontally(tween(DURATA)) { it },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                Modifier
                    .fillMaxWidth(LARGHEZZA_PANNELLO)
                    .fillMaxHeight(),
                color = MaterialTheme.colorScheme.surface,
                // Un po' di rilievo: dice che il pannello sta SOPRA, non accanto.
                tonalElevation = 2.dp,
                shadowElevation = 8.dp
            ) {
                NavHost(
                    navController = navController,
                    startDestination = ROTTA_IMPOSTAZIONI
                ) {
                    composable(ROTTA_IMPOSTAZIONI) {
                        ImpostazioniScreen(
                            tema = tema,
                            onTema = onTema,
                            saldoIniziale = saldoIniziale,
                            onSaldoIniziale = onSaldoIniziale,
                            aggiornamenti = aggiornamenti,
                            onCategorie = { navController.navigate(ROTTA_CATEGORIE) },
                            onRicorrenze = { navController.navigate(ROTTA_RICORRENZE) },
                            onIndietro = indietro
                        )
                    }

                    composable(ROTTA_CATEGORIE) {
                        CategorieScreen(onIndietro = indietro)
                    }

                    composable(ROTTA_RICORRENZE) {
                        RicorrenzeScreen(onIndietro = indietro)
                    }
                }
            }
        }
    }

    // Il gesto indietro del sistema deve fare la stessa cosa della freccia.
    // enabled = pannelloAperto: a pannello chiuso il gesto torna a significare
    // "esci dall'app", che e' giusto sulla schermata principale.
    BackHandler(enabled = pannelloAperto) { indietro() }
}
