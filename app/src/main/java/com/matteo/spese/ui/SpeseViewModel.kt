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
import com.matteo.spese.data.Periodo
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.contiene
import com.matteo.spese.data.giornoCorrente
import com.matteo.spese.data.sposta
import com.matteo.spese.data.Tipo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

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
    val totaleCentesimi: Long,
    /**
     * Quanto pesa sul totale uscito nel periodo, gia' arrotondata: da 0 a 100.
     *
     * Arriva calcolata da qui e non dal grafico perche' e' un conto sui dati
     * (regola 3), e soprattutto perche' il denominatore e' il totale del
     * **proprio** periodo: nel carosello ci sono tre anelli alla volta, e uno
     * che si calcolasse la quota sul totale mostrato al centro direbbe
     * numeri del periodo sbagliato.
     */
    val percentuale: Int = 0
)

/**
 * Che percentuale e' `parte` di `totale`, arrotondata all'intero piu' vicino.
 *
 * Zero quando non c'e' un totale su cui misurarsi, e zero anche per le spese
 * sotto il mezzo punto: quelle esistono ma non arrivano a un punto percentuale,
 * e chi le mostra ha il compito di dirlo (vedi `quota_categoria_minima`).
 * Alzarle a 1 sarebbe piu' carino e farebbe una somma che non fa 100.
 */
internal fun quotaPercento(parte: Long, totale: Long): Int =
    if (totale <= 0L) 0 else (parte * 100.0 / totale).roundToInt()

/**
 * Un periodo pronto da disegnare come anello.
 *
 * Ne servono tre alla volta e non uno: sui lati si intravedono il periodo prima
 * e quello dopo, e per disegnarli bisogna averne i conti. Fare i conti solo di
 * quello al centro vorrebbe dire mostrare due cerchi vuoti ai lati, cioe' dire
 * una cosa falsa proprio mentre si invita a scorrere.
 */
data class VistaPeriodo(
    /** Quanti periodi indietro rispetto a oggi. 0 = quello corrente. */
    val scostamento: Int,
    /** Il primo giorno del periodo: serve alla schermata per dargli un nome. */
    val riferimento: LocalDate,
    /** Le uscite nell'ordine delle categorie, come le vuole il grafico. */
    val uscite: List<TotaleCategoria>,
    val totaleUscite: Long,
    val totaleAccrediti: Long
)

/**
 * Tutto quello che la schermata deve disegnare, in un oggetto solo.
 * La UI legge questo e nient'altro: non fa calcoli, non tocca il database.
 */
data class StatoConto(
    /** Entrate meno uscite, da sempre. E' il saldo del conto. */
    val saldoCentesimi: Long = 0,
    val giorni: List<GiornoDiMovimenti> = emptyList(),
    /** Solo le USCITE del periodo scelto, dalla categoria piu' costosa in giu'. */
    val usciteDelPeriodo: List<TotaleCategoria> = emptyList(),
    /**
     * Le stesse uscite, ma nell'ordine delle categorie invece che per importo.
     *
     * Le usa il grafico: se le fette seguissero la classifica, cambierebbero
     * posto sul cerchio a ogni spesa registrata, e con loro le icone. Nella
     * legenda invece la classifica serve, ed e' li' che si usa usciteDelPeriodo.
     */
    val usciteInOrdine: List<TotaleCategoria> = emptyList(),
    /** Categorie in cui nel periodo non e' uscito nulla: non hanno una fetta. */
    val categorieSenzaUscite: List<Categoria> = emptyList(),
    val totaleUscitePeriodo: Long = 0,
    /**
     * Gli accrediti del periodo. Sta accanto alle uscite al centro dell'anello:
     * sono due grandezze dello stesso arco di tempo, mentre il saldo viene da
     * sempre ed e' un'altra cosa. E' anche il motivo per cui il saldo non
     * segue il filtro: cambiare periodo non cambia quanto hai sul conto.
     */
    val totaleAccreditiPeriodo: Long = 0,
    /** Serve al form per far scegliere la categoria. */
    val categorie: List<Categoria> = emptyList(),
    val oggi: LocalDate = LocalDate.now(),
    /** L'arco di tempo che l'anello, le cifre al centro e la legenda mostrano. */
    val periodo: Periodo = Periodo.MESE,
    /**
     * Quanti periodi indietro si sta guardando. 0 = quello corrente, -1 = il
     * precedente. Mai positivo: nel futuro non c'e' niente da vedere.
     */
    val scostamento: Int = 0,
    /**
     * Il primo giorno del periodo mostrato.
     *
     * Con scostamento 0 e' l'inizio del periodo che contiene oggi. Serve alla
     * schermata per dire di che periodo si tratta ("Luglio", "2025"), cosa che
     * dal solo scostamento non si potrebbe ricavare senza rifare i conti sul
     * calendario nel corpo di un composable.
     */
    val riferimento: LocalDate = LocalDate.now(),
    /**
     * Il periodo mostrato e i suoi vicini, in ordine dal piu' vecchio.
     *
     * Contiene sempre quello corrente; il successivo manca quando si e' gia'
     * sul periodo di oggi, perche' in avanti non c'e' niente da vedere.
     */
    val viste: List<VistaPeriodo> = emptyList()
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

    /**
     * Il periodo scelto. E' un flusso e non un semplice campo perche' deve
     * rientrare nel calcolo dello stato come qualunque altra sorgente: cosi'
     * cambiarlo ricalcola anello e legenda per la stessa strada dei dati veri,
     * senza un secondo meccanismo che li aggiorna.
     */
    private val periodoScelto = MutableStateFlow(Periodo.MESE)

    /**
     * Di quanti periodi si e' tornati indietro. Sempre <= 0.
     *
     * Sta accanto al periodo e non dentro, perche' i due cambiano per motivi
     * diversi: il periodo lo si sceglie, lo scostamento lo si scorre.
     */
    private val scostamento = MutableStateFlow(0)

    val stato: StateFlow<StatoConto> =
        combine(
            movimentoDao.osservaTutti(),
            categoriaDao.osservaTutte(),
            ricorrenzaDao.osservaTutte(),
            giornoCorrente(),
            // I due flussi della vista viaggiano insieme: quale periodo e di
            // quanto spostato sono una domanda sola.
            combine(periodoScelto, scostamento) { periodo, quanti -> periodo to quanti }
        ) { movimenti, categorie, ricorrenze, oggi, vista ->
            calcola(movimenti, categorie, ricorrenze, oggi, vista.first, vista.second)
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

    private fun calcola(
        movimenti: List<Movimento>,
        categorie: List<Categoria>,
        ricorrenze: List<Ricorrenza>,
        oggi: LocalDate,
        periodo: Periodo,
        scostamento: Int
    ): StatoConto {
        val zona = ZoneId.systemDefault()

        // Il giorno che rappresenta il periodo mostrato. Con scostamento 0 e'
        // oggi; tornando indietro e' l'inizio di un periodo passato, e tutti i
        // conti qui sotto girano attorno a lui invece che al giorno vero.
        val riferimento = periodo.sposta(oggi, scostamento)

        // Una sola conversione da millis a data per movimento, riusata sia per
        // la lista sia per il filtro del periodo.
        val perGiorno = movimenti.groupBy { movimento ->
            Instant.ofEpochMilli(movimento.data).atZone(zona).toLocalDate()
        }

        // Indice per id: senza, per ogni gruppo si riscorrerebbe tutta la lista
        // delle categorie.
        val categoriaPerId = categorie.associateBy { it.id }
        val ricorrenzaPerId = ricorrenze.associateBy { it.id }

        // Il periodo mostrato e i suoi vicini. Quello dopo manca se si e' gia'
        // su oggi: in avanti non c'e' niente da vedere.
        val scostamentiVisibili = buildList {
            add(scostamento - 1)
            add(scostamento)
            if (scostamento < 0) add(scostamento + 1)
        }

        val viste = scostamentiVisibili.map { quanti ->
            vistaDi(perGiorno, categoriaPerId, periodo, periodo.sposta(oggi, quanti), quanti)
        }
        val vistaCorrente = viste.first { it.scostamento == scostamento }

        val totaliPerCategoria = vistaCorrente.uscite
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
            usciteDelPeriodo = totaliPerCategoria.sortedByDescending { it.totaleCentesimi },
            usciteInOrdine = vistaCorrente.uscite,
            categorieSenzaUscite = categorie.filterNot { it.id in conUscite },
            totaleUscitePeriodo = vistaCorrente.totaleUscite,
            totaleAccreditiPeriodo = vistaCorrente.totaleAccrediti,
            categorie = categorie,
            oggi = oggi,
            periodo = periodo,
            scostamento = scostamento,
            riferimento = riferimento,
            viste = viste
        )
    }

    /**
     * I conti di un solo periodo: quanto e' uscito per categoria, e i due totali.
     *
     * Sta a parte perche' viene chiamata tre volte, una per il periodo mostrato
     * e una per ciascun vicino. Riceve i movimenti gia' raggruppati per giorno,
     * cosi' la conversione da millis a data si fa una volta sola per tutti e tre.
     */
    private fun vistaDi(
        perGiorno: Map<LocalDate, List<Movimento>>,
        categoriaPerId: Map<Long, Categoria>,
        periodo: Periodo,
        riferimento: LocalDate,
        scostamento: Int
    ): VistaPeriodo {
        val delPeriodo = perGiorno
            .filterKeys { periodo.contiene(it, riferimento) }
            .values
            .flatten()

        val uscite = delPeriodo.filter { it.tipo == Tipo.USCITA }

        // Il denominatore delle percentuali e' TUTTO quello che e' uscito nel
        // periodo, comprese le uscite senza categoria, che qui sotto vengono
        // scartate. E' lo stesso numero che compare al centro dell'anello: se
        // si dividesse solo per le categorie disegnate, le fette sommerebbero
        // 100% pur non coprendo tutta la spesa, e la percentuale piu' grande
        // non tornerebbe con il totale che l'utente ha davanti.
        val totaleUscite = uscite.sumOf { it.importoCentesimi }

        val perCategoria = uscite
            .groupBy { it.categoriaId }
            .mapNotNull { (categoriaId, movimentiCategoria) ->
                // Le uscite senza categoria (o con una categoria cancellata)
                // restano nella lista dei movimenti ma non hanno una fetta nel
                // grafico: non saprebbero che colore e che icona avere.
                val categoria = categoriaId?.let { categoriaPerId[it] }
                    ?: return@mapNotNull null
                val totale = movimentiCategoria.sumOf { it.importoCentesimi }
                TotaleCategoria(categoria, totale, quotaPercento(totale, totaleUscite))
            }

        return VistaPeriodo(
            scostamento = scostamento,
            riferimento = riferimento,
            // Nell'ordine delle categorie e non per importo: e' cosi' che il
            // grafico tiene ferme le fette da un periodo all'altro.
            uscite = perCategoria.sortedBy { it.categoria.ordine },
            totaleUscite = totaleUscite,
            totaleAccrediti = delPeriodo
                .filter { it.tipo == Tipo.ENTRATA }
                .sumOf { it.importoCentesimi }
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
     * Il verso si puo' cambiare. Prima no, per il timore che un addebito
     * diventato accredito fosse un tocco sbagliato piu' che un'intenzione; ma
     * l'unica via d'uscita era eliminare e riscrivere, che perde la data, la
     * nota e il legame con la ricorrenza. Sbagliare pulsante all'inizio e'
     * facile, e l'errore restava per sempre.
     *
     * Un'entrata non ha categoria: passando ad ACCREDITO il campo va azzerato,
     * o resterebbe agganciata a una categoria che nell'anello non compare piu'.
     * Il controllo guarda il verso NUOVO, non quello di partenza.
     */
    fun modifica(
        originale: Movimento,
        importoCentesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        data: Long
    ) {
        viewModelScope.launch {
            movimentoDao.aggiorna(
                originale.copy(
                    importoCentesimi = importoCentesimi,
                    tipo = tipo,
                    categoriaId = if (tipo == Tipo.USCITA) categoriaId else null,
                    nota = nota.trim(),
                    data = data
                )
            )
        }
    }

    /**
     * Cambia l'arco di tempo mostrato da anello, cifre al centro e legenda.
     *
     * Non tocca l'elenco delle operazioni, che resta completo: il filtro serve a
     * capire quanto si e' speso, non a nascondere righe. Un elenco che si
     * accorcia scegliendo "oggi" sembrerebbe che le altre siano sparite.
     */
    fun cambiaPeriodo(periodo: Periodo) {
        periodoScelto.value = periodo
        // Torna al periodo corrente. Senza, "tre mesi fa" diventerebbe "tre
        // anni fa" passando ad ANNO, che non e' quello che uno si aspetta
        // scegliendo semplicemente un'altra scala.
        scostamento.value = 0
    }

    /**
     * Sposta la vista di un periodo. Negativo = indietro nel tempo.
     *
     * Non si va oltre il periodo corrente: in avanti non c'e' niente da vedere,
     * perche' un'operazione non puo' avere una data futura.
     */
    fun spostaPeriodo(quanti: Int) {
        scostamento.value = (scostamento.value + quanti).coerceAtMost(0)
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
