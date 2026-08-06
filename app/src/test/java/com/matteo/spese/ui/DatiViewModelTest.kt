package com.matteo.spese.ui

import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.categorieDiPartenza
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

/**
 * Esportare e importare, senza telefono.
 *
 * Sono provabili sulla JVM per una ragione sola: DatiViewModel non apre nessun
 * file. Riceve una funzione che legge e una che scrive, e qui gliene passiamo
 * due che lavorano su una variabile. Se si aprisse il file da solo, per provare
 * un ripristino servirebbe un dispositivo acceso con un file dentro.
 *
 * La preoccupazione di quasi tutti i test qui sotto e' una: **un file scelto da
 * un selettore puo' essere qualunque cosa**, e niente di quello che gli si da'
 * in pasto deve poter far cadere l'app o lasciare i dati a meta'.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DatiViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun preparaIlMainThread() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun rilasciaIlMainThread() {
        Dispatchers.resetMain()
    }

    // --- portare fuori ---

    @Test
    fun `il backup e il ripristino rimettono le cose com'erano`() = runTest(dispatcher) {
        val vm = viewModelCon(
            movimenti = MovimentiFinti(listOf(SPESA_CASA, STIPENDIO)),
            categorie = CategorieFinte(listOf(CASA, SVAGO)),
            ricorrenze = RicorrenzeFinte(listOf(AFFITTO))
        )

        var file = ""
        vm.salvaBackup(scrivi = { file = it }, adesso = 1_754_000_000_000)
        runCurrent()

        // Nel frattempo l'utente ha continuato a usare l'app: cancella una
        // categoria, ne aggiunge un'altra, spende. E' la situazione vera in cui
        // un ripristino viene chiesto, non un database vuoto.
        val movimenti = MovimentiFinti(listOf(SPESA_INTRUSA))
        val categorie = CategorieFinte(listOf(CASA.copy(nome = "Rinominata")))
        val ricorrenze = RicorrenzeFinte(emptyList())
        val vmDopo = viewModelCon(movimenti, categorie, ricorrenze)

        vmDopo.ripristinaBackup { file }
        runCurrent()

        // Sostituisce, non fonde: la spesa di adesso non c'e' piu'. "Rimetti le
        // cose come stavano" non vuol dire "aggiungi allora ad adesso".
        assertEquals(
            listOf(SPESA_CASA, STIPENDIO).map { it.copy(id = 0) },
            movimenti.righe.value.map { it.copy(id = 0) }
        )
        assertEquals(listOf(CASA, SVAGO), categorie.righe.value)
        assertEquals(listOf(AFFITTO), ricorrenze.righe.value)
    }

    @Test
    fun `le operazioni ripristinate puntano ancora alla loro categoria`() = runTest(dispatcher) {
        val vm = viewModelCon(
            movimenti = MovimentiFinti(listOf(SPESA_CASA)),
            categorie = CategorieFinte(listOf(CASA, SVAGO)),
            ricorrenze = RicorrenzeFinte(emptyList())
        )
        var file = ""
        vm.salvaBackup(scrivi = { file = it }, adesso = 0)
        runCurrent()

        val movimenti = MovimentiFinti(emptyList())
        val categorie = CategorieFinte(emptyList())
        viewModelCon(movimenti, categorie, RicorrenzeFinte(emptyList()))
            .ripristinaBackup { file }
        runCurrent()

        // E' il motivo per cui gli id delle categorie si conservano nel backup e
        // quelli delle operazioni no: se le categorie ne ricevessero di nuovi al
        // reinserimento, ogni spesa si ritroverebbe attaccata alla categoria
        // sbagliata, con il colore e l'icona di un'altra.
        val casa = categorie.righe.value.first { it.nome == "Casa" }
        assertEquals(casa.id, movimenti.righe.value.single().categoriaId)
    }

    @Test
    fun `esportare in CSV scrive tutte le operazioni`() = runTest(dispatcher) {
        val vm = viewModelCon(
            movimenti = MovimentiFinti(listOf(SPESA_CASA, STIPENDIO)),
            categorie = CategorieFinte(listOf(CASA, SVAGO)),
            ricorrenze = RicorrenzeFinte(emptyList())
        )

        var file = ""
        vm.salvaCsv { file = it }
        runCurrent()

        // Intestazione piu' una riga per operazione.
        assertEquals(3, file.trim().lines().size)
        assertEquals(EsitoDati.Esportato(2), vm.esito.value)
    }

    // --- quello che arriva da fuori ---

    @Test
    fun `un file che non e' un backup non tocca i dati`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(listOf(SPESA_CASA))
        val vm = viewModelCon(movimenti, CategorieFinte(listOf(CASA)), RicorrenzeFinte(emptyList()))

        vm.ripristinaBackup { "questo e' una fotografia, non un backup" }
        runCurrent()

        assertEquals(EsitoDati.FileNonValido, vm.esito.value)
        // Il controllo viene PRIMA di svuotare: un file storto non deve poter
        // lasciare l'utente senza i dati vecchi e senza i nuovi.
        assertEquals(listOf(SPESA_CASA), movimenti.righe.value)
    }

    @Test
    fun `un backup di una versione futura viene rifiutato e non frainteso`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(listOf(SPESA_CASA))
            val vm = viewModelCon(
                movimenti,
                CategorieFinte(listOf(CASA)),
                RicorrenzeFinte(emptyList())
            )

            vm.ripristinaBackup {
                """{"versione":999,"creatoIl":0,"categorie":[],"movimenti":[],"ricorrenze":[]}"""
            }
            runCurrent()

            assertEquals(EsitoDati.VersioneTroppoNuova(999), vm.esito.value)
            assertEquals(listOf(SPESA_CASA), movimenti.righe.value)
        }

    @Test
    fun `un file che non si riesce a leggere diventa un messaggio, non un crash`() =
        runTest(dispatcher) {
            val vm = viewModelCon(
                MovimentiFinti(emptyList()),
                CategorieFinte(listOf(CASA)),
                RicorrenzeFinte(emptyList())
            )

            // Succede davvero: una chiavetta staccata a meta' lettura, un file
            // su un cloud non raggiungibile. Non e' un caso eccezionale, e'
            // la normalita' di qualunque cosa venga da fuori.
            vm.caricaCsv { throw IOException("chiavetta staccata") }
            runCurrent()

            assertEquals(EsitoDati.Fallito("chiavetta staccata"), vm.esito.value)
        }

    @Test
    fun `importare due volte lo stesso file non raddoppia niente`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(emptyList())
        val vm = viewModelCon(movimenti, CategorieFinte(listOf(CASA)), RicorrenzeFinte(emptyList()))
        val csv = """
            data,tipo,categoria,importo,nota
            2026-08-05,addebito,Casa,12.50,spesa
        """.trimIndent()

        vm.caricaCsv { csv }
        runCurrent()
        vm.caricaCsv { csv }
        runCurrent()

        assertEquals(1, movimenti.righe.value.size)
        val esito = vm.esito.value
        assertTrue("atteso un Importato, ricevuto $esito", esito is EsitoDati.Importato)
        assertEquals(1, (esito as EsitoDati.Importato).esito.saltate)
    }

    @Test
    fun `il nome proposto porta la data, cosi' due backup non si chiamano uguale`() {
        val vm = viewModelCon(
            MovimentiFinti(emptyList()),
            CategorieFinte(emptyList()),
            RicorrenzeFinte(emptyList())
        )

        assertEquals("piggysave-2026-08-05.json", vm.nomeFile("json", LocalDate.of(2026, 8, 5)))
    }

    @Test
    fun `cancellare tutto rimette le categorie di partenza`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                Movimento(id = 1, importoCentesimi = 1_000, tipo = Tipo.USCITA, data = 0),
                Movimento(id = 2, importoCentesimi = 2_000, tipo = Tipo.ENTRATA, data = 0)
            )
        )
        // Una categoria inventata dall'utente (o da un import andato storto) e
        // una ricorrenza: devono sparire tutte e due.
        val categorie = CategorieFinte(listOf(CASA, SVAGO))
        val ricorrenze = RicorrenzeFinte(listOf(AFFITTO))
        var saldoAzzerato = false
        val vm = viewModelCon(movimenti, categorie, ricorrenze)

        vm.cancellaTuttiIDati { saldoAzzerato = true }
        runCurrent()

        assertTrue(movimenti.righe.value.isEmpty())
        assertTrue(ricorrenze.righe.value.isEmpty())
        // Il punto del test: NON resta a zero categorie. Senza, l'app non
        // sarebbe usabile e la prima spesa non si potrebbe registrare finche'
        // l'utente non se ne fosse creata una a mano.
        assertEquals(
            categorieDiPartenza().map { it.nome },
            categorie.righe.value.map { it.nome }
        )
        assertTrue("il saldo iniziale deve tornare a zero", saldoAzzerato)

        val esito = vm.esito.value
        assertTrue("atteso uno Svuotato, ricevuto $esito", esito is EsitoDati.Svuotato)
        assertEquals(2, (esito as EsitoDati.Svuotato).quante)
    }

    // --- di comodo ---

    private fun viewModelCon(
        movimenti: MovimentiFinti,
        categorie: CategorieFinte,
        ricorrenze: RicorrenzeFinte
    ) = DatiViewModel(
        movimentoDao = movimenti,
        categoriaDao = categorie,
        ricorrenzaDao = ricorrenze,
        // Nei test la transazione e' un blocco che esegue e basta: quello che
        // qui interessa e' l'ordine delle operazioni, non che siano atomiche.
        inTransazione = { blocco -> blocco() },
        tavolozza = TAVOLOZZA,
        iconaPerNuove = ICONA_PREDEFINITA,
        dispatcher = dispatcher
    )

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

    private class CategorieFinte(iniziali: List<Categoria>) : CategoriaDao {

        val righe = MutableStateFlow(iniziali)

        override fun osservaTutte(): Flow<List<Categoria>> = righe

        /**
         * Con un id gia' scritto lo tiene, con id 0 ne inventa uno.
         *
         * Non e' una comodita' del finto: e' esattamente cio' che fa Room, che
         * con autoGenerate scrive nella INSERT un `nullif(?, 0)`. Un finto che
         * assegnasse sempre un id nuovo farebbe passare un ripristino che sul
         * telefono attacca le spese alle categorie sbagliate.
         */
        override suspend fun inserisci(categoria: Categoria): Long {
            val id = if (categoria.id != 0L) {
                categoria.id
            } else {
                (righe.value.maxOfOrNull { it.id } ?: 0L) + 1
            }
            righe.update { it + categoria.copy(id = id) }
            return id
        }

        override suspend fun aggiorna(categoria: Categoria) {
            righe.update { lista -> lista.map { if (it.id == categoria.id) categoria else it } }
        }

        override suspend fun elimina(categoria: Categoria) {
            righe.update { lista -> lista.filterNot { it.id == categoria.id } }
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

// --- dati di comodo -----------------------------------------------------
//
// Le date qui sono fisse e non ancorate al mese corrente (regola 21 al
// contrario): qui non si filtra per periodo, si controlla che quello che esce
// rientri identico, e una data fissa e' l'unica che non cambia da un giorno
// all'altro.

private val CASA = Categoria(
    id = 1, nome = "Casa", icona = "casa", coloreArgb = 0xFF1565C0.toInt(), ordine = 0
)
private val SVAGO = Categoria(
    id = 2, nome = "Svago", icona = "bicchiere", coloreArgb = 0xFF6A1B9A.toInt(), ordine = 1
)

private val SPESA_CASA = Movimento(
    id = 10, importoCentesimi = 4_580, tipo = Tipo.USCITA, categoriaId = 1,
    nota = "spesa, birra e \"il bar\"", data = 1_754_000_000_000, ricorrenzaId = null
)
private val STIPENDIO = Movimento(
    id = 11, importoCentesimi = 150_000, tipo = Tipo.ENTRATA, categoriaId = null,
    nota = "stipendio", data = 1_754_100_000_000, ricorrenzaId = 5
)
private val SPESA_INTRUSA = Movimento(
    id = 99, importoCentesimi = 999, tipo = Tipo.USCITA, categoriaId = 1,
    nota = "scritta dopo il backup", data = 1_754_200_000_000, ricorrenzaId = null
)

private val AFFITTO = Ricorrenza(
    id = 5, importoCentesimi = 80_000, tipo = Tipo.USCITA, categoriaId = 1,
    nota = "affitto", frequenza = Frequenza.MENSILE, prossimoGiorno = 20_699, attiva = true
)
