package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.withTransaction
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.GeneratoreRicorrenze
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.giornoCorrente
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.Tipo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Una ricorrenza con la sua categoria gia' risolta, come per i movimenti. */
data class VoceRicorrenza(
    val ricorrenza: Ricorrenza,
    val categoria: Categoria?
) {
    val prossimoGiorno: LocalDate get() = LocalDate.ofEpochDay(ricorrenza.prossimoGiorno)
}

data class StatoRicorrenze(
    val voci: List<VoceRicorrenza> = emptyList(),
    /** Serve al form per far scegliere la categoria. */
    val categorie: List<Categoria> = emptyList(),
    /**
     * Che giorno e'. Arriva da qui e non da `LocalDate.now()` dentro il form:
     * il corpo di un composable rigira quando gli pare, e leggere l'orologio
     * li' dentro dipende dal momento del ridisegno (regola 3). Serve al form
     * per la data di partenza di una regola nuova, per il limite all'indietro
     * e per l'avviso sulle scadenze arretrate.
     */
    val oggi: LocalDate = LocalDate.now()
)

class RicorrenzeViewModel(
    private val ricorrenzaDao: RicorrenzaDao,
    private val categoriaDao: CategoriaDao,
    /**
     * Serve a far valere subito una regola che parte oggi o da una data
     * passata. Senza, l'utente creerebbe l'affitto di questo mese e non
     * vedrebbe succedere niente fino alla prossima apertura dell'app: il
     * generatore normalmente gira solo all'avvio.
     */
    private val generatore: GeneratoreRicorrenze,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    val stato: StateFlow<StatoRicorrenze> =
        combine(
            ricorrenzaDao.osservaTutte(),
            categoriaDao.osservaTutte(),
            giornoCorrente()
        ) { ricorrenze, categorie, oggi ->
            val categoriaPerId = categorie.associateBy { it.id }
            StatoRicorrenze(
                voci = ricorrenze.map { regola ->
                    VoceRicorrenza(regola, regola.categoriaId?.let { categoriaPerId[it] })
                },
                categorie = categorie,
                oggi = oggi
            )
        }
            .flowOn(dispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = StatoRicorrenze()
            )

    /**
     * Crea una regola che parte da una certa data.
     *
     * La data e' la PRIMA scadenza, non "da quando vale": se e' nel passato, il
     * generatore recuperera' tutte le scadenze da li' a oggi. E' voluto ed e'
     * l'unico modo per inserire un affitto che si paga dal mese scorso, ma e'
     * anche il motivo per cui il form non lascia scegliere date remote.
     */
    fun crea(
        importoCentesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        frequenza: Frequenza,
        primaScadenza: LocalDate
    ) {
        viewModelScope.launch {
            ricorrenzaDao.inserisci(
                Ricorrenza(
                    importoCentesimi = importoCentesimi,
                    tipo = tipo,
                    // Come in registra(): un accredito non ha una categoria di
                    // spesa, o le operazioni generate falserebbero il grafico.
                    categoriaId = if (tipo == Tipo.USCITA) categoriaId else null,
                    nota = nota.trim(),
                    frequenza = frequenza,
                    prossimoGiorno = primaScadenza.toEpochDay()
                )
            )

            // Subito dopo l'inserimento, non prima: se la prima scadenza e' oggi
            // o e' passata, le operazioni devono comparire adesso. Ripeterlo non
            // fa danni, il generatore e' idempotente.
            generatore.generaFinoA(LocalDate.now())
        }
    }

    /**
     * Riscrive una regola gia' esistente.
     *
     * **Vale da adesso in poi.** Le operazioni gia' generate non si toccano:
     * non sono una previsione, sono soldi che si sono davvero mossi, e
     * riscriverle cambierebbe la storia di mesi gia' chiusi. Alzare l'affitto
     * da 800 a 850 vuol dire che il prossimo sara' 850, non che quelli
     * dell'anno scorso lo siano sempre stati.
     *
     * Per questo qui non c'e' nessun ricalcolo all'indietro: e' un aggiornamento
     * della riga della regola e basta.
     *
     * `prossimaScadenza` puo' solo essere spostata in avanti, e il form lo
     * impedisce gia' a monte: portarla indietro rimetterebbe "da fare" delle
     * scadenze gia' registrate, e alla prima passata del generatore
     * comparirebbero i doppioni che tutto il meccanismo esiste per evitare
     * (vedi regola 17). Il controllo sta anche qui perche' e' un invariante del
     * modello, non una gentilezza dell'interfaccia.
     */
    fun modifica(
        originale: Ricorrenza,
        importoCentesimi: Long,
        tipo: Tipo,
        categoriaId: Long?,
        nota: String,
        frequenza: Frequenza,
        prossimaScadenza: LocalDate
    ) {
        viewModelScope.launch {
            val giorno = maxOf(prossimaScadenza.toEpochDay(), originale.prossimoGiorno)
            ricorrenzaDao.aggiorna(
                originale.copy(
                    importoCentesimi = importoCentesimi,
                    tipo = tipo,
                    categoriaId = if (tipo == Tipo.USCITA) categoriaId else null,
                    nota = nota.trim(),
                    frequenza = frequenza,
                    prossimoGiorno = giorno
                )
            )
        }
    }

    /**
     * Accende o spegne una regola.
     *
     * Spegnere e' diverso da eliminare: la regola resta com'e' e riaccenderla
     * la fa ripartire dalla scadenza dove si era fermata. E' cio' che serve per
     * un abbonamento sospeso, dove eliminare e ricreare perderebbe l'importo,
     * la categoria e la cadenza.
     */
    fun cambiaAttiva(ricorrenza: Ricorrenza, attiva: Boolean) {
        viewModelScope.launch {
            ricorrenzaDao.aggiorna(ricorrenza.copy(attiva = attiva))
        }
    }

    /**
     * Elimina la regola. Le operazioni gia' generate restano.
     *
     * Non e' una svista: quei soldi sono usciti davvero, e cancellarli
     * riscriverebbe la storia del conto. La regola e' lo stampo, non le copie.
     */
    fun elimina(ricorrenza: Ricorrenza) {
        viewModelScope.launch { ricorrenzaDao.elimina(ricorrenza) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                )
                val db = AppDatabase.get(application)
                RicorrenzeViewModel(
                    ricorrenzaDao = db.ricorrenzaDao(),
                    categoriaDao = db.categoriaDao(),
                    generatore = GeneratoreRicorrenze(
                        ricorrenzaDao = db.ricorrenzaDao(),
                        movimentoDao = db.movimentoDao(),
                        inTransazione = { blocco -> db.withTransaction { blocco() } }
                    )
                )
            }
        }
    }
}
