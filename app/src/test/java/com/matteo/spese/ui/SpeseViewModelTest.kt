package com.matteo.spese.ui

import com.matteo.spese.data.Categoria
import com.matteo.spese.data.CategoriaDao
import com.matteo.spese.data.Conto
import com.matteo.spese.data.ID_CONTO_PRINCIPALE
import com.matteo.spese.data.contoDiPartenza
import com.matteo.spese.data.Movimento
import com.matteo.spese.data.MovimentoDao
import com.matteo.spese.data.Periodo
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.Ricorrenza
import com.matteo.spese.data.RicorrenzaDao
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.Verso
import com.matteo.spese.data.vaBenePer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Test del ViewModel, sulla JVM del PC: niente telefono, niente emulatore.
 *
 * Sono possibili solo perche' SpeseViewModel si fa passare i DAO dall'esterno.
 * I DAO sono interfacce, quindi qui gliene passiamo versioni finte che tengono
 * le righe in memoria.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SpeseViewModelTest {

    // UnconfinedTestDispatcher: esegue tutto subito e usa un orologio virtuale.
    // Lo passiamo sia al ViewModel sia a Dispatchers.Main, che nei test JVM
    // altrimenti non esiste proprio (fuori da Android non c'e' un main thread).
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun preparaIlMainThread() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun rilasciaIlMainThread() {
        Dispatchers.resetMain()
    }

    // --- saldo ---

    @Test
    fun `il saldo e' le entrate meno le uscite`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                entrata(id = 1, centesimi = 150_000, giorno = giornoDelMese(1)),
                uscita(id = 2, centesimi = 4_580, giorno = giornoDelMese(2), categoria = CASA),
                uscita(id = 3, centesimi = 1_250, giorno = giornoDelMese(3), categoria = SVAGO)
            )
        )

        val stato = statoDi(movimenti)

        assertEquals(150_000L - 4_580L - 1_250L, stato.saldoCentesimi)
    }

    @Test
    fun `il saldo puo' andare sotto zero`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(uscita(id = 1, centesimi = 5_000, giorno = giornoDelMese(1), categoria = CASA))
        )

        assertEquals(-5_000L, statoDi(movimenti).saldoCentesimi)
    }

    @Test
    fun `il saldo iniziale si somma al saldo`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(uscita(id = 1, centesimi = 5_000, giorno = giornoDelMese(2), categoria = CASA))
        )

        val stato = statoDi(movimenti, saldoIniziale = 200_000)

        assertEquals(200_000L - 5_000L, stato.saldoCentesimi)
    }

    @Test
    fun `il saldo iniziale non entra nei totali del periodo`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(entrata(id = 1, centesimi = 10_000, giorno = giornoDelMese(2)))
        )

        // E' il motivo per cui il saldo iniziale e' una preferenza e non un
        // movimento: da movimento cadrebbe per forza dentro un periodo, e quel
        // mese risulterebbe con duemila euro di entrate mai entrate. Sommato
        // fuori da calcola() non ha una data, quindi non ha un periodo in cui
        // finire per sbaglio.
        val stato = statoDi(movimenti, saldoIniziale = 200_000)

        assertEquals(10_000L, stato.totaleAccreditiPeriodo)
        assertEquals(210_000L, stato.saldoCentesimi)
    }

    @Test
    fun `senza movimenti il saldo e' zero e la lista e' vuota`() = runTest(dispatcher) {
        val stato = statoDi(MovimentiFinti())

        assertEquals(0L, stato.saldoCentesimi)
        assertEquals(emptyList<GiornoDiMovimenti>(), stato.giorni)
    }

    // --- raggruppamento per giorno ---

    @Test
    fun `raggruppa i movimenti per giorno, dal piu recente al piu vecchio`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(3), categoria = CASA),
                    uscita(id = 2, centesimi = 2_000, giorno = giornoDelMese(3), categoria = CASA),
                    uscita(id = 3, centesimi = 500, giorno = giornoDelMese(1), categoria = SVAGO)
                )
            )

            val stato = statoDi(movimenti)

            assertEquals(2, stato.giorni.size)
            assertEquals(giornoDelMese(3), stato.giorni[0].giorno)
            assertEquals(giornoDelMese(1), stato.giorni[1].giorno)
        }

    @Test
    fun `il netto del giorno tiene conto del verso dei movimenti`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                entrata(id = 1, centesimi = 10_000, giorno = giornoDelMese(3)),
                uscita(id = 2, centesimi = 2_500, giorno = giornoDelMese(3), categoria = CASA)
            )
        )

        assertEquals(7_500L, statoDi(movimenti).giorni.single().nettoCentesimi)
    }

    @Test
    fun `ogni voce porta con se la categoria gia' risolta`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(2), categoria = SALUTE))
        )

        val voce = statoDi(movimenti).giorni.single().voci.single()

        assertEquals(SALUTE, voce.categoria)
    }

    @Test
    fun `un'entrata non ha categoria e la cosa non rompe niente`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(entrata(id = 1, centesimi = 10_000, giorno = giornoDelMese(2)))
        )

        val voce = statoDi(movimenti).giorni.single().voci.single()

        assertNull(voce.categoria)
    }

    // --- uscite del mese ---

    @Test
    fun `le uscite del mese sono ordinate dalla categoria piu costosa`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 500, giorno = giornoDelMese(2), categoria = SVAGO),
                uscita(id = 2, centesimi = 4_000, giorno = giornoDelMese(2), categoria = CASA),
                uscita(id = 3, centesimi = 1_500, giorno = giornoDelMese(2), categoria = SALUTE),
                uscita(id = 4, centesimi = 1_000, giorno = giornoDelMese(2), categoria = CASA)
            )
        )

        val stato = statoDi(movimenti)

        assertEquals(
            listOf(
                CASA to 5_000L,      // 4000 + 1000, sommate insieme
                SALUTE to 1_500L,
                SVAGO to 500L
            ),
            stato.usciteDelPeriodo.map { it.categoria to it.totaleCentesimi }
        )
        assertEquals(7_000L, stato.totaleUscitePeriodo)
    }

    @Test
    fun `le categorie senza spese restano fuori dal grafico ma non spariscono`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(2), categoria = CASA))
            )

            val stato = statoDi(movimenti)

            // CASA ha una fetta, le altre due no: sul cerchio non ci vanno,
            // altrimenti resterebbero zone senza colore.
            assertEquals(listOf(CASA), stato.usciteInOrdine.map { it.categoria })
            // Ma devono restare raggiungibili in un tocco, altrimenti a inizio
            // mese non ci sarebbe modo di registrare in una categoria nuova.
            assertEquals(listOf(SVAGO, SALUTE), stato.categorieSenzaUscite)
        }

    @Test
    fun `il grafico segue l'ordine delle categorie, la legenda gli importi`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(2), categoria = CASA),
                    uscita(id = 2, centesimi = 9_000, giorno = giornoDelMese(2), categoria = SALUTE),
                    uscita(id = 3, centesimi = 5_000, giorno = giornoDelMese(2), categoria = SVAGO)
                )
            )

            val stato = statoDi(movimenti)

            // Il grafico: ordine delle categorie, cosi' le fette (e le icone
            // che le seguono) non cambiano posto a ogni spesa registrata.
            assertEquals(
                listOf(CASA, SVAGO, SALUTE),
                stato.usciteInOrdine.map { it.categoria }
            )
            // La legenda: classifica per importo.
            assertEquals(
                listOf(SALUTE, SVAGO, CASA),
                stato.usciteDelPeriodo.map { it.categoria }
            )
        }

    @Test
    fun `le entrate non compaiono fra le uscite del mese`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                entrata(id = 1, centesimi = 200_000, giorno = giornoDelMese(1)),
                uscita(id = 2, centesimi = 3_000, giorno = giornoDelMese(1), categoria = CASA)
            )
        )

        val stato = statoDi(movimenti)

        // Se l'entrata finisse nel grafico, il mese sembrerebbe costato 203 euro.
        assertEquals(3_000L, stato.totaleUscitePeriodo)
        assertEquals(1, stato.usciteDelPeriodo.size)
    }

    @Test
    fun `gli accrediti del mese hanno un totale loro, separato dalle uscite`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    entrata(id = 1, centesimi = 150_000, giorno = giornoDelMese(1)),
                    entrata(id = 2, centesimi = 50_000, giorno = giornoDelMese(2)),
                    uscita(id = 3, centesimi = 3_000, giorno = giornoDelMese(2), categoria = CASA)
                )
            )

            val stato = statoDi(movimenti)

            // I due numeri stanno affiancati al centro dell'anello: se si
            // mescolassero, li' comparirebbe una cifra che non vuol dire niente.
            assertEquals(200_000L, stato.totaleAccreditiPeriodo)
            assertEquals(3_000L, stato.totaleUscitePeriodo)
        }

    @Test
    fun `gli accrediti dei mesi precedenti non entrano nel totale del mese`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    entrata(id = 1, centesimi = 10_000, giorno = giornoDelMese(2)),
                    entrata(id = 2, centesimi = 99_000, giorno = giornoDelMesePrecedente(15))
                )
            )

            val stato = statoDi(movimenti)

            assertEquals(10_000L, stato.totaleAccreditiPeriodo)
            // Il saldo invece li conta entrambi: viene da sempre, non dal mese.
            assertEquals(109_000L, stato.saldoCentesimi)
        }

    @Test
    fun `le uscite dei mesi precedenti restano nella lista ma non nel totale`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(5), categoria = CASA),
                    uscita(
                        id = 2,
                        centesimi = 9_999,
                        giorno = giornoDelMesePrecedente(15),
                        categoria = CASA
                    )
                )
            )

            val stato = statoDi(movimenti)

            assertEquals(1_000L, stato.totaleUscitePeriodo)
            assertEquals(2, stato.giorni.size)
        }

    @Test
    fun `un'uscita la cui categoria e' stata cancellata non finisce nel grafico`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    Movimento(
                        id = 1,
                        importoCentesimi = 2_000,
                        tipo = Tipo.USCITA,
                        categoriaId = 999,        // categoria che non esiste piu'
                        data = millisDi(giornoDelMese(2))
                    )
                )
            )

            val stato = statoDi(movimenti)

            // Resta visibile fra i movimenti: i soldi sono usciti davvero.
            assertEquals(1, stato.giorni.single().voci.size)
            // Ma non ha una fetta: non saprebbe che colore e che icona avere.
            assertEquals(emptyList<TotaleCategoria>(), stato.usciteDelPeriodo)
        }

    // --- quanto pesa ogni categoria ---

    @Test
    fun `la percentuale di una categoria e' sul totale uscito nel periodo`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 7_500, giorno = giornoDelMese(2), categoria = CASA),
                    uscita(id = 2, centesimi = 2_500, giorno = giornoDelMese(3), categoria = SVAGO),
                    // Le entrate non c'entrano: la quota e' sulle uscite.
                    entrata(id = 3, centesimi = 100_000, giorno = giornoDelMese(4))
                )
            )

            val stato = statoDi(movimenti)

            assertEquals(listOf(75, 25), stato.usciteDelPeriodo.map { it.percentuale })
        }

    @Test
    fun `le uscite senza categoria restano nel denominatore`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 5_000, giorno = giornoDelMese(2), categoria = CASA),
                Movimento(
                    id = 2,
                    importoCentesimi = 5_000,
                    tipo = Tipo.USCITA,
                    categoriaId = null,
                    data = millisDi(giornoDelMese(3))
                )
            )
        )

        val stato = statoDi(movimenti)

        // Casa e' meta' di quello che e' uscito, non il 100%: l'altra meta' e'
        // uscita davvero, e sta nel totale che l'utente legge al centro
        // dell'anello. Dividere solo per le categorie disegnate darebbe una
        // somma di 100% che non torna con quel numero.
        assertEquals(10_000L, stato.totaleUscitePeriodo)
        assertEquals(50, stato.usciteDelPeriodo.single().percentuale)
    }

    @Test
    fun `una spesa sotto il mezzo punto vale zero e non uno`() {
        // Zero e' il modo di dire "esiste ma non arriva all'uno per cento": chi
        // la mostra scrive "<1%". Alzarla a 1 farebbe una somma oltre il 100.
        assertEquals(0, quotaPercento(parte = 30, totale = 100_000))
        assertEquals(1, quotaPercento(parte = 700, totale = 100_000))
    }

    @Test
    fun `senza uscite la percentuale non divide per zero`() {
        assertEquals(0, quotaPercento(parte = 0, totale = 0))
    }

    @Test
    fun `la percentuale si arrotonda invece di troncare`() {
        // 2/3 e' 66,66%: troncando darebbe 66, che sommato agli altri lascia
        // sempre un punto per strada.
        assertEquals(67, quotaPercento(parte = 2, totale = 3))
        assertEquals(33, quotaPercento(parte = 1, totale = 3))
    }

    // --- l'elenco per categoria ---

    @Test
    fun `l'elenco per categoria e' in ordine di spesa, dalla piu' grande`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(2), categoria = CASA),
                    uscita(id = 2, centesimi = 9_000, giorno = giornoDelMese(3), categoria = SVAGO),
                    uscita(id = 3, centesimi = 5_000, giorno = giornoDelMese(4), categoria = SALUTE)
                )
            )

            val gruppi = statoDi(movimenti).gruppiDelPeriodo

            // Non l'ordine delle categorie (quello serve all'anello, per tenere
            // ferme le fette): qui la domanda e' "in cosa se ne va di piu'".
            assertEquals(listOf(SVAGO.id, SALUTE.id, CASA.id), gruppi.map { it.chiave })
            assertEquals(listOf(9_000L, 5_000L, 1_000L), gruppi.map { it.totaleCentesimi })
        }

    @Test
    fun `gli accrediti stanno in un gruppo loro, e senza percentuale`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                entrata(id = 1, centesimi = 150_000, giorno = giornoDelMese(1)),
                uscita(id = 2, centesimi = 9_000, giorno = giornoDelMese(3), categoria = SVAGO)
            )
        )

        val gruppi = statoDi(movimenti).gruppiDelPeriodo

        // In cima, perche' sono l'altra cosa: soldi entrati, che in una
        // classifica di quanto si e' speso non hanno un posto.
        val accrediti = gruppi.first()
        assertEquals(CHIAVE_ACCREDITI, accrediti.chiave)
        assertEquals(150_000L, accrediti.totaleCentesimi)
        // Una percentuale ci sarebbe solo se fossero una parte delle uscite.
        assertNull(accrediti.percentuale)
    }

    @Test
    fun `le uscite senza categoria hanno un gruppo loro`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                Movimento(
                    id = 1,
                    importoCentesimi = 3_000,
                    tipo = Tipo.USCITA,
                    categoriaId = null,
                    data = millisDi(giornoDelMese(2))
                )
            )
        )

        val gruppi = statoDi(movimenti).gruppiDelPeriodo

        // Nell'anello non hanno una fetta, ma qui l'elenco prende il posto della
        // lista completa: senza un gruppo per loro, quei soldi sparirebbero
        // dall'unica schermata che li mostrava.
        assertEquals(CHIAVE_SENZA_CATEGORIA, gruppi.single().chiave)
        assertNull(gruppi.single().categoria)
        assertEquals(3_000L, gruppi.single().totaleCentesimi)
    }

    @Test
    fun `un gruppo contiene solo le operazioni del periodo che mostra`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 2_000, giorno = giornoDelMese(1), categoria = CASA),
                uscita(
                    id = 2,
                    centesimi = 8_000,
                    giorno = giornoDelMesePrecedente(15),
                    categoria = CASA
                )
            )
        )

        val gruppo = statoDi(movimenti).gruppiDelPeriodo.single()

        // E' l'invariante che tiene in piedi la tendina: il numero scritto in
        // testa e le righe che si aprono sotto sono la stessa cosa. Se le righe
        // arrivassero da tutto lo storico, aprendo "Casa" si vedrebbero 10.000
        // sotto un'intestazione che dice 2.000.
        assertEquals(2_000L, gruppo.totaleCentesimi)
        assertEquals(listOf(1L), gruppo.voci.map { it.movimento.id })
        assertEquals(
            gruppo.totaleCentesimi,
            gruppo.voci.sumOf { it.movimento.importoCentesimi }
        )
    }

    @Test
    fun `dentro un gruppo le operazioni sono dalla piu' recente`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(2), categoria = CASA),
                uscita(id = 2, centesimi = 1_000, giorno = giornoDelMese(9), categoria = CASA),
                uscita(id = 3, centesimi = 1_000, giorno = giornoDelMese(5), categoria = CASA)
            )
        )

        val gruppo = statoDi(movimenti).gruppiDelPeriodo.single()

        assertEquals(listOf(2L, 3L, 1L), gruppo.voci.map { it.movimento.id })
    }

    // --- categorie e verso ---

    @Test
    fun `le categorie arrivano al form gia' divise per verso`() = runTest(dispatcher) {
        val stato = statoDi(
            MovimentiFinti(),
            categorie = CategorieFinte(listOf(CASA, STIPENDIO, REGALI))
        )

        assertEquals(
            listOf("Casa", "Regali"),
            stato.categoriePerUscita.map { it.nome }
        )
        assertEquals(
            listOf("Stipendio", "Regali"),
            stato.categoriePerEntrata.map { it.nome }
        )
    }

    @Test
    fun `una categoria archiviata non si propone ma le spese fatte la tengono`() =
        runTest(dispatcher) {
            val svagoArchiviato = SVAGO.copy(archiviata = true)
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 2_000, giorno = giornoDelMese(2), categoria = CASA),
                    uscita(id = 2, centesimi = 3_000, giorno = giornoDelMese(3), categoria = SVAGO)
                )
            )

            val stato = statoDi(
                movimenti,
                categorie = CategorieFinte(listOf(CASA, svagoArchiviato, SALUTE))
            )

            // Fuori da tutto cio' che si propone...
            assertEquals(listOf(CASA, SALUTE), stato.categoriePerUscita)
            assertEquals(listOf(SALUTE), stato.categorieSenzaUscite)
            // ...ma la spesa fatta resta sua: nell'anello, con la sua fetta, e
            // nell'elenco, non in "Senza categoria". E' tutto il motivo per cui
            // si archivia invece di cancellare.
            assertEquals(
                listOf(CASA, svagoArchiviato),
                stato.usciteInOrdine.map { it.categoria }
            )
            assertEquals(
                svagoArchiviato,
                stato.giorni.flatMap { it.voci }.single { it.movimento.id == 2L }.categoria
            )
        }

    @Test
    fun `una categoria di sole entrate non risulta una spesa mai fatta`() =
        runTest(dispatcher) {
            val stato = statoDi(
                MovimentiFinti(),
                categorie = CategorieFinte(listOf(CASA, STIPENDIO))
            )

            // "Non ancora usate", sotto l'anello, elenca le categorie che una
            // fetta potrebbero averla e non ce l'hanno. Una di sole entrate una
            // fetta non puo' proprio averla, e metterla li' la farebbe sembrare
            // una spesa che non si e' ancora fatta.
            assertEquals(listOf("Casa"), stato.categorieSenzaUscite.map { it.nome })
        }

    @Test
    fun `un'entrata con categoria non entra nell'anello`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                entrata(id = 1, centesimi = 150_000, giorno = giornoDelMese(1))
                    .copy(categoriaId = STIPENDIO.id),
                uscita(id = 2, centesimi = 3_000, giorno = giornoDelMese(2), categoria = CASA)
            )
        )

        val stato = statoDi(movimenti, categorie = CategorieFinte(listOf(CASA, STIPENDIO)))

        // E' l'invariante che permetteva di azzerare la categoria delle entrate,
        // e che adesso regge da sola: a filtrare e' il Tipo del movimento, non
        // il fatto che una categoria ci sia o no.
        assertEquals(listOf("Casa"), stato.usciteDelPeriodo.map { it.categoria?.nome })
        assertEquals(3_000L, stato.totaleUscitePeriodo)
        assertEquals(150_000L, stato.totaleAccreditiPeriodo)
    }

    @Test
    fun `una categoria per entrambi i versi va bene per tutti e due`() {
        // La regola sta in una funzione pura apposta: e' quella su cui il form
        // decide se la categoria scelta sopravvive al cambio di verso.
        assertTrue(Verso.ENTRAMBI.vaBenePer(Tipo.USCITA))
        assertTrue(Verso.ENTRAMBI.vaBenePer(Tipo.ENTRATA))
        assertTrue(Verso.USCITA.vaBenePer(Tipo.USCITA))
        assertFalse(Verso.USCITA.vaBenePer(Tipo.ENTRATA))
        assertTrue(Verso.ENTRATA.vaBenePer(Tipo.ENTRATA))
        assertFalse(Verso.ENTRATA.vaBenePer(Tipo.USCITA))
    }

    // --- conti ---

    @Test
    fun `con tutti i conti il saldo somma ogni conto e ogni saldo iniziale`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 5_000, giorno = giornoDelMese(2), categoria = CASA),
                    uscita(id = 2, centesimi = 1_000, giorno = giornoDelMese(2), categoria = SVAGO)
                        .copy(contoId = CONTANTI.id)
                )
            )

            val stato = avvia(movimenti, MutableStateFlow(DUE_CONTI)).stato.value

            // 1000 + 50 di partenza, meno 50 e 10 spesi.
            assertEquals(100_000L + 5_000L - 5_000L - 1_000L, stato.saldoCentesimi)
            assertEquals(stato.saldoCentesimi, stato.saldoDiTutti)
            assertEquals(6_000L, stato.totaleUscitePeriodo)
        }

    @Test
    fun `scegliendo un conto tutto quello che si vede riguarda solo lui`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 5_000, giorno = giornoDelMese(2), categoria = CASA),
                    uscita(id = 2, centesimi = 1_000, giorno = giornoDelMese(2), categoria = SVAGO)
                        .copy(contoId = CONTANTI.id)
                )
            )
            val vm = avvia(movimenti, MutableStateFlow(DUE_CONTI))

            vm.scegliConto(CONTANTI.id)
            runCurrent()
            val stato = vm.stato.value

            // Il saldo e' quello dei contanti, saldo iniziale compreso ma solo
            // il suo: sommare anche quello del principale darebbe una cifra
            // che non sta in nessuna tasca.
            assertEquals(5_000L - 1_000L, stato.saldoCentesimi)
            // E l'anello e l'elenco guardano le stesse righe del saldo.
            assertEquals(1_000L, stato.totaleUscitePeriodo)
            assertEquals(listOf(2L), stato.giorni.flatMap { it.voci }.map { it.movimento.id })
            // Il totale di tutti resta a disposizione del menu.
            assertEquals(100_000L + 5_000L - 6_000L, stato.saldoDiTutti)
        }

    @Test
    fun `un conto scelto e poi archiviato riporta a tutti i conti`() = runTest(dispatcher) {
        val conti = MutableStateFlow(DUE_CONTI)
        val vm = avvia(MovimentiFinti(), conti)
        vm.scegliConto(CONTANTI.id)
        runCurrent()

        conti.value = listOf(contoDiPartenza(), CONTANTI.copy(archiviato = true))
        runCurrent()

        // Il selettore non mostra i conti archiviati: restare su quello
        // vorrebbe dire una vista che nessun pulsante permette di lasciare.
        assertNull(vm.stato.value.contoScelto)
        assertFalse(vm.stato.value.piuConti)
    }

    @Test
    fun `con un conto solo il selettore non c'e'`() = runTest(dispatcher) {
        assertFalse(statoDi(MovimentiFinti()).piuConti)
    }

    @Test
    fun `un trasferimento non e' ne' una spesa ne' un accredito`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(listOf(prelievo(id = 1, centesimi = 5_000)))

        val stato = avvia(movimenti, MutableStateFlow(DUE_CONTI)).stato.value

        // Il saldo di tutti e' quello di partenza: i soldi hanno solo cambiato
        // tasca.
        assertEquals(105_000L, stato.saldoCentesimi)
        assertEquals(0L, stato.totaleUscitePeriodo)
        assertEquals(0L, stato.totaleAccreditiPeriodo)
        assertEquals(emptyList<TotaleCategoria>(), stato.usciteDelPeriodo)
        // Ma c'e', nel suo gruppo: un'operazione che non comparisse in nessuno
        // dei due modi di guardare l'elenco sarebbe un'operazione sparita.
        val gruppo = stato.gruppiDelPeriodo.single()
        assertEquals(CHIAVE_TRASFERIMENTI, gruppo.chiave)
        assertEquals(0, stato.giorni.flatMap { it.voci }.single().segno)
    }

    @Test
    fun `una rettifica cambia il saldo ma non le spese ne' gli accrediti del periodo`() =
        runTest(dispatcher) {
            // Il caso per cui esiste: un mese senza segnare niente, e sul conto
            // ci sono 380 euro in meno di quanto dice l'app.
            val sistemata = Movimento(
                id = 1, importoCentesimi = -38_000, tipo = Tipo.RETTIFICA,
                data = millisDi(giornoDelMese(1)), contoId = ID_CONTO_PRINCIPALE
            )
            val movimenti = MovimentiFinti(
                listOf(sistemata, uscita(id = 2, centesimi = 1_000, giorno = giornoDelMese(1), categoria = CASA))
            )

            val stato = avvia(movimenti, MutableStateFlow(DUE_CONTI)).stato.value

            assertEquals(105_000L - 38_000L - 1_000L, stato.saldoCentesimi)
            // Le spese del mese sono quei dieci euro e basta: se ci finissero i
            // 380, l'anello direbbe che il mese e' andato in una categoria che
            // nessuno ha scelto.
            assertEquals(1_000L, stato.totaleUscitePeriodo)
            assertEquals(0L, stato.totaleAccreditiPeriodo)
            assertEquals(listOf(1_000L), stato.usciteDelPeriodo.map { it.totaleCentesimi })
            // Nell'elenco per categoria c'e', in fondo e con il suo segno.
            val gruppo = stato.gruppiDelPeriodo.last()
            assertEquals(CHIAVE_RETTIFICHE, gruppo.chiave)
            assertEquals(-38_000L, gruppo.totaleCentesimi)
            assertEquals(-1, gruppo.voci.single().segno)
        }

    @Test
    fun `guardando un conto il trasferimento ha il segno di quel conto`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(listOf(prelievo(id = 1, centesimi = 5_000)))
        val vm = avvia(movimenti, MutableStateFlow(DUE_CONTI))

        vm.scegliConto(CONTANTI.id)
        runCurrent()
        val contanti = vm.stato.value

        // C'e' anche se e' partito dall'altro conto, e aggiunge.
        assertEquals(5_000L + 5_000L, contanti.saldoCentesimi)
        assertEquals(1, contanti.giorni.flatMap { it.voci }.single().segno)
        assertEquals(5_000L, contanti.giorni.single().nettoCentesimi)

        vm.scegliConto(ID_CONTO_PRINCIPALE)
        runCurrent()
        assertEquals(100_000L - 5_000L, vm.stato.value.saldoCentesimi)
        assertEquals(-1, vm.stato.value.giorni.flatMap { it.voci }.single().segno)

        // Il menu dice le stesse cose delle due viste.
        assertEquals(
            listOf(95_000L, 10_000L),
            vm.stato.value.saldiConti.map { it.saldoCentesimi }
        )
    }

    @Test
    fun `un trasferimento verso lo stesso conto non si registra`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti()
        val vm = avvia(movimenti, MutableStateFlow(DUE_CONTI))

        vm.registra(
            1_000, Tipo.TRASFERIMENTO, null, "", millisDi(giornoDelMese(1)),
            contoId = CONTANTI.id, contoDestinazioneId = CONTANTI.id
        )
        runCurrent()

        assertEquals(emptyList<Movimento>(), movimenti.righe.value)
    }

    @Test
    fun `dopo un prelievo il form propone il conto dell'ultima spesa, non la carta`() {
        val movimenti = listOf(
            uscita(id = 1, centesimi = 100, giorno = giornoDelMese(1), categoria = CASA)
                .copy(contoId = CONTANTI.id),
            prelievo(id = 2, centesimi = 5_000)
        )

        assertEquals(CONTANTI.id, contoDaProporre(null, movimenti, DUE_CONTI))
    }

    @Test
    fun `il form propone il conto che si sta guardando`() {
        val movimenti = listOf(uscita(id = 9, centesimi = 100, giorno = giornoDelMese(1), categoria = CASA))

        assertEquals(CONTANTI.id, contoDaProporre(CONTANTI.id, movimenti, DUE_CONTI))
    }

    @Test
    fun `altrimenti propone il conto dell'ultima operazione scritta a mano`() {
        val movimenti = listOf(
            uscita(id = 1, centesimi = 100, giorno = giornoDelMese(1), categoria = CASA)
                .copy(contoId = CONTANTI.id),
            // Piu' recente, ma generata da una ricorrenza: lo stipendio che
            // arriva sul conto principale non dice niente su come si paga.
            entrata(id = 2, centesimi = 100, giorno = giornoDelMese(1)).copy(ricorrenzaId = 5)
        )

        assertEquals(CONTANTI.id, contoDaProporre(null, movimenti, DUE_CONTI))
    }

    @Test
    fun `non propone mai un conto archiviato`() {
        val movimenti = listOf(
            uscita(id = 1, centesimi = 100, giorno = giornoDelMese(1), categoria = CASA)
                .copy(contoId = CONTANTI.id)
        )

        assertEquals(
            ID_CONTO_PRINCIPALE,
            contoDaProporre(null, movimenti, listOf(contoDiPartenza()))
        )
    }

    @Test
    fun `nel form di modifica c'e' anche il conto archiviato dell'operazione`() {
        val archiviato = CONTANTI.copy(archiviato = true)

        // Senza, nessun chip risulterebbe scelto e salvando la nota
        // l'operazione cambierebbe conto da sola.
        assertEquals(
            listOf(contoDiPartenza(), archiviato),
            contiPerIlForm(listOf(contoDiPartenza()), archiviato)
        )
        assertEquals(DUE_CONTI, contiPerIlForm(DUE_CONTI, CONTANTI))
    }

    @Test
    fun `correggere un'operazione senza dire il conto non la sposta`() = runTest(dispatcher) {
        val originale = uscita(id = 1, centesimi = 100, giorno = giornoDelMese(1), categoria = CASA)
            .copy(contoId = CONTANTI.id)
        val movimenti = MovimentiFinti(listOf(originale))
        val vm = avvia(movimenti, MutableStateFlow(DUE_CONTI))

        vm.modifica(originale, 200, Tipo.USCITA, CASA.id, "", originale.data)
        runCurrent()

        assertEquals(CONTANTI.id, movimenti.righe.value.single().contoId)
    }

    // --- scritture ---

    @Test
    fun `un'entrata si tiene la categoria che le viene data`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti()
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)

        vm.registra(
            importoCentesimi = 50_000,
            tipo = Tipo.ENTRATA,
            categoriaId = STIPENDIO.id,
            nota = "   stipendio   ",
            data = millisDi(giornoDelMese(1)),
            contoId = ID_CONTO_PRINCIPALE
        )
        runCurrent()

        val creato = movimenti.righe.value.single()
        // Fino allo schema 4 questa riga diceva assertNull: le entrate avevano
        // il campo azzerato d'ufficio. Adesso a filtrare l'anello e' il Tipo del
        // movimento, quindi la categoria puo' restare senza falsare niente.
        assertEquals(STIPENDIO.id, creato.categoriaId)
        assertEquals("stipendio", creato.nota)
        assertEquals(0L, creato.id)         // id 0 = "l'id lo decidi tu, Room"
    }

    // --- periodo ---

    @Test
    fun `il periodo restringe l'anello ma non l'elenco`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 1_000, giorno = oggi(), categoria = CASA),
                uscita(id = 2, centesimi = 9_000, giorno = oggi().minusDays(10), categoria = CASA)
            )
        )
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.cambiaPeriodo(Periodo.GIORNO)
        runCurrent()

        val stato = vm.stato.value
        // L'anello guarda solo oggi...
        assertEquals(1_000L, stato.totaleUscitePeriodo)
        // ...ma le operazioni restano tutte: il filtro serve a capire quanto si
        // e' speso, non a nascondere righe. Un elenco che si accorcia sembrerebbe
        // che le altre siano sparite.
        assertEquals(2, stato.giorni.sumOf { it.voci.size })
    }

    @Test
    fun `il saldo non segue il periodo`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                entrata(id = 1, centesimi = 100_000, giorno = oggi().minusDays(20)),
                uscita(id = 2, centesimi = 1_000, giorno = oggi(), categoria = CASA)
            )
        )
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.cambiaPeriodo(Periodo.GIORNO)
        runCurrent()

        // Cambiare periodo non cambia quanto hai sul conto: il saldo viene da
        // sempre, ed e' il motivo per cui sta fuori dall'anello.
        assertEquals(99_000L, vm.stato.value.saldoCentesimi)
    }

    @Test
    fun `si parte dal mese, sul periodo corrente`() = runTest(dispatcher) {
        val stato = statoDi(MovimentiFinti())

        assertEquals(Periodo.MESE, stato.periodo)
        assertEquals(0, stato.scostamento)
    }

    @Test
    fun `tornando indietro si vedono le spese del mese scorso`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(1), categoria = CASA),
                uscita(
                    id = 2,
                    centesimi = 9_000,
                    giorno = giornoDelMesePrecedente(15),
                    categoria = CASA
                )
            )
        )
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.spostaPeriodo(-1)
        runCurrent()

        assertEquals(-1, vm.stato.value.scostamento)
        assertEquals(9_000L, vm.stato.value.totaleUscitePeriodo)
    }

    @Test
    fun `non si va oltre il periodo corrente`() = runTest(dispatcher) {
        val vm = SpeseViewModel(MovimentiFinti(), CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        // In avanti non c'e' niente da vedere: un'operazione non puo' avere una
        // data futura, quindi si resterebbe a guardare un anello vuoto senza
        // capire perche'.
        vm.spostaPeriodo(1)
        vm.spostaPeriodo(3)
        runCurrent()

        assertEquals(0, vm.stato.value.scostamento)
    }

    @Test
    fun `tornati indietro si puo' risalire fino a oggi`() = runTest(dispatcher) {
        val vm = SpeseViewModel(MovimentiFinti(), CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.spostaPeriodo(-3)
        vm.spostaPeriodo(2)
        runCurrent()

        assertEquals(-1, vm.stato.value.scostamento)
    }

    // --- il confronto col periodo precedente ---

    @Test
    fun `spendere meno del mese prima si legge come una variazione negativa`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(
                        id = 1, centesimi = 8_800, giorno = giornoDelMese(1), categoria = CASA
                    ),
                    uscita(
                        id = 2,
                        centesimi = 10_000,
                        giorno = giornoDelMesePrecedente(15),
                        categoria = CASA
                    )
                )
            )

            val confronto = statoDi(movimenti).confronto

            assertEquals(-1_200L, confronto?.differenzaCentesimi)
            assertEquals(-12, confronto?.variazionePercento)
        }

    @Test
    fun `nel primo periodo non c'e' niente con cui confrontarsi`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(uscita(id = 1, centesimi = 5_000, giorno = giornoDelMese(1), categoria = CASA))
        )

        // Prima di questo mese non esiste nessuna operazione: l'app non c'era.
        // Un «−100% rispetto al mese scorso» racconterebbe come un risparmio il
        // fatto di non aver ancora installato niente. Null, non zero: sono due
        // risposte diverse, e la schermata toglie la riga invece di scriverci
        // sopra un numero.
        assertNull(statoDi(movimenti).confronto)
    }

    @Test
    fun `il confronto guarda le uscite, non gli accrediti`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 5_000, giorno = giornoDelMese(1), categoria = CASA),
                entrata(id = 2, centesimi = 200_000, giorno = giornoDelMese(1)),
                uscita(
                    id = 3,
                    centesimi = 4_000,
                    giorno = giornoDelMesePrecedente(10),
                    categoria = CASA
                ),
                entrata(id = 4, centesimi = 150_000, giorno = giornoDelMesePrecedente(10))
            )
        )

        // Se ci finissero dentro gli accrediti, i due stipendi coprirebbero
        // completamente la differenza di spesa e il numero direbbe tutt'altro.
        val confronto = statoDi(movimenti).confronto
        assertEquals(1_000L, confronto?.differenzaCentesimi)
        assertEquals(25, confronto?.variazionePercento)
    }

    @Test
    fun `se il mese prima non era uscito niente resta solo l'importo`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 4_500, giorno = giornoDelMese(1), categoria = CASA),
                // Due mesi fa: l'app c'era gia', quindi il mese scorso a zero
                // vuol dire davvero "non hai speso", non "non c'ero".
                uscita(
                    id = 2, centesimi = 3_000, giorno = dueMesiFa(10), categoria = CASA
                )
            )
        )

        val confronto = statoDi(movimenti).confronto

        assertEquals(4_500L, confronto?.differenzaCentesimi)
        // Da zero una variazione percentuale non esiste: «+100%» direbbe che e'
        // raddoppiato qualcosa che non c'era.
        assertNull(confronto?.variazionePercento)
    }

    @Test
    fun `da zero la variazione percentuale non esiste`() {
        assertNull(variazionePercento(prima = 0, dopo = 5_000))
        assertNull(variazionePercento(prima = -1, dopo = 5_000))
        assertEquals(-100, variazionePercento(prima = 5_000, dopo = 0))
        assertEquals(0, variazionePercento(prima = 5_000, dopo = 5_000))
        // Arrotondamento all'intero piu' vicino, come le percentuali dell'anello.
        assertEquals(3, variazionePercento(prima = 10_000, dopo = 10_260))
    }

    // --- i periodi vicini, quelli che si intravedono ai lati ---

    @Test
    fun `sul periodo corrente ci sono due viste, non tre`() = runTest(dispatcher) {
        val stato = statoDi(MovimentiFinti())

        // Quello prima e quello corrente. Il successivo non esiste: in avanti
        // non c'e' niente, e mostrarne uno vuoto inviterebbe a scorrere verso
        // il nulla.
        assertEquals(listOf(-1, 0), stato.viste.map { it.scostamento })
    }

    @Test
    fun `tornando indietro compare anche la vista successiva`() = runTest(dispatcher) {
        val vm = SpeseViewModel(MovimentiFinti(), CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.spostaPeriodo(-1)
        runCurrent()

        assertEquals(listOf(-2, -1, 0), vm.stato.value.viste.map { it.scostamento })
    }

    @Test
    fun `ogni vista porta i conti del proprio periodo`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(1), categoria = CASA),
                uscita(
                    id = 2,
                    centesimi = 9_000,
                    giorno = giornoDelMesePrecedente(15),
                    categoria = CASA
                )
            )
        )

        val stato = statoDi(movimenti)

        // Senza conti propri, ai lati si vedrebbero due cerchi vuoti: si
        // direbbe che nei mesi vicini non si e' speso niente, che e' falso.
        val precedente = stato.viste.first { it.scostamento == -1 }
        val corrente = stato.viste.first { it.scostamento == 0 }
        assertEquals(9_000L, precedente.totaleUscite)
        assertEquals(1_000L, corrente.totaleUscite)
    }

    @Test
    fun `la vista corrente e' quella che alimenta legenda e centro`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(1), categoria = CASA))
            )

            val stato = statoDi(movimenti)
            val corrente = stato.viste.first { it.scostamento == stato.scostamento }

            assertEquals(corrente.totaleUscite, stato.totaleUscitePeriodo)
            assertEquals(corrente.totaleAccrediti, stato.totaleAccreditiPeriodo)
            assertEquals(corrente.uscite, stato.usciteInOrdine)
        }

    @Test
    fun `cambiare periodo riporta a quello corrente`() = runTest(dispatcher) {
        val vm = SpeseViewModel(MovimentiFinti(), CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.spostaPeriodo(-3)
        vm.cambiaPeriodo(Periodo.ANNO)
        runCurrent()

        // Senza l'azzeramento, "tre mesi fa" diventerebbe "tre anni fa" solo
        // perche' si e' cambiata scala: non e' quello che uno si aspetta.
        assertEquals(0, vm.stato.value.scostamento)
    }

    @Test
    fun `il saldo non cambia tornando indietro`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                entrata(id = 1, centesimi = 100_000, giorno = giornoDelMese(1)),
                uscita(
                    id = 2,
                    centesimi = 9_000,
                    giorno = giornoDelMesePrecedente(15),
                    categoria = CASA
                )
            )
        )
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        vm.spostaPeriodo(-1)
        runCurrent()

        // Il saldo e' quanto hai sul conto adesso: guardare un mese passato non
        // ti riporta indietro i soldi.
        assertEquals(91_000L, vm.stato.value.saldoCentesimi)
    }

    // --- modifica ---

    @Test
    fun `modificare cambia i campi lasciando stare l'id`() = runTest(dispatcher) {
        val originale = uscita(id = 7, centesimi = 1_000, giorno = giornoDelMese(4), categoria = CASA)
        val movimenti = MovimentiFinti(listOf(originale))
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)

        vm.modifica(
            originale = originale,
            importoCentesimi = 2_500,
            tipo = Tipo.USCITA,
            categoriaId = SVAGO.id,
            nota = "  corretto  ",
            data = originale.data
        )
        runCurrent()

        val dopo = movimenti.righe.value.single()
        // Stesso id: e' una correzione, non una riga nuova. Se cambiasse,
        // sarebbe come l'errore che ripristina() serviva a evitare.
        assertEquals(7L, dopo.id)
        assertEquals(2_500L, dopo.importoCentesimi)
        assertEquals(SVAGO.id, dopo.categoriaId)
        assertEquals("corretto", dopo.nota)
        assertEquals(1, movimenti.righe.value.size)
    }

    @Test
    fun `modificare un accredito gli puo' dare una categoria`() = runTest(dispatcher) {
        val originale = entrata(id = 3, centesimi = 10_000, giorno = giornoDelMese(1))
        val movimenti = MovimentiFinti(listOf(originale))
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)

        vm.modifica(originale, 20_000, Tipo.ENTRATA, STIPENDIO.id, "", originale.data)
        runCurrent()

        assertEquals(STIPENDIO.id, movimenti.righe.value.single().categoriaId)
    }

    @Test
    fun `correggere un'operazione generata non le fa dimenticare da dove viene`() =
        runTest(dispatcher) {
            val generata = uscita(
                id = 9, centesimi = 80_000, giorno = giornoDelMese(1), categoria = CASA
            ).copy(ricorrenzaId = 1)
            val movimenti = MovimentiFinti(listOf(generata))
            val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)

            vm.modifica(generata, 85_000, Tipo.USCITA, CASA.id, "aumento", generata.data)
            runCurrent()

            // Correggere l'importo di un affitto non lo trasforma in una spesa
            // scritta a mano: il dettaglio deve continuare a dire da dove viene.
            assertEquals(1L, movimenti.righe.value.single().ricorrenzaId)
        }

    // --- il verso ---

    @Test
    fun `un addebito che diventa accredito scrive quello che il form gli passa`() =
        runTest(dispatcher) {
            val originale =
                uscita(id = 5, centesimi = 3_000, giorno = giornoDelMese(2), categoria = CASA)
            val movimenti = MovimentiFinti(listOf(originale))
            val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)

            // Prima di questo cambiamento il ViewModel azzerava la categoria di
            // sua iniziativa quando il verso nuovo era ENTRATA. Adesso non e'
            // piu' affar suo: le categorie hanno un verso, e a sapere se quella
            // scelta va bene per il verso nuovo e' il form, che e' anche l'unico
            // che puo' rimediare mostrando le altre.
            //
            // Che il form la tolga davvero (NuovoMovimentoSheet, LaunchedEffect
            // su isUscita) qui non si puo' provare: e' Compose, e va guardato
            // sull'emulatore.
            vm.modifica(originale, 3_000, Tipo.ENTRATA, null, "", originale.data)
            runCurrent()

            val dopo = movimenti.righe.value.single()
            assertEquals(Tipo.ENTRATA, dopo.tipo)
            assertNull(dopo.categoriaId)
        }

    @Test
    fun `un accredito che diventa addebito prende la categoria scelta`() = runTest(dispatcher) {
        val originale = entrata(id = 6, centesimi = 4_000, giorno = giornoDelMese(2))
        val movimenti = MovimentiFinti(listOf(originale))
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)

        vm.modifica(originale, 4_000, Tipo.USCITA, SVAGO.id, "", originale.data)
        runCurrent()

        val dopo = movimenti.righe.value.single()
        assertEquals(Tipo.USCITA, dopo.tipo)
        // Senza categoria l'operazione sparirebbe dall'anello pur essendo una spesa.
        assertEquals(SVAGO.id, dopo.categoriaId)
    }

    @Test
    fun `cambiare il verso muove il saldo del doppio dell'importo`() = runTest(dispatcher) {
        val originale = uscita(id = 8, centesimi = 5_000, giorno = giornoDelMese(3), categoria = CASA)
        val movimenti = MovimentiFinti(listOf(originale))
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        assertEquals(-5_000L, vm.stato.value.saldoCentesimi)

        vm.modifica(originale, 5_000, Tipo.ENTRATA, null, "", originale.data)
        runCurrent()

        // Non e' un dettaglio: gli stessi soldi passano da tolti ad aggiunti,
        // quindi il saldo si sposta di due volte l'importo, non di una.
        assertEquals(5_000L, vm.stato.value.saldoCentesimi)
    }

    // --- origine ---

    @Test
    fun `una voce sa da quale ricorrenza e' nata`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(
                uscita(id = 1, centesimi = 80_000, giorno = giornoDelMese(1), categoria = CASA)
                    .copy(ricorrenzaId = 42)
            )
        )
        val vm = SpeseViewModel(
            movimenti,
            CategorieFinte(),
            RicorrenzeFinte(listOf(AFFITTO)),
            dispatcher
        )
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()

        val voce = vm.stato.value.giorni.single().voci.single()
        assertEquals(AFFITTO, voce.ricorrenza)
    }

    @Test
    fun `se la regola e' stata eliminata la voce resta senza, ma l'id no`() =
        runTest(dispatcher) {
            val movimenti = MovimentiFinti(
                listOf(
                    uscita(id = 1, centesimi = 80_000, giorno = giornoDelMese(1), categoria = CASA)
                        .copy(ricorrenzaId = 42)
                )
            )

            // Nessuna ricorrenza in tabella: la regola e' stata eliminata.
            val voce = statoDi(movimenti).giorni.single().voci.single()

            assertNull(voce.ricorrenza)
            // L'id resta: e' cio' che permette al dettaglio di dire "generata da
            // una ricorrenza che non c'e' piu'" invece di far passare
            // l'operazione per scritta a mano.
            assertEquals(42L, voce.movimento.ricorrenzaId)
        }

    @Test
    fun `un'operazione scritta a mano non ha nessuna origine`() = runTest(dispatcher) {
        val movimenti = MovimentiFinti(
            listOf(uscita(id = 1, centesimi = 1_000, giorno = giornoDelMese(1), categoria = CASA))
        )

        val voce = statoDi(movimenti).giorni.single().voci.single()

        assertNull(voce.movimento.ricorrenzaId)
        assertNull(voce.ricorrenza)
    }

    @Test
    fun `ripristina rimette il movimento con lo stesso id`() = runTest(dispatcher) {
        val originale = uscita(id = 7, centesimi = 1_234, giorno = giornoDelMese(4), categoria = CASA)
        val movimenti = MovimentiFinti(listOf(originale))
        val vm = SpeseViewModel(movimenti, CategorieFinte(), RicorrenzeFinte(), dispatcher)

        vm.elimina(originale)
        runCurrent()
        assertEquals(emptyList<Movimento>(), movimenti.righe.value)

        vm.ripristina(originale)
        runCurrent()

        // Stesso id, non una copia: e' questa la differenza fra annullare
        // un'eliminazione e registrare un movimento uguale.
        assertEquals(listOf(originale), movimenti.righe.value)
        assertEquals(7L, movimenti.righe.value.single().id)
    }

    // ------------------------------------------------------------------
    // Impalcatura dei test
    // ------------------------------------------------------------------

    /**
     * Fa partire il ViewModel, aspetta il primo stato calcolato e lo restituisce.
     *
     * Il collect serve perche' 'stato' usa SharingStarted.WhileSubscribed: senza
     * nessuno in ascolto il flusso non parte nemmeno, e leggeremmo per sempre il
     * valore iniziale vuoto. backgroundScope viene chiuso da runTest a fine test.
     *
     * runCurrent() e non advanceUntilIdle(): quest'ultimo manderebbe avanti
     * l'orologio virtuale all'infinito, perche' il flusso del giorno corrente si
     * risveglia a ogni mezzanotte e non finisce mai.
     */
    private fun TestScope.statoDi(
        movimenti: MovimentoDao,
        saldoIniziale: Long = 0L,
        categorie: CategoriaDao = CategorieFinte()
    ): StatoConto = avvia(
        movimenti,
        MutableStateFlow(listOf(contoDiPartenza().copy(saldoInizialeCentesimi = saldoIniziale))),
        categorie
    ).stato.value

    /** Come statoDi, ma restituisce il ViewModel: serve a chi deve toccarlo. */
    private fun TestScope.avvia(
        movimenti: MovimentoDao,
        conti: Flow<List<Conto>>,
        categorie: CategoriaDao = CategorieFinte()
    ): SpeseViewModel {
        val vm = SpeseViewModel(movimenti, categorie, RicorrenzeFinte(), dispatcher, conti)
        backgroundScope.launch { vm.stato.collect { } }
        runCurrent()
        return vm
    }

    /**
     * Il DAO vero parla con SQLite; questo tiene tutto in una lista in memoria.
     * Riproduce pero' l'ordinamento della query vera (data DESC, id DESC),
     * altrimenti il test darebbe per buono un ordine che sul telefono non c'e'.
     */
    private class MovimentiFinti(iniziali: List<Movimento> = emptyList()) : MovimentoDao {

        val righe = MutableStateFlow(iniziali)

        override fun osservaTutti(): Flow<List<Movimento>> = righe.map { lista ->
            lista.sortedWith(
                compareByDescending<Movimento> { it.data }.thenByDescending { it.id }
            )
        }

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

    /**
     * Il DAO delle ricorrenze: al ViewModel serve solo per risolvere da quale
     * regola viene un'operazione. Quasi tutti i test non ne hanno nessuna.
     */
    private class RicorrenzeFinte(iniziali: List<Ricorrenza> = emptyList()) : RicorrenzaDao {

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

// --- dati di comodo -----------------------------------------------------
//
// I test si ancorano al mese corrente vero, perche' e' quello che il ViewModel
// considera "questo mese". Usare date fisse tipo il 2024 farebbe fallire il
// test sui totali appena cambia l'anno.

// 'ordine' distinto e crescente: e' il criterio con cui il grafico dispone le
// fette, e con tutti a zero il test non distinguerebbe un ordinamento corretto
// da uno casuale.
private val CASA = Categoria(
    id = 1, nome = "Casa", icona = "casa", coloreArgb = 0xFF1565C0.toInt(), ordine = 0
)
private val SVAGO = Categoria(
    id = 2, nome = "Svago", icona = "bicchiere", coloreArgb = 0xFF6A1B9A.toInt(), ordine = 1
)
private val SALUTE = Categoria(
    id = 3, nome = "Salute", icona = "salute", coloreArgb = 0xFFC62828.toInt(), ordine = 2
)

/** Dall'altro lato: serve alle entrate, e nell'anello non ci deve entrare. */
private val STIPENDIO = Categoria(
    id = 4, nome = "Stipendio", icona = "altro", coloreArgb = 0xFF00695C.toInt(), ordine = 3,
    verso = Verso.ENTRATA
)

/** Il caso per cui ENTRAMBI esiste: i regali si fanno e si ricevono. */
private val REGALI = Categoria(
    id = 5, nome = "Regali", icona = "altro", coloreArgb = 0xFFAD1457.toInt(), ordine = 4,
    verso = Verso.ENTRAMBI
)

private val AFFITTO = Ricorrenza(
    id = 42,
    importoCentesimi = 80_000,
    tipo = Tipo.USCITA,
    categoriaId = 1,
    frequenza = Frequenza.MENSILE,
    prossimoGiorno = 20_700
)

private fun giornoDelMese(giorno: Int): LocalDate = YearMonth.now().atDay(giorno)

// I test sul periodo hanno bisogno di "oggi" vero, non di un giorno qualsiasi
// del mese: il filtro si misura rispetto al giorno corrente.
private fun oggi(): LocalDate = LocalDate.now()

private fun giornoDelMesePrecedente(giorno: Int): LocalDate =
    YearMonth.now().minusMonths(1).atDay(giorno)

/**
 * Serve a dire "l'app c'era gia'" senza mettere niente nel mese precedente:
 * e' l'unico modo di distinguere un mese scorso a zero da un mese scorso che
 * non e' mai esistito.
 */
private fun dueMesiFa(giorno: Int): LocalDate =
    YearMonth.now().minusMonths(2).atDay(giorno)

private fun millisDi(giorno: LocalDate): Long =
    giorno.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun uscita(id: Long, centesimi: Long, giorno: LocalDate, categoria: Categoria) =
    Movimento(
        id = id,
        importoCentesimi = centesimi,
        tipo = Tipo.USCITA,
        categoriaId = categoria.id,
        data = millisDi(giorno)
    )

private fun entrata(id: Long, centesimi: Long, giorno: LocalDate) =
    Movimento(
        id = id,
        importoCentesimi = centesimi,
        tipo = Tipo.ENTRATA,
        categoriaId = null,
        data = millisDi(giorno)
    )

// Il principale con mille euro di partenza, i contanti con cinquanta.
private val CONTANTI = Conto(
    id = 2, nome = "Contanti", icona = "contanti", coloreArgb = 0, saldoInizialeCentesimi = 5_000, ordine = 1
)
private val DUE_CONTI = listOf(contoDiPartenza().copy(saldoInizialeCentesimi = 100_000), CONTANTI)

/** Cinquanta euro dal conto principale ai contanti, all'inizio del mese. */
private fun prelievo(id: Long, centesimi: Long) = Movimento(
    id = id,
    importoCentesimi = centesimi,
    tipo = Tipo.TRASFERIMENTO,
    data = millisDi(giornoDelMese(1)),
    contoId = ID_CONTO_PRINCIPALE,
    contoDestinazioneId = CONTANTI.id
)
