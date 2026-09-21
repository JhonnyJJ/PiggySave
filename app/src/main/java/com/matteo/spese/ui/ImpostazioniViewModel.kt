package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.ContoDao
import com.matteo.spese.data.ID_CONTO_PRINCIPALE
import com.matteo.spese.data.Impostazioni
import com.matteo.spese.data.TemaScelto
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * La scelta del tema, letta dal disco e riscritta quando l'utente la cambia.
 *
 * Sta in un ViewModel suo e non dentro SpeseViewModel perche' lo usa
 * MainActivity, che deve conoscere il tema prima ancora di sapere quale
 * schermata disegnera'.
 */
class ImpostazioniViewModel(
    private val impostazioni: Impostazioni,
    private val contoDao: ContoDao
) : ViewModel() {

    /**
     * `null` non e' un tema: vuol dire "non l'ho ancora letto dal disco".
     *
     * Serve un terzo stato perche' il valore arriva in modo asincrono. Se qui ci
     * fosse un TemaScelto e basta, bisognerebbe inventarsi un valore iniziale, e
     * per un istante l'app disegnerebbe con quello: chi ha scelto il tema scuro
     * vedrebbe un lampo bianco a ogni avvio. Finche' vale null MainActivity
     * tiene a schermo la schermata d'avvio e non disegna niente.
     *
     * SharingStarted.Eagerly, non WhileSubscribed: la lettura deve partire
     * appena il ViewModel nasce, perche' e' proprio quella che stiamo
     * aspettando. WhileSubscribed non partirebbe finche' qualcuno non osserva,
     * e nessuno osserva finche' non c'e' un valore.
     */
    val tema: StateFlow<TemaScelto?> = impostazioni.tema
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    fun impostaTema(scelto: TemaScelto) {
        viewModelScope.launch { impostazioni.impostaTema(scelto) }
    }

    /**
     * Il saldo iniziale del conto principale, in centesimi.
     *
     * Finche' la schermata dei conti non esiste, e' l'unico saldo iniziale che
     * si puo' cambiare, ed e' quello che prima stava nelle impostazioni: per
     * chi usa l'app la voce resta la stessa.
     *
     * Qui zero come valore di partenza va bene, al contrario del tema: se il
     * disco e' lento si vede per un istante un saldo senza il suo punto di
     * partenza, che e' un numero sbagliato per mezzo secondo. Il tema letto
     * troppo tardi invece e' un lampo bianco in faccia a chi ha scelto lo scuro,
     * e per quello si aspetta.
     */
    val saldoIniziale: StateFlow<Long> = contoDao.osservaTutti()
        .map { conti -> conti.firstOrNull { it.id == ID_CONTO_PRINCIPALE }?.saldoInizialeCentesimi ?: 0L }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = 0L
        )

    fun impostaSaldoIniziale(centesimi: Long) {
        viewModelScope.launch { contoDao.impostaSaldoIniziale(ID_CONTO_PRINCIPALE, centesimi) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                )
                ImpostazioniViewModel(
                    impostazioni = Impostazioni.get(application),
                    contoDao = AppDatabase.get(application).contoDao()
                )
            }
        }
    }
}
