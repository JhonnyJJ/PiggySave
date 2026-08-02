package com.matteo.spese.ui

import com.matteo.spese.data.Categoria
import com.matteo.spese.data.Spesa
import com.matteo.spese.data.SpesaDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Test del ViewModel, sulla JVM del PC: niente telefono, niente emulatore.
 *
 * Sono possibili solo perche' SpeseViewModel si fa passare il DAO dall'esterno.
 * Finche' se lo apriva da solo con AppDatabase.get(context), per provarlo
 * serviva un dispositivo acceso e un test da qualche secondo l'uno: in pratica
 * non lo provava nessuno.
 *
 * Il DAO e' un'interfaccia, quindi qui gliene passiamo una versione finta che
 * tiene le righe in una lista in memoria.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SpeseViewModelTest {

    // UnconfinedTestDispatcher: esegue tutto subito, senza saltare fra thread,
    // e usa un orologio virtuale. E' quello che passiamo sia al ViewModel sia
    // a Dispatchers.Main, che nei test JVM altrimenti non esiste proprio
    // (fuori da Android non c'e' nessun thread principale).
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun preparaIlMainThread() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun rilasciaIlMainThread() {
        Dispatchers.resetMain()
    }

    // --- raggruppamento e ordinamento ---

    @Test
    fun `raggruppa le spese per giorno, dalla piu recente alla piu vecchia`() = runTest(dispatcher) {
        val dao = DaoFinto(
            listOf(
                spesa(id = 1, centesimi = 1000, giorno = giornoDelMese(3)),
                spesa(id = 2, centesimi = 2000, giorno = giornoDelMese(3)),
                spesa(id = 3, centesimi = 500, giorno = giornoDelMese(1))
            )
        )

        val stato = statoDi(dao)

        assertEquals(2, stato.giorni.size)
        assertEquals(giornoDelMese(3), stato.giorni[0].giorno)
        assertEquals(giornoDelMese(1), stato.giorni[1].giorno)
    }

    @Test
    fun `ogni giorno porta con se il proprio totale`() = runTest(dispatcher) {
        val dao = DaoFinto(
            listOf(
                spesa(id = 1, centesimi = 1000, giorno = giornoDelMese(3)),
                spesa(id = 2, centesimi = 2050, giorno = giornoDelMese(3))
            )
        )

        val stato = statoDi(dao)

        assertEquals(3050L, stato.giorni.single().totaleCentesimi)
    }

    @Test
    fun `senza spese lo stato e' vuoto, non nullo`() = runTest(dispatcher) {
        val stato = statoDi(DaoFinto())

        assertEquals(emptyList<GiornoDiSpese>(), stato.giorni)
        assertEquals(0L, stato.totaleMeseCentesimi)
    }

    // --- totali del mese ---

    @Test
    fun `il totale del mese ignora le spese dei mesi precedenti`() = runTest(dispatcher) {
        val dao = DaoFinto(
            listOf(
                spesa(id = 1, centesimi = 1000, giorno = giornoDelMese(5)),
                spesa(id = 2, centesimi = 2000, giorno = giornoDelMese(6)),
                // Questa e' del mese scorso: compare nella lista ma non nel totale.
                spesa(id = 3, centesimi = 9999, giorno = giornoDelMesePrecedente(15))
            )
        )

        val stato = statoDi(dao)

        assertEquals(3000L, stato.totaleMeseCentesimi)
        assertEquals(3, stato.giorni.size)
    }

    @Test
    fun `i totali per categoria vanno dal piu alto al piu basso`() = runTest(dispatcher) {
        val dao = DaoFinto(
            listOf(
                spesa(id = 1, centesimi = 500, giorno = giornoDelMese(2), categoria = Categoria.SVAGO),
                spesa(id = 2, centesimi = 4000, giorno = giornoDelMese(2), categoria = Categoria.CASA),
                spesa(id = 3, centesimi = 1500, giorno = giornoDelMese(2), categoria = Categoria.SPESA),
                spesa(id = 4, centesimi = 1000, giorno = giornoDelMese(2), categoria = Categoria.CASA)
            )
        )

        val stato = statoDi(dao)

        assertEquals(
            listOf(
                Categoria.CASA to 5000L,     // 4000 + 1000, sommate insieme
                Categoria.SPESA to 1500L,
                Categoria.SVAGO to 500L
            ),
            stato.totaliPerCategoria
        )
    }

    // --- eliminazione e annullamento ---

    @Test
    fun `ripristina rimette la spesa con lo stesso id`() = runTest(dispatcher) {
        val originale = spesa(id = 7, centesimi = 1234, giorno = giornoDelMese(4))
        val dao = DaoFinto(listOf(originale))
        val vm = SpeseViewModel(dao, dispatcher)

        vm.elimina(originale)
        runCurrent()
        assertEquals(emptyList<Spesa>(), dao.righe.value)

        vm.ripristina(originale)
        runCurrent()

        // Stesso id, non una copia: e' questa la differenza fra annullare
        // un'eliminazione e reinserire una spesa uguale.
        assertEquals(listOf(originale), dao.righe.value)
        assertEquals(7L, dao.righe.value.single().id)
    }

    @Test
    fun `aggiungi crea una riga nuova, ecco perche' non va bene per annullare`() =
        runTest(dispatcher) {
            val dao = DaoFinto()
            val vm = SpeseViewModel(dao, dispatcher)

            vm.aggiungi(
                importoCentesimi = 1000,
                categoria = Categoria.CASA,
                nota = "   affitto   ",
                data = millisDi(giornoDelMese(4))
            )
            runCurrent()

            val creata = dao.righe.value.single()
            // id 0 significa "l'id lo decidi tu, Room": e' esattamente cio' che
            // NON vuoi quando stai annullando un'eliminazione.
            assertEquals(0L, creata.id)
            assertEquals("affitto", creata.nota)
        }

    // ------------------------------------------------------------------
    // Impalcatura dei test
    // ------------------------------------------------------------------

    /**
     * Fa partire il ViewModel, aspetta il primo stato calcolato e lo restituisce.
     *
     * Il collect serve perche' stato usa SharingStarted.WhileSubscribed: senza
     * nessuno in ascolto il flusso non parte nemmeno, e leggeremmo per sempre
     * il valore iniziale vuoto. backgroundScope viene chiuso da runTest a fine
     * test, quindi non resta niente appeso.
     *
     * runCurrent() e non advanceUntilIdle(): quest'ultimo manderebbe avanti
     * l'orologio virtuale all'infinito, perche' il flusso del giorno corrente
     * si risveglia a ogni mezzanotte e non finisce mai.
     */
    private fun kotlinx.coroutines.test.TestScope.statoDi(dao: SpesaDao): StatoSpese {
        val vm = SpeseViewModel(dao, dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()
        return vm.stato.value
    }

    /**
     * Il DAO vero parla con SQLite; questo tiene tutto in una lista in memoria.
     * Riproduce pero' l'ordinamento della query vera (data DESC, id DESC),
     * altrimenti il test darebbe per buono un ordine che sul telefono non c'e'.
     */
    private class DaoFinto(iniziali: List<Spesa> = emptyList()) : SpesaDao {

        val righe = MutableStateFlow(iniziali)

        override fun osservaTutte(): Flow<List<Spesa>> = righe.map { lista ->
            lista.sortedWith(compareByDescending<Spesa> { it.data }.thenByDescending { it.id })
        }

        override suspend fun inserisci(spesa: Spesa) {
            righe.update { it + spesa }
        }

        override suspend fun elimina(spesa: Spesa) {
            righe.update { lista -> lista.filterNot { it.id == spesa.id } }
        }
    }
}

// --- date di comodo -----------------------------------------------------
//
// I test si ancorano al mese corrente vero, perche' e' quello che il ViewModel
// considera "questo mese". Usare date fisse tipo il 2024 farebbe fallire il
// test sui totali appena cambia l'anno.

private fun giornoDelMese(giorno: Int): LocalDate =
    YearMonth.now().atDay(giorno)

private fun giornoDelMesePrecedente(giorno: Int): LocalDate =
    YearMonth.now().minusMonths(1).atDay(giorno)

private fun millisDi(giorno: LocalDate): Long =
    giorno.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun spesa(
    id: Long,
    centesimi: Long,
    giorno: LocalDate,
    categoria: Categoria = Categoria.SPESA
) = Spesa(
    id = id,
    importoCentesimi = centesimi,
    categoria = categoria,
    data = millisDi(giorno)
)
