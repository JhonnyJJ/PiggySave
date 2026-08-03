package com.matteo.spese.ui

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
}
