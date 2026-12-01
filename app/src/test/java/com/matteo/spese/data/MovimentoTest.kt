package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Come un'operazione cambia i saldi, e quando e' una forma che non puo' esistere.
 *
 * Il trasferimento e' il caso che conta: e' l'unico tipo che ha due conti, e
 * l'unico il cui effetto dipende da dove lo si guarda. La garanzia che si
 * vuole e' che, sommato su tutti i conti, faccia zero.
 */
class MovimentoTest {

    private val prelievo = Movimento(
        importoCentesimi = 5_000,
        tipo = Tipo.TRASFERIMENTO,
        data = 0,
        contoId = CARTA,
        contoDestinazioneId = CONTANTI
    )

    @Test
    fun `un trasferimento non cambia il saldo di tutti i conti`() {
        assertEquals(0L, prelievo.conSegno())
    }

    @Test
    fun `un trasferimento toglie a un conto quello che da' all'altro`() {
        assertEquals(-5_000L, prelievo.effettoSu(CARTA))
        assertEquals(5_000L, prelievo.effettoSu(CONTANTI))
        assertEquals(0L, prelievo.effettoSu(ALTRO))
        // La somma sui conti coinvolti e' la stessa di conSegno: guardare i
        // conti uno per uno e guardarli insieme devono dire la stessa cosa.
        assertEquals(prelievo.conSegno(), listOf(CARTA, CONTANTI, ALTRO).sumOf(prelievo::effettoSu))
    }

    @Test
    fun `un'uscita pesa solo sul suo conto`() {
        val spesa = Movimento(importoCentesimi = 1_200, tipo = Tipo.USCITA, data = 0, contoId = CONTANTI)

        assertEquals(-1_200L, spesa.effettoSu(CONTANTI))
        assertEquals(0L, spesa.effettoSu(CARTA))
        assertEquals(spesa.conSegno(), spesa.effettoSu(CONTANTI))
    }

    @Test
    fun `un trasferimento riguarda tutti e due i suoi conti`() {
        // E' il motivo per cui il filtro per conto usa tocca() e non contoId:
        // guardando i contanti, il prelievo che li ha riempiti deve esserci.
        assertTrue(prelievo.tocca(CARTA))
        assertTrue(prelievo.tocca(CONTANTI))
        assertFalse(prelievo.tocca(ALTRO))
    }

    @Test
    fun `un trasferimento da un conto a se stesso non esiste`() {
        // Sarebbe meno e piu' sullo stesso conto, cioe' niente, ma comparirebbe
        // nell'elenco come se qualcosa si fosse mosso.
        assertNull(prelievo.copy(contoDestinazioneId = CARTA).coerente())
    }

    @Test
    fun `un trasferimento senza destinazione non esiste`() {
        // Toglierebbe soldi alla carta senza darli a nessuno: un'uscita
        // travestita, che nessun totale delle spese conterebbe.
        assertNull(prelievo.copy(contoDestinazioneId = null).coerente())
    }

    @Test
    fun `un trasferimento perde la categoria, un'uscita la destinazione`() {
        assertNull(prelievo.copy(categoriaId = 3).coerente()?.categoriaId)

        val spesa = Movimento(
            importoCentesimi = 100, tipo = Tipo.USCITA, data = 0, contoId = CARTA, contoDestinazioneId = CONTANTI
        )
        assertNull(spesa.coerente()?.contoDestinazioneId)
    }

    @Test
    fun `una categoria per entrambi i versi non vale per un trasferimento`() {
        assertFalse(Verso.ENTRAMBI.vaBenePer(Tipo.TRASFERIMENTO))
        assertTrue(Verso.ENTRAMBI.vaBenePer(Tipo.USCITA))
    }

    // --- la rettifica ---

    @Test
    fun `una rettifica sposta il saldo del suo conto, con il segno che ha`() {
        val inMeno = Movimento(importoCentesimi = -750, tipo = Tipo.RETTIFICA, data = 0, contoId = CONTANTI)

        assertEquals(-750L, inMeno.conSegno())
        assertEquals(-750L, inMeno.effettoSu(CONTANTI))
        assertEquals(0L, inMeno.effettoSu(CARTA))
        assertEquals(750L, inMeno.copy(importoCentesimi = 750).conSegno())
    }

    @Test
    fun `una rettifica di zero non esiste, una negativa si'`() {
        val rettifica = Movimento(importoCentesimi = -750, tipo = Tipo.RETTIFICA, data = 0, contoId = CARTA)
        assertEquals(-750L, rettifica.coerente()?.importoCentesimi)
        assertNull(rettifica.copy(importoCentesimi = 0).coerente())
        // Fuori dalla rettifica il negativo resta vietato: il verso lo da' il tipo.
        assertNull(rettifica.copy(tipo = Tipo.USCITA).coerente())
    }

    @Test
    fun `una rettifica non ha categoria, destinazione ne' ricorrenza`() {
        val sporca = Movimento(
            importoCentesimi = 100, tipo = Tipo.RETTIFICA, categoriaId = 3, data = 0,
            ricorrenzaId = 4, contoId = CARTA, contoDestinazioneId = CONTANTI
        ).coerente()!!
        assertNull(sporca.categoriaId)
        assertNull(sporca.contoDestinazioneId)
        assertNull(sporca.ricorrenzaId)
    }

    @Test
    fun `nessuna categoria vale per una rettifica, nemmeno quelle per entrambi`() {
        // Era scritto "tutto tranne i trasferimenti", e la rettifica ci
        // sarebbe passata. Una categoria e' dove sono andati i soldi, e di
        // una rettifica non lo si sa.
        Verso.entries.forEach { assertFalse(it.vaBenePer(Tipo.RETTIFICA)) }
    }

    @Test
    fun `la rettifica e' la differenza fra il saldo vero e quello dell'app`() {
        val oggi = java.time.LocalDate.of(2026, 12, 1)
        val zona = java.time.ZoneId.of("Europe/Rome")

        val r = rettificaPer(CARTA, saldoSecondoLApp = 81_240, saldoVero = 77_440, oggi = oggi, zona = zona)!!
        assertEquals(-3_800L, r.importoCentesimi)
        assertEquals(Tipo.RETTIFICA, r.tipo)
        assertEquals(oggi.aMezzanotteLocale(zona), r.data)
        assertFalse(r.siModificaDalForm())

        assertNull(rettificaPer(CARTA, 500, 500, oggi, zona))
    }
}

private const val CARTA = 1L
private const val CONTANTI = 2L
private const val ALTRO = 3L
