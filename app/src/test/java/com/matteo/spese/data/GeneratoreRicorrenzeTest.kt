package com.matteo.spese.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Il generatore delle ricorrenze.
 *
 * E' la parte dell'app che scrive nel database senza che nessuno abbia toccato
 * niente, quindi e' anche quella dove un errore si nota tardi e male: un
 * doppione non si vede il giorno stesso, si vede fra tre mesi guardando un
 * saldo che non torna. Per questo i test qui sotto insistono soprattutto sul
 * "quante volte", non sul "cosa".
 */
class GeneratoreRicorrenzeTest {

    private val zona = ZoneId.of("Europe/Rome")

    @Test
    fun `una scadenza di oggi genera una sola operazione`() = runTest {
        val mondo = Mondo(affitto(dal = GIORNO))

        val generate = mondo.generatore().generaFinoA(GIORNO)

        assertEquals(1, generate)
        assertEquals(1, mondo.movimenti.righe.value.size)
        assertEquals(80_000L, mondo.movimenti.righe.value.single().importoCentesimi)
    }

    @Test
    fun `riaprire l'app dieci volte non registra dieci volte`() = runTest {
        val mondo = Mondo(affitto(dal = GIORNO))
        val generatore = mondo.generatore()

        // E' il caso vero: si apre l'app, la si chiude, la si riapre. Se il
        // conteggio qui fosse 10, l'utente si troverebbe l'affitto pagato dieci
        // volte senza aver fatto niente.
        repeat(10) { generatore.generaFinoA(GIORNO) }

        assertEquals(1, mondo.movimenti.righe.value.size)
    }

    @Test
    fun `una regola ferma da tre mesi recupera le tre scadenze arretrate`() = runTest {
        val mondo = Mondo(affitto(dal = GIORNO.minusMonths(3)))

        val generate = mondo.generatore().generaFinoA(GIORNO)

        // Tre mesi indietro piu' quella di oggi: quattro.
        assertEquals(4, generate)
        assertEquals(4, mondo.movimenti.righe.value.size)
    }

    @Test
    fun `dopo aver recuperato gli arretrati la prossima scadenza e' nel futuro`() =
        runTest {
            val mondo = Mondo(affitto(dal = GIORNO.minusMonths(3)))

            mondo.generatore().generaFinoA(GIORNO)

            val prossima = LocalDate.ofEpochDay(
                mondo.ricorrenze.righe.value.single().prossimoGiorno
            )
            assertTrue("prossima=$prossima non e' dopo $GIORNO", prossima.isAfter(GIORNO))
        }

    @Test
    fun `una scadenza futura non genera niente`() = runTest {
        val mondo = Mondo(affitto(dal = GIORNO.plusDays(1)))

        assertEquals(0, mondo.generatore().generaFinoA(GIORNO))
        assertEquals(emptyList<Movimento>(), mondo.movimenti.righe.value)
    }

    @Test
    fun `una regola spenta non genera niente`() = runTest {
        val mondo = Mondo(affitto(dal = GIORNO.minusMonths(6)).copy(attiva = false))

        assertEquals(0, mondo.generatore().generaFinoA(GIORNO))
    }

    @Test
    fun `un accredito ricorrente non si porta dietro una categoria`() = runTest {
        val mondo = Mondo(
            Ricorrenza(
                id = 1,
                importoCentesimi = 150_000,
                tipo = Tipo.ENTRATA,
                // gliela passiamo apposta: deve essere ignorata, altrimenti lo
                // stipendio finirebbe nel grafico delle uscite
                categoriaId = 2,
                frequenza = Frequenza.MENSILE,
                prossimoGiorno = GIORNO.toEpochDay()
            )
        )

        mondo.generatore().generaFinoA(GIORNO)

        assertEquals(null, mondo.movimenti.righe.value.single().categoriaId)
    }

    @Test
    fun `l'operazione generata cade nel giorno della scadenza`() = runTest {
        val scadenza = GIORNO.minusDays(10)
        val mondo = Mondo(settimanale(dal = scadenza))

        mondo.generatore().generaFinoA(GIORNO)

        // La data non e' "oggi": e' il giorno in cui la scadenza cadeva. Se
        // fosse oggi, recuperare tre mesi di arretrati li ammucchierebbe tutti
        // sulla stessa riga della lista.
        val prima = mondo.movimenti.righe.value
            .minByOrNull { it.data }!!
        val giornoDiPrima = java.time.Instant.ofEpochMilli(prima.data)
            .atZone(zona)
            .toLocalDate()
        assertEquals(scadenza, giornoDiPrima)
    }

    @Test
    fun `una regola indietro di anni non blocca l'avvio`() = runTest {
        // Settimanale dal 2015: senza un tetto sarebbero centinaia di scritture
        // mentre l'utente guarda la schermata d'avvio.
        val mondo = Mondo(settimanale(dal = GIORNO.minusYears(10)))

        val generate = mondo.generatore().generaFinoA(GIORNO)

        assertTrue("generate=$generate, troppe per un avvio", generate <= 120)
        // E le scadenze non sono perse: restano da fare per la prossima volta.
        val prossima = LocalDate.ofEpochDay(
            mondo.ricorrenze.righe.value.single().prossimoGiorno
        )
        assertTrue(!prossima.isAfter(GIORNO))
    }

    @Test
    fun `due regole diverse generano ognuna la sua`() = runTest {
        val mondo = Mondo(
            affitto(dal = GIORNO),
            settimanale(dal = GIORNO).copy(id = 2)
        )

        assertEquals(2, mondo.generatore().generaFinoA(GIORNO))
    }

    @Test
    fun `l'operazione generata finisce sul conto della regola`() = runTest {
        // Il default di Movimento.contoId e' il conto principale: se il
        // generatore non passasse il conto, ogni regola finirebbe li' e
        // nessun test con un conto solo se ne accorgerebbe.
        val mondo = Mondo(affitto(dal = GIORNO).copy(contoId = 7))

        mondo.generatore().generaFinoA(GIORNO)

        assertEquals(7L, mondo.movimenti.righe.value.single().contoId)
    }

    // ------------------------------------------------------------------
    // Impalcatura
    // ------------------------------------------------------------------

    private inner class Mondo(vararg regole: Ricorrenza) {
        val ricorrenze = RicorrenzeFinte(regole.toList())
        val movimenti = MovimentiFinti()

        // La transazione finta esegue e basta: qui non c'e' un database da
        // proteggere, e cio' che si vuole provare e' la logica di avanzamento.
        fun generatore() = GeneratoreRicorrenze(
            ricorrenzaDao = ricorrenze,
            movimentoDao = movimenti,
            inTransazione = { blocco -> blocco() },
            zona = zona
        )
    }

    private class MovimentiFinti : MovimentoDao {
        val righe = MutableStateFlow(emptyList<Movimento>())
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

    private class RicorrenzeFinte(iniziali: List<Ricorrenza>) : RicorrenzaDao {
        val righe = MutableStateFlow(iniziali)

        override fun osservaTutte(): Flow<List<Ricorrenza>> = righe

        override suspend fun scaduteAl(giorno: Long): List<Ricorrenza> =
            righe.value.filter { it.attiva && it.prossimoGiorno <= giorno }

        override suspend fun inserisci(ricorrenza: Ricorrenza): Long {
            val id = (righe.value.maxOfOrNull { it.id } ?: 0L) + 1
            righe.update { it + ricorrenza.copy(id = id) }
            return id
        }

        override suspend fun aggiorna(ricorrenza: Ricorrenza) {
            righe.update { lista -> lista.map { if (it.id == ricorrenza.id) ricorrenza else it } }
        }

        override suspend fun elimina(ricorrenza: Ricorrenza) {
            righe.update { lista -> lista.filterNot { it.id == ricorrenza.id } }
        }
    }
}

// Un giorno fisso, e non LocalDate.now(): qui il tempo e' l'oggetto del test,
// e ancorarlo all'orologio vero renderebbe i risultati diversi ogni giorno.
// Il 15 evita anche i mesi corti, che meritano un test loro.
private val GIORNO: LocalDate = LocalDate.of(2026, 8, 15)

private fun affitto(dal: LocalDate) = Ricorrenza(
    id = 1,
    importoCentesimi = 80_000,
    tipo = Tipo.USCITA,
    categoriaId = 2,
    nota = "Affitto",
    frequenza = Frequenza.MENSILE,
    prossimoGiorno = dal.toEpochDay()
)

private fun settimanale(dal: LocalDate) = Ricorrenza(
    id = 1,
    importoCentesimi = 1_500,
    tipo = Tipo.USCITA,
    categoriaId = 1,
    frequenza = Frequenza.SETTIMANALE,
    prossimoGiorno = dal.toEpochDay()
)
