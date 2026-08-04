package com.matteo.spese.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * L'unico posto dell'app da cui si sa che giorno e'.
 *
 * Emette il giorno corrente, e poi lo riemette allo scoccare di ogni mezzanotte,
 * cosi' le etichette "Oggi" e "Ieri" si aggiornano da sole anche in un'app
 * lasciata aperta durante la notte.
 *
 * Sta qui, e non dentro un ViewModel, perche' ora lo usano in due: la schermata
 * principale e quella delle ricorrenze. Averne due copie vorrebbe dire che un
 * giorno una delle due passa la mezzanotte e l'altra no.
 *
 * *Perche' un flusso e non `LocalDate.now()` dove serve:* leggere l'orologio
 * mentre si disegna e' proprio cio' che la regola 3 vieta. Il corpo di un
 * composable rigira quando gli pare, quindi un `now()` li' dentro da' risultati
 * che dipendono dal momento del ridisegno, e nessun test puo' fingere un giorno
 * diverso. Passando da un flusso, il giorno e' un dato come gli altri.
 */
fun giornoCorrente(): Flow<LocalDate> = flow {
    while (true) {
        val oggi = LocalDate.now()
        emit(oggi)

        val mezzanotte = oggi.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
        // coerceAtLeast(1): un orologio che va all'indietro (cambio di fuso,
        // ora legale) darebbe un'attesa negativa e il while girerebbe a vuoto
        // bruciando batteria.
        delay(ChronoUnit.MILLIS.between(Instant.now(), mezzanotte).coerceAtLeast(1))
    }
}
