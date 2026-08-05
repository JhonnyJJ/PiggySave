package com.matteo.spese.ui

import com.matteo.spese.data.Impronta
import com.matteo.spese.data.Rete
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * L'aggiornamento automatico e' l'unica cosa dell'app che va a prendere
 * qualcosa fuori senza che nessuno abbia toccato niente, e finisce per
 * proporre di installare del codice. Vale per lui lo stesso metro delle
 * ricorrenze (regola 17): il rischio non e' che non funzioni, e' che funzioni
 * quando non doveva.
 *
 * Le due cose che questi test tengono ferme:
 *
 * - riaprire l'app dieci volte non fa dieci richieste di rete;
 * - un APK che non corrisponde all'impronta annunciata non arriva mai a essere
 *   proposto, e non resta sul disco.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AggiornamentiViewModelTest {

    @get:Rule
    val cartella = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()

    /** Il momento "adesso" dei test, fisso: 1 gennaio 2026, mezzogiorno UTC. */
    private val ORA = 1_767_268_800_000L
    private val UN_GIORNO = 24L * 60 * 60 * 1000

    private val IMPRONTA_ABC =
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Before
    fun preparaMain() {
        // Fuori da Android il main thread non esiste e viewModelScope non parte.
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun liberaMain() = Dispatchers.resetMain()

    /**
     * Una rete finta che conta quante volte le si e' chiesto qualcosa.
     *
     * Il conteggio non e' un dettaglio del test: e' proprio la cosa da
     * verificare per il controllo automatico.
     */
    private class ReteFinta(
        var annuncio: String = "",
        var contenutoApk: ByteArray = "abc".toByteArray(),
        var esplode: Boolean = false
    ) : Rete {
        var richiesteTesto = 0
        var richiesteApk = 0

        override suspend fun testo(indirizzo: String): String {
            richiesteTesto++
            if (esplode) throw IOException("niente rete")
            return annuncio
        }

        override suspend fun scarica(
            indirizzo: String,
            destinazione: File,
            onProgresso: (Float) -> Unit
        ): String {
            richiesteApk++
            if (esplode) throw IOException("niente rete")
            destinazione.parentFile?.mkdirs()
            destinazione.writeBytes(contenutoApk)
            onProgresso(1f)
            return Impronta().apply { aggiungi(contenutoApk, contenutoApk.size) }.risultato()
        }
    }

    private fun annuncio(
        versionCode: Int = 2,
        sha256: String = IMPRONTA_ABC
    ) = """
        {"versionCode": $versionCode, "versionName": "1.1",
         "apk": "https://esempio.invalid/spese.apk", "sha256": "$sha256"}
    """.trimIndent()

    /** Il ViewModel sotto esame, con la memoria dell'ultimo controllo in una var. */
    private fun creaVm(
        rete: Rete,
        ultimo: () -> Long,
        segna: (Long) -> Unit,
        versioneInstallata: Int = 1,
        url: String = "https://esempio.invalid/aggiornamenti.json"
    ) = AggiornamentiViewModel(
        rete = rete,
        ultimoControllo = { ultimo() },
        segnaControllo = { quando -> segna(quando) },
        versioneInstallata = versioneInstallata,
        urlAnnuncio = url,
        cartella = cartella.root,
        dispatcher = dispatcher
    )

    // ---------------------------------------------------------------- controllo

    @Test
    fun `il controllo a mano trova la versione nuova`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio(versionCode = 2))
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()

        val stato = vm.stato.value
        assertTrue("stato inatteso: $stato", stato is StatoAggiornamenti.Disponibile)
        assertEquals("1.1", (stato as StatoAggiornamenti.Disponibile).aggiornamento.versionName)
    }

    @Test
    fun `il controllo a mano dice anche quando non c'e' niente`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio(versionCode = 1))
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()

        assertEquals(StatoAggiornamenti.GiaAggiornata, vm.stato.value)
    }

    /**
     * Il test che conta, gemello di "riaprire l'app dieci volte non registra
     * dieci volte" delle ricorrenze. Senza il freno, ogni riapertura sarebbe
     * una richiesta di rete non chiesta da nessuno.
     */
    @Test
    fun `riaprire l'app dieci volte non fa dieci controlli`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio(versionCode = 1))
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        repeat(10) {
            vm.controlloAutomatico(ORA)
            runCurrent()
        }

        assertEquals(1, rete.richiesteTesto)
    }

    @Test
    fun `passato un giorno il controllo automatico riparte`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio(versionCode = 1))
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controlloAutomatico(ORA)
        runCurrent()
        vm.controlloAutomatico(ORA + UN_GIORNO)
        runCurrent()

        assertEquals(2, rete.richiesteTesto)
    }

    /**
     * Un controllo automatico che non trova niente deve restare zitto: un'app
     * che all'avvio annuncia di non aver fatto niente si impara a ignorare.
     */
    @Test
    fun `il controllo automatico non dice niente se siamo aggiornati`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio(versionCode = 1))
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controlloAutomatico(ORA)
        runCurrent()

        assertEquals(StatoAggiornamenti.Riposo, vm.stato.value)
    }

    @Test
    fun `il controllo automatico non dice niente nemmeno se la rete manca`() =
        runTest(dispatcher) {
            val rete = ReteFinta(esplode = true)
            var memoria = 0L
            val vm = creaVm(rete, { memoria }, { memoria = it })

            vm.controlloAutomatico(ORA)
            runCurrent()

            assertEquals(StatoAggiornamenti.Riposo, vm.stato.value)
        }

    @Test
    fun `il controllo a mano invece dice che la rete manca`() = runTest(dispatcher) {
        val rete = ReteFinta(esplode = true)
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()

        assertEquals(
            StatoAggiornamenti.Fallito(MotivoFallimento.RETE),
            vm.stato.value
        )
    }

    /**
     * Se la rete non ha risposto, il controllo non e' avvenuto: segnarlo
     * comunque vorrebbe dire non riprovare per 24 ore proprio perche' quella
     * volta il telefono era in aereo.
     */
    @Test
    fun `un controllo fallito non conta come controllo fatto`() = runTest(dispatcher) {
        val rete = ReteFinta(esplode = true)
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controlloAutomatico(ORA)
        runCurrent()

        assertEquals(0L, memoria)
    }

    @Test
    fun `senza indirizzo configurato non si tocca la rete`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio())
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it }, url = "")

        assertFalse(vm.attivo)
        vm.controllaOra(ORA)
        vm.controlloAutomatico(ORA)
        runCurrent()

        assertEquals(0, rete.richiesteTesto)
        assertEquals(StatoAggiornamenti.Riposo, vm.stato.value)
    }

    // -------------------------------------------------------------- download

    @Test
    fun `un apk con l'impronta giusta diventa pronto da installare`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio())
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()
        val trovato = vm.stato.value as StatoAggiornamenti.Disponibile
        vm.scarica(trovato.aggiornamento)
        runCurrent()

        val stato = vm.stato.value
        assertTrue("stato inatteso: $stato", stato is StatoAggiornamenti.Pronto)
        assertTrue((stato as StatoAggiornamenti.Pronto).apk.exists())
        assertEquals("piggysave-2.apk", stato.apk.name)
    }

    /**
     * Il caso per cui l'impronta esiste. Il file scaricato non e' quello
     * annunciato: non si propone di installarlo e non lo si tiene "per
     * riprovare", perche' un file che non e' quello che diceva di essere non
     * serve a niente.
     */
    @Test
    fun `un apk con l'impronta sbagliata viene rifiutato e cancellato`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio(sha256 = "0".repeat(64)))
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()
        val trovato = vm.stato.value as StatoAggiornamenti.Disponibile
        vm.scarica(trovato.aggiornamento)
        runCurrent()

        assertEquals(
            StatoAggiornamenti.Fallito(MotivoFallimento.IMPRONTA),
            vm.stato.value
        )
        assertFalse(File(cartella.root, "piggysave-2.apk").exists())
    }

    /**
     * Un file gia' scaricato e integro non si riscarica: succede ogni volta che
     * si torna indietro dalla schermata dell'installer senza confermare.
     */
    @Test
    fun `un apk gia' scaricato non si riscarica`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio())
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()
        val trovato = (vm.stato.value as StatoAggiornamenti.Disponibile).aggiornamento

        vm.scarica(trovato)
        runCurrent()
        vm.scarica(trovato)
        runCurrent()

        assertEquals(1, rete.richiesteApk)
        assertTrue(vm.stato.value is StatoAggiornamenti.Pronto)
    }

    /**
     * Le versioni vecchie gia' scaricate sono megabyte nella cache che non
     * serviranno mai piu'.
     */
    @Test
    fun `scaricare una versione nuova toglie di mezzo quelle vecchie`() = runTest(dispatcher) {
        val vecchio = File(cartella.root, "piggysave-1.apk").apply { writeText("roba vecchia") }
        val rete = ReteFinta(annuncio = annuncio())
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()
        vm.scarica((vm.stato.value as StatoAggiornamenti.Disponibile).aggiornamento)
        runCurrent()

        assertFalse(vecchio.exists())
        assertTrue(File(cartella.root, "piggysave-2.apk").exists())
    }

    /**
     * Rimandare dev'essere possibile: un aggiornamento che si puo' solo
     * accettare e' un aggiornamento che si accetta per sbaglio.
     */
    @Test
    fun `chiudere l'avviso riporta al riposo`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio())
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()
        vm.chiudi()

        assertEquals(StatoAggiornamenti.Riposo, vm.stato.value)
    }

    /**
     * Il controllo automatico non deve buttare via uno scaricamento in corso o
     * un avviso gia' visibile: e' proprio quello che farebbe tornando in cima.
     */
    @Test
    fun `il controllo automatico non calpesta un avviso gia' aperto`() = runTest(dispatcher) {
        val rete = ReteFinta(annuncio = annuncio())
        var memoria = 0L
        val vm = creaVm(rete, { memoria }, { memoria = it })

        vm.controllaOra(ORA)
        runCurrent()
        assertTrue(vm.stato.value is StatoAggiornamenti.Disponibile)

        // Anche fingendo che sia passata una settimana.
        vm.controlloAutomatico(ORA + 7 * UN_GIORNO)
        runCurrent()

        assertTrue(vm.stato.value is StatoAggiornamenti.Disponibile)
        assertEquals(1, rete.richiesteTesto)
    }
}
