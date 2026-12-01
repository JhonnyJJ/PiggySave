package com.matteo.spese.ui

import com.matteo.spese.data.ContiFinti
import com.matteo.spese.data.Conto
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.ID_CONTO_PRINCIPALE
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.aMezzanotteLocale
import com.matteo.spese.data.contoDiPartenza
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/**
 * La schermata dei conti: i saldi di ciascuno, il totale, e quando un conto si
 * puo' archiviare o eliminare.
 *
 * Il test piu' importante e' il primo: il totale di questa schermata deve
 * essere lo stesso numero del saldo della schermata principale. Se i due
 * divergessero, l'utente avrebbe due risposte diverse alla domanda "quanto ho".
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ContiViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun preparaIlMainThread() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun rilasciaIlMainThread() {
        Dispatchers.resetMain()
    }

    // --- saldi ---

    @Test
    fun `ogni conto ha il suo saldo e il totale e' la somma di tutti`() = runTest(dispatcher) {
        val mondo = Mondo(
            conti = listOf(PRINCIPALE.copy(saldoInizialeCentesimi = 100_000), CONTANTI),
            movimenti = listOf(
                uscita(id = 1, conto = ID_CONTO_PRINCIPALE, centesimi = 30_000),
                entrata(id = 2, conto = ID_CONTO_PRINCIPALE, centesimi = 5_000),
                uscita(id = 3, conto = CONTANTI.id, centesimi = 1_200)
            )
        )

        val stato = avvia(mondo).stato.value

        assertEquals(75_000L, stato.voci.first { it.conto.id == ID_CONTO_PRINCIPALE }.saldoCentesimi)
        // Un conto che parte da 50 euro e ne spende 12: puo' restare positivo
        // anche senza entrate, perche' il saldo iniziale e' il suo.
        assertEquals(3_800L, stato.voci.first { it.conto.id == CONTANTI.id }.saldoCentesimi)
        assertEquals(78_800L, stato.totaleCentesimi)
    }

    @Test
    fun `un conto archiviato resta nel totale`() = runTest(dispatcher) {
        // Archiviare vuol dire "non lo uso piu'", non "quei soldi non ci sono
        // piu'": se il totale li perdesse, smetterebbe di coincidere con il
        // saldo della schermata principale.
        val mondo = Mondo(conti = listOf(PRINCIPALE, CONTANTI.copy(archiviato = true)))

        assertEquals(5_000L, avvia(mondo).stato.value.totaleCentesimi)
    }

    @Test
    fun `gli archiviati vanno in fondo, gli altri restano nel loro ordine`() = runTest(dispatcher) {
        val carta = Conto(id = 3, nome = "Carta", icona = "carta", coloreArgb = 0, ordine = 2)
        val mondo = Mondo(conti = listOf(PRINCIPALE, CONTANTI.copy(archiviato = true), carta))

        val nomi = avvia(mondo).stato.value.voci.map { it.conto.nome }

        assertEquals(listOf(PRINCIPALE.nome, "Carta", CONTANTI.nome), nomi)
    }

    // --- eliminare e archiviare ---

    @Test
    fun `il conto principale non si elimina e non si archivia, nemmeno vuoto`() =
        runTest(dispatcher) {
            val vm = avvia(Mondo(conti = listOf(PRINCIPALE)))

            val voce = vm.stato.value.voci.single()
            assertFalse(voce.eliminabile)
            assertFalse(voce.archiviabile)

            vm.elimina(PRINCIPALE)
            vm.archivia(PRINCIPALE, true)
            runCurrent()

            assertEquals(listOf(PRINCIPALE), vm.stato.value.voci.map { it.conto })
        }

    @Test
    fun `un conto con delle operazioni non si elimina ma si archivia`() = runTest(dispatcher) {
        val mondo = Mondo(
            conti = listOf(PRINCIPALE, CONTANTI),
            movimenti = listOf(uscita(id = 1, conto = CONTANTI.id, centesimi = 500))
        )
        val vm = avvia(mondo)

        vm.elimina(CONTANTI)
        runCurrent()
        assertTrue(mondo.conti.righe.value.any { it.id == CONTANTI.id })

        vm.archivia(CONTANTI, true)
        runCurrent()
        assertTrue(mondo.conti.righe.value.single { it.id == CONTANTI.id }.archiviato)
    }

    @Test
    fun `una ricorrenza spenta impedisce di eliminare ma non di archiviare`() =
        runTest(dispatcher) {
            // Spenta: non scrive piu' niente, quindi archiviare va bene. Ma la
            // foreign key la vede lo stesso, e il database rifiuterebbe di
            // togliere il conto a cui punta.
            val mondo = Mondo(
                conti = listOf(PRINCIPALE, CONTANTI),
                ricorrenze = listOf(regola(conto = CONTANTI.id, attiva = false))
            )

            val voce = avvia(mondo).stato.value.voci.first { it.conto.id == CONTANTI.id }

            assertFalse(voce.eliminabile)
            assertTrue(voce.archiviabile)
        }

    @Test
    fun `un conto su cui gira una ricorrenza attiva non si archivia`() = runTest(dispatcher) {
        val mondo = Mondo(
            conti = listOf(PRINCIPALE, CONTANTI),
            ricorrenze = listOf(regola(conto = CONTANTI.id, attiva = true))
        )
        val vm = avvia(mondo)

        vm.archivia(CONTANTI, true)
        runCurrent()

        assertFalse(mondo.conti.righe.value.single { it.id == CONTANTI.id }.archiviato)
    }

    @Test
    fun `un conto vuoto si elimina`() = runTest(dispatcher) {
        val mondo = Mondo(conti = listOf(PRINCIPALE, CONTANTI))
        val vm = avvia(mondo)

        vm.elimina(CONTANTI)
        runCurrent()

        assertEquals(listOf(PRINCIPALE), mondo.conti.righe.value)
    }

    @Test
    fun `modificare un conto non lo riattiva ne' lo archivia`() = runTest(dispatcher) {
        // Il form passa il conto com'era quando si e' aperto. Se nel frattempo
        // e' stato archiviato, salvare il nome non deve riportarlo in uso.
        val mondo = Mondo(conti = listOf(PRINCIPALE, CONTANTI.copy(archiviato = true)))
        val vm = avvia(mondo)

        vm.aggiorna(CONTANTI.copy(nome = "Portafoglio", archiviato = false))
        runCurrent()

        val salvato = mondo.conti.righe.value.single { it.id == CONTANTI.id }
        assertEquals("Portafoglio", salvato.nome)
        assertTrue(salvato.archiviato)
    }

    @Test
    fun `un conto in cui sono arrivati dei soldi ha una storia e non si elimina`() =
        runTest(dispatcher) {
            // Il prelievo parte dal principale: contato solo per contoId, i
            // contanti sembrerebbero vuoti, mostrerebbero Elimina, e il
            // database lo rifiuterebbe per la foreign key della destinazione.
            val mondo = Mondo(
                conti = listOf(PRINCIPALE, CONTANTI),
                movimenti = listOf(
                    Movimento(
                        id = 1, importoCentesimi = 2_000, tipo = Tipo.TRASFERIMENTO, data = 0,
                        contoId = ID_CONTO_PRINCIPALE, contoDestinazioneId = CONTANTI.id
                    )
                )
            )

            val stato = avvia(mondo).stato.value
            val contanti = stato.voci.first { it.conto.id == CONTANTI.id }

            assertEquals(1, contanti.operazioni)
            assertFalse(contanti.eliminabile)
            assertEquals(5_000L + 2_000L, contanti.saldoCentesimi)
            assertEquals(-2_000L, stato.voci.first { it.principale }.saldoCentesimi)
            // E il totale non si e' mosso: sono gli stessi soldi.
            assertEquals(5_000L, stato.totaleCentesimi)
        }

    // --- creare ---

    @Test
    fun `un conto nuovo si accoda e prende un colore che nessuno usa`() = runTest(dispatcher) {
        val mondo = Mondo(conti = listOf(PRINCIPALE.copy(coloreArgb = TAVOLOZZA[0]), CONTANTI.copy(coloreArgb = TAVOLOZZA[1])))
        val vm = avvia(mondo)

        assertEquals(TAVOLOZZA[2], vm.stato.value.colorePerNuovo)

        vm.crea(" Carta ", "carta", TAVOLOZZA[2], -2_000)
        runCurrent()

        val nuovo = mondo.conti.righe.value.last()
        assertEquals("Carta", nuovo.nome)
        assertEquals(CONTANTI.ordine + 1, nuovo.ordine)
        assertEquals(-2_000L, nuovo.saldoInizialeCentesimi)
    }

    @Test
    fun `un nome gia' usato non e' libero, a prescindere da maiuscole e spazi`() =
        runTest(dispatcher) {
            val voci = avvia(Mondo(conti = listOf(PRINCIPALE, CONTANTI))).stato.value.voci

            assertFalse(voci.nomeContoLibero(" contanti "))
            // Il proprio nome non e' occupato: senza, non si potrebbe cambiare
            // il colore a un conto senza rinominarlo.
            assertTrue(voci.nomeContoLibero("Contanti", sePropria = CONTANTI.id))
            assertFalse(voci.nomeContoLibero("   "))
        }

    // --- sistemare il saldo ---

    @Test
    fun `sistemare il saldo registra la differenza come rettifica di oggi`() = runTest(dispatcher) {
        val mondo = Mondo(
            conti = listOf(PRINCIPALE, CONTANTI),
            movimenti = listOf(uscita(id = 1, conto = CONTANTI.id, centesimi = 1_200))
        )
        val vm = avvia(mondo)

        // L'app dice 38,00; nel portafoglio ce ne sono 30,50.
        vm.sistemaSaldo(CONTANTI.id, 3_050)
        runCurrent()

        val rettifica = mondo.movimenti.righe.value.single { it.tipo == Tipo.RETTIFICA }
        assertEquals(-750L, rettifica.importoCentesimi)
        assertEquals(CONTANTI.id, rettifica.contoId)
        assertEquals(OGGI.aMezzanotteLocale(), rettifica.data)
        assertEquals(3_050L, vm.stato.value.voci.first { it.conto.id == CONTANTI.id }.saldoCentesimi)
    }

    @Test
    fun `sistemare due volte allo stesso saldo registra una rettifica sola`() = runTest(dispatcher) {
        // Il doppio tocco su Conferma. Si chiede "deve fare X", non "aggiungi
        // Y": la seconda volta il conto fa gia' X e non c'e' niente da fare.
        val mondo = Mondo(conti = listOf(PRINCIPALE, CONTANTI))
        val vm = avvia(mondo)

        vm.sistemaSaldo(CONTANTI.id, 10_000)
        vm.sistemaSaldo(CONTANTI.id, 10_000)
        runCurrent()

        assertEquals(1, mondo.movimenti.righe.value.size)
        assertEquals(5_000L, mondo.movimenti.righe.value.single().importoCentesimi)
    }

    @Test
    fun `un saldo che torna gia' non lascia righe nell'elenco`() = runTest(dispatcher) {
        val mondo = Mondo(conti = listOf(PRINCIPALE, CONTANTI))
        val vm = avvia(mondo)

        vm.sistemaSaldo(CONTANTI.id, CONTANTI.saldoInizialeCentesimi)
        runCurrent()

        assertEquals(emptyList<Movimento>(), mondo.movimenti.righe.value)
    }

    @Test
    fun `la rettifica tocca solo il suo conto`() = runTest(dispatcher) {
        val mondo = Mondo(conti = listOf(PRINCIPALE, CONTANTI))
        val vm = avvia(mondo)

        vm.sistemaSaldo(ID_CONTO_PRINCIPALE, 20_000)
        runCurrent()

        val voci = vm.stato.value.voci
        assertEquals(20_000L, voci.first { it.conto.id == ID_CONTO_PRINCIPALE }.saldoCentesimi)
        assertEquals(5_000L, voci.first { it.conto.id == CONTANTI.id }.saldoCentesimi)
        assertEquals(25_000L, vm.stato.value.totaleCentesimi)
    }

    // ------------------------------------------------------------------
    // Impalcatura
    // ------------------------------------------------------------------

    private class Mondo(
        conti: List<Conto>,
        movimenti: List<Movimento> = emptyList(),
        ricorrenze: List<Ricorrenza> = emptyList()
    ) {
        val movimenti = MovimentiFinti(movimenti)
        val ricorrenze = RicorrenzeFinte(ricorrenze)
        val conti = ContiFinti(
            iniziali = conti,
            // La foreign key finta: il ViewModel non dovrebbe mai arrivarci,
            // ma se ci arrivasse il test cadrebbe come cadrebbe l'app.
            inUso = { id ->
                this.movimenti.righe.value.any { it.contoId == id || it.contoDestinazioneId == id } ||
                    this.ricorrenze.righe.value.any { it.contoId == id }
            }
        )
    }

    private fun TestScope.avvia(mondo: Mondo): ContiViewModel {
        val vm = ContiViewModel(mondo.conti, mondo.movimenti, mondo.ricorrenze, dispatcher) { OGGI }
        // Senza qualcuno in ascolto il flusso non parte (WhileSubscribed).
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()
        return vm
    }

    private class MovimentiFinti(iniziali: List<Movimento>) : MovimentoDao {
        val righe = MutableStateFlow(iniziali)
        override fun osservaTutti(): Flow<List<Movimento>> = righe
        override suspend fun inserisci(movimento: Movimento) {
            righe.update { it + movimento }
        }

        override suspend fun aggiorna(movimento: Movimento) {
            righe.update { lista -> lista.map { if (it.id == movimento.id) movimento else it } }
        }

        override suspend fun elimina(movimento: Movimento) {
            righe.update { lista -> lista.filterNot { it.id == movimento.id } }
        }
    }

    private class RicorrenzeFinte(iniziali: List<Ricorrenza>) : RicorrenzaDao {
        val righe = MutableStateFlow(iniziali)
        override fun osservaTutte(): Flow<List<Ricorrenza>> = righe
        override suspend fun scaduteAl(giorno: Long): List<Ricorrenza> =
            righe.value.filter { it.attiva && it.prossimoGiorno <= giorno }

        override suspend fun inserisci(ricorrenza: Ricorrenza): Long {
            righe.update { it + ricorrenza }
            return ricorrenza.id
        }

        override suspend fun aggiorna(ricorrenza: Ricorrenza) {
            righe.update { lista -> lista.map { if (it.id == ricorrenza.id) ricorrenza else it } }
        }

        override suspend fun elimina(ricorrenza: Ricorrenza) {
            righe.update { lista -> lista.filterNot { it.id == ricorrenza.id } }
        }
    }
}

private val PRINCIPALE = contoDiPartenza()

/** Un giorno qualsiasi, fisso: qui conta solo che la rettifica ci cada sopra. */
private val OGGI = LocalDate.of(2026, 12, 1)
private val CONTANTI = Conto(
    id = 2, nome = "Contanti", icona = "contanti", coloreArgb = 0, saldoInizialeCentesimi = 5_000, ordine = 1
)

private fun uscita(id: Long, conto: Long, centesimi: Long) =
    Movimento(id = id, importoCentesimi = centesimi, tipo = Tipo.USCITA, data = 0, contoId = conto)

private fun entrata(id: Long, conto: Long, centesimi: Long) =
    Movimento(id = id, importoCentesimi = centesimi, tipo = Tipo.ENTRATA, data = 0, contoId = conto)

private fun regola(conto: Long, attiva: Boolean) = Ricorrenza(
    id = 1,
    importoCentesimi = 1_000,
    tipo = Tipo.USCITA,
    frequenza = Frequenza.MENSILE,
    prossimoGiorno = 0,
    attiva = attiva,
    contoId = conto
)
