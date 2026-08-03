package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test della conversione testo <-> centesimi.
 *
 * Girano sulla JVM del PC (.\gradlew test), non serve telefono ne' emulatore:
 * questo codice non tocca niente di Android. E' proprio il tipo di logica che
 * conviene testare qui invece che a mano sul dispositivo.
 */
class DenaroTest {

    // --- formati che l'utente digita davvero ---

    @Test
    fun `accetta la virgola come separatore decimale`() {
        assertEquals(1250L, parseImportoInCentesimi("12,50"))
    }

    @Test
    fun `accetta anche il punto`() {
        assertEquals(1250L, parseImportoInCentesimi("12.50"))
    }

    @Test
    fun `ignora spazi e simbolo dell'euro`() {
        assertEquals(1250L, parseImportoInCentesimi("  12,50 €  "))
    }

    @Test
    fun `un intero senza decimali vale il suo valore in centesimi`() {
        assertEquals(1200L, parseImportoInCentesimi("12"))
        assertEquals(5L, parseImportoInCentesimi("0,05"))
        assertEquals(0L, parseImportoInCentesimi("0"))
    }

    // --- arrotondamento ---

    @Test
    fun `oltre il secondo decimale arrotonda al centesimo`() {
        assertEquals(1300L, parseImportoInCentesimi("12,999"))
        assertEquals(1299L, parseImportoInCentesimi("12,994"))
        // Il caso classico che con i Double verrebbe sbagliato.
        assertEquals(1235L, parseImportoInCentesimi("12,345"))
    }

    // --- input che non sono importi ---

    @Test
    fun `testo vuoto o non numerico non e' un importo`() {
        assertNull(parseImportoInCentesimi(""))
        assertNull(parseImportoInCentesimi("   "))
        assertNull(parseImportoInCentesimi("abc"))
        assertNull(parseImportoInCentesimi("12,50,30"))
        assertNull(parseImportoInCentesimi("€"))
    }

    @Test
    fun `i negativi non sono spese valide`() {
        assertNull(parseImportoInCentesimi("-5"))
        assertNull(parseImportoInCentesimi("-0,01"))
    }

    // --- il caso che faceva crashare l'app ---
    //
    // La funzione viene richiamata a ogni carattere digitato, dentro la
    // ricomposizione di Compose: se lancia, l'app muore. Prima restituiva
    // ArithmeticException: Overflow da longValueExact().

    @Test
    fun `un numero troppo grande per un Long restituisce null invece di lanciare`() {
        assertNull(parseImportoInCentesimi("99999999999999999999"))
        assertNull(parseImportoInCentesimi("9223372036854775807"))
    }

    @Test
    fun `la notazione scientifica non manda in overflow`() {
        assertNull(parseImportoInCentesimi("1e30"))
        // Questo in particolare: costruire il BigDecimal costa nulla, ma
        // normalizzarlo allocherebbe un numero da un miliardo di cifre.
        assertNull(parseImportoInCentesimi("1e999999999"))
    }

    @Test
    fun `un importo grande ma sensato resta valido`() {
        assertEquals(100_000_000L, parseImportoInCentesimi("1000000"))
    }

    // --- formattazione ---

    @Test
    fun `formatta i centesimi come euro`() {
        // Confronto solo le cifre: fra una versione di JDK e l'altra cambia il
        // tipo di spazio prima del simbolo (normale o unificatore).
        assertTrue(0L.formattaEuro().contains("0,00"))
        assertTrue(1250L.formattaEuro().contains("12,50"))
        assertTrue(1250L.formattaEuro().contains("€"))
        assertTrue(123456L.formattaEuro().contains("1.234,56"))
    }

    @Test
    fun `formattare e poi rileggere restituisce l'importo di partenza`() {
        listOf(0L, 5L, 1250L, 123456L, 99_999_999L).forEach { centesimi ->
            val testo = centesimi.formattaEuro().replace(" ", " ")
            assertEquals(centesimi, parseImportoInCentesimi(testo.replace(".", "")))
        }
    }

    @Test
    fun `il formato del campo importo torna indietro senza ritocchi`() {
        // Questo e' il giro che fa la modifica di un'operazione: centesimi ->
        // testo dentro il campo -> centesimi al salvataggio. Deve tornare al
        // punto di partenza cosi' com'e', senza che il chiamante debba togliere
        // punti o simboli, altrimenti aprire un'operazione e risalvarla senza
        // toccare niente ne cambierebbe l'importo.
        listOf(0L, 5L, 99L, 1250L, 123456L, 99_999_999L).forEach { centesimi ->
            assertEquals(centesimi, parseImportoInCentesimi(centesimi.perIlCampoImporto()))
        }
    }

    @Test
    fun `il campo importo non usa il separatore delle migliaia`() {
        // 123456 centesimi = 1234,56 euro. Con il punto delle migliaia il campo
        // mostrerebbe "1.234,56", che parseImportoInCentesimi non sa leggere:
        // il pulsante Salva resterebbe spento su un importo mai toccato.
        assertEquals("1234,56", 123456L.perIlCampoImporto())
        assertEquals("0,05", 5L.perIlCampoImporto())
        assertEquals("12,50", 1250L.perIlCampoImporto())
    }
}
