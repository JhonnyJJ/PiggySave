package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Il backup completo.
 *
 * Un backup si giudica su una cosa sola: che rimetta le cose com'erano. Per
 * questo il test principale e' un giro completo (scrivi, rileggi, confronta)
 * e non un controllo su come e' fatto il file.
 *
 * Gli altri riguardano due preoccupazioni. La prima: un file scelto da un
 * selettore puo' essere qualunque cosa, e niente deve far cadere l'app. La
 * seconda, nuova rispetto al CSV: il ripristino **cancella** prima di
 * scrivere, quindi un file che non sta in piedi va rifiutato prima, non
 * scoperto a meta'.
 */
class BackupTest {

    private val conti = listOf(
        contoDiPartenza(),
        Conto(
            id = 2, nome = "Contanti", icona = "portafoglio", coloreArgb = 0xFF2E7D32.toInt(),
            saldoInizialeCentesimi = -4_000, ordine = 1, archiviato = true
        )
    )

    private val categorie = listOf(
        Categoria(id = 1, nome = "Casa", icona = "casa", coloreArgb = 0xFF1565C0.toInt(), ordine = 0),
        Categoria(
            id = 2, nome = "Regali", icona = "regalo", coloreArgb = 0xFF6A1B9A.toInt(), ordine = 1,
            verso = Verso.ENTRAMBI
        ),
        // Archiviata: deve tornare archiviata, o il ripristino la rimetterebbe
        // fra le scelte del form.
        Categoria(
            id = 3, nome = "Palestra", icona = "sport", coloreArgb = 0xFF00695C.toInt(), ordine = 2,
            archiviata = true
        )
    )

    private val movimenti = listOf(
        Movimento(
            id = 10, importoCentesimi = 1_250, tipo = Tipo.USCITA, categoriaId = 1,
            nota = "pizza, birra e \"il bar\"", data = 1_754_000_000_000, ricorrenzaId = null,
            contoId = 2
        ),
        Movimento(
            id = 11, importoCentesimi = 150_000, tipo = Tipo.ENTRATA, categoriaId = null,
            nota = "stipendio\ncon a capo", data = 1_754_100_000_000, ricorrenzaId = 5
        ),
        Movimento(
            id = 12, importoCentesimi = 5_000, tipo = Tipo.TRASFERIMENTO,
            data = 1_754_200_000_000, contoId = 1, contoDestinazioneId = 2
        ),
        // L'unico importo negativo che esista: deve tornare negativo, non
        // essere scambiato per un file rotto.
        Movimento(
            id = 13, importoCentesimi = -750, tipo = Tipo.RETTIFICA,
            data = 1_754_300_000_000, contoId = 2
        )
    )

    private val ricorrenze = listOf(
        Ricorrenza(
            id = 5, importoCentesimi = 80_000, tipo = Tipo.USCITA, categoriaId = 1,
            nota = "affitto", frequenza = Frequenza.MENSILE,
            prossimoGiorno = 20_699, attiva = true, contoId = 2
        )
    )

    private fun giro(): Ripristino {
        val testo = creaBackup(conti, categorie, movimenti, ricorrenze, creatoIl = 0).scrivi()
        val esito = leggiBackup(testo)
        assertTrue("atteso un Letto, ricevuto $esito", esito is EsitoBackup.Letto)
        return (esito as EsitoBackup.Letto).ripristino
    }

    @Test
    fun `scrivere e rileggere restituisce le stesse cose`() {
        val letto = giro()

        // Icone, colori, verso, saldo iniziale, archiviato: sono proprio le
        // cose che il CSV perde, e il motivo per cui il backup esiste.
        assertEquals(conti, letto.conti)
        assertEquals(categorie, letto.categorie)
        assertEquals(ricorrenze, letto.ricorrenze)

        // Le operazioni si confrontano senza id: quello non si conserva,
        // perche' non lo guarda nessuno. Conto, categoria e ricorrenza invece
        // devono restare.
        assertEquals(movimenti.map { it.copy(id = 0) }, letto.movimenti)
    }

    @Test
    fun `un backup di prima degli archivi rilegge le categorie come in uso`() {
        // Scritto da una versione che il campo non lo conosceva: niente
        // "archiviata" e niente da indovinare, erano tutte in uso.
        val vecchio = """
            {"versione":2,"categorie":[
              {"id":1,"nome":"Casa","icona":"casa","coloreArgb":-15374912,"ordine":0}
            ],"conti":[{"id":1,"nome":"Conto principale","icona":"banca","coloreArgb":-14142061}]}
        """.trimIndent()

        val esito = leggiBackup(vecchio)

        assertTrue("atteso un Letto, ricevuto $esito", esito is EsitoBackup.Letto)
        val letta = (esito as EsitoBackup.Letto).ripristino.categorie.single()
        assertEquals(false, letta.archiviata)
    }

    @Test
    fun `virgolette e a capo dentro una nota sopravvivono`() {
        val letto = giro()
        // E' il motivo per cui il JSON non e' scritto a mano: sono esattamente
        // i caratteri che un serializzatore fatto in casa sbaglia in silenzio.
        assertEquals("pizza, birra e \"il bar\"", letto.movimenti[0].nota)
        assertEquals("stipendio\ncon a capo", letto.movimenti[1].nota)
    }

    @Test
    fun `il legame con la ricorrenza si conserva anche se la regola non c'e' piu'`() {
        // Regola 20: un id che punta a una regola sparita e' un dato, e dice
        // che quei soldi non li hai scritti tu. Rifiutarlo come "riferimento
        // rotto" cancellerebbe proprio quello.
        val testo = creaBackup(conti, categorie, movimenti, emptyList(), creatoIl = 0).scrivi()
        val letto = (leggiBackup(testo) as EsitoBackup.Letto).ripristino
        assertEquals(5L, letto.movimenti[1].ricorrenzaId)
    }

    @Test
    fun `un file che non e' un backup lo dice invece di lanciare`() {
        assertEquals(EsitoBackup.NonEUnBackup, leggiBackup(""))
        assertEquals(EsitoBackup.NonEUnBackup, leggiBackup("data,importo\n2026-08-05,10\n"))
        assertEquals(EsitoBackup.NonEUnBackup, leggiBackup("{ questo non e' json"))
        assertEquals(EsitoBackup.NonEUnBackup, leggiBackup("[1,2,3]"))
    }

    @Test
    fun `un JSON qualunque non diventa un backup vuoto`() {
        // Sarebbe valido, ripristinarlo cancellerebbe tutto e non rimetterebbe
        // niente. E' il motivo per cui `versione` non ha un default.
        assertEquals(EsitoBackup.NonEUnBackup, leggiBackup("{}"))
        assertEquals(EsitoBackup.NonEUnBackup, leggiBackup("""{"name":"package.json"}"""))
    }

    @Test
    fun `un backup di una versione futura viene rifiutato invece che frainteso`() {
        val futuro = """{"versione":999}"""
        assertEquals(EsitoBackup.VersioneTroppoNuova(999), leggiBackup(futuro))
    }

    @Test
    fun `un backup della versione 1, di prima dei conti, finisce tutto sul principale`() {
        // Il formato scritto dalle versioni 1.0-1.2 dell'app: niente conti,
        // niente contoId. Chi ne ha uno in una cartella deve poterlo ancora
        // rimettere.
        val vecchio = """
            {"versione":1,"creatoIl":0,
             "categorie":[{"id":1,"nome":"Casa","icona":"casa","coloreArgb":-15379008,"ordine":0}],
             "movimenti":[{"importoCentesimi":100,"tipo":"USCITA","categoriaId":1,
                           "nota":"","data":1,"ricorrenzaId":null}],
             "ricorrenze":[]}
        """.trimIndent()

        val letto = (leggiBackup(vecchio) as EsitoBackup.Letto).ripristino

        assertEquals(listOf(contoDiPartenza()), letto.conti)
        assertEquals(ID_CONTO_PRINCIPALE, letto.movimenti.single().contoId)
        // Il verso non c'era: le categorie erano tutte di spesa.
        assertEquals(Verso.USCITA, letto.categorie.single().verso)
    }

    @Test
    fun `un campo in piu' scritto da una versione futura non blocca la lettura`() {
        val conCampoIgnoto = """
            {"versione":2,"conti":[],"categorie":[],
             "movimenti":[{"importoCentesimi":100,"tipo":"USCITA","categoriaId":null,
                           "nota":"","data":1,"ricorrenzaId":null,"valuta":"EUR"}],
             "ricorrenze":[]}
        """.trimIndent()

        val esito = leggiBackup(conCampoIgnoto)
        assertTrue(esito is EsitoBackup.Letto)
        assertEquals(1, (esito as EsitoBackup.Letto).ripristino.movimenti.size)
    }

    @Test
    fun `il BOM di un editor di Windows non rende illeggibile il file`() {
        val testo = "﻿" + creaBackup(conti, categorie, movimenti, ricorrenze, 0).scrivi()
        assertTrue(leggiBackup(testo) is EsitoBackup.Letto)
    }

    // --- i pezzi devono stare insieme ---

    /** Un backup valido con un solo movimento cambiato a piacere. */
    private fun conMovimento(m: BackupMovimento) =
        creaBackup(conti, categorie, emptyList(), emptyList(), 0).copy(movimenti = listOf(m))

    private val buono = BackupMovimento(
        importoCentesimi = 100, tipo = "USCITA", categoriaId = 1, nota = "", data = 1,
        ricorrenzaId = null
    )

    @Test
    fun `il movimento di prova e' buono, cosi' i rifiuti qui sotto dipendono solo dal cambio`() {
        assertTrue(ripristinoDi(conMovimento(buono)) != null)
    }

    @Test
    fun `un tipo sconosciuto rifiuta il file invece di indovinare`() {
        // Il backup vecchio lo trasformava in USCITA. Ma un ripristino
        // sostituisce tutto, e sostituire dati buoni con dati indovinati e'
        // peggio che dire di no.
        assertEquals(null, ripristinoDi(conMovimento(buono.copy(tipo = "QUALCOSALTRO"))))
    }

    @Test
    fun `un'operazione che punta a un conto o a una categoria assente rifiuta il file`() {
        // Sul telefono la foreign key farebbe fallire la INSERT a meta' del
        // ripristino, dopo aver gia' cancellato tutto. La transazione
        // rimetterebbe le cose a posto, ma meglio non arrivarci.
        assertEquals(null, ripristinoDi(conMovimento(buono.copy(contoId = 99))))
        assertEquals(null, ripristinoDi(conMovimento(buono.copy(categoriaId = 99))))
    }

    @Test
    fun `un trasferimento verso se stesso o un importo a zero rifiutano il file`() {
        val versoSeStesso = buono.copy(
            tipo = "TRASFERIMENTO", categoriaId = null, contoId = 1, contoDestinazioneId = 1
        )
        assertEquals(null, ripristinoDi(conMovimento(versoSeStesso)))
        assertEquals(null, ripristinoDi(conMovimento(buono.copy(importoCentesimi = 0))))
        assertEquals(null, ripristinoDi(conMovimento(buono.copy(importoCentesimi = -100))))
    }

    @Test
    fun `due categorie con lo stesso id rifiutano il file`() {
        val doppio = creaBackup(conti, categorie + categorie.first(), emptyList(), emptyList(), 0)
        assertEquals(null, ripristinoDi(doppio))
    }

    @Test
    fun `il file si puo' leggere a occhio`() {
        val testo = creaBackup(conti, categorie, movimenti, ricorrenze, creatoIl = 0).scrivi()
        // Un backup e' un file che l'utente puo' aprire, e uno che si legge e'
        // uno di cui ci si fida.
        assertTrue(testo.contains("\n"))
        assertTrue(testo.contains("\"versione\""))
    }
}
