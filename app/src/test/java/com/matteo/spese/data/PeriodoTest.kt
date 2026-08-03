package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Gli intervalli dei quattro periodi.
 *
 * Date fisse e non `LocalDate.now()`: qui l'oggetto del test e' proprio il
 * calendario, e ancorarlo all'orologio vero darebbe risultati diversi ogni
 * giorno — compresi i giorni in cui passerebbe per caso.
 */
class PeriodoTest {

    // Mercoledi' 12 agosto 2026. Un mercoledi' serve per vedere che la
    // settimana torna indietro fino a lunedi' e non parte da oggi.
    private val mercoledi: LocalDate = LocalDate.of(2026, 8, 12)

    @Test
    fun `il giorno comincia e finisce oggi`() {
        assertEquals(mercoledi, Periodo.GIORNO.inizioA(mercoledi))
        assertTrue(Periodo.GIORNO.contiene(mercoledi, mercoledi))
        assertFalse(Periodo.GIORNO.contiene(mercoledi.minusDays(1), mercoledi))
        assertFalse(Periodo.GIORNO.contiene(mercoledi.plusDays(1), mercoledi))
    }

    @Test
    fun `la settimana comincia di lunedi'`() {
        // Il default di molte librerie e' la domenica: con quella, il "questa
        // settimana" di lunedi' mattina conterrebbe il fine settimana appena
        // passato, che nessuno considera parte della settimana in corso.
        assertEquals(LocalDate.of(2026, 8, 10), Periodo.SETTIMANA.inizioA(mercoledi))
    }

    @Test
    fun `di lunedi' la settimana comincia oggi stesso`() {
        val lunedi = LocalDate.of(2026, 8, 10)
        assertEquals(lunedi, Periodo.SETTIMANA.inizioA(lunedi))
    }

    @Test
    fun `la settimana tiene fuori la domenica precedente`() {
        val domenicaPrima = LocalDate.of(2026, 8, 9)
        assertFalse(Periodo.SETTIMANA.contiene(domenicaPrima, mercoledi))
        assertTrue(Periodo.SETTIMANA.contiene(LocalDate.of(2026, 8, 10), mercoledi))
    }

    @Test
    fun `il mese comincia dal primo`() {
        assertEquals(LocalDate.of(2026, 8, 1), Periodo.MESE.inizioA(mercoledi))
        assertTrue(Periodo.MESE.contiene(LocalDate.of(2026, 8, 1), mercoledi))
        assertFalse(Periodo.MESE.contiene(LocalDate.of(2026, 7, 31), mercoledi))
    }

    @Test
    fun `l'anno comincia dal primo gennaio`() {
        assertEquals(LocalDate.of(2026, 1, 1), Periodo.ANNO.inizioA(mercoledi))
        assertTrue(Periodo.ANNO.contiene(LocalDate.of(2026, 1, 1), mercoledi))
        assertFalse(Periodo.ANNO.contiene(LocalDate.of(2025, 12, 31), mercoledi))
    }

    @Test
    fun `ogni periodo arriva alla propria fine, non a oggi`() {
        // Non si ferma a oggi apposta: un'operazione non puo' avere data futura
        // (il calendario del form non la fa scegliere), quindi non cambia un solo
        // numero, ma fermarsi a oggi renderebbe il risultato dipendente dal
        // giorno in cui si guarda.
        assertEquals(mercoledi, Periodo.GIORNO.fineA(mercoledi))
        assertEquals(LocalDate.of(2026, 8, 16), Periodo.SETTIMANA.fineA(mercoledi))
        assertEquals(LocalDate.of(2026, 8, 31), Periodo.MESE.fineA(mercoledi))
        assertEquals(LocalDate.of(2026, 12, 31), Periodo.ANNO.fineA(mercoledi))
    }

    @Test
    fun `il giorno dopo oggi resta dentro il mese ma fuori dal giorno`() {
        val domani = mercoledi.plusDays(1)
        assertTrue(Periodo.MESE.contiene(domani, mercoledi))
        assertTrue(Periodo.SETTIMANA.contiene(domani, mercoledi))
        assertFalse(Periodo.GIORNO.contiene(domani, mercoledi))
    }

    @Test
    fun `domenica chiude la settimana`() {
        val domenica = LocalDate.of(2026, 8, 16)
        assertTrue(Periodo.SETTIMANA.contiene(domenica, mercoledi))
        assertFalse(Periodo.SETTIMANA.contiene(domenica.plusDays(1), mercoledi))
    }

    // --- spostamento fra periodi ---

    @Test
    fun `spostarsi indietro di uno da' il periodo precedente`() {
        assertEquals(LocalDate.of(2026, 8, 11), Periodo.GIORNO.sposta(mercoledi, -1))
        assertEquals(LocalDate.of(2026, 8, 3), Periodo.SETTIMANA.sposta(mercoledi, -1))
        assertEquals(LocalDate.of(2026, 7, 1), Periodo.MESE.sposta(mercoledi, -1))
        assertEquals(LocalDate.of(2025, 1, 1), Periodo.ANNO.sposta(mercoledi, -1))
    }

    @Test
    fun `spostarsi di zero da' l'inizio del periodo corrente`() {
        Periodo.entries.forEach { periodo ->
            assertEquals(periodo.inizioA(mercoledi), periodo.sposta(mercoledi, 0))
        }
    }

    @Test
    fun `andare avanti e indietro riporta al punto di partenza`() {
        // La trappola: partendo dal 31 gennaio, plusMonths(1) da' il 28 febbraio
        // (il 31 non esiste) e tornare indietro darebbe il 28 gennaio. Ogni
        // andata e ritorno perderebbe giorni. Normalizzando all'inizio del
        // periodo prima di spostarsi, il conto torna sempre.
        val trentuno = LocalDate.of(2026, 1, 31)

        Periodo.entries.forEach { periodo ->
            val avanti = periodo.sposta(trentuno, 1)
            val tornato = periodo.sposta(avanti, -1)
            assertEquals("$periodo non torna indietro", periodo.inizioA(trentuno), tornato)
        }
    }

    @Test
    fun `tanti passi indietro attraversano l'anno senza scivolare`() {
        // Sette mesi indietro da agosto 2026 = gennaio 2026; otto = dicembre 2025.
        assertEquals(LocalDate.of(2026, 1, 1), Periodo.MESE.sposta(mercoledi, -7))
        assertEquals(LocalDate.of(2025, 12, 1), Periodo.MESE.sposta(mercoledi, -8))
    }

    @Test
    fun `il periodo spostato contiene i propri giorni e non quelli dei vicini`() {
        val meseScorso = Periodo.MESE.sposta(mercoledi, -1)

        assertTrue(Periodo.MESE.contiene(LocalDate.of(2026, 7, 1), meseScorso))
        assertTrue(Periodo.MESE.contiene(LocalDate.of(2026, 7, 31), meseScorso))
        assertFalse(Periodo.MESE.contiene(LocalDate.of(2026, 6, 30), meseScorso))
        assertFalse(Periodo.MESE.contiene(LocalDate.of(2026, 8, 1), meseScorso))
    }

    @Test
    fun `il primo del mese, mese e giorno coincidono`() {
        val primoAgosto = LocalDate.of(2026, 8, 1)
        assertEquals(
            Periodo.GIORNO.inizioA(primoAgosto),
            Periodo.MESE.inizioA(primoAgosto)
        )
    }
}
