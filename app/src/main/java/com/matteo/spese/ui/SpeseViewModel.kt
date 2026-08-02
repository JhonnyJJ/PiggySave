package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.Spesa
import com.matteo.spese.data.SpesaDao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Le spese di un singolo giorno, gia' raggruppate e sommate.
 *
 * Esiste perche' la lista mostra un'intestazione per ogni giorno col suo totale.
 * Preparare qui questa struttura, invece di raggrupparla dentro il composable,
 * fa si' che il lavoro venga fatto una volta per ogni cambio dei dati e non a
 * ogni ridisegno dello schermo (che puo' capitare decine di volte al secondo,
 * per esempio mentre scorri o mentre parte un'animazione).
 */
data class GiornoDiSpese(
    val giorno: LocalDate,
    val spese: List<Spesa>,
    val totaleCentesimi: Long
)

/**
 * Tutto quello che la schermata deve disegnare, in un oggetto solo.
 * La UI legge questo e nient'altro: non fa calcoli, non tocca il database.
 *
 * I giorni arrivano gia' in ordine dal piu' recente al piu' vecchio, perche'
 * la query del DAO ordina per data DESC e groupBy conserva l'ordine di lettura.
 *
 * 'oggi' fa parte dello stato e non viene letto dalla UI con LocalDate.now():
 * cosi' la schermata non ha un'idea sua di che giorno sia, e il momento in cui
 * quel giorno cambia lo decide una sola parte del programma (vedi giornoCorrente).
 */
data class StatoSpese(
    val giorni: List<GiornoDiSpese> = emptyList(),
    val totaleMeseCentesimi: Long = 0,
    val totaliPerCategoria: List<Pair<Categoria, Long>> = emptyList(),
    val oggi: LocalDate = LocalDate.now()
)

/**
 * Il ViewModel sopravvive alla rotazione dello schermo e ai cambi di
 * configurazione: se tenessi questi dati dentro l'Activity, ruotando il
 * telefono perderesti tutto.
 *
 * Riceve il DAO dall'esterno invece di aprirsi il database da solo. E' la
 * differenza fra una classe che si puo' provare sulla JVM in un millisecondo,
 * passandole un DAO finto, e una che per essere provata pretende un telefono
 * acceso. Chi costruisce l'oggetto vero e' la Factory qui sotto.
 *
 * Stesso discorso per il dispatcher: di default e' quello vero, ma nei test
 * gli si passa un dispatcher a tempo virtuale per non dover aspettare davvero.
 */
class SpeseViewModel(
    private val dao: SpesaDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    val stato: StateFlow<StatoSpese> =
        combine(dao.osservaTutte(), giornoCorrente()) { lista, oggi ->
            calcola(lista, oggi)
        }
            // I raggruppamenti e le somme girano su un thread di lavoro.
            // flowOn agisce all'indietro: tocca tutto cio' che sta SOPRA di lui
            // (la query, il combine, calcola), non cio' che sta sotto.
            // Con trenta spese non si nota; con qualche migliaio la differenza
            // fra scorrimento fluido e scatti e' tutta qui.
            .flowOn(dispatcher)
            .stateIn(
                scope = viewModelScope,
                // Smette di osservare il DB 5 secondi dopo che la UI sparisce.
                // Se l'utente torna subito (o ruota lo schermo) non si ricarica nulla.
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = StatoSpese()
            )

    /**
     * Emette il giorno corrente, e poi lo riemette allo scoccare di ogni
     * mezzanotte.
     *
     * Serve perche' la lista scrive "Oggi" e "Ieri" sopra i gruppi. Leggendo
     * LocalDate.now() al momento del disegno, un'app lasciata aperta durante la
     * notte continuerebbe a chiamare "Oggi" il giorno prima finche' qualcosa non
     * la costringe a ridisegnarsi. Qui invece a mezzanotte parte una nuova
     * emissione, lo stato si ricalcola e le etichette si sistemano da sole.
     *
     * Il flusso non finisce mai, ma non e' un problema: stateIn lo tiene vivo
     * solo finche' qualcuno guarda la schermata, e la delay non consuma CPU.
     */
    private fun giornoCorrente(): Flow<LocalDate> = flow {
        while (true) {
            val oggi = LocalDate.now()
            emit(oggi)

            val mezzanotte = oggi.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
            // coerceAtLeast(1): senza, un orologio che va all'indietro (cambio
            // di fuso, ora legale) darebbe una attesa negativa e il while
            // girerebbe a vuoto bruciando batteria.
            delay(ChronoUnit.MILLIS.between(Instant.now(), mezzanotte).coerceAtLeast(1))
        }
    }

    private fun calcola(lista: List<Spesa>, oggi: LocalDate): StatoSpese {
        val meseCorrente = YearMonth.from(oggi)
        val zona = ZoneId.systemDefault()

        // Un solo raggruppamento per giorno, riusato due volte: per la lista e
        // (filtrandolo) per i totali del mese. Prima la conversione da millis a
        // data avveniva due volte per ogni spesa, in due file diversi.
        val perGiorno = lista.groupBy { spesa ->
            Instant.ofEpochMilli(spesa.data).atZone(zona).toLocalDate()
        }

        val delMese = perGiorno
            .filterKeys { YearMonth.from(it) == meseCorrente }
            .values
            .flatten()

        return StatoSpese(
            giorni = perGiorno.map { (giorno, speseDelGiorno) ->
                GiornoDiSpese(
                    giorno = giorno,
                    spese = speseDelGiorno,
                    totaleCentesimi = speseDelGiorno.sumOf { it.importoCentesimi }
                )
            },
            totaleMeseCentesimi = delMese.sumOf { it.importoCentesimi },
            totaliPerCategoria = delMese
                .groupBy { it.categoria }
                .map { (categoria, spese) -> categoria to spese.sumOf { it.importoCentesimi } }
                .sortedByDescending { it.second },
            oggi = oggi
        )
    }

    fun aggiungi(importoCentesimi: Long, categoria: Categoria, nota: String, data: Long) {
        viewModelScope.launch {
            dao.inserisci(
                Spesa(
                    importoCentesimi = importoCentesimi,
                    categoria = categoria,
                    nota = nota.trim(),
                    data = data
                )
            )
        }
    }

    fun elimina(spesa: Spesa) {
        viewModelScope.launch { dao.elimina(spesa) }
    }

    /**
     * Rimette nel database una spesa appena eliminata, con lo stesso id che
     * aveva prima. E' quello che deve fare il pulsante "Annulla" dello snackbar.
     *
     * Non e' la stessa cosa di aggiungi(): quella costruisce una Spesa nuova,
     * con id 0, e Room le assegna un id mai visto. Il risultato sullo schermo
     * sembra identico, ma non e' un annullamento, e' una copia. La differenza
     * si vede appena qualcosa si appoggia all'id: la posizione nella lista (la
     * query ordina anche per id), la key di LazyColumn, e domani un eventuale
     * export o una spesa ricorrente che punta a quella riga.
     *
     * Il trucco per cui funziona: con autoGenerate Room scrive nella INSERT un
     * nullif(?, 0), cioe' "se ti passo 0 arrangiati tu a generare l'id, se ti
     * passo un numero vero usa quello".
     */
    fun ripristina(spesa: Spesa) {
        viewModelScope.launch { dao.inserisci(spesa) }
    }

    companion object {
        /**
         * Insegna al sistema come costruire questo ViewModel, visto che ora ha
         * un parametro nel costruttore e non basta piu' chiamarlo a vuoto.
         * E' l'unico punto di tutto il layer ui che sa dell'esistenza di Room.
         */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                )
                SpeseViewModel(AppDatabase.get(application).spesaDao())
            }
        }
    }
}
