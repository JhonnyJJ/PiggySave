package com.matteo.spese.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le proporzioni del grafico.
 *
 * Non si puo' provare come viene disegnato senza un dispositivo, ma si possono
 * provare i numeri da cui il disegno nasce, che sono la parte che si sbaglia.
 */
class GraficoCategorieTest {

    @Test
    fun `le icone stanno dentro il riquadro del grafico`() {
        // Le icone orbitano a F_RAGGIO_ICONE dal centro e sono larghe
        // F_LATO_ICONA: il loro bordo esterno non puo' superare meta' lato, o
        // vengono tagliate. E' un errore che non si vede finche' una categoria
        // non finisce proprio in cima o di lato, cioe' a seconda di come sono
        // andate le spese del mese.
        assertTrue(
            "Le icone sforano il riquadro: $F_INGOMBRO_ICONE > 0.5",
            F_INGOMBRO_ICONE <= 0.5f
        )
    }

    // --- distanziamento delle icone ---

    @Test
    fun `icone gia' lontane restano dove sono`() {
        val centri = listOf(0f, 90f, 180f, 270f)

        // Spostare chi non ha bisogno vorrebbe dire staccare l'icona dalla
        // propria fetta senza motivo.
        assertEquals(centri, distanzia(centri, SEPARAZIONE_MINIMA))
    }

    @Test
    fun `due icone sullo stesso punto si allontanano`() {
        val distanziate = distanzia(listOf(100f, 100f), SEPARAZIONE_MINIMA)

        assertTrue(
            "distanza ${distanziate[1] - distanziate[0]} sotto il minimo",
            distanziate[1] - distanziate[0] >= SEPARAZIONE_MINIMA - TOLLERANZA
        )
    }

    @Test
    fun `si allontanano restando centrate dov'erano`() {
        val distanziate = distanzia(listOf(100f, 100f), SEPARAZIONE_MINIMA)

        // Si aprono a ventaglio attorno al punto di partenza invece di
        // scivolare tutte da una parte: l'icona resta il piu' vicino possibile
        // alla fetta a cui appartiene.
        assertEquals(100f, (distanziate[0] + distanziate[1]) / 2, TOLLERANZA)
    }

    @Test
    fun `anche la coppia a cavallo dello zero viene separata`() {
        // 350 e 5 sono a 15 gradi l'uno dall'altro passando per lo zero: se il
        // controllo non chiudesse il cerchio, queste due resterebbero addosso.
        val distanziate = distanzia(listOf(5f, 350f), SEPARAZIONE_MINIMA)

        val distanzaPassandoPerZero = distanziate[0] + 360f - distanziate[1]
        assertTrue(
            "distanza $distanzaPassandoPerZero sotto il minimo",
            distanzaPassandoPerZero >= SEPARAZIONE_MINIMA - TOLLERANZA
        )
    }

    @Test
    fun `tutte le icone ammucchiate finiscono comunque separate`() {
        val ammucchiate = List(6) { 90f }

        val distanziate = distanzia(ammucchiate, SEPARAZIONE_MINIMA)

        distanziate.zipWithNext { prima, dopo ->
            assertTrue(
                "distanza ${dopo - prima} sotto il minimo",
                dopo - prima >= SEPARAZIONE_MINIMA - TOLLERANZA
            )
        }
    }

    @Test
    fun `con troppe icone si distribuiscono in parti uguali`() {
        // A 24 gradi l'una ne stanno quindici: alla sedicesima non c'e' piu'
        // spazio, e l'unica disposizione in cui nessuna sta peggio delle altre
        // e' quella regolare.
        val troppe = List(20) { 0f }

        val distanziate = distanzia(troppe, SEPARAZIONE_MINIMA)

        assertEquals(20, distanziate.size)
        assertEquals(360f / 20, distanziate[1] - distanziate[0], TOLLERANZA)
    }

    @Test
    fun `una sola icona non si sposta`() {
        assertEquals(listOf(42f), distanzia(listOf(42f), SEPARAZIONE_MINIMA))
    }
}

/** I gradi sono float: confrontarli al bit non avrebbe senso. */
private const val TOLLERANZA = 0.5f
