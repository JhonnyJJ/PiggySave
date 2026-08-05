package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L'annuncio degli aggiornamenti arriva dalla rete, cioe' da fuori.
 *
 * Tutto quello che sta qui prova la stessa cosa da angoli diversi: che un file
 * scritto male, incompleto o ostile produca un "no" e non un crash. E' l'unico
 * pezzo dell'app che, se sbaglia, porta l'utente a installare qualcosa.
 */
class AggiornamentiTest {

    private val IMPRONTA = "a".repeat(64)

    private fun annuncio(
        versionCode: Int = 2,
        versionName: String = "1.1",
        apk: String = "https://esempio.invalid/spese.apk",
        sha256: String = IMPRONTA
    ) = """
        {"versionCode": $versionCode, "versionName": "$versionName",
         "apk": "$apk", "sha256": "$sha256"}
    """.trimIndent()

    @Test
    fun `una versione piu' alta e' un aggiornamento disponibile`() {
        val esito = leggiAnnuncio(annuncio(versionCode = 2), versioneInstallata = 1)
        assertTrue(esito is EsitoControllo.Disponibile)
        assertEquals("1.1", (esito as EsitoControllo.Disponibile).aggiornamento.versionName)
    }

    @Test
    fun `la stessa versione non e' un aggiornamento`() {
        assertEquals(
            EsitoControllo.GiaAggiornata,
            leggiAnnuncio(annuncio(versionCode = 3), versioneInstallata = 3)
        )
    }

    /**
     * Il caso che conta davvero: un annuncio piu' vecchio di quello che abbiamo.
     * Se passasse, l'app proporrebbe di installare all'indietro — cosa che
     * Android rifiuta comunque, ma dopo aver scaricato l'APK e aver fatto
     * credere all'utente che ci fosse qualcosa di nuovo.
     */
    @Test
    fun `una versione piu' vecchia non torna indietro`() {
        assertEquals(
            EsitoControllo.GiaAggiornata,
            leggiAnnuncio(annuncio(versionCode = 1), versioneInstallata = 5)
        )
    }

    @Test
    fun `un apk su http non si scarica`() {
        assertEquals(
            EsitoControllo.NonSicuro,
            leggiAnnuncio(annuncio(apk = "http://esempio.invalid/spese.apk"), 1)
        )
    }

    @Test
    fun `un impronta della lunghezza sbagliata rende l'annuncio illeggibile`() {
        assertEquals(
            EsitoControllo.Illeggibile,
            leggiAnnuncio(annuncio(sha256 = "abc123"), 1)
        )
    }

    @Test
    fun `un impronta con caratteri non esadecimali non passa`() {
        assertEquals(
            EsitoControllo.Illeggibile,
            leggiAnnuncio(annuncio(sha256 = "z".repeat(64)), 1)
        )
    }

    @Test
    fun `un campo che manca non fa cadere l'app`() {
        assertEquals(
            EsitoControllo.Illeggibile,
            leggiAnnuncio("""{"versionCode": 2}""", 1)
        )
    }

    @Test
    fun `qualcosa che non e' JSON non fa cadere l'app`() {
        assertEquals(EsitoControllo.Illeggibile, leggiAnnuncio("<html>404</html>", 1))
        assertEquals(EsitoControllo.Illeggibile, leggiAnnuncio("", 1))
        assertEquals(EsitoControllo.Illeggibile, leggiAnnuncio("{", 1))
    }

    /**
     * Un'app vecchia deve saper leggere un annuncio scritto da una versione
     * futura. Senza `ignoreUnknownKeys`, aggiungere un campo all'annuncio
     * spegnerebbe gli aggiornamenti su tutte le installazioni gia' in giro —
     * e non ci sarebbe piu' nessun modo di raggiungerle.
     */
    @Test
    fun `un campo in piu' non rompe le versioni gia' installate`() {
        val futuro = """
            {"versionCode": 2, "versionName": "1.1",
             "apk": "https://esempio.invalid/spese.apk", "sha256": "$IMPRONTA",
             "note": "cose", "obbligatorio": true, "dimensione": 12345}
        """.trimIndent()
        assertTrue(leggiAnnuncio(futuro, 1) is EsitoControllo.Disponibile)
    }

    /**
     * Il BOM sono tre byte invisibili che Windows mette in testa ai file di
     * testo, e che un parser JSON rigoroso rifiuta. Non e' un caso di scuola:
     * la prima versione di `rilascia.ps1` scriveva l'annuncio proprio cosi', e
     * l'app lo dichiarava illeggibile pur essendo scritto benissimo.
     */
    @Test
    fun `un annuncio con il BOM davanti si legge lo stesso`() {
        // Scritto come numero: messo per quello che e', nel sorgente non si
        // vedrebbe, e questo test sembrerebbe una copia di quello sopra.
        val conBom = 0xFEFF.toChar().toString() + annuncio()
        assertTrue(leggiAnnuncio(conBom, 1) is EsitoControllo.Disponibile)
    }

    @Test
    fun `spazi e a capo attorno all'annuncio non danno fastidio`() {
        assertTrue(leggiAnnuncio("\n  " + annuncio() + "\n\n", 1) is EsitoControllo.Disponibile)
    }

    @Test
    fun `le note sono facoltative`() {
        val esito = leggiAnnuncio(annuncio(), 1) as EsitoControllo.Disponibile
        assertEquals("", esito.aggiornamento.note)
    }

    @Test
    fun `le impronte si confrontano senza guardare maiuscole e minuscole`() {
        assertTrue(impronteUguali("3F786850E387550F", "3f786850e387550f"))
        assertFalse(impronteUguali("3f786850e387550f", "0000000000000000"))
    }

    /**
     * Il valore atteso e' lo SHA-256 della stringa vuota, che si trova ovunque:
     * se questa riga cambia, e' il calcolo a essere rotto, non il test.
     */
    @Test
    fun `l'impronta di niente e' quella conosciuta`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Impronta().risultato()
        )
    }

    /**
     * "abc" e' l'esempio del documento che definisce SHA-256. Passa dal buffer
     * come farebbe un download vero, a pezzi.
     */
    @Test
    fun `l'impronta a pezzi e' uguale a quella intera`() {
        val aPezzi = Impronta().apply {
            aggiungi("a".toByteArray(), 1)
            aggiungi("bc".toByteArray(), 2)
        }
        val intera = Impronta().apply { aggiungi("abc".toByteArray(), 3) }
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            aPezzi.risultato()
        )
        assertEquals(intera.risultato(), aPezzi.risultato())
    }

    /**
     * Leggere l'impronta due volte deve dare due volte la stessa cosa.
     *
     * Sembra ovvio e non lo e': `MessageDigest.digest()` azzera l'oggetto, e la
     * seconda chiamata risponderebbe con l'impronta di zero byte. Un APK
     * scaricato correttamente verrebbe buttato, e il messaggio direbbe
     * "impronta sbagliata" indicando il server invece del bug.
     */
    @Test
    fun `l'impronta si puo' leggere due volte`() {
        val impronta = Impronta().apply { aggiungi("abc".toByteArray(), 3) }
        assertEquals(impronta.risultato(), impronta.risultato())
    }

    /**
     * `aggiungi` riceve quanti byte del buffer sono validi, non tutto il
     * buffer: l'ultima lettura di un download riempie solo l'inizio, e il resto
     * sono gli avanzi del giro prima. Contarli tutti darebbe un'impronta
     * diversa da quella del file scritto su disco, e ogni aggiornamento
     * verrebbe rifiutato per un errore che non c'e'.
     */
    @Test
    fun `l'impronta guarda solo i byte validi del buffer`() {
        val buffer = "abcXXXXXXX".toByteArray()
        val parziale = Impronta().apply { aggiungi(buffer, 3) }
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            parziale.risultato()
        )
    }

    @Test
    fun `il nome del file scaricato porta con se' la versione`() {
        assertEquals("piggysave-7.apk", nomeFileApk(7))
    }
}
