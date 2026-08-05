package com.matteo.spese.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.matteo.spese.BuildConfig
import com.matteo.spese.data.Aggiornamento
import com.matteo.spese.data.EsitoControllo
import com.matteo.spese.data.Impostazioni
import com.matteo.spese.data.Impronta
import com.matteo.spese.data.INDETERMINATO
import com.matteo.spese.data.Rete
import com.matteo.spese.data.ReteHttp
import com.matteo.spese.data.impronteUguali
import com.matteo.spese.data.leggiAnnuncio
import com.matteo.spese.data.nomeFileApk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Perche' non si e' potuto fare. Il testo sta in strings.xml, non qui. */
enum class MotivoFallimento {
    /** Non c'e' rete, il server non risponde, o risponde con un errore. */
    RETE,

    /** Il file dell'annuncio non e' un annuncio. */
    ANNUNCIO,

    /** L'annuncio manda a prendere l'APK da un indirizzo non cifrato. */
    NON_SICURO,

    /**
     * L'APK scaricato non e' quello annunciato.
     *
     * Il file viene buttato e non si propone di installarlo. Il caso normale e'
     * un download interrotto o una release rifatta senza aggiornare l'annuncio;
     * il caso raro e' quello per cui il controllo esiste.
     */
    IMPRONTA
}

/** A che punto e' la faccenda degli aggiornamenti. */
sealed interface StatoAggiornamenti {
    /** Non sta succedendo niente e non c'e' niente da dire. */
    data object Riposo : StatoAggiornamenti

    data object Controllo : StatoAggiornamenti

    /** Controllato: siamo gia' all'ultima versione. */
    data object GiaAggiornata : StatoAggiornamenti

    data class Disponibile(val aggiornamento: Aggiornamento) : StatoAggiornamenti

    /** [progresso] fra 0 e 1, oppure [INDETERMINATO] se non si sa quanto manca. */
    data class Scaricamento(
        val aggiornamento: Aggiornamento,
        val progresso: Float
    ) : StatoAggiornamenti

    /** L'APK e' su disco e l'impronta torna: si puo' passare all'installer. */
    data class Pronto(
        val aggiornamento: Aggiornamento,
        val apk: File
    ) : StatoAggiornamenti

    data class Fallito(val motivo: MotivoFallimento) : StatoAggiornamenti
}

/**
 * Cercare, scaricare e verificare una versione nuova dell'app.
 *
 * **Cosa fa e cosa non fa.** Arriva fino ad avere sul disco un APK di cui ha
 * verificato l'impronta; installarlo non lo fa, e non potrebbe: l'installazione
 * la esegue il sistema, dopo che l'utente ha detto di si' su una schermata che
 * non e' nostra. Il passaggio all'installer sta in [SezioneAggiornamenti],
 * perche' e' l'unica parte che ha bisogno di un Context.
 *
 * Riceve la [Rete] invece di aprirla da se', come il resto dei ViewModel qui
 * riceve i DAO: e' cio' che permette di provare tutto — annuncio storto,
 * impronta sbagliata, versione piu' vecchia — sulla JVM, senza un server.
 *
 * Se [urlAnnuncio] e' vuoto, non c'e' nessun posto a cui chiedere: [attivo]
 * risponde `false` e la schermata non mostra nemmeno la voce.
 */
class AggiornamentiViewModel(
    private val rete: Rete,
    // Non l'oggetto Impostazioni intero ma le due sole cose che servono, come
    // DatiViewModel riceve "leggi" e "scrivi": cosi' il test non ha bisogno di
    // un DataStore vero puntato a una cartella temporanea, che su Windows si
    // puo' scrivere una volta sola per test (vedi le note in CLAUDE.md).
    private val ultimoControllo: suspend () -> Long,
    private val segnaControllo: suspend (Long) -> Unit,
    private val versioneInstallata: Int,
    private val urlAnnuncio: String,
    private val cartella: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _stato = MutableStateFlow<StatoAggiornamenti>(StatoAggiornamenti.Riposo)
    val stato: StateFlow<StatoAggiornamenti> = _stato.asStateFlow()

    val attivo: Boolean = urlAnnuncio.isNotBlank()

    /**
     * Il controllo che parte da solo all'apertura dell'app.
     *
     * Due differenze da quello a mano, e sono tutte e due volute:
     *
     * - non parte se sono passate meno di 24 ore dall'ultimo, altrimenti
     *   riaprire l'app dieci volte in un pomeriggio significherebbe dieci
     *   richieste di rete;
     * - non dice niente se non c'e' niente da dire. Un'app che all'avvio
     *   annuncia "sei gia' aggiornato" o "non ho trovato la rete" e' un'app che
     *   si fa notare per non aver fatto niente.
     *
     * [adesso] arriva da fuori invece di leggere l'orologio qui, cosi' il test
     * puo' fingere che siano passate 23 ore o 25 (regola 21).
     */
    fun controlloAutomatico(adesso: Long) {
        if (!attivo) return
        // Se qualcosa e' gia' in corso o gia' trovato, non ricominciare da capo:
        // sovrascriverebbe uno scaricamento a meta'.
        if (_stato.value != StatoAggiornamenti.Riposo) return

        viewModelScope.launch {
            val ultimo = ultimoControllo()
            if (adesso - ultimo < UN_GIORNO) return@launch
            controllaDavvero(silenzioso = true, adesso = adesso)
        }
    }

    /** Il controllo chiesto dall'utente: risponde sempre, anche "tutto a posto". */
    fun controllaOra(adesso: Long) {
        if (!attivo) return
        _stato.value = StatoAggiornamenti.Controllo
        viewModelScope.launch { controllaDavvero(silenzioso = false, adesso = adesso) }
    }

    private suspend fun controllaDavvero(silenzioso: Boolean, adesso: Long) {
        val testo = try {
            withContext(dispatcher) { rete.testo(urlAnnuncio) }
        } catch (e: CancellationException) {
            // Non e' un errore: la schermata si e' chiusa. Rilanciarla e' cio'
            // che permette alla coroutine di morire davvero invece di
            // trasformarsi in un messaggio d'errore per nessuno.
            throw e
        } catch (e: Exception) {
            if (!silenzioso) _stato.value = StatoAggiornamenti.Fallito(MotivoFallimento.RETE)
            return
        }

        // Solo dopo una risposta vera: se il telefono era senza rete, il
        // controllo non e' avvenuto e domani non ha senso saltarlo.
        segnaControllo(adesso)

        _stato.value = when (val esito = leggiAnnuncio(testo, versioneInstallata)) {
            is EsitoControllo.Disponibile -> StatoAggiornamenti.Disponibile(esito.aggiornamento)
            EsitoControllo.GiaAggiornata ->
                if (silenzioso) StatoAggiornamenti.Riposo else StatoAggiornamenti.GiaAggiornata
            EsitoControllo.Illeggibile ->
                if (silenzioso) StatoAggiornamenti.Riposo
                else StatoAggiornamenti.Fallito(MotivoFallimento.ANNUNCIO)
            EsitoControllo.NonSicuro ->
                if (silenzioso) StatoAggiornamenti.Riposo
                else StatoAggiornamenti.Fallito(MotivoFallimento.NON_SICURO)
        }
    }

    /**
     * Scarica l'APK e ne verifica l'impronta.
     *
     * La verifica non e' un di piu': l'unica cosa che l'app sa dell'APK e' che
     * un indirizzo gliel'ha dato. L'impronta viene dall'annuncio, si calcola sui
     * byte davvero finiti su disco, e se non combacia il file si cancella
     * subito — non si tiene "per riprovare", perche' un file che non e' quello
     * che diceva di essere non serve a niente.
     */
    fun scarica(aggiornamento: Aggiornamento) {
        _stato.value = StatoAggiornamenti.Scaricamento(aggiornamento, 0f)

        viewModelScope.launch {
            val destinazione = File(cartella, nomeFileApk(aggiornamento.versionCode))
            try {
                withContext(dispatcher) {
                    // Le versioni vecchie gia' scaricate non servono piu' e
                    // occupano megabyte nella cache: si tolgono ora, che e'
                    // l'unico momento in cui si sa quale tenere.
                    ripulisci(tranne = destinazione)

                    // Puo' essere gia' li' da un tentativo di prima, interrotto
                    // sull'installazione. Se l'impronta torna e' esattamente il
                    // file che ci serve: riscaricarlo sarebbe solo traffico.
                    if (!giaScaricato(destinazione, aggiornamento.sha256)) {
                        val trovata = rete.scarica(aggiornamento.apk, destinazione) { quanto ->
                            _stato.value =
                                StatoAggiornamenti.Scaricamento(aggiornamento, quanto)
                        }
                        if (!impronteUguali(aggiornamento.sha256, trovata)) {
                            destinazione.delete()
                            error("impronta diversa da quella annunciata")
                        }
                    }
                }
                _stato.value = StatoAggiornamenti.Pronto(aggiornamento, destinazione)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _stato.value = StatoAggiornamenti.Fallito(MotivoFallimento.IMPRONTA)
            } catch (e: Exception) {
                // Un download a meta' e' un file che sembra un APK e non lo e'.
                destinazione.delete()
                _stato.value = StatoAggiornamenti.Fallito(MotivoFallimento.RETE)
            }
        }
    }

    /**
     * Torna al riposo.
     *
     * Serve dopo aver mostrato un messaggio (perche' non ricompaia ruotando lo
     * schermo) e quando l'utente chiude l'avviso: rimandare l'aggiornamento
     * dev'essere possibile, e il controllo automatico lo ritrovera' domani.
     */
    fun chiudi() {
        _stato.value = StatoAggiornamenti.Riposo
    }

    /** Vero se il file c'e' gia' ed e' esattamente quello annunciato. */
    private fun giaScaricato(file: File, impronta: String): Boolean {
        if (!file.exists()) return false
        val calcolata = Impronta()
        file.inputStream().use { flusso ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val letti = flusso.read(buffer)
                if (letti < 0) break
                calcolata.aggiungi(buffer, letti)
            }
        }
        return impronteUguali(impronta, calcolata.risultato())
    }

    private fun ripulisci(tranne: File) {
        cartella.listFiles()?.forEach { file ->
            if (file != tranne) file.delete()
        }
    }

    companion object {
        private const val UN_GIORNO = 24L * 60 * 60 * 1000

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                )
                val impostazioni = Impostazioni.get(application)
                AggiornamentiViewModel(
                    rete = ReteHttp(),
                    ultimoControllo = { impostazioni.ultimoControlloAggiornamenti.first() },
                    segnaControllo = impostazioni::segnaControlloAggiornamenti,
                    // Il proprio numero di versione lo sa solo la build.
                    versioneInstallata = BuildConfig.VERSION_CODE,
                    urlAnnuncio = BuildConfig.URL_AGGIORNAMENTI,
                    // Nella cache e non nei file: se il telefono resta senza
                    // spazio, il sistema puo' buttare via un APK gia' installato
                    // senza che all'utente manchi niente.
                    cartella = File(application.cacheDir, "aggiornamenti"),
                    dispatcher = Dispatchers.IO
                )
            }
        }
    }
}
