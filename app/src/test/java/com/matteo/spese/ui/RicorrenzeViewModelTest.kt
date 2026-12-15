package com.matteo.spese.ui

import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.Conto
import com.matteo.spese.data.contoDiPartenza
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.GeneratoreRicorrenze
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.Tipo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * La modifica di una ricorrenza.
 *
 * La regola e' lo stampo, non le copie: correggerla vale da adesso in poi e non
 * tocca le operazioni gia' generate. I test qui sotto insistono su quel
 * confine, perche' e' l'unico punto in cui una modifica potrebbe riscrivere
 * mesi gia' chiusi o far ricomparire scadenze gia' registrate.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RicorrenzeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val zona = ZoneId.of("Europe/Rome")

    private val oggi: LocalDate = LocalDate.of(2026, 3, 10)

    private val casa = Categoria(id = 1, nome = "Casa", icona = "casa", coloreArgb = 0, ordine = 0)
    private val svago =
        Categoria(id = 2, nome = "Svago", icona = "bicchiere", coloreArgb = 0, ordine = 1)

    @Before
    fun preparaMain() = Dispatchers.setMain(dispatcher)

    @After
    fun rilasciaMain() = Dispatchers.resetMain()

    /** L'affitto: mensile, gia' partito, prossima scadenza il primo di aprile. */
    private fun affitto(
        importo: Long = 80_000,
        prossimo: LocalDate = LocalDate.of(2026, 4, 1),
        tipo: Tipo = Tipo.USCITA,
        categoriaId: Long? = 1
    ) = Ricorrenza(
        id = 1,
        importoCentesimi = importo,
        tipo = tipo,
        categoriaId = categoriaId,
        nota = "affitto",
        frequenza = Frequenza.MENSILE,
        prossimoGiorno = prossimo.toEpochDay(),
        attiva = true
    )

    @Test
    fun `una regola spenta su un conto archiviato non si riaccende`() = runTest(dispatcher) {
        val contanti = Conto(id = 2, nome = "Contanti", icona = "contanti", coloreArgb = 0, archiviato = true)
        val spenta = affitto().copy(attiva = false, contoId = contanti.id)
        val ricorrenze = RicorrenzeFinte(listOf(spenta))
        val vm = RicorrenzeViewModel(
            ricorrenze,
            CategorieFinte(emptyList()),
            GeneratoreRicorrenze(ricorrenze, MovimentiFinti(emptyList()), { it() }, zona),
            dispatcher,
            flowOf(listOf(contoDiPartenza(), contanti))
        )
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.cambiaAttiva(spenta, true)
        runCurrent()

        // Riaccesa, ricomincerebbe a scrivere in un conto che nessun form
        // propone piu'. Spegnerla invece resta sempre possibile.
        assertEquals(false, ricorrenze.righe.value.single().attiva)
        assertEquals(true, vm.stato.value.voci.single().bloccataDaArchivio)
    }

    @Test
    fun `una regola spenta su una categoria archiviata non si riaccende`() = runTest(dispatcher) {
        val palestra = svago.copy(archiviata = true)
        val spenta = affitto(categoriaId = palestra.id).copy(attiva = false)
        val ricorrenze = RicorrenzeFinte(listOf(spenta))
        val vm = RicorrenzeViewModel(
            ricorrenze,
            CategorieFinte(listOf(casa, palestra)),
            GeneratoreRicorrenze(ricorrenze, MovimentiFinti(emptyList()), { it() }, zona),
            dispatcher
        )
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.cambiaAttiva(spenta, true)
        runCurrent()

        // Come per il conto: riaccesa, scriverebbe in una categoria che nessun
        // form propone. E una regola nuova non ci puo' nemmeno nascere.
        assertEquals(false, ricorrenze.righe.value.single().attiva)
        assertEquals(true, vm.stato.value.voci.single().bloccataDaArchivio)
        assertEquals(listOf(casa), vm.stato.value.categorie)
    }

    private fun mondo(
        regole: List<Ricorrenza>,
        movimenti: List<Movimento> = emptyList()
    ): Triple<RicorrenzeViewModel, RicorrenzeFinte, MovimentiFinti> {
        val ricorrenze = RicorrenzeFinte(regole)
        val righe = MovimentiFinti(movimenti)
        val generatore = GeneratoreRicorrenze(
            ricorrenzaDao = ricorrenze,
            movimentoDao = righe,
            inTransazione = { blocco -> blocco() },
            zona = zona
        )
        val vm = RicorrenzeViewModel(
            ricorrenze, CategorieFinte(listOf(casa, svago)), generatore, dispatcher
        )
        return Triple(vm, ricorrenze, righe)
    }

    @Test
    fun `correggere l'importo non tocca le operazioni gia' generate`() = runTest(dispatcher) {
        // Due affitti gia' registrati a 800, come li avrebbe scritti il generatore.
        val gennaio = generata(id = 10, centesimi = 80_000, giorno = LocalDate.of(2026, 1, 1))
        val febbraio = generata(id = 11, centesimi = 80_000, giorno = LocalDate.of(2026, 2, 1))
        val (vm, ricorrenze, movimenti) = mondo(listOf(affitto()), listOf(gennaio, febbraio))

        vm.modifica(
            originale = ricorrenze.righe.value.single(),
            importoCentesimi = 85_000,
            tipo = Tipo.USCITA,
            categoriaId = casa.id,
            nota = "affitto",
            frequenza = Frequenza.MENSILE,
            prossimaScadenza = LocalDate.of(2026, 4, 1)
        )
        runCurrent()

        // La regola vale da adesso: il prossimo affitto sara' 850.
        assertEquals(85_000L, ricorrenze.righe.value.single().importoCentesimi)
        // Ma gennaio e febbraio sono soldi gia' usciti a 800. Riscriverli
        // cambierebbe la storia di due mesi chiusi.
        assertEquals(listOf(80_000L, 80_000L), movimenti.righe.value.map { it.importoCentesimi })
    }

    @Test
    fun `la prossima scadenza non si puo' portare indietro`() = runTest(dispatcher) {
        val (vm, ricorrenze, _) = mondo(listOf(affitto()))

        vm.modifica(
            originale = ricorrenze.righe.value.single(),
            importoCentesimi = 80_000,
            tipo = Tipo.USCITA,
            categoriaId = casa.id,
            nota = "affitto",
            frequenza = Frequenza.MENSILE,
            // Febbraio e' gia' stato generato: rimetterlo "da fare" farebbe
            // ricomparire un addebito gia' registrato.
            prossimaScadenza = LocalDate.of(2026, 2, 1)
        )
        runCurrent()

        assertEquals(
            LocalDate.of(2026, 4, 1).toEpochDay(),
            ricorrenze.righe.value.single().prossimoGiorno
        )
    }

    @Test
    fun `la prossima scadenza si puo' rimandare`() = runTest(dispatcher) {
        val (vm, ricorrenze, _) = mondo(listOf(affitto()))

        vm.modifica(
            originale = ricorrenze.righe.value.single(),
            importoCentesimi = 80_000,
            tipo = Tipo.USCITA,
            categoriaId = casa.id,
            nota = "affitto",
            frequenza = Frequenza.MENSILE,
            prossimaScadenza = LocalDate.of(2026, 5, 1)
        )
        runCurrent()

        // In avanti si puo': serve a saltare un mese senza spegnere la regola.
        assertEquals(
            LocalDate.of(2026, 5, 1).toEpochDay(),
            ricorrenze.righe.value.single().prossimoGiorno
        )
    }

    @Test
    fun `una regola che diventa accredito perde la categoria`() = runTest(dispatcher) {
        val (vm, ricorrenze, _) = mondo(listOf(affitto()))

        vm.modifica(
            originale = ricorrenze.righe.value.single(),
            importoCentesimi = 150_000,
            tipo = Tipo.ENTRATA,
            categoriaId = casa.id,
            nota = "stipendio",
            frequenza = Frequenza.MENSILE,
            prossimaScadenza = LocalDate.of(2026, 4, 1)
        )
        runCurrent()

        val dopo = ricorrenze.righe.value.single()
        assertEquals(Tipo.ENTRATA, dopo.tipo)
        // Le operazioni che nascerebbero da qui finirebbero altrimenti
        // nell'anello delle uscite.
        assertNull(dopo.categoriaId)
    }

    @Test
    fun `correggere una regola non la fa rigenerare`() = runTest(dispatcher) {
        // Prossima scadenza gia' oltre oggi: il generatore non deve avere niente
        // da fare ne' prima ne' dopo la modifica.
        val (vm, ricorrenze, movimenti) = mondo(listOf(affitto()))

        vm.modifica(
            originale = ricorrenze.righe.value.single(),
            importoCentesimi = 85_000,
            tipo = Tipo.USCITA,
            categoriaId = svago.id,
            nota = "affitto",
            frequenza = Frequenza.MENSILE,
            prossimaScadenza = LocalDate.of(2026, 4, 1)
        )
        runCurrent()

        // Il punto: modificare e' un aggiornamento di riga, non un evento che
        // fa scrivere operazioni. Se ne comparisse una, l'idempotenza della
        // regola 17 sarebbe rotta da questa strada nuova.
        assertEquals(0, movimenti.righe.value.size)
    }

    private fun generata(id: Long, centesimi: Long, giorno: LocalDate) = Movimento(
        id = id,
        importoCentesimi = centesimi,
        tipo = Tipo.USCITA,
        categoriaId = casa.id,
        data = giorno.atStartOfDay(zona).toInstant().toEpochMilli(),
        ricorrenzaId = 1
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

    private class RicorrenzeFinte(iniziali: List<Ricorrenza>) : RicorrenzaDao {
        val righe = MutableStateFlow(iniziali)

        override fun osservaTutte(): Flow<List<Ricorrenza>> = righe

        override suspend fun scaduteAl(giorno: Long): List<Ricorrenza> =
            righe.value.filter { it.attiva && it.prossimoGiorno <= giorno }

        override suspend fun inserisci(ricorrenza: Ricorrenza): Long {
            val id = (righe.value.maxOfOrNull { it.id } ?: 0L) + 1
            righe.update { it + ricorrenza.copy(id = id) }
            return id
        }

        override suspend fun aggiorna(ricorrenza: Ricorrenza) {
            righe.update { lista -> lista.map { if (it.id == ricorrenza.id) ricorrenza else it } }
        }

        override suspend fun elimina(ricorrenza: Ricorrenza) {
            righe.update { lista -> lista.filterNot { it.id == ricorrenza.id } }
        }
    }

    private class CategorieFinte(iniziali: List<Categoria>) : CategoriaDao {
        val righe = MutableStateFlow(iniziali)
        override fun osservaTutte(): Flow<List<Categoria>> = righe
        override suspend fun inserisci(categoria: Categoria): Long = 0
        override suspend fun aggiorna(categoria: Categoria) = Unit
        override suspend fun elimina(categoria: Categoria) = Unit
    }
}
