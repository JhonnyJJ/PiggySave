package com.matteo.spese.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.matteo.spese.data.CATEGORIE_INIZIALI
import com.matteo.spese.data.contoDiPartenza
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.Tipo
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

@OptIn(ExperimentalCoroutinesApi::class)
class CategorieViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun preparaIlMainThread() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun rilasciaIlMainThread() {
        Dispatchers.resetMain()
    }

    // --- conteggio delle operazioni ---

    @Test
    fun `ogni categoria sa da quante operazioni e' usata`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscitaIn(CASA, id = 1),
                uscitaIn(CASA, id = 2),
                uscitaIn(SVAGO, id = 3)
            )
        )

        val voci = vociDi(movimenti)

        assertEquals(2, voci.first { it.categoria == CASA }.operazioni)
        assertEquals(1, voci.first { it.categoria == SVAGO }.operazioni)
        assertEquals(0, voci.first { it.categoria == SALUTE }.operazioni)
    }

    @Test
    fun `le entrate non contano per nessuna categoria`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                Movimento(id = 1, importoCentesimi = 1_000, tipo = Tipo.ENTRATA, categoriaId = null),
                uscitaIn(CASA, id = 2)
            )
        )

        val voci = vociDi(movimenti)

        // Un'entrata ha categoriaId null: se finisse in un conteggio, bloccherebbe
        // l'eliminazione di una categoria a cui non appartiene.
        assertEquals(1, voci.first { it.categoria == CASA }.operazioni)
        assertTrue(voci.first { it.categoria == SVAGO }.eliminabile)
    }

    @Test
    fun `una categoria libera si puo' eliminare, una in uso no`() = runTest(dispatcher) {
        val voci = vociDi(MovimentiFinti(listOf(uscitaIn(CASA, id = 1))))

        assertFalse(voci.first { it.categoria == CASA }.eliminabile)
        assertTrue(voci.first { it.categoria == SVAGO }.eliminabile)
    }

    // --- scritture ---

    @Test
    fun `eliminare una categoria in uso non la cancella`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(listOf(uscitaIn(CASA, id = 1)))
        val categorie = CategorieFinte()
        val vm = avvia(movimenti, categorie)

        vm.elimina(CASA)
        runCurrent()

        // Il controllo vive nel ViewModel, non solo nel pulsante nascosto:
        // e' l'unico punto che regge davvero l'invariante.
        assertTrue(categorie.righe.value.contains(CASA))
    }

    @Test
    fun `eliminare una categoria libera la cancella`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(listOf(uscitaIn(CASA, id = 1)))
        val categorie = CategorieFinte()
        val vm = avvia(movimenti, categorie)

        vm.elimina(SVAGO)
        runCurrent()

        assertEquals(listOf(CASA, SALUTE), categorie.righe.value)
    }

    // --- archivio ---

    @Test
    fun `archiviare una categoria in uso la tiene, con le sue operazioni`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(listOf(uscitaIn(CASA, id = 1)))
            val categorie = CategorieFinte()
            val vm = avvia(movimenti, categorie)

            vm.archivia(CASA, archiviata = true)
            runCurrent()

            // La riga resta e l'operazione la punta ancora: e' quello che fa
            // restare i mesi passati come erano.
            assertTrue(categorie.righe.value.single { it.id == CASA.id }.archiviata)
            assertEquals(CASA.id, movimenti.righe.value.single().categoriaId)
        }

    @Test
    fun `una ricorrenza accesa impedisce di archiviare, una spenta no`() =
        runTest(dispatcher) {
            val categorie = CategorieFinte()
            val regole = MutableStateFlow(
                listOf(regolaIn(CASA, id = 1, attiva = true), regolaIn(SVAGO, id = 2, attiva = false))
            )
            val vm = avvia(MovimentiFinti(), categorie, regole)

            assertFalse(vm.stato.value.voci.first { it.categoria.id == CASA.id }.archiviabile)
            assertTrue(vm.stato.value.voci.first { it.categoria.id == SVAGO.id }.archiviabile)

            vm.archivia(CASA, archiviata = true)
            vm.archivia(SVAGO, archiviata = true)
            runCurrent()

            // Il controllo vive nel ViewModel, come per l'eliminazione.
            assertFalse(categorie.righe.value.single { it.id == CASA.id }.archiviata)
            assertTrue(categorie.righe.value.single { it.id == SVAGO.id }.archiviata)
        }

    @Test
    fun `riattivare una categoria archiviata si puo' sempre`() = runTest(dispatcher) {
        val categorie = CategorieFinte(listOf(CASA.copy(archiviata = true), SVAGO))
        val regole = MutableStateFlow(listOf(regolaIn(CASA, id = 1, attiva = true)))
        val vm = avvia(MovimentiFinti(), categorie, regole)

        vm.archivia(CASA, archiviata = false)
        runCurrent()

        assertFalse(categorie.righe.value.single { it.id == CASA.id }.archiviata)
    }

    @Test
    fun `salvare il form non disfa l'archivio`() = runTest(dispatcher) {
        val categorie = CategorieFinte(listOf(CASA.copy(archiviata = true), SVAGO))
        val vm = avvia(MovimentiFinti(), categorie)

        // Il form costruisce la categoria da salvare con copy(): se partisse da
        // una copia vecchia, rinominare la riporterebbe fra quelle in uso.
        vm.aggiorna(CASA.copy(nome = "Abitazione", archiviata = false))
        runCurrent()

        val salvata = categorie.righe.value.single { it.id == CASA.id }
        assertEquals("Abitazione", salvata.nome)
        assertTrue(salvata.archiviata)
    }

    @Test
    fun `le archiviate stanno in fondo all'elenco`() = runTest(dispatcher) {
        val categorie = CategorieFinte(listOf(CASA.copy(archiviata = true), SVAGO, SALUTE))
        val vm = avvia(MovimentiFinti(), categorie)

        assertEquals(
            listOf(SVAGO.id, SALUTE.id, CASA.id),
            vm.stato.value.voci.map { it.categoria.id }
        )
    }

    // --- il form di modifica ---

    @Test
    fun `il form propone anche la categoria archiviata che l'operazione ha gia'`() {
        val archiviata = CASA.copy(archiviata = true)

        assertEquals(
            listOf(SVAGO, archiviata),
            categoriePerIlForm(listOf(SVAGO), archiviata, Tipo.USCITA)
        )
    }

    @Test
    fun `il form non aggiunge niente se la categoria e' in uso o di un altro verso`() {
        assertEquals(listOf(CASA, SVAGO), categoriePerIlForm(listOf(CASA, SVAGO), CASA, Tipo.USCITA))
        assertEquals(listOf(SVAGO), categoriePerIlForm(listOf(SVAGO), null, Tipo.USCITA))
        // Una categoria di uscite archiviata non deve comparire fra quelle
        // proposte a un accredito.
        assertEquals(
            listOf(SVAGO),
            categoriePerIlForm(listOf(SVAGO), CASA.copy(archiviata = true), Tipo.ENTRATA)
        )
    }

    @Test
    fun `una categoria nuova si accoda in fondo all'ordine`() = runTest(dispatcher) {
        val categorie = CategorieFinte()
        val vm = avvia(MovimentiFinti(), categorie)

        vm.crea(nome = "  Palestra  ", icona = "sport", coloreArgb = 0xFF00695C.toInt())
        runCurrent()

        val creata = categorie.righe.value.last()
        // L'ordine piu' alto era 2 (SALUTE): la nuova prende 3, cosi' le fette
        // gia' sul cerchio non cambiano posto.
        assertEquals(3, creata.ordine)
        assertEquals("Palestra", creata.nome)   // spazi ai bordi tolti
    }

    @Test
    fun `la prima categoria di un'app vuota parte da zero`() = runTest(dispatcher) {
        val categorie = CategorieFinte(emptyList())
        val vm = avvia(MovimentiFinti(), categorie)

        vm.crea(nome = "Spesa", icona = "carrello", coloreArgb = TAVOLOZZA.first())
        runCurrent()

        assertEquals(0, categorie.righe.value.single().ordine)
    }

    @Test
    fun `rinominare non tocca le operazioni che la usano`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(listOf(uscitaIn(CASA, id = 1)))
        val categorie = CategorieFinte()
        val vm = avvia(movimenti, categorie)

        vm.aggiorna(CASA.copy(nome = " Abitazione "))
        runCurrent()

        assertEquals("Abitazione", categorie.righe.value.first { it.id == CASA.id }.nome)
        // L'operazione punta all'id, non al nome: rinominare non la stacca.
        assertEquals(CASA.id, movimenti.righe.value.single().categoriaId)
    }

    // --- nomi ---

    @Test
    fun `un nome gia' usato non e' libero, a prescindere dalle maiuscole`() =
        runTest(dispatcher) {
            val voci = vociDi(MovimentiFinti())

            assertFalse(voci.nomeLibero("Casa"))
            assertFalse(voci.nomeLibero("  casa  "))
            assertTrue(voci.nomeLibero("Palestra"))
        }

    @Test
    fun `una categoria non si fa concorrenza da sola`() = runTest(dispatcher) {
        val voci = vociDi(MovimentiFinti())

        // Senza questo, cambiare colore a "Casa" sarebbe impossibile senza
        // prima rinominarla.
        assertTrue(voci.nomeLibero("Casa", sePropria = CASA.id))
        assertFalse(voci.nomeLibero("Casa", sePropria = SVAGO.id))
    }

    @Test
    fun `un nome vuoto non e' mai libero`() = runTest(dispatcher) {
        val voci = vociDi(MovimentiFinti())

        assertFalse(voci.nomeLibero(""))
        assertFalse(voci.nomeLibero("   "))
    }

    // --- la tavolozza e i dati gia' esistenti ---

    @Test
    fun `la tavolozza contiene i colori delle categorie iniziali`() {
        // Se un colore iniziale non fosse nella tavolozza, aprendo quella
        // categoria nessuna casella risulterebbe selezionata e l'utente
        // vedrebbe una scelta che non ha mai fatto.
        val mancanti = CATEGORIE_INIZIALI
            .map { it.coloreArgb }
            .filterNot { it in TAVOLOZZA }

        assertEquals(emptyList<Int>(), mancanti)
    }

    @Test
    fun `il conto di partenza ha un colore e un'icona che il catalogo conosce`() {
        // Stesso motivo delle categorie: quando i conti si potranno modificare,
        // aprendo il conto principale il selettore deve trovare le sue scelte.
        assertTrue(contoDiPartenza().coloreArgb in TAVOLOZZA)
        assertTrue(contoDiPartenza().icona in ICONE)
    }

    @Test
    fun `la tavolozza non ha colori ripetuti`() {
        assertEquals(TAVOLOZZA.size, TAVOLOZZA.toSet().size)
    }

    @Test
    fun `le icone delle categorie iniziali esistono nel catalogo`() {
        val mancanti = CATEGORIE_INIZIALI.map { it.icona }.filterNot { it in ICONE }

        assertEquals(emptyList<String>(), mancanti)
    }

    // --- il colore fatto a mano ---

    @Test
    fun `un colore fatto a mano si rilegge con la stessa tonalita'`() {
        // E' il giro che fa il form: cursori -> colore salvato -> cursori, se si
        // riapre la categoria. Se non tornasse, riaprendola i cursori
        // salterebbero da un'altra parte senza che nessuno li abbia toccati.
        listOf(0f, 45f, 120f, 210f, 359f).forEach { tonalita ->
            val argb = coloreLibero(tonalita, 0.8f)
            val (riletta, _) = tonalitaEIntensitaDi(argb)
            assertEquals("tonalita' $tonalita", tonalita, riletta, 1f)
        }
    }

    @Test
    fun `un colore fatto a mano si rilegge con la stessa intensita'`() {
        listOf(0.3f, 0.5f, 0.85f, 1f).forEach { intensita ->
            val argb = coloreLibero(200f, intensita)
            val (_, riletta) = tonalitaEIntensitaDi(argb)
            assertEquals("intensita' $intensita", intensita, riletta, 0.02f)
        }
    }

    @Test
    fun `i colori fatti a mano sono sempre opachi`() {
        // Senza il canale alfa pieno la fetta sull'anello risulterebbe
        // semitrasparente e mescolata col fondo, diversa da come appariva nel
        // selettore.
        val argb = coloreLibero(120f, 0.7f)
        assertEquals(0xFF, (argb ushr 24) and 0xFF)
    }

    @Test
    fun `tonalita' fuori scala non fanno esplodere niente`() {
        // I cursori non ci arrivano, ma la funzione e' pubblica: meglio che
        // limiti invece di produrre un colore senza senso.
        assertEquals(coloreLibero(0f, 0.5f), coloreLibero(-30f, 0.5f))
        assertEquals(coloreLibero(360f, 0.5f), coloreLibero(400f, 0.5f))
        assertEquals(coloreLibero(100f, 1f), coloreLibero(100f, 3f))
    }

    // --- il colore sul tema scuro ---

    @Test
    fun `sul tema chiaro il colore scelto non viene toccato`() {
        // I colori delle categorie sono dati dell'utente, non parte del tema:
        // dove non c'e' un problema di leggibilita' restano esattamente quelli.
        TAVOLOZZA.forEach { argb ->
            assertEquals(argb, Color(argb).adattaA(sfondoScuro = false).toArgb())
        }
    }

    @Test
    fun `sul tema scuro nessun colore resta troppo scuro per vedersi`() {
        // Il tema scuro dell'app ha lo sfondo NERO PIENO (vedi aSfondoNero in
        // Theme.kt): li' sopra un colore scuro non e' smorto, e' invisibile.
        // Passa perche' la luminosita' e' fissa, non perche' i diciotto colori
        // della tavolozza siano stati scelti bene: vale anche per il
        // diciannovesimo che qualcuno aggiungera'.
        TAVOLOZZA.forEach { argb ->
            val adattato = Color(argb).adattaA(sfondoScuro = true).toArgb()
            assertTrue(
                "${esa(argb)} diventa ${esa(adattato)}, troppo scuro sul nero",
                canaleMassimo(adattato) >= 0.85f
            )
        }
    }

    @Test
    fun `sul tema scuro nessun colore sbiadisce in grigio`() {
        // E' il difetto della prima versione, che schiariva mescolando bianco:
        // il bianco che entra si porta via anche l'intensita', e verde, verde
        // acqua e marrone finivano in tre grigi che sull'anello, una fetta
        // accanto all'altra, si leggevano come lo stesso colore.
        TAVOLOZZA.forEach { argb ->
            val adattato = Color(argb).adattaA(sfondoScuro = true).toArgb()
            val (_, intensita) = tonalitaEIntensitaDi(adattato)
            assertTrue(
                "${esa(argb)} diventa ${esa(adattato)}, ormai grigio",
                intensita >= 0.15f
            )
        }
    }

    @Test
    fun `sul tema scuro la tonalita' resta quella scelta`() {
        // Schiarire non e' cambiare colore: un blu deve restare blu, o sul tema
        // scuro l'utente non ritroverebbe la scelta che ha fatto. La tonalita'
        // e' anche l'unica cosa che distingue una fetta dell'anello da un'altra.
        TAVOLOZZA.forEach { argb ->
            val (prima, intensita) = tonalitaEIntensitaDi(argb)
            // Un grigio non ha una tonalita' da conservare: nella tavolozza non
            // ce ne sono, ma l'utente puo' fabbricarsene uno coi cursori.
            if (intensita < 0.1f) return@forEach

            val (dopo, _) =
                tonalitaEIntensitaDi(Color(argb).adattaA(sfondoScuro = true).toArgb())
            assertEquals("tonalita' di ${esa(argb)}", prima, dopo, 1f)
        }
    }

    /** Quanto e' acceso il canale piu' acceso, da 0 a 1. */
    private fun canaleMassimo(argb: Int): Float =
        maxOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF) / 255f

    /** Solo per i messaggi di errore: un colore si riconosce scritto in esa. */
    private fun esa(argb: Int): String = "%06X".format(argb and 0xFFFFFF)

    @Test
    fun `ogni icona del catalogo ha un nome leggibile`() {
        // I due elenchi stanno in Icone.kt uno sotto l'altro e nulla obbliga a
        // tenerli allineati: aggiungerne una e scordare l'altra darebbe una
        // casella muta nel selettore. Meglio che fallisca qui.
        assertEquals(ICONE.keys, NOMI_ICONE.keys)
    }

    // ------------------------------------------------------------------
    // Impalcatura
    // ------------------------------------------------------------------

    private fun TestScope.avvia(
        movimenti: MovimentoDao,
        categorie: CategoriaDao,
        ricorrenze: Flow<List<Ricorrenza>> = MutableStateFlow(emptyList())
    ): CategorieViewModel {
        val vm = CategorieViewModel(movimenti, categorie, dispatcher, ricorrenze)
        // Senza qualcuno in ascolto il flusso non parte (WhileSubscribed) e lo
        // stato resterebbe vuoto, comprese le informazioni su cui il ViewModel
        // decide se una categoria si puo' eliminare.
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()
        return vm
    }

    private fun TestScope.vociDi(movimenti: MovimentoDao): List<VoceCategoria> =
        avvia(movimenti, CategorieFinte()).stato.value.voci

    private class MovimentiFinti(iniziali: List<Movimento> = emptyList()) : MovimentoDao {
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

    private class CategorieFinte(
        iniziali: List<Categoria> = listOf(CASA, SVAGO, SALUTE)
    ) : CategoriaDao {
        val righe = MutableStateFlow(iniziali)
        override fun osservaTutte(): Flow<List<Categoria>> = righe
        override suspend fun inserisci(categoria: Categoria): Long {
            val id = (righe.value.maxOfOrNull { it.id } ?: 0L) + 1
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
}

private val CASA = Categoria(
    id = 1, nome = "Casa", icona = "casa", coloreArgb = 0xFF1565C0.toInt(), ordine = 0
)
private val SVAGO = Categoria(
    id = 2, nome = "Svago", icona = "bicchiere", coloreArgb = 0xFF6A1B9A.toInt(), ordine = 1
)
private val SALUTE = Categoria(
    id = 3, nome = "Salute", icona = "salute", coloreArgb = 0xFFC62828.toInt(), ordine = 2
)

private fun regolaIn(categoria: Categoria, id: Long, attiva: Boolean) = Ricorrenza(
    id = id,
    importoCentesimi = 1_000,
    tipo = Tipo.USCITA,
    categoriaId = categoria.id,
    frequenza = Frequenza.MENSILE,
    prossimoGiorno = 0,
    attiva = attiva
)

private fun uscitaIn(categoria: Categoria, id: Long) = Movimento(
    id = id,
    importoCentesimi = 1_000,
    tipo = Tipo.USCITA,
    categoriaId = categoria.id
)
