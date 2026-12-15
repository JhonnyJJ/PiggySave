package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.Conto
import com.matteo.spese.data.ID_CONTO_PRINCIPALE
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Periodo
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.coerente
import com.matteo.spese.data.conSegno
import com.matteo.spese.data.effettoSu
import com.matteo.spese.data.tocca
import com.matteo.spese.data.contiene
import com.matteo.spese.data.inizioA
import com.matteo.spese.data.vaBenePer
import com.matteo.spese.data.giornoCorrente
import com.matteo.spese.data.sposta
import com.matteo.spese.data.Tipo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.sign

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
    val ricorrenza: Ricorrenza? = null,
    /**
     * Il conto dell'operazione. Nullable solo per prudenza: la foreign key
     * garantisce che esista, ma il conto arriva da un altro flusso, e per un
     * istante i due possono non essere allineati.
     */
    val conto: Conto? = null,
    /** Per un trasferimento, il conto in cui arrivano i soldi. */
    val contoDestinazione: Conto? = null,
    /**
     * Come si legge l'importo da dove si sta guardando: +1 entrano, -1 escono,
     * 0 si spostano e basta.
     *
     * Serve per i trasferimenti, che dipendono dal punto di vista: guardando
     * tutti i conti un prelievo non e' ne' piu' ne' meno, guardando i contanti
     * e' un piu', guardando la carta e' un meno. Calcolato qui perche' la
     * schermata non sa quale conto e' scelto, e non deve doverlo sapere per
     * disegnare una riga.
     */
    val segno: Int = 0
)

/** Un conto con il suo saldo di adesso: saldo iniziale piu' le sue operazioni. */
data class SaldoConto(
    val conto: Conto,
    val saldoCentesimi: Long
)

/**
 * Le scelte di chi guarda, piu' i conti: tutto quello che decide *cosa*
 * mostrare, separato dai dati da mostrare. Esiste solo perche' combine prende
 * al massimo cinque flussi con i loro tipi.
 */
private data class Vista(
    val periodo: Periodo,
    val scostamento: Int,
    val conti: List<Conto>,
    val contoScelto: Long?
)

/**
 * Il conto da proporre nel form di un'operazione nuova.
 *
 * Se si sta guardando un conto, quello: chi filtra sui contanti e tocca
 * "Addebito" sta quasi certamente spendendo contanti. Altrimenti il conto
 * dell'ultima operazione scritta a mano, perche' chi paga con la carta tende a
 * pagare con la carta anche la volta dopo.
 *
 * "Scritta a mano" conta: l'ultima operazione registrata puo' essere lo
 * stipendio generato stamattina da una ricorrenza, e proporre il suo conto
 * vorrebbe dire rispondere a un'abitudine che non e' dell'utente.
 *
 * Si ricava dai dati invece di salvarlo da qualche parte: un valore salvato
 * andrebbe tenuto in pari (con le eliminazioni, gli import, gli archivi),
 * uno ricavato e' giusto per costruzione.
 */
internal fun contoDaProporre(scelto: Long?, movimenti: List<Movimento>, attivi: List<Conto>): Long {
    if (scelto != null) return scelto
    // Solo entrate e uscite. Non i trasferimenti: un prelievo parte dalla
    // carta, ma dopo averlo fatto si spende in contanti. E non le rettifiche:
    // sistemare il saldo della carta non dice niente su come si paghera' il
    // prossimo caffe'.
    val ultimo = movimenti
        .filter { it.ricorrenzaId == null && (it.tipo == Tipo.ENTRATA || it.tipo == Tipo.USCITA) }
        .maxByOrNull { it.id }?.contoId
    return ultimo?.takeIf { id -> attivi.any { it.id == id } }
        ?: attivi.firstOrNull()?.id
        ?: ID_CONTO_PRINCIPALE
}

data class GiornoDiMovimenti(
    val giorno: LocalDate,
    val voci: List<VoceMovimento>,
    /** Entrate meno uscite del giorno: puo' essere negativo. */
    val nettoCentesimi: Long
)

/**
 * Una voce dell'elenco per categoria: il totale in testa, le operazioni dentro.
 *
 * Riguarda **solo il periodo mostrato**, ed e' un vincolo, non una scelta di
 * comodo: il numero in testa e le righe che si aprono sotto devono tornare.
 * Un gruppo che dicesse "Casa 24,00 €" e aprendosi mostrasse anche le spese di
 * marzo sarebbe una somma che non fa il suo totale.
 *
 * Ci sono anche gli accrediti e le uscite senza categoria, che nell'anello non
 * hanno una fetta: qui pero' l'elenco prende il posto della lista completa, e
 * un'operazione che non compare in nessuno dei due modi di guardare sarebbe
 * un'operazione sparita.
 */
data class GruppoCategoria(
    /**
     * Che cosa distingue questo gruppo dagli altri: l'id della categoria,
     * oppure una delle due chiavi finte qui sotto. Serve come `key` della lista
     * e per ricordare quali tendine sono aperte.
     */
    val chiave: Long,
    /** Null nei due gruppi che una categoria non ce l'hanno. */
    val categoria: Categoria?,
    val tipo: Tipo,
    val totaleCentesimi: Long,
    /**
     * Quanto pesa sul totale uscito nel periodo. Null sugli accrediti, dove la
     * domanda non ha senso: non sono una parte di quello che e' uscito.
     */
    val percentuale: Int?,
    /** Le operazioni del gruppo, dalla piu' recente. */
    val voci: List<VoceMovimento>
)

/**
 * Le chiavi dei due gruppi che non corrispondono a una categoria.
 *
 * Negative perche' gli id veri li assegna Room e partono da 1: cosi' non
 * possono mai accavallarsi, senza bisogno di controllare niente.
 */
const val CHIAVE_ACCREDITI = -1L
const val CHIAVE_SENZA_CATEGORIA = -2L
const val CHIAVE_TRASFERIMENTI = -3L
const val CHIAVE_RETTIFICHE = -4L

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
 * Come sta andando il periodo mostrato rispetto a quello prima.
 *
 * Esiste perche' «886,31 €» non dice se e' tanto: un numero da solo non si
 * giudica, si giudica rispetto a qualcosa, e l'unico qualcosa che l'app
 * conosce gia' e' il periodo precedente.
 *
 * Costa quasi niente: il totale del periodo prima veniva calcolato comunque
 * per disegnare l'anello sbiadito di fianco nel carosello (vedi `viste`), e
 * fino a ieri veniva buttato via.
 *
 * Riguarda le sole USCITE. Confrontare il saldo non avrebbe senso — quello
 * viene da sempre e non appartiene a un periodo — e confrontare gli accrediti
 * direbbe quasi sempre "uguale allo stipendio del mese scorso".
 */
data class ConfrontoPeriodo(
    /**
     * Quanto e' uscito in piu' (positivo) o in meno (negativo) del periodo
     * precedente, in centesimi.
     */
    val differenzaCentesimi: Long,
    /**
     * La stessa differenza in percentuale sul periodo precedente.
     *
     * Null quando prima non era uscito niente: da zero non esiste una
     * variazione percentuale, e scrivere "+100%" direbbe che e' raddoppiato
     * qualcosa che non c'era. In quel caso la schermata mostra l'importo, che
     * invece si puo' sempre dire.
     */
    val variazionePercento: Int?
)

/**
 * Di quanto e' cambiato un totale rispetto a quello di prima, in percentuale.
 *
 * Null e non zero quando prima era zero: sono due risposte diverse, e "0%"
 * vorrebbe dire "non e' cambiato niente", che e' falso proprio nel caso in cui
 * si e' passati da niente a qualcosa.
 */
internal fun variazionePercento(prima: Long, dopo: Long): Int? =
    if (prima <= 0L) null else ((dopo - prima) * 100.0 / prima).roundToInt()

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
    /**
     * Le operazioni del periodo raggruppate per categoria, dalla piu' costosa.
     *
     * E' l'altra faccia di `giorni`: gli stessi soldi visti per dove sono
     * andati invece che per quando. Il pannello mostra l'una o l'altra.
     */
    val gruppiDelPeriodo: List<GruppoCategoria> = emptyList(),
    /** Categorie in cui nel periodo non e' uscito nulla: non hanno una fetta. */
    val categorieSenzaUscite: List<Categoria> = emptyList(),
    val totaleUscitePeriodo: Long = 0,
    /**
     * Il confronto con il periodo prima, o null quando non si puo' fare.
     *
     * Null non e' "zero differenza": vuol dire che un periodo precedente non
     * c'e'. Sul primo periodo in cui l'app e' stata usata, «−100% rispetto al
     * mese scorso» sarebbe una bugia — non hai speso meno, e' che l'app non
     * c'era. Nessun confronto e' la risposta giusta, e la riga sparisce.
     */
    val confronto: ConfrontoPeriodo? = null,
    /**
     * Gli accrediti del periodo. Sta accanto alle uscite al centro dell'anello:
     * sono due grandezze dello stesso arco di tempo, mentre il saldo viene da
     * sempre ed e' un'altra cosa. E' anche il motivo per cui il saldo non
     * segue il filtro: cambiare periodo non cambia quanto hai sul conto.
     */
    val totaleAccreditiPeriodo: Long = 0,
    /**
     * Le categorie che il form puo' proporre, gia' divise per verso.
     *
     * Divise qui e non nel composable perche' il corpo di un composable rigira
     * a ogni ricomposizione (regola 3), e perche' il form deve poter passare da
     * un elenco all'altro senza ricalcolare niente: il verso si cambia con un
     * pulsante mentre il form e' aperto.
     *
     * Una categoria con verso ENTRAMBI sta in tutte e due le liste. E' l'unico
     * posto in cui una categoria compare due volte, ed e' voluto: sono due
     * domande diverse ("cosa posso scegliere per un'uscita", "per un'entrata")
     * a cui la stessa categoria risponde di si'.
     */
    val categoriePerUscita: List<Categoria> = emptyList(),
    val categoriePerEntrata: List<Categoria> = emptyList(),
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
    val viste: List<VistaPeriodo> = emptyList(),
    /** I conti che si possono scegliere: nel selettore in cima e nel form. */
    val contiAttivi: List<Conto> = emptyList(),
    /** Gli stessi, con il saldo di ciascuno, per il menu del selettore. */
    val saldiConti: List<SaldoConto> = emptyList(),
    /**
     * Il conto che si sta guardando, o null per tutti. Quando e' scelto, saldo,
     * anello ed elenco riguardano solo lui.
     *
     * Il conto intero e non l'id: il titolo in cima ne mostra il nome, e
     * cercarlo nella lista toccherebbe al composable (regola 3).
     */
    val contoScelto: Conto? = null,
    /**
     * Il saldo di tutti i conti insieme, archiviati compresi, qualunque conto
     * si stia guardando: e' la cifra accanto a "Tutti i conti" nel menu. Non e'
     * la somma di `saldiConti`, che contiene solo quelli in uso.
     */
    val saldoDiTutti: Long = 0,
    /** Vedi `contoDaProporre`. */
    val contoProposto: Long = ID_CONTO_PRINCIPALE
) {
    /**
     * Se mostrare il selettore dei conti e la scelta nel form. Con un conto
     * solo non c'e' niente da scegliere, e chi i conti non li usa non deve
     * accorgersi che esistono.
     */
    val piuConti: Boolean get() = contiAttivi.size > 1
}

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
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /**
     * I conti, con il loro saldo iniziale.
     *
     * E' un flusso e non una lista perche' l'utente puo' cambiarli mentre
     * guarda la schermata, e il saldo deve aggiornarsi da solo come per
     * qualunque altro dato: non esiste da nessuna parte un "ricarica" (vedi
     * CLAUDE.md).
     *
     * Sta **dopo** il dispatcher, che di suo verrebbe per ultimo: i test lo
     * passano per posizione, e infilarsi in mezzo avrebbe voluto dire
     * riscrivere venti righe di test per un parametro che a quei test non
     * interessa. Il valore predefinito serve alla stessa cosa.
     */
    private val conti: Flow<List<Conto>> = flowOf(emptyList())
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

    /**
     * Il conto che il selettore in cima sta mostrando. null = tutti.
     *
     * Come il periodo, e' un flusso che rientra nel calcolo: sceglierne uno
     * ricalcola saldo, anello ed elenco per la stessa strada dei dati veri.
     */
    private val contoScelto = MutableStateFlow<Long?>(null)

    val stato: StateFlow<StatoConto> =
        combine(
            movimentoDao.osservaTutti(),
            categoriaDao.osservaTutte(),
            ricorrenzaDao.osservaTutte(),
            giornoCorrente(),
            // Le scelte della vista viaggiano insieme ai conti, perche' combine
            // prende al massimo cinque flussi con i loro tipi.
            combine(periodoScelto, scostamento, conti, contoScelto) { periodo, quanti, conti, scelto ->
                Vista(periodo, quanti, conti, scelto)
            }
        ) { movimenti, categorie, ricorrenze, oggi, vista ->
            // Un conto archiviato non si puo' scegliere dal selettore. Se lo e'
            // diventato mentre era scelto, si torna a tutti: altrimenti si
            // resterebbe su una vista che nessun pulsante permette di lasciare.
            val scelto = vista.contoScelto?.takeIf { id ->
                vista.conti.any { it.id == id && !it.archiviato }
            }

            // Il filtro sta QUI, prima di calcola(), e non dentro: cosi' saldo,
            // anello, confronto ed elenco guardano per forza le stesse righe.
            // Filtrare ogni pezzo per conto suo vorrebbe dire prima o poi
            // dimenticarne uno, e un anello di tutti i conti sopra un elenco
            // dei soli contanti.
            //
            // tocca() e non contoId: un trasferimento verso i contanti e' una
            // riga dei contanti anche se e' partito dalla carta.
            val visibili = if (scelto == null) movimenti else movimenti.filter { it.tocca(scelto) }

            val calcolato = calcola(
                visibili, categorie, ricorrenze, vista.conti, oggi, vista.periodo, vista.scostamento,
                scelto
            )

            // Il saldo iniziale si somma QUI e non dentro calcola(): non e' un
            // movimento, non ha una data e non deve entrare in nessun totale del
            // periodo (regola 36). E' solo il punto da cui il conto parte, e
            // sommarlo fuori rende impossibile che finisca in una fetta
            // dell'anello. Con un conto scelto si somma solo il suo.
            val iniziale = vista.conti
                .filter { scelto == null || it.id == scelto }
                .sumOf { it.saldoInizialeCentesimi }

            val attivi = vista.conti.filterNot { it.archiviato }
            val saldoDiTutti = vista.conti.sumOf { it.saldoInizialeCentesimi } +
                movimenti.sumOf { it.conSegno() }

            calcolato.copy(
                saldoCentesimi = calcolato.saldoCentesimi + iniziale,
                contiAttivi = attivi,
                saldiConti = attivi.map { conto ->
                    SaldoConto(
                        conto,
                        // Un giro su tutte le operazioni per conto, invece di
                        // un groupBy per contoId: un trasferimento sta in due
                        // conti, e il groupBy lo metterebbe solo nel primo.
                        // I conti sono una manciata, il costo non si vede.
                        conto.saldoInizialeCentesimi + movimenti.sumOf { it.effettoSu(conto.id) }
                    )
                },
                contoScelto = attivi.firstOrNull { it.id == scelto },
                saldoDiTutti = saldoDiTutti,
                contoProposto = contoDaProporre(scelto, movimenti, attivi)
            )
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
        conti: List<Conto>,
        oggi: LocalDate,
        periodo: Periodo,
        scostamento: Int,
        /** Il conto da cui si guarda, o null per tutti: decide il segno dei trasferimenti. */
        scelto: Long? = null
    ): StatoConto {
        val segnato: (Movimento) -> Long = { m -> if (scelto == null) m.conSegno() else m.effettoSu(scelto) }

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
        //
        // L'indice le contiene TUTTE, archiviate comprese: e' quello che fa
        // trovare la sua categoria a una spesa di marzo anche dopo che e'
        // stata archiviata. Le archiviate restano fuori solo da cio' che si
        // propone (`inUso`), mai da cio' che si racconta.
        val categoriaPerId = categorie.associateBy { it.id }
        val inUso = categorie.filterNot { it.archiviata }
        val ricorrenzaPerId = ricorrenze.associateBy { it.id }
        val contoPerId = conti.associateBy { it.id }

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

        // Da un movimento alla riga pronta da mostrare. Sta in una variabile
        // perche' serve a tutt'e due gli elenchi (per giorno e per categoria) e
        // deve dare esattamente la stessa cosa: sono le stesse operazioni
        // guardate da due parti, non due liste diverse.
        val voceDi: (Movimento) -> VoceMovimento = { movimento ->
            VoceMovimento(
                movimento = movimento,
                categoria = movimento.categoriaId?.let { categoriaPerId[it] },
                ricorrenza = movimento.ricorrenzaId?.let { ricorrenzaPerId[it] },
                conto = contoPerId[movimento.contoId],
                contoDestinazione = movimento.contoDestinazioneId?.let { contoPerId[it] },
                segno = segnato(movimento).sign
            )
        }

        return StatoConto(
            saldoCentesimi = movimenti.sumOf(segnato),
            giorni = perGiorno.map { (giorno, delGiorno) ->
                GiornoDiMovimenti(
                    giorno = giorno,
                    voci = delGiorno.map(voceDi),
                    nettoCentesimi = delGiorno.sumOf(segnato)
                )
            },
            usciteDelPeriodo = totaliPerCategoria.sortedByDescending { it.totaleCentesimi },
            usciteInOrdine = vistaCorrente.uscite,
            gruppiDelPeriodo = gruppiDi(
                delPeriodo = movimentiDelPeriodo(perGiorno, periodo, riferimento),
                categoriaPerId = categoriaPerId,
                voceDi = voceDi,
                totaleUscite = vistaCorrente.totaleUscite
            ),
            // Solo fra quelle che a un'uscita servono davvero: una categoria di
            // sole entrate non ha una fetta che manca, non ne puo' avere una, e
            // comparire fra le "non ancora usate" la farebbe sembrare una spesa
            // che non si e' ancora fatta.
            //
            // Ne' fra le archiviate: quelle hanno smesso di aspettare una spesa.
            categorieSenzaUscite = inUso
                .filter { it.verso.vaBenePer(Tipo.USCITA) }
                .filterNot { it.id in conUscite },
            totaleUscitePeriodo = vistaCorrente.totaleUscite,
            confronto = confrontoCon(
                corrente = vistaCorrente,
                precedente = viste.firstOrNull { it.scostamento == scostamento - 1 },
                // "C'era gia' qualcosa prima?" si chiede ai giorni, non ai
                // totali: un periodo precedente con zero uscite puo' voler dire
                // due cose opposte — non hai speso, oppure l'app non c'era
                // ancora — e solo la prima merita un confronto.
                cEraStoriaPrima = perGiorno.keys.any { it.isBefore(periodo.inizioA(riferimento)) }
            ),
            totaleAccreditiPeriodo = vistaCorrente.totaleAccrediti,
            categoriePerUscita = inUso.filter { it.verso.vaBenePer(Tipo.USCITA) },
            categoriePerEntrata = inUso.filter { it.verso.vaBenePer(Tipo.ENTRATA) },
            oggi = oggi,
            periodo = periodo,
            scostamento = scostamento,
            riferimento = riferimento,
            viste = viste
        )
    }

    /**
     * Il confronto fra le uscite del periodo mostrato e quelle del precedente.
     *
     * Restituisce null in due casi diversi che a schermo si vedono uguali (la
     * riga non c'e'), ma che qui vanno tenuti distinti:
     *
     * - il periodo precedente non e' stato calcolato. Non capita oggi, perche'
     *   `viste` lo contiene sempre, ma dipendere da quel dettaglio di un'altra
     *   funzione sarebbe fragile;
     * - prima di questo periodo non c'e' nessuna operazione. E' il primo
     *   periodo in cui l'app e' stata usata, e non ha un "prima" con cui
     *   misurarsi. Dire «−100%» sarebbe raccontare come un risparmio il fatto
     *   che l'app non era installata.
     */
    private fun confrontoCon(
        corrente: VistaPeriodo,
        precedente: VistaPeriodo?,
        cEraStoriaPrima: Boolean
    ): ConfrontoPeriodo? {
        if (precedente == null || !cEraStoriaPrima) return null

        return ConfrontoPeriodo(
            differenzaCentesimi = corrente.totaleUscite - precedente.totaleUscite,
            variazionePercento = variazionePercento(
                prima = precedente.totaleUscite,
                dopo = corrente.totaleUscite
            )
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
        val delPeriodo = movimentiDelPeriodo(perGiorno, periodo, riferimento)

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

    /**
     * I movimenti che cadono nel periodo, dal piu' recente.
     *
     * Una funzione sola e non due filtri uguali scritti in due posti: i totali
     * dell'anello e le righe della tendina devono rispondere alla stessa
     * domanda, altrimenti aprendo un gruppo si vedrebbero righe che nel totale
     * in testa non ci sono.
     *
     * L'ordine e' quello che arriva dal DAO (data DESC, id DESC): groupBy
     * conserva l'ordine di arrivo, e flatten quello dei gruppi.
     */
    private fun movimentiDelPeriodo(
        perGiorno: Map<LocalDate, List<Movimento>>,
        periodo: Periodo,
        riferimento: LocalDate
    ): List<Movimento> =
        perGiorno
            .filterKeys { periodo.contiene(it, riferimento) }
            .values
            .flatten()

    /**
     * Le operazioni del periodo raggruppate per dove sono andate.
     *
     * L'ordine e' quello che serve a rispondere a "in cosa se ne va di piu'":
     * gli accrediti in cima, perche' sono l'altra cosa (soldi entrati, non
     * spesi, e non hanno una classifica), poi le uscite dalla piu' cara alla
     * piu' piccola.
     *
     * Le uscite senza categoria stanno nella stessa classifica delle altre, e
     * non in fondo: sono spese come tutte, e nasconderle in coda vorrebbe dire
     * far sparire dall'occhio proprio quelle a cui manca qualcosa.
     */
    private fun gruppiDi(
        delPeriodo: List<Movimento>,
        categoriaPerId: Map<Long, Categoria>,
        voceDi: (Movimento) -> VoceMovimento,
        totaleUscite: Long
    ): List<GruppoCategoria> {
        // Un gruppo per tipo e non una partition in due: con due, i
        // trasferimenti e le rettifiche sarebbero finiti in quello "non
        // entrate", cioe' fra le spese.
        val perTipo = delPeriodo.groupBy { it.tipo }
        val entrate = perTipo[Tipo.ENTRATA].orEmpty()
        val uscite = perTipo[Tipo.USCITA].orEmpty()
        val trasferimenti = perTipo[Tipo.TRASFERIMENTO].orEmpty()
        val rettifiche = perTipo[Tipo.RETTIFICA].orEmpty()

        val gruppiUscite = uscite
            // La chiave e' la categoria gia' risolta e non il suo id: una
            // categoria eliminata lascia l'id valorizzato ma non trova piu'
            // niente, e va nello stesso gruppo di chi la categoria non l'ha mai
            // avuta, che e' quello che l'utente vede ("Senza categoria").
            .groupBy { movimento -> movimento.categoriaId?.let { categoriaPerId[it] } }
            .map { (categoria, suoi) ->
                val totale = suoi.sumOf { it.importoCentesimi }
                GruppoCategoria(
                    chiave = categoria?.id ?: CHIAVE_SENZA_CATEGORIA,
                    categoria = categoria,
                    tipo = Tipo.USCITA,
                    totaleCentesimi = totale,
                    percentuale = quotaPercento(totale, totaleUscite),
                    voci = suoi.map(voceDi)
                )
            }
            .sortedByDescending { it.totaleCentesimi }

        return buildList {
            if (entrate.isNotEmpty()) {
                add(
                    GruppoCategoria(
                        chiave = CHIAVE_ACCREDITI,
                        categoria = null,
                        tipo = Tipo.ENTRATA,
                        totaleCentesimi = entrate.sumOf { it.importoCentesimi },
                        percentuale = null,
                        voci = entrate.map(voceDi)
                    )
                )
            }
            addAll(gruppiUscite)
            // In fondo: non sono spese, e non hanno una classifica. Ma ci
            // devono essere, o guardando per categoria un prelievo sparirebbe
            // dall'elenco pur avendo cambiato il saldo di due conti.
            if (trasferimenti.isNotEmpty()) {
                add(
                    GruppoCategoria(
                        chiave = CHIAVE_TRASFERIMENTI,
                        categoria = null,
                        tipo = Tipo.TRASFERIMENTO,
                        totaleCentesimi = trasferimenti.sumOf { it.importoCentesimi },
                        percentuale = null,
                        voci = trasferimenti.map(voceDi)
                    )
                )
            }
            // In fondo anche loro, per la stessa ragione dei trasferimenti:
            // non sono spese, ma hanno cambiato il saldo, e un'operazione che
            // non compare in nessun elenco e' un'operazione sparita.
            if (rettifiche.isNotEmpty()) {
                add(
                    GruppoCategoria(
                        chiave = CHIAVE_RETTIFICHE,
                        categoria = null,
                        tipo = Tipo.RETTIFICA,
                        // Con il segno: due rettifiche, una in piu' e una in
                        // meno, si compensano, e il totale deve dirlo.
                        totaleCentesimi = rettifiche.sumOf { it.conSegno() },
                        percentuale = null,
                        voci = rettifiche.map(voceDi)
                    )
                )
            }
        }
    }

    fun registra(
        importoCentesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        data: Long,
        contoId: Long,
        /** Solo per un trasferimento: dove arrivano i soldi. */
        contoDestinazioneId: Long? = null
    ) {
        viewModelScope.launch {
            val nuovo = Movimento(
                    importoCentesimi = importoCentesimi,
                    tipo = tipo,
                    // Fino alla versione 4 qui c'era un
                    // `if (tipo == USCITA) categoriaId else null`, perche' le
                    // categorie erano di sola spesa e una sull'entrata sarebbe
                    // finita nell'anello falsandolo. Adesso l'anello filtra sul
                    // Tipo del movimento, quindi la categoria di un'entrata non
                    // ci arriva comunque e puo' essere tenuta.
                    categoriaId = categoriaId,
                    nota = nota.trim(),
                    data = data,
                    contoId = contoId,
                    contoDestinazioneId = contoDestinazioneId
                ).coerente() ?: return@launch
            movimentoDao.inserisci(nuovo)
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
     * La categoria arriva gia' buona dal form, che propone solo quelle del verso
     * scelto e la azzera quando il verso cambia sotto: qui non si corregge piu'
     * niente. Prima c'era un `if (tipo == USCITA) categoriaId else null`, che
     * serviva quando le entrate una categoria non potevano averla.
     */
    fun modifica(
        originale: Movimento,
        importoCentesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        data: Long,
        // Il predefinito e' il conto che l'operazione ha gia', non il
        // principale: chi chiama senza dirlo sta correggendo altro, e spostare
        // una spesa su un altro conto di nascosto cambierebbe due saldi.
        contoId: Long = originale.contoId,
        contoDestinazioneId: Long? = originale.contoDestinazioneId
    ) {
        viewModelScope.launch {
            val corretto = originale.copy(
                importoCentesimi = importoCentesimi,
                tipo = tipo,
                categoriaId = categoriaId,
                nota = nota.trim(),
                data = data,
                contoId = contoId,
                contoDestinazioneId = contoDestinazioneId
            ).coerente() ?: return@launch
            movimentoDao.aggiorna(corretto)
        }
    }

    /**
     * Quale conto guardare. null = tutti.
     *
     * Non tocca il periodo: passare dai contanti alla carta e' guardare lo
     * stesso mese da un'altra tasca, e ritrovarsi al mese corrente sarebbe
     * perdere il posto.
     */
    fun scegliConto(id: Long?) {
        contoScelto.value = id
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
         * dell'esistenza di Room e del DataStore.
         */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                )
                val db = AppDatabase.get(application)
                SpeseViewModel(
                    movimentoDao = db.movimentoDao(),
                    categoriaDao = db.categoriaDao(),
                    ricorrenzaDao = db.ricorrenzaDao(),
                    conti = db.contoDao().osservaTutti()
                )
            }
        }
    }
}
