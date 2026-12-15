package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.Verso
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Una categoria con quante operazioni la stanno usando.
 *
 * Il numero non e' un dettaglio decorativo: e' cio' che decide se la categoria
 * si elimina o si archivia, e va detto all'utente prima che provi.
 */
data class VoceCategoria(
    val categoria: Categoria,
    val operazioni: Int,
    /** Le regole accese che scrivono in questa categoria. */
    val ricorrenzeAttive: Int = 0
) {
    /**
     * Si cancella davvero solo una categoria che nessuna operazione usa.
     *
     * Una in uso si archivia: cancellandola, le sue operazioni finirebbero in
     * "Senza categoria" anche nei mesi passati (vedi Categoria.archiviata).
     */
    val eliminabile: Boolean get() = operazioni == 0

    /**
     * Si archivia una categoria su cui non gira nessuna regola accesa.
     *
     * Come per i conti (VoceConto.archiviabile): archiviata, la categoria non
     * e' piu' proposta da nessun form, e una ricorrenza accesa continuerebbe
     * a scriverci dentro di nascosto. Prima si spegne o si sposta la regola.
     */
    val archiviabile: Boolean get() = ricorrenzeAttive == 0
}

data class StatoCategorie(
    val voci: List<VoceCategoria> = emptyList()
)

/**
 * La schermata di gestione delle categorie.
 *
 * Ha un ViewModel suo e non un pezzo di SpeseViewModel perche' guarda gli stessi
 * dati con un'altra domanda: li' interessa quanto si e' speso questo mese, qui
 * quante operazioni esistono da sempre in ogni categoria. Metterle insieme
 * significherebbe far calcolare alla schermata principale roba che non mostra.
 */
class CategorieViewModel(
    private val movimentoDao: MovimentoDao,
    private val categoriaDao: CategoriaDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /**
     * Dopo il dispatcher e con un valore predefinito, come i conti in
     * RicorrenzeViewModel: i test che non parlano di ricorrenze non lo passano.
     */
    private val ricorrenze: Flow<List<Ricorrenza>> = flowOf(emptyList())
) : ViewModel() {

    val stato: StateFlow<StatoCategorie> =
        combine(
            categoriaDao.osservaTutte(),
            movimentoDao.osservaTutti(),
            ricorrenze
        ) { categorie, movimenti, regole ->
            // Un conteggio solo per tutte le categorie, invece di riscorrere la
            // lista dei movimenti una volta per categoria.
            val usi: Map<Long?, Int> = movimenti.groupingBy { it.categoriaId }.eachCount()
            val regoleAccese: Map<Long?, Int> =
                regole.filter { it.attiva }.groupingBy { it.categoriaId }.eachCount()

            StatoCategorie(
                voci = categorie
                    .map { categoria ->
                        VoceCategoria(
                            categoria,
                            operazioni = usi[categoria.id] ?: 0,
                            ricorrenzeAttive = regoleAccese[categoria.id] ?: 0
                        )
                    }
                    // In fondo le archiviate, come per i conti: restano in
                    // elenco per poterle riattivare, ma non in mezzo a quelle
                    // in uso. sortedBy e' stabile, l'ordine resta quello scelto.
                    .sortedBy { it.categoria.archiviata }
            )
        }
            .flowOn(dispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = StatoCategorie()
            )

    /**
     * Crea una categoria nuova, in fondo all'ordine esistente.
     *
     * L'ordine deciso qui e' quello con cui le fette si dispongono sull'anello:
     * accodare invece di infilarsi in mezzo evita che creare una categoria
     * rimescoli le posizioni di tutte le altre, che l'utente ha imparato a
     * riconoscere a colpo d'occhio.
     */
    fun crea(nome: String, icona: String, coloreArgb: Int, verso: Verso = Verso.USCITA) {
        viewModelScope.launch {
            val ultimo = stato.value.voci.maxOfOrNull { it.categoria.ordine } ?: -1
            categoriaDao.inserisci(
                Categoria(
                    nome = nome.trim(),
                    icona = icona,
                    coloreArgb = coloreArgb,
                    ordine = ultimo + 1,
                    verso = verso
                )
            )
        }
    }

    /**
     * `archiviata` non passa di qui ma da `archivia`, come per i conti: ha un
     * vincolo suo (le ricorrenze accese), e un form che salva una copia vecchia
     * della categoria non deve poterlo scavalcare o annullare.
     */
    fun aggiorna(categoria: Categoria) {
        viewModelScope.launch {
            val attuale = stato.value.voci.firstOrNull { it.categoria.id == categoria.id }
                ?: return@launch
            categoriaDao.aggiorna(
                categoria.copy(
                    nome = categoria.nome.trim(),
                    archiviata = attuale.categoria.archiviata
                )
            )
        }
    }

    /**
     * Archivia o riattiva una categoria.
     *
     * Archiviare e' il "elimina" di una categoria in uso: le operazioni gia'
     * fatte la tengono, e i mesi passati restano come erano.
     */
    fun archivia(categoria: Categoria, archiviata: Boolean) {
        viewModelScope.launch {
            val voce = stato.value.voci.firstOrNull { it.categoria.id == categoria.id }
                ?: return@launch
            // Riattivare si puo' sempre; archiviare solo se e' permesso.
            if (archiviata && !voce.archiviabile) return@launch
            categoriaDao.aggiorna(voce.categoria.copy(archiviata = archiviata))
        }
    }

    /**
     * Elimina una categoria, ma solo se non la usa nessuna operazione.
     *
     * Il controllo sta qui e non solo nella schermata: la schermata puo'
     * nascondere il pulsante, ma e' questo il punto in cui l'invariante o si
     * tiene o si perde. Senza, basterebbe una futura scorciatoia (un menu, un
     * gesto) per svuotare la categoria di dodici operazioni senza accorgersene.
     */
    fun elimina(categoria: Categoria) {
        viewModelScope.launch {
            val voce = stato.value.voci.firstOrNull { it.categoria.id == categoria.id }
            if (voce != null && voce.eliminabile) {
                categoriaDao.elimina(categoria)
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
                CategorieViewModel(
                    db.movimentoDao(),
                    db.categoriaDao(),
                    ricorrenze = db.ricorrenzaDao().osservaTutte()
                )
            }
        }
    }
}

/**
 * Se un nome e' utilizzabile per questa categoria.
 *
 * Due categorie con lo stesso nome sarebbero indistinguibili nella legenda e
 * nella lista delle operazioni, dove del colore non c'e' traccia. Il confronto
 * ignora maiuscole e spazi ai bordi, perche' "casa " e "Casa" sono lo stesso
 * nome per chiunque tranne che per il compilatore.
 *
 * `sePropria` e' l'id della categoria che si sta modificando: il suo stesso nome
 * non deve risultare occupato, altrimenti non si potrebbe cambiarne il colore
 * senza rinominarla.
 */
fun List<VoceCategoria>.nomeLibero(nome: String, sePropria: Long? = null): Boolean {
    val pulito = nome.trim()
    if (pulito.isEmpty()) return false
    return none {
        it.categoria.id != sePropria && it.categoria.nome.equals(pulito, ignoreCase = true)
    }
}
