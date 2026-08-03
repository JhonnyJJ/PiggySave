package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.Tipo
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
 * I movimenti di un singolo giorno, gia' raggruppati e sommati.
 *
 * Esiste perche' la lista mostra un'intestazione per ogni giorno col suo saldo.
 * Preparare qui questa struttura, invece di raggrupparla dentro il composable,
 * fa si' che il lavoro venga fatto una volta per ogni cambio dei dati e non a
 * ogni ridisegno dello schermo.
 */
/**
 * Un movimento con la sua categoria gia' risolta.
 *
 * Nel database il movimento porta solo un categoriaId. Se la traduzione la
 * facesse il composable, ogni riga cercherebbe dentro la lista delle categorie
 * a ogni ridisegno. Qui invece si costruisce un indice una volta sola.
 *
 * La categoria e' nullable: le entrate non ne hanno, e un'uscita puo' averla
 * persa se l'utente ha cancellato quella categoria (ON DELETE SET NULL).
 */
data class VoceMovimento(
    val movimento: Movimento,
    val categoria: Categoria?,
    /**
     * La regola che ha generato questa operazione, se c'e' ancora.
     *
     * Null in due casi diversi che la scheda di dettaglio distingue: l'utente
     * l'ha scritta a mano (movimento.ricorrenzaId e' null), oppure veniva da una
     * regola poi eliminata (l'id c'e' ma non punta piu' a niente).
     */
    val ricorrenza: Ricorrenza? = null
)

data class GiornoDiMovimenti(
    val giorno: LocalDate,
    val voci: List<VoceMovimento>,
    /** Entrate meno uscite del giorno: puo' essere negativo. */
    val nettoCentesimi: Long
)

/** Quanto e' stato speso in una categoria, con la categoria gia' risolta. */
data class TotaleCategoria(
    val categoria: Categoria,
    val totaleCentesimi: Long
)

/**
 * Tutto quello che la schermata deve disegnare, in un oggetto solo.
 * La UI legge questo e nient'altro: non fa calcoli, non tocca il database.
 */
data class StatoConto(
    /** Entrate meno uscite, da sempre. E' il saldo del conto. */
    val saldoCentesimi: Long = 0,
    val giorni: List<GiornoDiMovimenti> = emptyList(),
    /** Solo le USCITE del mese corrente, dalla categoria piu' costosa in giu'. */
    val usciteDelMese: List<TotaleCategoria> = emptyList(),
    /**
     * Le stesse uscite, ma nell'ordine delle categorie invece che per importo.
     *
     * Le usa il grafico: se le fette seguissero la classifica, cambierebbero
     * posto sul cerchio a ogni spesa registrata, e con loro le icone. Nella
     * legenda invece la classifica serve, ed e' li' che si usa usciteDelMese.
     */
    val usciteInOrdine: List<TotaleCategoria> = emptyList(),
    /** Categorie in cui questo mese non e' uscito nulla: non hanno una fetta. */
    val categorieSenzaUscite: List<Categoria> = emptyList(),
    val totaleUsciteMese: Long = 0,
    /**
     * Gli accrediti di questo mese. Sta accanto alle uscite al centro
     * dell'anello: sono due grandezze dello stesso periodo, mentre il saldo
     * viene da sempre ed e' un'altra cosa.
     */
    val totaleAccreditiMese: Long = 0,
    /** Serve al form per far scegliere la categoria. */
    val categorie: List<Categoria> = emptyList(),
    val oggi: LocalDate = LocalDate.now()
)

/**
 * Il ViewModel sopravvive alla rotazione dello schermo e ai cambi di
 * configurazione: se tenessi questi dati dentro l'Activity, ruotando il
 * telefono perderesti tutto.
 *
 * Riceve i DAO dall'esterno invece di aprirsi il database da solo: e' cio' che
 * permette di provarlo sulla JVM in un millisecondo con dei DAO finti, invece
 * che con un telefono acceso. Chi costruisce l'oggetto vero e' la Factory.
 */
class SpeseViewModel(
    private val movimentoDao: MovimentoDao,
    private val categoriaDao: CategoriaDao,
    private val ricorrenzaDao: RicorrenzaDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    val stato: StateFlow<StatoConto> =
        combine(
            movimentoDao.osservaTutti(),
            categoriaDao.osservaTutte(),
            ricorrenzaDao.osservaTutte(),
            giornoCorrente()
        ) { movimenti, categorie, ricorrenze, oggi ->
            calcola(movimenti, categorie, ricorrenze, oggi)
        }
            // I raggruppamenti e le somme girano su un thread di lavoro.
            // flowOn agisce all'indietro: tocca tutto cio' che sta SOPRA di lui.
            .flowOn(dispatcher)
            .stateIn(
                scope = viewModelScope,
                // Smette di osservare il DB 5 secondi dopo che la UI sparisce.
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = StatoConto()
            )

    /**
     * Emette il giorno corrente, e poi lo riemette allo scoccare di ogni
     * mezzanotte, cosi' le etichette "Oggi" e "Ieri" si aggiornano da sole
     * anche in un'app lasciata aperta durante la notte.
     */
    private fun giornoCorrente(): Flow<LocalDate> = flow {
        while (true) {
            val oggi = LocalDate.now()
            emit(oggi)

            val mezzanotte = oggi.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
            // coerceAtLeast(1): un orologio che va all'indietro (cambio di fuso,
            // ora legale) darebbe un'attesa negativa e il while girerebbe a
            // vuoto bruciando batteria.
            delay(ChronoUnit.MILLIS.between(Instant.now(), mezzanotte).coerceAtLeast(1))
        }
    }

    private fun calcola(
        movimenti: List<Movimento>,
        categorie: List<Categoria>,
        ricorrenze: List<Ricorrenza>,
        oggi: LocalDate
    ): StatoConto {
        val meseCorrente = YearMonth.from(oggi)
        val zona = ZoneId.systemDefault()

        // Una sola conversione da millis a data per movimento, riusata sia per
        // la lista sia per il filtro del mese.
        val perGiorno = movimenti.groupBy { movimento ->
            Instant.ofEpochMilli(movimento.data).atZone(zona).toLocalDate()
        }

        val delMese = perGiorno
            .filterKeys { YearMonth.from(it) == meseCorrente }
            .values
            .flatten()

        val usciteDelMese = delMese.filter { it.tipo == Tipo.USCITA }

        // Indice per id: senza, per ogni gruppo si riscorrerebbe tutta la lista
        // delle categorie.
        val categoriaPerId = categorie.associateBy { it.id }
        val ricorrenzaPerId = ricorrenze.associateBy { it.id }

        val totaliPerCategoria = usciteDelMese
            .groupBy { it.categoriaId }
            .mapNotNull { (categoriaId, movimentiCategoria) ->
                // Le uscite senza categoria (o con una categoria cancellata)
                // restano nella lista dei movimenti ma non hanno una fetta nel
                // grafico: non saprebbero che colore e che icona avere.
                val categoria = categoriaId?.let { categoriaPerId[it] }
                    ?: return@mapNotNull null
                TotaleCategoria(categoria, movimentiCategoria.sumOf { it.importoCentesimi })
            }

        val conUscite = totaliPerCategoria.mapTo(mutableSetOf()) { it.categoria.id }

        return StatoConto(
            saldoCentesimi = movimenti.sumOf { it.conSegno() },
            giorni = perGiorno.map { (giorno, delGiorno) ->
                GiornoDiMovimenti(
                    giorno = giorno,
                    voci = delGiorno.map { movimento ->
                        VoceMovimento(
                            movimento = movimento,
                            categoria = movimento.categoriaId?.let { categoriaPerId[it] },
                            ricorrenza = movimento.ricorrenzaId?.let { ricorrenzaPerId[it] }
                        )
                    },
                    nettoCentesimi = delGiorno.sumOf { it.conSegno() }
                )
            },
            usciteDelMese = totaliPerCategoria.sortedByDescending { it.totaleCentesimi },
            usciteInOrdine = totaliPerCategoria.sortedBy { it.categoria.ordine },
            categorieSenzaUscite = categorie.filterNot { it.id in conUscite },
            totaleUsciteMese = usciteDelMese.sumOf { it.importoCentesimi },
            totaleAccreditiMese = delMese
                .filter { it.tipo == Tipo.ENTRATA }
                .sumOf { it.importoCentesimi },
            categorie = categorie,
            oggi = oggi
        )
    }

    /** L'importo salvato e' sempre positivo: il verso lo da' il tipo. */
    private fun Movimento.conSegno(): Long =
        if (tipo == Tipo.ENTRATA) importoCentesimi else -importoCentesimi

    fun registra(
        importoCentesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        data: Long
    ) {
        viewModelScope.launch {
            movimentoDao.inserisci(
                Movimento(
                    importoCentesimi = importoCentesimi,
                    tipo = tipo,
                    // Un'entrata non ha una categoria di spesa: se ne arrivasse
                    // una la ignoriamo, altrimenti finirebbe nel grafico delle
                    // uscite falsandolo.
                    categoriaId = if (tipo == Tipo.USCITA) categoriaId else null,
                    nota = nota.trim(),
                    data = data
                )
            )
        }
    }

    /**
     * Riscrive un'operazione gia' registrata.
     *
     * Tiene id e ricorrenzaId di quella di partenza: il primo perche' altrimenti
     * sarebbe un'altra riga (vedi ripristina), il secondo perche' correggere
     * l'importo di un affitto non lo trasforma in una spesa scritta a mano.
     *
     * Il verso non si cambia: un addebito che diventa accredito e' quasi sempre
     * un errore di chi tocca, non un'intenzione, e chi lo volesse davvero puo'
     * eliminare e riscrivere.
     */
    fun modifica(
        originale: Movimento,
        importoCentesimi: Long,
        categoriaId: Long?,
        nota: String,
        data: Long
    ) {
        viewModelScope.launch {
            movimentoDao.aggiorna(
                originale.copy(
                    importoCentesimi = importoCentesimi,
                    categoriaId = if (originale.tipo == Tipo.USCITA) categoriaId else null,
                    nota = nota.trim(),
                    data = data
                )
            )
        }
    }

    fun elimina(movimento: Movimento) {
        viewModelScope.launch { movimentoDao.elimina(movimento) }
    }

    /**
     * Rimette nel database un movimento appena eliminato, con lo stesso id che
     * aveva prima. E' quello che deve fare il pulsante "Annulla" dello snackbar.
     *
     * Non e' la stessa cosa di registra(): quella costruisce un movimento nuovo,
     * con id 0, e Room gli assegna un id mai visto. Sullo schermo sembra
     * identico, ma non e' un annullamento, e' una copia.
     *
     * Il trucco per cui funziona: con autoGenerate Room scrive nella INSERT un
     * nullif(?, 0), cioe' "se ti passo 0 genera tu l'id, se ti passo un numero
     * vero usa quello".
     */
    fun ripristina(movimento: Movimento) {
        viewModelScope.launch { movimentoDao.inserisci(movimento) }
    }

    companion object {
        /**
         * Insegna al sistema come costruire questo ViewModel, visto che ha dei
         * parametri nel costruttore. E' l'unico punto del layer ui che sa
         * dell'esistenza di Room.
         */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                )
                val db = AppDatabase.get(application)
                SpeseViewModel(db.movimentoDao(), db.categoriaDao(), db.ricorrenzaDao())
            }
        }
    }
}
