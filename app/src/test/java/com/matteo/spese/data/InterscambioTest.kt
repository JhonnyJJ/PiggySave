package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Esportazione e importazione.
 *
 * E' il secondo posto dell'app in cui entrano dati che nessuno ha digitato qui
 * dentro (il primo e' il generatore delle ricorrenze), e vale la stessa
 * preoccupazione: non basta che funzioni, deve funzionare **una volta sola**.
 * Per questo meta' dei test qui sotto parla di doppioni e di file storti.
 */
class InterscambioTest {

    private val roma = ZoneId.of("Europe/Rome")

    private val casa = Categoria(id = 1, nome = "Casa", icona = "casa", coloreArgb = 0, ordine = 0)
    private val svago =
        Categoria(id = 2, nome = "Svago", icona = "bicchiere", coloreArgb = 0, ordine = 1)

    private val principale = contoDiPartenza()
    private val contanti = Conto(id = 2, nome = "Contanti", icona = "contanti", coloreArgb = 0)

    private fun uscita(id: Long, centesimi: Long, giorno: LocalDate, nota: String = "") =
        Movimento(
            id = id,
            importoCentesimi = centesimi,
            tipo = Tipo.USCITA,
            categoriaId = casa.id,
            nota = nota,
            data = giorno.aMezzanotteLocale(roma)
        )

    // --- trasferimenti ---

    @Test
    fun `un trasferimento si esporta come trasferimento e non come accredito`() {
        val prelievo = Movimento(
            id = 1, importoCentesimi = 5_000, tipo = Tipo.TRASFERIMENTO,
            data = LocalDate.of(2026, 8, 5).aMezzanotteLocale(roma),
            contoId = 1, contoDestinazioneId = 2
        )

        val csv = esportaCsv(listOf(prelievo), emptyList(), listOf(principale, contanti), roma)

        assertEquals("2026-08-05,trasferimento,,50.00,,Conto principale,Contanti", csv.lines()[1])
    }

    @Test
    fun `un trasferimento fa andata e ritorno con i suoi due conti`() {
        val prelievo = Movimento(
            id = 1, importoCentesimi = 5_000, tipo = Tipo.TRASFERIMENTO,
            data = LocalDate.of(2026, 8, 5).aMezzanotteLocale(roma),
            contoId = 1, contoDestinazioneId = 2, nota = "bancomat"
        )

        val riga = importaCsv(esportaCsv(listOf(prelievo), emptyList(), listOf(principale, contanti), roma))
            .righe.single()

        assertEquals(Tipo.TRASFERIMENTO, riga.tipo)
        assertEquals("Conto principale", riga.conto)
        assertEquals("Contanti", riga.contoDestinazione)
        assertEquals(5_000L, riga.importoCentesimi)
    }

    @Test
    fun `una rettifica fa andata e ritorno come rettifica, con il suo segno`() {
        val sistemata = Movimento(
            id = 1, importoCentesimi = -3_800, tipo = Tipo.RETTIFICA,
            data = LocalDate.of(2026, 8, 5).aMezzanotteLocale(roma), contoId = 2
        )

        val csv = esportaCsv(listOf(sistemata), emptyList(), listOf(principale, contanti), roma)
        // Non "addebito": un'altra app la conterebbe fra le spese, e
        // reimportata qui finirebbe nei totali del mese.
        assertEquals("2026-08-05,rettifica,,-38.00,,Contanti,", csv.lines()[1])

        val riga = importaCsv(csv).righe.single()
        assertEquals(Tipo.RETTIFICA, riga.tipo)
        assertEquals(-3_800L, riga.importoCentesimi)
        assertEquals("Contanti", riga.conto)
    }

    @Test
    fun `un trasferimento senza i due conti si scarta invece di diventare un accredito`() {
        // Senza i conti non si sa da dove a dove: dirlo e' meglio che
        // inventarsi dei soldi arrivati da fuori.
        val lettura = importaCsv("data,tipo,importo\n2026-08-05,trasferimento,50.00\n")

        assertEquals(emptyList<RigaImportata>(), lettura.righe)
        assertEquals(1, lettura.scartate.size)
    }

    @Test
    fun `un'uscita si porta dietro il suo conto`() {
        val spesa = uscita(1, 1_250, LocalDate.of(2026, 8, 5)).copy(contoId = 2)

        val riga = importaCsv(esportaCsv(listOf(spesa), listOf(casa), listOf(principale, contanti), roma))
            .righe.single()

        assertEquals("Contanti", riga.conto)
        assertEquals("", riga.contoDestinazione)
    }

    // --- CSV, il livello basso ---

    @Test
    fun `un campo con la virgola finisce fra virgolette`() {
        assertEquals("pizza", campoCsv("pizza"))
        assertEquals("\"pizza, birra\"", campoCsv("pizza, birra"))
        // Le virgolette dentro si raddoppiano: e' cosi' che le vuole l'RFC, ed
        // e' cio' che Excel rilegge senza sbagliare.
        assertEquals("\"il \"\"bar\"\"\"", campoCsv("il \"bar\""))
    }

    @Test
    fun `una nota con una virgola non spacca la riga`() {
        val testo = "data,nota\n2026-08-05,\"pizza, birra\"\n"
        val righe = leggiCsv(testo)
        assertEquals(2, righe.size)
        assertEquals(listOf("2026-08-05", "pizza, birra"), righe[1])
    }

    @Test
    fun `un a capo dentro un campo non separa due righe`() {
        val testo = "data,nota\n2026-08-05,\"prima\nseconda\"\n"
        val righe = leggiCsv(testo)
        // Se si leggesse con split('\n') qui ne verrebbero tre, e da li' in poi
        // tutto il file scivolerebbe di una colonna.
        assertEquals(2, righe.size)
        assertEquals("prima\nseconda", righe[1][1])
    }

    @Test
    fun `il punto e virgola viene riconosciuto da solo`() {
        // Come lo esporta un telefono italiano, dove la virgola fa i decimali.
        val testo = "data;tipo;importo\n2026-08-05;addebito;12,50\n"
        assertEquals(';', separatoreDi(testo))
        assertEquals(listOf("2026-08-05", "addebito", "12,50"), leggiCsv(testo)[1])
    }

    @Test
    fun `il BOM di Excel non fa sparire la prima colonna`() {
        val testo = "﻿data,importo\n2026-08-05,10.00\n"
        // Senza toglierlo, la prima intestazione sarebbe "﻿data" e non
        // combacerebbe mai: un carattere invisibile che fa fallire l'import.
        assertEquals("data", leggiCsv(testo)[0][0])
    }

    // --- importi, scritti come capita ---

    @Test
    fun `un importo si legge in tutte le grafie in cui la gente lo scrive`() {
        assertEquals(1250L to false, leggiImporto("12.50"))
        assertEquals(1250L to false, leggiImporto("12,50"))
        assertEquals(1250L to true, leggiImporto("-12,50"))
        assertEquals(1250L to false, leggiImporto("€ 12,50"))
        assertEquals(1250L to false, leggiImporto(" 12,50 "))
    }

    @Test
    fun `il separatore dei decimali e' l'ultimo dei due, non il primo`() {
        // Le due grafie delle migliaia valgono lo stesso numero. Guardando il
        // primo separatore invece dell'ultimo, "1.234,56" diventerebbe 1,23.
        assertEquals(123456L to false, leggiImporto("1.234,56"))
        assertEquals(123456L to false, leggiImporto("1,234.56"))
    }

    @Test
    fun `un importo illeggibile da null invece di lanciare`() {
        assertNull(leggiImporto(""))
        assertNull(leggiImporto("abc"))
    }

    // --- il giro completo ---

    @Test
    fun `esportare e reimportare non cambia niente`() {
        val movimenti = listOf(
            uscita(1, 1_250, LocalDate.of(2026, 8, 5), "pizza, birra"),
            uscita(2, 80_000, LocalDate.of(2026, 8, 1), "affitto"),
            Movimento(
                id = 3, importoCentesimi = 150_000, tipo = Tipo.ENTRATA,
                categoriaId = null, nota = "stipendio",
                data = LocalDate.of(2026, 8, 2).aMezzanotteLocale(roma)
            )
        )

        val csv = esportaCsv(movimenti, listOf(casa, svago), listOf(principale), roma)
        val riletto = importaCsv(csv)

        assertTrue(riletto.scartate.isEmpty())
        assertEquals(3, riletto.righe.size)

        // La riga con la virgola nella nota e' quella che si romperebbe per
        // prima se la protezione dei campi non funzionasse.
        val pizza = riletto.righe.single { it.nota == "pizza, birra" }
        assertEquals(LocalDate.of(2026, 8, 5), pizza.giorno)
        assertEquals(Tipo.USCITA, pizza.tipo)
        assertEquals(1_250L, pizza.importoCentesimi)
        assertEquals("Casa", pizza.categoria)

        val stipendio = riletto.righe.single { it.tipo == Tipo.ENTRATA }
        assertEquals(150_000L, stipendio.importoCentesimi)
        assertEquals("", stipendio.categoria)
    }

    @Test
    fun `la data esportata e' in ISO e non nel formato italiano`() {
        val csv = esportaCsv(listOf(uscita(1, 100, LocalDate.of(2026, 8, 5))), listOf(casa), emptyList(), roma)
        // "2026-08-05" non si puo' fraintendere; "05/08/2026" letto da un'app
        // americana diventa il 5 di agosto oppure l'8 di maggio, a caso.
        assertTrue(csv.contains("2026-08-05"))
    }

    // --- file venuti da altre app ---

    @Test
    fun `senza colonna tipo il verso lo dice il segno dell'importo`() {
        // E' il caso di Monefy e di quasi tutte le app straniere.
        val csv = """
            date,category,amount,description
            05/08/2026,Food,-12.50,pizza
            01/08/2026,Salary,1500.00,stipendio
        """.trimIndent()

        val letto = importaCsv(csv)
        assertTrue(letto.scartate.isEmpty())
        assertEquals(Tipo.USCITA, letto.righe[0].tipo)
        assertEquals(1_250L, letto.righe[0].importoCentesimi)
        assertEquals(Tipo.ENTRATA, letto.righe[1].tipo)
        assertEquals(150_000L, letto.righe[1].importoCentesimi)
    }

    @Test
    fun `le colonne si riconoscono dal nome e non dalla posizione`() {
        // Stesse colonne, ordine diverso e una in piu' in mezzo: leggendo per
        // posizione andrebbe tutto storto senza dare errore.
        val csv = "nota,valuta,importo,data,tipo\npizza,EUR,12.50,2026-08-05,addebito\n"
        val letto = importaCsv(csv)
        assertEquals(1, letto.righe.size)
        assertEquals(1_250L, letto.righe[0].importoCentesimi)
        assertEquals("pizza", letto.righe[0].nota)
        assertEquals(LocalDate.of(2026, 8, 5), letto.righe[0].giorno)
    }

    @Test
    fun `le date italiane si leggono giorno prima del mese`() {
        // "05/08" e' il 5 agosto, non l'8 maggio: fra i due non c'e' modo di
        // distinguere guardando il testo, quindi la scelta e' dichiarata.
        val csv = "data,importo\n05/08/2026,10.00\n"
        assertEquals(LocalDate.of(2026, 8, 5), importaCsv(csv).righe.single().giorno)
    }

    @Test
    fun `una riga storta viene scartata e le altre passano`() {
        val csv = """
            data,importo,nota
            2026-08-05,10.00,buona
            non-una-data,10.00,scartata
            2026-08-06,abc,scartata
            2026-08-07,12.00,buona
        """.trimIndent()

        val letto = importaCsv(csv)
        // Il punto: un file storto non fa cadere niente e non blocca il resto.
        assertEquals(2, letto.righe.size)
        assertEquals(2, letto.scartate.size)
        // Il numero di riga serve a dire all'utente QUALE riga guardare.
        assertTrue(letto.scartate[0].contains("riga 3"))
        assertTrue(letto.scartate[1].contains("riga 4"))
    }

    @Test
    fun `un file senza le colonne che servono lo dice invece di importare a caso`() {
        val letto = importaCsv("pippo,pluto\n1,2\n")
        assertTrue(letto.righe.isEmpty())
        assertEquals(1, letto.scartate.size)
    }

    @Test
    fun `un file vuoto non lancia`() {
        assertEquals(0, importaCsv("").righe.size)
        assertEquals(0, importaCsv("\n\n").righe.size)
    }

    // --- doppioni ---

    @Test
    fun `due operazioni uguali hanno la stessa chiave`() {
        val a = chiaveDiConfronto(LocalDate.of(2026, 8, 5), Tipo.USCITA, 1_250, "Casa", "pizza")
        val b = chiaveDiConfronto(LocalDate.of(2026, 8, 5), Tipo.USCITA, 1_250, "casa", " Pizza ")
        // Maiuscole e spazi non contano: un file rigirato fra due app cambia
        // spesso solo quelli, e basterebbero a far rientrare tutto due volte.
        assertEquals(a, b)
    }

    @Test
    fun `cambiando un solo campo la chiave cambia`() {
        val base = chiaveDiConfronto(LocalDate.of(2026, 8, 5), Tipo.USCITA, 1_250, "Casa", "pizza")
        val altroGiorno =
            chiaveDiConfronto(LocalDate.of(2026, 8, 6), Tipo.USCITA, 1_250, "Casa", "pizza")
        val altroVerso =
            chiaveDiConfronto(LocalDate.of(2026, 8, 5), Tipo.ENTRATA, 1_250, "Casa", "pizza")
        val altroImporto =
            chiaveDiConfronto(LocalDate.of(2026, 8, 5), Tipo.USCITA, 1_251, "Casa", "pizza")

        assertEquals(4, setOf(base, altroGiorno, altroVerso, altroImporto).size)
    }
}
