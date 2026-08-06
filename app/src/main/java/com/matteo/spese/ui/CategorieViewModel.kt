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
import com.matteo.spese.data.Verso
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Una categoria con quante operazioni la stanno usando.
 *
 * Il numero non e' un dettaglio decorativo: e' cio' che decide se la categoria
 * si puo' eliminare, e va detto all'utente prima che provi.
 */
data class VoceCategoria(
    val categoria: Categoria,
    val operazioni: Int
) {
    /**
     * Una categoria in uso non si elimina: le sue operazioni resterebbero senza,
     * e oggi non c'e' modo di riassegnarle (le operazioni si creano e si
     * cancellano, non si modificano).
     */
    val eliminabile: Boolean get() = operazioni == 0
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
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    val stato: StateFlow<StatoCategorie> =
        combine(
            categoriaDao.osservaTutte(),
            movimentoDao.osservaTutti()
        ) { categorie, movimenti ->
            // Un conteggio solo per tutte le categorie, invece di riscorrere la
            // lista dei movimenti una volta per categoria.
            val usi: Map<Long?, Int> = movimenti.groupingBy { it.categoriaId }.eachCount()

            StatoCategorie(
                voci = categorie.map { categoria ->
                    VoceCategoria(categoria, usi[categoria.id] ?: 0)
                }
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

    fun aggiorna(categoria: Categoria) {
        viewModelScope.launch {
            categoriaDao.aggiorna(categoria.copy(nome = categoria.nome.trim()))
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
                CategorieViewModel(db.movimentoDao(), db.categoriaDao())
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
