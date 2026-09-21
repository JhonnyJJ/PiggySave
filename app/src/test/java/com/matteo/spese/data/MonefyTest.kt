package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Il backup di Monefy: quello che si puo' provare sul PC.
 *
 * Cioe' tutto tranne la lettura vera del database, che passa da
 * `android.database.sqlite` e in un test JVM non esiste (regola 26). Per questo
 * `righeDaMonefy` prende delle liste invece di un file: le tre query restano
 * l'unica parte non provabile, e non contengono nessuna decisione.
 *
 * **Nessun backup vero qui dentro.** Il file che ha fatto nascere questo codice
 * e' la storia finanziaria di una persona: i dati di prova se li costruisce il
 * test, e sono quattro righe inventate.
 */
class MonefyTest {

    private val roma = ZoneId.of("Europe/Rome")

    // --- conti e trasferimenti ---

    @Test
    fun `ogni operazione va nel conto di Monefy con lo stesso nome`() {
        val conti = listOf(ContoMonefy("c1", "Contanti", 0), ContoMonefy("c2", "Bancomat", 0))
        val lettura = righeDaMonefy(
            listOf(CategoriaMonefy("k", "Cibo", "Expense")),
            listOf(
                TransazioneMonefy("k", 1_200, 0, "", cancellata = false, contoId = "c1"),
                TransazioneMonefy("k", 5_000, 0, "", cancellata = false, contoId = "c2"),
                // Un conto che non c'e': l'operazione non si perde, va nel
                // principale (nome vuoto).
                TransazioneMonefy("k", 3_000, 0, "", cancellata = false, contoId = "sparito")
            ),
            roma,
            conti
        )

        assertEquals(listOf("Contanti", "Bancomat", ""), lettura.righe.map { it.conto })
    }

    @Test
    fun `un trasferimento di Monefy arriva come trasferimento`() {
        val conti = listOf(ContoMonefy("c1", "Contanti", 0), ContoMonefy("c2", "Bancomat", 0))
        val lettura = righeDaMonefy(
            emptyList(), emptyList(), roma, conti,
            listOf(
                TrasferimentoMonefy("c2", "c1", 50_000, 0, "prelievo", cancellato = false),
                // Cancellato: Monefy lo tiene per sincronizzarsi, per noi non c'e'.
                TrasferimentoMonefy("c2", "c1", 10_000, 0, "", cancellato = true),
                // Un capo sconosciuto: non si ripiega sul principale, si scarta.
                TrasferimentoMonefy("c2", "sparito", 10_000, 0, "", cancellato = false)
            )
        )

        val prelievo = lettura.righe.single()
        assertEquals(Tipo.TRASFERIMENTO, prelievo.tipo)
        assertEquals("Bancomat", prelievo.conto)
        assertEquals("Contanti", prelievo.contoDestinazione)
        // Millesimi anche qui: 50.000 sono 50 euro, non 500.
        assertEquals(5_000L, prelievo.importoCentesimi)
        assertEquals(1, lettura.scartate.size)
    }

    @Test
    fun `un conto cancellato arriva archiviato e senza saldo, uno in altra valuta non arriva`() {
        val dichiarati = contiDaMonefy(
            listOf(
                ContoMonefy("c1", "Contanti", 200_000),
                ContoMonefy("c3", "Giappone", 50_000, cancellato = true),
                ContoMonefy("c4", "Yen", 90_000, valutaDiversa = true)
            )
        )

        assertEquals(
            listOf(
                ContoDichiarato("Contanti", 20_000, archiviato = false),
                // Le sue operazioni possono essere ancora vive, e devono stare
                // in un conto con il loro nome; il saldo di un viaggio finito no.
                ContoDichiarato("Giappone", 0, archiviato = true)
            ),
            dichiarati
        )
    }

    // --- decifratura ---

    @Test
    fun `un backup cifrato si riapre`() {
        val dentro = "SQLite format 3\u0000ciao, sono un database".toByteArray()

        val riaperto = decifraMonefy(cifraComeMonefy(dentro))

        assertNotNull(riaperto)
        assertEquals(dentro.toList(), riaperto!!.toList())
    }

    @Test
    fun `un file che non e' un backup non fa cadere niente`() {
        // E' il caso normale, non quello eccezionale: il selettore accetta
        // qualunque file, e prima o poi qualcuno tocchera' una foto. Deve
        // uscirne un "no", non un'eccezione (stessa regola di leggiAnnuncio).
        assertNull(decifraMonefy(ByteArray(0)))
        assertNull(decifraMonefy("non sono cifrato".toByteArray()))
        assertNull(decifraMonefy(ByteArray(64) { it.toByte() }))
    }

    @Test
    fun `qualcosa cifrato con un'altra chiave viene rifiutato`() {
        // Il punto delicato: con AES *qualunque* mucchio di byte si "decifra" in
        // qualcosa, e ogni tanto il padding torna anche per sbaglio. Se non si
        // controllasse la firma SQLite, quel qualcosa finirebbe dritto dentro
        // SQLite. Il ciclo prova piu' contenuti perche' il caso che passa il
        // padding e' raro, e con un solo tentativo il test non lo vedrebbe.
        val altra = SecretKeySpec("ChiaveSbagliat!".padEnd(16).toByteArray(), "AES")
        val cifrario = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cifrario.init(Cipher.ENCRYPT_MODE, altra)

        repeat(50) { n ->
            val finto = cifrario.doFinal("SQLite format 3\u0000dati numero $n".toByteArray())
            assertNull(decifraMonefy(finto))
        }
    }

    // --- da righe di Monefy a righe da importare ---

    @Test
    fun `amountCents non contiene centesimi ma millesimi`() {
        // IL BUG che questo test esiste per non far tornare: la colonna di
        // Monefy si chiama amountCents e contiene millesimi. Crederle sulla
        // parola moltiplica per dieci ogni importo, ed e' successo davvero —
        // una piadina da 8,30 e' entrata in archivio come 83,00 senza che
        // niente desse errore, perche' 8300 e' un numero validissimo.
        //
        // I valori qui sotto sono quelli veri che l'hanno fatto scoprire: sono
        // prezzi che finiscono per ",99", e finiscono per ",99" solo dalla
        // parte giusta della divisione.
        val righe = righeDaMonefy(
            categorie = listOf(spesa),
            transazioni = listOf(
                transazione(categoria = "c1", millesimi = 7_990),   // Brawl pass
                transazione(categoria = "c1", millesimi = 8_300),   // Piadina
                transazione(categoria = "c1", millesimi = 200_000)  // un deposito
            ),
            zona = roma
        ).righe

        assertEquals(799L, righe[0].importoCentesimi)      // 7,99 e non 79,90
        assertEquals(830L, righe[1].importoCentesimi)      // 8,30 e non 83,00
        assertEquals(20_000L, righe[2].importoCentesimi)   // 200,00 e non 2000,00
    }

    @Test
    fun `i millesimi si arrotondano invece di essere troncati`() {
        // Nei dati veri il millesimo e' sempre zero, ma "non capita mai" non e'
        // scritto da nessuna parte. Troncare perderebbe sempre nella stessa
        // direzione: su mille operazioni sarebbe un saldo piu' basso di qualche
        // euro, senza una riga che lo spieghi.
        assertEquals(100L, centesimiDaMonefy(1_000))
        assertEquals(100L, centesimiDaMonefy(1_004))
        assertEquals(101L, centesimiDaMonefy(1_005))
        assertEquals(101L, centesimiDaMonefy(1_009))
        // Il saldo iniziale e' l'unico che puo' essere negativo: si arrotonda
        // in valore assoluto, o -1005 diventerebbe -100 invece di -101.
        assertEquals(-101L, centesimiDaMonefy(-1_005))
    }

    @Test
    fun `il verso lo da' la categoria, non il segno dell'importo`() {
        // In Monefy amountCents e' sempre positivo, anche per le spese: se si
        // guardasse il segno, tutto risulterebbe un'entrata e il saldo sarebbe
        // sbagliato del doppio.
        val righe = righeDaMonefy(
            categorie = listOf(spesa, stipendio),
            transazioni = listOf(
                transazione(categoria = "c1", millesimi = 5_500),
                transazione(categoria = "c2", millesimi = 150_000)
            ),
            zona = roma
        ).righe

        assertEquals(Tipo.USCITA, righe[0].tipo)
        assertEquals(550L, righe[0].importoCentesimi)     // 5500 millesimi = 5,50
        assertEquals(Tipo.ENTRATA, righe[1].tipo)
        assertEquals("Stipendio", righe[1].categoria)
    }

    @Test
    fun `il giorno e' quello del fuso di chi ha fatto la spesa`() {
        // Le 00:30 del 6 agosto a Roma sono ancora il 5 agosto in UTC. Monefy
        // salva un istante, e leggerlo dalla sponda sbagliata sposta la spesa
        // di un giorno (regola 29). Il fuso e' nominato apposta: su GMT, cioe'
        // sull'emulatore, questo test non potrebbe fallire.
        val mezzanotteEMezzaARoma = LocalDate.of(2026, 8, 6)
            .atTime(0, 30)
            .atZone(roma)
            .toInstant()
            .toEpochMilli()

        val riga = righeDaMonefy(
            categorie = listOf(spesa),
            transazioni = listOf(
                transazione(categoria = "c1", millesimi = 1_000, quando = mezzanotteEMezzaARoma)
            ),
            zona = roma
        ).righe.single()

        assertEquals(LocalDate.of(2026, 8, 6), riga.giorno)
    }

    @Test
    fun `le operazioni cancellate non tornano indietro`() {
        // Monefy le tiene nel file con una data di cancellazione, per potersi
        // sincronizzare. Reimportarle sarebbe resuscitare roba che l'utente ha
        // gia' deciso di non avere.
        val lettura = righeDaMonefy(
            categorie = listOf(spesa),
            transazioni = listOf(
                transazione(categoria = "c1", millesimi = 1_000),
                transazione(categoria = "c1", millesimi = 9_900, cancellata = true)
            ),
            zona = roma
        )

        assertEquals(1, lettura.righe.size)
        assertEquals(100L, lettura.righe.single().importoCentesimi)
        // Non e' uno scarto: non c'e' niente che non si sia riusciti a leggere.
        assertTrue(lettura.scartate.isEmpty())
    }

    @Test
    fun `un importo in un'altra valuta si scarta invece di fingere che siano euro`() {
        val lettura = righeDaMonefy(
            categorie = listOf(spesa),
            transazioni = listOf(
                transazione(categoria = "c1", millesimi = 1_000),
                transazione(categoria = "c1", millesimi = 500_000, valutaDiversa = true)
            ),
            zona = roma
        )

        assertEquals(1, lettura.righe.size)
        // Scartata e detta: cinquemila yen importati come cinquemila euro non
        // sono un dato impreciso, sono un numero che nessuno riconoscerebbe piu'.
        assertEquals(1, lettura.scartate.size)
    }

    @Test
    fun `una transazione senza categoria si scarta`() {
        // Senza categoria non si sa nemmeno se erano soldi entrati o usciti:
        // indovinare vorrebbe dire, una volta su due, sbagliare il saldo del
        // doppio dell'importo.
        val lettura = righeDaMonefy(
            categorie = listOf(spesa),
            transazioni = listOf(
                transazione(categoria = null, millesimi = 1_000),
                transazione(categoria = "sparita", millesimi = 2_000)
            ),
            zona = roma
        )

        assertTrue(lettura.righe.isEmpty())
        assertEquals(2, lettura.scartate.size)
    }

    @Test
    fun `un tipo di categoria mai visto diventa un'uscita`() {
        // Se un domani Monefy aggiungesse un tipo, un'uscita di troppo si nota
        // guardando l'elenco; un'entrata di troppo gonfia il saldo di soldi mai
        // esistiti e non si nota mai (stessa scelta di Backup.kt).
        val riga = righeDaMonefy(
            categorie = listOf(CategoriaMonefy("c9", "Boh", "Qualcosa")),
            transazioni = listOf(transazione(categoria = "c9", millesimi = 1_000)),
            zona = roma
        ).righe.single()

        assertEquals(Tipo.USCITA, riga.tipo)
    }

    // --- dati di comodo ---

    private val spesa = CategoriaMonefy("c1", "Alimentari", "Expense")
    private val stipendio = CategoriaMonefy("c2", "Stipendio", "Income")

    private fun transazione(
        categoria: String?,
        millesimi: Long,
        quando: Long = 1_741_200_217_072L,
        cancellata: Boolean = false,
        valutaDiversa: Boolean = false
    ) = TransazioneMonefy(
        categoriaId = categoria,
        millesimi = millesimi,
        quandoMillis = quando,
        nota = "",
        cancellata = cancellata,
        valutaDiversa = valutaDiversa
    )

    /** Come cifra Monefy: AES-128 in ECB con la chiave scritta nel suo dex. */
    private fun cifraComeMonefy(chiaro: ByteArray): ByteArray =
        Cipher.getInstance("AES/ECB/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec("MyDifficultPassw".toByteArray(), "AES"))
        }.doFinal(chiaro)
}
