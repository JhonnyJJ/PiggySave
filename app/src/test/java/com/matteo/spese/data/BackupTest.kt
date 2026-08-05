package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Il backup completo.
 *
 * Un backup si giudica su una cosa sola: che rimetta le cose com'erano. Per
 * questo il test principale e' un giro completo — scrivi, rileggi, confronta —
 * e non un controllo su come e' fatto il file.
 *
 * Gli altri test riguardano tutti la stessa preoccupazione: un file scelto da
 * un selettore puo' essere qualunque cosa, e niente di quello che gli si da'
 * in pasto deve poter far cadere l'app.
 */
class BackupTest {

    private val categorie = listOf(
        Categoria(id = 1, nome = "Casa", icona = "casa", coloreArgb = 0xFF1565C0.toInt(), ordine = 0),
        Categoria(id = 2, nome = "Svago", icona = "bicchiere", coloreArgb = 0xFF6A1B9A.toInt(), ordine = 1)
    )

    private val movimenti = listOf(
        Movimento(
            id = 10, importoCentesimi = 1_250, tipo = Tipo.USCITA, categoriaId = 1,
            nota = "pizza, birra e \"il bar\"", data = 1_754_000_000_000, ricorrenzaId = null
        ),
        Movimento(
            id = 11, importoCentesimi = 150_000, tipo = Tipo.ENTRATA, categoriaId = null,
            nota = "stipendio\ncon a capo", data = 1_754_100_000_000, ricorrenzaId = 5
        )
    )

    private val ricorrenze = listOf(
        Ricorrenza(
            id = 5, importoCentesimi = 80_000, tipo = Tipo.USCITA, categoriaId = 1,
            nota = "affitto", frequenza = Frequenza.MENSILE,
            prossimoGiorno = 20_699, attiva = true
        )
    )

    @Test
    fun `scrivere e rileggere restituisce le stesse cose`() {
        val testo = creaBackup(categorie, movimenti, ricorrenze, creatoIl = 1_754_000_000_000).scrivi()

        val esito = leggiBackup(testo)
        assertTrue(esito is EsitoBackup.Letto)
        val letto = (esito as EsitoBackup.Letto).backup

        assertEquals(categorie, letto.categorie.map { it.aCategoria() })
        assertEquals(ricorrenze, letto.ricorrenze.map { it.aRicorrenza() })

        // Le operazioni si confrontano senza id: quello non si conserva, perche'
        // non lo guarda nessuno e riscriverlo evita di scontrarsi con gli id
        // gia' occupati. Categoria e ricorrenza invece devono restare.
        assertEquals(
            movimenti.map { it.copy(id = 0) },
            letto.movimenti.map { it.aMovimento() }
        )
    }

    @Test
    fun `virgolette e a capo dentro una nota sopravvivono`() {
        val testo = creaBackup(categorie, movimenti, ricorrenze, creatoIl = 0).scrivi()
        val letto = (leggiBackup(testo) as EsitoBackup.Letto).backup

        // E' il motivo per cui il JSON non e' scritto a mano: sono esattamente
        // i caratteri che un serializzatore fatto in casa sbaglia in silenzio.
        assertEquals("pizza, birra e \"il bar\"", letto.movimenti[0].nota)
        assertEquals("stipendio\ncon a capo", letto.movimenti[1].nota)
    }

    @Test
    fun `il legame con la ricorrenza si conserva`() {
        val testo = creaBackup(categorie, movimenti, ricorrenze, creatoIl = 0).scrivi()
        val letto = (leggiBackup(testo) as EsitoBackup.Letto).backup

        // Se si perdesse, dopo un ripristino le operazioni generate
        // risulterebbero scritte a mano: la regola 20 al contrario.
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
    fun `un backup di una versione futura viene rifiutato invece che frainteso`() {
        val futuro = """{"versione":999,"creatoIl":0,"categorie":[],"movimenti":[],"ricorrenze":[]}"""

        // Leggerlo lo stesso vorrebbe dire inventarsi cosa significano i campi
        // in quella versione, e su dei soldi non si inventa.
        assertEquals(EsitoBackup.VersioneTroppoNuova(999), leggiBackup(futuro))
    }

    @Test
    fun `un campo in piu' scritto da una versione futura non blocca la lettura`() {
        val conCampoIgnoto = """
            {"versione":1,"creatoIl":0,"categorie":[],
             "movimenti":[{"importoCentesimi":100,"tipo":"USCITA","categoriaId":null,
                           "nota":"","data":1,"ricorrenzaId":null,"valuta":"EUR"}],
             "ricorrenze":[]}
        """.trimIndent()

        val esito = leggiBackup(conCampoIgnoto)
        assertTrue(esito is EsitoBackup.Letto)
        assertEquals(1, (esito as EsitoBackup.Letto).backup.movimenti.size)
    }

    @Test
    fun `un verso sconosciuto diventa un'uscita e non un'entrata`() {
        // Un'entrata inventata gonfierebbe il saldo di soldi mai esistiti; una
        // uscita di troppo si nota subito. Fra i due sbagli si sceglie quello
        // che si vede.
        assertEquals(Tipo.USCITA, tipoDaBackup("QUALCOSALTRO"))
        assertEquals(Tipo.ENTRATA, tipoDaBackup("ENTRATA"))
        assertEquals(Frequenza.MENSILE, frequenzaDaBackup("BOH"))
    }

    @Test
    fun `un backup vuoto e' valido`() {
        val testo = creaBackup(emptyList(), emptyList(), emptyList(), creatoIl = 0).scrivi()
        val esito = leggiBackup(testo)
        assertTrue(esito is EsitoBackup.Letto)
        assertEquals(0, (esito as EsitoBackup.Letto).backup.movimenti.size)
    }

    @Test
    fun `il file si puo' leggere a occhio`() {
        val testo = creaBackup(categorie, movimenti, ricorrenze, creatoIl = 0).scrivi()
        // Un backup e' un file che l'utente puo' aprire, e uno che si legge e'
        // uno di cui ci si fida.
        assertTrue(testo.contains("\n"))
        assertTrue(testo.contains("\"versione\""))
    }
}
