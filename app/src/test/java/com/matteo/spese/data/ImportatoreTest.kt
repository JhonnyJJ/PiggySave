package com.matteo.spese.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * L'import che mette le righe nel database.
 *
 * Il test che conta e' `importare due volte lo stesso file non raddoppia
 * niente`. E' lo stesso timore della regola 17 su una strada nuova: le
 * ricorrenze scrivono da sole, l'import scrive in blocco, e in tutti e due i
 * casi il guasto non e' che non funzioni, e' che funzioni due volte.
 */
class ImportatoreTest {

    private val roma = ZoneId.of("Europe/Rome")

    /** Due colori qualunque, che nell'app vera arrivano da TAVOLOZZA. */
    private val tavolozza = listOf(0xFFC62828.toInt(), 0xFF1565C0.toInt())

    private val casa = Categoria(id = 1, nome = "Casa", icona = "casa", coloreArgb = 0, ordine = 0)

    private val csv = """
        data,tipo,categoria,importo,nota
        2026-08-05,addebito,Casa,12.50,pizza
        2026-08-06,addebito,Palestra,30.00,abbonamento
        2026-08-07,accredito,,1500.00,stipendio
    """.trimIndent()

    private suspend fun importa(
        testo: String,
        movimenti: MovimentiFinti,
        categorie: CategorieFinte,
        conti: ContiFinti = ContiFinti(),
        dichiarati: List<ContoDichiarato> = emptyList()
    ) = importaOperazioni(
        lettura = importaCsv(testo),
        movimentoDao = movimenti,
        categoriaDao = categorie,
        categorieEsistenti = categorie.righe.value,
        movimentiEsistenti = movimenti.righe.value,
        tavolozza = tavolozza,
        iconaPerNuove = "altro",
        inTransazione = { blocco -> blocco() },
        contoDao = conti,
        contiEsistenti = conti.righe.value,
        contiDichiarati = dichiarati,
        iconaPerConti = "portafoglio",
        zona = roma
    )

    // --- i conti ---

    @Test
    fun `un file senza conti mette tutto nel conto principale`() = runTest {
        // E' ogni CSV esportato prima che i conti esistessero.
        val movimenti = MovimentiFinti()
        val conti = ContiFinti()

        val esito = importa(csv, movimenti, CategorieFinte(listOf(casa)), conti)

        assertEquals(setOf(ID_CONTO_PRINCIPALE), movimenti.righe.value.map { it.contoId }.toSet())
        assertEquals(emptyList<String>(), esito.contiCreati)
        assertEquals(listOf(contoDiPartenza()), conti.righe.value)
    }

    @Test
    fun `un conto nominato nel file si ritrova per nome o nasce`() = runTest {
        val movimenti = MovimentiFinti()
        val contanti = Conto(id = 2, nome = "Contanti", icona = "contanti", coloreArgb = 0)
        val conti = ContiFinti(listOf(contoDiPartenza(), contanti))
        val testo = """
            data,tipo,importo,conto
            2026-08-05,addebito,1.20,contanti
            2026-08-06,addebito,30.00,Carta
        """.trimIndent()

        val esito = importa(testo, movimenti, CategorieFinte(listOf(casa)), conti)

        // "contanti" in minuscolo e' lo stesso conto, come per le categorie.
        assertEquals(listOf("Carta"), esito.contiCreati)
        val carta = conti.righe.value.single { it.nome == "Carta" }
        assertEquals(listOf(contanti.id, carta.id), movimenti.righe.value.map { it.contoId })
    }

    @Test
    fun `il saldo dichiarato va solo sui conti che nascono`() = runTest {
        // Il caso vero: un backup di Monefy importato quando i conti non
        // esistevano, con i saldi sommati nel principale. Reimportandolo,
        // riscrivere il saldo di Contanti lo conterebbe due volte.
        val contanti = Conto(id = 2, nome = "Contanti", icona = "contanti", coloreArgb = 0, saldoInizialeCentesimi = 700)
        val conti = ContiFinti(listOf(contoDiPartenza(), contanti))
        val testo = "data,tipo,importo,conto\n2026-08-05,addebito,1.20,Contanti\n2026-08-06,addebito,5.00,Bancomat\n"

        importa(
            testo, MovimentiFinti(), CategorieFinte(listOf(casa)), conti,
            dichiarati = listOf(
                ContoDichiarato("Contanti", saldoInizialeCentesimi = 20_000),
                ContoDichiarato("Bancomat", saldoInizialeCentesimi = 1_570_000, archiviato = true)
            )
        )

        assertEquals(700L, conti.righe.value.single { it.nome == "Contanti" }.saldoInizialeCentesimi)
        val bancomat = conti.righe.value.single { it.nome == "Bancomat" }
        assertEquals(1_570_000L, bancomat.saldoInizialeCentesimi)
        assertTrue(bancomat.archiviato)
    }

    @Test
    fun `un conto nato senza sapere da quanto partiva viene segnalato, uno dichiarato no`() =
        runTest {
            // Il caso trovato provando: esporta in CSV, svuota, reimporta.
            // Contanti rinasceva a saldo zero e il messaggio diceva solo "1
            // conto nuovo". Bancomat invece ha il suo saldo dal file (come in
            // un backup di Monefy) e non c'e' niente da controllare.
            val esito = importa(
                "data,tipo,importo,conto\n2026-08-05,addebito,1.20,Contanti\n2026-08-06,addebito,5.00,Bancomat\n",
                MovimentiFinti(), CategorieFinte(listOf(casa)), ContiFinti(),
                dichiarati = listOf(ContoDichiarato("Bancomat", saldoInizialeCentesimi = 10_000))
            )

            assertEquals(listOf("Contanti", "Bancomat"), esito.contiCreati)
            assertEquals(listOf("Contanti"), esito.contiSenzaSaldo)
        }

    @Test
    fun `un conto nominato solo da righe gia' presenti non nasce`() = runTest {
        // Tutte saltate come doppioni: se il conto nascesse lo stesso,
        // comparirebbe vuoto e con il suo saldo dichiarato, cioe' soldi
        // contati una seconda volta.
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))
        val conti = ContiFinti()
        importa(csv, movimenti, categorie, conti)
        val conConto = csv.lines().mapIndexed { i, riga -> if (i == 0) "$riga,conto" else "$riga,Contanti" }
            .joinToString("\n")

        val esito = importa(
            conConto, movimenti, categorie, conti,
            dichiarati = listOf(ContoDichiarato("Contanti", saldoInizialeCentesimi = 20_000))
        )

        assertEquals(0, esito.aggiunte)
        assertEquals(emptyList<String>(), esito.contiCreati)
        assertEquals(listOf(contoDiPartenza()), conti.righe.value)
    }

    @Test
    fun `un trasferimento entra con i suoi due conti e senza categoria`() = runTest {
        val movimenti = MovimentiFinti()
        val conti = ContiFinti()
        val testo = "data,tipo,categoria,importo,conto,conto_arrivo\n" +
            "2026-08-05,trasferimento,Casa,50.00,Conto principale,Contanti\n"

        val esito = importa(testo, movimenti, CategorieFinte(listOf(casa)), conti)

        val prelievo = movimenti.righe.value.single()
        val contanti = conti.righe.value.single { it.nome == "Contanti" }
        assertEquals(Tipo.TRASFERIMENTO, prelievo.tipo)
        assertEquals(ID_CONTO_PRINCIPALE, prelievo.contoId)
        assertEquals(contanti.id, prelievo.contoDestinazioneId)
        assertNull(prelievo.categoriaId)
        assertEquals(listOf("Contanti"), esito.contiCreati)
    }

    @Test
    fun `un trasferimento verso lo stesso conto si scarta prima di creare qualcosa`() = runTest {
        val movimenti = MovimentiFinti()
        val conti = ContiFinti()
        val testo = "data,tipo,importo,conto,conto_arrivo\n2026-08-05,trasferimento,50.00,Carta,carta\n"

        val esito = importa(testo, movimenti, CategorieFinte(listOf(casa)), conti)

        assertEquals(0, esito.aggiunte)
        assertEquals(1, esito.scartate.size)
        assertEquals(listOf(contoDiPartenza()), conti.righe.value)
    }

    @Test
    fun `le righe entrano e le categorie che mancano si creano`() = runTest {
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        val esito = importa(csv, movimenti, categorie)

        assertEquals(3, esito.aggiunte)
        assertEquals(0, esito.saltate)
        assertEquals(listOf("Palestra"), esito.categorieCreate)
        assertEquals(3, movimenti.righe.value.size)
        assertEquals(2, categorie.righe.value.size)
    }

    @Test
    fun `importare due volte lo stesso file non raddoppia niente`() = runTest {
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        importa(csv, movimenti, categorie)
        val secondo = importa(csv, movimenti, categorie)

        // E' il test che conta. Reimportare lo stesso estratto conto e' una cosa
        // che si fa per sbaglio in continuazione.
        assertEquals(0, secondo.aggiunte)
        assertEquals(3, secondo.saltate)
        assertEquals(3, movimenti.righe.value.size)
        // E nemmeno la categoria viene creata una seconda volta.
        assertTrue(secondo.categorieCreate.isEmpty())
        assertEquals(2, categorie.righe.value.size)
    }

    @Test
    fun `un file che contiene due volte la stessa riga ne inserisce una`() = runTest {
        val doppio = """
            data,tipo,categoria,importo,nota
            2026-08-05,addebito,Casa,12.50,pizza
            2026-08-05,addebito,Casa,12.50,pizza
        """.trimIndent()
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        val esito = importa(doppio, movimenti, categorie)

        // Il confronto vale anche DENTRO lo stesso file, non solo contro quello
        // che c'era gia'.
        assertEquals(1, esito.aggiunte)
        assertEquals(1, esito.saltate)
    }

    @Test
    fun `una riga uguale a una gia' presente viene saltata`() = runTest {
        val gia = Movimento(
            id = 7,
            importoCentesimi = 1_250,
            tipo = Tipo.USCITA,
            categoriaId = casa.id,
            nota = "pizza",
            data = java.time.LocalDate.of(2026, 8, 5).aMezzanotteLocale(roma)
        )
        val movimenti = MovimentiFinti(listOf(gia))
        val categorie = CategorieFinte(listOf(casa))

        val esito = importa(csv, movimenti, categorie)

        assertEquals(2, esito.aggiunte)
        assertEquals(1, esito.saltate)
        // Quella che c'era resta con il suo id: non viene toccata ne' riscritta.
        assertTrue(movimenti.righe.value.any { it.id == 7L })
    }

    @Test
    fun `un accredito con una categoria nuova la crea di verso ENTRATA`() = runTest {
        val conCategoria = """
            data,tipo,categoria,importo,nota
            2026-08-07,accredito,Stipendio,1500.00,agosto
        """.trimIndent()
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        importa(conCategoria, movimenti, categorie)

        val nuova = categorie.righe.value.single { it.nome == "Stipendio" }
        // Il file non dice a quale verso serve la categoria: lo si deduce dalla
        // riga che l'ha fatta nascere. ENTRAMBI sarebbe il ripiego comodo, e
        // metterebbe "Stipendio" fra le scelte di un addebito.
        assertEquals(Verso.ENTRATA, nuova.verso)
        assertEquals(nuova.id, movimenti.righe.value.single().categoriaId)
    }

    @Test
    fun `una categoria usata da tutti e due i versi si allarga a ENTRAMBI`() = runTest {
        // "Regali" ne fai e ne ricevi. Senza l'allargamento l'accredito
        // resterebbe attaccato a una categoria che il form non gli propone, e
        // riaprirlo per modificarlo gliela toglierebbe.
        val misto = """
            data,tipo,categoria,importo,nota
            2026-08-05,addebito,Regali,30.00,per Anna
            2026-08-06,accredito,Regali,50.00,dalla nonna
        """.trimIndent()
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        val esito = importa(misto, movimenti, categorie)

        val regali = categorie.righe.value.single { it.nome == "Regali" }
        assertEquals(Verso.ENTRAMBI, regali.verso)
        // Una sola categoria, non due omonime indistinguibili nella legenda.
        assertEquals(1, categorie.righe.value.count { it.nome == "Regali" })
        assertEquals(listOf("Regali"), esito.categorieAllargate)
        assertTrue(movimenti.righe.value.all { it.categoriaId == regali.id })
    }

    @Test
    fun `una categoria nuova prende un colore della tavolozza`() = runTest {
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        importa(csv, movimenti, categorie)

        val nuova = categorie.righe.value.single { it.nome == "Palestra" }
        // Se il colore non fosse nella tavolozza, aprendo quella categoria non
        // risulterebbe selezionata nessuna casella: e' la regola 16.
        assertTrue(nuova.coloreArgb in tavolozza)
        assertEquals("altro", nuova.icona)
        // Si accoda in fondo, come le categorie create a mano.
        assertEquals(1, nuova.ordine)
    }

    @Test
    fun `lo stesso nome scritto in modi diversi non crea due categorie`() = runTest {
        val misto = """
            data,tipo,categoria,importo,nota
            2026-08-05,addebito,palestra,10.00,a
            2026-08-06,addebito,Palestra,20.00,b
            2026-08-07,addebito, PALESTRA ,30.00,c
        """.trimIndent()
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        val esito = importa(misto, movimenti, categorie)

        assertEquals(3, esito.aggiunte)
        assertEquals(1, esito.categorieCreate.size)
        assertEquals(2, categorie.righe.value.size)
    }

    @Test
    fun `le operazioni importate non risultano generate da una ricorrenza`() = runTest {
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        importa(csv, movimenti, categorie)

        // Non vengono da una regola di quest'app: dirlo sarebbe una bugia, e la
        // scheda di dettaglio la mostrerebbe.
        assertTrue(movimenti.righe.value.all { it.ricorrenzaId == null })
    }

    @Test
    fun `le righe illeggibili non fermano le altre e vengono riferite`() = runTest {
        val storto = """
            data,tipo,categoria,importo,nota
            2026-08-05,addebito,Casa,12.50,buona
            non-una-data,addebito,Casa,10.00,scartata
        """.trimIndent()
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        val esito = importa(storto, movimenti, categorie)

        assertEquals(1, esito.aggiunte)
        assertEquals(1, esito.scartate.size)
        assertTrue(esito.scartate.single().contains("riga 3"))
    }

    @Test
    fun `un file senza righe buone non scrive niente`() = runTest {
        val movimenti = MovimentiFinti()
        val categorie = CategorieFinte(listOf(casa))

        val esito = importa("pippo,pluto\n1,2\n", movimenti, categorie)

        assertEquals(0, esito.aggiunte)
        assertEquals(0, movimenti.righe.value.size)
        assertEquals(1, categorie.righe.value.size)
        assertTrue(esito.scartate.isNotEmpty())
    }

    private class MovimentiFinti(iniziali: List<Movimento> = emptyList()) : MovimentoDao {
        val righe = MutableStateFlow(iniziali)
        override fun osservaTutti(): Flow<List<Movimento>> = righe
        override suspend fun inserisci(movimento: Movimento) {
            val id = (righe.value.maxOfOrNull { it.id } ?: 0L) + 1
            righe.update { it + movimento.copy(id = id) }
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
        override suspend fun inserisci(categoria: Categoria): Long {
            val id = (righe.value.maxOfOrNull { it.id } ?: 0L) + 1
            righe.update { it + categoria.copy(id = id) }
            return id
        }

        // Non piu' un no-op: da quando l'import puo' allargare a ENTRAMBI una
        // categoria che esisteva gia', questa e' una scrittura vera, e un finto
        // che la ignorasse farebbe passare un test su un effetto mai avvenuto.
        override suspend fun aggiorna(categoria: Categoria) {
            righe.update { lista ->
                lista.map { if (it.id == categoria.id) categoria else it }
            }
        }

        override suspend fun elimina(categoria: Categoria) = Unit
    }
}
