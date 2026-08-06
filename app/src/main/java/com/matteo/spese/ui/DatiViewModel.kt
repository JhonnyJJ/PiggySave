package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.withTransaction
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.EsitoBackup
import com.matteo.spese.data.EsitoImportazione
import com.matteo.spese.data.EsitoMonefy
import com.matteo.spese.data.InTransazione
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.aCategoria
import com.matteo.spese.data.aMovimento
import com.matteo.spese.data.aRicorrenza
import com.matteo.spese.data.creaBackup
import com.matteo.spese.data.esportaCsv
import com.matteo.spese.data.importaCsv
import com.matteo.spese.data.importaOperazioni
import com.matteo.spese.data.leggiBackup
import com.matteo.spese.data.scrivi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Com'e' andata l'ultima operazione sui dati, da raccontare all'utente.
 *
 * E' uno stato e non una callback perche' il risultato deve sopravvivere alla
 * rotazione dello schermo: un import di duemila righe che finisce mentre il
 * telefono gira non deve perdere il suo resoconto.
 */
sealed interface EsitoDati {
    data object InCorso : EsitoDati
    data class Esportato(val quante: Int) : EsitoDati
    data class Importato(val esito: EsitoImportazione) : EsitoDati
    data class Ripristinato(val movimenti: Int, val categorie: Int, val ricorrenze: Int) : EsitoDati
    data class Svuotato(val quante: Int) : EsitoDati
    data object FileNonValido : EsitoDati
    data class VersioneTroppoNuova(val versione: Int) : EsitoDati
    data class Fallito(val messaggio: String) : EsitoDati
}

/**
 * Esportare e importare.
 *
 * **Il file non lo apre questo ViewModel.** Riceve due lambde, una che legge e
 * una che scrive, e chi lo chiama le costruisce sul `Uri` che il selettore di
 * sistema ha restituito. Cosi' qui dentro non entra niente di Android — niente
 * `ContentResolver`, niente `Uri` — e tutto resta provabile sulla JVM.
 *
 * Il selettore di sistema, poi, e' l'unico modo di scrivere dove vuole l'utente
 * senza chiedere il permesso di leggere **tutta** la sua memoria: l'app riceve
 * l'accesso a quel file soltanto, e solo per quella volta.
 */
class DatiViewModel(
    private val movimentoDao: MovimentoDao,
    private val categoriaDao: CategoriaDao,
    private val ricorrenzaDao: RicorrenzaDao,
    private val inTransazione: InTransazione,
    private val tavolozza: List<Int>,
    private val iconaPerNuove: String,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _esito = MutableStateFlow<EsitoDati?>(null)
    val esito: StateFlow<EsitoDati?> = _esito.asStateFlow()

    /**
     * Il backup di Monefy gia' letto, in attesa che l'utente confermi.
     *
     * Si legge **prima** di chiedere e non dopo: la domanda ("vuoi anche il
     * saldo di partenza dei conti?") si puo' fare bene solo sapendo di quanto
     * si parla, e "159.000,00 €" e' un'informazione diversa da "il saldo dei
     * conti". Il prezzo e' che un file scelto per sbaglio viene aperto: costa
     * qualche decimo di secondo e non scrive niente.
     */
    private val _anteprimaMonefy = MutableStateFlow<EsitoMonefy.Letto?>(null)
    val anteprimaMonefy: StateFlow<EsitoMonefy.Letto?> = _anteprimaMonefy.asStateFlow()

    /** Dopo che il messaggio e' stato mostrato, cosi' non ricompare ruotando. */
    fun esitoVisto() {
        _esito.value = null
    }

    /**
     * Il nome proposto al selettore. Con la data dentro, perche' di backup se ne
     * fanno tanti e "backup.json" diventa "backup(3).json" senza dire quale sia
     * il piu' recente.
     */
    fun nomeFile(estensione: String, oggi: java.time.LocalDate): String =
        "piggysave-$oggi.$estensione"

    fun salvaCsv(scrivi: suspend (String) -> Unit) = lavora {
        val movimenti = movimentoDao.osservaTutti().first()
        val categorie = categoriaDao.osservaTutte().first()
        scrivi(esportaCsv(movimenti, categorie))
        EsitoDati.Esportato(movimenti.size)
    }

    fun salvaBackup(scrivi: suspend (String) -> Unit, adesso: Long) = lavora {
        val movimenti = movimentoDao.osservaTutti().first()
        val categorie = categoriaDao.osservaTutte().first()
        val ricorrenze = ricorrenzaDao.osservaTutte().first()
        scrivi(creaBackup(categorie, movimenti, ricorrenze, adesso).scrivi())
        EsitoDati.Esportato(movimenti.size)
    }

    fun caricaCsv(leggi: suspend () -> String) = lavora {
        val testo = leggi()
        val esito = importaOperazioni(
            lettura = importaCsv(testo),
            movimentoDao = movimentoDao,
            categoriaDao = categoriaDao,
            categorieEsistenti = categoriaDao.osservaTutte().first(),
            movimentiEsistenti = movimentoDao.osservaTutti().first(),
            tavolozza = tavolozza,
            iconaPerNuove = iconaPerNuove,
            inTransazione = inTransazione
        )
        EsitoDati.Importato(esito)
    }

    /**
     * Importa un backup di Monefy: **fonde**, non sostituisce.
     *
     * `apri` fa tutto il lavoro che ha bisogno di Android — decifrare, scrivere
     * un file temporaneo, aprirlo con SQLite — e lo fa fuori di qui, come per
     * il CSV: cosi' questo ViewModel resta senza niente di Android dentro e
     * provabile sulla JVM, dove `android.database` e' un guscio vuoto (regola
     * 26). Qui si decide soltanto cosa fare del risultato.
     *
     * Il saldo iniziale trovato nei conti di Monefy si scrive solo se
     * `conSaldoIniziale`: e' una domanda che la schermata fa prima, perche'
     * cambia un numero che l'utente potrebbe aver gia' impostato a mano.
     */
    fun leggiMonefy(apri: suspend () -> EsitoMonefy) = lavora {
        when (val letto = apri()) {
            is EsitoMonefy.NonEUnBackup -> EsitoDati.FileNonValido
            is EsitoMonefy.Letto -> {
                _anteprimaMonefy.value = letto
                // Niente da raccontare: la domanda e' gia' a schermo, e uno
                // snackbar sopra la finestra di conferma direbbe "fatto" a
                // qualcosa che non e' ancora stato deciso.
                null
            }
        }
    }

    /** Se l'utente chiude la domanda senza rispondere, il file letto si butta. */
    fun anteprimaMonefyScartata() {
        _anteprimaMonefy.value = null
    }

    fun confermaMonefy(
        conSaldoIniziale: Boolean,
        scriviSaldoIniziale: suspend (Long) -> Unit
    ) {
        val letto = _anteprimaMonefy.value ?: return
        _anteprimaMonefy.value = null
        lavora {
            val esito = importaOperazioni(
                lettura = letto.lettura,
                movimentoDao = movimentoDao,
                categoriaDao = categoriaDao,
                categorieEsistenti = categoriaDao.osservaTutte().first(),
                movimentiEsistenti = movimentoDao.osservaTutti().first(),
                tavolozza = tavolozza,
                iconaPerNuove = iconaPerNuove,
                inTransazione = inTransazione
            )
            // Dopo l'import e non prima: se le operazioni non entrassero,
            // resterebbe scritto un saldo di partenza per dei dati che non ci
            // sono, e il saldo direbbe una cifra senza niente sotto.
            if (conSaldoIniziale) scriviSaldoIniziale(letto.saldoInizialeCentesimi)
            EsitoDati.Importato(esito)
        }
    }

    /**
     * Cancella tutte le operazioni. Categorie e ricorrenze restano.
     *
     * **Perche' solo le operazioni.** Un import che va storto — un file
     * sbagliato, o giusto ma letto male — lascia dentro decine di righe che a
     * mano si tolgono una per una. Questo e' il modo di rimediare, e su un
     * telefono vero e' l'unico: senza `adb` al database non ci si arriva.
     *
     * Categorie e ricorrenze non c'entrano con quel problema, e cancellarle
     * insieme costringerebbe a rifare a mano un lavoro che nessuno aveva chiesto
     * di disfare. Chi vuole davvero azzerare tutto ha "Cancella dati"
     * nelle impostazioni di Android, che e' esplicito e non lo scriviamo noi.
     *
     * Le ricorrenze non ricreano niente all'indietro: generano da
     * `prossimoGiorno` in avanti, quindi svuotare non le fa ripartire.
     */
    fun cancellaOperazioni() = lavora {
        val movimenti = movimentoDao.osservaTutti().first()
        // In transazione come il ripristino: meta' cancellazione lascerebbe un
        // archivio a pezzi, senza modo di sapere quale meta' e' sopravvissuta.
        inTransazione {
            movimenti.forEach { movimentoDao.elimina(it) }
        }
        EsitoDati.Svuotato(movimenti.size)
    }

    /**
     * Ripristina un backup: **sostituisce tutto**.
     *
     * E' l'unica operazione dell'app che cancella dati senza che l'utente li
     * abbia scelti uno per uno, e per questo la schermata la fa confermare
     * prima. Sostituire e non fondere e' la scelta giusta per un ripristino:
     * "rimetti le cose come stavano" non vuol dire "aggiungi le cose di allora
     * a quelle di adesso", e con gli id delle categorie conservati una fusione
     * finirebbe per attaccare operazioni vecchie a categorie nuove.
     */
    fun ripristinaBackup(leggi: suspend () -> String) = lavora {
        when (val letto = leggiBackup(leggi())) {
            is EsitoBackup.NonEUnBackup -> EsitoDati.FileNonValido
            is EsitoBackup.VersioneTroppoNuova -> EsitoDati.VersioneTroppoNuova(letto.versione)
            is EsitoBackup.Letto -> {
                val b = letto.backup
                inTransazione {
                    // Prima si svuota, poi si riempie, tutto dentro la stessa
                    // transazione: se il processo morisse in mezzo, l'utente si
                    // ritroverebbe senza i dati vecchi e senza i nuovi.
                    movimentoDao.osservaTutti().first().forEach { movimentoDao.elimina(it) }
                    ricorrenzaDao.osservaTutte().first().forEach { ricorrenzaDao.elimina(it) }
                    categoriaDao.osservaTutte().first().forEach { categoriaDao.elimina(it) }

                    // Le categorie per prime: le operazioni ci puntano.
                    b.categorie.forEach { categoriaDao.inserisci(it.aCategoria()) }
                    b.ricorrenze.forEach { ricorrenzaDao.inserisci(it.aRicorrenza()) }
                    b.movimenti.forEach { movimentoDao.inserisci(it.aMovimento()) }
                }
                EsitoDati.Ripristinato(b.movimenti.size, b.categorie.size, b.ricorrenze.size)
            }
        }
    }

    /**
     * Il giro uguale per tutte: segnala che si sta lavorando, fa il lavoro fuori
     * dal thread principale, e qualunque cosa vada storta diventa un messaggio
     * invece di far cadere l'app.
     *
     * Il `catch` e' largo di proposito: un file scelto da un selettore puo'
     * sparire, essere su una chiavetta staccata a meta' lettura, o non essere
     * leggibile affatto. Non e' un caso eccezionale, e' la normalita' di
     * qualunque cosa venga da fuori.
     */
    private fun lavora(blocco: suspend () -> EsitoDati?) {
        _esito.value = EsitoDati.InCorso
        viewModelScope.launch {
            _esito.value = try {
                // null vuol dire "e' andata, ma non c'e' niente da dire": lo usa
                // la lettura di un backup Monefy, che finisce in una domanda a
                // schermo invece che in un messaggio.
                withContext(dispatcher) { blocco() }
            } catch (e: Exception) {
                EsitoDati.Fallito(e.message ?: e::class.simpleName.orEmpty())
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
                DatiViewModel(
                    movimentoDao = db.movimentoDao(),
                    categoriaDao = db.categoriaDao(),
                    ricorrenzaDao = db.ricorrenzaDao(),
                    inTransazione = { blocco -> db.withTransaction(blocco) },
                    // La tavolozza e l'icona arrivano da qui, che e' il layer che
                    // le conosce: il layer data non deve importare la UI.
                    tavolozza = TAVOLOZZA,
                    iconaPerNuove = ICONA_PREDEFINITA,
                    dispatcher = Dispatchers.IO
                )
            }
        }
    }
}
