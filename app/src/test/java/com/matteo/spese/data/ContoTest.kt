package com.matteo.spese.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Il trasloco del saldo iniziale dalle impostazioni al conto principale.
 *
 * Gira una volta per chi aggiorna, e una volta sola non si vede sbagliare: per
 * questo le cose che contano sono cosa succede la seconda volta, e cosa
 * succede se la prima si interrompe a meta'.
 */
class ContoTest {

    /** Il file delle impostazioni, ridotto a una variabile. */
    private class VecchioFile(var saldo: Long?)

    private suspend fun trasloca(file: VecchioFile, conti: ContiFinti) =
        traslocaSaldoIniziale(
            leggiVecchio = { file.saldo },
            dimenticaVecchio = { file.saldo = null },
            contoDao = conti
        )

    private fun ContiFinti.saldoPrincipale() =
        righe.value.single { it.id == ID_CONTO_PRINCIPALE }.saldoInizialeCentesimi

    @Test
    fun `il vecchio saldo iniziale finisce sul conto principale e sparisce dal file`() = runTest {
        val file = VecchioFile(-12_345L)
        val conti = ContiFinti()

        trasloca(file, conti)

        // Negativo apposta: si puo' cominciare a contare da un conto in rosso,
        // e il segno e' la prima cosa che un trasloco fatto male perderebbe.
        assertEquals(-12_345L, conti.saldoPrincipale())
        assertEquals(null, file.saldo)
    }

    @Test
    fun `riaprire l'app dieci volte non tocca piu' il saldo`() = runTest {
        val file = VecchioFile(50_000L)
        val conti = ContiFinti()

        trasloca(file, conti)
        // L'utente lo cambia dalle impostazioni, che ora scrivono sul conto.
        conti.impostaSaldoIniziale(ID_CONTO_PRINCIPALE, 70_000L)
        repeat(10) { trasloca(file, conti) }

        assertEquals(70_000L, conti.saldoPrincipale())
    }

    @Test
    fun `se si interrompe prima di dimenticare, rifarlo non raddoppia`() = runTest {
        val file = VecchioFile(50_000L)
        val conti = ContiFinti()

        // Il processo muore fra la scrittura sul conto e la cancellazione dal
        // file: alla riapertura il vecchio valore c'e' ancora.
        // Due volte di fila, per essere sicuri che non si accumuli.
        repeat(2) {
            runCatching {
                traslocaSaldoIniziale(
                    leggiVecchio = { file.saldo },
                    dimenticaVecchio = { error("processo ucciso") },
                    contoDao = conti
                )
            }
        }
        trasloca(file, conti)

        // Impostato e non sommato: resta 500 euro, non 1000 o 1500.
        assertEquals(50_000L, conti.saldoPrincipale())
    }

    @Test
    fun `chi non aveva mai impostato un saldo iniziale non se ne trova uno`() = runTest {
        val file = VecchioFile(null)
        val conti = ContiFinti(listOf(contoDiPartenza().copy(saldoInizialeCentesimi = 30_000L)))

        trasloca(file, conti)

        // "Niente da traslocare" non e' "traslocare zero": se lo fosse, a ogni
        // avvio azzererebbe il saldo impostato sul conto.
        assertEquals(30_000L, conti.saldoPrincipale())
    }
}
