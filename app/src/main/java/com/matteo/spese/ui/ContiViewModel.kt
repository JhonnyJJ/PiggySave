package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.Conto
import com.matteo.spese.data.ContoDao
import com.matteo.spese.data.ID_CONTO_PRINCIPALE
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.effettoSu
import com.matteo.spese.data.rettificaPer
import com.matteo.spese.data.tocca
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Un conto con quello che serve alla sua riga e al suo form.
 *
 * `ricorrenze` e `ricorrenzeAttive` sono due numeri e non uno perche'
 * rispondono a due domande diverse. Per eliminare conta ogni regola, anche
 * spenta: la foreign key non guarda se e' attiva. Per archiviare contano solo
 * quelle accese, perche' sono quelle che continuerebbero a scriverci dentro.
 */
data class VoceConto(
    val conto: Conto,
    val operazioni: Int,
    val ricorrenze: Int,
    val ricorrenzeAttive: Int,
    /** Saldo iniziale piu' tutte le sue operazioni, da sempre. */
    val saldoCentesimi: Long
) {
    val principale: Boolean get() = conto.id == ID_CONTO_PRINCIPALE

    /**
     * Si elimina solo un conto vuoto, e mai il principale.
     *
     * Vuoto perche' le sue operazioni non hanno un altro posto dove andare, e
     * il database comunque rifiuterebbe (ON DELETE RESTRICT). Il principale
     * perche' e' quello su cui cade chi scrive un movimento senza dire il
     * conto: gli import, e il DEFAULT della colonna (vedi ID_CONTO_PRINCIPALE).
     */
    val eliminabile: Boolean get() = !principale && operazioni == 0 && ricorrenze == 0

    /**
     * Si archivia un conto su cui non gira nessuna regola accesa.
     *
     * Archiviare vuol dire "non lo uso piu'": una ricorrenza che continua a
     * registrarci operazioni direbbe il contrario, e i soldi finirebbero in un
     * conto che il form non propone. Il principale resta sempre attivo, cosi'
     * esiste sempre almeno un conto in cui scrivere.
     */
    val archiviabile: Boolean get() = !principale && ricorrenzeAttive == 0
}

data class StatoConti(
    /** Prima quelli in uso, nel loro ordine; in fondo gli archiviati. */
    val voci: List<VoceConto> = emptyList(),
    /**
     * La somma dei saldi di tutti i conti, archiviati compresi.
     *
     * Compresi: archiviare non fa sparire dei soldi. Se in un conto chiuso
     * sono rimasti venti euro, sono ancora tuoi, e togliendoli il totale
     * smetterebbe di coincidere con il saldo della schermata principale.
     */
    val totaleCentesimi: Long = 0,
    /**
     * Il colore proposto a un conto nuovo: il primo della tavolozza che nessun
     * conto usa ancora. Con lo stesso colore per tutti, i conti si
     * distinguerebbero solo leggendo il nome.
     */
    val colorePerNuovo: Int = TAVOLOZZA.first()
)

/**
 * La schermata dei conti.
 *
 * Un ViewModel suo, come per le categorie: guarda i dati da sempre e per
 * conto, mentre SpeseViewModel li guarda per periodo.
 */
class ContiViewModel(
    private val contoDao: ContoDao,
    private val movimentoDao: MovimentoDao,
    private val ricorrenzaDao: RicorrenzaDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /**
     * Che giorno e', per la data della rettifica. Una funzione e non
     * `LocalDate.now()` scritto dentro, cosi' un test puo' fingere un giorno.
     */
    private val oggi: () -> LocalDate = { LocalDate.now() }
) : ViewModel() {

    /**
     * Fa passare una rettifica alla volta. Vedi sistemaSaldo.
     */
    private val unaRettificaAllaVolta = Mutex()

    val stato: StateFlow<StatoConti> =
        combine(
            contoDao.osservaTutti(),
            movimentoDao.osservaTutti(),
            ricorrenzaDao.osservaTutte()
        ) { conti, movimenti, ricorrenze ->
            // Le operazioni si riscorrono una volta per conto invece di un
            // groupBy per contoId: un trasferimento appartiene a due conti, e
            // il groupBy lo darebbe solo a quello da cui parte. Contarlo anche
            // nell'altro non e' un dettaglio: la foreign key della
            // destinazione impedisce di eliminarlo, e un conto che risultasse
            // "vuoto" mostrerebbe un Elimina che il database rifiuta.
            val regolePerConto = ricorrenze.groupBy { it.contoId }

            val voci = conti.map { conto ->
                val suoi = movimenti.filter { it.tocca(conto.id) }
                val regole = regolePerConto[conto.id].orEmpty()
                VoceConto(
                    conto = conto,
                    operazioni = suoi.size,
                    ricorrenze = regole.size,
                    ricorrenzeAttive = regole.count { it.attiva },
                    saldoCentesimi = conto.saldoInizialeCentesimi + suoi.sumOf { it.effettoSu(conto.id) }
                )
            }
            val usati = conti.mapTo(mutableSetOf()) { it.coloreArgb }

            StatoConti(
                // sortedBy e' stabile: dentro ciascun gruppo resta l'ordine
                // con cui arrivano dal database, cioe' `ordine, id`.
                voci = voci.sortedBy { it.conto.archiviato },
                totaleCentesimi = voci.sumOf { it.saldoCentesimi },
                colorePerNuovo = TAVOLOZZA.firstOrNull { it !in usati } ?: TAVOLOZZA.first()
            )
        }
            .flowOn(dispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = StatoConti()
            )

    /** Un conto nuovo si accoda in fondo, come le categorie. */
    fun crea(nome: String, icona: String, coloreArgb: Int, saldoInizialeCentesimi: Long) {
        viewModelScope.launch {
            val ultimo = stato.value.voci.maxOfOrNull { it.conto.ordine } ?: -1
            contoDao.inserisci(
                Conto(
                    nome = nome.trim(),
                    icona = icona,
                    coloreArgb = coloreArgb,
                    saldoInizialeCentesimi = saldoInizialeCentesimi,
                    ordine = ultimo + 1
                )
            )
        }
    }

    /**
     * Riscrive nome, aspetto e saldo iniziale.
     *
     * `archiviato` non passa di qui ma da `archivia`: ha dei vincoli suoi, e
     * lasciarlo cambiare da un aggiornamento generico vorrebbe dire poterli
     * aggirare.
     */
    fun aggiorna(conto: Conto) {
        viewModelScope.launch {
            val attuale = stato.value.voci.firstOrNull { it.conto.id == conto.id } ?: return@launch
            contoDao.aggiorna(
                conto.copy(nome = conto.nome.trim(), archiviato = attuale.conto.archiviato)
            )
        }
    }

    /**
     * Archivia o riattiva. I vincoli stanno qui e non solo nel form, per lo
     * stesso motivo di CategorieViewModel.elimina: il form puo' nascondere un
     * pulsante, ma e' qui che l'invariante si tiene o si perde.
     */
    fun archivia(conto: Conto, archiviato: Boolean) {
        viewModelScope.launch {
            val voce = stato.value.voci.firstOrNull { it.conto.id == conto.id } ?: return@launch
            // Riattivare si puo' sempre; archiviare solo se e' permesso.
            if (archiviato && !voce.archiviabile) return@launch
            contoDao.aggiorna(voce.conto.copy(archiviato = archiviato))
        }
    }

    /**
     * Porta il saldo di un conto a quello che c'e' davvero, registrando la
     * differenza come rettifica (vedi Tipo.RETTIFICA e rettificaPer).
     *
     * Il saldo dell'app si ricalcola qui dal database e non si prende da
     * `stato`, che e' un'istantanea: se l'utente tocca due volte Conferma, la
     * seconda deve vedere la rettifica scritta dalla prima e concludere che
     * non c'e' piu' niente da fare. E' anche il motivo del Mutex: senza, le due
     * coroutine potrebbero leggere tutte e due prima che una delle due scriva,
     * e la differenza finirebbe registrata due volte. La garanzia viene dalla
     * forma della domanda ("deve fare X", non "aggiungi Y"), il Mutex le
     * impedisce di essere aggirata.
     */
    fun sistemaSaldo(contoId: Long, saldoVeroCentesimi: Long) {
        viewModelScope.launch {
            // Sul dispatcher (regola 5): e' una somma su tutte le operazioni.
            unaRettificaAllaVolta.withLock {
                withContext(dispatcher) {
                    val conto = contoDao.osservaTutti().first().firstOrNull { it.id == contoId }
                        ?: return@withContext
                    val saldo = conto.saldoInizialeCentesimi +
                        movimentoDao.osservaTutti().first().sumOf { it.effettoSu(contoId) }
                    rettificaPer(contoId, saldo, saldoVeroCentesimi, oggi())
                        ?.let { movimentoDao.inserisci(it) }
                }
            }
        }
    }

    fun elimina(conto: Conto) {
        viewModelScope.launch {
            val voce = stato.value.voci.firstOrNull { it.conto.id == conto.id }
            if (voce != null && voce.eliminabile) {
                contoDao.elimina(voce.conto)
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
                ContiViewModel(db.contoDao(), db.movimentoDao(), db.ricorrenzaDao())
            }
        }
    }
}

/**
 * Se un nome e' utilizzabile per questo conto. Stesse regole delle categorie
 * (vedi `nomeLibero` in CategorieViewModel): due "Carta" nel selettore del
 * form sarebbero due pulsanti uguali per due posti diversi.
 */
fun List<VoceConto>.nomeContoLibero(nome: String, sePropria: Long? = null): Boolean {
    val pulito = nome.trim()
    if (pulito.isEmpty()) return false
    return none {
        it.conto.id != sePropria && it.conto.nome.equals(pulito, ignoreCase = true)
    }
}
