package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.withTransaction
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.GeneratoreRicorrenze
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Le cose che vanno fatte una volta sola, all'apertura dell'app.
 *
 * Per ora ce n'e' una: registrare le operazioni delle ricorrenze scadute.
 *
 * Sta in un ViewModel e non in un `lifecycleScope.launch` dentro MainActivity
 * perche' il ViewModel sopravvive alla rotazione dello schermo: cosi' il lavoro
 * parte una volta per sessione e non a ogni ricreazione dell'Activity. Il
 * generatore e' comunque idempotente, quindi rifarlo non produrrebbe doppioni,
 * ma sarebbe una lettura del database a ogni rotazione per niente.
 */
class AvvioViewModel(
    private val generatore: GeneratoreRicorrenze,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private var giaFatto = false

    /**
     * Registra le operazioni delle ricorrenze scadute.
     *
     * E' un metodo da chiamare e non un blocco `init` per un motivo pratico:
     * `by viewModels` e' pigro, quindi un ViewModel che nessuno tocca non nasce
     * mai, e il lavoro nascosto in un init non partirebbe. Un metodo chiamato
     * da MainActivity si vede.
     *
     * La bandierina lo rende una volta sola per sessione: chiamarlo di nuovo
     * dopo una rotazione non rifarebbe danni (il generatore e' idempotente) ma
     * sarebbe una lettura del database inutile.
     */
    fun recuperaScadute() {
        if (giaFatto) return
        giaFatto = true

        viewModelScope.launch {
            // LocalDate.now() qui va bene: non siamo dentro un disegno, e'
            // un'azione che parte una volta. Il generatore lo riceve come
            // parametro apposta per poter essere provato a giorni finti.
            withContext(dispatcher) {
                generatore.generaFinoA(LocalDate.now())
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                )
                val db = AppDatabase.get(application)
                AvvioViewModel(
                    GeneratoreRicorrenze(
                        ricorrenzaDao = db.ricorrenzaDao(),
                        movimentoDao = db.movimentoDao(),
                        // La transazione vera di Room: e' cio' che rende
                        // inseparabili l'inserimento e l'avanzamento della
                        // scadenza. Vedi InTransazione.
                        inTransazione = { blocco -> db.withTransaction { blocco() } }
                    )
                )
            }
        }
    }
}
